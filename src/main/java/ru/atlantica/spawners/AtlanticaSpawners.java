package ru.atlantica.spawners;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import ru.atlantica.spawners.command.SpawnersCommand;
import ru.atlantica.spawners.config.Messages;
import ru.atlantica.spawners.config.Settings;
import ru.atlantica.spawners.contract.ContractManager;
import ru.atlantica.spawners.core.Keys;
import ru.atlantica.spawners.core.SpawnerItems;
import ru.atlantica.spawners.listener.SpawnerListener;

public final class AtlanticaSpawners extends JavaPlugin {

    private Settings settings;
    private Messages messages;
    private Keys keys;
    private SpawnerItems items;
    private ContractManager contracts;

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

        getLogger().info("AtlanticaSpawners включён, контрактов: " + settings.contracts().size());
    }

    @Override
    public void onDisable() {
        if (contracts != null) {
            contracts.shutdown();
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
