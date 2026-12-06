package ca.montreal.mesmorize.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/**
 * Tests counting attempts in fixed windows, with a clock the tests move forward
 */
public class AttemptLimitTests {

    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final AtomicLong nanos = new AtomicLong();
    private final AttemptLimit limit = new AttemptLimit(3, WINDOW, nanos::get);

    private void advance(Duration duration) {
        nanos.addAndGet(duration.toNanos());
    }

    private void record(String key, int times) {
        for (int i = 0; i < times; i++) {
            limit.record(key);
        }
    }

    @Test
    public void keysUnderTheLimitAreNotBlocked() {
        record("key", 2);

        assertEquals(Duration.ZERO, limit.blockedFor("key"));
    }

    @Test
    public void aKeyAtTheLimitIsBlockedUntilItsWindowEnds() {
        record("key", 2);
        advance(Duration.ofMinutes(5));
        limit.record("key");

        // the window started with the first attempt, 5 minutes ago
        assertEquals(Duration.ofMinutes(10), limit.blockedFor("key"));

        advance(Duration.ofMinutes(10));
        assertEquals(Duration.ZERO, limit.blockedFor("key"));
    }

    @Test
    public void moreAttemptsDoNotExtendTheWindow() {
        record("key", 3);
        advance(Duration.ofMinutes(14));
        record("key", 5);

        assertEquals(Duration.ofMinutes(1), limit.blockedFor("key"));
    }

    @Test
    public void attemptsStartFromZeroInTheNextWindow() {
        record("key", 2);
        advance(WINDOW);
        record("key", 2);

        assertEquals(Duration.ZERO, limit.blockedFor("key"));
    }

    @Test
    public void keysAreCountedSeparately() {
        record("blocked", 3);

        assertEquals(Duration.ZERO, limit.blockedFor("other"));
    }

    @Test
    public void resetForgetsAKey() {
        record("key", 3);
        limit.reset("key");

        assertEquals(Duration.ZERO, limit.blockedFor("key"));
    }

    @Test
    public void aMissingKeyIsCountedAsEmpty() {
        record(null, 3);

        assertEquals(WINDOW, limit.blockedFor(""));
    }
}
