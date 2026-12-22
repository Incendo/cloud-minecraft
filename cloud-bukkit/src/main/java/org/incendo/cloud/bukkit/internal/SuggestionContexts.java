//
// MIT License
//
// Copyright (c) 2024 Incendo
//
// Permission is hereby granted, free of charge, to any person obtaining a copy
// of this software and associated documentation files (the "Software"), to deal
// in the Software without restriction, including without limitation the rights
// to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
// copies of the Software, and to permit persons to whom the Software is
// furnished to do so, subject to the following conditions:
//
// The above copyright notice and this permission notice shall be included in all
// copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
// IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
// FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
// AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
// LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
// OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
// SOFTWARE.
//
package org.incendo.cloud.bukkit.internal;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.bukkit.command.CommandSender;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Creates Minecraft {@code SuggestionContext}s from {@code CommandSourceStack}s. Only to be used on Minecraft 26.4+.
 */
final class SuggestionContexts {

    private static final Class<?> COMMAND_SOURCE_STACK_CLASS = CraftBukkitReflection.needMCClass("commands.CommandSourceStack");
    private static final Class<?> SUGGESTION_CONTEXT_CLASS =
            CraftBukkitReflection.needMCClass("commands.suggestions.SuggestionContext");
    private static final @Nullable Class<?> PAPER_SUGGESTION_CONTEXT_CLASS = CraftBukkitReflection.findClass(
            "io.papermc.paper.command.brigadier.CommandSourceStackSuggestionContext");
    private static final @Nullable Method PAPER_FROM_METHOD = PAPER_SUGGESTION_CONTEXT_CLASS == null
            ? null
            : CraftBukkitReflection.findMethod(
                    PAPER_SUGGESTION_CONTEXT_CLASS, "from", CommandSender.class, COMMAND_SOURCE_STACK_CLASS);
    private static final @Nullable Constructor<?> PLAYER_CONTEXT_CONSTRUCTOR = CraftBukkitReflection.findConstructor(
            CraftBukkitReflection.needMCClass("commands.ServerPlayerSuggestionContext"),
            CraftBukkitReflection.needMCClass("server.level.ServerPlayer")
    );
    // Added by Paper
    private static final @Nullable Field BYPASS_SELECTOR_PERMISSIONS_FIELD =
            CraftBukkitReflection.findField(COMMAND_SOURCE_STACK_CLASS, "bypassSelectorPermissions");

    private SuggestionContexts() {
    }

    /**
     * Creates a context for the source, respecting its {@code bypassSelectorPermissions} flag if it has one.
     *
     * @param commandSourceStack source
     * @return the context
     * @throws ReflectiveOperationException on reflection error
     */
    static @NonNull Object create(final @NonNull Object commandSourceStack) throws ReflectiveOperationException {
        final Object context = createContext(commandSourceStack);
        if (BYPASS_SELECTOR_PERMISSIONS_FIELD != null && BYPASS_SELECTOR_PERMISSIONS_FIELD.getBoolean(commandSourceStack)) {
            return proxy(new SelectorPermissionBypass(context));
        }
        return context;
    }

    private static Object createContext(final Object commandSourceStack) throws ReflectiveOperationException {
        if (PAPER_FROM_METHOD != null) {
            return PAPER_FROM_METHOD.invoke(null, call(commandSourceStack, "getBukkitSender"), commandSourceStack);
        }
        final @Nullable Object player = call(commandSourceStack, "getPlayer");
        if (player != null && PLAYER_CONTEXT_CONSTRUCTOR != null) {
            return PLAYER_CONTEXT_CONSTRUCTOR.newInstance(player);
        }
        // Minecraft only has a context for players
        return proxy(new CommandSourceStackContext(commandSourceStack));
    }

    private static Object proxy(final InvocationHandler handler) {
        return Proxy.newProxyInstance(
                SUGGESTION_CONTEXT_CLASS.getClassLoader(),
                new Class<?>[]{SUGGESTION_CONTEXT_CLASS},
                handler
        );
    }

    private static Object call(final Object instance, final String method) throws ReflectiveOperationException {
        return CraftBukkitReflection.needMethod(instance.getClass(), method).invoke(instance);
    }

    /**
     * Minecraft only checks {@code bypassSelectorPermissions} when the source is a {@code CommandSourceStack}, which it never is
     * for suggestions, so grant the selector permission (and nothing else) through the context instead.
     */
    private static final class SelectorPermissionBypass implements InvocationHandler {

        private static final Object SELECTOR_PERMISSION;

        static {
            try {
                SELECTOR_PERMISSION = CraftBukkitReflection.needField(
                        CraftBukkitReflection.needMCClass("server.permissions.Permissions"),
                        "COMMANDS_ENTITY_SELECTORS"
                ).get(null);
            } catch (final ReflectiveOperationException ex) {
                throw new ExceptionInInitializerError(ex);
            }
        }

        private final Object context;

        SelectorPermissionBypass(final Object context) {
            this.context = context;
        }

        @Override
        public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
            if (method.getName().equals("allowsSelectors")
                    || (method.getName().equals("hasPermission") && args[0] == SELECTOR_PERMISSION)) {
                return true;
            }
            try {
                return method.invoke(this.context, args);
            } catch (final InvocationTargetException ex) {
                throw ex.getCause();
            }
        }
    }

    /**
     * Context for sources which are not a player, equivalent to Paper's {@code CommandSourceStackSuggestionContext}.
     */
    private static final class CommandSourceStackContext implements InvocationHandler {

        private final Object commandSourceStack;

        CommandSourceStackContext(final Object commandSourceStack) {
            this.commandSourceStack = commandSourceStack;
        }

        @Override
        public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
            try {
                switch (method.getName()) {
                    case "server":
                        return call(this.commandSourceStack, "getServer");
                    case "level":
                        return call(this.commandSourceStack, "getLevel");
                    case "position":
                        return call(this.commandSourceStack, "getPosition");
                    case "entity":
                        return call(this.commandSourceStack, "getEntity");
                    case "onlinePlayerNames":
                        return Arrays.asList((Object[]) call(call(this.commandSourceStack, "getServer"), "getPlayerNames"));
                    case "allTeams":
                        return call(call(call(this.commandSourceStack, "getServer"), "getScoreboard"), "getTeamNames");
                    // The arguments used by Cloud have no use for these
                    case "availableSounds":
                    case "availablePostEffects":
                        return Stream.empty();
                    case "suggestObjectiveNames":
                    case "customSuggestion":
                        return Suggestions.empty();
                    default:
                        return this.invokeOther(proxy, method, args);
                }
            } catch (final InvocationTargetException ex) {
                throw ex.getCause();
            }
        }

        private Object invokeOther(
                final Object proxy,
                final Method method,
                final Object[] args
        ) throws ReflectiveOperationException {
            if (method.getName().equals("suggestRegistryElements") && !method.isDefault()) {
                return this.suggestRegistryElements(proxy, args[1], args[2], (SuggestionsBuilder) args[3], args[4]);
            }
            // permissions, enabledFeatures, levels, holderLookups, ...
            final @Nullable Method sourceMethod = CraftBukkitReflection.findMethod(
                    COMMAND_SOURCE_STACK_CLASS, method.getName(), method.getParameterTypes());
            if (sourceMethod != null) {
                return sourceMethod.invoke(this.commandSourceStack, args);
            }
            // Java 16+
            return CraftBukkitReflection.needMethod(
                    InvocationHandler.class, "invokeDefault", Object.class, Method.class, Object[].class
            ).invoke(null, proxy, method, args);
        }

        private CompletableFuture<Suggestions> suggestRegistryElements(
                final Object proxy,
                final Object registryKey,
                final Object suggestionType,
                final SuggestionsBuilder builder,
                final Object filter
        ) throws ReflectiveOperationException {
            final Optional<?> registry = (Optional<?>) CraftBukkitReflection.needMethod(
                    CraftBukkitReflection.needMCClass("core.HolderLookup$Provider"),
                    "lookup",
                    CraftBukkitReflection.needMCClass("resources.ResourceKey")
            ).invoke(call(this.commandSourceStack, "holderLookups"), registryKey);
            if (!registry.isPresent()) {
                return Suggestions.empty();
            }
            CraftBukkitReflection.needMethod(
                    SUGGESTION_CONTEXT_CLASS,
                    "suggestRegistryElements",
                    CraftBukkitReflection.needMCClass("core.HolderLookup"),
                    CraftBukkitReflection.needMCClass("commands.suggestions.SuggestionContext$ElementSuggestionType"),
                    SuggestionsBuilder.class,
                    Predicate.class
            ).invoke(proxy, registry.get(), suggestionType, builder, filter);
            return builder.buildFuture();
        }
    }
}
