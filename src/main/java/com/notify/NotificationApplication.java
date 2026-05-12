package com.notify;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the Scalable Notification System.
 *
 * Architecture summary
 * ─────────────────────
 *
 *  Client
 *    │
 *    ▼  POST /api/v1/notifications
 *  NotificationController
 *    │
 *    ▼
 *  NotificationService            ← fan-out: one NotificationTask per channel
 *    │
 *    ├─ HIGH priority ──▶ highPriorityQueue ──▶ HighPriorityWorker (thread pool)
 *    │                                                │
 *    └─ LOW / MEDIUM ──▶ batchQueue ──▶ BatchScheduler (every 30 s)
 *                                                │
 *                                         TaskDispatcher  ← RetryPolicy (max 3 attempts)
 *                                                │
 *                                      ChannelRegistry
 *                                      ┌─────┬──────┬───────┐
 *                                   Email   SMS   Push   (extensible)
 */
@SpringBootApplication
public class NotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
