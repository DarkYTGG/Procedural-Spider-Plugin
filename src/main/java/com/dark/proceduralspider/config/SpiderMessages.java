package com.dark.proceduralspider.config;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Adventure + MiniMessage configurable localization with validated atomic hot reload.
 */
public final class SpiderMessages {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public record Snapshot(String prefix, Map<String, String> entries) {
        public static Snapshot defaults() {
            Map<String, String> m = new HashMap<>();
            m.put("errors.player-only", "<red>Este comando solo puede ser ejecutado por un jugador.</red>");
            m.put("errors.no-spider", "<red>No se encontró ninguna araña procedural cercana.</red>");
            m.put("actions.reloaded", "<green>Configuración y mensajes recargados atómicamente.</green>");
            return new Snapshot("<gradient:#38ef7d:#00d2ff><bold>[SpiderIK]</bold></gradient> ", Collections.unmodifiableMap(m));
        }
    }

    private final AtomicReference<Snapshot> active = new AtomicReference<>(Snapshot.defaults());

    public SpiderConfig.ReloadResult reload(Plugin plugin) {
        Path file = plugin.getDataFolder().toPath().resolve("messages.yml");
        if (!Files.exists(file)) {
            plugin.saveResource("messages.yml", false);
        }
        return reloadFromPath(file);
    }

    public SpiderConfig.ReloadResult reloadFromPath(Path file) {
        if (file == null || !Files.exists(file)) {
            return new SpiderConfig.ReloadResult(false, "messages.yml not found");
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(raw);
            String prefix = yaml.getString("prefix", "<gradient:#38ef7d:#00d2ff><bold>[SpiderIK]</bold></gradient> ");
            Map<String, String> flat = new HashMap<>();
            for (String key : yaml.getKeys(true)) {
                if (!yaml.isConfigurationSection(key)) {
                    String val = yaml.getString(key);
                    if (val != null) {
                        flat.put(key, val);
                    }
                }
            }
            // Validate MiniMessage parsing for prefix
            MM.deserialize(prefix);
            active.set(new Snapshot(prefix, Collections.unmodifiableMap(flat)));
            return new SpiderConfig.ReloadResult(true, "OK");
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException ex) {
            return new SpiderConfig.ReloadResult(false, ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
    }

    public Component component(String key, TagResolver... resolvers) {
        Snapshot snap = active.get();
        String template = snap.entries().getOrDefault(key, "<gray>" + key + "</gray>");
        return MM.deserialize(template, resolvers);
    }

    public Component prefixed(String key, TagResolver... resolvers) {
        Snapshot snap = active.get();
        String template = snap.entries().getOrDefault(key, "<gray>" + key + "</gray>");
        return MM.deserialize(snap.prefix() + template, resolvers);
    }

    public void send(Audience audience, String key, TagResolver... resolvers) {
        if (audience == null) return;
        audience.sendMessage(prefixed(key, resolvers));
    }

    public void actionBar(Audience audience, String key, TagResolver... resolvers) {
        if (audience == null) return;
        audience.sendActionBar(component(key, resolvers));
    }

    public static TagResolver tag(String name, String value) {
        return Placeholder.unparsed(name, value == null ? "" : value);
    }
}
