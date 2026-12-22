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
import java.net.URL;
import java.net.URLClassLoader;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.incendo.cloud.bukkit.util.ServerTest;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.Mockito.when;

/**
 * Tests server version detection on servers without a versioned CraftBukkit package.
 */
class CraftBukkitReflectionTest extends ServerTest {

    @Mock
    private PaperServer paperServer;

    @Test
    void detectsVersionOnSpigot() throws Exception {
        when(this.server().getBukkitVersion()).thenReturn("26.4.1-R0.1-SNAPSHOT");

        assertThat(detectMajorRevision()).isEqualTo(26);
    }

    @Test
    void detectsVersionOnSpigotWithoutPatchVersion() throws Exception {
        when(this.server().getBukkitVersion()).thenReturn("26.1-R0.1-SNAPSHOT");

        assertThat(detectMajorRevision()).isEqualTo(26);
    }

    @Test
    void unknownSpigotVersionIsNotFatal() throws Exception {
        // CraftBukkit's placeholder for when it can't read its own version
        when(this.server().getBukkitVersion()).thenReturn("Unknown-Version");

        assertThat(detectMajorRevision()).isEqualTo(-1);
    }

    @Test
    void prefersMinecraftVersionOnPaper() throws Exception {
        setServer(this.paperServer);
        when(this.paperServer.getMinecraftVersion()).thenReturn("1.21.11");

        assertThat(detectMajorRevision()).isEqualTo(21);
    }

    private static void setServer(final Server server) throws ReflectiveOperationException {
        final Field field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    /**
     * Detects the version using a fresh copy of the class, as detection only happens once in its static initializer.
     */
    private static int detectMajorRevision() throws Exception {
        final String name = CraftBukkitReflection.class.getName();
        final URL[] classpath = {CraftBukkitReflection.class.getProtectionDomain().getCodeSource().getLocation()};
        try (URLClassLoader loader = new URLClassLoader(classpath, CraftBukkitReflection.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(final String className, final boolean resolve) throws ClassNotFoundException {
                return className.equals(name) ? this.findClass(className) : super.loadClass(className, resolve);
            }
        }) {
            return loader.loadClass(name).getField("MAJOR_REVISION").getInt(null);
        }
    }

    /**
     * Paper's CraftServer declares this method, Spigot's does not.
     */
    interface PaperServer extends Server {

        String getMinecraftVersion();
    }
}
