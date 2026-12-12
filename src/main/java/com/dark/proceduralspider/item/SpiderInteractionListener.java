package com.dark.proceduralspider.item;

import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.config.SpiderMessages;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.spider.Leg;
import com.dark.proceduralspider.spider.SpiderInstance;
import com.dark.proceduralspider.spider.SpiderManager;
import com.dark.proceduralspider.spider.SpiderOptions;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles rate-limited control tool gestures, anti-dupe toolkit GUI clicks, spider mounting,
 * and player/world lifecycle cleanup.
 */
public final class SpiderInteractionListener implements Listener {
    private static final String USE_PERM = "proceduralspider.use";

    private final SpiderConfig config;
    private final SpiderMessages messages;
    private final SpiderControlItem controlItems;
    private final SpiderManager manager;
    private final Map<UUID, Long> lastGestureNanos = new ConcurrentHashMap<>();

    public SpiderInteractionListener(
            SpiderConfig config,
            SpiderMessages messages,
            SpiderControlItem controlItems,
            SpiderManager manager
    ) {
        this.config = config;
        this.messages = messages;
        this.controlItems = controlItems;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        SpiderControlItem.ToolType tool = controlItems.identify(item);
        if (tool == null) return;
        if (tool == SpiderControlItem.ToolType.LASER_POINTER || tool == SpiderControlItem.ToolType.COME_HERE) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!player.hasPermission(USE_PERM)) {
            messages.send(player, "errors.no-permission");
            return;
        }

        if (!acquireCooldown(player.getUniqueId())) return;

        switch (tool) {
            case SPIDER -> handleSpiderTool(player, item);
            case TOGGLE_LEG -> handleToggleLegTool(player);
            case TOGGLE_DEBUG -> handleToggleDebugTool(player);
            case SWITCH_RENDERER -> handleSwitchRendererTool(player);
            case TOGGLE_CLOAK -> handleToggleCloakTool(player);
            case SWITCH_GAIT -> handleSwitchGaitTool(player);
            case TOGGLE_GRIP -> handleToggleGripTool(player);
            default -> {}
        }
    }

    private void handleSpiderTool(Player player, ItemStack item) {
        UUID boundId = controlItems.readBoundSpiderUuid(item);
        SpiderInstance existing = manager.getById(boundId);
        if (existing != null && !existing.isRemoved()) {
            controlItems.writeBoundSnapshot(item, existing.options().presetName, existing.options().bodyPlan.scale);
            controlItems.writeBoundSpiderUuid(item, null);
            manager.removeSpider(existing.id());
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ITEM_FRAME_REMOVE_ITEM, 1.0f, 0.0f);
            messages.actionBar(player, "actionbar.spider-removed");
            return;
        }

        SpiderConfig.Snapshot cfg = config.get();
        if (manager.activeCount() >= cfg.maxSpiders()) {
            messages.send(player, "errors.max-spiders", SpiderMessages.tag("count", String.valueOf(cfg.maxSpiders())));
            return;
        }
        if (manager.countOwnedBy(player.getUniqueId()) >= cfg.maxSpidersPerPlayer() && !player.hasPermission("proceduralspider.admin")) {
            messages.send(player, "errors.max-player-spiders", SpiderMessages.tag("count", String.valueOf(cfg.maxSpidersPerPlayer())));
            return;
        }

        Vector eye = player.getEyeLocation().toVector();
        Vector dir = player.getEyeLocation().getDirection();
        RayTraceResult hit = MathUtil.raycastGround(player.getWorld(), eye, dir, 100.0);
        if (hit == null) {
            messages.send(player, "errors.no-surface");
            return;
        }

        Vector up = hit.getHitBlockFace() != null ? hit.getHitBlockFace().getDirection() : MathUtil.upVector();
        Vector yawDir = MathUtil.rotate(MathUtil.forwardVector(), new Quaternionf().rotationY(MathUtil.yawRadians(player.getLocation())));
        Quaternionf orient = MathUtil.snapRotationAbout(
                MathUtil.orientationFrom(up, dir, yawDir),
                up,
                MathUtil.toRadians(45f)
        );

        String preset = controlItems.readBoundPreset(item);
        if (preset == null) preset = cfg.defaultPreset();
        Double storedScale = controlItems.readBoundScale(item);
        double scale = storedScale != null ? MathUtil.clamp(storedScale, cfg.minScale(), cfg.maxScale()) : cfg.defaultScale();
        Vector hitPos = hit.getHitPosition().add(up.clone().multiply(0.55 * scale));

        SpiderInstance spawned = manager.spawnSpider(
                player.getUniqueId(), player.getWorld(), hitPos, orient,
                preset, cfg.defaultSegments(), cfg.defaultSegmentLength(), scale
        );
        controlItems.writeBoundSpiderUuid(item, spawned.id());
        Sound spawnSound = ("spider".equalsIgnoreCase(preset) || "cave_spider".equalsIgnoreCase(preset))
                ? Sound.ENTITY_SPIDER_AMBIENT : Sound.BLOCK_NETHERITE_BLOCK_PLACE;
        player.getWorld().playSound(hitPos.toLocation(player.getWorld()), spawnSound, 0.9f, 1.0f);
        messages.actionBar(player, "actionbar.spider-created");
    }

    private void handleToggleLegTool(Player player) {
        SpiderInstance spider = manager.findTargetSpider(player);
        if (spider == null) {
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1.0f, 2.0f);
            messages.send(player, "errors.no-spider");
            return;
        }
        Leg leg = spider.findAimedLeg(player);
        if (leg == null) {
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1.0f, 2.0f);
            messages.send(player, "actions.leg-not-aimed");
            return;
        }
        leg.setDisabled(!leg.isDisabled());
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_LANTERN_PLACE, 1.0f, 1.0f);
        messages.actionBar(player, leg.isDisabled() ? "actionbar.leg-disabled" : "actionbar.leg-enabled");
    }

    private void handleToggleDebugTool(Player player) {
        boolean on = manager.toggleGlobalDebug();
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1.0f, on ? 2.0f : 1.5f);
        messages.actionBar(player, on ? "actionbar.debug-on" : "actionbar.debug-off");
    }

    private void handleSwitchRendererTool(Player player) {
        SpiderInstance spider = manager.findTargetSpider(player);
        if (spider == null) {
            messages.send(player, "errors.no-spider");
            return;
        }
        boolean particles = spider.renderer().toggleParticles();
        player.getWorld().playSound(player.getLocation(),
                particles ? Sound.ENTITY_AXOLOTL_ATTACK : Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 1.0f);
        messages.actionBar(player, particles ? "actionbar.renderer-particles" : "actionbar.renderer-blocks");
    }

    private void handleToggleCloakTool(Player player) {
        SpiderInstance spider = manager.findTargetSpider(player);
        if (spider == null) {
            messages.send(player, "errors.no-spider");
            return;
        }
        boolean on = spider.cloak().toggle();
        spider.audioParticles().onCloakToggle(spider.body());
        messages.actionBar(player, on ? "actionbar.cloak-on" : "actionbar.cloak-off");
    }

    private void handleSwitchGaitTool(Player player) {
        SpiderInstance spider = manager.findTargetSpider(player);
        if (spider == null) {
            messages.send(player, "errors.no-spider");
            return;
        }
        SpiderOptions opts = spider.options();
        opts.gallop = !opts.gallop;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1.0f, 2.0f);
        messages.actionBar(player, opts.gallop ? "actionbar.gallop-mode" : "actionbar.walk-mode");
    }

    private void handleToggleGripTool(Player player) {
        SpiderInstance spider = manager.findTargetSpider(player);
        if (spider == null) {
            messages.send(player, "errors.no-spider");
            return;
        }
        boolean next = !spider.options().activeGait().grip;
        spider.options().setGrip(next);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_HONEY_BLOCK_HIT, 1.0f, 2.0f);
        messages.actionBar(player, next ? "actionbar.grip-on" : "actionbar.grip-off");
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractMountEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Pig pig)) return;
        SpiderInstance spider = manager.findByMountPig(pig);
        if (spider == null) return;

        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.SADDLE && !pig.hasSaddle()) {
            pig.getWorld().playSound(pig.getLocation(), Sound.ENTITY_PIG_SADDLE, 1.0f, 1.0f);
        } else if (hand.getType().isAir() && player.isSneaking() && spider.mount().getRider() == null) {
            pig.setSaddle(false);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!(event.getVehicle() instanceof Pig pig)) return;
        SpiderInstance spider = manager.findByMountPig(pig);
        if (spider == null) return;
        ArmorStand seat = spider.mount().seatMarker();
        if (seat == null || !seat.isValid()) return;

        event.setCancelled(true);
        seat.addPassenger(event.getEntered());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMenuClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof SpiderToolsMenuHolder holder)) return;

        // Deny by default for all GUI transfers, hotbar swaps, shift-clicks, and drags
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != top) return;

        ItemStack tool = holder.toolAtSlot(event.getRawSlot());
        if (tool == null) return;
        player.getInventory().addItem(tool);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.35f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof SpiderToolsMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        lastGestureNanos.remove(uid);
        manager.onPlayerQuit(uid);
    }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent event) {
        manager.onWorldUnload(event.getWorld());
    }

    private boolean acquireCooldown(UUID playerUuid) {
        long now = System.nanoTime();
        long minInterval = config.get().toolCooldownMs() * 1_000_000L;
        Long prev = lastGestureNanos.get(playerUuid);
        if (prev != null && (now - prev) < minInterval) {
            return false;
        }
        lastGestureNanos.put(playerUuid, now);
        return true;
    }

    public List<ItemStack> createFullToolkit() {
        SpiderControlItem.ToolType[] types = SpiderControlItem.ToolType.values();
        java.util.ArrayList<ItemStack> list = new java.util.ArrayList<>(types.length);
        for (SpiderControlItem.ToolType t : types) {
            list.add(controlItems.createTool(t));
        }
        return list;
    }
}
