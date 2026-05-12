package com.notify.model;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks the dispatch result for a single NotificationRequest
 * across all requested channels.
 */
public class NotificationResult {

    private final String requestId;
    private final String userId;
    private final Priority priority;

    // Channel -> status mapping (thread-safe)
    private final Map<NotificationChannel, ChannelResult> channelResults = new ConcurrentHashMap<>();
    private final Instant createdAt = Instant.now();

    public NotificationResult(String requestId, String userId, Priority priority) {
        this.requestId = requestId;
        this.userId = userId;
        this.priority = priority;
    }

    public void setChannelResult(NotificationChannel channel, NotificationStatus status,
                                  String detail) {
        channelResults.put(channel, new ChannelResult(status, detail, Instant.now()));
    }

    public String getRequestId() { return requestId; }
    public String getUserId() { return userId; }
    public Priority getPriority() { return priority; }
    public Map<NotificationChannel, ChannelResult> getChannelResults() { return channelResults; }
    public Instant getCreatedAt() { return createdAt; }

    public boolean isFullySuccessful() {
        return channelResults.values().stream()
                .allMatch(r -> r.getStatus() == NotificationStatus.SENT);
    }

    // ------- inner record -------
    public static class ChannelResult {
        private final NotificationStatus status;
        private final String detail;
        private final Instant processedAt;

        public ChannelResult(NotificationStatus status, String detail, Instant processedAt) {
            this.status = status;
            this.detail = detail;
            this.processedAt = processedAt;
        }

        public NotificationStatus getStatus() { return status; }
        public String getDetail() { return detail; }
        public Instant getProcessedAt() { return processedAt; }
    }
}
