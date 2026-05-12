package com.notify.service;

import com.notify.channel.ChannelException;
import com.notify.channel.ChannelHandler;
import com.notify.channel.ChannelRegistry;
import com.notify.model.NotificationStatus;
import com.notify.model.NotificationTask;
import com.notify.retry.RetryPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Executes a {@link NotificationTask} against its target {@link ChannelHandler}.
 *
 * <p>Retry semantics (max 3 attempts, exponential back-off with jitter):
 * <ol>
 *   <li>Attempt 1 – immediate</li>
 *   <li>Attempt 2 – back-off ~500 ms</li>
 *   <li>Attempt 3 – back-off ~1 000 ms</li>
 *   <li>FAILED if all 3 attempts exhausted</li>
 * </ol>
 *
 * <p>Thread-safety: all state lives on the stack or in the task itself
 * (which uses an {@code AtomicInteger} for the attempt counter).
 */
@Component
public class TaskDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TaskDispatcher.class);

    private final ChannelRegistry channelRegistry;
    private final RetryPolicy retryPolicy;
    private final MetricsService metricsService;

    public TaskDispatcher(ChannelRegistry channelRegistry,
                          RetryPolicy retryPolicy,
                          MetricsService metricsService) {
        this.channelRegistry  = channelRegistry;
        this.retryPolicy      = retryPolicy;
        this.metricsService   = metricsService;
    }

    /**
     * Dispatch the task. Returns the final {@link NotificationStatus}.
     */
    public NotificationStatus dispatch(NotificationTask task) {
        Optional<ChannelHandler> opt = channelRegistry.getHandler(task.getChannel());

        if (opt.isEmpty()) {
            log.error("No handler registered for channel={}", task.getChannel());
            metricsService.recordFailure(task.getChannel());
            return NotificationStatus.FAILED;
        }

        ChannelHandler handler = opt.get();

        while (true) {
            int attempt = task.incrementAndGetAttempt();

            try {
                handler.send(task.getRequest());
                metricsService.recordSuccess(task.getChannel());
                log.debug("Task dispatched OK: {} (attempt {})", task, attempt);
                return NotificationStatus.SENT;

            } catch (ChannelException ex) {
                log.warn("Delivery failed [attempt {}/{}] task={} reason={}",
                        attempt, NotificationTask.MAX_RETRIES, task, ex.getMessage());

                if (!task.canRetry()) {
                    log.error("All {} attempts exhausted for task={}", NotificationTask.MAX_RETRIES, task);
                    metricsService.recordFailure(task.getChannel());
                    return NotificationStatus.FAILED;
                }

                metricsService.recordRetry(task.getChannel());
                retryPolicy.backOff(attempt);
            }
        }
    }
}
