package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Individual procedurally animated leg with full 3D tangent-plane terrain scanning,
 * corner/wall feelers, 1x1 pillar & single-block inward-hugging fallback,
 * surface-normal parabolic step lift, smooth running target tracking, rappel tuck posture,
 * reach clamping, and 3D IK solving.
 */
public final class Leg {
    public record LegTarget(Vector position, Vector normal, boolean grounded, int candidateId) {
        public LegTarget(Vector position, boolean grounded, int candidateId) {
            this(position, MathUtil.upVector(), grounded, candidateId);
        }
    }

    private final SpiderBody spider;
    private final SpiderOptions.LegPlan legPlan;
    private final SpiderOptions options;
    private final SpiderLegIK ik;

    private MathUtil.Capsule triggerZone;
    private MathUtil.Capsule comfortZone;
    private Vector restPosition;
    private Vector lookAheadPosition;
    private MathUtil.LineSegment scanLine;
    private Vector scanUp = MathUtil.upVector();
    private Vector scanRight = MathUtil.rightVector();
    private Vector scanForward = MathUtil.forwardVector();

    private LegTarget groundTarget;
    private LegTarget target;
    private Vector activeStepTarget;
    private Vector surfaceNormal = MathUtil.upVector();
    private final Vector endEffector;
    private final Vector previousEndEffector;

    private boolean touchingGround = true;
    private boolean moving = false;
    private int timeSinceBeginMove = 0;
    private int timeSinceStopMove = 0;
    private Vector stepStart = new Vector(0.0, 0.0, 0.0);
    private double stepProgress = 0.0;

    private boolean disabled = false;
    private boolean primary = false;
    private boolean canMove = false;

    public Leg(SpiderBody spider, SpiderOptions.LegPlan legPlan, SpiderOptions options) {
        this.spider = spider;
        this.legPlan = legPlan;
        this.options = options;
        this.ik = new SpiderLegIK(legPlan);
        updateMemo();
        this.groundTarget = locateGroundTarget();
        this.target = groundTarget != null ? groundTarget : strandedTarget();
        this.activeStepTarget = target.position().clone();
        this.surfaceNormal = target.normal().clone();
        this.endEffector = target.position().clone();
        this.previousEndEffector = endEffector.clone();
        solveClampedIK();
    }

    public SpiderBody spider() { return spider; }
    public SpiderOptions.LegPlan legPlan() { return legPlan; }
    public SpiderOptions options() { return options; }
    public SpiderLegIK ik() { return ik; }

    public MathUtil.Capsule triggerZone() { return triggerZone; }
    public MathUtil.Capsule comfortZone() { return comfortZone; }
    public Vector restPosition() { return restPosition; }
    public MathUtil.LineSegment scanLine() { return scanLine; }
    public LegTarget groundTarget() { return groundTarget; }
    public LegTarget target() { return target; }
    public Vector surfaceNormal() { return surfaceNormal; }
    public Vector endEffector() { return endEffector; }
    public Vector previousEndEffector() { return previousEndEffector; }

    public boolean touchingGround() { return touchingGround; }
    public boolean isMoving() { return moving; }
    public int timeSinceBeginMove() { return timeSinceBeginMove; }
    public int timeSinceStopMove() { return timeSinceStopMove; }

    public boolean isDisabled() { return disabled; }
    public void setDisabled(boolean disabled) { this.disabled = disabled; }

    public boolean isPrimary() { return primary; }
    public void setPrimary(boolean primary) { this.primary = primary; }

    public boolean isOutsideTriggerZone() { return !triggerZone.contains(endEffector); }
    public boolean isUncomfortable() { return !comfortZone.contains(endEffector); }
    public boolean isGrounded() { return touchingGround && !moving && !disabled; }

    public void updateMemo() {
        SpiderOptions.Gait gait = options.activeGait();
        SpiderOptions.Posture posture = spider.posture(gait);
        Quaternionf scanOrient = gait.scanOrientation.resolve(spider);

        this.scanUp = MathUtil.rotate(MathUtil.upVector(), scanOrient).normalize();
        this.scanRight = MathUtil.rotate(MathUtil.rightVector(), scanOrient).normalize();
        this.scanForward = MathUtil.rotate(MathUtil.forwardVector(), scanOrient).normalize();

        Vector rest = legPlan.restPosition.clone().add(MathUtil.upVector().multiply(-posture.bodyHeight));
        this.restPosition = MathUtil.rotate(rest, scanOrient).add(spider.position());

        this.lookAheadPosition = computeLookAhead(restPosition, posture.triggerZoneRadius, gait);

        double upReach = posture.bodyHeight * 1.65;
        double downSpan = posture.bodyHeight * 2.85;
        Vector scanStartOffset = scanUp.clone().multiply(upReach);
        Vector scanAxis = scanUp.clone().multiply(-downSpan);
        Vector scanOrigin = lookAheadPosition.clone().add(scanStartOffset);

        // If the upper scan start sits inside a wall/ceiling block (common for middle legs at 90-degree corners),
        // pull the origin safely toward the torso hip so rays never start embedded inside solid geometry.
        if (MathUtil.isInsideSurfaceBlock(spider.world(), scanOrigin)) {
            Vector hip = ik.attachmentPosition(spider.position(), spider.orientation()).add(scanUp.clone().multiply(0.25 * options.bodyPlan.scale));
            Vector pulled = MathUtil.lerpVector(scanOrigin, hip, 0.55);
            if (!MathUtil.isInsideSurfaceBlock(spider.world(), pulled)) {
                scanOrigin = pulled;
            } else {
                scanOrigin = spider.position().clone().add(scanUp.clone().multiply(0.22 * options.bodyPlan.scale));
            }
        }

        this.scanLine = MathUtil.LineSegment.fromOffset(scanOrigin, scanAxis);

        Vector zoneStart = restPosition.clone().add(scanStartOffset);
        Vector zoneEnd = zoneStart.clone().add(scanAxis);
        this.triggerZone = new MathUtil.Capsule(zoneStart, zoneEnd, posture.triggerZoneRadius);
        this.comfortZone = new MathUtil.Capsule(zoneStart, zoneEnd, gait.comfortZoneRadius);
    }

    /**
     * Advances foot trajectory & solves 3D IK; returns true if the foot planted on ground this tick.
     */
    public boolean update(int legIndex) {
        boolean didStep = updateMovement(legIndex);
        solveClampedIK();
        return didStep;
    }

    /**
     * Smooth suspended arachnid leg pose while rappelling down a silk thread.
     * High in air: legs tuck cleanly around the body with subtle organic twitch.
     * Near floor: legs reach downward ready for touchdown.
     */
    public void updateForRappel(int legIndex, int rappelTicks, boolean nearGround) {
        previousEndEffector.copy(endEffector);
        moving = false;
        touchingGround = false;
        timeSinceBeginMove++;
        timeSinceStopMove++;

        double scale = Math.max(0.2, options.bodyPlan.scale);
        Vector localRest = legPlan.restPosition.clone();
        double lateralShrink = nearGround ? 0.85 : 0.62;
        double forwardShrink = nearGround ? 0.90 : 0.72;
        double verticalOffset = nearGround ? -1.05 * scale : -0.45 * scale;
        double sway = Math.sin(rappelTicks * 0.22 + legIndex * 1.15) * (0.07 * scale);

        Vector desiredLocal = new Vector(
                localRest.getX() * lateralShrink,
                verticalOffset + sway,
                localRest.getZ() * forwardShrink
        );
        Vector desiredWorld = MathUtil.rotate(desiredLocal, spider.orientation()).add(spider.position());

        if (disabled) {
            desiredWorld.add(MathUtil.rotate(MathUtil.upVector(), spider.orientation()).multiply(0.35 * scale));
        }

        endEffector.copy(MathUtil.lerpVector(endEffector, desiredWorld, nearGround ? 0.34 : 0.22));
        target = new LegTarget(desiredWorld, MathUtil.upVector(), false, -1);
        groundTarget = null;
        solveClampedIK();
    }

    /**
     * Snaps foot cleanly onto ground right after finishing a silk rappel landing.
     */
    public void finishRappelTouchdown() {
        updateMemo();
        LegTarget gt = locateGroundTarget();
        groundTarget = gt;
        if (gt != null && !disabled) {
            target = gt;
            activeStepTarget = gt.position().clone();
            surfaceNormal = gt.normal().clone();
            endEffector.copy(gt.position());
            touchingGround = true;
            moving = false;
        }
        solveClampedIK();
    }

    private void solveClampedIK() {
        Vector hip = ik.attachmentPosition(spider.position(), spider.orientation());
        double maxReach = Math.max(0.25, ik.totalLength() * 0.97);
        Vector delta = endEffector.clone().subtract(hip);
        double distSq = delta.lengthSquared();
        Vector solvePos = endEffector;
        if (distSq > maxReach * maxReach) {
            solvePos = hip.clone().add(delta.multiply(maxReach / Math.sqrt(distSq)));
        }
        ik.solve(spider.position(), spider.orientation(), solvePos);
    }

    private boolean updateMovement(int legIndex) {
        previousEndEffector.copy(endEffector);
        timeSinceBeginMove++;
        timeSinceStopMove++;

        double scale = Math.max(0.2, options.bodyPlan.scale);
        LegTarget prevTarget = target;
        LegTarget ground = locateGroundTarget();
        this.groundTarget = ground;

        if (disabled) {
            target = disabledTarget(ground == null ? null : ground.position());
        } else {
            if (ground != null) {
                target = ground;
                if (ground.normal().lengthSquared() > 0.25) {
                    surfaceNormal = ground.normal().clone().normalize();
                }
            }
            if (!target.grounded() || !isWithinReachableComfort(target.position())) {
                target = strandedTarget();
            }
        }

        // Critical running stability fix:
        // Never reset stepProgress every tick while running just because lookAhead shifted slightly.
        // Only soft-reset if ground state flipped or the target jumped far onto a new ledge.
        if (moving) {
            boolean groundFlipped = prevTarget.grounded() != target.grounded();
            double jumpSq = activeStepTarget.distanceSquared(target.position());
            double resetDist = 0.72 * scale;
            if (groundFlipped || jumpSq > resetDist * resetDist) {
                activeStepTarget = target.position().clone();
                softResetStep();
            } else {
                // Smoothly steer active step target without stalling progress
                activeStepTarget = MathUtil.lerpVector(activeStepTarget, target.position(), 0.45);
            }
        } else {
            activeStepTarget = target.position().clone();
        }

        // Full 3D parent motion inheritance (works on floors, vertical walls, pillars, and ceilings)
        if (!isGrounded()) {
            applyBodyMotion(endEffector);
            if (moving) applyBodyMotion(stepStart);
        }

        boolean didStep = false;
        if (moving) {
            didStep = updateMove();
        } else {
            canMove = canMoveLeg(legIndex);
            if (canMove) {
                beginMove();
            }
        }

        // Resolve foot collision along local surface-down vector
        Vector down = scanUp.clone().multiply(-1.0);
        MathUtil.CollisionResult col = MathUtil.resolveCollision(spider.world(), endEffector, down);
        if (col != null) {
            boolean further = col.position().distanceSquared(activeStepTarget) > endEffector.distanceSquared(activeStepTarget);
            if (!further && !disabled) {
                if (!touchingGround) didStep = true;
                touchingGround = true;
                endEffector.copy(col.position());
                if (col.normal().lengthSquared() > 0.25) {
                    surfaceNormal = col.normal().clone().normalize();
                }
            }
        }
        return didStep;
    }

    private boolean isWithinReachableComfort(Vector pos) {
        if (comfortZone.contains(pos)) return true;
        // Allow inward-hugging footholds (e.g. 1x1 pillars or single 1x1 blocks) within leg reach
        Vector hip = ik.attachmentPosition(spider.position(), spider.orientation());
        double maxReach = ik.totalLength() * 0.96;
        return pos.distanceSquared(hip) <= maxReach * maxReach
                && comfortZone.line().distanceSquared(pos) <= Math.pow(comfortZone.radius() * 1.32, 2);
    }

    private boolean canMoveLeg(int index) {
        if (disabled) return false;
        SpiderOptions.Gait gait = options.activeGait();
        if (gait.mode == SpiderOptions.GaitMode.GALLOP && spider.isWalking()) {
            return canMoveGallop(index, gait);
        }
        return canMoveWalk(index, gait);
    }

    private boolean canMoveWalk(int index, SpiderOptions.Gait gait) {
        if (!target.grounded()) return true;
        this.primary = true;

        List<Leg> legs = spider.legs();
        // Emergency unstick: if leg is critically overstretched beyond comfort zone, allow stepping
        boolean criticalStretch = isUncomfortable();
        if (!criticalStretch) {
            for (int adjIdx : LegLookUp.adjacent(index)) {
                if (adjIdx < 0 || adjIdx >= legs.size()) continue;
                Leg adj = legs.get(adjIdx);
                if (!adj.isGrounded() && !adj.isDisabled() && adj.target().grounded()) return false;
                if (adj.target().grounded() && adj.timeSinceStopMove() < gait.crossPairCooldown) return false;
            }
            for (int diagIdx : LegLookUp.diagonal(index)) {
                if (diagIdx < 0 || diagIdx >= legs.size()) continue;
                Leg diag = legs.get(diagIdx);
                if (diag.target().grounded() && diag.timeSinceBeginMove() < gait.samePairCooldown) return false;
            }
        }

        boolean wantsToMove = isOutsideTriggerZone() || !touchingGround || criticalStretch;
        boolean alreadyThere = endEffector.distanceSquared(target.position()) < 0.01;
        boolean supported = spider.onGround() || hasAnyGroundedLeg(legs);
        return wantsToMove && !alreadyThere && supported;
    }

    private boolean canMoveGallop(int index, SpiderOptions.Gait gait) {
        if (!target.grounded()) return true;
        List<Leg> legs = spider.legs();
        if (!spider.onGround() && !hasAnyGroundedLeg(legs)) return false;

        int horizIdx = LegLookUp.horizontal(index);
        Leg pair = (horizIdx >= 0 && horizIdx < legs.size()) ? legs.get(horizIdx) : null;
        this.primary = LegLookUp.isDiagonal1(index) || pair == null || pair.isDisabled() || !pair.target().grounded();

        if (isUncomfortable()) {
            return true;
        }

        if (primary) {
            int frontIdx = LegLookUp.diagonalFront(index);
            if (frontIdx >= 0 && frontIdx < legs.size()) {
                Leg front = legs.get(frontIdx);
                if (front.target().grounded() && !front.isDisabled() && front.timeSinceBeginMove() < gait.crossPairCooldown) {
                    return false;
                }
            }
            return isOutsideTriggerZone() || !touchingGround;
        } else {
            boolean cooldown = pair.target().grounded() && pair.timeSinceBeginMove() < gait.samePairCooldown;
            return (pair.isMoving() && !cooldown) || isOutsideTriggerZone();
        }
    }

    private static boolean hasAnyGroundedLeg(List<Leg> legs) {
        for (Leg l : legs) {
            if (l.isGrounded()) return true;
        }
        return false;
    }

    private void applyBodyMotion(Vector point) {
        point.add(spider.velocity());
        MathUtil.rotateAroundOrigin(point, spider.rotationalVelocity(), spider.position());
    }

    private void beginMove() {
        moving = true;
        timeSinceBeginMove = 0;
        stepStart = endEffector.clone();
        activeStepTarget = target.position().clone();
        stepProgress = 0.0;
        touchingGround = false;
    }

    private boolean completeMove() {
        moving = false;
        timeSinceStopMove = 0;
        endEffector.copy(activeStepTarget);
        touchingGround = checkTouchingGround();
        return touchingGround;
    }

    private boolean updateMove() {
        SpiderOptions.Gait gait = options.activeGait();
        // Use true 3D distance blended with surface-tangent distance so vertical wall steps animate smoothly!
        double planar = MathUtil.planarDistance(stepStart, activeStepTarget, scanUp);
        double dist3D = stepStart.distance(activeStepTarget);
        double dist = Math.max(0.08 * options.bodyPlan.scale, Math.max(planar, dist3D * 0.85));
        stepProgress = MathUtil.moveTowards(stepProgress, 1.0, gait.legMoveSpeed / dist);

        double lift = gait.legLiftHeight * (4.0 * stepProgress * (1.0 - stepProgress));
        Vector sampled = MathUtil.lerpVector(stepStart, activeStepTarget, stepProgress);
        // Lift along local surface-up (normal off walls/ceilings, +Y on floors!)
        sampled.add(scanUp.clone().multiply(lift));
        endEffector.copy(sampled);

        if (stepProgress >= 1.0) {
            return completeMove();
        }
        return false;
    }

    private void softResetStep() {
        stepStart = endEffector.clone();
        stepProgress = 0.0;
    }

    private boolean checkTouchingGround() {
        Vector down = scanUp.clone().multiply(-1.0);
        if (MathUtil.raycastGround(spider.world(), endEffector.clone().add(scanUp.clone().multiply(0.04)), down, 0.10) != null) {
            return true;
        }
        // Also check along foot's recorded surface normal (e.g. hugging side of a 1x1 pillar!)
        Vector footDown = surfaceNormal.clone().multiply(-1.0);
        return MathUtil.raycastGround(spider.world(), endEffector.clone().add(surfaceNormal.clone().multiply(0.04)), footDown, 0.12) != null;
    }

    private Vector computeLookAhead(Vector restPos, double triggerRadius, SpiderOptions.Gait gait) {
        if (!spider.isWalking()) return restPos.clone();
        Vector dir = spider.velocity().isZero() ? spider.forwardDirection() : spider.velocity().clone().normalize();
        Vector la = dir.multiply(triggerRadius * gait.legLookAheadFraction).add(restPos);
        MathUtil.rotateAroundOrigin(la, spider.rotationalVelocity(), spider.position());
        return la;
    }

    public LegTarget locateGroundTarget() {
        World world = spider.world();
        SpiderOptions.Gait gait = options.activeGait();
        double scale = Math.max(0.2, options.bodyPlan.scale);
        Vector startPos = scanLine.point1();
        Vector scanVec = scanLine.vector();
        double scanLen = scanVec.length();

        LegTarget main = castGround(world, startPos, scanVec, scanLen, 1);
        if (!gait.legScanAlternativeGround) return main;

        if (main != null) {
            double heightDelta = main.position().clone().subtract(lookAheadPosition).dot(scanUp);
            if (heightDelta >= -0.32 * scale && heightDelta <= 1.35 * scale && isReachableFromHip(main.position())) {
                return main;
            }
        }

        // Phase A: True 3D tangent-plane 3x3 scan grid along (scanRight, scanForward)
        // Works identically on flat floors, 90-degree vertical walls, slopes, and upside-down ceilings!
        double gridStep = 0.56 * scale;
        Vector rOff = scanRight.clone().multiply(gridStep);
        Vector fOff = scanForward.clone().multiply(gridStep);

        LegTarget[] candidates = new LegTarget[15];
        candidates[0] = main;
        candidates[1] = castGround(world, startPos.clone().subtract(rOff).subtract(fOff), scanVec, scanLen, 2);
        candidates[2] = castGround(world, startPos.clone().subtract(rOff), scanVec, scanLen, 3);
        candidates[3] = castGround(world, startPos.clone().subtract(rOff).add(fOff), scanVec, scanLen, 4);
        candidates[4] = castGround(world, startPos.clone().subtract(fOff), scanVec, scanLen, 5);
        candidates[5] = castGround(world, startPos.clone().add(fOff), scanVec, scanLen, 6);
        candidates[6] = castGround(world, startPos.clone().add(rOff).subtract(fOff), scanVec, scanLen, 7);
        candidates[7] = castGround(world, startPos.clone().add(rOff), scanVec, scanLen, 8);
        candidates[8] = castGround(world, startPos.clone().add(rOff).add(fOff), scanVec, scanLen, 9);

        // Phase B: Corner & Wall-Transition angled feeler rays (fixes middle legs on concave/convex wall bends!)
        Vector hipSafe = ik.attachmentPosition(spider.position(), spider.orientation()).add(scanUp.clone().multiply(0.18 * scale));
        if (MathUtil.isInsideSurfaceBlock(world, hipSafe)) {
            hipSafe = spider.position().clone();
        }
        Vector toLookAhead = lookAheadPosition.clone().subtract(hipSafe);
        double maxFeeler = Math.max(1.2 * scale, ik.totalLength() * 0.94);

        // Forward-and-outward concave wall feeler
        Vector wallFeelerDir = toLookAhead.clone().add(scanUp.clone().multiply(0.45 * scale)).add(scanForward.clone().multiply(0.55 * scale));
        candidates[9] = castGround(world, hipSafe, wallFeelerDir, maxFeeler, 10);

        // Outward-and-downward direct hip-to-foot feeler (prevents starting inside blocks at wall junctions)
        Vector directFeelerDir = toLookAhead.clone().subtract(scanUp.clone().multiply(0.35 * scale));
        candidates[10] = castGround(world, hipSafe, directFeelerDir, maxFeeler, 11);

        // Phase C: Narrow 1x1 Pillar & Single 1x1 Block inward-hugging fallback rays!
        // Pulls scan line progressively closer to the spider's centerline, plus casts inward-grasping rays
        // from the outer foot zone straight into the block/pillar core (just below surface level) so all 8 legs
        // cleanly wrap around 1x1 vertical pillars AND perch stably on top of isolated single 1x1 blocks.
        double bodyH = spider.posture(gait).bodyHeight;
        Vector spinePoint = spider.position().clone()
                .add(scanForward.clone().multiply(legPlan.attachmentPosition.getZ() * 0.45));
        Vector spineScanTop = spinePoint.clone().add(scanUp.clone().multiply(bodyH * 1.35));
        Vector inner1 = MathUtil.lerpVector(startPos, spineScanTop, 0.48);
        Vector inner2 = MathUtil.lerpVector(startPos, spineScanTop, 0.84);
        candidates[11] = castGround(world, inner1, scanVec, scanLen, 12);
        candidates[12] = castGround(world, inner2, scanVec, scanLen, 13);

        // Inward-grasping ray aimed straight into the center of the block/pillar underneath the spider
        Vector pillarCore = spinePoint.clone().subtract(scanUp.clone().multiply(bodyH * 1.18));
        Vector graspStart = lookAheadPosition.clone().add(scanUp.clone().multiply(0.32 * scale));
        if (!MathUtil.isInsideSurfaceBlock(world, graspStart)) {
            Vector inwardDir = pillarCore.clone().subtract(graspStart);
            double inwardLen = inwardDir.length();
            if (inwardLen > 0.15) {
                candidates[13] = castGround(world, graspStart, inwardDir, inwardLen + 0.35 * scale, 14);
            }
        }

        // Convex ledge / pillar side-hug feeler (casts inward from below lookAhead to grip vertical pillar flanks)
        Vector underStart = lookAheadPosition.clone().subtract(scanUp.clone().multiply(0.45 * scale));
        if (!MathUtil.isInsideSurfaceBlock(world, underStart)) {
            Vector underDir = pillarCore.clone().subtract(underStart);
            double underLen = underDir.length();
            if (underLen > 0.15) {
                candidates[14] = castGround(world, underStart, underDir, underLen + 0.35 * scale, 15);
            }
        }

        Vector preferred = lookAheadPosition.clone();
        // Check for step-up / wall directly ahead in the spider's local forward direction
        RayTraceResult frontHit = MathUtil.raycastGround(world, lookAheadPosition.clone().add(scanUp.clone().multiply(0.25 * scale)), scanForward, 1.05 * scale);
        if (frontHit != null) {
            preferred.add(scanUp.clone().multiply(gait.legScanHeightBias));
        }

        LegTarget best = null;
        double bestScore = Double.MAX_VALUE;
        for (LegTarget c : candidates) {
            if (c == null) continue;
            if (!isReachableFromHip(c.position())) continue;
            if (!isWithinReachableComfort(c.position())) continue;
            double d2 = c.position().distanceSquared(preferred);
            // Slightly prefer outer natural stance over inward-hugging fallback when outer ground exists
            if (c.candidateId() >= 12) {
                d2 += 0.38 * scale * scale;
            }
            if (d2 < bestScore) {
                bestScore = d2;
                best = c;
            }
        }
        return best;
    }

    private boolean isReachableFromHip(Vector point) {
        Vector hip = ik.attachmentPosition(spider.position(), spider.orientation());
        double maxReach = ik.totalLength() * 0.98;
        return point.distanceSquared(hip) <= maxReach * maxReach;
    }

    private LegTarget castGround(World world, Vector start, Vector scanVec, double scanLen, int id) {
        if (MathUtil.isInsideSurfaceBlock(world, start)) return null;
        RayTraceResult hit = MathUtil.raycastGround(world, start, scanVec, scanLen);
        if (hit == null) return null;
        BlockFace face = hit.getHitBlockFace();
        Vector normal = face != null ? face.getDirection() : scanUp.clone();
        return new LegTarget(hit.getHitPosition(), normal, true, id);
    }

    private LegTarget strandedTarget() {
        return new LegTarget(lookAheadPosition.clone(), scanUp.clone(), false, -1);
    }

    private LegTarget disabledTarget(Vector groundPos) {
        SpiderOptions.Posture posture = spider.posture(options.activeGait());
        Vector up = MathUtil.rotate(MathUtil.upVector(), spider.orientation());
        Vector pos = lookAheadPosition.clone().add(up.clone().multiply(posture.bodyHeight * 0.55));
        if (groundPos != null) {
            double alongUp = pos.clone().subtract(groundPos).dot(scanUp);
            double minClearance = posture.bodyHeight * 0.14;
            if (alongUp < minClearance) {
                pos.add(scanUp.clone().multiply(minClearance - alongUp));
            }
        }
        return new LegTarget(pos, scanUp.clone(), false, -1);
    }
}
