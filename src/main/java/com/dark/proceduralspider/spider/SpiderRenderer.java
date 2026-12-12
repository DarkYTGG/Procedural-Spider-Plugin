package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.model.AnimatedPalette;
import com.dark.proceduralspider.model.DisplayModel;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Managed BlockDisplay pool renderer for a single procedural spider instance.
 * Handles smooth client-side interpolation, animated eye/status light palettes,
 * optical camouflage per piece, particle skeleton mode, full 3D debug graphics,
 * and zero-leak display cleanup.
 */
public final class SpiderRenderer {
    private final NamespacedKey managedKey;
    private final Map<String, BlockDisplay> bodyDisplays = new LinkedHashMap<>();
    private final Map<String, BlockDisplay> debugDisplays = new LinkedHashMap<>();

    private boolean useParticles = false;
    private boolean renderDebug = false;

    public SpiderRenderer(NamespacedKey managedKey) {
        this.managedKey = managedKey;
    }

    public boolean isUseParticles() { return useParticles; }
    public void setUseParticles(boolean useParticles) { this.useParticles = useParticles; }
    public boolean toggleParticles() {
        this.useParticles = !this.useParticles;
        return this.useParticles;
    }

    public boolean isRenderDebug() { return renderDebug; }
    public void setRenderDebug(boolean renderDebug) { this.renderDebug = renderDebug; }

    public void tickPalettes(long ageTicks, SpiderOptions options) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (ageTicks % 10L == 0L && rng.nextBoolean()) {
            for (DisplayModel.Piece p : options.bodyPlan.bodyModel.pieces()) {
                if (p.hasTag("eye")) {
                    AnimatedPalette.Entry e = options.bodyPlan.eyePalette.randomEntry();
                    p.setBlock(e.createBlockData());
                    p.setBrightness(e.createBrightness());
                }
            }
        }
        if (ageTicks % 5L == 0L && rng.nextBoolean()) {
            for (DisplayModel.Piece p : options.bodyPlan.bodyModel.pieces()) {
                if (p.hasTag("blinking_lights")) {
                    AnimatedPalette.Entry e = options.bodyPlan.blinkingPalette.randomEntry();
                    p.setBlock(e.createBlockData());
                    p.setBrightness(e.createBrightness());
                }
            }
        }
    }

    public void render(
            SpiderBody spider,
            OpticalCloak cloak,
            SpiderOptions options,
            float viewRange,
            boolean globalDebug,
            Set<Leg> highlightedLegs
    ) {
        Set<String> usedBody = new HashSet<>();
        if (useParticles) {
            renderParticleSkeleton(spider);
            renderSilkThreadParticles(spider, options);
        } else {
            Vector observerEye = cloak.isActive()
                    ? OpticalCloak.findNearestObserverEye(spider.world(), spider.position())
                    : null;

            Matrix4f torsoMat = new Matrix4f().rotate(spider.orientation());
            renderModel(usedBody, "torso", spider, cloak, spider.position(), options.bodyPlan.bodyModel, torsoMat, options, observerEye, viewRange);

            List<Leg> legs = spider.legs();
            for (int legIdx = 0; legIdx < legs.size(); legIdx++) {
                Leg leg = legs.get(legIdx);
                var nodes = leg.ik().nodes();
                var rots = leg.ik().segmentModelRotations();
                if (legIdx >= options.bodyPlan.legs.size()) continue;
                var segPlans = options.bodyPlan.legs.get(legIdx).segments;
                for (int segIdx = 0; segIdx < rots.size() && segIdx < segPlans.size(); segIdx++) {
                    Vector parentPos = nodes.get(segIdx).position();
                    Matrix4f segMat = new Matrix4f().rotate(rots.get(segIdx));
                    renderModel(usedBody, "leg_" + legIdx + "_" + segIdx, spider, cloak, parentPos,
                            segPlans.get(segIdx).model, segMat, options, observerEye, viewRange);
                }
            }

            if (spider.isRappelling() && spider.silkAnchor() != null) {
                renderSilkThread(usedBody, spider, options, viewRange);
            }
        }
        pruneUnused(bodyDisplays, usedBody);

        Set<String> usedDebug = new HashSet<>();
        if (renderDebug || globalDebug) {
            renderDebugOverlay(usedDebug, spider, options, viewRange, highlightedLegs);
        }
        pruneUnused(debugDisplays, usedDebug);
    }

    private void renderModel(
            Set<String> usedKeys,
            String prefix,
            SpiderBody spider,
            OpticalCloak cloak,
            Vector basePos,
            DisplayModel model,
            Matrix4f baseTransform,
            SpiderOptions options,
            Vector observerEye,
            float viewRange
    ) {
        List<DisplayModel.Piece> pieces = model.pieces();
        for (int i = 0; i < pieces.size(); i++) {
            DisplayModel.Piece piece = pieces.get(i);
            String key = prefix + "_" + i;
            usedKeys.add(key);

            Matrix4f combined = new Matrix4f(baseTransform).mul(piece.transform());
            BlockData block = piece.block();
            Display.Brightness brightness = piece.brightness();

            if (piece.hasTag("cloak")) {
                Vector4f rel = combined.transform(new Vector4f(0.5f, 0.5f, 0.5f, 1f));
                Vector pieceWorldPos = new Vector(
                        basePos.getX() + rel.x,
                        basePos.getY() + rel.y,
                        basePos.getZ() + rel.z
                );
                OpticalCloak.CloakedAppearance app = cloak.resolvePiece(piece, spider.world(), pieceWorldPos, observerEye, options.cloak);
                block = app.block();
                brightness = app.brightness();
            }

            BlockDisplay bd = acquireDisplay(bodyDisplays, key, spider.world(), basePos, 1, viewRange);
            if (bd == null) continue;
            applyMatrixInterpolated(bd, combined);
            if (!bd.getBlock().equals(block)) {
                bd.setBlock(block);
            }
            if (!Objects.equals(bd.getBrightness(), brightness)) {
                bd.setBrightness(brightness);
            }
        }
    }

    private void renderSilkThread(Set<String> usedBody, SpiderBody spider, SpiderOptions options, float viewRange) {
        World world = spider.world();
        float scale = (float) Math.max(0.2, options.bodyPlan.scale);
        Vector anchor = spider.silkAnchor();
        Vector spinneret = spider.spinneretWorldPosition(scale);
        Vector vec = spinneret.clone().subtract(anchor);
        double len = vec.length();
        if (len < 0.05) return;

        // Crisp shimmering white silk filament from ceiling anchor straight to rear spinnerets
        String threadKey = "silk_thread";
        usedBody.add(threadKey);
        BlockDisplay strand = acquireDisplay(bodyDisplays, threadKey, world, anchor, 1, viewRange);
        if (strand != null) {
            BlockData silkBlock = Material.WHITE_CONCRETE.createBlockData();
            if (!strand.getBlock().equals(silkBlock)) {
                strand.setBlock(silkBlock);
            }
            Display.Brightness sheen = new Display.Brightness(13, 15);
            if (!Objects.equals(strand.getBrightness(), sheen)) {
                strand.setBrightness(sheen);
            }
            float thick = Math.max(0.032f, 0.044f * scale);
            Vector refUp = (Math.abs(vec.getX()) + Math.abs(vec.getZ()) > 1e-4) ? MathUtil.upVector() : MathUtil.forwardVector();
            Matrix4f mat = new Matrix4f()
                    .rotateTowards(vec.toVector3f(), refUp.toVector3f())
                    .translate(-thick * 0.5f, -thick * 0.5f, 0f)
                    .scale(thick, thick, (float) len);
            applyMatrixInterpolated(strand, mat);
        }

        // Small silk anchor knot clinging to the ceiling/overhang
        String anchorKey = "silk_anchor";
        usedBody.add(anchorKey);
        BlockDisplay knot = acquireDisplay(bodyDisplays, anchorKey, world, anchor, 1, viewRange);
        if (knot != null) {
            BlockData knotBlock = Material.WHITE_WOOL.createBlockData();
            if (!knot.getBlock().equals(knotBlock)) {
                knot.setBlock(knotBlock);
            }
            float knotSize = 0.14f * scale;
            Transformation tf = MathUtil.centredTransform(knotSize, knotSize * 0.65f, knotSize);
            if (!knot.getTransformation().equals(tf)) {
                knot.setTransformation(tf);
                knot.setInterpolationDelay(0);
            }
        }
    }

    private void renderSilkThreadParticles(SpiderBody spider, SpiderOptions options) {
        if (!spider.isRappelling() || spider.silkAnchor() == null) return;
        World world = spider.world();
        Vector a = spider.silkAnchor();
        Vector b = spider.spinneretWorldPosition(options.bodyPlan.scale);
        int steps = Math.max(2, (int) Math.ceil(a.distance(b) / 0.25));
        for (int s = 0; s <= steps; s++) {
            Vector pt = MathUtil.lerpVector(a, b, (double) s / steps);
            world.spawnParticle(Particle.WHITE_SMOKE, pt.toLocation(world), 1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    private void renderParticleSkeleton(SpiderBody spider) {
        World world = spider.world();
        for (Leg leg : spider.legs()) {
            var nodes = leg.ik().nodes();
            if (nodes.size() < 2) continue;
            for (int i = 1; i < nodes.size(); i++) {
                Vector a = nodes.get(i - 1).position();
                Vector b = nodes.get(i).position();
                double thick = Math.max(0.01, (nodes.size() - i - 1) * 0.025);
                double dist = a.distance(b);
                int steps = Math.max(1, (int) Math.ceil(dist / 0.08));
                for (int s = 0; s <= steps; s++) {
                    Vector pt = MathUtil.lerpVector(a, b, (double) s / steps);
                    world.spawnParticle(Particle.BUBBLE, pt.toLocation(world), 1, thick, thick, thick, 0.0);
                }
            }
        }
    }

    private void renderDebugOverlay(
            Set<String> used,
            SpiderBody spider,
            SpiderOptions options,
            float viewRange,
            Set<Leg> highlightedLegs
    ) {
        float scale = (float) options.bodyPlan.scale;
        World world = spider.world();
        SpiderOptions.DebugOptions dbg = options.debug;

        List<Leg> legs = spider.legs();
        for (int i = 0; i < legs.size(); i++) {
            Leg leg = legs.get(i);
            if (dbg.scanBars) {
                renderDebugLine(used, "scan_" + i, world, leg.scanLine(), 0.05f * scale,
                        leg.isPrimary() ? Material.GOLD_BLOCK : Material.IRON_BLOCK, 1, viewRange);
            }
            if (dbg.triggerZones) {
                renderDebugLine(used, "trig_" + i, world, leg.triggerZone().line(),
                        (float) (2.0 * leg.triggerZone().radius()) * 0.12f,
                        leg.isUncomfortable() ? Material.RED_STAINED_GLASS : Material.CYAN_STAINED_GLASS, 1, viewRange);
            }
            if (dbg.endEffectors) {
                float sz = (highlightedLegs.contains(leg) ? 0.24f : 0.15f) * scale;
                Material mat;
                if (leg.isDisabled()) mat = Material.BLACK_CONCRETE;
                else if (leg.isGrounded()) mat = Material.DIAMOND_BLOCK;
                else if (leg.touchingGround()) mat = Material.LAPIS_BLOCK;
                else mat = Material.REDSTONE_BLOCK;
                renderDebugCube(used, "ee_" + i, world, leg.endEffector(), sz, mat, viewRange);
            }
            if (dbg.targetPositions) {
                renderDebugCube(used, "tgt_" + i, world, leg.target().position(), 0.18f * scale,
                        leg.target().grounded() ? Material.LIME_STAINED_GLASS : Material.RED_STAINED_GLASS, viewRange);
            }
        }

        if (dbg.orientation) {
            String key = "orient";
            used.add(key);
            BlockDisplay bd = acquireDisplay(debugDisplays, key, world, spider.position(), 1, viewRange);
            if (bd != null) {
                bd.setBrightness(new Display.Brightness(15, 15));
                bd.setBlock((options.gallop ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK).createBlockData());
                float sz = 0.12f * scale;
                Matrix4f mat = new Matrix4f()
                        .rotate(spider.orientation())
                        .translate(0f, 0f, scale)
                        .scale(sz, sz, sz)
                        .translate(-0.5f, -0.5f, -0.5f);
                applyMatrixInterpolated(bd, mat);
            }
        }

        if (dbg.preferredOrientation) {
            float thick = 0.03f * scale;
            renderDebugAxis(used, "pref_f", world, spider.position(), spider.preferredOrientation(), MathUtil.forwardVector(), thick, 1.8f * scale, Material.DIAMOND_BLOCK, viewRange);
            renderDebugAxis(used, "pref_r", world, spider.position(), spider.preferredOrientation(), MathUtil.rightVector(), thick, 1.0f * scale, Material.DIAMOND_BLOCK, viewRange);
            renderDebugAxis(used, "pref_u", world, spider.position(), spider.preferredOrientation(), MathUtil.upVector(), thick, 1.0f * scale, Material.DIAMOND_BLOCK, viewRange);
        }

        SpiderBody.ContactInfo contact = spider.contact();
        if (contact == null) return;

        if (dbg.legPolygons && contact.contactPolygon() != null && contact.contactPolygon().size() >= 2) {
            List<Vector> pts = contact.contactPolygon();
            for (int i = 0; i < pts.size(); i++) {
                Vector a = pts.get(i);
                Vector b = pts.get((i + 1) % pts.size());
                renderDebugLine(used, "poly_" + i, world, new MathUtil.LineSegment(a, b), 0.05f * scale, Material.EMERALD_BLOCK, 0, viewRange);
            }
        }

        if (dbg.centreOfMass && contact.centreOfMass() != null) {
            Material mat = MathUtil.horizontalLength(contact.supportAxis()) < 1e-4 ? Material.LAPIS_BLOCK : Material.REDSTONE_BLOCK;
            renderDebugCube(used, "com", world, contact.centreOfMass(), 0.12f * scale, mat, viewRange);
        }

        if (dbg.normalForce && contact.centreOfMass() != null && contact.centerOfPressure() != null) {
            Material mat = spider.contactAcceleration().isZero() ? Material.BLACK_CONCRETE : Material.WHITE_CONCRETE;
            renderDebugLine(used, "nforce", world, new MathUtil.LineSegment(contact.centerOfPressure(), contact.centreOfMass()), 0.025f * scale, mat, 1, viewRange);
        }
    }

    private void renderDebugAxis(
            Set<String> used, String key, World world, Vector pos, Quaternionf orient,
            Vector dir, float thick, float length, Material mat, float viewRange
    ) {
        used.add(key);
        BlockDisplay bd = acquireDisplay(debugDisplays, key, world, pos, 1, viewRange);
        if (bd == null) return;
        bd.setBrightness(new Display.Brightness(15, 15));
        bd.setBlock(mat.createBlockData());
        Vector3f d = dir.toVector3f();
        Vector3f mTrans = new Vector3f(-1f, -1f, -1f).add(d).mul(0.5f);
        Vector3f mScale = new Vector3f(thick, thick, thick).add(new Vector3f(d).mul(length));
        Matrix4f m = new Matrix4f().rotate(orient).scale(mScale).translate(mTrans);
        applyMatrixInterpolated(bd, m);
    }

    private void renderDebugCube(Set<String> used, String key, World world, Vector pos, float size, Material mat, float viewRange) {
        used.add(key);
        BlockDisplay bd = acquireDisplay(debugDisplays, key, world, pos, 1, viewRange);
        if (bd == null) return;
        bd.setBrightness(new Display.Brightness(15, 15));
        bd.setBlock(mat.createBlockData());
        Transformation tf = MathUtil.centredTransform(size, size, size);
        if (!bd.getTransformation().equals(tf)) {
            bd.setTransformation(tf);
            bd.setInterpolationDelay(0);
        }
    }

    private void renderDebugLine(
            Set<String> used, String key, World world, MathUtil.LineSegment seg,
            float thickness, Material mat, int interp, float viewRange
    ) {
        Vector vec = seg.vector();
        double len = vec.length();
        if (len < 1e-4) return;
        used.add(key);
        BlockDisplay bd = acquireDisplay(debugDisplays, key, world, seg.point1(), interp, viewRange);
        if (bd == null) return;
        bd.setBrightness(new Display.Brightness(15, 15));
        bd.setBlock(mat.createBlockData());
        Vector up = (Math.abs(vec.getX()) + Math.abs(vec.getZ()) > 1e-5) ? MathUtil.upVector() : MathUtil.forwardVector();
        Matrix4f m = new Matrix4f()
                .rotateTowards(vec.toVector3f(), up.toVector3f())
                .translate(-thickness * 0.5f, -thickness * 0.5f, 0f)
                .scale(thickness, thickness, (float) len);
        applyMatrixInterpolated(bd, m);
    }

    private BlockDisplay acquireDisplay(Map<String, BlockDisplay> pool, String key, World world, Vector pos, int interp, float viewRange) {
        if (!MathUtil.isFinite(pos)) return null;
        Location loc = pos.toLocation(world);
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return null;

        BlockDisplay existing = pool.get(key);
        if (existing != null && existing.isValid() && existing.getWorld() == world) {
            safeMove(existing, loc);
            return existing;
        }
        if (existing != null) {
            existing.remove();
            pool.remove(key);
        }
        BlockDisplay spawned = world.spawn(loc, BlockDisplay.class, bd -> {
            bd.setPersistent(false);
            bd.setTeleportDuration(Math.max(0, interp));
            bd.setInterpolationDuration(Math.max(0, interp));
            bd.setViewRange(viewRange);
            bd.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
        });
        pool.put(key, spawned);
        return spawned;
    }

    private static void applyMatrixInterpolated(BlockDisplay bd, Matrix4f matrix) {
        Transformation old = bd.getTransformation();
        bd.setTransformationMatrix(matrix);
        if (!old.equals(bd.getTransformation())) {
            bd.setInterpolationDelay(0);
        }
    }

    private static void safeMove(BlockDisplay entity, Location loc) {
        if (Bukkit.isOwnedByCurrentRegion(loc)) {
            entity.teleport(loc);
        } else {
            entity.teleportAsync(loc);
        }
    }

    private static void pruneUnused(Map<String, BlockDisplay> pool, Set<String> used) {
        Iterator<Map.Entry<String, BlockDisplay>> it = pool.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, BlockDisplay> entry = it.next();
            if (!used.contains(entry.getKey())) {
                BlockDisplay bd = entry.getValue();
                if (bd != null && bd.isValid()) bd.remove();
                it.remove();
            }
        }
    }

    /**
     * Detaches all body BlockDisplay entities for the explosive splay animation and cleans debug entities.
     */
    public List<BlockDisplay> detachBodyDisplaysForSplay() {
        List<BlockDisplay> detached = new ArrayList<>();
        for (BlockDisplay bd : bodyDisplays.values()) {
            if (bd != null && bd.isValid()) detached.add(bd);
        }
        bodyDisplays.clear();
        clearDebugDisplays();
        return detached;
    }

    public void clearDebugDisplays() {
        for (BlockDisplay bd : debugDisplays.values()) {
            if (bd != null && bd.isValid()) bd.remove();
        }
        debugDisplays.clear();
    }

    public void removeAll() {
        for (BlockDisplay bd : bodyDisplays.values()) {
            if (bd != null && bd.isValid()) bd.remove();
        }
        bodyDisplays.clear();
        clearDebugDisplays();
    }
}
