package com.dark.proceduralspider.scheduler;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe, idempotent task handle supporting deferred cancellation before scheduler binding.
 */
public final class TaskHandle {
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicReference<ScheduledTask> delegate = new AtomicReference<>();

    public void bind(ScheduledTask task) {
        if (task == null) return;
        delegate.set(task);
        if (cancelled.get()) {
            task.cancel();
        }
    }

    public void cancel() {
        cancelled.set(true);
        ScheduledTask task = delegate.getAndSet(null);
        if (task != null) {
            task.cancel();
        }
    }

    public boolean isCancelled() {
        ScheduledTask task = delegate.get();
        return cancelled.get() || (task != null && task.isCancelled());
    }
}
