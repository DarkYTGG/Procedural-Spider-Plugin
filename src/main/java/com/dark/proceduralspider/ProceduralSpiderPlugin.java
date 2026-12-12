package com.dark.proceduralspider;

import com.dark.proceduralspider.command.SpiderBrigadierCommands;
import com.dark.proceduralspider.config.SpiderConfig;
import com.dark.proceduralspider.config.SpiderMessages;
import com.dark.proceduralspider.item.SpiderControlItem;
import com.dark.proceduralspider.item.SpiderInteractionListener;
import com.dark.proceduralspider.math.BlockColorPalette;
import com.dark.proceduralspider.scheduler.TaskSchedulerAdapter;
import com.dark.proceduralspider.spider.SpiderManager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ProceduralSpider — Production-grade Paper/Folia 26.3 plugin for procedurally animated
 * multi-legged BlockDisplay spiders with 3D Damped Least Squares IK, adaptive gait,
 * wall/ceiling climbing grip, perceptual OKLab optical camouflage, and rideable WASD controls.
 */
public final class ProceduralSpiderPlugin extends JavaPlugin {
    private SpiderConfig spiderConfig;
    private SpiderMessages spiderMessages;
    private TaskSchedulerAdapter scheduler;
    private SpiderManager spiderManager;
    private boolean initialized = false;

    @Override
    public void onEnable() {
        if (initialized) return;
        initialized = true;

        this.spiderConfig = new SpiderConfig();
        SpiderConfig.ReloadResult cfgRes = spiderConfig.reload(this);
        if (!cfgRes.success()) {
            getLogger().warning("config.yml fallback to defaults: " + cfgRes.detail());
        }

        this.spiderMessages = new SpiderMessages();
        SpiderConfig.ReloadResult msgRes = spiderMessages.reload(this);
        if (!msgRes.success()) {
            getLogger().warning("messages.yml fallback to defaults: " + msgRes.detail());
        }

        this.scheduler = new TaskSchedulerAdapter(this);
        BlockColorPalette palette = BlockColorPalette.loadDefault();
        getLogger().info("Loaded " + palette.entryCount() + " OKLab block color entries for optical cloak.");

        SpiderControlItem controlItems = new SpiderControlItem(this);
        this.spiderManager = new SpiderManager(this, spiderConfig, scheduler, palette, controlItems);

        SpiderInteractionListener listener = new SpiderInteractionListener(spiderConfig, spiderMessages, controlItems, spiderManager);
        getServer().getPluginManager().registerEvents(listener, this);

        new SpiderBrigadierCommands(this, spiderConfig, spiderMessages, controlItems, listener, spiderManager).register();
        this.spiderManager.start();

        getLogger().info("ProceduralSpider enabled (Paper/Folia 26.3, Brigadier /spider & /arana ready).");
    }

    @Override
    public void onDisable() {
        if (!initialized) return;
        initialized = false;

        if (spiderManager != null) {
            spiderManager.shutdown();
            spiderManager = null;
        }
        if (scheduler != null) {
            scheduler.cancelAll();
            scheduler = null;
        }
        getLogger().info("ProceduralSpider disabled cleanly (all managed displays and tasks removed).");
    }
}
