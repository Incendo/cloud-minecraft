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

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Stub of the Minecraft 26.4 class.
 */
public final class CommandSourceStack {

    public boolean bypassSelectorPermissions;
    private final ServerPlayer player;

    /**
     * Creates a source which is not a player.
     */
    public CommandSourceStack() {
        this(null);
    }

    /**
     * Creates a source.
     *
     * @param player player, or {@code null}
     */
    public CommandSourceStack(final ServerPlayer player) {
        this.player = player;
    }

    /**
     * Returns the player.
     *
     * @return the player, or {@code null}
     */
    public ServerPlayer getPlayer() {
        return this.player;
    }

    /**
     * Returns the server.
     *
     * @return the server
     */
    public MinecraftServer getServer() {
        return new MinecraftServer();
    }
}
