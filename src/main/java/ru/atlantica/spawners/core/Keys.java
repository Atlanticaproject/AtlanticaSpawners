package ru.atlantica.spawners.core;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {

    private final NamespacedKey spawnerType;
    private final NamespacedKey testSpawner;

    public Keys(Plugin plugin) {
        this.spawnerType = new NamespacedKey(plugin, "spawner_type");
        this.testSpawner = new NamespacedKey(plugin, "test_spawner");
    }

    public NamespacedKey spawnerType() {
        return spawnerType;
    }

    public NamespacedKey testSpawner() {
        return testSpawner;
    }
}
