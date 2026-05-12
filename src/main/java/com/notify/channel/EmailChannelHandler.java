package com.notify.channel;

import com.notify.model.NotificationChannel;
import com.notify.model.NotificationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulated Email channel handler.
 *
 * In production this would call an SMTP relay or an email-service API
 * (SendGrid, SES, etc.). Here we simulate latency and an occasional
 * transient failure so the retry logic can be exercised.
 */
@Component
public class EmailChannelHandler implements ChannelHandler {

    private static final Logger log = LoggerFactory.getLogger(EmailChannelHandler.class);

    // Simulate ~10% transient failure rate
    private static final double FAILURE_RATE = 0.10;

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public void send(NotificationRequest request) throws ChannelException {
        simulateNetworkLatency(20, 80);          // 20–80 ms

        if (ThreadLocalRandom.current().nextDouble() < FAILURE_RATE) {
            throw new ChannelException("Email SMTP relay timeout for user=" + request.getUserId());
        }

        log.info("[EMAIL] Delivered | requestId={} userId={} priority={}",
                request.getRequestId(), request.getUserId(), request.getPriority());
    }

    private void simulateNetworkLatency(int minMs, int maxMs) throws ChannelException {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(minMs, maxMs));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ChannelException("Email send interrupted");
        }
    }
}
