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

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MinecraftArgumentTypesTest {

    @Test
    @SuppressWarnings("deprecation")
    void serializableArgumentsResolveClassesOnce() throws ReflectiveOperationException {
        final Map<String, String> expected = expectedClassNames();
        final Class<?>[] resolved = {
                String.class, Integer.class, Long.class, Double.class, Float.class,
                Boolean.class, Byte.class, Short.class, Character.class, Object.class
        };
        final Map<String, Class<?>> classes = new LinkedHashMap<>();
        int index = 0;
        for (final String name : expected.values()) {
            classes.put(name, resolved[index++]);
        }
        final AtomicInteger resolutions = new AtomicInteger();
        final Function<String, Class<?>> resolver = name -> {
            resolutions.incrementAndGet();
            return classes.get(name);
        };
        // Instantiate only the nested getter, without initializing Bukkit reflection or requiring a server.
        final Class<?> getter = Class.forName(MinecraftArgumentTypes.class.getName() + "$SerializableArgumentTypeGetter");
        final Constructor<?> constructor = getter.getDeclaredConstructor(Function.class);
        constructor.setAccessible(true);
        final Object instance = constructor.newInstance(resolver);
        final Method lookup = getter.getDeclaredMethod("getClassByKey", NamespacedKey.class);
        lookup.setAccessible(true);
        assertEquals(10, resolutions.get());
        for (int repeat = 0; repeat < 2; repeat++) {
            for (final Map.Entry<String, String> entry : expected.entrySet()) {
                assertSame(classes.get(entry.getValue()), lookup.invoke(instance, NamespacedKey.minecraft(entry.getKey())));
            }
        }
        for (final NamespacedKey key : new NamespacedKey[]{
                NamespacedKey.minecraft("unknown"), new NamespacedKey("other", "message")
        }) {
            final InvocationTargetException exception = assertThrows(
                    InvocationTargetException.class,
                    () -> lookup.invoke(instance, key)
            );
            assertInstanceOf(IllegalArgumentException.class, exception.getCause());
            assertEquals(key.toString(), exception.getCause().getMessage());
        }
        assertEquals(10, resolutions.get());
    }

    private static Map<String, String> expectedClassNames() {
        final Map<String, String> expected = new LinkedHashMap<>();
        expected.put("uuid", "commands.arguments.UuidArgument");
        expected.put("resource_location", "commands.arguments.IdentifierArgument");
        expected.put("item_stack", "commands.arguments.item.ItemArgument");
        expected.put("item_predicate", "commands.arguments.item.ItemPredicateArgument");
        expected.put("block_predicate", "commands.arguments.blocks.BlockPredicateArgument");
        expected.put("entity", "commands.arguments.EntityArgument");
        expected.put("vec2", "commands.arguments.coordinates.Vec2Argument");
        expected.put("vec3", "commands.arguments.coordinates.Vec3Argument");
        expected.put("resource", "commands.arguments.ResourceArgument");
        expected.put("message", "commands.arguments.MessageArgument");
        return expected;
    }
}
