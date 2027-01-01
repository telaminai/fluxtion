package com.acme.timers;

import com.telamin.fluxtion.runtime.time.SchedulerService;
import java.util.concurrent.Callable;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The host's one owner thread executes both processor calls and timer callbacks. */
public final class OwnerScheduler implements SchedulerService, AutoCloseable {
    private final ScheduledThreadPoolExecutor executor;
    private volatile Thread owner;
    private long nextId;

    public OwnerScheduler() {
        executor = new ScheduledThreadPoolExecutor(1, task -> {
            owner = new Thread(task, "timer-owner");
            return owner;
        });
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
    }

    public <T> T call(Callable<T> action) throws Exception {
        if (Thread.currentThread() == owner) return action.call();
        return executor.submit(action).get(5, TimeUnit.SECONDS);
    }

    private void checkOwner() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Use call() to enter the owner thread");
    }

    @Override
    public long scheduleAfterDelay(long delayMillis, Runnable action) {
        checkOwner();
        if (delayMillis < 0) throw new IllegalArgumentException("Negative delay");
        executor.schedule(action, delayMillis, TimeUnit.MILLISECONDS);
        return nextId = Math.incrementExact(nextId);
    }

    @Override
    public long scheduleAtTime(long epochMillis, Runnable action) {
        return scheduleAfterDelay(Math.max(0, Math.subtractExact(epochMillis, milliTime())), action);
    }

    public long milliTime() { return System.currentTimeMillis(); }
    public long microTime() { return Math.multiplyExact(milliTime(), 1_000); }
    public long nanoTime() { return Math.multiplyExact(milliTime(), 1_000_000); }

    @Override
    public void close() throws InterruptedException {
        if (Thread.currentThread() == owner) throw new IllegalStateException("Close from the host thread");
        executor.shutdown();
        if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
            executor.shutdownNow();
            throw new IllegalStateException("Owner thread did not finish");
        }
    }
}
