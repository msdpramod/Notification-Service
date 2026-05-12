package com.notify;

import com.notify.channel.ChannelException;
import com.notify.channel.ChannelHandler;
import com.notify.channel.ChannelRegistry;
import com.notify.model.*;
import com.notify.queue.NotificationQueue;
import com.notify.retry.RetryPolicy;
import com.notify.service.MetricsService;
import com.notify.service.NotificationService;
import com.notify.service.TaskDispatcher;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test suite – covers:
 *   1. NotificationQueue routing
 *   2. RetryPolicy back-off computation
 *   3. TaskDispatcher retry logic
 *   4. NotificationService fan-out
 *   5. REST endpoint validation
 *   6. Concurrent throughput smoke test
 */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationSystemTest {

    @Autowired MockMvc mockMvc;
    @Autowired NotificationService notificationService;
    @Autowired NotificationQueue   notificationQueue;
    @Autowired MetricsService      metricsService;
    @Autowired ChannelRegistry     channelRegistry;

    // ─────────────────────────────────────────────────────────────────────────
    // 1. Queue routing
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("HIGH priority task lands in high-priority lane")
    void highPriorityGoesToHighLane() {
        NotificationQueue q = new NotificationQueue();
        NotificationRequest req = req("u1", Priority.HIGH, NotificationChannel.EMAIL);
        NotificationTask task = new NotificationTask(req, NotificationChannel.EMAIL);

        q.enqueue(task);

        assertThat(q.highQueueSize()).isEqualTo(1);
        assertThat(q.batchQueueSize()).isZero();
    }

    @Test
    @DisplayName("LOW priority task lands in batch lane")
    void lowPriorityGoesToBatchLane() {
        NotificationQueue q = new NotificationQueue();
        NotificationRequest req = req("u2", Priority.LOW, NotificationChannel.SMS);
        NotificationTask task = new NotificationTask(req, NotificationChannel.SMS);

        q.enqueue(task);

        assertThat(q.batchQueueSize()).isEqualTo(1);
        assertThat(q.highQueueSize()).isZero();
    }

    @Test
    @DisplayName("MEDIUM priority task lands in batch lane")
    void mediumPriorityGoesToBatchLane() {
        NotificationQueue q = new NotificationQueue();
        NotificationRequest req = req("u3", Priority.MEDIUM, NotificationChannel.PUSH);
        NotificationTask task = new NotificationTask(req, NotificationChannel.PUSH);

        q.enqueue(task);

        assertThat(q.batchQueueSize()).isEqualTo(1);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. Retry policy
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("RetryPolicy delay increases with each attempt")
    void retryDelayIncreases() {
        RetryPolicy policy = new RetryPolicy(100, 5_000);

        // Average delay (ignoring jitter base) should grow per attempt
        long d1 = policy.computeDelay(1);
        long d2 = policy.computeDelay(2);
        long d3 = policy.computeDelay(3);

        // Exponential part: 100, 200, 400 — at minimum each base doubles
        assertThat(d1).isGreaterThanOrEqualTo(100);
        assertThat(d3).isGreaterThan(d1);     // attempt 3 > attempt 1
        assertThat(d2).isGreaterThan(0);
    }

    @Test
    @DisplayName("RetryPolicy delay is capped at maxDelayMs (+ jitter)")
    void retryDelayCapped() {
        RetryPolicy policy = new RetryPolicy(100, 500);
        long d = policy.computeDelay(20);     // very high attempt
        assertThat(d).isLessThanOrEqualTo(500 + 100);  // cap + max jitter
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. TaskDispatcher retries on failure
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("TaskDispatcher retries up to MAX_RETRIES then returns FAILED")
    void dispatcherRetriesAndFails() {
        AtomicInteger callCount = new AtomicInteger(0);

        // Always-failing handler
        ChannelHandler alwaysFail = new ChannelHandler() {
            @Override public NotificationChannel getChannel() { return NotificationChannel.EMAIL; }
            @Override public void send(NotificationRequest r) throws ChannelException {
                callCount.incrementAndGet();
                throw new ChannelException("always fails");
            }
        };

        ChannelRegistry reg = new ChannelRegistry(List.of(alwaysFail));
        RetryPolicy policy  = new RetryPolicy(1, 5);   // 1 ms delays for speed
        MetricsService m    = new MetricsService();
        TaskDispatcher td   = new TaskDispatcher(reg, policy, m);

        NotificationRequest req  = req("u4", Priority.HIGH, NotificationChannel.EMAIL);
        NotificationTask    task = new NotificationTask(req, NotificationChannel.EMAIL);

        NotificationStatus status = td.dispatch(task);

        assertThat(status).isEqualTo(NotificationStatus.FAILED);
        assertThat(callCount.get()).isEqualTo(NotificationTask.MAX_RETRIES);
    }

    @Test
    @DisplayName("TaskDispatcher succeeds on second attempt")
    void dispatcherSucceedsOnSecondAttempt() {
        AtomicInteger callCount = new AtomicInteger(0);

        ChannelHandler failOnceThenPass = new ChannelHandler() {
            @Override public NotificationChannel getChannel() { return NotificationChannel.SMS; }
            @Override public void send(NotificationRequest r) throws ChannelException {
                if (callCount.incrementAndGet() == 1) throw new ChannelException("transient");
                // second call succeeds
            }
        };

        ChannelRegistry reg = new ChannelRegistry(List.of(failOnceThenPass));
        RetryPolicy policy  = new RetryPolicy(1, 5);
        MetricsService m    = new MetricsService();
        TaskDispatcher td   = new TaskDispatcher(reg, policy, m);

        NotificationRequest req  = req("u5", Priority.HIGH, NotificationChannel.SMS);
        NotificationTask    task = new NotificationTask(req, NotificationChannel.SMS);

        NotificationStatus status = td.dispatch(task);

        assertThat(status).isEqualTo(NotificationStatus.SENT);
        assertThat(callCount.get()).isEqualTo(2);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. NotificationService fan-out
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Service creates one task per channel")
    void serviceCreatesOneTaskPerChannel() {
        NotificationQueue q = new NotificationQueue();
        MetricsService m    = new MetricsService();
        NotificationService svc = new NotificationService(q, m);

        NotificationRequest req = new NotificationRequest(
                "u6", "hello",
                List.of(NotificationChannel.EMAIL, NotificationChannel.SMS, NotificationChannel.PUSH),
                Priority.LOW);

        svc.send(req);

        // All 3 channels → batch lane (LOW priority)
        assertThat(q.batchQueueSize()).isEqualTo(3);
    }

    @Test
    @DisplayName("HIGH priority fan-out goes to high lane")
    void highPriorityFanOutGoesToHighLane() {
        NotificationQueue q = new NotificationQueue();
        MetricsService m    = new MetricsService();
        NotificationService svc = new NotificationService(q, m);

        NotificationRequest req = new NotificationRequest(
                "u7", "urgent",
                List.of(NotificationChannel.EMAIL, NotificationChannel.PUSH),
                Priority.HIGH);

        svc.send(req);

        assertThat(q.highQueueSize()).isEqualTo(2);
        assertThat(q.batchQueueSize()).isZero();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. REST validation
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POST /api/v1/notifications returns 202 for valid request")
    void postValidRequest() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content("""
                               {
                                 "userId": "rest-user-1",
                                 "message": "REST test message",
                                 "channels": ["EMAIL", "SMS"],
                                 "priority": "HIGH"
                               }
                               """))
               .andExpect(status().isAccepted())
               .andExpect(jsonPath("$.requestId").isNotEmpty())
               .andExpect(jsonPath("$.userId").value("rest-user-1"));
    }

    @Test
    @DisplayName("POST /api/v1/notifications returns 400 when userId missing")
    void postMissingUserId() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content("""
                               {
                                 "message": "no userId",
                                 "channels": ["EMAIL"],
                                 "priority": "LOW"
                               }
                               """))
               .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("POST /api/v1/notifications returns 400 when channels empty")
    void postEmptyChannels() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                       .contentType(MediaType.APPLICATION_JSON)
                       .content("""
                               {
                                 "userId": "u8",
                                 "message": "hi",
                                 "channels": [],
                                 "priority": "MEDIUM"
                               }
                               """))
               .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/v1/notifications/metrics returns counters")
    void getMetrics() throws Exception {
        mockMvc.perform(get("/api/v1/notifications/metrics"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.total_received").isNumber());
    }

    @Test
    @DisplayName("GET /api/v1/notifications/queue returns queue depths")
    void getQueueDepth() throws Exception {
        mockMvc.perform(get("/api/v1/notifications/queue"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.high_priority_queue").isNumber())
               .andExpect(jsonPath("$.batch_queue").isNumber());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 6. Concurrent throughput smoke test
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("System accepts 10,000 concurrent notifications without data loss")
    void concurrentThroughputTest() throws InterruptedException {
        int numRequests  = 10_000;
        int numThreads   = 50;
        CountDownLatch latch = new CountDownLatch(numRequests);
        ExecutorService pool = Executors.newFixedThreadPool(numThreads);
        AtomicInteger accepted = new AtomicInteger(0);

        for (int i = 0; i < numRequests; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    Priority p = idx % 3 == 0 ? Priority.HIGH
                                : idx % 3 == 1 ? Priority.MEDIUM
                                : Priority.LOW;
                    NotificationRequest req = new NotificationRequest(
                            "user-" + idx, "msg-" + idx,
                            List.of(NotificationChannel.EMAIL), p);
                    notificationService.send(req);
                    accepted.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(accepted.get()).isEqualTo(numRequests);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // helpers
    // ─────────────────────────────────────────────────────────────────────────

    private NotificationRequest req(String userId, Priority p, NotificationChannel ch) {
        return new NotificationRequest(userId, "test msg", List.of(ch), p);
    }
}
