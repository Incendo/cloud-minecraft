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

import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinecraftArgumentTypesTest {

    @Test
    void serializableArgumentsIncludeSignedMessageMapping() throws ReflectiveOperationException {
        // Inspect the mapping without initializing Bukkit reflection or requiring a running server.
        final Class<?> getter = Class.forName(MinecraftArgumentTypes.class.getName() + "$SerializableArgumentTypeGetter");
        final Field field = getter.getDeclaredField("CLASSES");
        field.setAccessible(true);
        final Map<?, ?> classes = (Map<?, ?>) field.get(null);
        for (final String key : new String[]{
                "uuid", "resource_location", "item_stack", "item_predicate", "block_predicate",
                "entity", "vec2", "vec3", "resource", "message"
        }) {
            assertTrue(classes.containsKey(key), key);
        }
        assertEquals("commands.arguments.MessageArgument", classes.get("message"));
    }
}
