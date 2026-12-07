package ru.atlantica.spawners;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import ru.atlantica.spawners.command.SpawnersCommand;
import ru.atlantica.spawners.config.ContractDefinition;
import ru.atlantica.spawners.config.Messages;
import ru.atlantica.spawners.config.Settings;
import ru.atlantica.spawners.contract.ContractManager;
import ru.atlantica.spawners.core.Keys;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.core.TimeFormat;
import ru.atlantica.spawners.listener.SpawnerListener;
import ru.atlantica.spawners.menu.ContractMenu;

import java.io.File;

public final class AtlanticaSpawners extends JavaPlugin {

    private Settings settings;
    private Messages messages;
    private Keys keys;
    private SpawnerItems items;
    private ContractManager contracts;
    private BukkitTask pulse;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }

        this.settings = Settings.load(getConfig(), getLogger());
        this.messages = new Messages(this);
        this.keys = new Keys(this);
        this.items = new SpawnerItems(this);
        this.contracts = new ContractManager(this);

        getServer().getPluginManager().registerEvents(new SpawnerListener(this), this);

        PluginCommand command = getCommand("spawners");
        if (command == null) {
            getLogger().severe("Команда spawners не найдена в plugin.yml");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        SpawnersCommand handler = new SpawnersCommand(this);
        command.setExecutor(handler);
        command.setTabCompleter(handler);

        this.pulse = getServer().getScheduler().runTaskTimer(this, this::pulse, 20L, 20L);

        getLogger().info("AtlanticaSpawners включён: " + settings.contracts().size()
                + " своих контрактов, " + settings.automaticCount() + " автоматических, лимит: "
                + settings.timeLimitMinutes() + " мин, провалов до разрушения: " + settings.maxFailures());
    }

    @Override
    public void onDisable() {
        if (pulse != null) {
            pulse.cancel();
            pulse = null;
        }
        if (contracts != null) {
            contracts.shutdown();
        }
    }

    /**
     * One-second pulse: expire contracts, destroy failed spawners, refresh open
     * menus and push the countdown into the action bar.
     */
    private void pulse() {
        contracts.tick();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top.getHolder() instanceof ContractMenu menu) {
                menu.refresh();
            }
            if (!settings.actionBarTimer()) {
                continue;
            }
            ContractManager.ContractView active = contracts.active(player);
            if (active == null || active.completed()) {
                continue;
            }
            ContractDefinition definition = settings.contract(active.type());
            String display = definition == null ? "<white>" + SpawnerItems.pretty(active.type()) : definition.display();
            player.sendActionBar(messages.get("actionbar-timer",
                    Placeholder.parsed("type", display),
                    Placeholder.unparsed("time", TimeFormat.remaining(active.remaining())),
                    Placeholder.unparsed("failures", Integer.toString(contracts.failures(active.key()))),
                    Placeholder.unparsed("max", Integer.toString(settings.maxFailures()))));
        }
    }

    public void reloadAll() {
        contracts.saveNow();
        reloadConfig();
        this.settings = Settings.load(getConfig(), getLogger());
        this.messages = new Messages(this);
        contracts.restartAutosave();
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public Keys keys() {
        return keys;
    }

    public SpawnerItems items() {
        return items;
    }

    public ContractManager contracts() {
        return contracts;
    }
}
