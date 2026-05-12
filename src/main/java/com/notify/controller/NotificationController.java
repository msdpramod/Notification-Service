package com.notify.controller;

import com.notify.model.NotificationRequest;
import com.notify.model.NotificationResult;
import com.notify.queue.NotificationQueue;
import com.notify.service.MetricsService;
import com.notify.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST façade for the notification system.
 *
 * <pre>
 *   POST /api/v1/notifications          – send a notification
 *   GET  /api/v1/notifications/metrics  – system counters
 *   GET  /api/v1/notifications/queue    – live queue depths
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final MetricsService      metricsService;
    private final NotificationQueue   queue;

    public NotificationController(NotificationService notificationService,
                                   MetricsService metricsService,
                                   NotificationQueue queue) {
        this.notificationService = notificationService;
        this.metricsService      = metricsService;
        this.queue               = queue;
    }

    /**
     * Send a notification.
     *
     * Example request body:
     * <pre>
     * {
     *   "userId": "user-42",
     *   "message": "Your order has shipped!",
     *   "channels": ["EMAIL", "PUSH"],
     *   "priority": "HIGH"
     * }
     * </pre>
     */
    @PostMapping
    public ResponseEntity<NotificationResult> send(
            @Valid @RequestBody NotificationRequest request) {

        NotificationResult result = notificationService.send(request);
        return ResponseEntity.accepted().body(result);
    }

    /** Return cumulative metrics counters. */
    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Long>> metrics() {
        return ResponseEntity.ok(metricsService.snapshot());
    }

    /** Return current queue depths. */
    @GetMapping("/queue")
    public ResponseEntity<Map<String, Integer>> queueDepth() {
        return ResponseEntity.ok(Map.of(
                "high_priority_queue", queue.highQueueSize(),
                "batch_queue",         queue.batchQueueSize()
        ));
    }
}
