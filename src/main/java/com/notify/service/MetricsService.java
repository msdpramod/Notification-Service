package com.notify.service;

import com.notify.model.NotificationChannel;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collectors;


@Component
public class MetricsService {

    private final Map<NotificationChannel, LongAdder> successCounters  = newAdderMap();
    private final Map<NotificationChannel, LongAdder> failureCounters  = newAdderMap();
    private final Map<NotificationChannel, LongAdder> retryCounters    = newAdderMap();
    private final LongAdder totalReceived = new LongAdder();
    private final LongAdder totalBatched  = new LongAdder();

    public void recordReceived()                            { totalReceived.increment(); }
    public void recordBatched()                             { totalBatched.increment(); }
    public void recordSuccess(NotificationChannel ch)       { successCounters.get(ch).increment(); }
    public void recordFailure(NotificationChannel ch)       { failureCounters.get(ch).increment(); }
    public void recordRetry(NotificationChannel ch)         { retryCounters.get(ch).increment(); }

    public long getTotalReceived()  { return totalReceived.sum(); }
    public long getTotalBatched()   { return totalBatched.sum(); }

    public Map<String, Long> snapshot() {
        Map<String, Long> snap = new java.util.LinkedHashMap<>();
        snap.put("total_received", totalReceived.sum());
        snap.put("total_batched",  totalBatched.sum());

        for (NotificationChannel ch : NotificationChannel.values()) {
            String key = ch.name().toLowerCase();
            snap.put(key + "_success", successCounters.get(ch).sum());
            snap.put(key + "_failure", failureCounters.get(ch).sum());
            snap.put(key + "_retries", retryCounters.get(ch).sum());
        }
        return snap;
    }

    // ---- helpers ----

    private static Map<NotificationChannel, LongAdder> newAdderMap() {
        Map<NotificationChannel, LongAdder> map = new EnumMap<>(NotificationChannel.class);
        for (NotificationChannel ch : NotificationChannel.values()) {
            map.put(ch, new LongAdder());
        }
        return map;
    }
}
