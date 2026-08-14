package dev.yunseong.apilimitmvc.storage;

import java.time.Duration;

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
    void forgetsRequestsOlderThanTheWindow() {
        Duration window = Duration.ofMillis(1);
        assertThat(storage.isAllowed("a", 1, window)).isTrue();
        assertThat(storage.isAllowed("a", 1, window)).isFalse();

        // Spin rather than sleep: the wall clock always advances, so this
        // terminates in about a millisecond without making the test timing-sensitive.
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start <= window.toMillis()) {
            Thread.onSpinWait();
        }

        assertThat(storage.isAllowed("a", 1, window)).isTrue();
    }

    @Test
    void aZeroLimitBlocksEverything() {
        assertThat(storage.isAllowed("a", 0, Duration.ofMinutes(1))).isFalse();
    }
}
