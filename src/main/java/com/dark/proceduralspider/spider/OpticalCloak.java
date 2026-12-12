package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.BlockColorPalette;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.math.OklabColor;
import com.dark.proceduralspider.model.DisplayModel;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Perceptual OKLab optical camouflage cloak matching surrounding terrain blocks from the nearest
 * observer's perspective, plus dramatic glitch-break overload when struck by a Trident.
 */
public final class OpticalCloak {
    public record CloakedAppearance(BlockData block, Display.Brightness brightness) {
    }

    private static final Material[] GLITCH_BLOCKS = {
            Material.LIGHT_BLUE_GLAZED_TERRACOTTA,
            Material.CYAN_GLAZED_TERRACOTTA,
            Material.WHITE_GLAZED_TERRACOTTA,
            Material.GRAY_GLAZED_TERRACOTTA
    };

    private final BlockColorPalette palette;
    private boolean active = false;
    private int glitchTicksRemaining = 0;
    private final Map<DisplayModel.Piece, OklabColor> pieceColors = new IdentityHashMap<>();
    private final Map<DisplayModel.Piece, BlockData> glitchOverrides = new IdentityHashMap<>();

    public OpticalCloak(BlockColorPalette palette) {
        this.palette = palette;
    }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean toggle() {
        this.active = !this.active;
        return this.active;
    }

    public void tickGlitch() {
        if (glitchTicksRemaining <= 0) return;
        glitchTicksRemaining--;
        if (glitchTicksRemaining == 0) {
            glitchOverrides.clear();
            pieceColors.clear();
            return;
        }
        if ((glitchTicksRemaining & 1) == 0) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            for (DisplayModel.Piece key : new ArrayList<>(pieceColors.keySet())) {
                int roll = rng.nextInt(7);
                if (roll < GLITCH_BLOCKS.length) {
                    glitchOverrides.put(key, GLITCH_BLOCKS[roll].createBlockData());
                } else {
                    glitchOverrides.remove(key);
                }
            }
        }
    }

    public void breakCloak() {
        this.active = false;
        this.glitchTicksRemaining = 26;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (DisplayModel.Piece key : pieceColors.keySet()) {
            glitchOverrides.put(key, GLITCH_BLOCKS[rng.nextInt(GLITCH_BLOCKS.length)].createBlockData());
        }
    }

    public void clearState() {
        pieceColors.clear();
        glitchOverrides.clear();
        glitchTicksRemaining = 0;
    }

    public CloakedAppearance resolvePiece(
            DisplayModel.Piece piece,
            World world,
            Vector pieceWorldPos,
            Vector observerEyePos,
            SpiderOptions.CloakOptions options
    ) {
        BlockData original = piece.block();
        Display.Brightness origBright = piece.brightness();
        int origSky = origBright != null ? origBright.getSkyLight() : 15;

        if (glitchTicksRemaining > 0) {
            BlockData ov = glitchOverrides.get(piece);
            if (ov != null) {
                return new CloakedAppearance(ov, new Display.Brightness(0, 15));
            }
            return new CloakedAppearance(original, origBright);
        }

        Color origColor = palette.getBlockColor(original.getMaterial(), origSky);
        if (origColor == null) {
            return new CloakedAppearance(original, origBright);
        }
        OklabColor origLab = OklabColor.fromRgb(origColor);
        OklabColor current = pieceColors.getOrDefault(piece, origLab);

        OklabColor target = origLab;
        if (active) {
            RayTraceResult ray = castBackground(world, pieceWorldPos, observerEyePos);
            if (ray != null && ray.getHitBlock() != null) {
                Color hitRgb = palette.getBlockColor(ray.getHitBlock().getType(), 15);
                target = hitRgb != null ? OklabColor.fromRgb(hitRgb) : current;
            } else {
                target = current;
            }
        }

        float rand = (ThreadLocalRandom.current().nextFloat() - 0.5f) * (float) options.lerpRandomness;
        float lerpAmount = MathUtil.clamp((float) options.lerpSpeed + rand, 0f, 1f);
        OklabColor next = current.lerp(target, lerpAmount).moveTowards(target, (float) options.moveSpeed);

        if (!active && next.distanceTo(origLab) < 0.004f) {
            pieceColors.remove(piece);
            return new CloakedAppearance(original, origBright);
        }

        pieceColors.put(piece, next);
        BlockColorPalette.BlockColorMatch match = palette.findBestMatch(next, options.allowCustomBrightness);
        return new CloakedAppearance(match.createBlockData(), new Display.Brightness(0, match.brightness()));
    }

    public static Vector findNearestObserverEye(World world, Vector spiderPos) {
        Player nearest = null;
        double bestDistSq = 48.0 * 48.0;
        for (Player p : world.getPlayers()) {
            double d2 = p.getLocation().toVector().distanceSquared(spiderPos);
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                nearest = p;
            }
        }
        return nearest != null ? nearest.getEyeLocation().toVector() : null;
    }

    private static RayTraceResult castBackground(World world, Vector piecePos, Vector observerEyePos) {
        if (observerEyePos != null) {
            Vector dir = piecePos.clone().subtract(observerEyePos);
            if (dir.lengthSquared() > 1e-6) {
                return MathUtil.raycastGround(world, piecePos, dir, 30.0);
            }
        }
        return MathUtil.raycastGround(world, piecePos, MathUtil.downVector(), 5.0);
    }
}
