package com.dark.proceduralspider.model;

import com.dark.proceduralspider.ik.IKChain3D;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.spider.SpiderOptions;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Factory for all 10 procedural spider/walker presets:
 * Authentic Minecraft arachnids: spider (default 8-leg realistic Minecraft spider), cave_spider;
 * Robotic & minimalist walkers: hexbot, octobot, quadbot, stealth, octopod, hexapod, quadruped, biped.
 */
public final class SpiderPresets {
    public static final List<String> PRESET_NAMES = List.of(
            "spider", "cave_spider", "hexbot", "octobot", "quadbot", "stealth", "octopod", "hexapod", "quadruped", "biped"
    );

    private static final double ROOT_MAX_SWING = 0.42 * Math.PI;
    private static final double ROOT_TWIST = 0.10 * Math.PI;
    private static final double KNEE_LEEWAY = 0.72 * Math.PI;
    private static final float PED_HIP_ROT = -MathUtil.toRadians(20f);
    private static final float BOT_HIP_ROT = MathUtil.toRadians(40f);
    private static final float ARACHNID_HIP_ROT = MathUtil.toRadians(52f);

    private SpiderPresets() {
    }

    public static SpiderOptions create(String presetName, int segmentCount, double segmentLength) {
        int segs = Math.max(2, Math.min(6, segmentCount));
        double len = MathUtil.clamp(segmentLength, 0.3, 3.0);
        String key = presetName == null ? "spider" : presetName.trim().toLowerCase(Locale.ROOT);
        SpiderOptions opts = switch (key) {
            case "spider" -> minecraftSpider(segs, len, false);
            case "cave_spider" -> minecraftSpider(segs, len, true);
            case "biped" -> biped(segs, len);
            case "quadruped" -> quadruped(segs, len);
            case "hexapod" -> hexapod(segs, len);
            case "octopod" -> octopod(segs, len);
            case "quadbot" -> quadBot(segs, len);
            case "octobot" -> octoBot(segs, len);
            case "stealth" -> stealthBot(segs, len);
            case "hexbot" -> hexBot(segs, len);
            default -> null;
        };
        if (opts != null) {
            opts.presetName = key;
        }
        return opts;
    }

    public static SpiderOptions createPureGeometry(String presetName, int segmentCount, double segmentLength) {
        int segs = Math.max(2, Math.min(6, segmentCount));
        double len = MathUtil.clamp(segmentLength, 0.3, 3.0);
        String key = presetName == null ? "spider" : presetName.trim().toLowerCase(Locale.ROOT);
        SpiderOptions options = new SpiderOptions();
        options.presetName = key;
        switch (key) {
            case "spider", "cave_spider" -> {
                // 8 authentic evenly spaced arachnid legs anchored cleanly along thorax flanks
                addLegPair(options.bodyPlan, new Vector(0.26, -0.04, 0.24), new Vector(1.08, 0.0, 1.44), arachnidSegments(segs, 1.05 * len), ARACHNID_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.28, -0.04, 0.08), new Vector(1.48, 0.0, 0.52), arachnidSegments(segs, 1.02 * len), ARACHNID_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.28, -0.04, -0.08), new Vector(1.48, 0.0, -0.46), arachnidSegments(segs, 1.04 * len), ARACHNID_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.26, -0.04, -0.24), new Vector(1.16, 0.0, -1.52), arachnidSegments(segs, 1.15 * len), ARACHNID_HIP_ROT);
            }
            case "biped" -> addLegPair(options.bodyPlan, new Vector(0, 0, 0), new Vector(1.0, 0, 0), equalSegments(segs, len), PED_HIP_ROT);
            case "quadruped" -> {
                addLegPair(options.bodyPlan, new Vector(0, 0, 0), new Vector(0.9, 0, 0.9), equalSegments(segs, 0.9 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, 0), new Vector(1.0, 0, -1.1), equalSegments(segs, 1.2 * len), PED_HIP_ROT);
            }
            case "hexapod" -> {
                addLegPair(options.bodyPlan, new Vector(0, 0, 0.1), new Vector(1.0, 0, 1.1), equalSegments(segs, 1.1 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, 0.0), new Vector(1.3, 0, -0.3), equalSegments(segs, 1.1 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, -0.1), new Vector(1.2, 0, -2.0), equalSegments(segs, 1.6 * len), PED_HIP_ROT);
            }
            case "octopod" -> {
                addLegPair(options.bodyPlan, new Vector(0, 0, 0.1), new Vector(1.0, 0, 1.6), equalSegments(segs, 1.1 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, 0.0), new Vector(1.3, 0, 0.4), equalSegments(segs, 1.0 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, -0.1), new Vector(1.3, 0, -0.9), equalSegments(segs, 1.1 * len), PED_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0, 0, -0.2), new Vector(1.1, 0, -2.5), equalSegments(segs, 1.6 * len), PED_HIP_ROT);
            }
            case "quadbot" -> {
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, 0.2), new Vector(1.3, 0, 1.0), robotSegments(segs, 0.9 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, -0.2), new Vector(1.43, 0, -1.2), robotSegments(segs, 1.2 * 0.7 * len), BOT_HIP_ROT);
            }
            case "octobot" -> {
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, 0.30), new Vector(1.3, 0, 1.3), robotSegments(segs, 1.1 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, 0.10), new Vector(1.56, 0, 0.5), robotSegments(segs, 1.0 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, -0.10), new Vector(1.56, 0, -0.7), robotSegments(segs, 1.1 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, -0.30), new Vector(1.43, 0, -1.6), robotSegments(segs, 1.3 * 0.7 * len), BOT_HIP_ROT);
            }
            case "stealth", "hexbot" -> {
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, 0.2), new Vector(1.3, 0, 1.3), robotSegments(segs, 1.1 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, 0.0), new Vector(1.56, 0, -0.1), robotSegments(segs, 1.1 * 0.7 * len), BOT_HIP_ROT);
                addLegPair(options.bodyPlan, new Vector(0.2, -0.35, -0.2), new Vector(1.43, 0, -1.6), robotSegments(segs, 1.3 * 0.7 * len), BOT_HIP_ROT);
            }
            default -> {
                return null;
            }
        }
        return options;
    }

    private static SpiderOptions minecraftSpider(int segs, double len, boolean cave) {
        SpiderOptions o = createPureGeometry(cave ? "cave_spider" : "spider", segs, len);
        o.bodyPlan.bodyModel = SpiderModels.minecraftSpiderTorso(cave);
        o.bodyPlan.eyePalette = AnimatedPalette.Preset.RED_EYES;
        o.bodyPlan.blinkingPalette = AnimatedPalette.Preset.RED_BLINKING_LIGHTS;
        o.walkGait.stationary.bodyHeight = 0.85;
        o.walkGait.moving.bodyHeight = 0.85;
        o.gallopGait.stationary.bodyHeight = 0.85;
        o.gallopGait.moving.bodyHeight = 0.94;
        applySpiderLegModel(o.bodyPlan, cave);
        if (cave) {
            o.rescaleTo(0.72);
        }
        return o;
    }

    private static SpiderOptions biped(int segs, double len) {
        SpiderOptions o = createPureGeometry("biped", segs, len);
        applyLineLegModel(o.bodyPlan, Material.NETHERITE_BLOCK.createBlockData());
        return o;
    }

    private static SpiderOptions quadruped(int segs, double len) {
        SpiderOptions o = createPureGeometry("quadruped", segs, len);
        applyLineLegModel(o.bodyPlan, Material.NETHERITE_BLOCK.createBlockData());
        return o;
    }

    private static SpiderOptions hexapod(int segs, double len) {
        SpiderOptions o = createPureGeometry("hexapod", segs, len);
        applyLineLegModel(o.bodyPlan, Material.NETHERITE_BLOCK.createBlockData());
        return o;
    }

    private static SpiderOptions octopod(int segs, double len) {
        SpiderOptions o = createPureGeometry("octopod", segs, len);
        applyLineLegModel(o.bodyPlan, Material.NETHERITE_BLOCK.createBlockData());
        return o;
    }

    private static SpiderOptions quadBot(int segs, double len) {
        SpiderOptions o = createPureGeometry("quadbot", segs, len);
        o.bodyPlan.bodyModel = SpiderModels.flatTorso();
        applyBotLegModel(o.bodyPlan);
        return o;
    }

    private static SpiderOptions hexBot(int segs, double len) {
        SpiderOptions o = createPureGeometry("hexbot", segs, len);
        o.bodyPlan.bodyModel = SpiderModels.flatTorso();
        applyBotLegModel(o.bodyPlan);
        return o;
    }

    private static SpiderOptions octoBot(int segs, double len) {
        SpiderOptions o = createPureGeometry("octobot", segs, len);
        o.bodyPlan.bodyModel = SpiderModels.flatTorso();
        applyBotLegModel(o.bodyPlan);
        return o;
    }

    private static SpiderOptions stealthBot(int segs, double len) {
        SpiderOptions o = createPureGeometry("stealth", segs, len);
        o.bodyPlan.bodyModel = SpiderModels.stealthTorso();
        o.bodyPlan.eyePalette = AnimatedPalette.Preset.RED_EYES;
        o.bodyPlan.blinkingPalette = AnimatedPalette.Preset.RED_BLINKING_LIGHTS;
        applyBotLegModel(o.bodyPlan);
        for (SpiderOptions.LegPlan leg : o.bodyPlan.legs) {
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                for (DisplayModel.Piece p : seg.model.pieces()) {
                    if (p.hasTag("cloak")) {
                        p.setBlock(Material.GRAY_CONCRETE.createBlockData());
                        p.setBrightness(new Display.Brightness(0, 7));
                    }
                }
            }
        }
        return o;
    }

    public static boolean applyTorsoModel(SpiderOptions.BodyPlan plan, String name) {
        String key = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        DisplayModel model = switch (key) {
            case "spider" -> SpiderModels.minecraftSpiderTorso(false);
            case "cave_spider" -> SpiderModels.minecraftSpiderTorso(true);
            case "flat" -> SpiderModels.flatTorso();
            case "boxy" -> SpiderModels.boxyTorso();
            case "stealth" -> SpiderModels.stealthTorso();
            case "none", "empty" -> DisplayModel.empty();
            default -> null;
        };
        if (model == null) return false;
        model.scale((float) plan.scale);
        plan.bodyModel = model;
        return true;
    }

    public static void applyEmptyLegModel(SpiderOptions.BodyPlan plan) {
        for (SpiderOptions.LegPlan leg : plan.legs) {
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                seg.model = DisplayModel.empty();
            }
        }
    }

    public static void applyLineLegModel(SpiderOptions.BodyPlan plan, BlockData block) {
        double rootThick = (4.5 / 16.0) * plan.scale;
        double tipThick = (1.5 / 16.0) * plan.scale;
        for (SpiderOptions.LegPlan leg : plan.legs) {
            int count = leg.segments.size();
            for (int i = 0; i < count; i++) {
                SpiderOptions.SegmentPlan seg = leg.segments.get(i);
                double frac = count > 1 ? (double) i / (count - 1) : 0.0;
                double thick = rootThick + (tipThick - rootThick) * frac;
                seg.model = SpiderModels.lineSegment(block, seg.length, thick);
            }
        }
    }

    public static void applySpiderLegModel(SpiderOptions.BodyPlan plan, boolean cave) {
        for (SpiderOptions.LegPlan leg : plan.legs) {
            int visible = 0;
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                if (seg.length > 0.0) visible++;
            }
            int idx = 0;
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                if (seg.length <= 0.0) {
                    seg.model = DisplayModel.empty();
                    continue;
                }
                int role;
                if (idx == 0) role = 0;
                else if (idx == visible - 2) role = 2;
                else if (idx == visible - 1) role = 3;
                else role = 1;

                float xy = (float) plan.scale;
                seg.model = SpiderModels.spiderLegSegment(role, cave).scale(xy, xy, (float) seg.length);
                idx++;
            }
        }
    }

    public static void applyBotLegModel(SpiderOptions.BodyPlan plan) {
        for (SpiderOptions.LegPlan leg : plan.legs) {
            int visible = 0;
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                if (seg.length > 0.0) visible++;
            }
            int modelIndex = 0;
            for (SpiderOptions.SegmentPlan seg : leg.segments) {
                if (seg.length <= 0.0) {
                    seg.model = DisplayModel.empty();
                    continue;
                }
                DisplayModel base;
                if (modelIndex == 0) base = SpiderModels.legBase();
                else if (modelIndex == visible - 2) base = SpiderModels.legTibia();
                else if (modelIndex == visible - 1) base = SpiderModels.legTip();
                else base = SpiderModels.legFemur();

                float xyScale = (float) plan.scale;
                seg.model = base.scale(xyScale, xyScale, (float) seg.length);
                modelIndex++;
            }
        }
    }

    private static IKChain3D.IKJoint3D hipJoint() {
        return new IKChain3D.IKSwingTwistJoint3D(ROOT_MAX_SWING, -ROOT_TWIST, ROOT_TWIST, MathUtil.upVector());
    }

    private static IKChain3D.IKJoint3D kneeJoint(boolean inverted) {
        double min = inverted ? -KNEE_LEEWAY : 0.0;
        double max = inverted ? 0.0 : KNEE_LEEWAY;
        return new IKChain3D.IKHingeJoint3D(min, max, new Vector(1.0, 0.0, 0.0), MathUtil.forwardVector());
    }

    private static List<SpiderOptions.SegmentPlan> equalSegments(int count, double length) {
        List<SpiderOptions.SegmentPlan> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new SpiderOptions.SegmentPlan(length, i == 0 ? hipJoint() : kneeJoint(false), DisplayModel.empty()));
        }
        return list;
    }

    private static List<SpiderOptions.SegmentPlan> robotSegments(int count, double scale) {
        List<SpiderOptions.SegmentPlan> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (i == 0) list.add(new SpiderOptions.SegmentPlan(scale * 0.5, hipJoint(), DisplayModel.empty()));
            else if (i == 1) list.add(new SpiderOptions.SegmentPlan(scale * 0.8, kneeJoint(true), DisplayModel.empty()));
            else list.add(new SpiderOptions.SegmentPlan(scale, kneeJoint(false), DisplayModel.empty()));
        }
        return list;
    }

    /**
     * Arachnid high-arch M-shape segments: short Coxa -> rising Femur -> long Tibia -> sharp Tarsus.
     * Generous total reach ensures smooth climbing on walls, corners, pillars, and single blocks.
     */
    private static List<SpiderOptions.SegmentPlan> arachnidSegments(int count, double scale) {
        List<SpiderOptions.SegmentPlan> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (i == 0) list.add(new SpiderOptions.SegmentPlan(scale * 0.36, hipJoint(), DisplayModel.empty()));
            else if (i == 1) list.add(new SpiderOptions.SegmentPlan(scale * 0.74, kneeJoint(true), DisplayModel.empty()));
            else if (i == count - 1) list.add(new SpiderOptions.SegmentPlan(scale * 0.72, kneeJoint(false), DisplayModel.empty()));
            else list.add(new SpiderOptions.SegmentPlan(scale * 0.86, kneeJoint(false), DisplayModel.empty()));
        }
        return list;
    }

    private static void addLegPair(SpiderOptions.BodyPlan plan, Vector root, Vector rest, List<SpiderOptions.SegmentPlan> segments, float hipRot) {
        Quaternionf orient = new Quaternionf().rotateX(hipRot);
        List<SpiderOptions.SegmentPlan> mirrored = new ArrayList<>(segments.size());
        for (SpiderOptions.SegmentPlan s : segments) mirrored.add(s.copy());
        plan.legs.add(new SpiderOptions.LegPlan(new Vector(root.getX(), root.getY(), root.getZ()), new Vector(rest.getX(), rest.getY(), rest.getZ()), segments, orient));
        plan.legs.add(new SpiderOptions.LegPlan(new Vector(-root.getX(), root.getY(), root.getZ()), new Vector(-rest.getX(), rest.getY(), rest.getZ()), mirrored, orient));
    }
}
