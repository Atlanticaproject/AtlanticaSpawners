package ru.atlantica.spawners.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.atlantica.spawners.AtlanticaSpawners;
import ru.atlantica.spawners.config.ContractDefinition;
import ru.atlantica.spawners.contract.ContractManager;
import ru.atlantica.spawners.core.BlockKey;
import ru.atlantica.spawners.core.MaterialNames;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.core.TimeFormat;

import java.util.ArrayList;
import java.util.List;

public final class ContractMenu implements InventoryHolder {

    public static final int TIMER = 2;
    public static final int HEADER = 4;
    public static final int FAILURES = 6;
    public static final int KILL = 18;
    public static final int COLLECT = 20;
    public static final int MINE = 22;
    public static final int PLACE = 24;
    public static final int BREAK = 26;
    public static final int TURN_IN = 31;
    public static final int START = 40;
    public static final int CLOSE = 49;
    public static final int INFO = 53;

    private static final int SIZE = 54;
    private static final int BAR_LENGTH = 10;

    private final AtlanticaSpawners plugin;
    private final Player player;
    private final EntityType type;
    private final ContractDefinition definition;
    private final Block block;
    private final Inventory inventory;

    public ContractMenu(AtlanticaSpawners plugin, Player player, EntityType type,
                        ContractDefinition definition, Block block) {
        this.plugin = plugin;
        this.player = player;
        this.type = type;
        this.definition = definition;
        this.block = block;
        this.inventory = Bukkit.createInventory(
                this,
                SIZE,
                plugin.messages().get("menu-title", Placeholder.parsed("type", definition.display()))
        );
        render();
    }

    public void open() {
        player.openInventory(inventory);
    }

    public void refresh() {
        if (!plugin.settings().contractsEnabled()) {
            render();
            return;
        }
        if (plugin.settings().contract(type) == null) {
            player.closeInventory();
            plugin.messages().send(player, "unsupported-spawner");
            return;
        }
        if (!SpawnerItems.isSpawner(block)) {
            player.closeInventory();
            plugin.messages().send(player, "spawner-lost");
            return;
        }
        render();
    }

    public void click(int rawSlot) {
        if (rawSlot == CLOSE) {
            player.closeInventory();
            return;
        }
        if (rawSlot == INFO) {
            for (Component line : plugin.messages().lore("info-lore",
                    Placeholder.unparsed("minutes", Integer.toString(plugin.settings().timeLimitMinutes())),
                    Placeholder.unparsed("max", Integer.toString(plugin.settings().maxFailures())))) {
                player.sendMessage(plain(line));
            }
            return;
        }
        if (rawSlot == START) {
            handleStart();
            return;
        }
        if ((rawSlot == TURN_IN || rawSlot == COLLECT) && definition.hasCollect()) {
            handleTurnIn();
        }
    }

    private void handleStart() {
        if (!plugin.settings().contractsEnabled()) {
            plugin.messages().send(player, "contract-disabled");
            return;
        }
        ContractManager.StartResult result = plugin.contracts().begin(player, block, type);
        switch (result) {
            case STARTED -> refresh();
            case ALREADY_STARTED -> {
                ContractManager.ContractView view = plugin.contracts().view(player, block);
                plugin.messages().send(player, "contract-already-started",
                        Placeholder.parsed("type", definition.display()),
                        Placeholder.unparsed("time", view == null ? "0:00" : TimeFormat.remaining(view.remaining())));
            }
            case ALREADY_COMPLETED -> plugin.messages().send(player, "contract-already-completed",
                    Placeholder.parsed("type", definition.display()));
            case ACTIVE_ELSEWHERE -> {
                ContractManager.ContractView active = plugin.contracts().active(player);
                plugin.messages().send(player, "contract-active-other",
                        Placeholder.parsed("type", active == null ? definition.display() : display(active.type())),
                        Placeholder.unparsed("time", active == null ? "0:00" : TimeFormat.remaining(active.remaining())));
                if (active != null) {
                    BlockKey.Parsed parsed = BlockKey.parse(active.key());
                    plugin.messages().send(player, "contract-active-other-where",
                            Placeholder.unparsed("coords", parsed == null ? "?" : parsed.coords()));
                }
            }
            case BUSY -> {
                ContractManager.BusyInfo busy = plugin.contracts().busy(BlockKey.of(block), player.getUniqueId());
                plugin.messages().send(player, "spawner-busy",
                        Placeholder.parsed("owner", busy == null ? "игрок" : busy.name()),
                        Placeholder.unparsed("time", busy == null ? "0:00" : TimeFormat.remaining(busy.remaining())));
            }
            case DISABLED -> plugin.messages().send(player, "contract-disabled");
            case UNAVAILABLE -> {
                player.closeInventory();
                plugin.messages().send(player, "spawner-gone");
            }
        }
    }

    private void handleTurnIn() {
        ContractManager.TurnIn result = plugin.contracts().turnIn(player, block);
        switch (result) {
            case SUCCESS -> {
                ContractManager.ContractView view = plugin.contracts().view(player, block);
                plugin.messages().send(player, "turn-in-success",
                        Placeholder.unparsed("current", Integer.toString(view == null ? definition.collect() : view.collect())),
                        Placeholder.unparsed("amount", Integer.toString(definition.collect())));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
                refresh();
                if (view != null && view.completed()) {
                    player.closeInventory();
                }
            }
            case ALREADY_DONE -> plugin.messages().send(player, "turn-in-done");
            case NOT_ENOUGH -> {
                ContractManager.ContractView view = plugin.contracts().view(player, block);
                int current = view == null ? 0 : view.collect();
                int remaining = definition.collect() - current;
                int have = ContractManager.countMaterial(player, definition.collectMaterial());
                int shortage = Math.max(0, remaining - have);
                plugin.messages().send(player, "not-enough-items",
                        Placeholder.unparsed("need", Integer.toString(shortage)),
                        Placeholder.parsed("material", materialName(definition.collectMaterial())));
            }
            case NOT_STARTED -> plugin.messages().send(player, "contract-not-started");
            case NOT_AVAILABLE -> {
            }
        }
    }

    private void render() {
        ItemStack inner = item(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), List.of());
        ItemStack border = item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int slot = 0; slot < SIZE; slot++) {
            boolean edge = slot < 9 || slot >= 45 || slot % 9 == 0 || slot % 9 == 8;
            inventory.setItem(slot, edge ? border : inner);
        }

        ContractManager.ContractView view = plugin.contracts().view(player, block);
        ContractManager.ContractView other = plugin.settings().oneActivePerPlayer()
                ? plugin.contracts().active(player) : null;
        if (other != null && other.key().equals(BlockKey.of(block))) {
            other = null;
        }
        int failures = plugin.contracts().failures(block);

        inventory.setItem(TIMER, timerItem(view));
        inventory.setItem(HEADER, headerItem(view, failures));
        inventory.setItem(FAILURES, failuresItem(failures));

        int kill = view == null ? 0 : view.kill();
        int collect = view == null ? 0 : view.collect();
        int mine = view == null ? 0 : view.mine();
        int place = view == null ? 0 : view.place();
        int breakBlocks = view == null ? 0 : view.breakBlocks();
        boolean started = view != null;

        if (definition.hasKill()) {
            inventory.setItem(KILL, taskItem(Material.IRON_SWORD, "task-kill", "task-kill-lore",
                    kill, definition.kill(), started,
                    List.of(Placeholder.unparsed("amount", Integer.toString(definition.kill()))), false));
        } else {
            inventory.setItem(KILL, pane());
        }
        if (definition.hasCollect()) {
            inventory.setItem(COLLECT, taskItem(definition.collectMaterial(), "task-collect", "task-collect-lore",
                    collect, definition.collect(), started,
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.collect())),
                            Placeholder.parsed("material", materialName(definition.collectMaterial()))
                    ), true));
            inventory.setItem(TURN_IN, turnInItem(view));
        } else {
            inventory.setItem(COLLECT, pane());
            inventory.setItem(TURN_IN, pane());
        }
        if (definition.hasMine()) {
            inventory.setItem(MINE, taskItem(definition.mineMaterial(), "task-mine", "task-mine-lore",
                    mine, definition.mine(), started,
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.mine())),
                            Placeholder.parsed("material", materialName(definition.mineMaterial()))
                    ), false));
        } else {
            inventory.setItem(MINE, pane());
        }
        if (definition.hasPlace()) {
            String placeLore = isTorch(definition.placeMaterial())
                    ? "task-place-lore-torch" : "task-place-lore";
            inventory.setItem(PLACE, taskItem(definition.placeMaterial(), "task-place", placeLore,
                    place, definition.place(), started,
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.place())),
                            Placeholder.parsed("material", materialName(definition.placeMaterial()))
                    ), false));
        } else {
            inventory.setItem(PLACE, pane());
        }
        if (definition.hasBreak()) {
            inventory.setItem(BREAK, taskItem(definition.breakMaterial(), "task-break", "task-break-lore",
                    breakBlocks, definition.breakBlocks(), started,
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.breakBlocks())),
                            Placeholder.parsed("material", materialName(definition.breakMaterial()))
                    ), false));
        } else {
            inventory.setItem(BREAK, pane());
        }

        inventory.setItem(START, startItem(view, other));
        inventory.setItem(CLOSE, item(Material.BARRIER,
                plugin.messages().get("close-name"), List.of()));
        inventory.setItem(INFO, item(Material.BOOK,
                plugin.messages().get("info-name"),
                plugin.messages().lore("info-lore",
                        Placeholder.unparsed("minutes", Integer.toString(plugin.settings().timeLimitMinutes())),
                        Placeholder.unparsed("max", Integer.toString(plugin.settings().maxFailures())))));
    }

    private ItemStack timerItem(ContractManager.ContractView view) {
        int minutes = plugin.settings().timeLimitMinutes();
        if (view == null) {
            return item(Material.CLOCK,
                    plugin.messages().get("timer-name-idle"),
                    plugin.messages().lore("timer-lore-idle",
                            Placeholder.unparsed("minutes", Integer.toString(minutes))));
        }
        if (view.completed()) {
            return item(Material.CLOCK,
                    plugin.messages().get("timer-name-done"),
                    plugin.messages().lore("timer-lore-done"));
        }

        double ratio = (double) view.remaining() / (double) view.total();
        String nameKey = ratio > 0.5D ? "timer-name-ok" : ratio > 0.2D ? "timer-name-warn" : "timer-name-danger";
        List<Component> lore = new ArrayList<>(plugin.messages().lore("timer-lore-running",
                Placeholder.unparsed("minutes", Integer.toString(minutes))));
        lore.add(timeBar(view));
        return item(Material.CLOCK,
                plugin.messages().get(nameKey,
                        Placeholder.unparsed("time", TimeFormat.remaining(view.remaining()))),
                lore);
    }

    private ItemStack headerItem(ContractManager.ContractView view, int failures) {
        int done = view == null ? 0 : definition.doneTasks(
                view.kill(), view.collect(), view.mine(), view.place(), view.breakBlocks());
        int total = definition.totalTasks();
        String statusKey;
        if (!plugin.settings().contractsEnabled()) {
            statusKey = "info-status-disabled";
        } else if (view == null) {
            statusKey = failures >= plugin.settings().maxFailures() ? "info-status-critical" : "info-status-idle";
        } else if (view.completed()) {
            statusKey = "info-status-ready";
        } else {
            statusKey = "info-status-running";
        }

        BlockKey.Parsed parsed = BlockKey.parse(BlockKey.of(block));
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.messages().get("header-status",
                Placeholder.parsed("status", plugin.messages().raw(statusKey))));
        lore.add(plugin.messages().get("header-tasks",
                Placeholder.unparsed("done", Integer.toString(done)),
                Placeholder.unparsed("total", Integer.toString(total))));
        lore.add(bar(done, total, BAR_LENGTH));
        if (parsed != null) {
            lore.add(plugin.messages().get("header-coords",
                    Placeholder.unparsed("world", parsed.world().getName()),
                    Placeholder.unparsed("x", Integer.toString(parsed.x())),
                    Placeholder.unparsed("y", Integer.toString(parsed.y())),
                    Placeholder.unparsed("z", Integer.toString(parsed.z()))));
        }
        return item(definition.icon(),
                plugin.messages().get("header-name", Placeholder.parsed("type", definition.display())),
                lore);
    }

    private ItemStack failuresItem(int failures) {
        int max = plugin.settings().maxFailures();
        if (failures <= 0) {
            return item(Material.SKELETON_SKULL,
                    plugin.messages().get("failures-name-none"),
                    plugin.messages().lore("failures-lore-none", Placeholder.unparsed("max", Integer.toString(max))));
        }
        int left = Math.max(0, max - failures);
        Material material = failures >= max ? Material.WITHER_SKELETON_SKULL : Material.SKELETON_SKULL;
        String nameKey = failures >= max ? "failures-name-critical" : "failures-name";
        String loreKey = failures >= max ? "failures-lore-critical" : "failures-lore";
        return item(material,
                plugin.messages().get(nameKey,
                        Placeholder.unparsed("failures", Integer.toString(failures)),
                        Placeholder.unparsed("max", Integer.toString(max))),
                plugin.messages().lore(loreKey,
                        Placeholder.unparsed("left", Integer.toString(left)),
                        Placeholder.unparsed("max", Integer.toString(max))));
    }

    private ItemStack taskItem(
            Material icon,
            String nameKey,
            String loreKey,
            int current,
            int amount,
            boolean started,
            List<TagResolver> descriptionResolvers,
            boolean collectHint
    ) {
        boolean done = started && current >= amount;
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.messages().get(loreKey, descriptionResolvers.toArray(TagResolver[]::new)));
        lore.add(plugin.messages().get("task-progress",
                Placeholder.unparsed("current", Integer.toString(current)),
                Placeholder.unparsed("amount", Integer.toString(amount))));
        lore.add(bar(started ? current : 0, amount, BAR_LENGTH));
        if (done) {
            lore.add(plugin.messages().get("task-done"));
        } else if (!started) {
            lore.add(plugin.messages().get("task-not-started"));
        } else if (collectHint) {
            lore.add(plugin.messages().get("task-hint-collect"));
        }
        return item(icon, plugin.messages().get(nameKey), lore);
    }

    private ItemStack turnInItem(ContractManager.ContractView view) {
        if (view == null) {
            return item(Material.GRAY_DYE,
                    plugin.messages().get("turn-in-idle-name"),
                    List.of(plugin.messages().get("turn-in-idle-lore")));
        }
        int remaining = definition.collect() - view.collect();
        if (view.completed() || remaining <= 0) {
            return item(Material.LIME_DYE,
                    plugin.messages().get("turn-in-done-name"),
                    List.of(plugin.messages().get("turn-in-done-lore")));
        }
        int have = ContractManager.countMaterial(player, definition.collectMaterial());
        return item(definition.collectMaterial(),
                plugin.messages().get("turn-in-name"),
                List.of(
                        plugin.messages().get("turn-in-lore",
                                Placeholder.unparsed("need", Integer.toString(remaining)),
                                Placeholder.parsed("material", materialName(definition.collectMaterial()))),
                        plugin.messages().get("turn-in-have",
                                Placeholder.unparsed("have", Integer.toString(have))),
                        plugin.messages().get("turn-in-click")
                ));
    }

    private ItemStack startItem(ContractManager.ContractView view, ContractManager.ContractView other) {
        if (!plugin.settings().contractsEnabled()) {
            return item(Material.GRAY_CONCRETE,
                    plugin.messages().get("start-name-disabled"),
                    plugin.messages().lore("start-lore-disabled"));
        }
        if (view != null && view.completed()) {
            return item(Material.LIME_CONCRETE,
                    plugin.messages().get("start-name-completed"),
                    plugin.messages().lore("start-lore-completed"));
        }
        if (view != null) {
            return item(Material.CLOCK,
                    plugin.messages().get("start-name-running"),
                    plugin.messages().lore("start-lore-running",
                            Placeholder.unparsed("time", TimeFormat.remaining(view.remaining()))));
        }
        if (other != null) {
            BlockKey.Parsed parsed = BlockKey.parse(other.key());
            return item(Material.RED_CONCRETE,
                    plugin.messages().get("start-name-other"),
                    plugin.messages().lore("start-lore-other",
                            Placeholder.parsed("type", display(other.type())),
                            Placeholder.unparsed("time", TimeFormat.remaining(other.remaining())),
                            Placeholder.unparsed("coords", parsed == null ? "?" : parsed.coords())));
        }
        return item(Material.LIME_CONCRETE,
                plugin.messages().get("start-name"),
                plugin.messages().lore("start-lore",
                        Placeholder.unparsed("minutes", Integer.toString(plugin.settings().timeLimitMinutes())),
                        Placeholder.unparsed("max", Integer.toString(plugin.settings().maxFailures()))));
    }

    private Component timeBar(ContractManager.ContractView view) {
        int filled = (int) Math.round((double) BAR_LENGTH * Math.min(1.0D, (double) view.remaining() / (double) view.total()));
        filled = Math.max(0, Math.min(BAR_LENGTH, filled));
        Component bar = Component.empty();
        for (int index = 0; index < BAR_LENGTH; index++) {
            bar = bar.append(plugin.messages().get(index < filled ? "bar-filled" : "bar-empty"));
        }
        return bar;
    }

    private Component bar(int current, int amount, int length) {
        int filled = amount <= 0 ? length : (int) Math.round((double) length * Math.min(current, amount) / amount);
        filled = Math.max(0, Math.min(length, filled));
        Component bar = Component.empty();
        for (int index = 0; index < length; index++) {
            bar = bar.append(plugin.messages().get(index < filled ? "bar-filled" : "bar-empty"));
        }
        return bar;
    }

    private String display(EntityType type) {
        ContractDefinition definition = plugin.settings().contract(type);
        return definition == null ? "<white>" + SpawnerItems.pretty(type) : definition.display();
    }

    private ItemStack pane() {
        return item(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
    }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plain(name));
        if (!lore.isEmpty()) {
            meta.lore(lore.stream().map(ContractMenu::plain).toList());
        }
        item.setItemMeta(meta);
        return item;
    }

    private static Component plain(Component component) {
        return component.decoration(TextDecoration.ITALIC, false);
    }

    private static String materialName(Material material) {
        return MaterialNames.pretty(material);
    }

    private static boolean isTorch(Material material) {
        return material == Material.TORCH || material == Material.WALL_TORCH
                || material == Material.SOUL_TORCH || material == Material.SOUL_WALL_TORCH
                || material == Material.REDSTONE_TORCH || material == Material.REDSTONE_WALL_TORCH;
    }

    public Player player() {
        return player;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
