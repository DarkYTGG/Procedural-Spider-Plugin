package com.dark.proceduralspider.scheduler;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Folia-aware scheduler abstraction over Paper's RegionScheduler, EntityScheduler,
 * GlobalRegionScheduler, and AsyncScheduler with centralized shutdown cleanup.
 */
public final class TaskSchedulerAdapter {
    private final Plugin plugin;
    private final Set<TaskHandle> activeHandles = ConcurrentHashMap.newKeySet();

    public TaskSchedulerAdapter(Plugin plugin) {
        this.plugin = plugin;
    }

    public TaskHandle runGlobalAtFixedRate(long initialDelayTicks, long periodTicks, Consumer<TaskHandle> task) {
        TaskHandle handle = new TaskHandle();
        activeHandles.add(handle);
        long delay = Math.max(1L, initialDelayTicks);
        long period = Math.max(1L, periodTicks);
        ScheduledTask st = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, scheduled -> {
            if (handle.isCancelled()) {
                scheduled.cancel();
                activeHandles.remove(handle);
                return;
            }
            task.accept(handle);
        }, delay, period);
        handle.bind(st);
        return handle;
    }

    public TaskHandle runRegion(Location location, Runnable runnable) {
        TaskHandle handle = new TaskHandle();
        if (location == null || location.getWorld() == null) {
            handle.cancel();
            return handle;
        }
        activeHandles.add(handle);
        ScheduledTask st = Bukkit.getRegionScheduler().run(plugin, location, scheduled -> {
            try {
                if (!handle.isCancelled()) {
                    runnable.run();
                }
            } finally {
                activeHandles.remove(handle);
            }
        });
        handle.bind(st);
        return handle;
    }

    public TaskHandle runRegionDelayed(Location location, long delayTicks, Runnable runnable) {
        TaskHandle handle = new TaskHandle();
        if (location == null || location.getWorld() == null) {
            handle.cancel();
            return handle;
        }
        if (delayTicks <= 0L) {
            return runRegion(location, runnable);
        }
        activeHandles.add(handle);
        ScheduledTask st = Bukkit.getRegionScheduler().runDelayed(plugin, location, scheduled -> {
            try {
                if (!handle.isCancelled()) {
                    runnable.run();
                }
            } finally {
                activeHandles.remove(handle);
            }
        }, delayTicks);
        handle.bind(st);
        return handle;
    }

    public TaskHandle runRegionAtFixedRate(World world, int chunkX, int chunkZ, long delayTicks, long periodTicks, Consumer<TaskHandle> task) {
        TaskHandle handle = new TaskHandle();
        if (world == null) {
            handle.cancel();
            return handle;
        }
        activeHandles.add(handle);
        long delay = Math.max(1L, delayTicks);
        long period = Math.max(1L, periodTicks);
        ScheduledTask st = Bukkit.getRegionScheduler().runAtFixedRate(plugin, world, chunkX, chunkZ, scheduled -> {
            if (handle.isCancelled()) {
                scheduled.cancel();
                activeHandles.remove(handle);
                return;
            }
            task.accept(handle);
        }, delay, period);
        handle.bind(st);
        return handle;
    }

    public TaskHandle runEntity(Entity entity, Runnable runnable) {
        TaskHandle handle = new TaskHandle();
        if (entity == null || !entity.isValid()) {
            handle.cancel();
            return handle;
        }
        activeHandles.add(handle);
        ScheduledTask st = entity.getScheduler().run(plugin, scheduled -> {
            try {
                if (!handle.isCancelled() && entity.isValid()) {
                    runnable.run();
                }
            } finally {
                activeHandles.remove(handle);
            }
        }, () -> activeHandles.remove(handle));
        if (st == null) {
            activeHandles.remove(handle);
            handle.cancel();
        } else {
            handle.bind(st);
        }
        return handle;
    }

    public void runAsync(Runnable runnable) {
        Bukkit.getAsyncScheduler().runNow(plugin, scheduled -> runnable.run());
    }

    public void cancelAll() {
        for (TaskHandle handle : activeHandles) {
            handle.cancel();
        }
        activeHandles.clear();
        Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
        Bukkit.getAsyncScheduler().cancelTasks(plugin);
    }
}
