package realclient.module.impl.combat.aura.event.bus;

import realclient.module.impl.combat.aura.event.AuraEvent;
import realclient.module.impl.combat.aura.event.listener.RegisteredListener;

import java.util.concurrent.atomic.AtomicBoolean;

public final class EventSubscription implements AutoCloseable {
    private final EventBus eventBus;
    private final Class<? extends AuraEvent> eventType;
    private final RegisteredListener<?> listener;
    private final AtomicBoolean active = new AtomicBoolean(true);

    EventSubscription(EventBus eventBus, Class<? extends AuraEvent> eventType, RegisteredListener<?> listener) {
        this.eventBus = eventBus;
        this.eventType = eventType;
        this.listener = listener;
    }

    public boolean isActive() {
        return active.get();
    }

    public void unsubscribe() {
        if (active.compareAndSet(true, false)) {
            eventBus.unsubscribe(eventType, listener);
        }
    }

    @Override
    public void close() {
        unsubscribe();
    }
}
