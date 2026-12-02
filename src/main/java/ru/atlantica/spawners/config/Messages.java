package ru.atlantica.spawners.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class Messages {

    private final MiniMessage mini = MiniMessage.miniMessage();
    private final FileConfiguration config;

    public Messages(Plugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public String raw(String key) {
        return config.getString(key, key);
    }

    public Component get(String key, TagResolver... resolvers) {
        return mini.deserialize(raw(key), resolvers);
    }

    public List<Component> lore(String key, TagResolver... resolvers) {
        List<String> lines = config.getStringList(key);
        List<Component> components = new ArrayList<>(lines.size());
        for (String line : lines) {
            components.add(mini.deserialize(line, resolvers));
        }
        return components;
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        return mini.deserialize(config.getString("prefix", "") + raw(key), resolvers);
    }

    public void send(CommandSender sender, String key, TagResolver... resolvers) {
        sender.sendMessage(prefixed(key, resolvers));
    }
}
