package ru.atlantica.spawners.core;

import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import ru.atlantica.spawners.AtlanticaSpawners;
import ru.atlantica.spawners.config.ContractDefinition;

public final class SpawnerItems {

    private final AtlanticaSpawners plugin;

    public SpawnerItems(AtlanticaSpawners plugin) {
        this.plugin = plugin;
    }

    public ItemStack create(EntityType type) {
        ContractDefinition definition = plugin.settings().contract(type);
        String display = definition != null ? definition.display() : "<white>" + pretty(type);

        ItemStack item = new ItemStack(Material.SPAWNER);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta blockMeta) {
            applySpawnerState(blockMeta, type);
        }
        meta.displayName(plugin.messages().get("item-name", Placeholder.parsed("type", display))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.messages().lore("item-lore", Placeholder.parsed("type", display)).stream()
                .map(line -> line.decoration(TextDecoration.ITALIC, false))
                .toList());
        meta.getPersistentDataContainer().set(plugin.keys().spawnerType(), PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Builds the item that a portable or ordinary spawner drops. Supported quest
     * types keep their plugin tag; anything else is a plain spawner item that
     * still remembers its mob through the block-state snapshot.
     */
    public ItemStack createRegular(EntityType type) {
        if (type != null && plugin.settings().contract(type) != null) {
            return create(type);
        }

        String display = type == null ? "<gray>без типа" : "<white>" + pretty(type);
        ItemStack item = new ItemStack(Material.SPAWNER);
        ItemMeta meta = item.getItemMeta();
        if (type != null && meta instanceof BlockStateMeta blockMeta) {
            applySpawnerState(blockMeta, type);
        }
        meta.displayName(plugin.messages().get("regular-item-name", Placeholder.parsed("type", display))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.messages().lore("regular-item-lore", Placeholder.parsed("type", display)).stream()
                .map(line -> line.decoration(TextDecoration.ITALIC, false))
                .toList());
        item.setItemMeta(meta);
        return item;
    }

    /**
     * A spawner item for testing quests. It places a normal, non-portable quest
     * spawner, so the contract menu opens and all tasks work as usual.
     */
    public ItemStack createTest(EntityType type) {
        ItemStack item = create(type);
        ItemMeta meta = item.getItemMeta();
        ContractDefinition definition = plugin.settings().contract(type);
        String display = definition != null ? definition.display() : "<white>" + pretty(type);
        meta.displayName(plugin.messages().get("test-item-name", Placeholder.parsed("type", display))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.messages().lore("test-item-lore", Placeholder.parsed("type", display)).stream()
                .map(line -> line.decoration(TextDecoration.ITALIC, false))
                .toList());
        meta.getPersistentDataContainer().set(plugin.keys().testSpawner(), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isTest(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) {
            return false;
        }
        Byte flag = item.getItemMeta()
                .getPersistentDataContainer()
                .get(plugin.keys().testSpawner(), PersistentDataType.BYTE);
        return flag != null && flag != 0;
    }

    private static void applySpawnerState(BlockStateMeta meta, EntityType type) {
        BlockState state = meta.getBlockState();
        if (state instanceof CreatureSpawner spawner) {
            spawner.setSpawnedType(type);
            spawner.setDelay(20);
            spawner.setMinSpawnDelay(200);
            spawner.setMaxSpawnDelay(800);
            spawner.setSpawnCount(4);
            spawner.setMaxNearbyEntities(6);
            meta.setBlockState(spawner);
        }
    }

    public EntityType readType(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) {
            return null;
        }
        String raw = item.getItemMeta()
                .getPersistentDataContainer()
                .get(plugin.keys().spawnerType(), PersistentDataType.STRING);
        if (raw == null) {
            return null;
        }
        try {
            return EntityType.valueOf(raw);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * Reads the mob from a plugin-tagged item first, then from its spawner block
     * state. Plain spawner items handed out by other plugins have no PDC.
     */
    public EntityType typeOfItem(ItemStack item) {
        EntityType tagged = readType(item);
        if (tagged != null) {
            return tagged;
        }
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta blockMeta
                && blockMeta.getBlockState() instanceof CreatureSpawner spawner) {
            return spawner.getSpawnedType();
        }
        return null;
    }

    public static EntityType typeOf(Block block) {
        if (block == null || block.getType() != Material.SPAWNER) {
            return null;
        }
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner spawner)) {
            return null;
        }
        return spawner.getSpawnedType();
    }

    public static boolean isSpawner(Block block) {
        return block != null && block.getType() == Material.SPAWNER;
    }

    public static String pretty(EntityType type) {
        String key = type.getKey().getKey().replace('_', ' ');
        if (key.isEmpty()) {
            return type.name();
        }
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }
}
