package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;
import java.util.UUID;

/**
 * Rideable mount subsystem for a procedural spider:
 * invisible saddleable Pig hitbox transfers mounting players cleanly onto an invisible marker ArmorStand
 * synchronized via Folia-safe teleport/teleportAsync, reading live WASD Player#getCurrentInput().
 */
public final class SpiderMount {
    private final NamespacedKey managedKey;
    private Pig saddlePig;
    private ArmorStand seatMarker;

    public SpiderMount(NamespacedKey managedKey) {
        this.managedKey = managedKey;
    }

    public Pig saddlePig() { return saddlePig; }
    public ArmorStand seatMarker() { return seatMarker; }

    public Player getRider() {
        if (seatMarker == null || !seatMarker.isValid()) return null;
        List<Entity> passengers = seatMarker.getPassengers();
        if (passengers.isEmpty()) return null;
        return passengers.get(0) instanceof Player p ? p : null;
    }

    public UUID getRiderUuid() {
        Player p = getRider();
        return p != null ? p.getUniqueId() : null;
    }

    public boolean isRiderSneaking() {
        Player rider = getRider();
        return rider != null && rider.isOnline() && rider.getCurrentInput().isSneak();
    }

    public void tickRiderInput(SpiderBody body, SpiderOptions options, Locomotion locomotion) {
        Player rider = getRider();
        if (rider == null || !rider.isOnline()) return;

        Input input = rider.getCurrentInput();
        Vector move = new Vector(0.0, 0.0, 0.0);
        if (input.isLeft()) move.setX(move.getX() + 1.0);
        if (input.isRight()) move.setX(move.getX() - 1.0);
        if (input.isForward()) move.setZ(move.getZ() + 1.0);
        if (input.isBackward()) move.setZ(move.getZ() - 1.0);

        Vector lookDir = rider.getLocation().getDirection();
        Vector dir;
        if (move.isZero()) {
            dir = move;
        } else if (options.activeGait().grip && Math.abs(body.upDirection().getY()) < 0.72) {
            // While climbing walls/pillars, align W/S with rider 3D look pitch so looking up climbs smoothly!
            Vector fwd3d = lookDir.clone().normalize();
            Vector right3d = MathUtil.upVector().crossProduct(fwd3d);
            if (right3d.lengthSquared() < 1e-6) right3d = MathUtil.rightVector();
            else right3d.normalize();
            dir = fwd3d.multiply(move.getZ()).add(right3d.multiply(move.getX())).normalize();
        } else {
            Quaternionf yawRot = new Quaternionf().rotationYXZ(MathUtil.yawRadians(rider.getLocation()), 0f, 0f);
            dir = MathUtil.rotate(move, yawRot).normalize();
        }

        locomotion.face(lookDir, Locomotion.RIDER_PRIORITY);
        locomotion.walk(dir.multiply(options.activeGait().maxSpeed), Locomotion.RIDER_PRIORITY);
    }

    public void syncEntities(SpiderBody spider) {
        World world = spider.world();
        Vector pos = spider.position().clone().add(spider.velocity());
        if (!MathUtil.isFinite(pos)) return;
        Location base = pos.toLocation(world);
        if (!world.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;

        Location pigLoc = base.clone().add(0.0, -0.6, 0.0);
        Location seatLoc = base.clone().add(0.0, 0.3, 0.0);

        if (saddlePig == null || !saddlePig.isValid() || saddlePig.getWorld() != world) {
            if (saddlePig != null) saddlePig.remove();
            saddlePig = world.spawn(pigLoc, Pig.class, pig -> {
                pig.setPersistent(false);
                pig.setGravity(false);
                pig.setAI(false);
                pig.setInvisible(true);
                pig.setInvulnerable(true);
                pig.setSilent(true);
                pig.setCollidable(false);
                pig.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            });
        } else {
            moveSafely(saddlePig, pigLoc);
        }

        if (seatMarker == null || !seatMarker.isValid() || seatMarker.getWorld() != world) {
            if (seatMarker != null) seatMarker.remove();
            seatMarker = world.spawn(seatLoc, ArmorStand.class, stand -> {
                stand.setPersistent(false);
                stand.setGravity(false);
                stand.setInvisible(true);
                stand.setInvulnerable(true);
                stand.setSilent(true);
                stand.setCollidable(false);
                stand.setMarker(true);
                stand.getPersistentDataContainer().set(managedKey, PersistentDataType.BYTE, (byte) 1);
            });
        } else {
            moveSafely(seatMarker, seatLoc);
        }
    }

    private static void moveSafely(Entity entity, Location loc) {
        if (Bukkit.isOwnedByCurrentRegion(loc)) {
            entity.teleport(loc);
        } else {
            entity.teleportAsync(loc);
        }
    }

    public void removeAll() {
        if (seatMarker != null && seatMarker.isValid()) {
            seatMarker.eject();
            seatMarker.remove();
        }
        seatMarker = null;
        if (saddlePig != null && saddlePig.isValid()) {
            saddlePig.remove();
        }
        saddlePig = null;
    }
}
