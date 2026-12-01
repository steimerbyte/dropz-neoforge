package dev.lazurite.transporter.api.event;

import dev.lazurite.toolbox.api.event.Event;
import dev.lazurite.transporter.api.pattern.Pattern;

/**
 * Triggered when the server receives a new entry for the pattern buffer.
 */
public final class PatternBufferEvents {

    public static final Event<BufferUpdate> BUFFER_UPDATE = Event.create();

    @FunctionalInterface
    public interface BufferUpdate {
        void onBufferUpdate(Pattern pattern);
    }

    private PatternBufferEvents() { }
}
