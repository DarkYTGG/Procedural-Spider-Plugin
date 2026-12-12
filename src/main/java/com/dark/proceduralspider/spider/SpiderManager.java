package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.item.SpiderControlItem;
import com.dark.proceduralspider.math.BlockColorPalette;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.model.SpiderPresets;
import com.dark.proceduralspider.scheduler.TaskHandle;
import com.dark.proceduralspider.scheduler.TaskSchedulerAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative registry and Folia-safe tick coordinator for all active procedural spiders,
 * laser pointer beacons, spider-to-spider repulsion, leg aiming highlights, and splay animations.
 */
public final class SpiderManager {
    private record LaserTarget(World world, Vector position, boolean visible) {
    }

    private static final class SplayPieceAnim {
        final BlockDisplay entity;
        final Transformation start;
        final Transformation end;
        int delayTicks;
        float progress = 0f;

        SplayPieceAnim(BlockDisplay entity, Vector spiderPos, int delayTicks) {
            this.entity = entity;
            this.start = MathUtil.cloneTransformation(entity.getTransformation());
            this.end = MathUtil.cloneTransformation(this.start);
            Vector3f offset = entity.getLocation().toVector().subtract(spiderPos).toVector3f();
            Vector3f dir = new Vector3f(this.end.getTranslation()).add(offset);
            if (dir.lengthSquared() < 1e-6f) dir.set(0f, 1f, 0f);
            float dist = (float) ThreadLocalRandom.current().nextDouble(1.0, 3.2);
            dir.normalize().mul(dist).sub(offset);
            this.end.getTranslation().set(dir);
            this.end.getScale().set(0.35f);
            this.end.getLeftRotation().identity();
            this.end.getRightRotation().identity();
            this.delayTicks = delayTicks;
            entity.setInterpolationDuration(1);
            entity.setInterpolationDelay(0);
        }
    }

    private final SpiderConfig config;
    private final TaskSchedulerAdapter scheduler;
    private final BlockColorPalette palette;
    private final NamespacedKey managedEntityKey;
    private final SpiderControlItem controlItems;

    private final Map<UUID, SpiderInstance> spiders = new ConcurrentHashMap<>();
    private final Map<UUID, BlockDisplay> laserDisplays = new ConcurrentHashMap<>();
    private final List<SplayPieceAnim> activeSplays = new ArrayList<>();

    private volatile boolean globalDebug = false;
    private TaskHandle mainLoopHandle;

    public SpiderManager(
            Plugin plugin,
            SpiderConfig config,
            TaskSchedulerAdapter scheduler,
            BlockColorPalette palette,
            SpiderControlItem controlItems
    ) {
        this.config = config;
        this.scheduler = scheduler;
        this.palette = palette;
        this.controlItems = controlItems;
        this.managedEntityKey = new NamespacedKey(plugin, "managed_entity");
    }

    public NamespacedKey managedEntityKey() { return managedEntityKey; }
    public boolean isGlobalDebug() { return globalDebug; }
    public boolean toggleGlobalDebug() {
        this.globalDebug = !this.globalDebug;
        return this.globalDebug;
    }
    public void setGlobalDebug(boolean enabled) { this.globalDebug = enabled; }

    public int activeCount() { return spiders.size(); }

    public int countOwnedBy(UUID playerUuid) {
        int count = 0;
        for (SpiderInstance s : spiders.values()) {
            if (playerUuid != null && playerUuid.equals(s.ownerUuid())) count++;
        }
        return count;
    }

    public SpiderInstance getById(UUID id) {
        return id == null ? null : spiders.get(id);
    }

    public SpiderInstance findByMountPig(Pig pig) {
        if (pig == null) return null;
        for (SpiderInstance s : spiders.values()) {
            if (pig.equals(s.mount().saddlePig())) return s;
        }
        return null;
    }

    public SpiderInstance findTargetSpider(Player player) {
        if (player == null) {
            return spiders.values().stream().findFirst().orElse(null);
        }
        UUID bound = controlItems.readBoundSpiderUuid(player.getInventory().getItemInMainHand());
        if (bound == null) {
            bound = controlItems.readBoundSpiderUuid(player.getInventory().getItemInOffHand());
        }
        if (bound != null) {
            SpiderInstance inst = spiders.get(bound);
            if (inst != null && !inst.isRemoved()) return inst;
        }
        return findNearestSpider(player);
    }

    public SpiderInstance findNearestSpider(Player player) {
        if (player == null) return null;
        World w = player.getWorld();
        Vector pPos = player.getLocation().toVector();
        SpiderInstance best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (SpiderInstance s : spiders.values()) {
            if (s.isRemoved() || s.body().world() != w) continue;
            double d2 = s.body().position().distanceSquared(pPos);
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                best = s;
            }
        }
        return best;
    }

    public void start() {
        purgeOrphanManagedEntities();
        mainLoopHandle = scheduler.runGlobalAtFixedRate(1L, 1L, handle -> tickAll());
    }

    public SpiderInstance spawnSpider(UUID ownerUuid, World world, Vector position, Quaternionf orientation, String presetName, int segments, double segLength, double scale) {
        SpiderConfig.Snapshot cfg = config.get();
        SpiderOptions opts = SpiderPresets.create(presetName, segments, segLength);
        if (opts == null) {
            opts = SpiderPresets.create(cfg.defaultPreset(), cfg.defaultSegments(), cfg.defaultSegmentLength());
        }
        if (Math.abs(scale - 1.0) > 1e-4) {
            opts.rescaleTo(scale);
        }
        opts.setGrip(cfg.defaultGripEnabled());

        UUID id = UUID.randomUUID();
        SpiderInstance instance = new SpiderInstance(id, ownerUuid, world, position, orientation, opts, palette, managedEntityKey);
        instance.cloak().setActive(cfg.defaultCloakEnabled());
        spiders.put(id, instance);
        return instance;
    }

    public boolean removeSpider(UUID id) {
        SpiderInstance inst = spiders.remove(id);
        if (inst == null) return false;
        Location loc = inst.body().position().toLocation(inst.body().world());
        if (Bukkit.isOwnedByCurrentRegion(loc)) {
            inst.destroy();
        } else {
            scheduler.runRegion(loc, inst::destroy);
        }
        return true;
    }

    public int clearAllSpiders() {
        int count = spiders.size();
        for (SpiderInstance inst : new ArrayList<>(spiders.values())) {
            spiders.remove(inst.id());
            Location loc = inst.body().position().toLocation(inst.body().world());
            if (Bukkit.isOwnedByCurrentRegion(loc)) {
                inst.destroy();
            } else {
                scheduler.runRegion(loc, inst::destroy);
            }
        }
        return count;
    }

    public void triggerSplay(SpiderInstance inst) {
        if (inst == null || inst.isRemoved()) return;
        spiders.remove(inst.id());
        Location loc = inst.body().position().toLocation(inst.body().world());
        Runnable run = () -> {
            List<BlockDisplay> displays = inst.destroyAndDetachForSplay();
            Collections.shuffle(displays);
            Vector center = inst.body().position().clone();
            for (int i = 0; i < displays.size(); i++) {
                activeSplays.add(new SplayPieceAnim(displays.get(i), center, 3 + (i / 4)));
            }
        };
        if (Bukkit.isOwnedByCurrentRegion(loc)) {
            run.run();
        } else {
            scheduler.runRegion(loc, run);
        }
    }

    public void onPlayerQuit(UUID playerUuid) {
        BlockDisplay laser = laserDisplays.remove(playerUuid);
        if (laser != null && laser.isValid()) {
            scheduler.runEntity(laser, laser::remove);
        }
    }

    public void onWorldUnload(World world) {
        for (SpiderInstance s : new ArrayList<>(spiders.values())) {
            if (s.body().world() == world) {
                spiders.remove(s.id());
                s.destroy();
            }
        }
    }

    public void shutdown() {
        if (mainLoopHandle != null) {
            mainLoopHandle.cancel();
            mainLoopHandle = null;
        }
        for (SpiderInstance inst : spiders.values()) {
            inst.destroy();
        }
        spiders.clear();
        for (BlockDisplay bd : laserDisplays.values()) {
            if (bd != null && bd.isValid()) bd.remove();
        }
        laserDisplays.clear();
        for (SplayPieceAnim anim : activeSplays) {
            if (anim.entity != null && anim.entity.isValid()) anim.entity.remove();
        }
        activeSplays.clear();
    }

    private void tickAll() {
        SpiderConfig.Snapshot cfg = config.get();

        // 1. Collect laser targets and shears-aiming players cleanly
        Map<UUID, LaserTarget> activeLasers = new HashMap<>();
        List<Player> shearsHolders = new ArrayList<>();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isValid()) continue;
            ItemStack main = player.getInventory().getItemInMainHand();
            ItemStack off = player.getInventory().getItemInOffHand();

            if (controlItems.isTool(main, SpiderControlItem.ToolType.TOGGLE_LEG)
                    || controlItems.isTool(off, SpiderControlItem.ToolType.TOGGLE_LEG)) {
                shearsHolders.add(player);
            }

            if (controlItems.isTool(main, SpiderControlItem.ToolType.LASER_POINTER)
                    || controlItems.isTool(off, SpiderControlItem.ToolType.LASER_POINTER)) {
                Vector eye = player.getEyeLocation().toVector();
                Vector dir = player.getEyeLocation().getDirection();
                RayTraceResult hit = MathUtil.raycastGround(player.getWorld(), eye, dir, 100.0);
                Vector pos = hit != null ? hit.getHitPosition() : eye.clone().add(dir.clone().multiply(150.0));
                boolean vis = hit != null && cfg.showLaserDot();
                activeLasers.put(player.getUniqueId(), new LaserTarget(player.getWorld(), pos, vis));
            } else if (controlItems.isTool(main, SpiderControlItem.ToolType.COME_HERE)
                    || controlItems.isTool(off, SpiderControlItem.ToolType.COME_HERE)) {
                activeLasers.put(player.getUniqueId(), new LaserTarget(player.getWorld(), player.getEyeLocation().toVector(), false));
            }
        }

        syncLaserBeacons(activeLasers, cfg.viewRange());

        // 2. Apply laser following & spider-to-spider repulsion
        List<SpiderInstance> list = new ArrayList<>(spiders.values());
        for (SpiderInstance spider : list) {
            if (spider.isRemoved()) continue;
            applyLaserSteering(spider, activeLasers.values());
        }
        if (cfg.spiderRepulsion() && list.size() > 1) {
            applySpiderRepulsion(list);
        }

        // 3. Dispatch per-spider physics + rendering in its owning region context
        for (SpiderInstance spider : list) {
            if (spider.isRemoved()) continue;
            Set<Leg> highlighted = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Player p : shearsHolders) {
                Leg aimed = spider.findAimedLeg(p);
                if (aimed != null) highlighted.add(aimed);
            }

            Location anchor = spider.body().position().toLocation(spider.body().world());
            if (Bukkit.isOwnedByCurrentRegion(anchor)) {
                spider.tickPhysicsAndRender(cfg, globalDebug, highlighted);
            } else {
                scheduler.runRegion(anchor, () -> spider.tickPhysicsAndRender(cfg, globalDebug, highlighted));
            }
        }

        // 4. Advance any explosive Splay disassembly animations
        tickSplayAnimations();
    }

    private void applyLaserSteering(SpiderInstance spider, Collection<LaserTarget> lasers) {
        if (lasers.isEmpty()) return;
        SpiderBody body = spider.body();
        LaserTarget nearest = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LaserTarget lt : lasers) {
            if (lt.world() != body.world()) continue;
            double d2 = lt.position().distanceSquared(body.position());
            if (d2 < bestDistSq) {
                bestDistSq = d2;
                nearest = lt;
            }
        }
        if (nearest == null) return;

        spider.setDesiredTargetPos(nearest.position());

        Vector toTarget = nearest.position().clone().subtract(body.position());
        if (toTarget.lengthSquared() < 1e-6) return;
        Vector dir = toTarget.clone().normalize();
        spider.locomotion().face(dir, Locomotion.LASER_PRIORITY);

        SpiderOptions opts = spider.options();
        SpiderOptions.Gait gait = opts.activeGait();
        double stopDist = opts.walkGait.stationary.bodyHeight * 2.0;
        double speed = body.velocity().length();
        double decelDist = (speed * speed) / Math.max(1e-5, 2.0 * gait.moveAcceleration);
        double curDist = gait.scanOrientation == SpiderOptions.OrientationMode.Y_AXIS
                ? MathUtil.horizontalDistance(body.position(), nearest.position())
                : body.position().distance(nearest.position());

        Vector walkVel = curDist > stopDist + decelDist
                ? dir.multiply(gait.maxSpeed)
                : new Vector(0.0, 0.0, 0.0);
        spider.locomotion().walk(walkVel, Locomotion.LASER_PRIORITY);
    }

    private static void applySpiderRepulsion(List<SpiderInstance> list) {
        for (int i = 0; i < list.size(); i++) {
            SpiderInstance a = list.get(i);
            if (a.isRemoved()) continue;
            for (int j = i + 1; j < list.size(); j++) {
                SpiderInstance b = list.get(j);
                if (b.isRemoved() || a.body().world() != b.body().world()) continue;

                Vector delta = b.body().position().clone().subtract(a.body().position());
                double dist = delta.length();
                double sep = (a.footprintRadius() + b.footprintRadius()) * 1.2;
                if (sep <= 0.0 || dist >= sep) continue;

                Vector away = delta.clone().setY(0.0);
                if (away.lengthSquared() < 1e-8) {
                    away.setX(a.id().compareTo(b.id()) < 0 ? 1.0 : -1.0);
                }
                away.normalize();
                double overlap = 1.0 - (dist / sep);
                a.locomotion().push(away.clone().multiply(-a.options().activeGait().maxSpeed * overlap * 3.0));
                b.locomotion().push(away.clone().multiply(b.options().activeGait().maxSpeed * overlap * 3.0));
            }
        }
    }

    private void syncLaserBeacons(Map<UUID, LaserTarget> activeLasers, float viewRange) {
        for (UUID uid : new ArrayList<>(laserDisplays.keySet())) {
            LaserTarget target = activeLasers.get(uid);
            if (target == null || !target.visible()) {
                BlockDisplay bd = laserDisplays.remove(uid);
                if (bd != null && bd.isValid()) {
                    scheduler.runEntity(bd, bd::remove);
                }
            }
        }

        for (Map.Entry<UUID, LaserTarget> e : activeLasers.entrySet()) {
            LaserTarget lt = e.getValue();
            if (!lt.visible() || !MathUtil.isFinite(lt.position())) continue;
            Location loc = lt.position().toLocation(lt.world());
            Runnable update = () -> {
                if (!lt.world().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
                BlockDisplay bd = laserDisplays.get(e.getKey());
                if (bd != null && bd.isValid() && bd.getWorld() == lt.world()) {
                    bd.teleport(loc);
                } else {
                    if (bd != null) bd.remove();
                    BlockDisplay created = lt.world().spawn(loc, BlockDisplay.class, d -> {
                        d.setPersistent(false);
                        d.setBlock(Material.REDSTONE_BLOCK.createBlockData());
                        d.setTeleportDuration(1);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setTransformation(MathUtil.centredTransform(0.24f, 0.24f, 0.24f));
                        d.setViewRange(viewRange);
                        d.getPersistentDataContainer().set(managedEntityKey, PersistentDataType.BYTE, (byte) 1);
                    });
                    laserDisplays.put(e.getKey(), created);
                }
            };
            if (Bukkit.isOwnedByCurrentRegion(loc)) update.run();
            else scheduler.runRegion(loc, update);
        }
    }

    private void tickSplayAnimations() {
        Iterator<SplayPieceAnim> it = activeSplays.iterator();
        while (it.hasNext()) {
            SplayPieceAnim anim = it.next();
            if (anim.entity == null || !anim.entity.isValid()) {
                it.remove();
                continue;
            }
            if (anim.delayTicks > 0) {
                anim.delayTicks--;
                continue;
            }
            anim.progress = MathUtil.moveTowards(anim.progress, 1.0f, 0.065f);
            float eased = MathUtil.eased(anim.progress);
            Transformation next = MathUtil.lerpTransformation(anim.start, anim.end, eased);
            if (anim.progress >= 1.0f) {
                // Hold exploded pose briefly then cleanly remove entity so zero ghosts persist
                anim.delayTicks--;
                if (anim.delayTicks < -45) {
                    anim.entity.remove();
                    it.remove();
                }
            } else {
                anim.entity.setTransformation(next);
                anim.entity.setInterpolationDelay(0);
            }
        }
    }

    private void purgeOrphanManagedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getPersistentDataContainer().has(managedEntityKey, PersistentDataType.BYTE)) {
                    Location loc = e.getLocation();
                    if (Bukkit.isOwnedByCurrentRegion(loc)) {
                        e.remove();
                    } else {
                        scheduler.runEntity(e, e::remove);
                    }
                }
            }
        }
    }
}
