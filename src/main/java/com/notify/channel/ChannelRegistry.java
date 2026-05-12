package com.notify.channel;

import com.notify.model.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Spring auto-wires every {@link ChannelHandler} bean into this registry.
 * New channels can be added by simply creating a new {@code @Component}
 * that implements {@link ChannelHandler} — no other change required.
 */
@Component
public class ChannelRegistry {

    private static final Logger log = LoggerFactory.getLogger(ChannelRegistry.class);

    private final Map<NotificationChannel, ChannelHandler> handlers =
            new EnumMap<>(NotificationChannel.class);

    public ChannelRegistry(List<ChannelHandler> handlerList) {
        for (ChannelHandler h : handlerList) {
            handlers.put(h.getChannel(), h);
            log.info("Registered channel handler: {}", h.getChannel());
        }
    }

    /**
     * Look up a handler by channel type.
     *
     * @param channel the channel to look up
     * @return the corresponding handler wrapped in Optional
     */
    public Optional<ChannelHandler> getHandler(NotificationChannel channel) {
        return Optional.ofNullable(handlers.get(channel));
    }

    public Map<NotificationChannel, ChannelHandler> getAllHandlers() {
        return Map.copyOf(handlers);
    }
}
