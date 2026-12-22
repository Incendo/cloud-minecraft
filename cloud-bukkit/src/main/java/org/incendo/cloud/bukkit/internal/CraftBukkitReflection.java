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
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.apiguardian.api.API;
import org.bukkit.Bukkit;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Utilities for doing reflection on CraftBukkit, used by the cloud implementation.
 */
@API(status = API.Status.INTERNAL, consumers = "org.incendo.cloud.*")
@SuppressWarnings({"EmptyCatch", "ConstantValue"})
public final class CraftBukkitReflection {

    private static final String PREFIX_NMS = "net.minecraft.server";
    private static final String PREFIX_MC = "net.minecraft.";
    private static final String PREFIX_CRAFTBUKKIT = "org.bukkit.craftbukkit";
    private static final String CRAFT_SERVER = "CraftServer";
    private static final String CB_PKG_VERSION;
    public static final int MAJOR_REVISION;

    static {
        final Class<?> serverClass;
        if (Bukkit.getServer() == null) {
            // Paper plugin Bootstrapper 1.20.6+
            serverClass = needClass("org.bukkit.craftbukkit.CraftServer");
        } else {
            serverClass = Bukkit.getServer().getClass();
        }
        final String pkg = serverClass.getPackage().getName();
        final String nmsVersion = pkg.substring(pkg.lastIndexOf(".") + 1);
        if (!nmsVersion.contains("_")) {
            int fallbackVersion = -1;
            if (Bukkit.getServer() != null) {
                try {
                    final Method getMinecraftVersion = serverClass.getDeclaredMethod("getMinecraftVersion");
                    fallbackVersion = parseMajorRevision(getMinecraftVersion.invoke(Bukkit.getServer()).toString());
                } catch (final Exception ignored) {
                    // Spigot does not have CraftServer#getMinecraftVersion, and has no versioned package since 26.1
                    try {
                        fallbackVersion = parseMajorRevision(Bukkit.getBukkitVersion());
                    } catch (final Exception ignored1) {
                    }
                }
            } else {
                // Paper plugin bootstrapper 1.20.6+
                try {
                    final Class<?> sharedConstants = needClass("net.minecraft.SharedConstants");
                    final Method getCurrentVersion = sharedConstants.getDeclaredMethod("getCurrentVersion");
                    final Object currentVersion = getCurrentVersion.invoke(null);
                    Method getName = null;
                    try {
                        getName = currentVersion.getClass().getDeclaredMethod("getName");
                    } catch (final NoSuchMethodException ignored) {
                    }
                    if (getName == null) {
                        // ~1.21.6+
                        getName = currentVersion.getClass().getDeclaredMethod("name");
                    }
                    final String versionName = (String) getName.invoke(currentVersion);
                    try {
                        fallbackVersion = parseMajorRevision(versionName);
                    } catch (final Exception ignored) {
                    }
                } catch (final ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }
            MAJOR_REVISION = fallbackVersion;
        } else {
            MAJOR_REVISION = Integer.parseInt(nmsVersion.split("_")[1]);
        }
        String name = serverClass.getName();
        name = name.substring(PREFIX_CRAFTBUKKIT.length());
        name = name.substring(0, name.length() - CRAFT_SERVER.length());
        CB_PKG_VERSION = name;
    }

    private static int parseMajorRevision(final @NonNull String versionName) {
        final String[] components = versionName.split("\\.");
        if (components.length == 0) {
            throw new IllegalArgumentException("Empty version name");
        }
        // Version lines before 26.x use 1.<revision>.*, while 26.x+ uses <revision>.<minor>.*.
        final int major = Integer.parseInt(components[0]);
        return major == 1 && components.length > 1 ? Integer.parseInt(components[1]) : major;
    }

    @SafeVarargs
    public static <T> @Nullable T firstNonNullOrNull(
            final @Nullable T @NonNull... elements
    ) {
        for (final T element : elements) {
            if (element != null) {
                return element;
            }
        }
        return null;
    }

    @SafeVarargs
    @SuppressWarnings("varargs")
    public static <T> @NonNull T firstNonNullOrThrow(
            final @NonNull Supplier<@NonNull String> errorMessage,
            final @Nullable T @NonNull... elements
    ) {
        final @Nullable T t = firstNonNullOrNull(elements);
        if (t == null) {
            throw new IllegalArgumentException(errorMessage.get());
        }
        return t;
    }

    public static @NonNull Class<?> needNMSClassOrElse(
            final @NonNull String nms,
            final @NonNull String... classNames
    ) throws RuntimeException {
        final Class<?> nmsClass = findNMSClass(nms);
        if (nmsClass != null) {
            return nmsClass;
        }
        return firstNonNullOrThrow(
                () -> String.format(
                        "Cound't find the NMS class '%s', or any of the following fallbacks: %s",
                        nms,
                        Arrays.toString(classNames)
                ),
                Arrays.stream(classNames)
                        .map(CraftBukkitReflection::findClass)
                        .toArray(Class[]::new)
        );
    }

    public static @NonNull Class<?> needMCClass(final @NonNull String name) throws RuntimeException {
        return needClass(PREFIX_MC + name);
    }

    public static @NonNull Class<?> needNMSClass(final @NonNull String className) throws RuntimeException {
        return needClass(PREFIX_NMS + CB_PKG_VERSION + className);
    }

    public static @NonNull Class<?> needOBCClass(final @NonNull String className) throws RuntimeException {
        return needClass(PREFIX_CRAFTBUKKIT + CB_PKG_VERSION + className);
    }

    public static @Nullable Class<?> findMCClass(final @NonNull String name) throws RuntimeException {
        return findClass(PREFIX_MC + name);
    }

    public static @Nullable Class<?> findNMSClass(final @NonNull String className) throws RuntimeException {
        return findClass(PREFIX_NMS + CB_PKG_VERSION + className);
    }

    public static @Nullable Class<?> findOBCClass(final @NonNull String className) throws RuntimeException {
        return findClass(PREFIX_CRAFTBUKKIT + CB_PKG_VERSION + className);
    }

    public static @NonNull Class<?> needClass(final @NonNull String className) throws RuntimeException {
        try {
            return Class.forName(className);
        } catch (final ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    public static @Nullable Class<?> findClass(final @NonNull String className) {
        try {
            return Class.forName(className);
        } catch (final ClassNotFoundException e) {
            return null;
        }
    }

    public static @NonNull Field needField(final @NonNull Class<?> holder, final @NonNull String name) throws RuntimeException {
        try {
            final Field field = holder.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (final ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    public static @Nullable Field findField(final @NonNull Class<?> holder, final @NonNull String name) throws RuntimeException {
        try {
            return needField(holder, name);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    public static @NonNull Constructor<?> needConstructor(final @NonNull Class<?> holder, final @NonNull Class<?>... parameters) {
        try {
            return holder.getDeclaredConstructor(parameters);
        } catch (final NoSuchMethodException ex) {
            throw new RuntimeException(ex);
        }
    }

    public static @Nullable Constructor<?> findConstructor(final @NonNull Class<?> holder, final @NonNull Class<?>... parameters) {
        try {
            return holder.getDeclaredConstructor(parameters);
        } catch (final NoSuchMethodException ex) {
            return null;
        }
    }

    public static boolean classExists(final @NonNull String className) {
        return findClass(className) != null;
    }

    public static @Nullable Method findMethod(
            final @NonNull Class<?> holder,
            final @NonNull String name,
            final @NonNull Class<?>... params
    ) throws RuntimeException {
        try {
            return holder.getMethod(name, params);
        } catch (final NoSuchMethodException e) {
            return null;
        }
    }

    public static @NonNull Method needMethod(
            final @NonNull Class<?> holder,
            final @NonNull String name,
            final @NonNull Class<?>... params
    ) throws RuntimeException {
        try {
            return holder.getMethod(name, params);
        } catch (final NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    public static Stream<Method> streamMethods(final @NonNull Class<?> clazz) {
        return Arrays.stream(clazz.getDeclaredMethods());
    }

    public static Object invokeConstructorOrStaticMethod(
        final Executable executable,
        final Object... args
    ) throws ReflectiveOperationException {
        if (executable instanceof Constructor<?>) {
            return ((Constructor<?>) executable).newInstance(args);
        } else {
            if (!Modifier.isStatic(executable.getModifiers())) {
                throw new IllegalArgumentException("Method " + executable + " is not static.");
            }
            return ((Method) executable).invoke(null, args);
        }
    }

    private CraftBukkitReflection() {
    }
}
