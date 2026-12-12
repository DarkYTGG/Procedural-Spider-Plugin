package com.dark.proceduralspider;

import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.config.SpiderMessages;
import com.dark.proceduralspider.ik.DampedLeastSquaresSolver;
import com.dark.proceduralspider.ik.IKChain3D;
import com.dark.proceduralspider.math.BlockColorPalette;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.math.OklabColor;
import com.dark.proceduralspider.math.Polygon2D;
import com.dark.proceduralspider.model.ModelCommandParser;
import com.dark.proceduralspider.model.SpiderModels;
import com.dark.proceduralspider.model.SpiderPresets;
import com.dark.proceduralspider.spider.Leg;
import com.dark.proceduralspider.spider.LegLookUp;
import com.dark.proceduralspider.spider.SpiderBody;
import com.dark.proceduralspider.spider.SpiderOptions;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2d;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Standalone JDK 25 automated verification suite for ProceduralSpider core math, 3D IK solver,
 * wall/pillar 3D kinematics, anti-spin unilateral leg-loss protection, gallop invariants,
 * silk-thread rappel state machine, stability polygons, OKLab palette, models, presets, and atomic reload.
 */
public final class ProceduralSpiderTests {
    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        testDampedLeastSquaresIKConvergenceAndJointLimits();
        testPolygonStabilityAndNearestPoint();
        testOklabRoundTripAndBlockColorPalette();
        testModelCommandParserAllRobotModels();
        testAllTenPresetsGeometryAndScaling();
        testLegLookupTopology();
        testAtomicConfigAndMessagesReload();
        testWallPlanarDistanceAnd3DRotation();
        testUnilateralLegLossAntiSpinGuard();
        testGallopAndWalkGaitInvariants();
        testSilkRappelStateMachineAndSpinneretAnchor();
        System.out.println("=== ALL " + passed + " PROCEDURAL SPIDER TESTS PASSED (0 FAILURES) ===");
    }

    private static void testDampedLeastSquaresIKConvergenceAndJointLimits() {
        for (String preset : List.of("spider", "hexbot")) {
            SpiderOptions opts = SpiderPresets.createPureGeometry(preset, 4, 1.0);
            int expected = "spider".equals(preset) ? 8 : 6;
            assertTrue(opts != null && opts.bodyPlan.legs.size() == expected, preset + " leg count mismatch");
            SpiderOptions.LegPlan leg0 = opts.bodyPlan.legs.get(0);

            List<IKChain3D.IKChainSegment3D> segs = leg0.segments.stream()
                    .map(s -> new IKChain3D.IKChainSegment3D(s.length, s.joint))
                    .toList();
            IKChain3D chain = new IKChain3D(segs);
            DampedLeastSquaresSolver solver = new DampedLeastSquaresSolver(DampedLeastSquaresSolver.Options.defaults());

            Vector rootPos = leg0.attachmentPosition.clone();
            IKChain3D.IKChainPose3D pose = chain.createPose(rootPos, leg0.restOrientation);

            Vector[] targets = {
                    leg0.restPosition.clone().add(new Vector(0.0, -0.9, 0.0)),
                    leg0.restPosition.clone().add(new Vector(0.25, -0.70, 0.30)),
                    leg0.restPosition.clone().add(new Vector(-0.20, -1.15, -0.20))
            };

            for (Vector t : targets) {
                solver.solve(chain, pose, new IKChain3D.IKTarget3D(t, null));
                var nodes = chain.getWorldNodes(pose);
                Vector tip = nodes.get(nodes.size() - 1).position();
                double err = tip.distance(t);
                assertTrue(err < 0.04, preset + " IK error too large: " + err + " for target " + t);

                for (int i = 0; i < chain.segments().size(); i++) {
                    IKChain3D.IKJoint3D joint = chain.segments().get(i).joint();
                    IKChain3D.IKJointPose3D st = pose.segments.get(i);
                    if (joint instanceof IKChain3D.IKHingeJoint3D h && st instanceof IKChain3D.IKHingeJointState3D hs) {
                        assertTrue(hs.angle >= h.minAngle() - 1e-6 && hs.angle <= h.maxAngle() + 1e-6,
                                "Hinge angle out of bounds: " + hs.angle);
                    } else if (joint instanceof IKChain3D.IKSwingTwistJoint3D sw && st instanceof IKChain3D.IKSwingTwistJointState3D sts) {
                        double swingMag = Math.hypot(sts.swingX, sts.swingY);
                        assertTrue(swingMag <= sw.maxSwing() + 1e-5, "Swing cone exceeded: " + swingMag);
                        assertTrue(sts.twist >= sw.minTwist() - 1e-6 && sts.twist <= sw.maxTwist() + 1e-6, "Twist exceeded: " + sts.twist);
                    }
                }
            }
        }
        pass("testDampedLeastSquaresIKConvergenceAndJointLimits");
    }

    private static void testPolygonStabilityAndNearestPoint() {
        List<Vector2d> square = List.of(
                new Vector2d(-1.0, -1.0),
                new Vector2d(1.0, -1.0),
                new Vector2d(1.0, 1.0),
                new Vector2d(-1.0, 1.0)
        );
        assertTrue(Polygon2D.pointInPolygon(new Vector2d(0.0, 0.0), square), "Center must be inside support polygon");
        assertTrue(!Polygon2D.pointInPolygon(new Vector2d(1.8, 0.2), square), "Outside point must be unstable");

        Vector2d nearest = Polygon2D.nearestPointInPolygon(new Vector2d(2.5, 0.3), square);
        assertTrue(Math.abs(nearest.x - 1.0) < 1e-6 && Math.abs(nearest.y - 0.3) < 1e-6,
                "Nearest point on edge incorrect: " + nearest);
        pass("testPolygonStabilityAndNearestPoint");
    }

    private static void testOklabRoundTripAndBlockColorPalette() {
        Color original = Color.fromRGB(64, 182, 224);
        OklabColor lab = OklabColor.fromRgb(original);
        Color back = lab.toRgb();
        assertTrue(Math.abs(back.getRed() - original.getRed()) <= 2
                && Math.abs(back.getGreen() - original.getGreen()) <= 2
                && Math.abs(back.getBlue() - original.getBlue()) <= 2,
                "OKLab RGB roundtrip drifted: " + back);

        var stream = BlockColorPalette.class.getClassLoader().getResourceAsStream("block_colors.json");
        assertTrue(stream != null, "block_colors.json resource must exist");
        BlockColorPalette palette = BlockColorPalette.loadFromStream(stream, m -> true);
        assertTrue(palette.entryCount() > 500, "Expected >500 brightness-indexed block entries, got " + palette.entryCount());
        Color grass = palette.getBlockColor(Material.GRASS_BLOCK, 15);
        assertTrue(grass != null, "GRASS_BLOCK color must resolve");
        BlockColorPalette.BlockColorMatch match = palette.findBestMatch(OklabColor.fromRgb(grass), true);
        assertTrue(match.material() != null && match.brightness() >= 0 && match.brightness() <= 15, "Match must be a valid block material");
        pass("testOklabRoundTripAndBlockColorPalette");
    }

    private static void testModelCommandParserAllRobotModels() {
        String[] commands = {
                SpiderModels.FLAT_TORSO_CMD,
                SpiderModels.BOXY_TORSO_CMD,
                SpiderModels.STEALTH_TORSO_CMD,
                SpiderModels.LEG_BASE_CMD,
                SpiderModels.LEG_FEMUR_CMD,
                SpiderModels.LEG_TIBIA_CMD,
                SpiderModels.LEG_TIP_CMD
        };
        int totalPieces = 0;
        boolean foundEye = false;
        boolean foundLights = false;
        boolean foundCloak = false;

        for (String cmd : commands) {
            List<ModelCommandParser.RawPiece> parsed = ModelCommandParser.parseRaw(cmd);
            assertTrue(!parsed.isEmpty(), "Parsed model should not be empty");
            for (ModelCommandParser.RawPiece p : parsed) {
                assertTrue(p.blockString().startsWith("minecraft:"), "Invalid block id: " + p.blockString());
                Matrix4f m = p.transform();
                assertTrue(Float.isFinite(m.m00()) && Float.isFinite(m.m30()) && Float.isFinite(m.m31()) && Float.isFinite(m.m32()),
                        "Matrix contains non-finite value");
                if (p.tags().contains("eye")) foundEye = true;
                if (p.tags().contains("blinking_lights")) foundLights = true;
                if (p.tags().contains("cloak")) foundCloak = true;
                totalPieces++;
            }
        }
        assertTrue(totalPieces >= 100, "Expected >=100 total model pieces across all 7 models, got " + totalPieces);
        assertTrue(foundEye && foundLights && foundCloak, "Expected eye, blinking_lights, and cloak tags in models");
        pass("testModelCommandParserAllRobotModels");
    }

    private static void testAllTenPresetsGeometryAndScaling() {
        int[] expectedLegs = {8, 8, 6, 8, 4, 6, 8, 6, 4, 2};
        assertTrue(SpiderPresets.PRESET_NAMES.size() == expectedLegs.length,
                "Expected 10 presets, got " + SpiderPresets.PRESET_NAMES.size());
        for (int i = 0; i < SpiderPresets.PRESET_NAMES.size(); i++) {
            String name = SpiderPresets.PRESET_NAMES.get(i);
            SpiderOptions opts = SpiderPresets.createPureGeometry(name, 4, 1.0);
            assertTrue(opts != null, "Preset failed: " + name);
            assertTrue(opts.bodyPlan.legs.size() == expectedLegs[i],
                    "Preset " + name + " expected " + expectedLegs[i] + " legs, got " + opts.bodyPlan.legs.size());
            double origHeight = opts.walkGait.stationary.bodyHeight;
            opts.rescaleTo(2.0);
            assertTrue(Math.abs(opts.bodyPlan.scale - 2.0) < 1e-6, "Scale should be 2.0");
            assertTrue(Math.abs(opts.walkGait.stationary.bodyHeight - origHeight * 2.0) < 1e-6, "Gait height must scale proportionally");
        }
        pass("testAllTenPresetsGeometryAndScaling");
    }

    private static void testLegLookupTopology() {
        assertTrue(LegLookUp.isLeftLeg(0) && LegLookUp.isRightLeg(1), "Pair 0 left/right mismatch");
        assertTrue(LegLookUp.isDiagonal1(0) && LegLookUp.isDiagonal2(1), "Diagonal wave 0 mismatch");
        assertTrue(LegLookUp.isDiagonal2(2) && LegLookUp.isDiagonal1(3), "Diagonal wave 1 mismatch");
        assertTrue(LegLookUp.horizontal(0) == 1 && LegLookUp.horizontal(1) == 0, "Horizontal pair mismatch");
        pass("testLegLookupTopology");
    }

    private static void testAtomicConfigAndMessagesReload() throws Exception {
        SpiderConfig defaultCfg = new SpiderConfig();
        assertTrue("spider".equals(defaultCfg.get().defaultPreset()), "Default preset should be 'spider'");
        assertTrue(defaultCfg.get().defaultGripEnabled(), "Default wall/ceiling grip should be enabled");

        Path dir = Files.createTempDirectory("proceduralspider-test");
        try {
            Path cfgFile = dir.resolve("config.yml");
            Files.writeString(cfgFile, """
                    schema-version: 1
                    limits:
                      max-spiders: 24
                      max-spiders-per-player: 6
                      min-scale: 0.4
                      max-scale: 3.0
                    defaults:
                      preset: cave_spider
                      segments: 4
                      segment-length: 1.2
                      scale: 1.5
                    """, StandardCharsets.UTF_8);

            SpiderConfig cfg = new SpiderConfig();
            SpiderConfig.ReloadResult ok = cfg.reloadFromPath(cfgFile);
            assertTrue(ok.success(), "Valid config must reload cleanly: " + ok.detail());
            assertTrue(cfg.get().maxSpiders() == 24 && "cave_spider".equals(cfg.get().defaultPreset()), "Config values mismatch");

            Files.writeString(cfgFile, "schema-version: 1\nlimits:\n  max-spiders: -5\n", StandardCharsets.UTF_8);
            SpiderConfig.ReloadResult failRange = cfg.reloadFromPath(cfgFile);
            assertTrue(!failRange.success(), "Negative max-spiders must be rejected");
            assertTrue(cfg.get().maxSpiders() == 24 && "cave_spider".equals(cfg.get().defaultPreset()),
                    "Last valid snapshot must survive failed reload");

            Files.writeString(cfgFile, "limits: [unclosed", StandardCharsets.UTF_8);
            SpiderConfig.ReloadResult failYaml = cfg.reloadFromPath(cfgFile);
            assertTrue(!failYaml.success(), "Malformed YAML must fail");
            assertTrue(cfg.get().maxSpiders() == 24, "Snapshot corrupted after malformed YAML");

            Path msgFile = dir.resolve("messages.yml");
            Files.writeString(msgFile, "prefix: '<green>[Test]</green> '\nactions:\n  reloaded: '<aqua>OK</aqua>'\n", StandardCharsets.UTF_8);
            SpiderMessages msgs = new SpiderMessages();
            SpiderConfig.ReloadResult msgOk = msgs.reloadFromPath(msgFile);
            assertTrue(msgOk.success(), "Valid messages.yml must load");
            assertTrue(msgs.prefixed("actions.reloaded") != null, "MiniMessage component must deserialize");
        } finally {
            Files.walk(dir).sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (Exception ignored) {}
            });
        }
        pass("testAtomicConfigAndMessagesReload");
    }

    private static void testWallPlanarDistanceAnd3DRotation() {
        // On a vertical wall with normal +X, stepping straight up +Y has 0 horizontal XZ distance,
        // but planarDistance orthogonal to +X must report exact vertical step length (1.5 blocks).
        Vector a = new Vector(5.0, 2.0, 3.0);
        Vector b = new Vector(5.0, 3.5, 3.0);
        assertTrue(MathUtil.horizontalDistance(a, b) < 1e-9, "Horizontal distance on vertical step is 0");
        double wallStep = MathUtil.planarDistance(a, b, new Vector(1.0, 0.0, 0.0));
        assertTrue(Math.abs(wallStep - 1.5) < 1e-6, "Planar wall step distance expected 1.5, got " + wallStep);

        // 3D rotation around origin by +90 deg around X axis maps (0, 0, 1) -> (0, -1, 0)
        Vector pt = new Vector(0.0, 0.0, 1.0);
        MathUtil.rotateAroundOrigin(pt, new Vector3f((float) (Math.PI * 0.5), 0f, 0f), new Vector(0.0, 0.0, 0.0));
        assertTrue(Math.abs(pt.getX()) < 1e-5 && Math.abs(pt.getY() + 1.0) < 1e-5 && Math.abs(pt.getZ()) < 1e-5,
                "3D wall pitch rotation mismatch: " + pt);
        pass("testWallPlanarDistanceAnd3DRotation");
    }

    private static void testUnilateralLegLossAntiSpinGuard() {
        // Verify pure toppling attenuation drops cleanly to 0 past tilt limit
        assertTrue(SpiderBody.computeTopplingAttenuation(1.0, false, true) > 0.99, "Upright attenuation should be ~1");
        assertTrue(SpiderBody.computeTopplingAttenuation(0.65, false, true) == 0.0,
                "Unilateral leg-loss tilt past ~47 deg must attenuate toppling torque to 0");
        assertTrue(SpiderBody.computeTopplingAttenuation(0.75, true, false) == 0.0,
                "Grounded side-list past ~37 deg must attenuate toppling torque to 0");

        // Verify hard angular clamp
        Vector3f hugeSpin = new Vector3f(4.0f, 0.0f, -3.0f);
        SpiderBody.clampAngularVelocity(hugeSpin, SpiderBody.MAX_UNILATERAL_ANGULAR_SPEED);
        assertTrue(hugeSpin.length() <= SpiderBody.MAX_UNILATERAL_ANGULAR_SPEED + 1e-5f,
                "Angular clamp failed: " + hugeSpin.length());

        // Simulate 60 ticks with all 4 left legs disabled on an 8-leg spider; ensure omega remains bounded and finite
        SpiderOptions opts = SpiderPresets.createPureGeometry("spider", 4, 1.0);
        assertTrue(opts != null, "spider preset must exist");
        SpiderBody body = new SpiderBody(UUID.randomUUID(), null, new Vector(0.0, 10.0, 0.0), new Quaternionf());
        body.update(opts, null, null);
        for (int i = 0; i < body.legs().size(); i++) {
            if (LegLookUp.isLeftLeg(i)) body.legs().get(i).setDisabled(true);
        }
        body.rotationalVelocity().set(0f, 0f, 1.5f); // inject strong spin disturbance
        for (int t = 0; t < 60; t++) {
            body.update(opts, null, null);
            assertTrue(Float.isFinite(body.rotationalVelocity().length()), "Angular velocity became NaN/Inf");
            assertTrue(body.rotationalVelocity().length() <= SpiderBody.MAX_UNILATERAL_ANGULAR_SPEED + 1e-4f,
                    "Spin exceeded unilateral cap on tick " + t + ": " + body.rotationalVelocity().length());
        }
        assertTrue(body.rotationalVelocity().length() < 0.05f,
                "Unilateral spin must damp out smoothly, got " + body.rotationalVelocity().length());
        pass("testUnilateralLegLossAntiSpinGuard");
    }

    private static void testGallopAndWalkGaitInvariants() {
        SpiderOptions opts = SpiderPresets.createPureGeometry("spider", 4, 1.0);
        assertTrue(opts != null, "spider preset must exist");
        SpiderOptions.Gait walk = opts.walkGait;
        SpiderOptions.Gait gallop = opts.gallopGait;

        assertTrue(walk.legMoveSpeed >= walk.maxSpeed * 2.2, "Walk legs must overtake body cleanly");
        assertTrue(gallop.legMoveSpeed >= gallop.maxSpeed * 2.1, "Gallop legs must overtake sprinting body cleanly");
        assertTrue(gallop.comfortZoneRadius > gallop.moving.triggerZoneRadius * 1.4,
                "Gallop comfort zone must exceed moving trigger zone to prevent running stutter");
        assertTrue(gallop.crossPairCooldown <= 2, "Gallop crossPairCooldown must stay snappy");
        pass("testGallopAndWalkGaitInvariants");
    }

    private static void testSilkRappelStateMachineAndSpinneretAnchor() {
        SpiderOptions opts = SpiderPresets.createPureGeometry("spider", 4, 1.0);
        assertTrue(opts != null, "spider preset must exist");
        // Spawn upside-down on a ceiling at Y=20
        Quaternionf upsideDown = new Quaternionf().rotateZ((float) Math.PI);
        SpiderBody body = new SpiderBody(UUID.randomUUID(), null, new Vector(0.0, 20.0, 0.0), upsideDown);
        body.update(opts, null, null);

        AtomicBoolean started = new AtomicBoolean(false);
        AtomicBoolean landed = new AtomicBoolean(false);
        boolean ok = body.startRappel(opts, new Vector(0.5, 12.0, 0.5), true, () -> started.set(true));
        assertTrue(ok && started.get() && body.isRappelling(), "Silk rappel should start cleanly");
        assertTrue(body.silkAnchor() != null && MathUtil.isFinite(body.silkAnchor()), "Silk anchor must be finite");

        Vector spinPos = body.spinneretWorldPosition(opts.bodyPlan.scale);
        assertTrue(MathUtil.isFinite(spinPos) && spinPos.distance(body.position()) > 1.0,
                "Spinneret tip should sit at rear of abdomen");

        double startY = body.position().getY();
        int ticks = 0;
        while (body.isRappelling() && ticks < 200) {
            body.update(opts, null, null, () -> landed.set(true));
            ticks++;
        }
        assertTrue(!body.isRappelling() && landed.get(), "Spider must complete silk rappel touchdown within 200 ticks");
        assertTrue(body.silkAnchor() == null, "Silk anchor must clear after touchdown");
        assertTrue(body.position().getY() < startY - 5.0, "Spider must descend smoothly to floor");
        assertTrue(body.upDirection().getY() > 0.95, "Spider must land upright (+Y), got " + body.upDirection());
        for (Leg leg : body.legs()) {
            assertTrue(MathUtil.isFinite(leg.endEffector()), "Leg end-effector must remain finite after rappel");
        }
        pass("testSilkRappelStateMachineAndSpinneretAnchor");
    }

    private static void assertTrue(boolean cond, String message) {
        if (!cond) throw new AssertionError(message);
    }

    private static void pass(String name) {
        passed++;
        System.out.println("  [PASS] " + name);
    }
}
