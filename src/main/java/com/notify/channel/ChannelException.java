package com.notify.channel;

/**
 * Thrown by a ChannelHandler when delivery fails.
 */
public class ChannelException extends Exception {

    public ChannelException(String message) {
        super(message);
    }

    public ChannelException(String message, Throwable cause) {
        super(message, cause);
    }
}
