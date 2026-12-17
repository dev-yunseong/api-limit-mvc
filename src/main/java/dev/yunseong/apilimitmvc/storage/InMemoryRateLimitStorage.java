package dev.yunseong.apilimitmvc.storage;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.springframework.scheduling.annotation.Scheduled;

public class InMemoryRateLimitStorage<T> implements RateLimitStorage<T> {

    private record WindowKey<T>(T key, long durationMillis) {}

    private final ConcurrentHashMap<WindowKey<T>, ArrayDeque<Long>> storage = new ConcurrentHashMap<>();
    private final LongSupplier nowMillis;

    public InMemoryRateLimitStorage() {
        this(() -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
    }

    InMemoryRateLimitStorage(LongSupplier nowMillis) {
        this.nowMillis = nowMillis;
    }

    @Override
    public boolean isAllowed(T key, int limit, Duration duration) {
        if (limit <= 0) return false;

        var window = new WindowKey<>(key, duration.toMillis());
        boolean[] allowed = {false};
        storage.compute(window, (k, existing) -> {
            var timestamps = existing == null ? new ArrayDeque<Long>() : existing;
            long now = nowMillis.getAsLong();
            while (!timestamps.isEmpty() && now - timestamps.getFirst() > k.durationMillis()) {
                timestamps.removeFirst();
            }
            if (timestamps.size() < limit) {
                timestamps.addLast(now);
                allowed[0] = true;
            }
            return timestamps;
        });
        return allowed[0];
    }

    @Scheduled(fixedRate = 1000 * 60 * 10)
    public void clearOldEntries() {
        storage.keySet().forEach(key -> storage.computeIfPresent(key, (k, timestamps) ->
                nowMillis.getAsLong() - timestamps.getLast() > k.durationMillis() ? null : timestamps));
    }
}
