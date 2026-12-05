/*
 * VibeCore PlaceholderAPI expansion
 * Copyright (C) 2026 siberanka
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If not,
 * see <https://www.gnu.org/licenses/>.
 */
package com.siberanka.vibecore.papi;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/**
 * {@code %vibecore_<params>%}. Every value comes from the running VibeCore
 * plugin through its public {@code placeholder(OfflinePlayer, String)}
 * method; this expansion keeps no data of its own.
 */
public final class VibeCoreExpansion extends PlaceholderExpansion {

    private static final MethodType LOOKUP = MethodType.methodType(String.class, OfflinePlayer.class, String.class);

    private Plugin resolvedFor;
    private MethodHandle lookup;

    @Override
    public String getIdentifier() {
        return "vibecore";
    }

    @Override
    public String getAuthor() {
        return "siberanka";
    }

    @Override
    public String getVersion() {
        return "0.1.0";
    }

    @Override
    public String getRequiredPlugin() {
        return "VibeCore";
    }

    @Override
    public boolean canRegister() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("VibeCore");
        return plugin != null && handle(plugin) != null;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("VibeCore");
        if (plugin == null || !plugin.isEnabled()) {
            return null;
        }
        MethodHandle handle = handle(plugin);
        if (handle == null) {
            return null;
        }
        try {
            return (String) handle.invoke(plugin, player, params);
        } catch (Throwable failure) {
            return null;
        }
    }

    /** Resolves the lookup again when VibeCore was reloaded as a new plugin instance. */
    private synchronized MethodHandle handle(Plugin plugin) {
        if (plugin != resolvedFor) {
            resolvedFor = plugin;
            try {
                lookup = MethodHandles.publicLookup().findVirtual(plugin.getClass(), "placeholder", LOOKUP);
            } catch (ReflectiveOperationException incompatible) {
                lookup = null;
            }
        }
        return lookup;
    }
}
