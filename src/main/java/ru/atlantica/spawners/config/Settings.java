package ru.atlantica.spawners.config;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public final class Settings {

    private final Map<EntityType, ContractDefinition> contracts;
    private final Set<String> disabledWorlds;
    private final boolean contractsEnabled;
    private final boolean requireCompletion;
    private final boolean requirePermission;
    private final boolean requirePickaxe;
    private final boolean requireSilkTouch;
    private final boolean explosionProof;
    private final boolean pistonProof;
    private final boolean openOnRightClick;
    private final long clickCooldownMs;
    private final int dropExperience;
    private final int saveIntervalSeconds;
    private final int timeLimitMinutes;
    private final int maxFailures;
    private final boolean destroyOnMaxFailures;
    private final boolean actionBarTimer;
    private final boolean oneActivePerPlayer;
    private final boolean antiFarmEnabled;
    private final int antiFarmResetMinutes;

    private Settings(
            Map<EntityType, ContractDefinition> contracts,
            Set<String> disabledWorlds,
            boolean contractsEnabled,
            boolean requireCompletion,
            boolean requirePermission,
            boolean requirePickaxe,
            boolean requireSilkTouch,
            boolean explosionProof,
            boolean pistonProof,
            boolean openOnRightClick,
            long clickCooldownMs,
            int dropExperience,
            int saveIntervalSeconds,
            int timeLimitMinutes,
            int maxFailures,
            boolean destroyOnMaxFailures,
            boolean actionBarTimer,
            boolean oneActivePerPlayer,
            boolean antiFarmEnabled,
            int antiFarmResetMinutes
    ) {
        this.contracts = contracts;
        this.disabledWorlds = disabledWorlds;
        this.contractsEnabled = contractsEnabled;
        this.requireCompletion = requireCompletion;
        this.requirePermission = requirePermission;
        this.requirePickaxe = requirePickaxe;
        this.requireSilkTouch = requireSilkTouch;
        this.explosionProof = explosionProof;
        this.pistonProof = pistonProof;
        this.openOnRightClick = openOnRightClick;
        this.clickCooldownMs = clickCooldownMs;
        this.dropExperience = dropExperience;
        this.saveIntervalSeconds = saveIntervalSeconds;
        this.timeLimitMinutes = timeLimitMinutes;
        this.maxFailures = maxFailures;
        this.destroyOnMaxFailures = destroyOnMaxFailures;
        this.actionBarTimer = actionBarTimer;
        this.oneActivePerPlayer = oneActivePerPlayer;
        this.antiFarmEnabled = antiFarmEnabled;
        this.antiFarmResetMinutes = antiFarmResetMinutes;
    }

    public static Settings load(FileConfiguration config, Logger log) {
        boolean contractsEnabled = config.getBoolean("contracts.enabled", true);
        boolean requireCompletion = config.getBoolean("contracts.require-completion", true);

        Map<EntityType, ContractDefinition> contracts = new EnumMap<>(EntityType.class);
        ConfigurationSection types = config.getConfigurationSection("contracts.types");
        if (types != null) {
            for (String key : types.getKeys(false)) {
                ConfigurationSection section = types.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }

                EntityType type;
                try {
                    type = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    log.warning("Неизвестный тип моба в contracts.types: " + key);
                    continue;
                }

                int kill = Math.max(0, section.getInt("kill", 0));
                int collect = Math.max(0, section.getInt("collect", 0));
                int mine = Math.max(0, section.getInt("mine", 0));
                int place = Math.max(0, section.getInt("place", 0));
                int breakBlocks = Math.max(0, section.getInt("break", 0));
                if (kill == 0 && collect == 0 && mine == 0 && place == 0 && breakBlocks == 0) {
                    log.warning("У контракта " + key + " нет ни одного задания, пропускаю");
                    continue;
                }

                Material collectMaterial = material(section.getString("collect-material"), Material.ROTTEN_FLESH, key, log);
                Material mineMaterial = material(section.getString("mine-material"), Material.COBBLESTONE, key, log);
                Material placeMaterial = material(section.getString("place-material"), Material.TORCH, key, log);
                Material breakMaterial = material(section.getString("break-material"), Material.STONE, key, log);
                if (collect > 0 && collectMaterial == null) {
                    log.warning("У контракта " + key + " неверный collect-material");
                    continue;
                }
                if (mine > 0 && mineMaterial == null) {
                    log.warning("У контракта " + key + " неверный mine-material");
                    continue;
                }
                if (place > 0 && placeMaterial == null) {
                    log.warning("У контракта " + key + " неверный place-material");
                    continue;
                }
                if (breakBlocks > 0 && breakMaterial == null) {
                    log.warning("У контракта " + key + " неверный break-material");
                    continue;
                }

                Material icon = material(section.getString("icon"), defaultIcon(type), key, log);
                if (icon == null || !icon.isItem() || icon.isAir()) {
                    icon = defaultIcon(type);
                }

                String display = section.getString("display", "<white>" + pretty(type));
                List<String> rewards = List.copyOf(section.getStringList("reward-commands"));
                contracts.put(type, new ContractDefinition(
                        type, display, icon, kill, collect, collectMaterial, mine, mineMaterial,
                        place, placeMaterial, breakBlocks, breakMaterial, rewards
                ));
            }
        }

        if (contractsEnabled && contracts.isEmpty()) {
            log.warning("Контракты включены, но contracts.types пуст — спавнеры будут ломаться без заданий");
        }

        Set<String> disabledWorlds = new HashSet<>();
        for (String world : config.getStringList("settings.disabled-worlds")) {
            disabledWorlds.add(world);
        }

        long clickCooldown = Math.max(0L, config.getLong("settings.click-cooldown-ms", 250L));
        int saveInterval = Math.max(30, config.getInt("settings.save-interval-seconds", 300));
        int timeLimit = Math.max(1, config.getInt("contracts.time-limit-minutes", 60));
        int maxFailures = Math.max(1, config.getInt("contracts.max-failures", 3));
        int antiFarmMinutes = Math.max(1, config.getInt("contracts.anti-farm.reset-minutes", 15));

        return new Settings(
                Map.copyOf(contracts),
                Set.copyOf(disabledWorlds),
                contractsEnabled,
                requireCompletion,
                config.getBoolean("settings.require-permission", true),
                config.getBoolean("settings.require-pickaxe", true),
                config.getBoolean("settings.require-silk-touch", true),
                config.getBoolean("settings.explosion-proof", true),
                config.getBoolean("settings.piston-proof", true),
                config.getBoolean("settings.open-contract-on-right-click", true),
                clickCooldown,
                Math.max(0, config.getInt("settings.drop-experience", 0)),
                saveInterval,
                timeLimit,
                maxFailures,
                config.getBoolean("contracts.destroy-on-max-failures", true),
                config.getBoolean("contracts.action-bar-timer", true),
                config.getBoolean("contracts.one-active-per-player", true),
                config.getBoolean("contracts.anti-farm.enabled", true),
                antiFarmMinutes
        );
    }

    private static Material material(String raw, Material fallback, String key, Logger log) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(raw.trim().toUpperCase(Locale.ROOT));
        if (material == null) {
            log.warning("Неизвестный материал " + raw + " в контракте " + key);
        }
        return material;
    }

    private static Material defaultIcon(EntityType type) {
        return switch (type) {
            case ZOMBIE, ZOMBIE_VILLAGER, HUSK, DROWNED -> Material.ZOMBIE_HEAD;
            case SKELETON, STRAY, BOGGED, WITHER_SKELETON -> Material.SKELETON_SKULL;
            case SPIDER -> Material.SPIDER_EYE;
            case CAVE_SPIDER -> Material.FERMENTED_SPIDER_EYE;
            case CREEPER -> Material.CREEPER_HEAD;
            default -> Material.SPAWNER;
        };
    }

    private static String pretty(EntityType type) {
        String key = type.getKey().getKey().replace('_', ' ');
        if (key.isEmpty()) {
            return type.name();
        }
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }

    public ContractDefinition contract(EntityType type) {
        return type == null ? null : contracts.get(type);
    }

    public Collection<ContractDefinition> contracts() {
        return contracts.values();
    }

    public List<ContractDefinition> sortedContracts() {
        List<ContractDefinition> list = new ArrayList<>(contracts.values());
        list.sort((a, b) -> a.type().name().compareTo(b.type().name()));
        return list;
    }

    public boolean disabledWorld(World world) {
        return world != null && disabledWorlds.contains(world.getName());
    }

    public boolean contractsEnabled() {
        return contractsEnabled;
    }

    public boolean requireCompletion() {
        return requireCompletion;
    }

    public boolean requirePermission() {
        return requirePermission;
    }

    public boolean requirePickaxe() {
        return requirePickaxe;
    }

    public boolean requireSilkTouch() {
        return requireSilkTouch;
    }

    public boolean explosionProof() {
        return explosionProof;
    }

    public boolean pistonProof() {
        return pistonProof;
    }

    public boolean openOnRightClick() {
        return openOnRightClick;
    }

    public long clickCooldownMs() {
        return clickCooldownMs;
    }

    public int dropExperience() {
        return dropExperience;
    }

    public int saveIntervalSeconds() {
        return saveIntervalSeconds;
    }

    public int timeLimitMinutes() {
        return timeLimitMinutes;
    }

    public long timeLimitMillis() {
        return timeLimitMinutes * 60_000L;
    }

    public int maxFailures() {
        return maxFailures;
    }

    public boolean destroyOnMaxFailures() {
        return destroyOnMaxFailures;
    }

    public boolean actionBarTimer() {
        return actionBarTimer;
    }

    public boolean oneActivePerPlayer() {
        return oneActivePerPlayer;
    }

    public boolean antiFarmEnabled() {
        return antiFarmEnabled;
    }

    public int antiFarmResetMinutes() {
        return antiFarmResetMinutes;
    }
}
