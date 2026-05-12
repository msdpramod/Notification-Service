package com.notify.scheduler;

import com.notify.model.NotificationTask;
import com.notify.queue.NotificationQueue;
import com.notify.service.TaskDispatcher;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

@Component
public class BatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(BatchScheduler.class);

    private final NotificationQueue queue;
    private final TaskDispatcher    dispatcher;
    private final long              intervalSeconds;
    private final int               batchWorkers;

    private ScheduledExecutorService scheduler;
    private java.util.concurrent.ExecutorService batchExecutor;
    private ScheduledFuture<?> scheduledTask;

    public BatchScheduler(
            NotificationQueue queue,
            TaskDispatcher dispatcher,
            @Value("${notification.batch.interval-seconds:30}") long intervalSeconds,
            @Value("${notification.batch.workers:0}") int configuredWorkers) {
        this.queue           = queue;
        this.dispatcher      = dispatcher;
        this.intervalSeconds = intervalSeconds;
        int cores = Runtime.getRuntime().availableProcessors();
        this.batchWorkers = configuredWorkers > 0 ? configuredWorkers : cores;
    }

    @PostConstruct
    public void start() {
        scheduler    = Executors.newSingleThreadScheduledExecutor(
                r -> new Thread(r, "batch-scheduler"));
        batchExecutor = Executors.newFixedThreadPool(batchWorkers,
                r -> {
                    Thread t = new Thread(r, "batch-worker-" + System.nanoTime());
                    t.setDaemon(true);
                    return t;
                });

        scheduledTask = scheduler.scheduleAtFixedRate(
                this::drainBatch,
                intervalSeconds,    // initial delay
                intervalSeconds,    // period
                TimeUnit.SECONDS);

        log.info("BatchScheduler started: interval={}s, workers={}", intervalSeconds, batchWorkers);
    }

    @PreDestroy
    public void stop() {
        if (scheduledTask != null) scheduledTask.cancel(false);
        scheduler.shutdown();
        batchExecutor.shutdown();
        log.info("BatchScheduler stopped");
    }

    // ---- private ----

    void drainBatch() {
        List<NotificationTask> batch = new ArrayList<>();
        NotificationTask task;
        while ((task = queue.pollBatch()) != null) {
            batch.add(task);
        }

        if (batch.isEmpty()) {
            log.debug("BatchScheduler tick: nothing to send");
            return;
        }

        log.info("BatchScheduler draining {} tasks", batch.size());

        for (NotificationTask t : batch) {
            batchExecutor.submit(() -> dispatcher.dispatch(t));
        }
    }
}
