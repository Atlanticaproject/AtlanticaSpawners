package ru.atlantica.spawners.contract;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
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
import ru.atlantica.spawners.core.BlockKey;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.core.TimeFormat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public final class ContractManager {

    public enum StartResult {
        STARTED,
        ALREADY_STARTED,
        ALREADY_COMPLETED,
        ACTIVE_ELSEWHERE,
        BUSY,
        DISABLED,
        UNAVAILABLE
    }

    public enum TurnIn {
        SUCCESS,
        NOT_ENOUGH,
        ALREADY_DONE,
        NOT_AVAILABLE,
        NOT_STARTED
    }

    public record ContractView(
            String key,
            EntityType type,
            int kill,
            int collect,
            int mine,
            int place,
            int breakBlocks,
            boolean completed,
            long startedAt,
            long deadline,
            long now
    ) {
        public long remaining() {
            return Math.max(0L, deadline - now);
        }

        public long total() {
            return Math.max(1L, deadline - startedAt);
        }

        public boolean expired() {
            return !completed && now > deadline;
        }
    }

    public record BusyInfo(UUID owner, String name, long remaining) {
    }

    private static final class Contract {
        private final String key;
        private final EntityType type;
        private int kill;
        private int collect;
        private int mine;
        private int place;
        private int breakBlocks;
        private boolean completed;
        private long startedAt;
        private long deadline;

        private Contract(String key, EntityType type) {
            this.key = key;
            this.type = type;
        }
    }

    private static final class SpawnerState {
        private EntityType type;
        private int failures;

        private SpawnerState(EntityType type) {
            this.type = type;
        }
    }

    private record Failure(UUID player, String key, EntityType type) {
    }

    private final AtlanticaSpawners plugin;
    private final File file;
    private final Map<UUID, Map<String, Contract>> data = new HashMap<>();
    private final Map<String, SpawnerState> spawners = new HashMap<>();
    private final Map<UUID, Map<String, Long>> placed = new HashMap<>();
    private final Set<String> portable = new HashSet<>();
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

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    public ContractView view(Player player, Block block) {
        if (player == null || block == null) {
            return null;
        }
        expirePlayer(player.getUniqueId());
        Contract contract = contract(player.getUniqueId(), BlockKey.of(block));
        return contract == null ? null : view(contract, System.currentTimeMillis());
    }

    public ContractView active(Player player) {
        if (player == null) {
            return null;
        }
        expirePlayer(player.getUniqueId());
        return activeView(player.getUniqueId());
    }

    /**
     * Returns the player who is currently running a contract on this block, or
     * null when the block is free. Completed and expired contracts do not lock it.
     */
    public BusyInfo busy(String key, UUID exclude) {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Map<String, Contract>> entry : data.entrySet()) {
            if (entry.getKey().equals(exclude)) {
                continue;
            }
            Contract contract = entry.getValue().get(key);
            if (contract == null || contract.completed || contract.deadline < now) {
                continue;
            }
            return new BusyInfo(entry.getKey(), ownerName(entry.getKey()),
                    Math.max(0L, contract.deadline - now));
        }
        return null;
    }

    private String ownerName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name == null ? "игрок" : name;
    }

    public boolean isUnlocked(Player player, Block block) {
        if (!plugin.settings().contractsEnabled() || !plugin.settings().requireCompletion()) {
            return true;
        }
        Contract contract = contract(player.getUniqueId(), BlockKey.of(block));
        return contract != null && contract.completed && contract.type == SpawnerItems.typeOf(block);
    }

    public int doneTasks(Player player, Block block) {
        Contract contract = contract(player.getUniqueId(), BlockKey.of(block));
        if (contract == null) {
            return 0;
        }
        ContractDefinition definition = plugin.settings().contract(contract.type);
        return definition == null ? 0 : definition.doneTasks(
                contract.kill, contract.collect, contract.mine, contract.place, contract.breakBlocks);
    }

    public int failures(Block block) {
        return failures(BlockKey.of(block));
    }

    public int failures(String key) {
        SpawnerState state = spawners.get(key);
        return state == null ? 0 : state.failures;
    }

    // ------------------------------------------------------------------
    // Start / progress / turn-in
    // ------------------------------------------------------------------

    public StartResult begin(Player player, Block block, EntityType type) {
        if (!plugin.settings().contractsEnabled()) {
            return StartResult.DISABLED;
        }
        if (!SpawnerItems.isSpawner(block)) {
            return StartResult.UNAVAILABLE;
        }
        UUID uuid = player.getUniqueId();
        expirePlayer(uuid);
        if (!SpawnerItems.isSpawner(block)) {
            return StartResult.UNAVAILABLE;
        }
        String key = BlockKey.of(block);
        if (busy(key, uuid) != null) {
            return StartResult.BUSY;
        }
        Map<String, Contract> map = data.computeIfAbsent(uuid, ignored -> new HashMap<>());
        Contract existing = map.get(key);
        if (existing != null) {
            return existing.completed ? StartResult.ALREADY_COMPLETED : StartResult.ALREADY_STARTED;
        }
        if (plugin.settings().oneActivePerPlayer() && activeView(uuid) != null) {
            return StartResult.ACTIVE_ELSEWHERE;
        }

        Contract contract = new Contract(key, type);
        long now = System.currentTimeMillis();
        contract.startedAt = now;
        contract.deadline = now + plugin.settings().timeLimitMillis();
        map.put(key, contract);
        spawners.computeIfAbsent(key, ignored -> new SpawnerState(type)).type = type;
        dirty = true;

        ContractDefinition definition = plugin.settings().contract(type);
        String display = definition == null ? "<white>" + SpawnerItems.pretty(type) : definition.display();
        plugin.messages().send(player, "contract-started",
                Placeholder.parsed("type", display),
                Placeholder.unparsed("time", TimeFormat.minutes(plugin.settings().timeLimitMinutes())));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
        return StartResult.STARTED;
    }

    public void addKill(Player player, EntityType type) {
        if (!plugin.settings().contractsEnabled() || type == null || skipProgress(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Contract contract : contracts(player.getUniqueId())) {
            if (contract.completed || contract.deadline < now || contract.type != type) {
                continue;
            }
            ContractDefinition definition = plugin.settings().contract(contract.type);
            if (definition == null || !definition.hasKill() || contract.kill >= definition.kill()) {
                continue;
            }
            contract.kill++;
            dirty = true;
            if (contract.kill >= definition.kill()) {
                notifyTask(player, definition, "task-kill-done", contract.kill, definition.kill());
            }
            checkCompletion(player, definition, contract);
        }
    }

    public void addMine(Player player, Material material, Block block) {
        if (!plugin.settings().contractsEnabled() || material == null || skipProgress(player)) {
            return;
        }
        if (isFarmed(player, block)) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Contract contract : contracts(player.getUniqueId())) {
            if (contract.completed || contract.deadline < now) {
                continue;
            }
            ContractDefinition definition = plugin.settings().contract(contract.type);
            if (definition == null || !definition.hasMine()
                    || !matches(definition.mineMaterial(), material)) {
                continue;
            }
            if (contract.mine >= definition.mine()) {
                continue;
            }
            contract.mine++;
            dirty = true;
            if (contract.mine >= definition.mine()) {
                notifyTask(player, definition, "task-mine-done", contract.mine, definition.mine());
            }
            checkCompletion(player, definition, contract);
        }
    }

    public void addPlace(Player player, Material material, Block block) {
        if (!plugin.settings().contractsEnabled() || material == null || skipProgress(player)) {
            return;
        }
        if (block != null && plugin.settings().antiFarmEnabled()) {
            recordPlaced(player, block);
        }
        long now = System.currentTimeMillis();
        for (Contract contract : contracts(player.getUniqueId())) {
            if (contract.completed || contract.deadline < now) {
                continue;
            }
            ContractDefinition definition = plugin.settings().contract(contract.type);
            if (definition == null || !definition.hasPlace()
                    || !matches(definition.placeMaterial(), material)) {
                continue;
            }
            if (contract.place >= definition.place()) {
                continue;
            }
            contract.place++;
            dirty = true;
            if (contract.place >= definition.place()) {
                notifyTask(player, definition, "task-place-done", contract.place, definition.place());
            }
            checkCompletion(player, definition, contract);
        }
    }

    public void addBreak(Player player, Material material, Block block) {
        if (!plugin.settings().contractsEnabled() || material == null || skipProgress(player)) {
            return;
        }
        if (isFarmed(player, block)) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Contract contract : contracts(player.getUniqueId())) {
            if (contract.completed || contract.deadline < now) {
                continue;
            }
            ContractDefinition definition = plugin.settings().contract(contract.type);
            if (definition == null || !definition.hasBreak()
                    || !matches(definition.breakMaterial(), material)) {
                continue;
            }
            if (contract.breakBlocks >= definition.breakBlocks()) {
                continue;
            }
            contract.breakBlocks++;
            dirty = true;
            if (contract.breakBlocks >= definition.breakBlocks()) {
                notifyTask(player, definition, "task-break-done", contract.breakBlocks, definition.breakBlocks());
            }
            checkCompletion(player, definition, contract);
        }
    }

    public TurnIn turnIn(Player player, Block block) {
        expirePlayer(player.getUniqueId());
        Contract contract = contract(player.getUniqueId(), BlockKey.of(block));
        if (contract == null) {
            return TurnIn.NOT_STARTED;
        }
        ContractDefinition definition = plugin.settings().contract(contract.type);
        if (definition == null || !definition.hasCollect()) {
            return TurnIn.NOT_AVAILABLE;
        }
        if (contract.completed || contract.collect >= definition.collect()) {
            return TurnIn.ALREADY_DONE;
        }

        int need = definition.collect() - contract.collect;
        if (countMaterial(player, definition.collectMaterial()) < need) {
            return TurnIn.NOT_ENOUGH;
        }

        removeMaterial(player, definition.collectMaterial(), need);
        contract.collect = definition.collect();
        dirty = true;
        notifyTask(player, definition, "task-collect-done", contract.collect, definition.collect());
        checkCompletion(player, definition, contract);
        return TurnIn.SUCCESS;
    }

    // ------------------------------------------------------------------
    // Spawner lifecycle
    // ------------------------------------------------------------------

    /**
     * Called after a spawner has been broken. Removes its failure state and every
     * contract bound to it; other online owners are told why their contract vanished.
     */
    public void onSpawnerBroken(Block block, UUID actor) {
        String key = BlockKey.of(block);
        portable.remove(key);
        spawners.remove(key);
        clearContracts(key, actor);
        dirty = true;
    }

    /** Marks a player-placed spawner as movable without a quest. */
    public void markPortable(Block block) {
        if (block != null && portable.add(BlockKey.of(block))) {
            dirty = true;
        }
    }

    public boolean isPortable(Block block) {
        return block != null && portable.contains(BlockKey.of(block));
    }

    public void clearPortable(Block block) {
        if (block != null && portable.remove(BlockKey.of(block))) {
            dirty = true;
        }
    }

    public void resetFailures(Block block) {
        String key = BlockKey.of(block);
        if (spawners.remove(key) != null) {
            dirty = true;
        }
    }

    public int repair(Block block) {
        SpawnerState state = spawners.remove(BlockKey.of(block));
        if (state == null) {
            return 0;
        }
        dirty = true;
        return state.failures;
    }

    public void reset(UUID uuid, EntityType type) {
        if (type == null) {
            if (data.remove(uuid) != null) {
                dirty = true;
            }
            return;
        }
        Map<String, Contract> map = data.get(uuid);
        if (map == null) {
            return;
        }
        if (map.values().removeIf(contract -> contract.type == type)) {
            dirty = true;
        }
        if (map.isEmpty()) {
            data.remove(uuid);
        }
    }

    // ------------------------------------------------------------------
    // Ticking
    // ------------------------------------------------------------------

    /**
     * One second pulse: fail expired contracts, destroy spawners that reached the
     * failure limit and forget expired anti-farm entries.
     */
    public void tick() {
        long now = System.currentTimeMillis();
        List<Failure> failures = new ArrayList<>();

        Iterator<Map.Entry<UUID, Map<String, Contract>>> players = data.entrySet().iterator();
        while (players.hasNext()) {
            Map.Entry<UUID, Map<String, Contract>> entry = players.next();
            Map<String, Contract> map = entry.getValue();
            Iterator<Map.Entry<String, Contract>> contracts = map.entrySet().iterator();
            while (contracts.hasNext()) {
                Contract contract = contracts.next().getValue();
                if (isGone(contract.key)) {
                    contracts.remove();
                    spawners.remove(contract.key);
                    dirty = true;
                    notifyGone(entry.getKey());
                    continue;
                }
                if (!contract.completed && now > contract.deadline) {
                    contracts.remove();
                    failures.add(new Failure(entry.getKey(), contract.key, contract.type));
                }
            }
            if (map.isEmpty()) {
                players.remove();
            }
        }

        Set<String> destroy = new LinkedHashSet<>();
        for (Failure failure : failures) {
            if (applyFailure(failure)) {
                destroy.add(failure.key);
            }
        }

        if (plugin.settings().destroyOnMaxFailures()) {
            for (String key : new ArrayList<>(spawners.keySet())) {
                SpawnerState state = spawners.get(key);
                if (state != null && state.failures >= plugin.settings().maxFailures()) {
                    destroy.add(key);
                }
            }
        }
        for (String key : destroy) {
            destroySpawner(key, true);
        }

        pruneAntiFarm(now);
    }

    private boolean applyFailure(Failure failure) {
        SpawnerState state = spawners.computeIfAbsent(failure.key, ignored -> new SpawnerState(failure.type));
        state.type = failure.type;
        state.failures++;
        dirty = true;

        int max = plugin.settings().maxFailures();
        ContractDefinition definition = plugin.settings().contract(failure.type);
        String display = definition == null ? "<white>" + SpawnerItems.pretty(failure.type) : definition.display();
        Player player = Bukkit.getPlayer(failure.player);
        if (player != null) {
            plugin.messages().send(player, "contract-failed",
                    Placeholder.parsed("type", display),
                    Placeholder.unparsed("failures", Integer.toString(state.failures)),
                    Placeholder.unparsed("max", Integer.toString(max)));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 0.9f);
            if (state.failures >= max) {
                plugin.messages().send(player, "contract-failed-critical", Placeholder.parsed("type", display));
            }
        }
        return state.failures >= max;
    }

    private boolean destroySpawner(String key, boolean announce) {
        SpawnerState state = spawners.get(key);
        if (state == null) {
            return true;
        }
        BlockKey.Parsed parsed = BlockKey.parse(key);
        if (parsed == null) {
            if (!BlockKey.isValid(key)) {
                portable.remove(key);
                spawners.remove(key);
                clearContracts(key, null);
                return true;
            }
            // The world is not loaded right now (Multiverse, startup). Keep the
            // state and retry instead of losing a contract on an unloaded world.
            return false;
        }
        if (!parsed.world().isChunkLoaded(parsed.x() >> 4, parsed.z() >> 4)) {
            return false;
        }

        Block block = parsed.block();
        if (block.getType() != Material.SPAWNER) {
            portable.remove(key);
            spawners.remove(key);
            clearContracts(key, null);
            return true;
        }

        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        parsed.world().spawnParticle(Particle.LARGE_SMOKE, center, 32, 0.35, 0.35, 0.35, 0.01);
        parsed.world().spawnParticle(Particle.FLAME, center, 14, 0.3, 0.3, 0.3, 0.01);
        parsed.world().playSound(center, Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 0.6f);
        parsed.world().playSound(center, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.6f, 1.3f);
        block.setType(Material.AIR, false);

        portable.remove(key);
        spawners.remove(key);
        clearContracts(key, null);

        if (announce) {
            ContractDefinition definition = plugin.settings().contract(state.type);
            String display = definition == null ? "<white>" + SpawnerItems.pretty(state.type) : definition.display();
            for (Player player : parsed.world().getPlayers()) {
                if (player.getLocation().distanceSquared(center) <= 256.0D) {
                    plugin.messages().send(player, "spawner-destroyed-near",
                            Placeholder.parsed("type", display),
                            Placeholder.unparsed("max", Integer.toString(plugin.settings().maxFailures())));
                }
            }
        }
        return true;
    }

    private void clearContracts(String key, UUID actor) {
        Iterator<Map.Entry<UUID, Map<String, Contract>>> iterator = data.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Map<String, Contract>> entry = iterator.next();
            Contract removed = entry.getValue().remove(key);
            if (removed == null) {
                continue;
            }
            dirty = true;
            if (!entry.getKey().equals(actor)) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player != null) {
                    ContractDefinition definition = plugin.settings().contract(removed.type);
                    String display = definition == null ? "<white>" + SpawnerItems.pretty(removed.type) : definition.display();
                    plugin.messages().send(player, "spawner-lost", Placeholder.parsed("type", display));
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 0.8f);
                }
            }
            if (entry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
    }

    private void expirePlayer(UUID uuid) {
        Map<String, Contract> map = data.get(uuid);
        if (map == null || map.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Failure> failures = new ArrayList<>();
        Iterator<Map.Entry<String, Contract>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Contract contract = iterator.next().getValue();
            if (isGone(contract.key)) {
                iterator.remove();
                spawners.remove(contract.key);
                dirty = true;
                notifyGone(uuid);
                continue;
            }
            if (!contract.completed && now > contract.deadline) {
                iterator.remove();
                failures.add(new Failure(uuid, contract.key, contract.type));
            }
        }
        if (map.isEmpty()) {
            data.remove(uuid);
        }
        if (failures.isEmpty()) {
            return;
        }
        Set<String> destroy = new LinkedHashSet<>();
        for (Failure failure : failures) {
            if (applyFailure(failure)) {
                destroy.add(failure.key);
            }
        }
        for (String key : destroy) {
            destroySpawner(key, true);
        }
    }

    // ------------------------------------------------------------------
    // Anti-farm
    // ------------------------------------------------------------------

    private void recordPlaced(Player player, Block block) {
        long until = System.currentTimeMillis() + plugin.settings().antiFarmResetMinutes() * 60_000L;
        placed.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>())
                .put(BlockKey.of(block), until);
    }

    private boolean isFarmed(Player player, Block block) {
        if (block == null || !plugin.settings().antiFarmEnabled()) {
            return false;
        }
        Map<String, Long> map = placed.get(player.getUniqueId());
        if (map == null) {
            return false;
        }
        String key = BlockKey.of(block);
        Long until = map.get(key);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() >= until) {
            map.remove(key);
            return false;
        }
        return true;
    }

    private void pruneAntiFarm(long now) {
        Iterator<Map.Entry<UUID, Map<String, Long>>> players = placed.entrySet().iterator();
        while (players.hasNext()) {
            Map<String, Long> map = players.next().getValue();
            map.values().removeIf(until -> until <= now);
            if (map.isEmpty()) {
                players.remove();
            }
        }
    }

    private static boolean skipProgress(Player player) {
        GameMode mode = player.getGameMode();
        return mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
    }

    /**
     * Torches and wall torches are different block materials. A task configured
     * for one state accepts the other as well.
     */
    private static boolean matches(Material expected, Material actual) {
        if (expected == actual) {
            return true;
        }
        if (expected == null || actual == null) {
            return false;
        }
        return switch (expected) {
            case TORCH -> actual == Material.WALL_TORCH;
            case WALL_TORCH -> actual == Material.TORCH;
            case SOUL_TORCH -> actual == Material.SOUL_WALL_TORCH;
            case SOUL_WALL_TORCH -> actual == Material.SOUL_TORCH;
            case REDSTONE_TORCH -> actual == Material.REDSTONE_WALL_TORCH;
            case REDSTONE_WALL_TORCH -> actual == Material.REDSTONE_TORCH;
            default -> false;
        };
    }

    // ------------------------------------------------------------------
    // Inventory helpers
    // ------------------------------------------------------------------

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

    // ------------------------------------------------------------------
    // Internal helpers
    // ------------------------------------------------------------------

    private Contract contract(UUID uuid, String key) {
        Map<String, Contract> map = data.get(uuid);
        return map == null ? null : map.get(key);
    }

    private List<Contract> contracts(UUID uuid) {
        Map<String, Contract> map = data.get(uuid);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(map.values());
    }

    private ContractView activeView(UUID uuid) {
        Map<String, Contract> map = data.get(uuid);
        if (map == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        for (Contract contract : map.values()) {
            if (!contract.completed) {
                return view(contract, now);
            }
        }
        return null;
    }

    private static ContractView view(Contract contract, long now) {
        return new ContractView(
                contract.key, contract.type,
                contract.kill, contract.collect, contract.mine, contract.place, contract.breakBlocks,
                contract.completed, contract.startedAt, contract.deadline, now
        );
    }

    private static boolean isGone(String key) {
        if (!BlockKey.isLoaded(key)) {
            return false;
        }
        BlockKey.Parsed parsed = BlockKey.parse(key);
        return parsed != null && parsed.block().getType() != Material.SPAWNER;
    }

    private void notifyGone(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null) {
            return;
        }
        plugin.messages().send(player, "spawner-gone");
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6f, 0.8f);
    }

    private void notifyTask(Player player, ContractDefinition definition, String messageKey, int current, int amount) {
        plugin.messages().send(player, messageKey,
                Placeholder.parsed("type", definition.display()),
                Placeholder.unparsed("current", Integer.toString(current)),
                Placeholder.unparsed("amount", Integer.toString(amount)));
    }

    private void checkCompletion(Player player, ContractDefinition definition, Contract contract) {
        if (contract.completed) {
            return;
        }
        boolean killDone = !definition.hasKill() || contract.kill >= definition.kill();
        boolean collectDone = !definition.hasCollect() || contract.collect >= definition.collect();
        boolean mineDone = !definition.hasMine() || contract.mine >= definition.mine();
        boolean placeDone = !definition.hasPlace() || contract.place >= definition.place();
        boolean breakDone = !definition.hasBreak() || contract.breakBlocks >= definition.breakBlocks();
        if (!(killDone && collectDone && mineDone && placeDone && breakDone)) {
            return;
        }

        contract.completed = true;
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

        plugin.messages().send(player, "contract-complete", Placeholder.parsed("type", definition.display()));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f);
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    private void load() {
        data.clear();
        spawners.clear();
        portable.clear();
        if (!file.exists()) {
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        int version = config.getInt("version", 1);
        if (version < 3) {
            backup(version);
            plugin.getLogger().info("Старый формат contracts.yml (v" + version
                    + ") сохранён в резервную копию; прогресс сброшен, контракты теперь привязаны к блокам.");
            dirty = true;
            saveNow();
            return;
        }

        ConfigurationSection players = config.getConfigurationSection("players");
        if (players != null) {
            for (String rawUuid : players.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(rawUuid);
                } catch (IllegalArgumentException exception) {
                    plugin.getLogger().warning("Пропускаю некорректный UUID в contracts.yml: " + rawUuid);
                    continue;
                }
                ConfigurationSection blocks = players.getConfigurationSection(rawUuid);
                if (blocks == null) {
                    continue;
                }
                Map<String, Contract> map = new HashMap<>();
                for (String key : blocks.getKeys(false)) {
                    if (!BlockKey.isValid(key)) {
                        plugin.getLogger().warning("Пропускаю некорректный ключ спавнера в contracts.yml: " + key);
                        continue;
                    }
                    ConfigurationSection section = blocks.getConfigurationSection(key);
                    if (section == null) {
                        continue;
                    }
                    EntityType type = parseType(section.getString("type"));
                    if (type == null) {
                        plugin.getLogger().warning("Пропускаю контракт без типа в contracts.yml: " + key);
                        continue;
                    }
                    Contract contract = new Contract(key, type);
                    contract.kill = Math.max(0, section.getInt("kill", 0));
                    contract.collect = Math.max(0, section.getInt("collect", 0));
                    contract.mine = Math.max(0, section.getInt("mine", 0));
                    contract.place = Math.max(0, section.getInt("place", 0));
                    contract.breakBlocks = Math.max(0, section.getInt("break", 0));
                    contract.completed = section.getBoolean("completed", false);
                    contract.startedAt = section.getLong("started", 0L);
                    contract.deadline = section.getLong("deadline", contract.startedAt + plugin.settings().timeLimitMillis());
                    if (contract.startedAt <= 0L) {
                        contract.startedAt = System.currentTimeMillis();
                    }
                    if (contract.deadline <= 0L) {
                        contract.deadline = contract.startedAt + plugin.settings().timeLimitMillis();
                    }
                    map.put(key, contract);
                }
                if (!map.isEmpty()) {
                    data.put(uuid, map);
                }
            }
        }

        for (String key : config.getStringList("portable")) {
            if (BlockKey.isValid(key)) {
                portable.add(key);
            } else {
                plugin.getLogger().warning("Пропускаю некорректный переносной ключ в contracts.yml: " + key);
            }
        }

        ConfigurationSection failed = config.getConfigurationSection("spawners");
        if (failed != null) {
            for (String key : failed.getKeys(false)) {
                if (!BlockKey.isValid(key)) {
                    continue;
                }
                ConfigurationSection section = failed.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }
                EntityType type = parseType(section.getString("type"));
                if (type == null) {
                    continue;
                }
                SpawnerState state = new SpawnerState(type);
                state.failures = Math.max(0, section.getInt("failures", 0));
                spawners.put(key, state);
            }
        }
        dirty = false;
    }

    private void backup(int version) {
        try {
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
            File backup = new File(file.getParentFile(), "contracts-v" + version + "-backup-" + stamp + ".yml");
            Files.copy(file.toPath(), backup.toPath());
            plugin.getLogger().info("Резервная копия: " + backup.getName());
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING, "Не удалось создать резервную копию contracts.yml", exception);
        }
    }

    public void saveNow() {
        if (!dirty) {
            return;
        }

        YamlConfiguration config = new YamlConfiguration();
        config.set("version", 3);
        for (Map.Entry<UUID, Map<String, Contract>> playerEntry : data.entrySet()) {
            for (Map.Entry<String, Contract> blockEntry : playerEntry.getValue().entrySet()) {
                Contract contract = blockEntry.getValue();
                String path = "players." + playerEntry.getKey() + "." + blockEntry.getKey();
                config.set(path + ".type", contract.type.name());
                config.set(path + ".kill", contract.kill);
                config.set(path + ".collect", contract.collect);
                config.set(path + ".mine", contract.mine);
                config.set(path + ".place", contract.place);
                config.set(path + ".break", contract.breakBlocks);
                config.set(path + ".completed", contract.completed);
                config.set(path + ".started", contract.startedAt);
                config.set(path + ".deadline", contract.deadline);
            }
        }
        for (Map.Entry<String, SpawnerState> entry : spawners.entrySet()) {
            String path = "spawners." + entry.getKey();
            config.set(path + ".type", entry.getValue().type.name());
            config.set(path + ".failures", entry.getValue().failures);
        }
        config.set("portable", new ArrayList<>(portable));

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

    private static EntityType parseType(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.toUpperCase(Locale.ROOT);
        if (normalized.startsWith("MINECRAFT:")) {
            normalized = normalized.substring("MINECRAFT:".length());
        }
        try {
            return EntityType.valueOf(normalized);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
