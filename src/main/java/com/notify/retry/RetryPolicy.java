package com.notify.retry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;


@Component
public class RetryPolicy {

    private static final Logger log = LoggerFactory.getLogger(RetryPolicy.class);

    private final long baseDelayMs;
    private final long maxDelayMs;

    public RetryPolicy() {
        this(500, 8_000);   // 500 ms base, 8 s cap
    }

    public RetryPolicy(long baseDelayMs, long maxDelayMs) {
        this.baseDelayMs = baseDelayMs;
        this.maxDelayMs  = maxDelayMs;
    }

    /**
     * Block the calling thread for the back-off duration.
     *
     * @param attempt 1-based attempt number that just failed
     */
    public void backOff(int attempt) {
        long delay = computeDelay(attempt);
        log.debug("Retry back-off {}ms (attempt {})", delay, attempt);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Returns the back-off delay without sleeping.
     * Useful for metrics / testing.
     */
    public long computeDelay(int attempt) {
        long exponential = (long) (baseDelayMs * Math.pow(2, attempt - 1));
        long capped = Math.min(exponential, maxDelayMs);
        long jitter  = ThreadLocalRandom.current().nextLong(baseDelayMs);
        return capped + jitter;
    }
}
