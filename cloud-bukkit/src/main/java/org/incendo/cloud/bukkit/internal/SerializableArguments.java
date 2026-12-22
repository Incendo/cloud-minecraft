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
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.apiguardian.api.API;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.incendo.cloud.brigadier.parser.WrappedBrigadierParser;
import org.incendo.cloud.brigadier.parser.WrappedBrigadierParser.ParseFunction;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;

/**
 * Support for Minecraft 26.4+, where Minecraft's arguments are {@code SerializableArgument}s which need to be converted to
 * {@link ArgumentType}s, instead of implementing {@link ArgumentType} directly.
 *
 * <p>On older versions everything in this class passes through to the {@link ArgumentType}.</p>
 *
 * <p>This is not API, and as such, may break, change, or be removed without any notice.</p>
 */
@API(status = API.Status.INTERNAL, consumers = "org.incendo.cloud.*")
public final class SerializableArguments {

    private static final @Nullable Class<?> SERIALIZABLE_ARGUMENT_CLASS =
            CraftBukkitReflection.findMCClass("commands.arguments.SerializableArgument");

    private SerializableArguments() {
    }

    /**
     * Gets an instance of a Minecraft argument, converting it to an {@link ArgumentType} if needed.
     *
     * @param <T>         argument result type
     * @param constructor constructor of the argument class
     * @param args        constructor arguments
     * @return the argument type
     * @throws ReflectiveOperationException on reflection error
     */
    @SuppressWarnings("unchecked")
    public static <T> @NonNull ArgumentType<T> newArgumentType(
            final @NonNull Constructor<?> constructor,
            final @NonNull Object... args
    ) throws ReflectiveOperationException {
        constructor.setAccessible(true);
        final Class<?> argumentClass = constructor.getDeclaringClass();
        if (SERIALIZABLE_ARGUMENT_CLASS == null || !SERIALIZABLE_ARGUMENT_CLASS.isAssignableFrom(argumentClass)) {
            return (ArgumentType<T>) constructor.newInstance(args);
        }
        // Arguments without parameters are singletons, any other instance would fail to be encoded when sent to clients
        final Object argument = args.length == 0
                ? argumentClass.getField("INSTANCE").get(null)
                : constructor.newInstance(args);
        return (ArgumentType<T>) Reflection.TO_BRIGADIER_METHOD.invoke(argument);
    }

    /**
     * Returns the Minecraft argument backing the {@code argumentType}, or the {@code argumentType} itself if it isn't
     * a converted argument.
     *
     * @param argumentType argument type
     * @return the Minecraft argument
     */
    public static @NonNull Object unwrap(final @NonNull ArgumentType<?> argumentType) {
        if (SERIALIZABLE_ARGUMENT_CLASS == null || !Reflection.BRIGADIER_WRAPPER_CLASS.isInstance(argumentType)) {
            return argumentType;
        }
        try {
            return Reflection.ARGUMENT_METHOD.invoke(argumentType);
        } catch (final ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Creates a parser delegating to a Minecraft argument.
     *
     * @param <C>           command sender type
     * @param argumentType  argument type supplier
     * @param parseFunction special parse function, or {@code null} to use the default
     * @return the parser
     */
    public static <C> @NonNull ArgumentParser<C, Object> parser(
            final @NonNull Supplier<ArgumentType<Object>> argumentType,
            final @Nullable ParseFunction<Object> parseFunction
    ) {
        if (SERIALIZABLE_ARGUMENT_CLASS == null) {
            return new WrappedBrigadierParser<>(argumentType, parseFunction);
        }
        return new SerializableArgumentParser<>(argumentType, parseFunction);
    }

    /**
     * Converted arguments only accept Minecraft's {@code ParseContext} and {@code SuggestionContext} as the source, and will
     * otherwise attempt to use the context of the ongoing Minecraft command parse, which there is none of when Cloud is parsing.
     */
    private static final class SerializableArgumentParser<C> implements ArgumentParser<C, Object>, SuggestionProvider<C> {

        private final Supplier<ArgumentType<Object>> argumentType;
        private final @Nullable ParseFunction<Object> parseFunction;
        private final WrappedBrigadierParser<C, Object> suggestionParser;

        SerializableArgumentParser(
                final Supplier<ArgumentType<Object>> argumentType,
                final @Nullable ParseFunction<Object> parseFunction
        ) {
            this.argumentType = argumentType;
            this.parseFunction = parseFunction;
            this.suggestionParser = new WrappedBrigadierParser<>(() -> new SuggestingArgumentType(argumentType.get()));
        }

        @Override
        public @NonNull ArgumentParseResult<@NonNull Object> parse(
                final org.incendo.cloud.context.@NonNull CommandContext<@NonNull C> commandContext,
                final @NonNull CommandInput commandInput
        ) {
            final ParseFunction<Object> function = this.parseFunction != null
                    ? this.parseFunction
                    : (type, reader) -> parseWithSource(
                            type,
                            reader,
                            commandContext.get(WrappedBrigadierParser.COMMAND_CONTEXT_BRIGADIER_NATIVE_SENDER)
                    );
            return new WrappedBrigadierParser<C, Object>(this.argumentType, function).parse(commandContext, commandInput);
        }

        @Override
        public @NonNull CompletableFuture<? extends @NonNull Iterable<? extends @NonNull Suggestion>> suggestionsFuture(
                final org.incendo.cloud.context.@NonNull CommandContext<C> context,
                final @NonNull CommandInput input
        ) {
            return this.suggestionParser.suggestionsFuture(context, input);
        }

        private static Object parseWithSource(
                final ArgumentType<Object> type,
                final StringReader reader,
                final Object commandSourceStack
        ) throws CommandSyntaxException {
            try {
                final Object parseContext = Reflection.PARSE_CONTEXT_OF_METHOD.invoke(null, commandSourceStack);
                return Reflection.PARSE_METHOD.invoke(unwrap(type), reader, parseContext);
            } catch (final InvocationTargetException ex) {
                if (ex.getCause() instanceof CommandSyntaxException) {
                    throw (CommandSyntaxException) ex.getCause();
                }
                throw new RuntimeException(ex);
            } catch (final ReflectiveOperationException ex) {
                throw new RuntimeException(ex);
            }
        }
    }

    private static final class SuggestingArgumentType implements ArgumentType<Object> {

        private final ArgumentType<Object> argumentType;

        SuggestingArgumentType(final ArgumentType<Object> argumentType) {
            this.argumentType = argumentType;
        }

        @Override
        public Object parse(final StringReader reader) throws CommandSyntaxException {
            return this.argumentType.parse(reader);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <S> CompletableFuture<Suggestions> listSuggestions(
                final CommandContext<S> context,
                final SuggestionsBuilder builder
        ) {
            try {
                final Object suggestionContext = SuggestionContexts.create(context.getSource());
                return this.argumentType.listSuggestions(
                        ((CommandContext<Object>) context).copyFor(suggestionContext),
                        builder
                );
            } catch (final ReflectiveOperationException ex) {
                throw new RuntimeException(ex);
            }
        }
    }

    // Only initialized on 26.4+
    private static final class Reflection {

        private static final Class<?> COMMAND_SOURCE_STACK_CLASS = CraftBukkitReflection.needMCClass("commands.CommandSourceStack");
        private static final Class<?> PARSE_CONTEXT_CLASS = CraftBukkitReflection.needMCClass("commands.ParseContext");
        private static final Class<?> BRIGADIER_WRAPPER_CLASS =
                CraftBukkitReflection.needMCClass("commands.arguments.SerializableArgument$BrigadierWrapper");

        private static final Method TO_BRIGADIER_METHOD =
                CraftBukkitReflection.needMethod(SERIALIZABLE_ARGUMENT_CLASS, "toBrigadier");
        private static final Method PARSE_METHOD = CraftBukkitReflection.needMethod(
                SERIALIZABLE_ARGUMENT_CLASS, "parse", StringReader.class, PARSE_CONTEXT_CLASS);
        private static final Method ARGUMENT_METHOD = CraftBukkitReflection.needMethod(BRIGADIER_WRAPPER_CLASS, "argument");
        private static final Method PARSE_CONTEXT_OF_METHOD =
                CraftBukkitReflection.needMethod(PARSE_CONTEXT_CLASS, "of", COMMAND_SOURCE_STACK_CLASS);
    }
}
