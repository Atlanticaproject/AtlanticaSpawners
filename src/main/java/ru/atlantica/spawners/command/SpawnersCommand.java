package ru.atlantica.spawners.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.atlantica.spawners.AtlanticaSpawners;
import ru.atlantica.spawners.config.ContractDefinition;
import ru.atlantica.spawners.contract.ContractManager;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.menu.ContractMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class SpawnersCommand implements CommandExecutor, TabCompleter {

    private final AtlanticaSpawners plugin;

    public SpawnersCommand(AtlanticaSpawners plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("atlantica.spawners.use")) {
            plugin.messages().send(sender, "no-permission");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            help(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "contract" -> contract(sender);
            case "info" -> info(sender);
            case "list" -> list(sender);
            case "give" -> give(sender, args);
            case "set" -> set(sender, args);
            case "reset" -> reset(sender, args);
            case "reload" -> reload(sender);
            default -> plugin.messages().send(sender, "unknown-subcommand");
        }
        return true;
    }

    private void help(CommandSender sender) {
        plugin.messages().send(sender, "help-header");
        sender.sendMessage(plugin.messages().get("help-contract"));
        sender.sendMessage(plugin.messages().get("help-info"));
        sender.sendMessage(plugin.messages().get("help-list"));
        if (sender.hasPermission("atlantica.spawners.admin")) {
            sender.sendMessage(plugin.messages().get("help-give"));
            sender.sendMessage(plugin.messages().get("help-set"));
            sender.sendMessage(plugin.messages().get("help-reset"));
            sender.sendMessage(plugin.messages().get("help-reload"));
        }
    }

    private void contract(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "players-only");
            return;
        }
        if (!player.hasPermission("atlantica.spawners.contract")) {
            plugin.messages().send(sender, "no-permission");
            return;
        }
        Target target = target(player);
        if (target == null) {
            return;
        }
        ContractDefinition definition = plugin.settings().contract(target.type());
        if (definition == null) {
            plugin.messages().send(sender, "unsupported-spawner");
            return;
        }
        new ContractMenu(plugin, player, target.type(), definition, target.block()).open();
    }

    private void info(CommandSender sender) {
        if (sender instanceof Player player) {
            Block block = player.getTargetBlockExact(8);
            EntityType type = SpawnerItems.typeOf(block);
            if (type != null) {
                ContractDefinition definition = plugin.settings().contract(type);
                if (definition == null) {
                    plugin.messages().send(sender, "unsupported-spawner");
                    return;
                }
                ContractManager.ProgressView view = plugin.contracts().view(player, type);
                int done = plugin.contracts().doneTasks(player, definition);
                plugin.messages().send(sender, "info-spawner",
                        Placeholder.parsed("type", definition.display()));
                plugin.messages().send(sender, "info-contract",
                        Placeholder.unparsed("done", Integer.toString(done)),
                        Placeholder.unparsed("total", Integer.toString(definition.totalTasks())),
                        Placeholder.parsed("status", plugin.messages().raw(view.completed() ? "info-ready" : "info-locked")));
                return;
            }
        }
        plugin.messages().send(sender, "info-version",
                Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()));
    }

    private void list(CommandSender sender) {
        List<ContractDefinition> definitions = plugin.settings().sortedContracts();
        plugin.messages().send(sender, "list-header");
        for (ContractDefinition definition : definitions) {
            sender.sendMessage(plugin.messages().get("list-entry",
                    Placeholder.parsed("type", definition.display()),
                    Placeholder.unparsed("kill", Integer.toString(definition.kill())),
                    Placeholder.unparsed("collect", Integer.toString(definition.collect())),
                    Placeholder.unparsed("mine", Integer.toString(definition.mine())),
                    Placeholder.unparsed("place", Integer.toString(definition.place())),
                    Placeholder.unparsed("break", Integer.toString(definition.breakBlocks()))));
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(plugin.messages().get("help-give"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.messages().send(sender, "player-not-found", Placeholder.unparsed("player", args[1]));
            return;
        }
        EntityType type = parseType(args[2]);
        if (type == null || plugin.settings().contract(type) == null) {
            plugin.messages().send(sender, "invalid-type", Placeholder.unparsed("input", args[2]));
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            amount = parseAmount(args[3]);
            if (amount < 1) {
                plugin.messages().send(sender, "invalid-amount");
                return;
            }
        }

        ItemStack item = plugin.items().create(type);
        item.setAmount(amount);
        Map<Integer, ItemStack> leftover = target.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), drop);
        }

        ContractDefinition definition = plugin.settings().contract(type);
        String display = definition != null ? definition.display() : "<white>" + SpawnerItems.pretty(type);
        plugin.messages().send(sender, "give-success",
                Placeholder.unparsed("amount", Integer.toString(amount)),
                Placeholder.parsed("type", display),
                Placeholder.unparsed("player", target.getName()));
        plugin.messages().send(target, "give-received",
                Placeholder.unparsed("amount", Integer.toString(amount)),
                Placeholder.parsed("type", display));
    }

    private void set(CommandSender sender, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "players-only");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(plugin.messages().get("help-set"));
            return;
        }
        EntityType type = parseType(args[1]);
        if (type == null || plugin.settings().contract(type) == null) {
            plugin.messages().send(sender, "invalid-type", Placeholder.unparsed("input", args[1]));
            return;
        }
        Target target = target(player);
        if (target == null) {
            return;
        }

        BlockState state = target.block().getState();
        if (state instanceof CreatureSpawner spawner) {
            spawner.setSpawnedType(type);
            spawner.update(true);
            ContractDefinition definition = plugin.settings().contract(type);
            plugin.messages().send(sender, "set-success",
                    Placeholder.parsed("type", definition != null ? definition.display() : "<white>" + SpawnerItems.pretty(type)));
        }
    }

    private void reset(CommandSender sender, String[] args) {
        if (!admin(sender)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(plugin.messages().get("help-reset"));
            return;
        }

        String name = args[1];
        UUID uuid;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            uuid = online.getUniqueId();
            name = online.getName();
        } else {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
            if (!offline.hasPlayedBefore()) {
                plugin.messages().send(sender, "player-not-found", Placeholder.unparsed("player", name));
                return;
            }
            uuid = offline.getUniqueId();
            if (offline.getName() != null) {
                name = offline.getName();
            }
        }

        EntityType type = null;
        if (args.length >= 3 && !args[2].equalsIgnoreCase("all")) {
            type = parseType(args[2]);
            if (type == null) {
                plugin.messages().send(sender, "invalid-type", Placeholder.unparsed("input", args[2]));
                return;
            }
        }

        plugin.contracts().reset(uuid, type);
        String display = type == null ? "<white>all" : "<white>" + SpawnerItems.pretty(type);
        plugin.messages().send(sender, "reset-success",
                Placeholder.unparsed("player", name),
                Placeholder.parsed("type", display));
    }

    private void reload(CommandSender sender) {
        if (!admin(sender)) {
            return;
        }
        plugin.reloadAll();
        plugin.messages().send(sender, "reloaded");
    }

    private boolean admin(CommandSender sender) {
        if (!sender.hasPermission("atlantica.spawners.admin")) {
            plugin.messages().send(sender, "no-permission");
            return false;
        }
        return true;
    }

    @Nullable
    private Target target(Player player) {
        Block block = player.getTargetBlockExact(8);
        if (block == null) {
            plugin.messages().send(player, "no-target");
            return null;
        }
        if (block.getType() != Material.SPAWNER) {
            plugin.messages().send(player, "not-spawner");
            return null;
        }
        EntityType type = SpawnerItems.typeOf(block);
        if (type == null) {
            plugin.messages().send(player, "not-spawner");
            return null;
        }
        return new Target(block, type);
    }

    @Nullable
    private static EntityType parseType(String raw) {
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

    private static int parseAmount(String raw) {
        try {
            int value = Integer.parseInt(raw);
            return value >= 1 && value <= 64 ? value : -1;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("atlantica.spawners.use")) {
            return List.of();
        }

        if (args.length == 1) {
            List<String> subcommands = new ArrayList<>(List.of("help", "contract", "info", "list"));
            if (sender.hasPermission("atlantica.spawners.admin")) {
                subcommands.addAll(List.of("give", "set", "reset", "reload"));
            }
            return filter(subcommands, args[0]);
        }

        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("reset")) {
                List<String> names = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    names.add(player.getName());
                }
                return filter(names, args[1]);
            }
            if (args[0].equalsIgnoreCase("set")) {
                return filter(typeNames(), args[1]);
            }
            return List.of();
        }

        if (args.length == 3) {
            if (args[0].equalsIgnoreCase("give")) {
                return filter(typeNames(), args[2]);
            }
            if (args[0].equalsIgnoreCase("reset")) {
                List<String> options = new ArrayList<>(typeNames());
                options.add("all");
                return filter(options, args[2]);
            }
            return List.of();
        }

        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            return filter(List.of("1", "8", "16", "32", "64"), args[3]);
        }

        return List.of();
    }

    private List<String> typeNames() {
        List<String> names = new ArrayList<>();
        for (ContractDefinition definition : plugin.settings().sortedContracts()) {
            names.add(definition.type().name().toLowerCase(Locale.ROOT));
        }
        return names;
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(option);
            }
        }
        return result;
    }

    private record Target(Block block, EntityType type) {
    }
}
