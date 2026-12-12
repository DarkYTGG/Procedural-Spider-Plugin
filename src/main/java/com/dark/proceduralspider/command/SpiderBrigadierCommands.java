package com.dark.proceduralspider.command;

import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.config.SpiderMessages;
import com.dark.proceduralspider.item.SpiderControlItem;
import com.dark.proceduralspider.item.SpiderInteractionListener;
import com.dark.proceduralspider.item.SpiderToolsMenuHolder;
import com.dark.proceduralspider.math.MathUtil;
import com.dark.proceduralspider.model.AnimatedPalette;
import com.dark.proceduralspider.model.SpiderPresets;
import com.dark.proceduralspider.spider.SpiderInstance;
import com.dark.proceduralspider.spider.SpiderManager;
import com.dark.proceduralspider.spider.SpiderOptions;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Modern Paper 26.3 Brigadier command registration (/spider, alias /arana).
 * Zero legacy CommandExecutor/TabCompleter code; all suggestions are non-blocking.
 */
public final class SpiderBrigadierCommands {
    private static final String PERM_USE = "proceduralspider.use";
    private static final String PERM_ADMIN = "proceduralspider.admin";

    private final Plugin plugin;
    private final SpiderConfig config;
    private final SpiderMessages messages;
    private final SpiderControlItem controlItems;
    private final SpiderInteractionListener interactionListener;
    private final SpiderManager manager;

    public SpiderBrigadierCommands(
            Plugin plugin,
            SpiderConfig config,
            SpiderMessages messages,
            SpiderControlItem controlItems,
            SpiderInteractionListener interactionListener,
            SpiderManager manager
    ) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.controlItems = controlItems;
        this.interactionListener = interactionListener;
        this.manager = manager;
    }

    public void register() {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            LiteralCommandNode<CommandSourceStack> root = buildTree().build();
            event.registrar().register(root, "Control procedural 3D IK spiders", List.of("arana", "spiderik"));
        });
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildTree() {
        return Commands.literal("spider")
                .requires(src -> src.getSender().hasPermission(PERM_USE))
                .executes(ctx -> {
                    messages.send(ctx.getSource().getSender(), "actions.usage");
                    return 1;
                })
                .then(spawnNode())
                .then(itemsNode())
                .then(kitNode())
                .then(presetNode())
                .then(modelNode())
                .then(paletteNode())
                .then(scaleNode())
                .then(gaitNode())
                .then(gripNode())
                .then(rappelNode())
                .then(cloakNode())
                .then(debugNode())
                .then(splayNode())
                .then(removeNode())
                .then(clearNode())
                .then(statusNode())
                .then(reloadNode());
    }

    private LiteralArgumentBuilder<CommandSourceStack> spawnNode() {
        return Commands.literal("spawn")
                .executes(ctx -> executeSpawn(ctx.getSource().getSender(), config.get().defaultPreset(), config.get().defaultScale()))
                .then(Commands.argument("preset", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, SpiderPresets.PRESET_NAMES))
                        .executes(ctx -> executeSpawn(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "preset"), config.get().defaultScale()))
                        .then(Commands.argument("scale", DoubleArgumentType.doubleArg(0.1, 10.0))
                                .executes(ctx -> executeSpawn(ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "preset"),
                                        DoubleArgumentType.getDouble(ctx, "scale")))));
    }

    private int executeSpawn(CommandSender sender, String preset, double scale) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "errors.player-only");
            return 0;
        }
        SpiderConfig.Snapshot cfg = config.get();
        if (!SpiderPresets.PRESET_NAMES.contains(preset.toLowerCase(Locale.ROOT))) {
            messages.send(player, "errors.invalid-preset", SpiderMessages.tag("preset", preset));
            return 0;
        }
        if (scale < cfg.minScale() || scale > cfg.maxScale()) {
            messages.send(player, "errors.invalid-scale", SpiderMessages.tag("value", cfg.minScale() + ".." + cfg.maxScale()));
            return 0;
        }
        if (manager.activeCount() >= cfg.maxSpiders()) {
            messages.send(player, "errors.max-spiders", SpiderMessages.tag("count", String.valueOf(cfg.maxSpiders())));
            return 0;
        }
        if (manager.countOwnedBy(player.getUniqueId()) >= cfg.maxSpidersPerPlayer() && !player.hasPermission(PERM_ADMIN)) {
            messages.send(player, "errors.max-player-spiders", SpiderMessages.tag("count", String.valueOf(cfg.maxSpidersPerPlayer())));
            return 0;
        }

        Vector eye = player.getEyeLocation().toVector();
        Vector dir = player.getEyeLocation().getDirection();
        RayTraceResult hit = MathUtil.raycastGround(player.getWorld(), eye, dir, 100.0);
        Vector spawnPos;
        Vector up;
        if (hit != null) {
            up = hit.getHitBlockFace() != null ? hit.getHitBlockFace().getDirection() : MathUtil.upVector();
            spawnPos = hit.getHitPosition().add(up.clone().multiply(0.55 * scale));
        } else {
            spawnPos = player.getLocation().toVector().add(dir.clone().setY(0.0).normalize().multiply(4.0));
            up = MathUtil.upVector();
        }

        Vector yawDir = MathUtil.rotate(MathUtil.forwardVector(), new Quaternionf().rotationY(MathUtil.yawRadians(player.getLocation())));
        Quaternionf orient = MathUtil.snapRotationAbout(MathUtil.orientationFrom(up, dir, yawDir), up, MathUtil.toRadians(45f));

        manager.spawnSpider(player.getUniqueId(), player.getWorld(), spawnPos, orient, preset, cfg.defaultSegments(), cfg.defaultSegmentLength(), scale);
        Sound spawnSound = ("spider".equalsIgnoreCase(preset) || "cave_spider".equalsIgnoreCase(preset))
                ? Sound.ENTITY_SPIDER_AMBIENT : Sound.BLOCK_NETHERITE_BLOCK_PLACE;
        player.getWorld().playSound(spawnPos.toLocation(player.getWorld()), spawnSound, 0.9f, 1.0f);
        messages.send(player, "actions.spawned",
                SpiderMessages.tag("preset", preset.toLowerCase(Locale.ROOT)),
                SpiderMessages.tag("scale", String.format(Locale.US, "%.2f", scale)));
        return 1;
    }

    private LiteralArgumentBuilder<CommandSourceStack> itemsNode() {
        return Commands.literal("items")
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                        messages.send(ctx.getSource().getSender(), "errors.player-only");
                        return 0;
                    }
                    player.openInventory(new SpiderToolsMenuHolder(controlItems).getInventory());
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> kitNode() {
        return Commands.literal("kit")
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                        messages.send(ctx.getSource().getSender(), "errors.player-only");
                        return 0;
                    }
                    for (ItemStack tool : interactionListener.createFullToolkit()) {
                        player.getInventory().addItem(tool);
                    }
                    messages.send(player, "actions.kit-given");
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> presetNode() {
        return Commands.literal("preset")
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, SpiderPresets.PRESET_NAMES))
                        .executes(ctx -> executePreset(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "name"), config.get().defaultSegments(), config.get().defaultSegmentLength()))
                        .then(Commands.argument("segments", IntegerArgumentType.integer(2, 6))
                                .executes(ctx -> executePreset(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "name"),
                                        IntegerArgumentType.getInteger(ctx, "segments"), config.get().defaultSegmentLength()))
                                .then(Commands.argument("length", DoubleArgumentType.doubleArg(0.3, 3.0))
                                        .executes(ctx -> executePreset(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "name"),
                                                IntegerArgumentType.getInteger(ctx, "segments"), DoubleArgumentType.getDouble(ctx, "length"))))));
    }

    private int executePreset(CommandSender sender, String name, int segments, double length) {
        SpiderInstance spider = resolveSpider(sender);
        if (spider == null) return 0;

        SpiderOptions next = SpiderPresets.create(name, segments, length);
        if (next == null) {
            messages.send(sender, "errors.invalid-preset", SpiderMessages.tag("preset", name));
            return 0;
        }
        next.rescaleTo(spider.options().bodyPlan.scale);
        next.gallop = spider.options().gallop;
        next.setGrip(spider.options().activeGait().grip);
        spider.replaceOptions(next);
        messages.send(sender, "actions.preset-changed",
                SpiderMessages.tag("preset", next.presetName),
                SpiderMessages.tag("value", segments + " seg x " + String.format(Locale.US, "%.2f", length)));
        return 1;
    }

    private LiteralArgumentBuilder<CommandSourceStack> modelNode() {
        return Commands.literal("model")
                .then(Commands.literal("torso")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, List.of("spider", "cave_spider", "flat", "boxy", "stealth", "none")))
                                .executes(ctx -> {
                                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                                    if (spider == null) return 0;
                                    String name = StringArgumentType.getString(ctx, "name");
                                    if (!SpiderPresets.applyTorsoModel(spider.options().bodyPlan, name)) {
                                        messages.send(ctx.getSource().getSender(), "errors.invalid-model", SpiderMessages.tag("value", name));
                                        return 0;
                                    }
                                    messages.send(ctx.getSource().getSender(), "actions.model-changed", SpiderMessages.tag("value", "torso:" + name));
                                    return 1;
                                })))
                .then(Commands.literal("leg")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, List.of("spider", "cave_spider", "bot", "line", "empty")))
                                .executes(ctx -> {
                                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                                    if (spider == null) return 0;
                                    String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
                                    switch (name) {
                                        case "spider" -> SpiderPresets.applySpiderLegModel(spider.options().bodyPlan, false);
                                        case "cave_spider" -> SpiderPresets.applySpiderLegModel(spider.options().bodyPlan, true);
                                        case "bot" -> SpiderPresets.applyBotLegModel(spider.options().bodyPlan);
                                        case "line" -> SpiderPresets.applyLineLegModel(spider.options().bodyPlan, Material.NETHERITE_BLOCK.createBlockData());
                                        case "empty" -> SpiderPresets.applyEmptyLegModel(spider.options().bodyPlan);
                                        default -> {
                                            messages.send(ctx.getSource().getSender(), "errors.invalid-model", SpiderMessages.tag("value", name));
                                            return 0;
                                        }
                                    }
                                    messages.send(ctx.getSource().getSender(), "actions.model-changed", SpiderMessages.tag("value", "leg:" + name));
                                    return 1;
                                })));
    }

    private LiteralArgumentBuilder<CommandSourceStack> paletteNode() {
        return Commands.literal("palette")
                .then(Commands.argument("part", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, List.of("eye", "lights")))
                        .then(Commands.argument("color", StringArgumentType.word())
                                .suggests((ctx, b) -> suggest(b, List.of("cyan", "red")))
                                .executes(ctx -> {
                                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                                    if (spider == null) return 0;
                                    String part = StringArgumentType.getString(ctx, "part").toLowerCase(Locale.ROOT);
                                    String color = StringArgumentType.getString(ctx, "color").toLowerCase(Locale.ROOT);
                                    boolean red = "red".equals(color);
                                    if ("eye".equals(part)) {
                                        spider.options().bodyPlan.eyePalette = red ? AnimatedPalette.Preset.RED_EYES : AnimatedPalette.Preset.CYAN_EYES;
                                    } else if ("lights".equals(part)) {
                                        spider.options().bodyPlan.blinkingPalette = red ? AnimatedPalette.Preset.RED_BLINKING_LIGHTS : AnimatedPalette.Preset.CYAN_BLINKING_LIGHTS;
                                    } else {
                                        messages.send(ctx.getSource().getSender(), "errors.invalid-model", SpiderMessages.tag("value", part));
                                        return 0;
                                    }
                                    messages.send(ctx.getSource().getSender(), "actions.palette-changed",
                                            SpiderMessages.tag("mode", part),
                                            SpiderMessages.tag("value", red ? "red" : "cyan"));
                                    return 1;
                                })));
    }

    private LiteralArgumentBuilder<CommandSourceStack> scaleNode() {
        return Commands.literal("scale")
                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.1, 10.0))
                        .executes(ctx -> {
                            CommandSender sender = ctx.getSource().getSender();
                            SpiderInstance spider = resolveSpider(sender);
                            if (spider == null) return 0;
                            double val = DoubleArgumentType.getDouble(ctx, "value");
                            SpiderConfig.Snapshot cfg = config.get();
                            if (val < cfg.minScale() || val > cfg.maxScale()) {
                                messages.send(sender, "errors.invalid-scale", SpiderMessages.tag("value", cfg.minScale() + ".." + cfg.maxScale()));
                                return 0;
                            }
                            spider.options().rescaleTo(val);
                            spider.body().invalidateBodyPlan();
                            messages.send(sender, "actions.scale-changed", SpiderMessages.tag("scale", String.format(Locale.US, "%.2f", val)));
                            return 1;
                        }));
    }

    private LiteralArgumentBuilder<CommandSourceStack> gaitNode() {
        return Commands.literal("gait")
                .then(Commands.argument("mode", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, List.of("walk", "gallop")))
                        .executes(ctx -> {
                            SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                            if (spider == null) return 0;
                            boolean gallop = "gallop".equalsIgnoreCase(StringArgumentType.getString(ctx, "mode"));
                            spider.options().gallop = gallop;
                            messages.send(ctx.getSource().getSender(), "actions.gait-changed",
                                    SpiderMessages.tag("mode", gallop ? "GALOPE" : "CAMINAR"));
                            return 1;
                        }));
    }

    private LiteralArgumentBuilder<CommandSourceStack> gripNode() {
        return Commands.literal("grip")
                .then(Commands.argument("state", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, List.of("on", "off")))
                        .executes(ctx -> {
                            SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                            if (spider == null) return 0;
                            boolean on = "on".equalsIgnoreCase(StringArgumentType.getString(ctx, "state"));
                            spider.options().setGrip(on);
                            messages.send(ctx.getSource().getSender(), "actions.grip-changed",
                                    SpiderMessages.tag("mode", on ? "ACTIVADO" : "DESACTIVADO"));
                            return 1;
                        }));
    }

    private LiteralArgumentBuilder<CommandSourceStack> rappelNode() {
        return Commands.literal("rappel")
                .executes(ctx -> {
                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                    if (spider == null) return 0;
                    if (!spider.triggerManualRappel()) {
                        messages.send(ctx.getSource().getSender(), "errors.rappel-unavailable");
                        return 0;
                    }
                    messages.send(ctx.getSource().getSender(), "actions.rappel-started");
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> cloakNode() {
        return Commands.literal("cloak")
                .then(Commands.argument("state", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, List.of("on", "off", "break")))
                        .executes(ctx -> {
                            SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                            if (spider == null) return 0;
                            String st = StringArgumentType.getString(ctx, "state").toLowerCase(Locale.ROOT);
                            if ("break".equals(st)) {
                                spider.audioParticles().onCloakDamage(spider.body());
                                spider.cloak().breakCloak();
                                messages.send(ctx.getSource().getSender(), "actions.cloak-broken");
                            } else {
                                boolean on = "on".equals(st);
                                spider.cloak().setActive(on);
                                spider.audioParticles().onCloakToggle(spider.body());
                                messages.send(ctx.getSource().getSender(), "actions.cloak-changed",
                                        SpiderMessages.tag("mode", on ? "ACTIVADO" : "DESACTIVADO"));
                            }
                            return 1;
                        }));
    }

    private LiteralArgumentBuilder<CommandSourceStack> debugNode() {
        return Commands.literal("debug")
                .executes(ctx -> {
                    boolean on = manager.toggleGlobalDebug();
                    messages.send(ctx.getSource().getSender(), "actions.debug-changed",
                            SpiderMessages.tag("mode", on ? "ACTIVADO" : "DESACTIVADO"));
                    return 1;
                })
                .then(Commands.argument("state", StringArgumentType.word())
                        .suggests((ctx, b) -> suggest(b, List.of("on", "off")))
                        .executes(ctx -> {
                            boolean on = "on".equalsIgnoreCase(StringArgumentType.getString(ctx, "state"));
                            manager.setGlobalDebug(on);
                            messages.send(ctx.getSource().getSender(), "actions.debug-changed",
                                    SpiderMessages.tag("mode", on ? "ACTIVADO" : "DESACTIVADO"));
                            return 1;
                        }));
    }

    private LiteralArgumentBuilder<CommandSourceStack> splayNode() {
        return Commands.literal("splay")
                .executes(ctx -> {
                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                    if (spider == null) return 0;
                    manager.triggerSplay(spider);
                    messages.send(ctx.getSource().getSender(), "actions.splay-triggered");
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> removeNode() {
        return Commands.literal("remove")
                .executes(ctx -> {
                    SpiderInstance spider = resolveSpider(ctx.getSource().getSender());
                    if (spider == null) return 0;
                    manager.removeSpider(spider.id());
                    messages.send(ctx.getSource().getSender(), "actions.removed");
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> clearNode() {
        return Commands.literal("clear")
                .requires(src -> src.getSender().hasPermission(PERM_ADMIN))
                .executes(ctx -> {
                    int count = manager.clearAllSpiders();
                    messages.send(ctx.getSource().getSender(), "actions.cleared",
                            SpiderMessages.tag("count", String.valueOf(count)));
                    return count;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> statusNode() {
        return Commands.literal("status")
                .executes(ctx -> {
                    messages.send(ctx.getSource().getSender(), "actions.status",
                            SpiderMessages.tag("count", String.valueOf(manager.activeCount())),
                            SpiderMessages.tag("value", String.valueOf(config.get().maxSpiders())),
                            SpiderMessages.tag("mode", manager.isGlobalDebug() ? "ON" : "OFF"));
                    return 1;
                });
    }

    private LiteralArgumentBuilder<CommandSourceStack> reloadNode() {
        return Commands.literal("reload")
                .requires(src -> src.getSender().hasPermission(PERM_ADMIN))
                .executes(ctx -> {
                    SpiderConfig.ReloadResult cfgRes = config.reload(plugin);
                    if (!cfgRes.success()) {
                        messages.send(ctx.getSource().getSender(), "errors.reload-failed", SpiderMessages.tag("value", cfgRes.detail()));
                        return 0;
                    }
                    SpiderConfig.ReloadResult msgRes = messages.reload(plugin);
                    if (!msgRes.success()) {
                        messages.send(ctx.getSource().getSender(), "errors.reload-failed", SpiderMessages.tag("value", msgRes.detail()));
                        return 0;
                    }
                    messages.send(ctx.getSource().getSender(), "actions.reloaded");
                    return 1;
                });
    }

    private SpiderInstance resolveSpider(CommandSender sender) {
        SpiderInstance spider = manager.findTargetSpider(sender instanceof Player p ? p : null);
        if (spider == null) {
            messages.send(sender, "errors.no-spider");
        }
        return spider;
    }

    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, List<String> options) {
        String rem = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String opt : options) {
            if (opt.toLowerCase(Locale.ROOT).startsWith(rem)) {
                builder.suggest(opt);
            }
        }
        return builder.buildFuture();
    }
}
