package ru.atlantica.spawners.core;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {

    private final NamespacedKey spawnerType;

    public Keys(Plugin plugin) {
        this.spawnerType = new NamespacedKey(plugin, "spawner_type");
    }

    public NamespacedKey spawnerType() {
        return spawnerType;
    }
}
