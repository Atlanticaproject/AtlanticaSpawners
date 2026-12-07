package ru.atlantica.spawners.core;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class MaterialNames {

    private static final Map<Material, String> NAMES = new EnumMap<>(Material.class);

    static {
        put(Material.ROTTEN_FLESH, "гнилая плоть");
        put(Material.BONE, "кость");
        put(Material.STRING, "нить");
        put(Material.SPIDER_EYE, "паучий глаз");
        put(Material.GUNPOWDER, "порох");
        put(Material.COAL_ORE, "угольная руда");
        put(Material.IRON_ORE, "железная руда");
        put(Material.COPPER_ORE, "медная руда");
        put(Material.GOLD_ORE, "золотая руда");
        put(Material.REDSTONE_ORE, "руда редстоуна");
        put(Material.TORCH, "факел");
        put(Material.WALL_TORCH, "настенный факел");
        put(Material.SOUL_TORCH, "факел душ");
        put(Material.SOUL_WALL_TORCH, "настенный факел душ");
        put(Material.REDSTONE_TORCH, "редстоун-факел");
        put(Material.REDSTONE_WALL_TORCH, "настенный редстоун-факел");
        put(Material.COBBLESTONE, "булыжник");
        put(Material.MOSSY_COBBLESTONE, "замшелый булыжник");
        put(Material.STONE, "камень");
        put(Material.OAK_PLANKS, "дубовые доски");
        put(Material.COBWEB, "паутина");
        put(Material.SAND, "песок");
        put(Material.SANDSTONE, "песчаник");
        put(Material.NETHERRACK, "адский камень");
        put(Material.NETHER_BRICKS, "адский кирпич");
        put(Material.NETHER_QUARTZ_ORE, "кварцевая руда");
        put(Material.OBSIDIAN, "обсидиан");
        put(Material.PRISMARINE, "призмарин");
        put(Material.PRISMARINE_BRICKS, "призмариновый кирпич");
        put(Material.PRISMARINE_SHARD, "осколок призмарина");
        put(Material.PACKED_ICE, "пакованный лёд");
        put(Material.SNOW_BLOCK, "блок снега");
        put(Material.COAL, "уголь");
        put(Material.REDSTONE, "редстоун");
        put(Material.GOLD_INGOT, "золотой слиток");
        put(Material.ENDER_PEARL, "эндер-жемчуг");
        put(Material.BLAZE_ROD, "огненный стержень");
        put(Material.SLIME_BALL, "слизь");
        put(Material.MAGMA_CREAM, "магмовая слизь");
        put(Material.PORKCHOP, "свинина");
    }

    private MaterialNames() {
    }

    private static void put(Material material, String name) {
        NAMES.put(material, name);
    }

    public static String pretty(Material material) {
        if (material == null) {
            return "?";
        }
        String known = NAMES.get(material);
        if (known != null) {
            return known;
        }
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
