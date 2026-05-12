package com.notify.service;

import com.notify.model.NotificationTask;
import com.notify.queue.NotificationQueue;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;


@Component
public class HighPriorityWorker {

    private static final Logger log = LoggerFactory.getLogger(HighPriorityWorker.class);

    private final NotificationQueue queue;
    private final TaskDispatcher    dispatcher;
    private final int               workerCount;

    private ExecutorService executor;
    private volatile boolean running = false;

    public HighPriorityWorker(
            NotificationQueue queue,
            TaskDispatcher dispatcher,
            @Value("${notification.high-priority.workers:0}") int configuredWorkers) {
        this.queue       = queue;
        this.dispatcher  = dispatcher;
        // 0 means "auto" → 2× CPU cores
        int cores = Runtime.getRuntime().availableProcessors();
        this.workerCount = configuredWorkers > 0 ? configuredWorkers : cores * 2;
    }

    @PostConstruct
    public void start() {
        running  = true;
        executor = Executors.newFixedThreadPool(workerCount,
                r -> {
                    Thread t = new Thread(r, "high-worker-" + System.nanoTime());
                    t.setDaemon(true);
                    return t;
                });

        for (int i = 0; i < workerCount; i++) {
            executor.submit(this::workerLoop);
        }
        log.info("HighPriorityWorker started with {} threads", workerCount);
    }

    @PreDestroy
    public void stop() {
        running = false;
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("HighPriorityWorker did not terminate cleanly");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("HighPriorityWorker stopped");
    }

    // ---- private ----

    private void workerLoop() {
        while (running) {
            try {
                NotificationTask task = queue.takeHigh();   // blocks until available
                dispatcher.dispatch(task);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Unexpected error in high-priority worker", e);
            }
        }
    }
}
