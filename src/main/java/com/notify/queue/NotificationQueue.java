package com.notify.queue;

import com.notify.model.NotificationTask;
import com.notify.model.Priority;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;


@Component
public class NotificationQueue {

    private static final Logger log = LoggerFactory.getLogger(NotificationQueue.class);

    // Unbounded for HIGH – we never want to drop urgent messages
    private final BlockingQueue<NotificationTask> highPriorityQueue =
            new LinkedBlockingQueue<>();

    // Bounded for batch lane – 500 k cap; back-pressure kicks in at limit
    private static final int BATCH_CAPACITY = 500_000;
    private final BlockingQueue<NotificationTask> batchQueue =
            new LinkedBlockingQueue<>(BATCH_CAPACITY);

    /**
     * Enqueue a task. Routes based on {@link Priority}.
     *
     * @return {@code true} if accepted, {@code false} if the batch queue is full
     */
    public boolean enqueue(NotificationTask task) {
        if (task.getRequest().getPriority() == Priority.HIGH) {
            highPriorityQueue.offer(task);
            log.debug("HIGH-PRIORITY enqueued: {}", task);
            return true;
        }

        boolean accepted = batchQueue.offer(task);
        if (!accepted) {
            log.warn("Batch queue FULL – dropping task: {}", task);
        } else {
            log.debug("BATCH enqueued: {}", task);
        }
        return accepted;
    }

    /** Blocking take from the high-priority lane (used by worker threads). */
    public NotificationTask takeHigh() throws InterruptedException {
        return highPriorityQueue.take();
    }

    /**
     * Non-blocking poll from the batch lane.
     * Returns {@code null} if empty.
     */
    public NotificationTask pollBatch() {
        return batchQueue.poll();
    }

    public int highQueueSize()  { return highPriorityQueue.size(); }
    public int batchQueueSize() { return batchQueue.size(); }
}
