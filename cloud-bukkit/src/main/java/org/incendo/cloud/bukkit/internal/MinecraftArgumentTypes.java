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

import com.google.common.base.Suppliers;
import com.mojang.brigadier.arguments.ArgumentType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.apiguardian.api.API;
import org.bukkit.NamespacedKey;
import org.checkerframework.checker.nullness.qual.NonNull;

/**
 * A registry of the {@link ArgumentType}s provided by Minecraft.
 */
@API(status = API.Status.INTERNAL, consumers = "org.incendo.cloud.*")
public final class MinecraftArgumentTypes {

    private MinecraftArgumentTypes() {
    }

    private static final ArgumentTypeGetter ARGUMENT_TYPE_GETTER;

    static {
        if (CraftBukkitReflection.findMCClass("commands.arguments.SerializableArgument") != null
                && CraftBukkitReflection.findMCClass("commands.synchronization.ArgumentTypeInfos") == null) {
            ARGUMENT_TYPE_GETTER = new SerializableArgumentGetter(); // 26.4+
        } else if (CraftBukkitReflection.classExists("org.bukkit.entity.Warden")) {
            ARGUMENT_TYPE_GETTER = new ArgumentTypeGetterImpl(); // 1.19-26.3
        } else {
            ARGUMENT_TYPE_GETTER = new LegacyArgumentTypeGetter(); // 1.13-1.18.2
        }
    }

    /**
     * Gets a registered argument type class by key.
     *
     * <p>On Minecraft 26.4+ the returned class is a {@code SerializableArgument} and not actually an {@link ArgumentType}.
     * Use {@link SerializableArguments#newArgumentType(Constructor, Object...)} to create instances on any version.</p>
     *
     * @param key the key
     * @return the returned argument type class
     * @throws IllegalArgumentException if no such argument is registered
     */
    public static Class<? extends ArgumentType<?>> getClassByKey(
            final @NonNull NamespacedKey key
    ) throws IllegalArgumentException {
        return ARGUMENT_TYPE_GETTER.getClassByKey(key);
    }

    private interface ArgumentTypeGetter {

        Class<? extends ArgumentType<?>> getClassByKey(@NonNull NamespacedKey key) throws IllegalArgumentException;
    }

    /**
     * The argument type registry has no reference to the argument classes on 26.4+, so the ones used by Cloud are listed here.
     */
    @SuppressWarnings("unchecked")
    private static final class SerializableArgumentGetter implements ArgumentTypeGetter {

        private static final Map<String, String> CLASS_NAMES = new HashMap<>();

        static {
            CLASS_NAMES.put("block_predicate", "blocks.BlockPredicateArgument");
            CLASS_NAMES.put("entity", "EntityArgument");
            CLASS_NAMES.put("item_predicate", "item.ItemPredicateArgument");
            CLASS_NAMES.put("item_stack", "item.ItemArgument");
            CLASS_NAMES.put("message", "MessageArgument");
            CLASS_NAMES.put("resource_key", "ResourceArgument"); // resource_key was merged into resource
            CLASS_NAMES.put("resource_location", "IdentifierArgument");
            CLASS_NAMES.put("uuid", "UuidArgument");
            CLASS_NAMES.put("vec2", "coordinates.Vec2Argument");
            CLASS_NAMES.put("vec3", "coordinates.Vec3Argument");
        }

        @Override
        public Class<? extends ArgumentType<?>> getClassByKey(final @NonNull NamespacedKey key) throws IllegalArgumentException {
            final String className = key.getNamespace().equals(NamespacedKey.MINECRAFT) ? CLASS_NAMES.get(key.getKey()) : null;
            final Class<?> argumentClass = className == null
                    ? null
                    : CraftBukkitReflection.findMCClass("commands.arguments." + className);
            if (argumentClass == null) {
                throw new IllegalArgumentException(key.toString());
            }
            return (Class<? extends ArgumentType<?>>) argumentClass;
        }
    }

    @SuppressWarnings("unchecked")
    private static final class ArgumentTypeGetterImpl implements MinecraftArgumentTypes.ArgumentTypeGetter {

        private final Supplier<Object> argumentRegistry;
        private final Map<?, ?> byClassMap;

        private ArgumentTypeGetterImpl() {
            this.argumentRegistry = Suppliers.memoize(() -> RegistryReflection.builtInRegistryByName("command_argument_type"));
            try {
                final Field declaredField = CraftBukkitReflection.needMCClass("commands.synchronization.ArgumentTypeInfos")
                        .getDeclaredFields()[0];
                declaredField.setAccessible(true);
                this.byClassMap = (Map<?, ?>) declaredField.get(null);
            } catch (final ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }

        @Override
        public Class<? extends ArgumentType<?>> getClassByKey(final @NonNull NamespacedKey key) throws IllegalArgumentException {
            final Object argTypeInfo = RegistryReflection.get(this.argumentRegistry.get(), key.getNamespace() + ":" + key.getKey());
            for (final Map.Entry<?, ?> entry : this.byClassMap.entrySet()) {
                if (entry.getValue() == argTypeInfo) {
                    return (Class<? extends ArgumentType<?>>) entry.getKey();
                }
            }
            throw new IllegalArgumentException(key.toString());
        }
    }

    @SuppressWarnings("unchecked")
    private static final class LegacyArgumentTypeGetter implements ArgumentTypeGetter {

        private static final Constructor<?> MINECRAFT_KEY_CONSTRUCTOR;
        private static final Method ARGUMENT_REGISTRY_GET_BY_KEY_METHOD;
        private static final Field BY_CLASS_MAP_FIELD;

        static {
            try {
                final Class<?> minecraftKey;
                final Class<?> argumentRegistry;

                if (CraftBukkitReflection.findMCClass("resources.ResourceLocation") != null) {
                    minecraftKey = CraftBukkitReflection.needMCClass("resources.ResourceLocation");
                    argumentRegistry = CraftBukkitReflection.needMCClass("commands.synchronization.ArgumentTypes");
                } else {
                    minecraftKey = CraftBukkitReflection.needNMSClassOrElse(
                            "MinecraftKey",
                            "net.minecraft.resources.MinecraftKey"
                    );
                    argumentRegistry = CraftBukkitReflection.needNMSClassOrElse(
                            "ArgumentRegistry",
                            "net.minecraft.commands.synchronization.ArgumentRegistry"
                    );
                }

                MINECRAFT_KEY_CONSTRUCTOR = minecraftKey.getConstructor(String.class, String.class);
                MINECRAFT_KEY_CONSTRUCTOR.setAccessible(true);

                ARGUMENT_REGISTRY_GET_BY_KEY_METHOD = Arrays.stream(argumentRegistry.getDeclaredMethods())
                        .filter(method -> method.getParameterCount() == 1)
                        .filter(method -> minecraftKey.equals(method.getParameterTypes()[0]))
                        .findFirst().orElseThrow(NoSuchMethodException::new);
                ARGUMENT_REGISTRY_GET_BY_KEY_METHOD.setAccessible(true);

                BY_CLASS_MAP_FIELD = Arrays.stream(argumentRegistry.getDeclaredFields())
                        .filter(field -> Modifier.isStatic(field.getModifiers()))
                        .filter(field -> field.getType().equals(Map.class))
                        .filter(field -> {
                            final ParameterizedType parameterizedType = (ParameterizedType) field.getGenericType();
                            final Type param = parameterizedType.getActualTypeArguments()[0];
                            if (!(param instanceof ParameterizedType)) {
                                return false;
                            }
                            return ((ParameterizedType) param).getRawType().equals(Class.class);
                        })
                        .findFirst()
                        .orElseThrow(NoSuchFieldException::new);
                BY_CLASS_MAP_FIELD.setAccessible(true);
            } catch (final ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        @Override
        public Class<? extends ArgumentType<?>> getClassByKey(final @NonNull NamespacedKey key) throws IllegalArgumentException {
            try {
                Object minecraftKey = MINECRAFT_KEY_CONSTRUCTOR.newInstance(key.getNamespace(), key.getKey());
                Object entry = ARGUMENT_REGISTRY_GET_BY_KEY_METHOD.invoke(null, minecraftKey);
                if (entry == null) {
                    throw new IllegalArgumentException(key.toString());
                }

                final Map<Class<?>, Object> map = (Map<Class<?>, Object>) BY_CLASS_MAP_FIELD.get(null);
                for (final Map.Entry<Class<?>, Object> mapEntry : map.entrySet()) {
                    if (mapEntry.getValue() == entry) {
                        return (Class<? extends ArgumentType<?>>) mapEntry.getKey();
                    }
                }
                throw new IllegalArgumentException(key.toString());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
