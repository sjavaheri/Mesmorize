package ca.montreal.mesmorize.configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts attempts per key, such as a username or an IP address, and blocks a key once it reaches a limit. Counting
 * starts with a key's first attempt and lasts one window; when the window ends, the key starts again from zero.
 *
 * <p>Counts are kept in memory, so they reset when the application restarts and aren't shared between several
 * instances of it. At most {@value #MAX_KEYS} keys are kept, so many different keys can't fill the memory.
 */
public class AttemptLimit {

    /** The most keys kept at once. Past that, the least used keys are forgotten first */
    static final long MAX_KEYS = 100_000;

    private final int maxAttempts;
    private final Duration window;
    private final Ticker ticker;
    private final Cache<String, Window> windows;

    /**
     * @param maxAttempts how many attempts a key may make in one window
     * @param window how long a key's count lasts, from its first attempt
     */
    public AttemptLimit(int maxAttempts, Duration window) {
        this(maxAttempts, window, Ticker.systemTicker());
    }

    /** Uses the given clock, so tests can move time forward */
    AttemptLimit(int maxAttempts, Duration window, Ticker ticker) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.ticker = ticker;
        // a window only starts when its key is first added: counting more attempts doesn't extend it
        this.windows = Caffeine.newBuilder()
                .expireAfterWrite(window)
                .maximumSize(MAX_KEYS)
                .ticker(ticker)
                .build();
    }

    /**
     * Counts one attempt
     *
     * @param key who made the attempt
     */
    public void record(String key) {
        windows.get(keyOf(key), newKey -> new Window(ticker.read()))
                .attempts()
                .incrementAndGet();
    }

    /**
     * Forgets a key's attempts
     *
     * @param key the key to forget
     */
    public void reset(String key) {
        windows.invalidate(keyOf(key));
    }

    /** Forgets every key's attempts, as a restart does */
    public void clear() {
        windows.invalidateAll();
    }

    /**
     * Tells how long a key must wait before trying again
     *
     * @param key who wants to make an attempt
     * @return the time until the key's window ends if it has used all its attempts, or {@link Duration#ZERO} if it
     *     may try now
     */
    public Duration blockedFor(String key) {
        Window current = windows.getIfPresent(keyOf(key));
        if (current == null || current.attempts().get() < maxAttempts) {
            return Duration.ZERO;
        }
        Duration left = window.minusNanos(ticker.read() - current.startNanos());
        return left.isNegative() ? Duration.ZERO : left;
    }

    private static String keyOf(String key) {
        return key == null ? "" : key;
    }

    private record Window(long startNanos, AtomicInteger attempts) {

        Window(long startNanos) {
            this(startNanos, new AtomicInteger());
        }
    }
}
