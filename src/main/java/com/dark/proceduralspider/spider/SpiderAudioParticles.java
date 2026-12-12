package com.dark.proceduralspider.spider;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.util.Vector;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Procedural audio & environmental particle feedback:
 * metallic step sound + underlying terrain hit sound, water entry/exit splashes, bubbles, and wet-leg drips.
 */
public final class SpiderAudioParticles {
    private static final int MAX_WETNESS = 60;
    private int timeSinceWaterSound = 25;
    private final Map<Leg, Integer> legWetness = new IdentityHashMap<>();

    public void onBodyHitGround(SpiderBody spider) {
        spider.world().playSound(spider.position().toLocation(spider.world()), Sound.BLOCK_NETHERITE_BLOCK_FALL, 1.0f, 0.8f);
    }

    public void onTridentHit(SpiderBody spider) {
        spider.world().playSound(spider.position().toLocation(spider.world()), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.55f, 1.0f);
    }

    public void onCloakToggle(SpiderBody spider) {
        spider.world().playSound(spider.position().toLocation(spider.world()), Sound.BLOCK_LODESTONE_PLACE, 1.0f, 0.0f);
    }

    public void onCloakDamage(SpiderBody spider) {
        Location loc = spider.position().toLocation(spider.world());
        spider.world().playSound(loc, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.5f, 1.5f);
        spider.world().playSound(loc, Sound.BLOCK_LODESTONE_PLACE, 0.1f, 0.0f);
        spider.world().playSound(loc, Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 0.02f, 1.5f);
    }

    public void onSilkRappelStart(SpiderBody spider) {
        if (spider.world() == null) return;
        Location loc = spider.position().toLocation(spider.world());
        spider.world().playSound(loc, Sound.ENTITY_SPIDER_AMBIENT, 0.65f, 1.15f);
        spider.world().playSound(loc, Sound.BLOCK_WOOL_PLACE, 0.75f, 1.45f);
    }

    public void onSilkRappelLand(SpiderBody spider) {
        if (spider.world() == null) return;
        Location loc = spider.position().toLocation(spider.world());
        spider.world().playSound(loc, Sound.BLOCK_WOOL_FALL, 0.65f, 1.25f);
        spider.world().playSound(loc, Sound.ENTITY_SPIDER_STEP, 0.55f, 0.95f);
    }

    public void tickSilkParticles(SpiderBody spider, SpiderOptions options) {
        if (!spider.isRappelling() || spider.silkAnchor() == null || spider.world() == null) return;
        if (spider.rappelTicks() % 3 != 0) return;
        World world = spider.world();
        Vector anchor = spider.silkAnchor();
        Vector spinneret = spider.spinneretWorldPosition(options.bodyPlan.scale);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 2; i++) {
            double t = rng.nextDouble(0.15, 0.95);
            Vector pt = anchor.clone().add(spinneret.clone().subtract(anchor).multiply(t));
            if (world.isChunkLoaded(pt.getBlockX() >> 4, pt.getBlockZ() >> 4)) {
                world.spawnParticle(Particle.WHITE_SMOKE, pt.toLocation(world), 1, 0.02, 0.02, 0.02, 0.0);
            }
        }
    }

    public void onLegStep(SpiderBody spider, Leg leg, SpiderOptions options) {
        World world = spider.world();
        Vector pos = leg.endEffector();
        boolean underwater = isInWater(world, pos);
        float volScale = underwater ? 0.5f : 1.0f;
        float pitchScale = underwater ? 0.75f : 1.0f;

        boolean organicSpider = "spider".equalsIgnoreCase(options.presetName) || "cave_spider".equalsIgnoreCase(options.presetName);
        Sound primaryStep = organicSpider && options.sound.stepSound == null ? Sound.ENTITY_SPIDER_STEP : null;
        options.sound.playStep(world, pos, primaryStep, volScale * (organicSpider ? 0.85f : 1.0f), pitchScale * (organicSpider ? 1.1f : 1.0f));
        Sound surface = resolveBlockStepSound(world, pos);
        if (surface != null) {
            options.sound.playStep(world, pos, surface, volScale * 0.72f, pitchScale);
        }
    }

    public void tickWaterParticles(SpiderBody spider, boolean enabled) {
        timeSinceWaterSound++;
        if (!enabled) return;

        World world = spider.world();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (Leg leg : spider.legs()) {
            boolean justBegan = leg.isMoving() && leg.timeSinceBeginMove() <= 1;
            boolean wasWet = isInWater(world, leg.previousEndEffector());
            boolean isWet = isInWater(world, leg.endEffector());
            boolean entered = isWet && !wasWet;
            boolean exited = !isWet && wasWet;

            int wet = isWet ? MAX_WETNESS : Math.max(0, legWetness.getOrDefault(leg, 0) - 1);
            legWetness.put(leg, wet);

            if (timeSinceWaterSound > 20) {
                if (entered) {
                    world.playSound(leg.endEffector().toLocation(world), Sound.ENTITY_PLAYER_SPLASH, 0.3f, 1.0f + rng.nextFloat() * 0.1f);
                    timeSinceWaterSound = 0;
                } else if (exited) {
                    world.playSound(leg.endEffector().toLocation(world), Sound.AMBIENT_UNDERWATER_EXIT, 0.3f, 1.0f + rng.nextFloat() * 0.1f);
                    timeSinceWaterSound = 0;
                } else if (justBegan && isWet) {
                    world.playSound(leg.endEffector().toLocation(world), Sound.ENTITY_PLAYER_SWIM, 0.3f, 0.7f + rng.nextFloat() * 0.1f);
                    timeSinceWaterSound = 0;
                }
            }

            for (Vector tip : leg.ik().segmentTipPositions()) {
                Location loc = tip.toLocation(world).add(0.0, -0.1, 0.0);
                if (isInWater(world, tip)) {
                    if (entered || exited) {
                        world.spawnParticle(Particle.SPLASH, loc, 20, 0.3, 0.1, 0.3);
                    } else if (leg.isMoving()) {
                        world.spawnParticle(Particle.BUBBLE, loc, 1, 0.1, 0.0, 0.1, 0.0);
                    }
                }
                if (wet > 0 && rng.nextInt(MAX_WETNESS) < wet) {
                    world.spawnParticle(Particle.FALLING_WATER, loc, 1, 0.0, 0.0, 0.0, 0.1);
                }
            }
        }
    }

    private static boolean isInWater(World world, Vector pos) {
        Location loc = pos.toLocation(world);
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return false;
        Block b = loc.getBlock();
        return b.isLiquid() || (b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged());
    }

    private static Sound resolveBlockStepSound(World world, Vector pos) {
        Location loc = pos.toLocation(world).subtract(0.0, 1e-3, 0.0);
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return null;
        Block block = loc.getBlock();
        if (block.isEmpty()) return null;
        if (block.getType() == Material.GRASS_BLOCK) return Sound.BLOCK_GRASS_BREAK;
        Sound hit = block.getBlockSoundGroup().getHitSound();
        Registry<Sound> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
        NamespacedKey key = registry.getKey(hit);
        if (key != null && "minecraft:intentionally_empty".equals(key.toString())) return null;
        return hit;
    }
}
