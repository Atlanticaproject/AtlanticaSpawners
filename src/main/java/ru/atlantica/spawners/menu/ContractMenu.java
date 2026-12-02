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
import ru.atlantica.spawners.core.MaterialNames;

import java.util.ArrayList;
import java.util.List;

public final class ContractMenu implements InventoryHolder {

    public static final int HEADER = 4;
    public static final int KILL = 18;
    public static final int COLLECT = 20;
    public static final int MINE = 22;
    public static final int PLACE = 24;
    public static final int BREAK = 26;
    public static final int TURN_IN = 31;
    public static final int NEXT = 40;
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
        if (!plugin.contracts().bind(player, type, block)) {
            plugin.messages().send(player, "contract-other-spawner");
            return;
        }
        player.openInventory(inventory);
    }

    public void click(int rawSlot) {
        if (rawSlot == CLOSE) {
            player.closeInventory();
            return;
        }
        if (rawSlot == TURN_IN || rawSlot == COLLECT) {
            handleTurnIn();
        }
    }

    private void handleTurnIn() {
        ContractManager.TurnIn result = plugin.contracts().turnIn(player, type);
        switch (result) {
            case SUCCESS -> {
                ContractManager.ProgressView view = plugin.contracts().view(player, type);
                plugin.messages().send(player, "turn-in-success",
                        Placeholder.unparsed("current", Integer.toString(view.collect())),
                        Placeholder.unparsed("amount", Integer.toString(definition.collect())));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
                if (view.completed()) {
                    player.closeInventory();
                } else {
                    render();
                }
            }
            case ALREADY_DONE -> plugin.messages().send(player, "turn-in-done");
            case NOT_ENOUGH -> {
                ContractManager.ProgressView view = plugin.contracts().view(player, type);
                int remaining = definition.collect() - view.collect();
                int have = ContractManager.countMaterial(player, definition.collectMaterial());
                int shortage = Math.max(0, remaining - have);
                plugin.messages().send(player, "not-enough-items",
                        Placeholder.unparsed("need", Integer.toString(shortage)),
                        Placeholder.parsed("material", materialName(definition.collectMaterial())));
            }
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

        ContractManager.ProgressView view = plugin.contracts().view(player, type);
        int doneTasks = plugin.contracts().doneTasks(player, definition);
        int totalTasks = definition.totalTasks();

        inventory.setItem(HEADER, header(view, doneTasks, totalTasks));

        if (definition.hasKill()) {
            inventory.setItem(KILL, taskItem(
                    Material.IRON_SWORD,
                    "task-kill",
                    "task-kill-lore",
                    view.kill(),
                    definition.kill(),
                    List.of(Placeholder.unparsed("amount", Integer.toString(definition.kill()))),
                    false
            ));
        }
        if (definition.hasCollect()) {
            inventory.setItem(COLLECT, taskItem(
                    definition.collectMaterial(),
                    "task-collect",
                    "task-collect-lore",
                    view.collect(),
                    definition.collect(),
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.collect())),
                            Placeholder.parsed("material", materialName(definition.collectMaterial()))
                    ),
                    true
            ));
            inventory.setItem(TURN_IN, turnInItem(view));
        }
        if (definition.hasMine()) {
            inventory.setItem(MINE, taskItem(
                    definition.mineMaterial(),
                    "task-mine",
                    "task-mine-lore",
                    view.mine(),
                    definition.mine(),
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.mine())),
                            Placeholder.parsed("material", materialName(definition.mineMaterial()))
                    ),
                    false
            ));
        }
        if (definition.hasPlace()) {
            inventory.setItem(PLACE, taskItem(
                    definition.placeMaterial(),
                    "task-place",
                    "task-place-lore",
                    view.place(),
                    definition.place(),
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.place())),
                            Placeholder.parsed("material", materialName(definition.placeMaterial()))
                    ),
                    false
            ));
        }
        if (definition.hasBreak()) {
            inventory.setItem(BREAK, taskItem(
                    definition.breakMaterial(),
                    "task-break",
                    "task-break-lore",
                    view.breakBlocks(),
                    definition.breakBlocks(),
                    List.of(
                            Placeholder.unparsed("amount", Integer.toString(definition.breakBlocks())),
                            Placeholder.parsed("material", materialName(definition.breakMaterial()))
                    ),
                    false
            ));
        }

        inventory.setItem(NEXT, nextStep(view));
        inventory.setItem(INFO, item(
                Material.BOOK,
                plugin.messages().get("info-name"),
                plugin.messages().lore("info-lore")
        ));
        inventory.setItem(CLOSE, item(
                Material.BARRIER,
                plugin.messages().get("close-name"),
                List.of()
        ));
    }

    private ItemStack header(ContractManager.ProgressView view, int doneTasks, int totalTasks) {
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.messages().get("header-progress",
                Placeholder.unparsed("done", Integer.toString(doneTasks)),
                Placeholder.unparsed("total", Integer.toString(totalTasks))));
        lore.add(bar(doneTasks, totalTasks));
        lore.add(plugin.messages().get(view.completed() ? "header-ready" : "header-locked"));
        lore.add(plugin.messages().get("header-hint"));
        return item(Material.SPAWNER,
                plugin.messages().get("header-name", Placeholder.parsed("type", definition.display())),
                lore);
    }

    private ItemStack taskItem(
            Material icon,
            String nameKey,
            String loreKey,
            int current,
            int amount,
            List<TagResolver> descriptionResolvers,
            boolean collectHint
    ) {
        boolean done = current >= amount;
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.messages().get(loreKey, descriptionResolvers.toArray(TagResolver[]::new)));
        lore.add(plugin.messages().get("task-progress",
                Placeholder.unparsed("current", Integer.toString(current)),
                Placeholder.unparsed("amount", Integer.toString(amount))));
        lore.add(bar(current, amount));
        if (done) {
            lore.add(plugin.messages().get("task-done"));
        } else if (collectHint) {
            lore.add(plugin.messages().get("task-hint-collect"));
        }
        return item(icon, plugin.messages().get(nameKey), lore);
    }

    private ItemStack nextStep(ContractManager.ProgressView view) {
        if (view.completed()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-done")));
        }
        if (definition.hasKill() && view.kill() < definition.kill()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-kill",
                            Placeholder.unparsed("left", Integer.toString(definition.kill() - view.kill())),
                            Placeholder.parsed("type", definition.display()))));
        }
        if (definition.hasCollect() && view.collect() < definition.collect()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-collect",
                            Placeholder.unparsed("left", Integer.toString(definition.collect() - view.collect())),
                            Placeholder.parsed("material", materialName(definition.collectMaterial())))));
        }
        if (definition.hasMine() && view.mine() < definition.mine()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-mine",
                            Placeholder.unparsed("left", Integer.toString(definition.mine() - view.mine())),
                            Placeholder.parsed("material", materialName(definition.mineMaterial())))));
        }
        if (definition.hasPlace() && view.place() < definition.place()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-place",
                            Placeholder.unparsed("left", Integer.toString(definition.place() - view.place())),
                            Placeholder.parsed("material", materialName(definition.placeMaterial())))));
        }
        if (definition.hasBreak() && view.breakBlocks() < definition.breakBlocks()) {
            return item(Material.COMPASS,
                    plugin.messages().get("next-name"),
                    List.of(plugin.messages().get("next-break",
                            Placeholder.unparsed("left", Integer.toString(definition.breakBlocks() - view.breakBlocks())),
                            Placeholder.parsed("material", materialName(definition.breakMaterial())))));
        }
        return item(Material.COMPASS,
                plugin.messages().get("next-name"),
                List.of(plugin.messages().get("next-done")));
    }

    private ItemStack turnInItem(ContractManager.ProgressView view) {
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

    private Component bar(int current, int amount) {
        int filled = amount <= 0 ? BAR_LENGTH : (int) Math.round((double) BAR_LENGTH * Math.min(current, amount) / amount);
        filled = Math.max(0, Math.min(BAR_LENGTH, filled));
        Component bar = Component.empty();
        for (int index = 0; index < BAR_LENGTH; index++) {
            bar = bar.append(plugin.messages().get(index < filled ? "bar-filled" : "bar-empty"));
        }
        return bar;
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

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
