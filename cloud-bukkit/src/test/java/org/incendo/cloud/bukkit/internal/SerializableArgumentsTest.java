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

import com.mojang.brigadier.arguments.ArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.incendo.cloud.brigadier.parser.WrappedBrigadierParser;
import org.incendo.cloud.bukkit.util.ServerTest;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.junit.jupiter.api.Test;

import static com.google.common.truth.Truth.assertThat;

/**
 * Tests Minecraft 26.4+ argument support against stubs of the relevant Minecraft classes.
 */
class SerializableArgumentsTest extends ServerTest {

    @Test
    void convertsToArgumentType() throws Exception {
        final ArgumentType<Object> type = createUuidArgument();
        assertThat(type).isInstanceOf(SerializableArgument.BrigadierWrapper.class);
        assertThat(SerializableArguments.unwrap(type)).isSameInstanceAs(UuidArgument.INSTANCE);
    }

    @Test
    void parsesOutsideOfMinecraftCommandParse() throws Exception {
        final ArgumentType<Object> type = createUuidArgument();
        final UUID uuid = UUID.randomUUID();
        this.commandContext().store(
                WrappedBrigadierParser.COMMAND_CONTEXT_BRIGADIER_NATIVE_SENDER,
                new CommandSourceStack()
        );

        final ArgumentParseResult<Object> result = SerializableArguments.<CommandSender>parser(() -> type, null)
                .parseFuture(this.commandContext(), CommandInput.of(uuid.toString()))
                .join();

        assertThat(result.parsedValue()).hasValue(uuid);
    }

    @Test
    void suggestsForNonPlayersWithoutPaper() {
        assertThat(this.suggestEntities(new CommandSourceStack())).containsExactly("Alice", "Bob");
    }

    @Test
    void suggestsForPlayersWithoutPaper() {
        assertThat(this.suggestEntities(new CommandSourceStack(new ServerPlayer()))).containsExactly("VisibleToPlayer");
    }

    @Test
    void suggestionsRespectSelectorPermissionBypass() {
        final CommandSourceStack console = new CommandSourceStack();
        console.bypassSelectorPermissions = true;
        final CommandSourceStack player = new CommandSourceStack(new ServerPlayer());
        player.bypassSelectorPermissions = true;

        // Only the selector permission is granted
        assertThat(this.suggestEntities(console)).containsExactly("Alice", "Bob", "@vanilla", "@paper");
        assertThat(this.suggestEntities(player)).containsExactly("VisibleToPlayer", "@vanilla", "@paper");
    }

    private List<String> suggestEntities(final CommandSourceStack source) {
        this.commandContext().store(WrappedBrigadierParser.COMMAND_CONTEXT_BRIGADIER_NATIVE_SENDER, source);
        final List<String> suggestions = new ArrayList<>();
        SerializableArguments.<CommandSender>parser(SerializableArgumentsTest::createEntityArgument, null)
                .suggestionProvider()
                .suggestionsFuture(this.commandContext(), CommandInput.empty())
                .join()
                .forEach(suggestion -> suggestions.add(suggestion.suggestion()));
        return suggestions;
    }

    private static ArgumentType<Object> createEntityArgument() {
        try {
            return SerializableArguments.newArgumentType(
                    MinecraftArgumentTypes.getClassByKey(NamespacedKey.minecraft("entity")).getDeclaredConstructors()[0],
                    false,
                    false
            );
        } catch (final ReflectiveOperationException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static ArgumentType<Object> createUuidArgument() throws ReflectiveOperationException {
        return SerializableArguments.newArgumentType(
                MinecraftArgumentTypes.getClassByKey(NamespacedKey.minecraft("uuid")).getDeclaredConstructors()[0]
        );
    }
}
