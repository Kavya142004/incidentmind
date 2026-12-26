package com.incidentmind.live;

import com.incidentmind.account.CurrentUser;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Tells all open browsers when an incident changes (server-sent events), so nobody has to press reload.
 * The message has only the number of the incident. The browser then loads the data with its own rights.
 */
@RestController
public class LiveUpdates {

    private static final long ONE_HOUR = 3_600_000; // the browser connects again afterwards

    private record Listener(UUID user, boolean agent, SseEmitter channel) {}

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final CurrentUser current;

    public LiveUpdates(CurrentUser current) {
        this.current = current;
    }

    @GetMapping(path = "/api/v1/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter listen() {
        var user = current.get();
        var listener = new Listener(user.getId(), user.isAgent(), new SseEmitter(ONE_HOUR));
        listeners.add(listener);
        Runnable remove = () -> listeners.remove(listener);
        listener.channel.onCompletion(remove);
        listener.channel.onTimeout(remove);
        listener.channel.onError(error -> remove.run());
        send(listener, SseEmitter.event().comment("connected"));
        return listener.channel;
    }

    /** Runs after the transaction, because before that the browser would load the old data. */
    @TransactionalEventListener
    public void tell(IncidentChanged change) {
        for (var listener : listeners) {
            if (listener.agent || listener.user.equals(change.reporter())) {
                send(listener, SseEmitter.event().name("incident").data(Map.of("id", change.id())));
            }
        }
    }

    /** Open connections would hold up the end of the application for half a minute. */
    @EventListener(ContextClosedEvent.class)
    void closeAll() {
        listeners.forEach(listener -> listener.channel.complete());
    }

    /** Without any message a proxy closes the connection, and we would not see that a browser is gone. */
    @Scheduled(fixedRate = 20_000)
    void stayConnected() {
        listeners.forEach(listener -> send(listener, SseEmitter.event().comment("still here")));
    }

    private void send(Listener listener, SseEmitter.SseEventBuilder message) {
        try {
            listener.channel.send(message);
        } catch (IOException | IllegalStateException gone) {
            listeners.remove(listener);
        }
    }

    public int count() {
        return listeners.size();
    }
}
