package com.notify.model;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Internal envelope that wraps a NotificationRequest for a specific channel.
 * Tracks retry attempts in a thread-safe manner.
 */
public class NotificationTask {

    public static final int MAX_RETRIES = 3;

    private final NotificationRequest request;
    private final NotificationChannel channel;
    private final AtomicInteger attemptCount = new AtomicInteger(0);

    public NotificationTask(NotificationRequest request, NotificationChannel channel) {
        this.request = request;
        this.channel = channel;
    }

    public NotificationRequest getRequest() { return request; }
    public NotificationChannel getChannel() { return channel; }

    /** Increment and return the new attempt number (1-based). */
    public int incrementAndGetAttempt() { return attemptCount.incrementAndGet(); }

    public int getAttemptCount() { return attemptCount.get(); }

    public boolean canRetry() { return attemptCount.get() < MAX_RETRIES; }

    @Override
    public String toString() {
        return "NotificationTask{requestId='" + request.getRequestId() +
               "', channel=" + channel +
               ", attempt=" + attemptCount.get() + '}';
    }
}
