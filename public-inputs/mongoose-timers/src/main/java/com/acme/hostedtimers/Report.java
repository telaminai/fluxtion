package com.acme.hostedtimers;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The host reads completed results through this thread-safe service. */
public final class Report implements Results {
    private final Map<String, Integer> counts = new TreeMap<>();
    private final Map<String, String> threads = new TreeMap<>();
    private final CountDownLatch finished = new CountDownLatch(3);

    public synchronized void completed(String name, int count, String thread) {
        boolean first = !counts.containsKey(name);
        counts.put(name, count);
        threads.put(name, thread);
        if (first) finished.countDown();
    }

    public void await() throws InterruptedException {
        if (!finished.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Timer demonstration did not finish");
    }
    public synchronized Map<String, Integer> counts() { return new TreeMap<>(counts); }
    public synchronized Map<String, String> threads() { return new TreeMap<>(threads); }
}
