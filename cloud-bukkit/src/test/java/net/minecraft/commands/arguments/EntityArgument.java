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
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.permissions.Permissions;

/**
 * Stub of the Minecraft 26.4 class.
 */
public final class EntityArgument implements SerializableArgument<String> {

    /**
     * Creates an argument.
     *
     * @param single      whether to accept a single entity only
     * @param playersOnly whether to accept players only
     */
    public EntityArgument(final boolean single, final boolean playersOnly) {
    }

    @Override
    public String parse(final StringReader reader, final ParseContext context) {
        return reader.readUnquotedString();
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(
            final CommandContext<? extends SuggestionContext> context,
            final SuggestionsBuilder builder
    ) {
        final SuggestionContext source = context.getSource();
        source.onlinePlayerNames().forEach(builder::suggest);
        if (source.allowsSelectors()) {
            builder.suggest("@vanilla");
        }
        if (source.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS, "minecraft.command.selector")) {
            builder.suggest("@paper");
        }
        if (source.hasPermission(new Object(), "minecraft.command.other")) {
            builder.suggest("other");
        }
        return builder.buildFuture();
    }
}
