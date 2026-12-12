package com.dark.proceduralspider.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Validated, immutable, atomically swappable configuration for ProceduralSpider.
 * Pipeline: read -> parse -> validate -> immutable snapshot -> atomic swap.
 * All subsystems here are HOT_RELOAD safe; existing spiders preserve valid runtime state.
 */
public final class SpiderConfig {
    private static final Set<String> VALID_PRESETS = Set.of(
            "spider", "cave_spider", "hexbot", "octobot", "quadbot", "stealth", "octopod", "hexapod", "quadruped", "biped"
    );

    public record Snapshot(
            int schemaVersion,
            int maxSpiders,
            int maxSpidersPerPlayer,
            double minScale,
            double maxScale,
            String defaultPreset,
            int defaultSegments,
            double defaultSegmentLength,
            double defaultScale,
            boolean defaultGripEnabled,
            boolean defaultCloakEnabled,
            boolean showLaserDot,
            float viewRange,
            boolean spiderRepulsion,
            boolean tridentInteraction,
            boolean waterParticles,
            long toolCooldownMs
    ) {
        public static Snapshot defaults() {
            return new Snapshot(
                    1, 16, 4, 0.35, 3.5,
                    "spider", 4, 1.0, 1.0,
                    true, false, true,
                    1.5f, true, true, true,
                    180L
            );
        }
    }

    public record ReloadResult(boolean success, String detail) {
    }

    private final AtomicReference<Snapshot> active = new AtomicReference<>(Snapshot.defaults());

    public Snapshot get() {
        return active.get();
    }

    public ReloadResult reload(Plugin plugin) {
        plugin.saveDefaultConfig();
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        return reloadFromPath(file);
    }

    public ReloadResult reloadFromPath(Path file) {
        if (file == null || !Files.exists(file)) {
            return new ReloadResult(false, "config.yml not found");
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(raw);
            Snapshot parsed = parseAndValidate(yaml);
            active.set(parsed);
            return new ReloadResult(true, "OK");
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException ex) {
            return new ReloadResult(false, ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
    }

    private static Snapshot parseAndValidate(YamlConfiguration yaml) {
        int schemaVersion = yaml.getInt("schema-version", 1);
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schema-version must be >= 1");
        }

        int maxSpiders = yaml.getInt("limits.max-spiders", 16);
        int maxPerPlayer = yaml.getInt("limits.max-spiders-per-player", 4);
        double minScale = yaml.getDouble("limits.min-scale", 0.35);
        double maxScale = yaml.getDouble("limits.max-scale", 3.5);
        if (maxSpiders < 1 || maxSpiders > 128) {
            throw new IllegalArgumentException("limits.max-spiders must be in [1, 128]");
        }
        if (maxPerPlayer < 1 || maxPerPlayer > maxSpiders) {
            throw new IllegalArgumentException("limits.max-spiders-per-player must be in [1, max-spiders]");
        }
        if (!Double.isFinite(minScale) || !Double.isFinite(maxScale) || minScale < 0.1 || maxScale > 10.0 || minScale > maxScale) {
            throw new IllegalArgumentException("limits.min-scale / max-scale invalid");
        }

        String preset = yaml.getString("defaults.preset", "spider").trim().toLowerCase(Locale.ROOT);
        if (!VALID_PRESETS.contains(preset)) {
            throw new IllegalArgumentException("defaults.preset unknown: " + preset);
        }
        int segments = yaml.getInt("defaults.segments", 4);
        if (segments < 2 || segments > 6) {
            throw new IllegalArgumentException("defaults.segments must be in [2, 6]");
        }
        double segLen = yaml.getDouble("defaults.segment-length", 1.0);
        if (!Double.isFinite(segLen) || segLen < 0.3 || segLen > 3.0) {
            throw new IllegalArgumentException("defaults.segment-length must be in [0.3, 3.0]");
        }
        double defScale = yaml.getDouble("defaults.scale", 1.0);
        if (!Double.isFinite(defScale) || defScale < minScale || defScale > maxScale) {
            throw new IllegalArgumentException("defaults.scale must be within [min-scale, max-scale]");
        }

        boolean grip = yaml.getBoolean("defaults.grip-enabled", true);
        boolean cloak = yaml.getBoolean("defaults.cloak-enabled", false);
        boolean showLaser = yaml.getBoolean("defaults.show-laser-dot", true);

        float viewRange = (float) yaml.getDouble("rendering.view-range", 1.5);
        if (!Float.isFinite(viewRange) || viewRange < 0.25f || viewRange > 6.0f) {
            throw new IllegalArgumentException("rendering.view-range must be in [0.25, 6.0]");
        }
        boolean repulsion = yaml.getBoolean("rendering.spider-repulsion", true);
        boolean trident = yaml.getBoolean("rendering.trident-interaction", true);
        boolean water = yaml.getBoolean("rendering.water-particles", true);

        long cooldownMs = yaml.getLong("security.tool-cooldown-ms", 180L);
        if (cooldownMs < 0L || cooldownMs > 5000L) {
            throw new IllegalArgumentException("security.tool-cooldown-ms must be in [0, 5000]");
        }

        return new Snapshot(
                schemaVersion, maxSpiders, maxPerPlayer, minScale, maxScale,
                preset, segments, segLen, defScale, grip, cloak, showLaser,
                viewRange, repulsion, trident, water, cooldownMs
        );
    }
}
