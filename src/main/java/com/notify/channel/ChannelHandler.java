package com.notify.channel;

import com.notify.model.NotificationChannel;
import com.notify.model.NotificationRequest;


public interface ChannelHandler {

    /**
     * Identifies which channel this handler serves.
     */
    NotificationChannel getChannel();

    /**
     * Sends a notification. Throws {@link ChannelException} on failure.
     *
     * @param request the notification to send
     */
    void send(NotificationRequest request) throws ChannelException;
}
