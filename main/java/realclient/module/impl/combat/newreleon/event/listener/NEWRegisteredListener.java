package realclient.module.impl.combat.newreleon.event.listener;

import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;

public final class NEWRegisteredListener<T extends NEWEvent> {
    private final Class<T> eventType;
    private final NEWEventListener<? super T> listener;
    private final NEWEventPriority priority;
    private final boolean receiveCancelled;
    private final Object owner;
    private final long order;

    public NEWRegisteredListener(Class<T> eventType,
                              NEWEventListener<? super T> listener,
                              NEWEventPriority priority,
                              boolean receiveCancelled,
                              Object owner,
                              long order) {
        this.eventType = eventType;
        this.listener = listener;
        this.priority = priority;
        this.receiveCancelled = receiveCancelled;
        this.owner = owner;
        this.order = order;
    }

    public Class<T> getEventType() {
        return eventType;
    }

    public NEWEventListener<? super T> getListener() {
        return listener;
    }

    public NEWEventPriority getPriority() {
        return priority;
    }

    public boolean isReceiveCancelled() {
        return receiveCancelled;
    }

    public Object getOwner() {
        return owner;
    }

    public long getOrder() {
        return order;
    }
}
