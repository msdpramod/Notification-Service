package com.notify.channel;

import com.notify.model.NotificationChannel;
import com.notify.model.NotificationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulated Push Notification channel handler.
 *
 * Production variant would call FCM / APNs / WebPush.
 */
@Component
public class PushChannelHandler implements ChannelHandler {

    private static final Logger log = LoggerFactory.getLogger(PushChannelHandler.class);
    private static final double FAILURE_RATE = 0.05;

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.PUSH;
    }

    @Override
    public void send(NotificationRequest request) throws ChannelException {
        simulateNetworkLatency(5, 30);

        if (ThreadLocalRandom.current().nextDouble() < FAILURE_RATE) {
            throw new ChannelException("Push token not registered for user=" + request.getUserId());
        }

        log.info("[PUSH] Delivered | requestId={} userId={} priority={}",
                request.getRequestId(), request.getUserId(), request.getPriority());
    }

    private void simulateNetworkLatency(int minMs, int maxMs) throws ChannelException {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(minMs, maxMs));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ChannelException("Push send interrupted");
        }
    }
}
