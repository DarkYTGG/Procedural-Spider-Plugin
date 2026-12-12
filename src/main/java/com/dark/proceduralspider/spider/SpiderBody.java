package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.math.Polygon2D;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector2d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Physics-driven procedural spider body:
 * - Calculates support polygon from grounded legs, Center of Mass, and Center of Pressure
 * - Realistic toppling angular torque with tilt-angle attenuation, unilateral-loss damping,
 *   and angular velocity clamping (never spins infinitely when one side's legs are disabled)
 * - Full 3D wall/ceiling/1x1-pillar climbing transitions, ledge cresting, and 3D collision resolution
 * - Ceiling & high-drop silk-thread rappelling state machine with spinneret anchor tracking
 * - Smoothly fits preferred body orientation from all grounded legs' surface normals & foot plane
 */
public final class SpiderBody {
    public record ContactInfo(
            Vector supportAxis,
            Vector centerOfPressure,
            List<Vector> contactPolygon,
            Vector centreOfMass,
            boolean stable
    ) {
    }

    public static final float MAX_ANGULAR_SPEED = 0.30f;
    public static final float MAX_UNILATERAL_ANGULAR_SPEED = 0.16f;
    private static final int RAPPEL_MAX_TICKS = 320;
    private static final int RAPPEL_COOLDOWN_TICKS = 45;

    private final UUID uuid;
    private final World world;
    private final Vector position;
    private final Quaternionf orientation;
    private final Quaternionf preferredOrientation;

    private final Vector velocity = new Vector(0.0, 0.0, 0.0);
    private final Vector3f rotationalVelocity = new Vector3f();
    private final Vector contactAcceleration = new Vector(0.0, 0.0, 0.0);

    private boolean onGround = false;
    private boolean walking = false;
    private boolean rotatingYaw = false;
    private List<Leg> legs = List.of();
    private ContactInfo contact = null;
    private SpiderOptions.BodyPlan lastAppliedBodyPlan = null;

    private float preferredPitch;
    private float preferredRoll;

    // Wall / 1x1 pillar climbing transition memory
    private Vector climbTransitionNormal = null;
    private int climbTransitionTicks = 0;

    // Silk-thread rappelling state
    private boolean rappelling = false;
    private Vector silkAnchor = null;
    private double rappelFloorY = 0.0;
    private int rappelTicks = 0;
    private int rappelCooldownTicks = 0;
    private Vector rappelAimTarget = null;

    public SpiderBody(UUID uuid, World world, Vector position, Quaternionf orientation) {
        this.uuid = uuid;
        this.world = world;
        this.position = position.clone();
        this.orientation = new Quaternionf(orientation);
        this.preferredOrientation = new Quaternionf(orientation);
        Vector3f euler = this.orientation.getEulerAnglesYXZ(new Vector3f());
        this.preferredPitch = euler.x;
        this.preferredRoll = euler.z;
    }

    public UUID uuid() { return uuid; }
    public World world() { return world; }
    public Vector position() { return position; }
    public Quaternionf orientation() { return orientation; }
    public Quaternionf preferredOrientation() { return preferredOrientation; }
    public Vector velocity() { return velocity; }
    public Vector3f rotationalVelocity() { return rotationalVelocity; }
    public Vector contactAcceleration() { return contactAcceleration; }
    public boolean onGround() { return onGround; }
    public boolean isWalking() { return walking; }
    public void setWalking(boolean walking) { this.walking = walking; }
    public boolean isRotatingYaw() { return rotatingYaw; }
    public void setRotatingYaw(boolean rotatingYaw) { this.rotatingYaw = rotatingYaw; }
    public List<Leg> legs() { return legs; }
    public ContactInfo contact() { return contact; }

    public boolean isRappelling() { return rappelling; }
    public Vector silkAnchor() { return silkAnchor; }
    public int rappelTicks() { return rappelTicks; }
    public double rappelFloorY() { return rappelFloorY; }

    /**
     * Exact world-space rear abdomen spinneret tip where the silk thread extrudes.
     */
    public Vector spinneretWorldPosition(double scale) {
        double s = Math.max(0.2, scale);
        return MathUtil.rotate(new Vector(0.0, 0.14 * s, -1.48 * s), orientation).add(position);
    }

    public void invalidateBodyPlan() {
        this.lastAppliedBodyPlan = null;
    }

    public Location location() {
        Location loc = position.toLocation(world);
        loc.setDirection(forwardDirection());
        return loc;
    }

    public Vector forwardDirection() {
        return MathUtil.rotate(MathUtil.forwardVector(), orientation);
    }

    public Vector upDirection() {
        return MathUtil.rotate(MathUtil.upVector(), orientation);
    }

    public SpiderOptions.Posture posture(SpiderOptions.Gait gait) {
        if (rotatingYaw) {
            return gait.moving.copy();
        }
        double speedFrac = gait.maxSpeed > 1e-6 ? velocity.length() / gait.maxSpeed : 0.0;
        return gait.stationary.lerpTo(gait.moving, speedFrac);
    }

    public void accelerateRotation(Vector axis, float angle) {
        Vector3f a = axis.toVector3f();
        if (a.lengthSquared() < 1e-12f) return;
        a.normalize().mul(angle);
        rotationalVelocity.add(a);
        clampAngularVelocity(rotationalVelocity, MAX_ANGULAR_SPEED);
    }

    public void teleport(Vector newPosition) {
        Vector diff = newPosition.clone().subtract(position);
        position.copy(newPosition);
        if (rappelling) {
            rappelling = false;
            silkAnchor = null;
            rappelAimTarget = null;
        }
        for (Leg leg : legs) {
            leg.endEffector().add(diff);
        }
    }

    /**
     * Pure deterministic toppling attenuation factor in [0, 1].
     * Prevents perpetual spinning when all legs on one side are disabled by smoothly reducing
     * toppling torque to 0 once the torso reaches a realistic side-list angle.
     */
    public static double computeTopplingAttenuation(double cosTilt, boolean onGround, boolean unilateralLoss) {
        double limitCos = onGround ? 0.80 : (unilateralLoss ? 0.68 : 0.57);
        if (cosTilt <= limitCos) return 0.0;
        return MathUtil.clamp((cosTilt - limitCos) / (1.0 - limitCos), 0.0, 1.0);
    }

    /**
     * Clamps angular velocity magnitude safely in-place.
     */
    public static void clampAngularVelocity(Vector3f omega, float maxRadPerTick) {
        float lenSq = omega.lengthSquared();
        if (lenSq > maxRadPerTick * maxRadPerTick && lenSq > 1e-12f) {
            omega.mul(maxRadPerTick / (float) Math.sqrt(lenSq));
        }
    }

    /**
     * Evaluates whether the spider should automatically drop a silk thread from a ceiling or high overhang.
     */
    public boolean checkAutoRappel(SpiderOptions options, Vector desiredTarget, boolean riderSneak, Runnable onRappelStart) {
        if (rappelling || !options.autoSilkRappel || rappelCooldownTicks > 0 || world == null) {
            return false;
        }

        Vector bodyUp = upDirection();
        boolean onCeiling = bodyUp.getY() < -0.40;
        boolean onHighWall = Math.abs(bodyUp.getY()) < 0.35;

        int groundedCount = 0;
        for (Leg leg : legs) {
            if (leg.isGrounded()) groundedCount++;
        }

        boolean targetFarBelow = desiredTarget != null && desiredTarget.getY() < position.getY() - 3.0;
        boolean targetDirectlyUnder = desiredTarget != null
                && desiredTarget.getY() < position.getY() - 4.2
                && MathUtil.horizontalDistance(position, desiredTarget) < 5.5;
        boolean lostCeilingGrip = onCeiling && groundedCount < 2;

        boolean shouldAttempt = (onCeiling && (targetFarBelow || riderSneak || lostCeilingGrip))
                || targetDirectlyUnder
                || (riderSneak && (onCeiling || onHighWall));

        if (!shouldAttempt) {
            return false;
        }
        return startRappel(options, desiredTarget, false, onRappelStart);
    }

    /**
     * Starts a controlled silk-thread rappel straight down to the floor below.
     */
    public boolean startRappel(SpiderOptions options, Vector desiredTarget, boolean force, Runnable onRappelStart) {
        if (rappelling) return false;
        if (!force && rappelCooldownTicks > 0) return false;

        double scale = Math.max(0.2, options.bodyPlan.scale);
        double floorY;
        Vector anchor;

        if (world != null) {
            RayTraceResult floorHit = MathUtil.raycastGround(world, position, MathUtil.downVector(), 64.0);
            if (floorHit == null) return false;
            floorY = floorHit.getHitPosition().getY();
            double dropDist = position.getY() - floorY;

            boolean onCeiling = upDirection().getY() < -0.40;
            double minDrop = force ? 1.8 * scale : (onCeiling ? 3.2 * scale : 4.2 * scale);
            if (dropDist < minDrop) return false;

            RayTraceResult ceilHit = MathUtil.raycastGround(world, position, MathUtil.upVector(), 3.2 * scale);
            anchor = ceilHit != null
                    ? ceilHit.getHitPosition()
                    : position.clone().add(new Vector(0.0, 0.55 * scale, 0.0));
        } else {
            if (!force) return false;
            floorY = position.getY() - 8.0 * scale;
            anchor = position.clone().add(new Vector(0.0, 0.55 * scale, 0.0));
        }

        this.rappelling = true;
        this.silkAnchor = anchor;
        this.rappelFloorY = floorY;
        this.rappelTicks = 0;
        this.rappelAimTarget = desiredTarget != null ? desiredTarget.clone() : null;
        this.onGround = false;
        this.walking = false;
        this.velocity.zero();
        this.rotationalVelocity.zero();
        this.climbTransitionNormal = null;
        this.climbTransitionTicks = 0;

        if (onRappelStart != null) onRappelStart.run();
        return true;
    }

    public void updateRappelAimTarget(Vector desiredTarget) {
        if (rappelling && desiredTarget != null) {
            this.rappelAimTarget = desiredTarget.clone();
        }
    }

    public void update(SpiderOptions options, Runnable onHitGround, Consumer<Leg> onLegStep) {
        update(options, onHitGround, onLegStep, null);
    }

    public void update(SpiderOptions options, Runnable onHitGround, Consumer<Leg> onLegStep, Runnable onRappelLand) {
        SpiderOptions.Gait gait = options.activeGait();
        if (rappelCooldownTicks > 0) rappelCooldownTicks--;

        ensureLegsBuilt(options);

        // Silk-thread rappel mode overrides normal walking physics cleanly until touchdown
        if (rappelling) {
            updateRappel(options, onRappelLand);
            return;
        }

        // Detect walls, 1x1 pillars, ceilings, and pillar-top crests ahead before fitting body orientation
        detectClimbTransitions(options, gait);
        updatePreferredAngles(options, gait);

        Vector upAxis = MathUtil.rotate(MathUtil.upVector(), preferredOrientation).normalize();
        int groundedCount = 0;
        int leftEnabled = 0;
        int rightEnabled = 0;
        for (int i = 0; i < legs.size(); i++) {
            Leg leg = legs.get(i);
            if (leg.isGrounded()) groundedCount++;
            if (!leg.isDisabled()) {
                if (LegLookUp.isLeftLeg(i)) leftEnabled++;
                else rightEnabled++;
            }
        }
        double fracGrounded = legs.isEmpty() ? 0.0 : (double) groundedCount / legs.size();
        boolean unilateralLoss = legs.size() >= 2 && ((leftEnabled == 0 && rightEnabled > 0) || (rightEnabled == 0 && leftEnabled > 0));

        Vector acceleration = new Vector(0.0, -gait.gravityAcceleration, 0.0);

        float maxOmega = unilateralLoss ? MAX_UNILATERAL_ANGULAR_SPEED : MAX_ANGULAR_SPEED;
        clampAngularVelocity(rotationalVelocity, maxOmega);
        float angSpeed = rotationalVelocity.length();
        if (angSpeed > 1e-8f) {
            orientation.premul(new Quaternionf().rotateAxis(
                    angSpeed,
                    rotationalVelocity.x / angSpeed,
                    rotationalVelocity.y / angSpeed,
                    rotationalVelocity.z / angSpeed
            )).normalize();
        }

        ContactInfo curContact = calcContact(gait);
        this.contact = curContact;

        // Toppling angular acceleration with realistic tilt cap & unilateral-loss anti-spin guard
        Vector refUp = gait.grip ? upAxis : MathUtil.upVector();
        Vector bodyUp = upDirection().normalize();
        double cosTilt = bodyUp.dot(refUp);

        if (curContact != null && !curContact.stable() && curContact.centerOfPressure() != null && curContact.centreOfMass() != null) {
            double atten = computeTopplingAttenuation(cosTilt, onGround, unilateralLoss);
            if (atten > 1e-4) {
                Vector lever = curContact.centreOfMass().clone().subtract(curContact.centerOfPressure());
                Vector gravDir = new Vector(0.0, -1.0, 0.0);
                Vector horizLever = lever.clone().subtract(gravDir.clone().multiply(lever.dot(gravDir)));
                double overhang = horizLever.length();
                if (overhang > 1e-6) {
                    Vector axis = horizLever.crossProduct(gravDir).normalize();
                    double angAcc = gait.topplingAcceleration * overhang * atten;
                    rotationalVelocity.add(axis.toVector3f().mul((float) angAcc));
                }
            }
        }

        // Gentle self-righting guard if knocked past ~65 degrees on flat non-grip ground so it never rolls perpetually
        if (!gait.grip && cosTilt < 0.42 && onGround) {
            Vector rightAxis = bodyUp.clone().crossProduct(MathUtil.upVector());
            if (rightAxis.lengthSquared() > 1e-6) {
                rightAxis.normalize();
                rotationalVelocity.add(rightAxis.toVector3f().mul(0.04f));
            }
        }

        contactAcceleration.zero();
        if (curContact != null) {
            Vector preferredPos = calcPreferredPosition(gait);
            Vector n = curContact.supportAxis().clone().normalize();
            double gripLimit = gait.grip ? gait.gripAcceleration * Math.max(fracGrounded, climbTransitionTicks > 0 ? 0.55 : 0.0) : 0.0;

            Vector gravity = new Vector(0.0, -gait.gravityAcceleration, 0.0);
            double gravityIntoSurface = gravity.dot(n);
            Vector gravityTangent = gravity.clone().subtract(n.clone().multiply(gravityIntoSurface));

            double heightError = preferredPos.clone().subtract(position).dot(n);
            double heightRate = velocity.dot(n);
            double springLimit = gait.bodyHeightCorrectionAcceleration * Math.max(fracGrounded, 0.25);
            double heightSpring = MathUtil.clamp(heightError - heightRate, -springLimit, springLimit);

            double support = Math.max(0.0, -gravityIntoSurface * fracGrounded + heightSpring);
            boolean gravPressesIn = gravityIntoSurface < 0.0;
            double adhesionForce = (gravPressesIn ? 0.0 : Math.min(0.0, heightSpring)) - Math.max(0.0, gravityIntoSurface);
            double adhesion = MathUtil.clamp(adhesionForce, -gripLimit, 0.0);

            Vector traction = gravityTangent.multiply(-1.0);
            if (traction.lengthSquared() > gripLimit * gripLimit) {
                if (gripLimit > 1e-9) {
                    traction.normalize().multiply(gripLimit);
                } else {
                    traction.zero();
                }
            }

            contactAcceleration.copy(n.clone().multiply(support + adhesion).add(traction));
            acceleration.add(contactAcceleration);
        }

        velocity.add(acceleration);

        if (!walking) {
            double legDrag = 1.0 - gait.groundDragCoefficient * fracGrounded;
            MathUtil.scaleTangential(velocity, upAxis, legDrag);
        }
        if (onGround) {
            MathUtil.scaleTangential(velocity, upAxis, 0.5);
        }
        velocity.multiply(1.0 - gait.airDragCoefficient);

        rotationalVelocity.mul((float) (1.0 - gait.rotationalDragCoefficient * Math.max(fracGrounded, 0.25)));
        if (onGround) {
            rotationalVelocity.mul(0.50f);
        }
        if (unilateralLoss) {
            // Extra roll damping when limping on one side so the spider lists cleanly without spinning
            rotationalVelocity.mul(0.62f);
        }
        clampAngularVelocity(rotationalVelocity, maxOmega);

        position.add(velocity);

        // Resolve full 3D torso collisions (prevents clipping into 1x1 pillars, walls, and composters)
        resolveBodyCollisions(options, gait, onHitGround);

        // Update legs in alternating diagonal wave order
        List<Integer> order = legsInUpdateOrder();
        for (int idx : order) {
            legs.get(idx).updateMemo();
        }
        for (int idx : order) {
            Leg leg = legs.get(idx);
            if (leg.update(idx) && onLegStep != null) {
                onLegStep.accept(leg);
            }
        }

        updatePreferredAngles(options, gait);
    }

    private void ensureLegsBuilt(SpiderOptions options) {
        if (lastAppliedBodyPlan != options.bodyPlan || legs.size() != options.bodyPlan.legs.size()) {
            List<Leg> built = new ArrayList<>(options.bodyPlan.legs.size());
            for (SpiderOptions.LegPlan lp : options.bodyPlan.legs) {
                built.add(new Leg(this, lp, options));
            }
            this.legs = Collections.unmodifiableList(built);
            this.lastAppliedBodyPlan = options.bodyPlan;
        }
    }

    private void updateRappel(SpiderOptions options, Runnable onRappelLand) {
        rappelTicks++;
        double scale = Math.max(0.2, options.bodyPlan.scale);
        SpiderOptions.Gait gait = options.activeGait();
        double bodyH = gait.stationary.bodyHeight;

        if (world != null) {
            RayTraceResult floorHit = MathUtil.raycastGround(world, position, MathUtil.downVector(), 64.0);
            if (floorHit != null) {
                rappelFloorY = floorHit.getHitPosition().getY();
            }
        }

        double distToFloor = position.getY() - rappelFloorY;
        boolean nearGround = distToFloor <= 2.5 * scale;
        double descentSpeed = nearGround ? 0.11 * scale : 0.20 * scale;

        // Subtle organic spider-on-a-thread sway + gentle pull within silk cone
        double vx = Math.sin(rappelTicks * 0.14) * 0.014 * scale;
        double vz = Math.cos(rappelTicks * 0.11) * 0.014 * scale;

        if (silkAnchor != null) {
            double maxConeRadius = 1.35 * scale;
            Vector targetXZ = silkAnchor.clone();
            if (rappelAimTarget != null) {
                Vector deltaAim = new Vector(
                        rappelAimTarget.getX() - silkAnchor.getX(),
                        0.0,
                        rappelAimTarget.getZ() - silkAnchor.getZ()
                );
                double aimLen = deltaAim.length();
                if (aimLen > maxConeRadius) {
                    deltaAim.multiply(maxConeRadius / aimLen);
                }
                targetXZ.add(deltaAim);
            }
            vx += MathUtil.clamp((targetXZ.getX() - position.getX()) * 0.08, -0.06 * scale, 0.06 * scale);
            vz += MathUtil.clamp((targetXZ.getZ() - position.getZ()) * 0.08, -0.06 * scale, 0.06 * scale);
        }

        velocity.setX(vx);
        velocity.setY(-descentSpeed);
        velocity.setZ(vz);

        Vector prevPos = position.clone();
        position.add(velocity);

        boolean hitFloor = false;
        if (world != null) {
            MathUtil.CollisionResult col = MathUtil.resolveCollision(world, position, velocity);
            if (col != null) {
                position.copy(col.position()).add(col.normal().clone().multiply(0.08 * scale));
                if (col.normal().getY() > 0.5) {
                    rappelFloorY = col.position().getY();
                    hitFloor = true;
                }
            }
            if (MathUtil.isInsideSurfaceBlock(world, position)) {
                position.copy(prevPos);
                hitFloor = true;
            }
        }

        // Smoothly orient torso: slightly nose-down while suspended from spinnerets, leveling flat before touchdown
        Vector fwd = forwardDirection().setY(0.0);
        if (rappelAimTarget != null) {
            Vector toAim = rappelAimTarget.clone().subtract(position).setY(0.0);
            if (toAim.lengthSquared() > 0.04) fwd = toAim;
        }
        if (fwd.lengthSquared() < 1e-6) fwd = MathUtil.forwardVector();
        fwd.normalize();

        Quaternionf desiredOrient = MathUtil.orientationFrom(MathUtil.upVector(), fwd, null);
        if (!nearGround) {
            desiredOrient.rotateX(MathUtil.toRadians(22f));
        }
        orientation.slerp(desiredOrient, nearGround ? 0.25f : 0.14f).normalize();
        preferredOrientation.set(orientation);

        for (int i = 0; i < legs.size(); i++) {
            legs.get(i).updateForRappel(i, rappelTicks, nearGround);
        }

        double postDist = position.getY() - rappelFloorY;
        if (hitFloor || postDist <= bodyH + 0.18 || rappelTicks >= RAPPEL_MAX_TICKS) {
            rappelling = false;
            silkAnchor = null;
            rappelAimTarget = null;
            rappelCooldownTicks = RAPPEL_COOLDOWN_TICKS;
            position.setY(Math.max(position.getY(), rappelFloorY + bodyH));
            velocity.zero();
            rotationalVelocity.zero();
            onGround = true;

            Quaternionf upright = MathUtil.orientationFrom(MathUtil.upVector(), fwd, null);
            orientation.set(upright);
            preferredOrientation.set(upright);
            for (Leg leg : legs) {
                leg.finishRappelTouchdown();
            }
            if (onRappelLand != null) onRappelLand.run();
        }
    }

    private void detectClimbTransitions(SpiderOptions options, SpiderOptions.Gait gait) {
        if (climbTransitionTicks > 0) {
            climbTransitionTicks--;
            if (climbTransitionTicks == 0) {
                climbTransitionNormal = null;
            }
        }
        if (!gait.grip || world == null) return;

        double scale = Math.max(0.2, options.bodyPlan.scale);
        Vector curUp = MathUtil.rotate(MathUtil.upVector(), preferredOrientation).normalize();
        Vector moveDir = velocity.clone().subtract(curUp.clone().multiply(velocity.dot(curUp)));
        if (moveDir.lengthSquared() < 1e-4) {
            if (!walking) return;
            moveDir = forwardDirection().subtract(curUp.clone().multiply(forwardDirection().dot(curUp)));
        }
        if (moveDir.lengthSquared() < 1e-6) return;
        moveDir.normalize();

        double bodyH = posture(gait).bodyHeight;
        double probeDist = 1.25 * scale;

        // Dual forward feelers (torso height + lower belly height) catch 1x1 pillars, vertical walls, and ceilings!
        RayTraceResult midHit = MathUtil.raycastGround(world, position, moveDir, probeDist);
        RayTraceResult lowHit = MathUtil.raycastGround(world, position.clone().subtract(curUp.clone().multiply(bodyH * 0.42)), moveDir, probeDist);

        RayTraceResult wallHit = null;
        if (midHit != null && lowHit != null) {
            wallHit = midHit.getHitPosition().distanceSquared(position) <= lowHit.getHitPosition().distanceSquared(position) ? midHit : lowHit;
        } else {
            wallHit = midHit != null ? midHit : lowHit;
        }

        if (wallHit != null && wallHit.getHitBlockFace() != null) {
            Vector wallNormal = wallHit.getHitBlockFace().getDirection();
            if (wallNormal.dot(curUp) < 0.65) {
                this.climbTransitionNormal = wallNormal.clone();
                this.climbTransitionTicks = 14;
                return;
            }
        }

        // Cresting the top of a 1x1 pillar or vertical wall: if climbing vertically and open air is ahead,
        // cast down past the lip to detect the flat top face and smoothly roll over onto it!
        if (Math.abs(curUp.getY()) < 0.55 && walking && midHit == null) {
            Vector lipProbeOrigin = position.clone()
                    .add(moveDir.clone().multiply(0.95 * scale))
                    .add(curUp.clone().multiply(0.20 * scale));
            Vector intoPillar = curUp.clone().multiply(-1.0);
            RayTraceResult topHit = MathUtil.raycastGround(world, lipProbeOrigin, intoPillar, bodyH * 1.9);
            if (topHit != null && topHit.getHitBlockFace() != null) {
                Vector topNormal = topHit.getHitBlockFace().getDirection();
                if (topNormal.dot(curUp) < 0.55) {
                    this.climbTransitionNormal = topNormal.clone();
                    this.climbTransitionTicks = 12;
                }
            } else {
                // Also check straight down for the flat top face of a narrow 1x1 pillar
                RayTraceResult downTop = MathUtil.raycastGround(world, lipProbeOrigin.clone().add(new Vector(0.0, 0.45 * scale, 0.0)), MathUtil.downVector(), 1.8 * scale);
                if (downTop != null && downTop.getHitBlockFace() == BlockFace.UP) {
                    this.climbTransitionNormal = MathUtil.upVector();
                    this.climbTransitionTicks = 12;
                }
            }
        }
    }

    private void resolveBodyCollisions(SpiderOptions options, SpiderOptions.Gait gait, Runnable onHitGround) {
        double scale = Math.max(0.2, options.bodyPlan.scale);
        Quaternionf scanOrient = gait.scanOrientation.resolve(this);
        Vector up = MathUtil.rotate(MathUtil.upVector(), scanOrient).normalize();
        Vector down = up.clone().multiply(-1.0);

        // 1. Full 3D velocity collision prevents clipping inside 1x1 pillars, walls, and ceilings
        if (velocity.lengthSquared() > 1e-8) {
            MathUtil.CollisionResult velCol = MathUtil.resolveCollision(world, position, velocity);
            if (velCol != null) {
                Vector n = velCol.normal();
                position.copy(velCol.position()).add(n.clone().multiply(0.04 * scale));
                double into = velocity.dot(n);
                if (into < 0.0) {
                    velocity.subtract(n.clone().multiply(into * (1.0 + gait.bounceFactor * 0.35)));
                }
                // Hitting a vertical wall/pillar while grip is enabled immediately initiates climb onto that face!
                if (gait.grip && walking && n.dot(up) < 0.65) {
                    this.climbTransitionNormal = n.clone();
                    this.climbTransitionTicks = 14;
                }
            }
        }

        // 2. Downward surface collision along local surface-down
        MathUtil.CollisionResult col = MathUtil.resolveCollision(world, position, down.clone().multiply(velocity.dot(down)));
        if (col != null) {
            onGround = true;
            if (col.offset().length() > (gait.gravityAcceleration * 2.0) * (1.0 - gait.airDragCoefficient)) {
                if (onHitGround != null) onHitGround.run();
            }
            position.copy(col.position());
            Vector n = col.normal();
            double intoSurface = velocity.dot(n);
            if (intoSurface < 0.0) {
                velocity.subtract(n.clone().multiply(intoSurface * (1.0 + gait.bounceFactor)));
            }
        } else {
            onGround = MathUtil.raycastGround(world, position, down, 0.08) != null;
        }

        // 3. Emergency un-embed if torso ever gets pinched inside a block corner
        if (MathUtil.isInsideSurfaceBlock(world, position)) {
            position.add(up.clone().multiply(0.18 * scale));
        }
    }

    private List<Integer> legsInUpdateOrder() {
        List<Integer> diag1 = new ArrayList<>();
        List<Integer> diag2 = new ArrayList<>();
        for (int i = 0; i < legs.size(); i++) {
            if (LegLookUp.isDiagonal1(i)) diag1.add(i);
            else diag2.add(i);
        }
        diag1.addAll(diag2);
        return diag1;
    }

    private List<Integer> legsInPolygonalOrder() {
        List<Integer> lefts = new ArrayList<>();
        List<Integer> rights = new ArrayList<>();
        for (int i = 0; i < legs.size(); i++) {
            if (LegLookUp.isLeftLeg(i)) lefts.add(i);
            else rights.add(i);
        }
        Collections.reverse(rights);
        lefts.addAll(rights);
        return lefts;
    }

    private void updatePreferredAngles(SpiderOptions options, SpiderOptions.Gait gait) {
        if (legs.size() < 2) return;
        Vector up = MathUtil.rotate(MathUtil.upVector(), gait.scanOrientation.resolve(this)).normalize();

        // Blend surface normals across ALL grounded legs (front, middle, AND rear!) + active wall/pillar climb transition
        if (gait.grip) {
            Vector blendedUp = up.clone().multiply(1.5);
            int legNormals = 0;
            for (Leg leg : legs) {
                if (leg.isDisabled()) continue;
                Leg.LegTarget gt = leg.groundTarget();
                if (gt != null && gt.grounded() && gt.normal().lengthSquared() > 0.25) {
                    blendedUp.add(gt.normal().clone().multiply(leg.isGrounded() ? 1.0 : 0.45));
                    legNormals++;
                }
            }
            if (climbTransitionNormal != null && climbTransitionTicks > 0) {
                // Strong wall/pillar transition guidance so the spider smoothly pitches onto 1x1 pillars & vertical walls
                blendedUp.add(climbTransitionNormal.clone().multiply(legNormals > 0 ? 2.6 : 4.0));
            }
            if (blendedUp.lengthSquared() > 1e-6) {
                up = MathUtil.lerpVector(up, blendedUp.normalize(), 0.28).normalize();
            }
        }

        // Check unilateral leg loss to avoid fighting toppling torque on disabled side
        int leftEnabled = 0;
        int rightEnabled = 0;
        for (int i = 0; i < legs.size(); i++) {
            if (!legs.get(i).isDisabled()) {
                if (LegLookUp.isLeftLeg(i)) leftEnabled++;
                else rightEnabled++;
            }
        }
        int unilateralSide = (leftEnabled == 0 && rightEnabled > 0) ? -1
                : (rightEnabled == 0 && leftEnabled > 0) ? 1 : 0;

        Vector frontLeft = targetOrRest(legs.get(0));
        Vector frontRight = targetOrRest(legs.get(1));
        Vector backLeft = targetOrRest(legs.get(legs.size() - 2));
        Vector backRight = targetOrRest(legs.get(legs.size() - 1));

        Vector forward = frontLeft.clone().subtract(backLeft).add(frontRight.clone().subtract(backRight)).multiply(0.5);

        Vector sideways = new Vector(0.0, 0.0, 0.0);
        int validPairs = 0;
        for (int i = 0; i + 1 < legs.size(); i += 2) {
            Leg left = legs.get(i);
            Leg right = legs.get(i + 1);
            if (left.isDisabled() || right.isDisabled()) continue;
            sideways.add(targetOrRest(right).clone().subtract(targetOrRest(left)));
            validPairs++;
        }

        Vector bodyFwd = forwardDirection();
        Vector headingFwd = bodyFwd.clone().subtract(up.clone().multiply(bodyFwd.dot(up)));
        Quaternionf heading = headingFwd.lengthSquared() < 1e-8
                ? MathUtil.orientationFrom(up, MathUtil.forwardVector(), null)
                : MathUtil.orientationFrom(up, headingFwd, null);

        Quaternionf invHeading = new Quaternionf(heading).invert();
        Vector fwdLocal = MathUtil.rotate(forward, invHeading);
        Vector sideLocal = MathUtil.rotate(sideways, invHeading);

        float targetPitch = MathUtil.clamp(MathUtil.pitchOf(fwdLocal), -0.65f, 0.65f);
        float targetRoll;
        if (unilateralSide != 0) {
            // Natural wounded list (~22 degrees toward disabled side) instead of oscillating against missing legs
            targetRoll = unilateralSide * MathUtil.toRadians(22f);
        } else if (validPairs > 0 && sideLocal.lengthSquared() > 1e-6) {
            targetRoll = MathUtil.clamp(MathUtil.pitchOf(sideLocal), -0.58f, 0.58f);
        } else {
            targetRoll = 0f;
        }

        preferredPitch = MathUtil.lerp(targetPitch, preferredPitch, gait.preferredRotationLerpFraction);
        preferredRoll = MathUtil.lerp(targetRoll, preferredRoll, gait.preferredRotationLerpFraction);
        preferredOrientation.set(heading).rotateX(preferredPitch).rotateZ(preferredRoll).normalize();
    }

    private static Vector targetOrRest(Leg leg) {
        Leg.LegTarget gt = leg.groundTarget();
        return gt != null ? gt.position() : leg.restPosition();
    }

    private Vector calcPreferredPosition(SpiderOptions.Gait gait) {
        Vector up = MathUtil.rotate(MathUtil.upVector(), preferredOrientation).normalize();
        double bodyHeight = posture(gait).bodyHeight;

        List<Vector> groundedTargets = new ArrayList<>();
        for (Leg leg : legs) {
            if (!leg.isDisabled() && leg.target().grounded()) {
                groundedTargets.add(leg.target().position());
            }
        }
        Vector feetSupport = groundedTargets.isEmpty() ? null : MathUtil.average(groundedTargets);

        Vector lookAhead = position.clone().add(velocity);
        double scanReach = bodyHeight + gait.maxBodyDistanceFromGround;
        RayTraceResult hit = MathUtil.raycastGround(world, lookAhead, up.clone().multiply(-1.0), scanReach);
        Vector scanSupport = hit != null ? hit.getHitPosition() : null;

        Vector support;
        if (feetSupport != null && scanSupport != null) {
            support = feetSupport.dot(up) >= scanSupport.dot(up) ? feetSupport : scanSupport;
        } else if (feetSupport != null) {
            support = feetSupport;
        } else if (scanSupport != null) {
            support = scanSupport;
        } else {
            return position.clone();
        }

        double heightOffset = support.clone().subtract(position).dot(up);
        Vector target = position.clone().add(up.clone().multiply(heightOffset + bodyHeight));
        return MathUtil.lerpVector(position, target, gait.bodyHeightCorrectionFactor);
    }

    private ContactInfo calcContact(SpiderOptions.Gait gait) {
        Vector up = MathUtil.rotate(MathUtil.upVector(), gait.scanOrientation.resolve(this)).normalize();
        if (legs.isEmpty()) return null;

        List<Vector> allFeet = new ArrayList<>(legs.size());
        for (Leg leg : legs) allFeet.add(leg.endEffector());
        Vector com = MathUtil.lerpVector(MathUtil.average(allFeet), position, 0.5).add(up.clone().multiply(0.01));

        List<Vector> polygon = new ArrayList<>();
        for (int idx : legsInPolygonalOrder()) {
            Leg leg = legs.get(idx);
            if (leg.isGrounded()) polygon.add(leg.endEffector().clone());
        }
        if (polygon.isEmpty()) return null;

        if (polygon.size() == 1) {
            Vector cop = polygon.get(0).clone();
            Vector axis = com.clone().subtract(cop);
            if (axis.lengthSquared() < 1e-12) axis = up.clone();
            else axis.normalize();
            return new ContactInfo(axis, cop, polygon, com, false);
        }

        Vector fwd = forwardDirection();
        fwd.subtract(up.clone().multiply(fwd.dot(up)));
        if (fwd.lengthSquared() < 1e-8) {
            fwd = Math.abs(up.getY()) < 0.9 ? MathUtil.upVector() : MathUtil.forwardVector();
            fwd.subtract(up.clone().multiply(fwd.dot(up)));
        }
        fwd.normalize();
        Vector right = up.clone().crossProduct(fwd);

        double avgUp = 0.0;
        for (Vector p : polygon) avgUp += p.dot(up);
        avgUp /= polygon.size();

        List<Vector2d> poly2D = new ArrayList<>(polygon.size());
        for (Vector p : polygon) {
            poly2D.add(new Vector2d(p.dot(right), p.dot(fwd)));
        }
        Vector2d com2D = new Vector2d(com.dot(right), com.dot(fwd));

        if (Polygon2D.pointInPolygon(com2D, poly2D)) {
            Vector cop = unproject(com2D, right, fwd, up, avgUp);
            return new ContactInfo(up.clone(), cop, polygon, com, true);
        }

        Vector2d nearest = Polygon2D.nearestPointInPolygon(com2D, poly2D);
        Vector cop = unproject(nearest, right, fwd, up, avgUp);
        Vector axis = com.clone().subtract(cop);
        if (axis.lengthSquared() < 1e-12) axis = up.clone();
        else axis.normalize();
        return new ContactInfo(axis, cop, polygon, com, false);
    }

    private static Vector unproject(Vector2d pt, Vector right, Vector fwd, Vector up, double avgUp) {
        return right.clone().multiply(pt.x)
                .add(fwd.clone().multiply(pt.y))
                .add(up.clone().multiply(avgUp));
    }
}
