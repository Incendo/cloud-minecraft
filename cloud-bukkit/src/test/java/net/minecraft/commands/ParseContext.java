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
package net.minecraft.commands;

import net.minecraft.server.permissions.Permissions;

/**
 * Stub of the Minecraft 26.4 class.
 */
public interface ParseContext {

    /**
     * Creates a context.
     *
     * @param stack source
     * @return the context
     */
    static ParseContext of(final CommandSourceStack stack) {
        return new ParseContext() {
        };
    }

    /**
     * Returns whether selectors are allowed. This is what Minecraft checks.
     *
     * @return whether selectors are allowed
     */
    default boolean allowsSelectors() {
        return this.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS, "minecraft.command.selector");
    }

    /**
     * Returns whether the permission is granted. This is what Paper checks.
     *
     * @param permission       permission
     * @param bukkitPermission permission string
     * @return whether the permission is granted
     */
    default boolean hasPermission(final Object permission, final String bukkitPermission) {
        return false;
    }
}
