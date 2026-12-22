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

import net.minecraft.commands.arguments.UuidArgument;
import org.bukkit.NamespacedKey;
import org.incendo.cloud.bukkit.util.ServerTest;
import org.junit.jupiter.api.Test;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests argument class lookup on Minecraft 26.4+, against stubs of the relevant Minecraft classes.
 */
class MinecraftArgumentTypesTest extends ServerTest {

    @Test
    void resolvesArgumentClass() {
        final Class<?> argumentClass = MinecraftArgumentTypes.getClassByKey(NamespacedKey.minecraft("uuid"));
        assertThat(argumentClass).isEqualTo(UuidArgument.class);
    }

    @Test
    void unknownArgumentThrows() {
        // BukkitBrigadierMapper relies on this to detect 1.19.3+
        assertThrows(
                IllegalArgumentException.class,
                () -> MinecraftArgumentTypes.getClassByKey(NamespacedKey.minecraft("item_enchantment"))
        );
    }
}
