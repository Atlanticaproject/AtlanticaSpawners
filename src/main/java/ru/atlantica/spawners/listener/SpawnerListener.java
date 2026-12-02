package ru.atlantica.spawners.listener;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.Sound;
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
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.menu.ContractMenu;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SpawnerListener implements Listener {

    private final AtlanticaSpawners plugin;
    private final Map<UUID, Long> clickCooldown = new HashMap<>();

    public SpawnerListener(AtlanticaSpawners plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreakGate(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!SpawnerItems.isSpawner(block) || plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }

        Player player = event.getPlayer();
        boolean bypass = player.hasPermission("atlantica.spawners.bypass");
        if (plugin.settings().requirePermission()
                && !bypass
                && !player.hasPermission("atlantica.spawners.break")) {
            event.setCancelled(true);
            plugin.messages().send(player, "no-permission");
            return;
        }

        EntityType type = SpawnerItems.typeOf(block);
        ContractDefinition definition = type == null ? null : plugin.settings().contract(type);
        if (!bypass && definition != null && !plugin.contracts().isUnlocked(player, type)) {
            event.setCancelled(true);
            int done = plugin.contracts().doneTasks(player, definition);
            plugin.messages().send(player, "break-locked",
                    Placeholder.parsed("type", definition.display()),
                    Placeholder.unparsed("done", Integer.toString(done)),
                    Placeholder.unparsed("total", Integer.toString(definition.totalTasks())));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.0f);
            return;
        }

        event.setDropItems(false);
        event.setExpToDrop(plugin.settings().dropExperience());
    }

    /**
     * Runs after protection plugins had their say, so a cancelled break never drops a spawner item.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreakDrop(BlockBreakEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Block block = event.getBlock();
        if (plugin.settings().disabledWorld(block.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        if (!SpawnerItems.isSpawner(block)) {
            plugin.contracts().addMine(player, block.getType());
            return;
        }

        boolean silk = !plugin.settings().requireSilkTouch()
                || player.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH);
        if (!silk) {
            plugin.messages().send(player, "break-no-silk");
            return;
        }

        EntityType type = SpawnerItems.typeOf(block);
        EntityType dropType = type == null ? EntityType.PIG : type;
        ItemStack drop = plugin.items().create(dropType);
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.2, 0.5), drop);

        ContractDefinition definition = plugin.settings().contract(dropType);
        if (definition != null) {
            plugin.messages().send(player, "break-success", Placeholder.parsed("type", definition.display()));
        } else {
            plugin.messages().send(player, "break-success",
                    Placeholder.parsed("type", "<white>" + SpawnerItems.pretty(dropType)));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getType() != Material.SPAWNER) {
            return;
        }
        EntityType type = plugin.items().readType(event.getItemInHand());
        if (type == null) {
            return;
        }
        BlockState state = block.getState();
        if (state instanceof CreatureSpawner spawner) {
            spawner.setSpawnedType(type);
            spawner.update(true);
        }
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
        if (hand != null && hand.getType() != Material.AIR && !player.isSneaking()) {
            return;
        }

        if (!player.hasPermission("atlantica.spawners.contract")) {
            plugin.messages().send(player, "no-permission");
            return;
        }

        EntityType type = SpawnerItems.typeOf(block);
        if (type == null) {
            return;
        }
        ContractDefinition definition = plugin.settings().contract(type);
        if (definition == null) {
            plugin.messages().send(player, "no-contract-needed",
                    Placeholder.parsed("type", "<white>" + SpawnerItems.pretty(type)));
            return;
        }

        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        new ContractMenu(plugin, player, type, definition).open();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null) {
            plugin.contracts().addKill(killer, event.getEntityType());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (plugin.settings().explosionProof()) {
            event.blockList().removeIf(SpawnerItems::isSpawner);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (plugin.settings().explosionProof()) {
            event.blockList().removeIf(SpawnerItems::isSpawner);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (plugin.settings().pistonProof() && containsSpawner(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (plugin.settings().pistonProof() && containsSpawner(event.getBlocks())) {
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
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null) {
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
        clickCooldown.remove(event.getPlayer().getUniqueId());
    }
}
