package dev.yunseong.apilimitmvc.storage;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimitStorageTest {

    private final InMemoryRateLimitStorage<String> storage = new InMemoryRateLimitStorage<>();

    @Test
    void allowsUpToTheLimitAndThenStops() {
        Duration window = Duration.ofMinutes(1);

        assertThat(storage.isAllowed("a", 2, window)).isTrue();
        assertThat(storage.isAllowed("a", 2, window)).isTrue();
        assertThat(storage.isAllowed("a", 2, window)).isFalse();
    }

    @Test
    void countsEachKeySeparately() {
        Duration window = Duration.ofMinutes(1);
        storage.isAllowed("a", 1, window);

        assertThat(storage.isAllowed("b", 1, window)).isTrue();
        assertThat(storage.isAllowed("a", 1, window)).isFalse();
    }

    @Test
    void countsOnlyAllowedRequestsInTheLastMinute() {
        var now = new AtomicLong();
        var limiter = new InMemoryRateLimitStorage<String>(now::get);
        var minute = Duration.ofMinutes(1);
        long[] times = {0, 50, 55, 60, 61, 62, 110, 111};
        boolean[] expected = {true, true, false, false, true, false, false, true};
        for (int i = 0; i < times.length; i++) {
            now.set(times[i] * 1000);
            assertThat(limiter.isAllowed("a", 2, minute)).as("second %d", times[i]).isEqualTo(expected[i]);
        }
    }

    @Test
    void cleanupPreservesActiveWindowsOfDifferentLengths() {
        var now = new AtomicLong();
        var limiter = new InMemoryRateLimitStorage<String>(now::get);
        var day = Duration.ofDays(1);
        var minute = Duration.ofMinutes(1);
        assertThat(limiter.isAllowed("a", 1, day)).isTrue();
        assertThat(limiter.isAllowed("a", 1, minute)).isTrue();
        now.set(Duration.ofHours(2).toMillis());
        limiter.clearOldEntries();
        assertThat(limiter.isAllowed("a", 1, day)).isFalse();
        assertThat(limiter.isAllowed("a", 1, minute)).isTrue();
    }

    @Test
    void concurrentRequestsShareOneLimit() {
        var limiter = new InMemoryRateLimitStorage<String>(() -> 0L);
        long accepted = IntStream.range(0, 200).parallel()
                .filter(i -> limiter.isAllowed("a", 10, Duration.ofMinutes(1))).count();
        assertThat(accepted).isEqualTo(10);
    }

    @Test
    void aZeroLimitBlocksEverything() {
        assertThat(storage.isAllowed("a", 0, Duration.ofMinutes(1))).isFalse();
    }
}
