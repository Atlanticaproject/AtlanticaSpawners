package ru.atlantica.spawners.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.UUID;

/**
 * Stable identifier for a placed block: world UUID and integer coordinates.
 * The separator is safe inside YAML paths because Bukkit splits paths only on dots.
 */
public final class BlockKey {

    private BlockKey() {
    }

    public static String of(Block block) {
        return block.getWorld().getUID() + "|" + block.getX() + "|" + block.getY() + "|" + block.getZ();
    }

    /**
     * Format-only validation; unlike {@link #parse(String)} it does not need the
     * world to be loaded yet, which matters during plugin startup.
     */
    public static boolean isValid(String key) {
        if (key == null) {
            return false;
        }
        String[] parts = key.split("\\|");
        if (parts.length != 4) {
            return false;
        }
        try {
            UUID.fromString(parts[0]);
            Integer.parseInt(parts[1]);
            Integer.parseInt(parts[2]);
            Integer.parseInt(parts[3]);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public static Parsed parse(String key) {
        if (key == null) {
            return null;
        }
        String[] parts = key.split("\\|");
        if (parts.length != 4) {
            return null;
        }
        World world;
        try {
            world = Bukkit.getWorld(UUID.fromString(parts[0]));
        } catch (IllegalArgumentException exception) {
            return null;
        }
        if (world == null) {
            return null;
        }
        try {
            return new Parsed(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * True when the chunk is already loaded. Never forces a chunk load.
     */
    public static boolean isLoaded(String key) {
        Parsed parsed = parse(key);
        return parsed != null && parsed.world().isChunkLoaded(parsed.x() >> 4, parsed.z() >> 4);
    }

    public record Parsed(World world, int x, int y, int z) {

        public Block block() {
            return world.getBlockAt(x, y, z);
        }

        public String coords() {
            return x + " " + y + " " + z;
        }
    }
}
