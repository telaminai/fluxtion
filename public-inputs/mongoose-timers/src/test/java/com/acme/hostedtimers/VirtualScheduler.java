package com.acme.hostedtimers;

import com.telamin.mongoose.service.scheduler.SchedulerService;
import java.util.Comparator;
import java.util.PriorityQueue;

/** A single-thread test scheduler. Advancing it executes due callbacks on that same thread. */
public final class VirtualScheduler implements SchedulerService {
    private record Task(long due, long id, Runnable action) { }
    private final PriorityQueue<Task> tasks = new PriorityQueue<>(
            Comparator.comparingLong(Task::due).thenComparingLong(Task::id));
    private final Thread owner = Thread.currentThread();
    private long now;
    private long nextId;

    private void checkOwner() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Use the owner thread");
    }

    @Override
    public long scheduleAtTime(long deadline, Runnable action) {
        checkOwner();
        long id = nextId = Math.incrementExact(nextId);
        tasks.add(new Task(Math.max(now, deadline), id, action));
        return id;
    }

    @Override
    public long scheduleAfterDelay(long delayMillis, Runnable action) {
        if (delayMillis < 0) throw new IllegalArgumentException("Negative delay");
        return scheduleAtTime(Math.addExact(now, delayMillis), action);
    }

    public void advanceTo(long targetMillis) {
        checkOwner();
        if (targetMillis < now) throw new IllegalArgumentException("Time cannot go backwards");
        while (!tasks.isEmpty() && tasks.peek().due() <= targetMillis) {
            Task task = tasks.remove();
            now = task.due();
            task.action().run();
        }
        now = targetMillis;
    }

    public int pendingTasks() { checkOwner(); return tasks.size(); }
    public long milliTime() { return now; }
    public long microTime() { return Math.multiplyExact(now, 1_000); }
    public long nanoTime() { return Math.multiplyExact(now, 1_000_000); }
}
