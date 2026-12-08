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

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.apiguardian.api.API;
import org.bukkit.command.CommandSender;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.incendo.cloud.brigadier.parser.WrappedBrigadierParser;
import org.incendo.cloud.brigadier.parser.WrappedBrigadierParser.ParseFunction;
import org.incendo.cloud.bukkit.BukkitCommandContextKeys;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;

/**
 * Invocation-local source binding for Bukkit's native argument wrappers.
 *
 * @param <C> sender type
 * @param <T> result type
 */
@API(status = API.Status.INTERNAL, consumers = "org.incendo.cloud.*")
public final class BukkitBrigadierParser<C, T> implements ArgumentParser<C, T>, SuggestionProvider<C> {
    private final Supplier<ArgumentType<T>> nativeType;
    private final @Nullable ParseFunction<T> parse;
    private final boolean bypassSelectorPermissions;
    private final WrappedBrigadierParser<C, T> legacy;

    public BukkitBrigadierParser(final Supplier<ArgumentType<T>> nativeType) {
        this(nativeType, null, false);
    }

    public BukkitBrigadierParser(
            final Supplier<ArgumentType<T>> nativeType,
            final @Nullable ParseFunction<T> parse,
            final boolean bypassSelectorPermissions
    ) {
        this.nativeType = nativeType;
        this.parse = parse;
        this.bypassSelectorPermissions = bypassSelectorPermissions;
        this.legacy = new WrappedBrigadierParser<>(nativeType, parse);
    }

    @Override
    public ArgumentParseResult<T> parse(final CommandContext<C> context, final CommandInput input) {
        if (!MinecraftArgumentTypes.usesSerializableArguments()) {
            return this.legacy.parse(context, input);
        }
        final ArgumentType<T> original = this.nativeType.get();
        final Object nativeSender = context.get(WrappedBrigadierParser.COMMAND_CONTEXT_BRIGADIER_NATIVE_SENDER);
        final Object parseContext = invoke(Metadata.PARSE_CONTEXT_OF, null, nativeSender);
        return new WrappedBrigadierParser<C, T>(() -> bind(
                original, this.parse, parseContext, null, Metadata.PARSE_WITH_CONTEXT
        )).parse(context, input);
    }

    @Override
    public CompletableFuture<? extends Iterable<? extends Suggestion>> suggestionsFuture(
            final CommandContext<C> context, final CommandInput input
    ) {
        if (!MinecraftArgumentTypes.usesSerializableArguments()) {
            return this.legacy.suggestionsFuture(context, input);
        }
        final Object nativeSender = context.get(WrappedBrigadierParser.COMMAND_CONTEXT_BRIGADIER_NATIVE_SENDER);
        Object source = invoke(Metadata.SUGGESTION_CONTEXT_FROM, null,
                context.get(BukkitCommandContextKeys.BUKKIT_COMMAND_SENDER), nativeSender);
        if (this.bypassSelectorPermissions) {
            source = withSelectorPermissionOverride(Metadata.SUGGESTION_CONTEXT, source);
        }
        final ArgumentType<T> bound = bind(this.nativeType.get(), this.parse, null, source, Metadata.PARSE_WITH_CONTEXT);
        return new WrappedBrigadierParser<C, T>(() -> bound).suggestionsFuture(context, input);
    }

    @Override
    public SuggestionProvider<C> suggestionProvider() {
        return this;
    }

    static Object withSelectorPermissionOverride(final Class<?> contextInterface, final Object delegate) {
        return Proxy.newProxyInstance(contextInterface.getClassLoader(), new Class<?>[]{contextInterface}, (proxy, method, args) -> {
            if (method.getName().equals("allowsSelectors") && method.getParameterCount() == 0) {
                return true;
            }
            if (method.getReturnType() == boolean.class && args != null
                    && ((method.getName().equals("hasPermission") && args.length == 2)
                    || (method.getName().equals("hasBukkitPermission") && args.length == 1))
                    && "minecraft.command.selector".equals(args[args.length - 1])) {
                return true;
            }
            try {
                return method.invoke(delegate, args);
            } catch (final InvocationTargetException ex) {
                throw ex.getCause();
            }
        });
    }

    static <T> ArgumentType<T> bind(
            final ArgumentType<T> original,
            final @Nullable ParseFunction<T> parse,
            final @Nullable Object parseContext,
            final @Nullable Object suggestionSource,
            final Method parseWithContext
    ) {
        return new ArgumentType<T>() {
            @Override
            @SuppressWarnings("unchecked")
            public T parse(final StringReader reader) throws CommandSyntaxException {
                if (parse != null) {
                    return parse.apply(original, reader);
                }
                try {
                    return (T) parseWithContext.invoke(original, reader, parseContext);
                } catch (final InvocationTargetException ex) {
                    if (ex.getCause() instanceof CommandSyntaxException) {
                        throw (CommandSyntaxException) ex.getCause();
                    }
                    throw failure(ex.getCause());
                } catch (final ReflectiveOperationException ex) {
                    throw failure(ex);
                }
            }

            @Override
            public <S> CompletableFuture<Suggestions> listSuggestions(
                    final com.mojang.brigadier.context.CommandContext<S> context, final SuggestionsBuilder builder
            ) {
                // copyFor retains Brigadier input, parsed arguments, nodes and range.
                @SuppressWarnings("unchecked")
                final com.mojang.brigadier.context.CommandContext<Object> adapted =
                        (com.mojang.brigadier.context.CommandContext<Object>) (Object) context;
                return original.listSuggestions(adapted.copyFor(suggestionSource), builder);
            }

            @Override
            public Collection<String> getExamples() {
                return original.getExamples();
            }
        };
    }

    private static Object invoke(final Method method, final @Nullable Object receiver, final Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (final InvocationTargetException ex) {
            throw failure(ex.getCause());
        } catch (final ReflectiveOperationException ex) {
            throw failure(ex);
        }
    }

    private static RuntimeException failure(final Throwable cause) {
        if (cause instanceof RuntimeException) {
            return (RuntimeException) cause;
        }
        if (cause instanceof Error) {
            throw (Error) cause;
        }
        return new IllegalStateException("Unable to bind Bukkit native argument context", cause);
    }

    // Loaded only after the serializable-argument capability has been activated.
    private static final class Metadata {
        private static final Class<?> SUGGESTION_CONTEXT;
        private static final Method PARSE_CONTEXT_OF;
        private static final Method SUGGESTION_CONTEXT_FROM;
        private static final Method PARSE_WITH_CONTEXT;

        static {
            try {
                final Class<?> stack = Class.forName("net.minecraft.commands.CommandSourceStack");
                SUGGESTION_CONTEXT = Class.forName("net.minecraft.commands.suggestions.SuggestionContext");
                PARSE_CONTEXT_OF = Class.forName("net.minecraft.commands.ParseContext").getMethod("of", stack);
                SUGGESTION_CONTEXT_FROM = Class.forName(
                        "io.papermc.paper.command.brigadier.CommandSourceStackSuggestionContext"
                ).getMethod("from", CommandSender.class, stack);
                PARSE_WITH_CONTEXT = ArgumentType.class.getMethod("parse", StringReader.class, Object.class);
            } catch (final ReflectiveOperationException ex) {
                throw new ExceptionInInitializerError(ex);
            }
        }
    }
}
