package ru.atlantica.spawners.contract;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import ru.atlantica.spawners.AtlanticaSpawners;
import ru.atlantica.spawners.config.ContractDefinition;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class ContractManager {

    public enum TurnIn {
        SUCCESS,
        NOT_ENOUGH,
        ALREADY_DONE,
        NOT_AVAILABLE
    }

    public record ProgressView(int kill, int collect, int mine, int place, int breakBlocks, boolean completed) {
    }

    private static final class Progress {
        int kill;
        int collect;
        int mine;
        int place;
        int breakBlocks;
        boolean completed;
        String bound;
    }

    private final AtlanticaSpawners plugin;
    private final File file;
    private final Map<UUID, Map<EntityType, Progress>> data = new HashMap<>();
    private boolean dirty;
    private BukkitTask autosave;

    public ContractManager(AtlanticaSpawners plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "contracts.yml");
        load();
        restartAutosave();
    }

    public void shutdown() {
        if (autosave != null) {
            autosave.cancel();
            autosave = null;
        }
        saveNow();
    }

    public void restartAutosave() {
        if (autosave != null) {
            autosave.cancel();
        }
        long ticks = Math.max(30, plugin.settings().saveIntervalSeconds()) * 20L;
        autosave = plugin.getServer().getScheduler().runTaskTimer(plugin, this::saveNow, ticks, ticks);
    }

    public ProgressView view(Player player, EntityType type) {
        Progress progress = data.getOrDefault(player.getUniqueId(), Map.of()).get(type);
        if (progress == null) {
            return new ProgressView(0, 0, 0, 0, 0, false);
        }
        return new ProgressView(
                progress.kill, progress.collect, progress.mine,
                progress.place, progress.breakBlocks, progress.completed
        );
    }

    public boolean isUnlocked(Player player, EntityType type, Block block) {
        if (!plugin.settings().contractsEnabled() || !plugin.settings().requireCompletion()) {
            return true;
        }
        if (plugin.settings().contract(type) == null) {
            return false;
        }
        Progress progress = data.getOrDefault(player.getUniqueId(), Map.of()).get(type);
        return progress != null
                && progress.completed
                && progress.bound != null
                && progress.bound.equals(blockKey(block));
    }

    public boolean isBoundElsewhere(Player player, EntityType type, Block block) {
        Progress progress = data.getOrDefault(player.getUniqueId(), Map.of()).get(type);
        return progress != null
                && progress.completed
                && progress.bound != null
                && !progress.bound.equals(blockKey(block));
    }

    /**
     * Binds a contract to the spawner the player opened. A completed contract cannot be moved
     * to another spawner of the same type.
     */
    public boolean bind(Player player, EntityType type, Block block) {
        Progress progress = progress(player.getUniqueId(), type);
        String key = blockKey(block);
        if (progress.completed && progress.bound != null && !progress.bound.equals(key)) {
            return false;
        }
        if (!key.equals(progress.bound)) {
            progress.bound = key;
            dirty = true;
        }
        return true;
    }

    public int doneTasks(Player player, ContractDefinition definition) {
        Progress progress = data.getOrDefault(player.getUniqueId(), Map.of()).get(definition.type());
        if (progress == null) {
            return 0;
        }
        int done = 0;
        if (definition.hasKill() && progress.kill >= definition.kill()) done++;
        if (definition.hasCollect() && progress.collect >= definition.collect()) done++;
        if (definition.hasMine() && progress.mine >= definition.mine()) done++;
        if (definition.hasPlace() && progress.place >= definition.place()) done++;
        if (definition.hasBreak() && progress.breakBlocks >= definition.breakBlocks()) done++;
        return done;
    }

    public void addKill(Player player, EntityType type) {
        if (!plugin.settings().contractsEnabled()) {
            return;
        }
        ContractDefinition definition = plugin.settings().contract(type);
        if (definition == null || !definition.hasKill()) {
            return;
        }
        Progress progress = progress(player.getUniqueId(), type);
        if (progress.completed || progress.kill >= definition.kill()) {
            return;
        }
        progress.kill++;
        dirty = true;
        if (progress.kill >= definition.kill()) {
            notifyTask(player, definition, "task-kill-done", progress.kill, definition.kill());
        }
        checkCompletion(player, definition, progress);
    }

    public void addMine(Player player, Material material) {
        if (!plugin.settings().contractsEnabled() || material == null) {
            return;
        }
        for (ContractDefinition definition : plugin.settings().contracts()) {
            if (!definition.hasMine() || definition.mineMaterial() != material) {
                continue;
            }
            Progress progress = progress(player.getUniqueId(), definition.type());
            if (progress.completed || progress.mine >= definition.mine()) {
                continue;
            }
            progress.mine++;
            dirty = true;
            if (progress.mine >= definition.mine()) {
                notifyTask(player, definition, "task-mine-done", progress.mine, definition.mine());
            }
            checkCompletion(player, definition, progress);
        }
    }

    public void addPlace(Player player, Material material) {
        if (!plugin.settings().contractsEnabled() || material == null) {
            return;
        }
        for (ContractDefinition definition : plugin.settings().contracts()) {
            if (!definition.hasPlace() || definition.placeMaterial() != material) {
                continue;
            }
            Progress progress = progress(player.getUniqueId(), definition.type());
            if (progress.completed || progress.place >= definition.place()) {
                continue;
            }
            progress.place++;
            dirty = true;
            if (progress.place >= definition.place()) {
                notifyTask(player, definition, "task-place-done", progress.place, definition.place());
            }
            checkCompletion(player, definition, progress);
        }
    }

    public void addBreak(Player player, Material material) {
        if (!plugin.settings().contractsEnabled() || material == null) {
            return;
        }
        for (ContractDefinition definition : plugin.settings().contracts()) {
            if (!definition.hasBreak() || definition.breakMaterial() != material) {
                continue;
            }
            Progress progress = progress(player.getUniqueId(), definition.type());
            if (progress.completed || progress.breakBlocks >= definition.breakBlocks()) {
                continue;
            }
            progress.breakBlocks++;
            dirty = true;
            if (progress.breakBlocks >= definition.breakBlocks()) {
                notifyTask(player, definition, "task-break-done", progress.breakBlocks, definition.breakBlocks());
            }
            checkCompletion(player, definition, progress);
        }
    }

    public TurnIn turnIn(Player player, EntityType type) {
        ContractDefinition definition = plugin.settings().contract(type);
        if (definition == null || !definition.hasCollect()) {
            return TurnIn.NOT_AVAILABLE;
        }
        Progress progress = progress(player.getUniqueId(), type);
        if (progress.completed || progress.collect >= definition.collect()) {
            return TurnIn.ALREADY_DONE;
        }

        int need = definition.collect() - progress.collect;
        if (countMaterial(player, definition.collectMaterial()) < need) {
            return TurnIn.NOT_ENOUGH;
        }

        removeMaterial(player, definition.collectMaterial(), need);
        progress.collect = definition.collect();
        dirty = true;
        notifyTask(player, definition, "task-collect-done", progress.collect, definition.collect());
        checkCompletion(player, definition, progress);
        return TurnIn.SUCCESS;
    }

    /**
     * One completed contract unlocks exactly one spawner. Called after a successful break.
     */
    public boolean consume(Player player, EntityType type, Block block) {
        if (!plugin.settings().contractsEnabled() || !plugin.settings().requireCompletion()) {
            return false;
        }
        if (plugin.settings().contract(type) == null) {
            return false;
        }
        Map<EntityType, Progress> map = data.get(player.getUniqueId());
        if (map == null) {
            return false;
        }
        Progress progress = map.get(type);
        if (progress == null
                || !progress.completed
                || progress.bound == null
                || !progress.bound.equals(blockKey(block))) {
            return false;
        }
        map.remove(type);
        if (map.isEmpty()) {
            data.remove(player.getUniqueId());
        }
        dirty = true;
        return true;
    }

    public void reset(UUID uuid, EntityType type) {
        if (type == null) {
            data.remove(uuid);
        } else {
            Map<EntityType, Progress> map = data.get(uuid);
            if (map != null) {
                map.remove(type);
                if (map.isEmpty()) {
                    data.remove(uuid);
                }
            }
        }
        dirty = true;
    }

    public static int countMaterial(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == material) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private static void removeMaterial(Player player, Material material, int amount) {
        ItemStack[] contents = player.getInventory().getContents();
        int left = amount;
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType() != material) {
                continue;
            }
            int take = Math.min(left, stack.getAmount());
            left -= take;
            if (take >= stack.getAmount()) {
                player.getInventory().setItem(slot, null);
            } else {
                stack.setAmount(stack.getAmount() - take);
                player.getInventory().setItem(slot, stack);
            }
        }
        player.updateInventory();
    }

    private Progress progress(UUID uuid, EntityType type) {
        return data.computeIfAbsent(uuid, ignored -> new HashMap<>())
                .computeIfAbsent(type, ignored -> new Progress());
    }

    private static String blockKey(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private void notifyTask(Player player, ContractDefinition definition, String messageKey, int current, int amount) {
        plugin.messages().send(player, messageKey,
                Placeholder.parsed("type", definition.display()),
                Placeholder.unparsed("current", Integer.toString(current)),
                Placeholder.unparsed("amount", Integer.toString(amount)));
    }

    private void checkCompletion(Player player, ContractDefinition definition, Progress progress) {
        if (progress.completed) {
            return;
        }
        boolean killDone = !definition.hasKill() || progress.kill >= definition.kill();
        boolean collectDone = !definition.hasCollect() || progress.collect >= definition.collect();
        boolean mineDone = !definition.hasMine() || progress.mine >= definition.mine();
        boolean placeDone = !definition.hasPlace() || progress.place >= definition.place();
        boolean breakDone = !definition.hasBreak() || progress.breakBlocks >= definition.breakBlocks();
        if (!(killDone && collectDone && mineDone && placeDone && breakDone)) {
            return;
        }

        progress.completed = true;
        dirty = true;

        List<String> rewards = definition.rewards();
        if (!rewards.isEmpty()) {
            String name = player.getName();
            for (String reward : rewards) {
                plugin.getServer().dispatchCommand(
                        plugin.getServer().getConsoleSender(),
                        reward.replace("{player}", name)
                );
            }
        }

        plugin.messages().send(player, "contract-complete",
                Placeholder.parsed("type", definition.display()));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f);
    }

    private void load() {
        data.clear();
        if (!file.exists()) {
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        if (config.getInt("version", 1) < 2) {
            plugin.getLogger().info("Старый формат contracts.yml: прогресс сброшен под пять заданий.");
            dirty = true;
            saveNow();
            return;
        }
        ConfigurationSection players = config.getConfigurationSection("players");
        if (players == null) {
            return;
        }

        for (String rawUuid : players.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(rawUuid);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Пропускаю некорректный UUID в contracts.yml: " + rawUuid);
                continue;
            }
            ConfigurationSection types = players.getConfigurationSection(rawUuid);
            if (types == null) {
                continue;
            }

            Map<EntityType, Progress> map = new HashMap<>();
            for (String rawType : types.getKeys(false)) {
                EntityType type;
                try {
                    type = EntityType.valueOf(rawType.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    plugin.getLogger().warning("Пропускаю неизвестный тип в contracts.yml: " + rawType);
                    continue;
                }
                ConfigurationSection section = types.getConfigurationSection(rawType);
                if (section == null) {
                    continue;
                }
                Progress progress = new Progress();
                progress.kill = Math.max(0, section.getInt("kill", 0));
                progress.collect = Math.max(0, section.getInt("collect", 0));
                progress.mine = Math.max(0, section.getInt("mine", 0));
                progress.place = Math.max(0, section.getInt("place", 0));
                progress.breakBlocks = Math.max(0, section.getInt("break", 0));
                progress.completed = section.getBoolean("completed", false);
                progress.bound = section.getString("bound");
                map.put(type, progress);
            }
            if (!map.isEmpty()) {
                data.put(uuid, map);
            }
        }
        dirty = false;
    }

    public void saveNow() {
        if (!dirty) {
            return;
        }

        YamlConfiguration config = new YamlConfiguration();
        config.set("version", 2);
        for (Map.Entry<UUID, Map<EntityType, Progress>> playerEntry : data.entrySet()) {
            for (Map.Entry<EntityType, Progress> typeEntry : playerEntry.getValue().entrySet()) {
                Progress progress = typeEntry.getValue();
                String path = "players." + playerEntry.getKey() + "." + typeEntry.getKey().name();
                config.set(path + ".kill", progress.kill);
                config.set(path + ".collect", progress.collect);
                config.set(path + ".mine", progress.mine);
                config.set(path + ".place", progress.place);
                config.set(path + ".break", progress.breakBlocks);
                config.set(path + ".completed", progress.completed);
                config.set(path + ".bound", progress.bound);
            }
        }

        try {
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            config.save(file);
            dirty = false;
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING, "Не удалось сохранить contracts.yml", exception);
        }
    }
}
