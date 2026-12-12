package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.math.BlockColorPalette;
import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Self-contained procedural spider instance owning its body physics, options, locomotion,
 * optical cloak, audio/particles, mount entities, and BlockDisplay renderer.
 */
public final class SpiderInstance {
    private final UUID id;
    private final UUID ownerUuid;
    private final SpiderBody body;
    private SpiderOptions options;
    private final Locomotion locomotion = new Locomotion();
    private final OpticalCloak cloak;
    private final SpiderAudioParticles audioParticles = new SpiderAudioParticles();
    private final SpiderRenderer renderer;
    private final SpiderMount mount;

    private long ageTicks = 0L;
    private volatile boolean removed = false;
    private Vector desiredTargetPos = null;

    public SpiderInstance(
            UUID id,
            UUID ownerUuid,
            World world,
            Vector position,
            Quaternionf orientation,
            SpiderOptions options,
            BlockColorPalette palette,
            NamespacedKey managedKey
    ) {
        this.id = id;
        this.ownerUuid = ownerUuid;
        this.options = options;
        this.body = new SpiderBody(id, world, position, orientation);
        this.cloak = new OpticalCloak(palette);
        this.renderer = new SpiderRenderer(managedKey);
        this.mount = new SpiderMount(managedKey);
    }

    public UUID id() { return id; }
    public UUID ownerUuid() { return ownerUuid; }
    public SpiderBody body() { return body; }
    public SpiderOptions options() { return options; }
    public Locomotion locomotion() { return locomotion; }
    public OpticalCloak cloak() { return cloak; }
    public SpiderAudioParticles audioParticles() { return audioParticles; }
    public SpiderRenderer renderer() { return renderer; }
    public SpiderMount mount() { return mount; }
    public boolean isRemoved() { return removed; }

    public void replaceOptions(SpiderOptions newOptions) {
        this.options = newOptions;
        this.cloak.clearState();
        this.body.invalidateBodyPlan();
    }

    public void setDesiredTargetPos(Vector targetPos) {
        this.desiredTargetPos = targetPos == null ? null : targetPos.clone();
    }

    public boolean triggerManualRappel() {
        return body.startRappel(options, desiredTargetPos, true, () -> audioParticles.onSilkRappelStart(body));
    }

    public void tickPhysicsAndRender(SpiderConfig.Snapshot cfg, boolean globalDebug, Set<Leg> highlightedLegs) {
        if (removed) return;
        ageTicks++;

        // 1. Rider WASD controls & ceiling/high-drop auto silk-thread rappel detection
        mount.tickRiderInput(body, options, locomotion);
        boolean riderSneak = mount.isRiderSneaking();
        if (body.isRappelling()) {
            body.updateRappelAimTarget(desiredTargetPos);
        } else {
            body.checkAutoRappel(options, desiredTargetPos, riderSneak, () -> audioParticles.onSilkRappelStart(body));
        }

        // 2. Trident impact detection (knockback + rotational torque + cloak glitch overload)
        if (cfg.tridentInteraction()) {
            detectTridentHits();
        }

        // 3. Apply steering & update spider physics + IK legs (or silk-thread descent)
        locomotion.applyAndClear(body, options);
        body.update(
                options,
                () -> audioParticles.onBodyHitGround(body),
                leg -> audioParticles.onLegStep(body, leg, options),
                () -> audioParticles.onSilkRappelLand(body)
        );

        // 4. Water particles, silk rappel particles, cloak glitch decay, eye/light animations, and visual rendering
        cloak.tickGlitch();
        audioParticles.tickWaterParticles(body, cfg.waterParticles());
        audioParticles.tickSilkParticles(body, options);
        renderer.tickPalettes(ageTicks, options);
        renderer.render(body, cloak, options, cfg.viewRange(), globalDebug, highlightedLegs);
        mount.syncEntities(body);
        desiredTargetPos = null;
    }

    private void detectTridentHits() {
        World world = body.world();
        if (!world.isChunkLoaded(body.position().getBlockX() >> 4, body.position().getBlockZ() >> 4)) return;

        UUID riderUuid = mount.getRiderUuid();
        for (Entity entity : world.getNearbyEntities(body.position().toLocation(world), 1.5, 1.5, 1.5)) {
            if (!(entity instanceof Trident trident)) continue;
            if (riderUuid != null && trident.getShooter() instanceof Player shooter && riderUuid.equals(shooter.getUniqueId())) {
                continue;
            }
            if (trident.getVelocity().length() < 2.0) continue;

            Vector dir = trident.getVelocity().clone().normalize();
            trident.setVelocity(dir.clone().multiply(-0.3));
            audioParticles.onTridentHit(body);

            SpiderOptions.Gait gait = options.activeGait();
            body.velocity().add(dir.clone().multiply(gait.tridentKnockBack));

            Vector hitDir = body.position().clone().subtract(trident.getLocation().toVector());
            if (hitDir.lengthSquared() > 1e-6) {
                hitDir.normalize();
                Vector axis = MathUtil.upVector().crossProduct(dir);
                float angle = hitDir.angle(MathUtil.upVector());
                body.accelerateRotation(axis, angle * (float) gait.tridentRotationalKnockBack);
            }

            if (cloak.isActive()) {
                audioParticles.onCloakDamage(body);
                cloak.breakCloak();
            }
        }
    }

    public Leg findAimedLeg(Player player) {
        if (player == null || player.getWorld() != body.world()) return null;
        Vector eye = player.getEyeLocation().toVector();
        Vector dir = player.getEyeLocation().getDirection();
        double tolerance = Math.max(0.18, options.walkGait.stationary.bodyHeight * 0.16);
        for (Leg leg : body.legs()) {
            if (MathUtil.lookingAtPoint(eye, dir, leg.endEffector(), tolerance)) {
                return leg;
            }
        }
        return null;
    }

    public double footprintRadius() {
        double max = 0.0;
        for (SpiderOptions.LegPlan lp : options.bodyPlan.legs) {
            max = Math.max(max, MathUtil.horizontalLength(lp.restPosition));
        }
        return max;
    }

    public List<BlockDisplay> destroyAndDetachForSplay() {
        removed = true;
        mount.removeAll();
        return renderer.detachBodyDisplaysForSplay();
    }

    public void destroy() {
        removed = true;
        mount.removeAll();
        renderer.removeAll();
    }
}
