package com.notify.service;

import com.notify.model.*;
import com.notify.queue.NotificationQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Primary entry point for the notification system.
 *
 * <pre>
 *   notificationService.send(request);
 * </pre>
 *
 * <h3>Routing rules</h3>
 * <ul>
 *   <li>HIGH priority  → placed on the high-priority queue → dispatched immediately
 *       by {@link HighPriorityWorker}.</li>
 *   <li>MEDIUM / LOW   → placed on the batch queue → dispatched every 30 s by
 *       {@link com.notify.scheduler.BatchScheduler}.</li>
 * </ul>
 *
 * <p>Each channel in the request generates one independent
 * {@link NotificationTask}; all channels are handled concurrently.</p>
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationQueue queue;
    private final MetricsService    metricsService;

    public NotificationService(NotificationQueue queue, MetricsService metricsService) {
        this.queue          = queue;
        this.metricsService = metricsService;
    }

    /**
     * Accept a notification request and fan-out to all requested channels.
     *
     * @param request the notification to send
     * @return a result summary (channels may still be PENDING if batched)
     */
    public NotificationResult send(NotificationRequest request) {
        log.info("Received notification: requestId={} userId={} priority={} channels={}",
                request.getRequestId(), request.getUserId(),
                request.getPriority(), request.getChannels());

        metricsService.recordReceived();

        NotificationResult result = new NotificationResult(
                request.getRequestId(), request.getUserId(), request.getPriority());

        List<NotificationChannel> channels = request.getChannels();

        for (NotificationChannel channel : channels) {
            NotificationTask task = new NotificationTask(request, channel);
            boolean accepted = queue.enqueue(task);

            NotificationStatus status;
            String detail;

            if (!accepted) {
                status = NotificationStatus.FAILED;
                detail = "Queue full – request dropped";
                log.error("Queue FULL for channel={} request={}", channel, request.getRequestId());
            } else if (request.getPriority() == Priority.HIGH) {
                status = NotificationStatus.PROCESSING;
                detail = "Dispatched to high-priority worker";
            } else {
                status = NotificationStatus.BATCHED;
                detail = "Queued for next batch flush";
                metricsService.recordBatched();
            }

            result.setChannelResult(channel, status, detail);
        }

        return result;
    }
}
