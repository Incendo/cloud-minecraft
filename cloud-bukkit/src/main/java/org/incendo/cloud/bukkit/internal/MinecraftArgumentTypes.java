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
import com.google.common.collect.ImmutableMap;
import com.mojang.brigadier.arguments.ArgumentType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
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
    private static final Class<?> SERIALIZABLE_ARGUMENT =
            CraftBukkitReflection.findMCClass("commands.arguments.SerializableArgument");

    static {
        if (usesSerializableArguments()) {
            ARGUMENT_TYPE_GETTER = new SerializableArgumentTypeGetter();
        } else if (CraftBukkitReflection.classExists("org.bukkit.entity.Warden")) {
            ARGUMENT_TYPE_GETTER = new ArgumentTypeGetterImpl(); // 1.19+
        } else {
            ARGUMENT_TYPE_GETTER = new LegacyArgumentTypeGetter(); // 1.13-1.18.2
        }
    }

    /**
     * Gets a registered argument type class by key.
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

    /**
     * Checks which native argument model is available.
     *
     * @return whether native arguments require a serializable-argument Brigadier wrapper
     */
    public static boolean usesSerializableArguments() {
        return SERIALIZABLE_ARGUMENT != null;
    }

    /**
     * Creates a simple argument, preserving singleton identity on the serializable model.
     *
     * @param nativeClass native argument class
     * @param <T> result type
     * @return Brigadier argument
     * @throws ReflectiveOperationException if construction fails
     */
    public static <T> ArgumentType<T> createSimple(final Class<?> nativeClass) throws ReflectiveOperationException {
        if (usesSerializableArguments()) {
            return toBrigadier(nativeClass.getField("INSTANCE").get(null));
        }
        final Constructor<?> constructor = nativeClass.getDeclaredConstructors()[0];
        final Object[] args = constructor.getParameterCount() == 1
                ? new Object[]{CommandBuildContextSupplier.commandBuildContext()}
                : new Object[]{};
        return toBrigadier(constructor.newInstance(args));
    }

    /**
     * Constructs and wraps a parameterized native argument.
     *
     * @param nativeClass native argument class
     * @param parameterTypes exact constructor parameter types
     * @param args constructor arguments
     * @param <T> result type
     * @return Brigadier argument
     * @throws ReflectiveOperationException if construction fails
     */
    public static <T> ArgumentType<T> construct(
            final Class<?> nativeClass,
            final Class<?>[] parameterTypes,
            final Object... args
    ) throws ReflectiveOperationException {
        final Constructor<?> constructor = nativeClass.getDeclaredConstructor(parameterTypes);
        constructor.setAccessible(true);
        return toBrigadier(constructor.newInstance(args));
    }

    /**
     * Wraps a native argument for Brigadier.
     *
     * @param argument native or Brigadier argument
     * @param <T> result type
     * @return Brigadier argument, unchanged if already compatible
     * @throws ReflectiveOperationException if wrapping fails
     */
    @SuppressWarnings("unchecked")
    public static <T> ArgumentType<T> toBrigadier(final Object argument) throws ReflectiveOperationException {
        if (argument instanceof ArgumentType<?>) {
            return (ArgumentType<T>) argument;
        }
        if (SERIALIZABLE_ARGUMENT == null || !SERIALIZABLE_ARGUMENT.isInstance(argument)) {
            throw new IllegalStateException("Not a Minecraft argument: " + argument.getClass().getName());
        }
        return (ArgumentType<T>) SerializableMethods.TO_BRIGADIER.invoke(argument);
    }

    /**
     * Retrieves the native argument from its Brigadier wrapper.
     *
     * @param argument Brigadier argument
     * @return underlying native argument
     * @throws ReflectiveOperationException if unwrapping fails
     */
    public static Object unwrap(final ArgumentType<?> argument) throws ReflectiveOperationException {
        if (!usesSerializableArguments()) {
            return argument;
        }
        return SerializableMethods.UNWRAP.invoke(null, argument);
    }

    private static final class SerializableMethods {

        private static final Method TO_BRIGADIER;
        private static final Method UNWRAP;

        static {
            try {
                TO_BRIGADIER = SERIALIZABLE_ARGUMENT.getMethod("toBrigadier");
                UNWRAP = SERIALIZABLE_ARGUMENT.getMethod("unwrapOrThrow", ArgumentType.class);
            } catch (final ReflectiveOperationException ex) {
                throw new ExceptionInInitializerError(ex);
            }
        }
    }

    private static final class SerializableArgumentTypeGetter implements ArgumentTypeGetter {

        private final Map<NamespacedKey, Class<?>> classes;

        private SerializableArgumentTypeGetter() {
            this(CraftBukkitReflection::needMCClass);
        }

        private SerializableArgumentTypeGetter(final Function<String, Class<?>> resolver) {
            this.classes = ImmutableMap.<NamespacedKey, Class<?>>builder()
                    .put(NamespacedKey.minecraft("uuid"), resolver.apply("commands.arguments.UuidArgument"))
                    .put(NamespacedKey.minecraft("resource_location"), resolver.apply("commands.arguments.IdentifierArgument"))
                    .put(NamespacedKey.minecraft("item_stack"), resolver.apply("commands.arguments.item.ItemArgument"))
                    .put(NamespacedKey.minecraft("item_predicate"), resolver.apply("commands.arguments.item.ItemPredicateArgument"))
                    .put(NamespacedKey.minecraft("block_predicate"), resolver.apply("commands.arguments.blocks.BlockPredicateArgument"))
                    .put(NamespacedKey.minecraft("entity"), resolver.apply("commands.arguments.EntityArgument"))
                    .put(NamespacedKey.minecraft("vec2"), resolver.apply("commands.arguments.coordinates.Vec2Argument"))
                    .put(NamespacedKey.minecraft("vec3"), resolver.apply("commands.arguments.coordinates.Vec3Argument"))
                    .put(NamespacedKey.minecraft("resource"), resolver.apply("commands.arguments.ResourceArgument"))
                    .put(NamespacedKey.minecraft("message"), resolver.apply("commands.arguments.MessageArgument"))
                    .build();
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Class<? extends ArgumentType<?>> getClassByKey(final @NonNull NamespacedKey key) {
            final Class<?> argumentClass = this.classes.get(key);
            if (argumentClass == null) {
                throw new IllegalArgumentException(key.toString());
            }
            // Preserve the public signature: 26.4 native classes implement SerializableArgument instead.
            // All internal construction must pass through toBrigadier before treating an instance as ArgumentType.
            return (Class) argumentClass;
        }
    }

    private interface ArgumentTypeGetter {

        Class<? extends ArgumentType<?>> getClassByKey(@NonNull NamespacedKey key) throws IllegalArgumentException;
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
