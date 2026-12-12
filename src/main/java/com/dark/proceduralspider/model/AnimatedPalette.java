package com.dark.proceduralspider.model;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Animated eye and status-light palettes for robotic procedural spiders.
 */
public final class AnimatedPalette {
    public record Entry(Material material, int blockLight, int skyLight) {
        public BlockData createBlockData() {
            return material.createBlockData();
        }

        public Display.Brightness createBrightness() {
            return new Display.Brightness(blockLight, skyLight);
        }
    }

    public enum Preset {
        CYAN_EYES(List.of(
                new Entry(Material.CYAN_SHULKER_BOX, 15, 15),
                new Entry(Material.CYAN_SHULKER_BOX, 15, 15),
                new Entry(Material.CYAN_SHULKER_BOX, 15, 15),
                new Entry(Material.CYAN_CONCRETE, 15, 15),
                new Entry(Material.CYAN_CONCRETE_POWDER, 15, 15),
                new Entry(Material.LIGHT_BLUE_SHULKER_BOX, 15, 15),
                new Entry(Material.LIGHT_BLUE_CONCRETE, 15, 15),
                new Entry(Material.LIGHT_BLUE_CONCRETE_POWDER, 15, 15)
        )),
        CYAN_BLINKING_LIGHTS(List.of(
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.VERDANT_FROGLIGHT, 15, 15),
                new Entry(Material.VERDANT_FROGLIGHT, 15, 15),
                new Entry(Material.VERDANT_FROGLIGHT, 15, 15),
                new Entry(Material.LIGHT_BLUE_SHULKER_BOX, 15, 15),
                new Entry(Material.LIGHT_BLUE_CONCRETE, 15, 15),
                new Entry(Material.LIGHT_BLUE_CONCRETE_POWDER, 15, 15)
        )),
        RED_EYES(List.of(
                new Entry(Material.RED_SHULKER_BOX, 15, 15),
                new Entry(Material.RED_SHULKER_BOX, 15, 15),
                new Entry(Material.RED_SHULKER_BOX, 15, 15),
                new Entry(Material.RED_CONCRETE, 15, 15),
                new Entry(Material.RED_CONCRETE_POWDER, 15, 15),
                new Entry(Material.FIRE_CORAL_BLOCK, 15, 15),
                new Entry(Material.REDSTONE_BLOCK, 15, 15)
        )),
        RED_BLINKING_LIGHTS(List.of(
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.BLACK_SHULKER_BOX, 0, 15),
                new Entry(Material.PEARLESCENT_FROGLIGHT, 15, 15),
                new Entry(Material.PEARLESCENT_FROGLIGHT, 15, 15),
                new Entry(Material.PEARLESCENT_FROGLIGHT, 15, 15),
                new Entry(Material.RED_TERRACOTTA, 15, 15),
                new Entry(Material.REDSTONE_BLOCK, 15, 15),
                new Entry(Material.FIRE_CORAL_BLOCK, 15, 15)
        ));

        private final List<Entry> entries;

        Preset(List<Entry> entries) {
            this.entries = entries;
        }

        public List<Entry> entries() {
            return entries;
        }

        public Entry randomEntry() {
            return entries.get(ThreadLocalRandom.current().nextInt(entries.size()));
        }

        public List<Entry> copyList() {
            return new ArrayList<>(entries);
        }
    }

    private AnimatedPalette() {
    }
}
