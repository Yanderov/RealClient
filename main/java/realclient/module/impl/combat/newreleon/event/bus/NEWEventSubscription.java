package realclient.module.impl.combat.newreleon.event.bus;

import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.listener.NEWRegisteredListener;

import java.util.concurrent.atomic.AtomicBoolean;

public final class NEWEventSubscription implements AutoCloseable {
    private final NEWEventBus eventBus;
    private final Class<? extends NEWEvent> eventType;
    private final NEWRegisteredListener<?> listener;
    private final AtomicBoolean active = new AtomicBoolean(true);

    NEWEventSubscription(NEWEventBus eventBus, Class<? extends NEWEvent> eventType, NEWRegisteredListener<?> listener) {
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
