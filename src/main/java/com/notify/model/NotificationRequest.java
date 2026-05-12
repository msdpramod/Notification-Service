package com.notify.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class NotificationRequest {

    private final String requestId;

    @NotBlank(message = "userId must not be blank")
    private String userId;

    @NotBlank(message = "message must not be blank")
    private String message;

    @NotEmpty(message = "At least one channel must be specified")
    private List<NotificationChannel> channels;

    @NotNull(message = "priority must not be null")
    private Priority priority;

    private final Instant createdAt;

    // Default constructor for Jackson deserialization
    public NotificationRequest() {
        this.requestId = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public NotificationRequest(String userId, String message,
                                List<NotificationChannel> channels, Priority priority) {
        this.requestId = UUID.randomUUID().toString();
        this.userId = userId;
        this.message = message;
        this.channels = channels;
        this.priority = priority;
        this.createdAt = Instant.now();
    }

    public String getRequestId() { return requestId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public List<NotificationChannel> getChannels() { return channels; }
    public void setChannels(List<NotificationChannel> channels) { this.channels = channels; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }
    public Instant getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        return "NotificationRequest{" +
               "requestId='" + requestId + '\'' +
               ", userId='" + userId + '\'' +
               ", priority=" + priority +
               ", channels=" + channels +
               ", createdAt=" + createdAt +
               '}';
    }
}
