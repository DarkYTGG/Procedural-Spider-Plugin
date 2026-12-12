package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.ik.IKChain3D;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.model.AnimatedPalette;
import com.dark.proceduralspider.model.DisplayModel;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Full runtime configuration state for an individual procedural spider instance:
 * Walk & Gallop gaits, BodyPlan (legs, segments, torso/leg DisplayModels, palettes),
 * Cloak options, Debug flags, and Footstep sound tuning.
 */
public final class SpiderOptions {
    public enum GaitMode { WALK, GALLOP }

    public enum OrientationMode {
        Y_AXIS,
        SPIDER_ORIENTATION,
        GROUND_ORIENTATION;

        public Quaternionf resolve(SpiderBody body) {
            return switch (this) {
                case Y_AXIS -> MathUtil.horizontal(body.orientation());
                case SPIDER_ORIENTATION -> new Quaternionf(body.orientation());
                case GROUND_ORIENTATION -> new Quaternionf(body.preferredOrientation());
            };
        }
    }

    public static final class Posture {
        public double bodyHeight;
        public double triggerZoneRadius;

        public Posture(double bodyHeight, double triggerZoneRadius) {
            this.bodyHeight = bodyHeight;
            this.triggerZoneRadius = triggerZoneRadius;
        }

        public void scale(double s) {
            bodyHeight *= s;
            triggerZoneRadius *= s;
        }

        public Posture copy() {
            return new Posture(bodyHeight, triggerZoneRadius);
        }

        public Posture lerpTo(Posture target, double factor) {
            double f = MathUtil.clamp(factor, 0.0, 1.0);
            return new Posture(
                    MathUtil.lerp(bodyHeight, target.bodyHeight, f),
                    MathUtil.lerp(triggerZoneRadius, target.triggerZoneRadius, f)
            );
        }
    }

    public static final class Gait {
        public final GaitMode mode;
        public Posture stationary = new Posture(1.1, 0.25);
        public Posture moving = new Posture(1.1, 0.8);
        public double maxBodyDistanceFromGround = 0.25;

        public double maxSpeed;
        public double moveAcceleration = 0.15 / 4.0;
        public float rotateAcceleration = 0.15f / 4.0f;
        public float rotationalDragCoefficient = 0.2f;

        public double legMoveSpeed;
        public double legLiftHeight = 0.35;
        public double comfortZoneRadius = 1.2;

        public double gravityAcceleration = 0.08;
        public double airDragCoefficient = 0.02;
        public double bounceFactor = 0.5;

        public double bodyHeightCorrectionAcceleration = 0.08 * 4.0;
        public double bodyHeightCorrectionFactor = 0.25;

        public boolean legScanAlternativeGround = true;
        public double legScanHeightBias = 0.5;

        public double tridentKnockBack = 0.3;
        public double tridentRotationalKnockBack = 0.3 / 4.0;
        public double legLookAheadFraction = 0.6;
        public double groundDragCoefficient = 0.2;

        public int samePairCooldown = 1;
        public int crossPairCooldown = 1;

        public double gripAcceleration = 0.08 * 4.0;
        public boolean grip = false;

        public double topplingAcceleration = 0.08 / 4.0;
        public double uncomfortableSpeedMultiplier = 0.0;

        public float preferredPitchLeeway = MathUtil.toRadians(10f);
        public OrientationMode scanOrientation = OrientationMode.Y_AXIS;
        public float preferredRotationLerpFraction = 0.3f;
        public float rotationLerp = 0.3f;

        private Gait(double walkSpeed, GaitMode mode) {
            this.mode = mode;
            this.maxSpeed = walkSpeed;
            this.legMoveSpeed = walkSpeed * 2.5;
        }

        public static Gait defaultWalk() {
            Gait g = new Gait(0.15, GaitMode.WALK);
            g.stationary = new Posture(0.95, 0.24);
            g.moving = new Posture(0.95, 0.72);
            g.legMoveSpeed = 0.42;
            g.legLiftHeight = 0.34;
            g.comfortZoneRadius = 1.45;
            return g;
        }

        public static Gait defaultGallop() {
            Gait g = new Gait(0.28, GaitMode.GALLOP);
            g.stationary = new Posture(0.95, 0.28);
            g.moving = new Posture(1.05, 0.92);
            g.moveAcceleration = 0.22 / 4.0;
            g.legMoveSpeed = 0.62;
            g.legLiftHeight = 0.38;
            g.comfortZoneRadius = 1.70;
            g.rotateAcceleration = 0.22f / 4.0f;
            g.uncomfortableSpeedMultiplier = 0.55;
            g.samePairCooldown = 1;
            g.crossPairCooldown = 2;
            return g;
        }

        public void scale(double factor) {
            stationary.scale(factor);
            moving.scale(factor);
            maxBodyDistanceFromGround *= factor;
            maxSpeed *= factor;
            moveAcceleration *= factor;
            legMoveSpeed *= factor;
            legLiftHeight *= factor;
            comfortZoneRadius *= factor;
            legScanHeightBias *= factor;
            tridentRotationalKnockBack /= factor;
        }
    }

    public static final class CloakOptions {
        public double moveSpeed = 1.0 / 255.0;
        public double lerpSpeed = 0.3;
        public double lerpRandomness = 0.3;
        public boolean allowCustomBrightness = true;
    }

    public static final class DebugOptions {
        public boolean scanBars = true;
        public boolean triggerZones = true;
        public boolean endEffectors = true;
        public boolean targetPositions = true;
        public boolean legPolygons = true;
        public boolean centreOfMass = true;
        public boolean normalForce = true;
        public boolean orientation = true;
        public boolean preferredOrientation = true;
    }

    public static final class SoundOptions {
        public Sound stepSound = null;
        public float stepVolume = 0.2f;
        public float stepPitch = 1.0f;
        public float volumeVary = 0.1f;
        public float pitchVary = 0.1f;

        public void playStep(World world, Vector pos, Sound overrideSound, float volScale, float pitchScale) {
            Sound s = overrideSound != null ? overrideSound : (stepSound != null ? stepSound : Sound.BLOCK_NETHERITE_BLOCK_STEP);
            float v = (stepVolume + ThreadLocalRandom.current().nextFloat() * volumeVary) * volScale;
            float p = (stepPitch + ThreadLocalRandom.current().nextFloat() * pitchVary) * pitchScale;
            world.playSound(pos.toLocation(world), s, v, p);
        }
    }

    public static final class SegmentPlan {
        public double length;
        public IKChain3D.IKJoint3D joint;
        public DisplayModel model;

        public SegmentPlan(double length, IKChain3D.IKJoint3D joint, DisplayModel model) {
            this.length = length;
            this.joint = joint;
            this.model = model;
        }

        public SegmentPlan copy() {
            return new SegmentPlan(length, joint, model.copy());
        }
    }

    public static final class LegPlan {
        public final Vector attachmentPosition;
        public final Vector restPosition;
        public final List<SegmentPlan> segments;
        public final Quaternionf restOrientation;

        public LegPlan(Vector attachmentPosition, Vector restPosition, List<SegmentPlan> segments, Quaternionf hipOrientation) {
            this.attachmentPosition = attachmentPosition.clone();
            this.restPosition = restPosition.clone();
            this.segments = new ArrayList<>(segments);
            Vector dir = restPosition.clone().subtract(attachmentPosition);
            this.restOrientation = MathUtil.aimOrientation(dir).mul(hipOrientation);
        }
    }

    public static final class BodyPlan {
        public double scale = 1.0;
        public final List<LegPlan> legs = new ArrayList<>();
        public DisplayModel bodyModel = DisplayModel.empty();
        public AnimatedPalette.Preset eyePalette = AnimatedPalette.Preset.CYAN_EYES;
        public AnimatedPalette.Preset blinkingPalette = AnimatedPalette.Preset.CYAN_BLINKING_LIGHTS;

        public void scale(double factor) {
            this.scale *= factor;
            this.bodyModel.scale((float) factor);
            for (LegPlan leg : legs) {
                leg.attachmentPosition.multiply(factor);
                leg.restPosition.multiply(factor);
                for (SegmentPlan seg : leg.segments) {
                    seg.length *= factor;
                    seg.model.scale((float) factor);
                }
            }
        }
    }

    public String presetName = "spider";
    public Gait walkGait = Gait.defaultWalk();
    public Gait gallopGait = Gait.defaultGallop();
    public boolean gallop = false;
    public CloakOptions cloak = new CloakOptions();
    public BodyPlan bodyPlan = new BodyPlan();
    public DebugOptions debug = new DebugOptions();
    public SoundOptions sound = new SoundOptions();
    public boolean autoSilkRappel = true;

    public Gait activeGait() {
        return gallop ? gallopGait : walkGait;
    }

    public void setGrip(boolean enabled) {
        walkGait.grip = enabled;
        gallopGait.grip = enabled;
        OrientationMode mode = enabled ? OrientationMode.GROUND_ORIENTATION : OrientationMode.Y_AXIS;
        walkGait.scanOrientation = mode;
        gallopGait.scanOrientation = mode;
    }

    public void rescaleTo(double targetScale) {
        double ratio = targetScale / Math.max(0.05, bodyPlan.scale);
        walkGait.scale(ratio);
        gallopGait.scale(ratio);
        bodyPlan.scale(ratio);
    }
}
