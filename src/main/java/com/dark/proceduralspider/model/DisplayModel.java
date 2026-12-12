package com.dark.proceduralspider.model;

import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Composite 3D model built from transformed BlockDisplay pieces with semantic tags
 * ("torso", "leg", "base", "femur", "tibia", "tip", "cloak", "eye", "blinking_lights").
 */
public final class DisplayModel {
    public static final class Piece {
        private BlockData block;
        private final Matrix4f transform;
        private Display.Brightness brightness;
        private final Set<String> tags;

        public Piece(BlockData block, Matrix4f transform, Display.Brightness brightness, Set<String> tags) {
            this.block = block;
            this.transform = new Matrix4f(transform);
            this.brightness = brightness;
            this.tags = new HashSet<>(tags);
        }

        public BlockData block() { return block; }
        public void setBlock(BlockData block) { this.block = block; }

        public Matrix4f transform() { return transform; }

        public Display.Brightness brightness() { return brightness; }
        public void setBrightness(Display.Brightness brightness) { this.brightness = brightness; }

        public Set<String> tags() { return tags; }
        public boolean hasTag(String tag) { return tags.contains(tag); }

        public void scale(float x, float y, float z) {
            Matrix4f scaled = new Matrix4f().scale(x, y, z).mul(transform);
            transform.set(scaled);
        }

        public Piece copy() {
            Display.Brightness bCopy = brightness == null
                    ? null
                    : new Display.Brightness(brightness.getBlockLight(), brightness.getSkyLight());
            return new Piece(block.clone(), new Matrix4f(transform), bCopy, tags);
        }
    }

    private final List<Piece> pieces;

    public DisplayModel(List<Piece> pieces) {
        this.pieces = new ArrayList<>(pieces);
    }

    public static DisplayModel empty() {
        return new DisplayModel(List.of());
    }

    public List<Piece> pieces() {
        return pieces;
    }

    public DisplayModel scale(float uniform) {
        return scale(uniform, uniform, uniform);
    }

    public DisplayModel scale(float x, float y, float z) {
        for (Piece p : pieces) {
            p.scale(x, y, z);
        }
        return this;
    }

    public DisplayModel copy() {
        List<Piece> copies = new ArrayList<>(pieces.size());
        for (Piece p : pieces) {
            copies.add(p.copy());
        }
        return new DisplayModel(copies);
    }
}
