package com.notify.channel;

import com.notify.model.NotificationChannel;
import com.notify.model.NotificationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulated SMS channel handler.
 *
 * Production variant would call Twilio / AWS SNS / etc.
 */
@Component
public class SmsChannelHandler implements ChannelHandler {

    private static final Logger log = LoggerFactory.getLogger(SmsChannelHandler.class);
    private static final double FAILURE_RATE = 0.08;

    @Override
    public NotificationChannel getChannel() {
        return NotificationChannel.SMS;
    }

    @Override
    public void send(NotificationRequest request) throws ChannelException {
        simulateNetworkLatency(10, 50);

        if (ThreadLocalRandom.current().nextDouble() < FAILURE_RATE) {
            throw new ChannelException("SMS gateway unavailable for user=" + request.getUserId());
        }

        log.info("[SMS] Delivered | requestId={} userId={} priority={}",
                request.getRequestId(), request.getUserId(), request.getPriority());
    }

    private void simulateNetworkLatency(int minMs, int maxMs) throws ChannelException {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(minMs, maxMs));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ChannelException("SMS send interrupted");
        }
    }
}
