package ru.atlantica.spawners.listener;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import ru.atlantica.spawners.AtlanticaSpawners;
import ru.atlantica.spawners.config.ContractDefinition;
import ru.atlantica.spawners.contract.ContractManager;
import ru.atlantica.spawners.core.BlockKey;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.core.TimeFormat;
import ru.atlantica.spawners.menu.ContractMenu;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SpawnerListener implements Listener {

    private record BreakInfo(EntityType type) {
    }

    private final AtlanticaSpawners plugin;
    private final Map<UUID, Long> clickCooldown = new HashMap<>();
    private final Map<UUID, Long> suppressOpen = new HashMap<>();
    private final Map<String, BreakInfo> outcomes = new HashMap<>();
    private final Map<String, Material> brokenMaterials = new HashMap<>();

    public SpawnerListener(AtlanticaSpawners plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreakGate(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }

        Player player = event.getPlayer();
        String key = BlockKey.of(block);
        if (!SpawnerItems.isSpawner(block)) {
            brokenMaterials.put(key, block.getType());
            return;
        }

        boolean bypass = player.hasPermission("atlantica.spawners.bypass");
        if (plugin.settings().requirePermission()
                && !bypass
                && !player.hasPermission("atlantica.spawners.break")) {
            event.setCancelled(true);
            plugin.messages().send(player, "no-permission");
            return;
        }

        EntityType type = SpawnerItems.typeOf(block);
        ContractDefinition definition = plugin.settings().contract(type);
        boolean portable = plugin.contracts().isPortable(block);

        // Natural spawners outside the configured mine set stay untouched. A
        // player-placed spawner stays portable so its owner can pick it up.
        if (definition == null && !portable) {
            event.setCancelled(true);
            plugin.messages().send(player, "unsupported-spawner");
            return;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean pickaxe = tool != null && Tag.ITEMS_PICKAXES.isTagged(tool.getType());
        if (plugin.settings().requirePickaxe() && !pickaxe) {
            event.setCancelled(true);
            plugin.messages().send(player, "break-need-pickaxe");
            return;
        }
        boolean silk = pickaxe && tool.containsEnchantment(Enchantment.SILK_TOUCH);
        if (plugin.settings().requireSilkTouch() && !silk) {
            event.setCancelled(true);
            plugin.messages().send(player, "break-need-silk");
            return;
        }

        boolean completed = definition != null && plugin.contracts().isUnlocked(player, block);
        if (!portable && !completed) {
            event.setCancelled(true);
            plugin.messages().send(player, "break-locked");
            ContractManager.ContractView view = plugin.contracts().view(player, block);
            if (view != null) {
                plugin.messages().send(player, "break-locked-timer",
                        Placeholder.unparsed("time", TimeFormat.remaining(view.remaining())),
                        Placeholder.unparsed("failures", Integer.toString(plugin.contracts().failures(block))),
                        Placeholder.unparsed("max", Integer.toString(plugin.settings().maxFailures())));
            } else {
                plugin.messages().send(player, "break-locked-hint");
            }
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 0.9f);
            return;
        }

        event.setDropItems(false);
        event.setExpToDrop(plugin.settings().dropExperience());
        outcomes.put(key, new BreakInfo(type));
    }

    /**
     * Runs after protection plugins had their say, so a cancelled break never drops
     * a spawner item and never counts as progress.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakDrop(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        String key = BlockKey.of(block);

        BreakInfo info = outcomes.remove(key);
        Material material = brokenMaterials.remove(key);
        if (info == null) {
            if (material != null) {
                plugin.contracts().addMine(player, material, block);
                plugin.contracts().addBreak(player, material, block);
            }
            return;
        }

        plugin.contracts().onSpawnerBroken(block, player.getUniqueId());
        suppressOpen.put(player.getUniqueId(), System.currentTimeMillis() + 1500L);

        ContractDefinition definition = plugin.settings().contract(info.type());
        String display = info.type() == null
                ? "<white>спавнер"
                : (definition == null ? "<white>" + SpawnerItems.pretty(info.type()) : definition.display());

        ItemStack drop = plugin.items().createRegular(info.type());
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.2, 0.5), drop);
        block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                block.getLocation().add(0.5, 0.5, 0.5), 12, 0.3, 0.3, 0.3, 0.0);
        block.getWorld().playSound(block.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.4f);
        plugin.messages().send(player, "break-success", Placeholder.parsed("type", display));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }
        plugin.contracts().addPlace(event.getPlayer(), block.getType(), block);

        if (!SpawnerItems.isSpawner(block)) {
            return;
        }
        EntityType type = plugin.items().readType(event.getItemInHand());
        if (type == null) {
            type = plugin.items().typeOfItem(event.getItemInHand());
        }
        if (type != null) {
            BlockState state = block.getState();
            if (state instanceof CreatureSpawner spawner) {
                spawner.setSpawnedType(type);
                spawner.setDelay(20);
                spawner.setMinSpawnDelay(200);
                spawner.setMaxSpawnDelay(800);
                spawner.setSpawnCount(4);
                spawner.setMaxNearbyEntities(6);
                spawner.update(true);
            }
        }
        if (plugin.items().isTest(event.getItemInHand())) {
            plugin.contracts().clearPortable(block);
        } else {
            plugin.contracts().markPortable(block);
        }
        plugin.contracts().resetFailures(block);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (!plugin.settings().openOnRightClick() || !plugin.settings().contractsEnabled()) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (!SpawnerItems.isSpawner(block) || plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hand = event.getItem();
        boolean empty = hand == null || hand.getType() == Material.AIR;
        boolean pickaxe = hand != null && Tag.ITEMS_PICKAXES.isTagged(hand.getType());
        if (!empty && !pickaxe && !player.isSneaking()) {
            return;
        }

        Long suppressUntil = suppressOpen.get(player.getUniqueId());
        if (suppressUntil != null) {
            if (System.currentTimeMillis() < suppressUntil) {
                return;
            }
            suppressOpen.remove(player.getUniqueId());
        }

        if (plugin.contracts().isPortable(block)) {
            return;
        }

        EntityType type = SpawnerItems.typeOf(block);
        ContractDefinition definition = plugin.settings().contract(type);
        if (definition == null) {
            plugin.messages().send(player, "unsupported-spawner");
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return;
        }
        ContractManager.ContractView view = plugin.contracts().view(player, block);
        if (view != null && view.completed()) {
            return;
        }

        ContractManager.BusyInfo busy = plugin.contracts().busy(BlockKey.of(block), player.getUniqueId());
        if (busy != null) {
            plugin.messages().send(player, "spawner-busy",
                    Placeholder.parsed("owner", busy.name()),
                    Placeholder.unparsed("time", TimeFormat.remaining(busy.remaining())));
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return;
        }

        if (plugin.settings().requirePermission()
                && !player.hasPermission("atlantica.spawners.bypass")
                && !player.hasPermission("atlantica.spawners.contract")) {
            plugin.messages().send(player, "no-permission");
            return;
        }

        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        new ContractMenu(plugin, player, type, definition, block).open();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (plugin.settings().disabledWorld(event.getEntity().getWorld())) {
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer != null) {
            plugin.contracts().addKill(killer, event.getEntityType());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (plugin.settings().explosionProof()
                && !plugin.settings().disabledWorld(event.getBlock().getWorld())) {
            event.blockList().removeIf(SpawnerItems::isSpawner);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (plugin.settings().explosionProof()
                && !plugin.settings().disabledWorld(event.getEntity().getWorld())) {
            event.blockList().removeIf(SpawnerItems::isSpawner);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (plugin.settings().pistonProof()
                && !plugin.settings().disabledWorld(event.getBlock().getWorld())
                && containsSpawner(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (plugin.settings().pistonProof()
                && !plugin.settings().disabledWorld(event.getBlock().getWorld())
                && containsSpawner(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    private static boolean containsSpawner(List<Block> blocks) {
        for (Block block : blocks) {
            if (SpawnerItems.isSpawner(block)) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ContractMenu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = clickCooldown.get(player.getUniqueId());
        if (last != null && now - last < plugin.settings().clickCooldownMs()) {
            return;
        }
        clickCooldown.put(player.getUniqueId(), now);

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        menu.click(event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ContractMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        clickCooldown.remove(uuid);
        suppressOpen.remove(uuid);
    }
}
