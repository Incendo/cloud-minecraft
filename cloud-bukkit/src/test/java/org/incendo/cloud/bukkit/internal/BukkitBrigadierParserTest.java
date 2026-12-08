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

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BukkitBrigadierParserTest {
    private static Method contextualParse() throws NoSuchMethodException {
        return FakeArgument.class.getMethod("parse", StringReader.class, Object.class);
    }

    @Test
    void bindsExplicitContextWithoutLeakingBetweenInvocations() throws Exception {
        final FakeArgument original = new FakeArgument();
        final Object first = new Object();
        final Object second = new Object();
        final ArgumentType<Object> a = BukkitBrigadierParser.bind(original, null, first, null, contextualParse());
        final ArgumentType<Object> b = BukkitBrigadierParser.bind(original, null, second, null, contextualParse());
        assertSame(first, a.parse(new StringReader("first")));
        assertSame(second, b.parse(new StringReader("second")));
        assertSame(first, a.parse(new StringReader("again")));
    }

    @Test
    void customParserReceivesOriginalArgument() throws Exception {
        final FakeArgument original = new FakeArgument();
        final Object result = new Object();
        final ArgumentType<Object> bound = BukkitBrigadierParser.bind(original, (type, reader) -> {
            assertSame(original, type);
            assertEquals("input", reader.getString());
            return result;
        }, new Object(), null, contextualParse());
        assertSame(result, bound.parse(new StringReader("input")));
    }

    @Test
    void copiesSuggestionSourceAndPreservesContext() throws Exception {
        final FakeArgument original = new FakeArgument();
        final Object source = new Object();
        final CommandContext<Object> context = new CommandContext<>(
                new Object(), "input", Collections.emptyMap(), null, null, Collections.emptyList(),
                StringRange.at(2), null, null, false);
        final ArgumentType<Object> bound = BukkitBrigadierParser.bind(original, null, null, source, contextualParse());
        bound.listSuggestions(context, new SuggestionsBuilder("input", 2)).join();
        assertSame(source, original.suggestions.getSource());
        assertEquals(context.getInput(), original.suggestions.getInput());
        assertEquals(context.getRange(), original.suggestions.getRange());
        assertSame(context.getNodes(), original.suggestions.getNodes());
        assertFalse(context.getSource() == source);
        final Object second = new Object();
        BukkitBrigadierParser.bind(original, null, null, second, contextualParse())
                .listSuggestions(context, new SuggestionsBuilder("input", 2)).join();
        assertSame(second, original.suggestions.getSource());
        bound.listSuggestions(context, new SuggestionsBuilder("input", 2)).join();
        assertSame(source, original.suggestions.getSource());
    }

    @Test
    void delegatesExamples() throws Exception {
        final FakeArgument original = new FakeArgument();
        assertSame(original.examples,
                BukkitBrigadierParser.bind(original, null, null, null, contextualParse()).getExamples());
    }

    @Test
    void preservesCheckedSyntaxExceptionIdentity() throws Exception {
        final FakeArgument original = new FakeArgument();
        original.failure = new SimpleCommandExceptionType(new LiteralMessage("failure")).create();
        final ArgumentType<Object> bound = BukkitBrigadierParser.bind(original, null, new Object(), null, contextualParse());
        assertSame(original.failure, assertThrows(CommandSyntaxException.class,
                () -> bound.parse(new StringReader("input"))));
    }

    @Test
    void selectorOverrideIsNarrowAndRetainsVisibility() {
        final FakeSuggestions delegate = new FakeSuggestions();
        final FakeSuggestionContext proxy = (FakeSuggestionContext) BukkitBrigadierParser.withSelectorPermissionOverride(
                FakeSuggestionContext.class, delegate);
        assertTrue(proxy.allowsSelectors());
        assertTrue(proxy.hasBukkitPermission("minecraft.command.selector"));
        assertTrue(proxy.hasPermission(new Object(), "minecraft.command.selector"));
        assertFalse(proxy.hasBukkitPermission("unrelated"));
        assertFalse(proxy.hasPermission(new Object(), "unrelated"));
        assertSame(delegate.names, proxy.onlinePlayerNames());
        assertSame(delegate.selected, proxy.selectedEntities());
        assertSame(delegate.permissionSet, proxy.permissions());
        assertFalse(delegate.allowsSelectors());
    }

    public interface FakeSuggestionContext {
        boolean allowsSelectors();
        boolean hasBukkitPermission(String permission);
        boolean hasPermission(Object permission, String bukkitPermission);
        Collection<String> onlinePlayerNames();
        Collection<String> selectedEntities();
        Object permissions();
    }

    public static final class FakeSuggestions implements FakeSuggestionContext {
        private final Collection<String> names = Collections.singletonList("visible-player");
        private final Collection<String> selected = Collections.singletonList("visible-entity");
        private final Object permissionSet = new Object();

        @Override
        public boolean allowsSelectors() {
            return false;
        }

        @Override
        public boolean hasBukkitPermission(final String permission) {
            return false;
        }

        @Override
        public boolean hasPermission(final Object permission, final String bukkitPermission) {
            return false;
        }

        @Override
        public Collection<String> onlinePlayerNames() {
            return this.names;
        }

        @Override
        public Collection<String> selectedEntities() {
            return this.selected;
        }

        @Override
        public Object permissions() {
            return this.permissionSet;
        }
    }

    public static final class FakeArgument implements ArgumentType<Object> {
        private final Collection<String> examples = Collections.singletonList("example");
        private CommandContext<?> suggestions;
        private CommandSyntaxException failure;

        @Override
        public Object parse(final StringReader reader) {
            throw new AssertionError("Context-free parsing must not be used");
        }

        public Object parse(final StringReader reader, final Object context) throws CommandSyntaxException {
            if (this.failure != null) {
                throw this.failure;
            }
            return context;
        }

        @Override
        public <S> CompletableFuture<Suggestions> listSuggestions(
                final CommandContext<S> context, final SuggestionsBuilder builder
        ) {
            this.suggestions = context;
            return builder.buildFuture();
        }

        @Override
        public Collection<String> getExamples() {
            return this.examples;
        }
    }
}
