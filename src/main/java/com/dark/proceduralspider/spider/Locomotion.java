package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Priority-arbitrated spider steering (Rider > Laser > Autonomous/Default + Repulsion push).
 * Handles wall/pillar climbing redirection when pushing into climbable surfaces, and yields cleanly during silk rappelling.
 */
public final class Locomotion {
    public static final int DEFAULT_PRIORITY = 0;
    public static final int LASER_PRIORITY = 10;
    public static final int RIDER_PRIORITY = 20;

    private Vector walkVelocity = null;
    private Vector faceDirection = null;
    private Vector pushVelocity = null;
    private int walkPriority = Integer.MIN_VALUE;
    private int facePriority = Integer.MIN_VALUE;

    public void walk(Vector velocity, int priority) {
        if (priority < walkPriority) return;
        this.walkPriority = priority;
        this.walkVelocity = velocity.clone();
    }

    public void face(Vector direction, int priority) {
        if (priority < facePriority || direction.lengthSquared() < 1e-10) return;
        this.facePriority = priority;
        this.faceDirection = direction.clone().normalize();
    }

    public void push(Vector velocity) {
        if (pushVelocity == null) pushVelocity = velocity.clone();
        else pushVelocity.add(velocity);
    }

    public void applyAndClear(SpiderBody spider, SpiderOptions options) {
        if (spider.isRappelling()) {
            clear();
            return;
        }

        SpiderOptions.Gait gait = options.activeGait();
        Vector targetVel = new Vector(0.0, 0.0, 0.0);
        if (walkVelocity != null) targetVel.add(walkVelocity);
        if (pushVelocity != null) targetVel.add(pushVelocity);

        walkAt(spider, targetVel, gait);
        Vector face = faceDirection != null ? faceDirection : MathUtil.rotate(MathUtil.forwardVector(), spider.preferredOrientation());
        rotateTowards(spider, face, gait);

        clear();
    }

    private void clear() {
        walkVelocity = null;
        faceDirection = null;
        pushVelocity = null;
        walkPriority = Integer.MIN_VALUE;
        facePriority = Integer.MIN_VALUE;
    }

    private static void walkAt(SpiderBody spider, Vector targetVelocity, SpiderOptions.Gait gait) {
        Vector up = MathUtil.rotate(MathUtil.upVector(), spider.preferredOrientation()).normalize();
        double desiredSpeed = targetVelocity.length();
        double alongUp = targetVelocity.dot(up);
        Vector tangent = targetVelocity.clone().subtract(up.clone().multiply(alongUp));

        // When grip is enabled and desired drive pushes into a vertical wall/pillar (e.g., laser behind wall or rider W),
        // redirect the blocked into-wall drive along the spider's surface-forward / upward climb direction!
        if (gait.grip && desiredSpeed > 1e-4 && alongUp < -1e-4 && Math.abs(up.getY()) < 0.78) {
            double missingSpeed = desiredSpeed - tangent.length();
            if (missingSpeed > 1e-4) {
                Vector climbDir = spider.forwardDirection().subtract(up.clone().multiply(spider.forwardDirection().dot(up)));
                if (climbDir.lengthSquared() < 1e-4 || climbDir.getY() < -0.25) {
                    climbDir = MathUtil.upVector().subtract(up.clone().multiply(MathUtil.upVector().dot(up)));
                }
                if (climbDir.lengthSquared() > 1e-6) {
                    tangent.add(climbDir.normalize().multiply(missingSpeed));
                    if (tangent.length() > desiredSpeed) {
                        tangent.normalize().multiply(desiredSpeed);
                    }
                }
            }
        }

        Vector target = tangent.clone().add(up.clone().multiply(spider.velocity().dot(up)));

        boolean uncomfortable = false;
        for (Leg leg : spider.legs()) {
            if (!leg.isDisabled() && leg.isUncomfortable() && !leg.isMoving()) {
                uncomfortable = true;
                break;
            }
        }

        if (uncomfortable) {
            double mult = Math.max(0.25, gait.uncomfortableSpeedMultiplier);
            Vector slowed = tangent.clone().multiply(mult).add(up.clone().multiply(spider.velocity().dot(up)));
            MathUtil.moveTowards(spider.velocity(), slowed, gait.moveAcceleration);
            spider.setWalking(tangent.lengthSquared() > 1e-8);
        } else {
            MathUtil.moveTowards(spider.velocity(), target, gait.moveAcceleration);
            Vector motion = spider.velocity().clone().subtract(up.clone().multiply(spider.velocity().dot(up)));
            spider.setWalking(motion.lengthSquared() > 1e-8 || tangent.lengthSquared() > 1e-8);
        }
    }

    private static void rotateTowards(SpiderBody spider, Vector targetVector, SpiderOptions.Gait gait) {
        if (targetVector.lengthSquared() < 1e-10) return;
        Quaternionf facing = new Quaternionf().rotationTo(new Vector3f(0f, 0f, 1f), targetVector.toVector3f().normalize());
        Vector3f relEuler = MathUtil.getYXZRelative(facing, spider.preferredOrientation());

        relEuler.x = MathUtil.clamp(relEuler.x, -gait.preferredPitchLeeway, gait.preferredPitchLeeway);
        relEuler.z = 0f;

        for (Leg leg : spider.legs()) {
            if (!leg.isDisabled() && leg.isUncomfortable() && !leg.isMoving()) {
                relEuler.y *= 0.25f;
                break;
            }
        }

        Quaternionf targetOrient = new Quaternionf(spider.preferredOrientation())
                .mul(new Quaternionf().rotationYXZ(relEuler.y, relEuler.x, relEuler.z));
        Quaternionf eased = new Quaternionf(spider.orientation()).slerp(targetOrient, 1.0f - gait.rotationLerp);

        Quaternionf delta = new Quaternionf(eased).mul(new Quaternionf(spider.orientation()).invert());
        AxisAngle4f aa = new AxisAngle4f().set(delta);
        Vector3f desiredOmega = aa.angle < 1e-8f
                ? new Vector3f()
                : new Vector3f(aa.x, aa.y, aa.z).mul(aa.angle);

        spider.setRotatingYaw(desiredOmega.lengthSquared() > 1e-6f);

        int grounded = 0;
        for (Leg leg : spider.legs()) {
            if (leg.isGrounded()) grounded++;
        }
        float frac = spider.legs().isEmpty() ? 0f : (float) grounded / spider.legs().size();
        float maxAcc = gait.rotateAcceleration * Math.max(frac, 0.25f);
        MathUtil.moveTowards(spider.rotationalVelocity(), desiredOmega, maxAcc);
        SpiderBody.clampAngularVelocity(spider.rotationalVelocity(), SpiderBody.MAX_ANGULAR_SPEED);
    }
}
