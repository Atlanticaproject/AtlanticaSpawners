package ru.atlantica.spawners.core;

import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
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
        meta.displayName(plugin.messages().get("item-name", Placeholder.parsed("type", display))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(plugin.messages().lore("item-lore", Placeholder.parsed("type", display)).stream()
                .map(line -> line.decoration(TextDecoration.ITALIC, false))
                .toList());
        meta.getPersistentDataContainer().set(plugin.keys().spawnerType(), PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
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

    public static EntityType typeOf(Block block) {
        if (block == null || block.getType() != Material.SPAWNER) {
            return null;
        }
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner spawner)) {
            return null;
        }
        EntityType type = spawner.getSpawnedType();
        return type == null ? EntityType.PIG : type;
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
