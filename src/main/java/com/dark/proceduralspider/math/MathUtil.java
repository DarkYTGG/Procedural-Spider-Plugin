package com.dark.proceduralspider.math;

import io.papermc.paper.math.Position;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;

/**
 * 3D spatial math utilities for procedural spider kinematics, orientation frames, capsules,
 * line segments, and unified all-block world raycasts.
 *
 * Coordinate convention (matches Minecraft + JOML):
 * - +X = right/east (right = up × forward in body frame)
 * - +Y = up
 * - +Z = forward (chain axis for leg segments & torso forward)
 */
public final class MathUtil {
    private MathUtil() {
    }

    public static Vector upVector() { return new Vector(0.0, 1.0, 0.0); }
    public static Vector downVector() { return new Vector(0.0, -1.0, 0.0); }
    public static Vector forwardVector() { return new Vector(0.0, 0.0, 1.0); }
    public static Vector rightVector() { return new Vector(1.0, 0.0, 0.0); }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double lerp(double a, double b, double t) {
        return a * (1.0 - t) + b * t;
    }

    public static float lerp(float a, float b, float t) {
        return a * (1.0f - t) + b * t;
    }

    public static int lerpSafely(int a, int b, float t) {
        if (a == b) return a;
        int res = (int) lerp((float) a, (float) b, t);
        if (res == a && t != 0f) {
            return a < b ? a + 1 : a - 1;
        }
        return res;
    }

    public static double moveTowards(double current, double target, double maxDelta) {
        double diff = target - current;
        if (Math.abs(diff) <= maxDelta) return target;
        return current + maxDelta * Math.signum(diff);
    }

    public static float moveTowards(float current, float target, float maxDelta) {
        float diff = target - current;
        if (Math.abs(diff) <= maxDelta) return target;
        return current + maxDelta * Math.signum(diff);
    }

    public static Vector moveTowards(Vector current, Vector target, double maxDelta) {
        Vector diff = target.clone().subtract(current);
        double dist = diff.length();
        if (dist <= maxDelta || dist < 1e-12) {
            current.copy(target);
        } else {
            current.add(diff.multiply(maxDelta / dist));
        }
        return current;
    }

    public static Vector3f moveTowards(Vector3f current, Vector3f target, float maxDelta) {
        Vector3f diff = new Vector3f(target).sub(current);
        float dist = diff.length();
        if (dist <= maxDelta || dist < 1e-9f) {
            current.set(target);
        } else {
            current.add(diff.mul(maxDelta / dist));
        }
        return current;
    }

    public static Vector lerpVector(Vector a, Vector b, double t) {
        return new Vector(
                a.getX() + (b.getX() - a.getX()) * t,
                a.getY() + (b.getY() - a.getY()) * t,
                a.getZ() + (b.getZ() - a.getZ()) * t
        );
    }

    public static float eased(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    public static float toRadians(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    public static float yawRadians(Location loc) {
        return -toRadians(loc.getYaw());
    }

    public static Vector rotate(Vector v, Quaternionf q) {
        Vector3f f = new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ()).rotate(q);
        return new Vector(f.x, f.y, f.z);
    }

    public static void rotateAroundY(Vector point, double angleRad, Vector origin) {
        point.subtract(origin).rotateAroundY(angleRad).add(origin);
    }

    /**
     * Rotates a world-space point around origin by a world-space angular velocity vector (axis * angle).
     */
    public static void rotateAroundOrigin(Vector point, Vector3f angularVelocity, Vector origin) {
        float angle = angularVelocity.length();
        if (angle < 1e-7f) return;
        Quaternionf q = new Quaternionf().rotateAxis(
                angle,
                angularVelocity.x / angle,
                angularVelocity.y / angle,
                angularVelocity.z / angle
        );
        Vector rel = point.clone().subtract(origin);
        Vector rotated = rotate(rel, q);
        point.copy(origin).add(rotated);
    }

    public static float pitchOf(Vector v) {
        return (float) -Math.atan2(v.getY(), Math.sqrt(v.getX() * v.getX() + v.getZ() * v.getZ()));
    }

    public static double horizontalDistance(Vector a, Vector b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Distance between two points projected onto the plane orthogonal to the given unit normal.
     * Works accurately on floors, vertical walls, pillars, and ceilings alike.
     */
    public static double planarDistance(Vector a, Vector b, Vector unitNormal) {
        Vector diff = b.clone().subtract(a);
        double along = diff.dot(unitNormal);
        diff.subtract(unitNormal.clone().multiply(along));
        return diff.length();
    }

    public static double horizontalLength(Vector v) {
        return Math.sqrt(v.getX() * v.getX() + v.getZ() * v.getZ());
    }

    public static Vector scaleTangential(Vector v, Vector axis, double factor) {
        if (axis.lengthSquared() < 1e-12) return v;
        Vector unit = axis.clone().normalize();
        double along = v.dot(unit);
        v.subtract(unit.clone().multiply(along));
        v.multiply(factor);
        v.add(unit.multiply(along));
        return v;
    }

    public static Vector average(Collection<Vector> vectors) {
        if (vectors == null || vectors.isEmpty()) return new Vector(0.0, 0.0, 0.0);
        Vector sum = new Vector(0.0, 0.0, 0.0);
        for (Vector v : vectors) {
            sum.add(v);
        }
        return sum.multiply(1.0 / vectors.size());
    }

    public static Quaternionf horizontal(Quaternionf q) {
        Vector3f forward = new Vector3f(0f, 0f, 1f).rotate(q);
        forward.y = 0f;
        if (forward.lengthSquared() < 1e-10f) {
            return new Quaternionf().rotationYXZ(q.getEulerAnglesYXZ(new Vector3f()).y, 0f, 0f);
        }
        forward.normalize();
        return new Quaternionf().rotationTo(new Vector3f(0f, 0f, 1f), forward);
    }

    public static Vector3f getYXZRelative(Quaternionf target, Quaternionf pivot) {
        Quaternionf relative = new Quaternionf(pivot).difference(target);
        return relative.getEulerAnglesYXZ(new Vector3f());
    }

    /**
     * Constructs a normalized body orientation quaternion from surface-up and desired forward direction.
     * Basis columns: right = up × forward, up, forward (+Z).
     */
    public static Quaternionf orientationFrom(Vector up, Vector forward, Vector fallback) {
        Vector u = up.clone().normalize();
        Vector f = forward.clone().subtract(u.clone().multiply(forward.dot(u)));
        if (f.lengthSquared() < 1e-8) {
            f.copy(referenceAxis(u, fallback));
        }
        f.normalize();
        Vector right = u.clone().crossProduct(f);
        Matrix3f basis = new Matrix3f().set(right.toVector3f(), u.toVector3f(), f.toVector3f());
        return new Quaternionf().setFromNormalized(basis);
    }

    private static Vector referenceAxis(Vector up, Vector preferred) {
        if (preferred != null) {
            Vector projected = preferred.clone().subtract(up.clone().multiply(preferred.dot(up)));
            if (projected.lengthSquared() >= 1e-8) return projected.normalize();
        }
        Vector basis = Math.abs(up.getY()) < 0.9 ? upVector() : forwardVector();
        return basis.subtract(up.clone().multiply(basis.dot(up))).normalize();
    }

    public static Quaternionf snapRotationAbout(Quaternionf orientation, Vector up, float incrementRadians) {
        Vector axis = up.clone().normalize();
        Vector reference = referenceAxis(axis, null);
        Vector forward = rotate(forwardVector(), orientation);
        Vector planarForward = forward.subtract(axis.clone().multiply(forward.dot(axis)));
        if (planarForward.lengthSquared() < 1e-8) return new Quaternionf(orientation);

        planarForward.normalize();
        double angle = Math.atan2(axis.dot(reference.clone().crossProduct(planarForward)), reference.dot(planarForward));
        double snapped = Math.round(angle / incrementRadians) * incrementRadians;
        return orientationFrom(axis, reference.rotateAroundAxis(axis, snapped), null);
    }

    public static Quaternionf aimOrientation(Vector direction) {
        if (direction.lengthSquared() < 1e-9) return new Quaternionf();
        Vector d = direction.clone().normalize();
        double yaw = Math.atan2(d.getX(), d.getZ());
        double pitch = -Math.asin(clamp(d.getY(), -1.0, 1.0));
        return new Quaternionf().rotationYXZ((float) yaw, (float) pitch, 0f);
    }

    public static boolean lookingAtPoint(Vector eye, Vector direction, Vector point, double tolerance) {
        double dist = eye.distance(point);
        Vector projected = eye.clone().add(direction.clone().multiply(dist));
        return projected.distanceSquared(point) < tolerance * tolerance;
    }

    public static Transformation centredTransform(float xSize, float ySize, float zSize) {
        return new Transformation(
                new Vector3f(-xSize * 0.5f, -ySize * 0.5f, -zSize * 0.5f),
                new AxisAngle4f(0f, 0f, 0f, 1f),
                new Vector3f(xSize, ySize, zSize),
                new AxisAngle4f(0f, 0f, 0f, 1f)
        );
    }

    public static Transformation cloneTransformation(Transformation t) {
        return new Transformation(
                new Vector3f(t.getTranslation()),
                new Quaternionf(t.getLeftRotation()),
                new Vector3f(t.getScale()),
                new Quaternionf(t.getRightRotation())
        );
    }

    public static Transformation lerpTransformation(Transformation start, Transformation end, float alpha) {
        return new Transformation(
                new Vector3f(start.getTranslation()).lerp(end.getTranslation(), alpha),
                new Quaternionf(start.getLeftRotation()).slerp(end.getLeftRotation(), alpha),
                new Vector3f(start.getScale()).lerp(end.getScale(), alpha),
                new Quaternionf(start.getRightRotation()).slerp(end.getRightRotation(), alpha)
        );
    }

    public static boolean isFinite(Vector v) {
        return v != null && Double.isFinite(v.getX()) && Double.isFinite(v.getY()) && Double.isFinite(v.getZ());
    }

    /**
     * Unified surface predicate shared by BOTH legs and spider body.
     * Uses ClipContext.Block.OUTLINE (ignorePassableBlocks = false) filtered by this predicate so
     * hollow/complex blocks like COMPOSTER, CAULDRON, HOPPER, SLABS, STAIRS, FENCES, WALLS, CARPETS,
     * CHESTS, BEDS, TRAPDOORS, SNOW, SCAFFOLDING, LADDERS, and VINES are stepped on consistently
     * without legs falling into hollow rims, while ignoring air, liquids, flowers, tall grass, torches, and cobwebs.
     */
    public static boolean isSpiderSurfaceBlock(Block block) {
        if (block == null || block.isEmpty() || block.isLiquid()) return false;
        Material mat = block.getType();
        if (mat == Material.AIR || mat == Material.CAVE_AIR || mat == Material.VOID_AIR
                || mat == Material.LIGHT || mat == Material.STRUCTURE_VOID) {
            return false;
        }
        if (!block.isPassable()) {
            return true;
        }
        // Climbable & physical thin surfaces that are marked passable in vanilla
        return mat == Material.SCAFFOLDING
                || mat == Material.SNOW
                || mat == Material.MOSS_CARPET
                || mat == Material.PALE_MOSS_CARPET
                || Tag.CLIMBABLE.isTagged(mat)
                || Tag.WOOL_CARPETS.isTagged(mat);
    }

    public static boolean isInsideSurfaceBlock(World world, Vector pos) {
        if (world == null || !isFinite(pos)) return false;
        int bx = pos.getBlockX();
        int bz = pos.getBlockZ();
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return false;
        Block block = world.getBlockAt(bx, pos.getBlockY(), bz);
        if (!isSpiderSurfaceBlock(block)) return false;
        return block.getBoundingBox().contains(pos);
    }

    /**
     * Unified outline-shape raycast honoring all physical/walkable blocks (including Composter, Cauldron, Hopper, Snow, Ladders, etc.).
     */
    public static RayTraceResult raycastGround(World world, Vector position, Vector direction, double maxDistance) {
        if (world == null || !isFinite(position) || !isFinite(direction)) return null;
        if (direction.lengthSquared() < 1e-12 || maxDistance <= 1e-6) return null;
        int cx = position.getBlockX() >> 4;
        int cz = position.getBlockZ() >> 4;
        if (!world.isChunkLoaded(cx, cz)) return null;
        return world.rayTraceBlocks(
                Position.fine(position.getX(), position.getY(), position.getZ()),
                direction,
                maxDistance,
                FluidCollisionMode.NEVER,
                false,
                MathUtil::isSpiderSurfaceBlock
        );
    }

    public record CollisionResult(Vector position, Vector offset, Vector normal) {
    }

    public static CollisionResult resolveCollision(World world, Vector position, Vector direction) {
        if (world == null || !isFinite(position) || !isFinite(direction)) return null;
        double lenSq = direction.lengthSquared();
        if (lenSq < 1e-12) return null;
        double len = Math.sqrt(lenSq);
        Vector start = position.clone().subtract(direction);
        RayTraceResult ray = raycastGround(world, start, direction, len);
        if (ray == null) return null;
        BlockFace hitFace = ray.getHitBlockFace();
        if (hitFace == null) return null;
        Vector hit = ray.getHitPosition();
        return new CollisionResult(hit, hit.clone().subtract(position), hitFace.getDirection());
    }

    public record LineSegment(Vector point1, Vector point2) {
        public static LineSegment fromOffset(Vector origin, Vector offset) {
            return new LineSegment(origin.clone(), origin.clone().add(offset));
        }

        public Vector vector() {
            return point2.clone().subtract(point1);
        }

        public double distanceSquared(Vector point) {
            double abX = point2.getX() - point1.getX();
            double abY = point2.getY() - point1.getY();
            double abZ = point2.getZ() - point1.getZ();
            double t = projectionFactor(point, abX, abY, abZ);
            double dx = point.getX() - (point1.getX() + abX * t);
            double dy = point.getY() - (point1.getY() + abY * t);
            double dz = point.getZ() - (point1.getZ() + abZ * t);
            return dx * dx + dy * dy + dz * dz;
        }

        private double projectionFactor(Vector point, double abX, double abY, double abZ) {
            double lenSq = abX * abX + abY * abY + abZ * abZ;
            if (lenSq < 1e-12) return 0.0;
            double apX = point.getX() - point1.getX();
            double apY = point.getY() - point1.getY();
            double apZ = point.getZ() - point1.getZ();
            return clamp((apX * abX + apY * abY + apZ * abZ) / lenSq, 0.0, 1.0);
        }
    }

    public record Capsule(Vector point1, Vector point2, double radius) {
        public LineSegment line() {
            return new LineSegment(point1, point2);
        }

        public boolean contains(Vector point) {
            return line().distanceSquared(point) <= radius * radius;
        }
    }
}
