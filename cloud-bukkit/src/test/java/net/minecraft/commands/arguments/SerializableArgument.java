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
package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;

/**
 * Stub of the Minecraft 26.4 class.
 *
 * @param <T> result type
 */
public interface SerializableArgument<T> {

    /**
     * Parses the argument.
     *
     * @param reader  reader
     * @param context context
     * @return the result
     * @throws CommandSyntaxException on failure
     */
    T parse(StringReader reader, ParseContext context) throws CommandSyntaxException;

    /**
     * Suggests values.
     *
     * @param context context
     * @param builder builder
     * @return the suggestions
     */
    default CompletableFuture<Suggestions> listSuggestions(
            final CommandContext<? extends SuggestionContext> context,
            final SuggestionsBuilder builder
    ) {
        return Suggestions.empty();
    }

    /**
     * Converts the argument.
     *
     * @return the converted argument
     */
    default ArgumentType<T> toBrigadier() {
        return new BrigadierWrapper<T>() {
            @Override
            public SerializableArgument<T> argument() {
                return SerializableArgument.this;
            }

            @Override
            public T parse(final StringReader reader) {
                throw new java.util.NoSuchElementException("No ongoing parse");
            }
        };
    }

    /**
     * Converted argument.
     *
     * @param <T> result type
     */
    interface BrigadierWrapper<T> extends ArgumentType<T> {

        /**
         * Returns the wrapped argument.
         *
         * @return the argument
         */
        SerializableArgument<T> argument();

        @Override
        @SuppressWarnings("unchecked")
        default <S> CompletableFuture<Suggestions> listSuggestions(
                final CommandContext<S> context,
                final SuggestionsBuilder builder
        ) {
            if (context.getSource() instanceof SuggestionContext) {
                return this.argument().listSuggestions((CommandContext<? extends SuggestionContext>) context, builder);
            }
            throw new UnsupportedOperationException(String.valueOf(context.getSource()));
        }
    }
}
