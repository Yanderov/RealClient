package realclient.module.impl.combat.aura.event.bus;

import realclient.module.impl.combat.aura.event.Cancellable;
import realclient.module.impl.combat.aura.event.AuraEvent;
import realclient.module.impl.combat.aura.event.annotation.SubscribeEvent;
import realclient.module.impl.combat.aura.event.exception.EventDispatchException;
import realclient.module.impl.combat.aura.event.exception.EventRegistrationException;
import realclient.module.impl.combat.aura.event.listener.EventListener;
import realclient.module.impl.combat.aura.event.listener.RegisteredListener;
import realclient.module.impl.combat.aura.event.types.EventPriority;

import java.lang.reflect.Method;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

public final class EventBus {
    private final Map<Class<? extends AuraEvent>, CopyOnWriteArrayList<RegisteredListener<?>>> listeners = new ConcurrentHashMap<>();
    private final Map<Class<? extends AuraEvent>, RegisteredListener<?>[]> listenerCache = new ConcurrentHashMap<>();
    private final Map<Object, List<EventSubscription>> ownerSubscriptions = Collections.synchronizedMap(new IdentityHashMap<>());
    private final AtomicLong orderCounter = new AtomicLong();

    public <T extends AuraEvent> EventSubscription subscribe(Class<T> eventType, EventListener<? super T> listener) {
        return subscribe(eventType, EventPriority.NORMAL, false, listener, listener);
    }

    public <T extends AuraEvent> EventSubscription subscribe(Class<T> eventType,
                                                        EventPriority priority,
                                                        EventListener<? super T> listener) {
        return subscribe(eventType, priority, false, listener, listener);
    }

    public <T extends AuraEvent> EventSubscription subscribe(Class<T> eventType,
                                                        EventPriority priority,
                                                        boolean receiveCancelled,
                                                        EventListener<? super T> listener) {
        return subscribe(eventType, priority, receiveCancelled, listener, listener);
    }

    public void register(Object owner) {
        if (owner == null) {
            throw new EventRegistrationException("AuraEvent owner cannot be null");
        }

        // Re-registering the same owner must not leave the previous listeners in the bus:
        // they were never unsubscribed and every handler would run twice after a reload.
        List<EventSubscription> old = ownerSubscriptions.remove(owner);
        if (old != null) {
            for (EventSubscription subscription : old) {
                subscription.unsubscribe();
            }
        }

        List<EventSubscription> subscriptions = new ArrayList<>();
        try {
            for (Method method : owner.getClass().getDeclaredMethods()) {
                SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
                if (annotation == null) {
                    continue;
                }
                subscriptions.add(registerMethod(owner, method, annotation));
            }
        } catch (RuntimeException failure) {
            // A malformed handler must not leave the already subscribed ones untracked.
            for (EventSubscription subscription : subscriptions) {
                subscription.unsubscribe();
            }
            throw failure;
        }

        if (!subscriptions.isEmpty()) {
            ownerSubscriptions.put(owner, subscriptions);
        }
    }

    public void unregister(Object owner) {
        if (owner == null) {
            return;
        }

        List<EventSubscription> subscriptions = ownerSubscriptions.remove(owner);
        if (subscriptions == null) {
            return;
        }
        for (EventSubscription subscription : subscriptions) {
            subscription.unsubscribe();
        }
    }

    public <T extends AuraEvent> T post(T event) {
        if (event == null) {
            throw new EventDispatchException(null, new NullPointerException("event"));
        }

        RegisteredListener<?>[] eventListeners = getListeners(event.getClass());
        for (RegisteredListener<?> listener : eventListeners) {
            if (event instanceof Cancellable cancellable && cancellable.isCancelled() && !listener.isReceiveCancelled()) {
                continue;
            }
            invoke(listener, event);
        }
        return event;
    }

    @SuppressWarnings("unchecked")
    private <T extends AuraEvent> EventSubscription subscribe(Class<T> eventType,
                                                         EventPriority priority,
                                                         boolean receiveCancelled,
                                                         EventListener<? super T> listener,
                                                         Object owner) {
        if (eventType == null) {
            throw new EventRegistrationException("AuraEvent type cannot be null");
        }
        if (listener == null) {
            throw new EventRegistrationException("AuraEvent listener cannot be null");
        }

        RegisteredListener<T> registered = new RegisteredListener<>(
                eventType,
                listener,
                priority == null ? EventPriority.NORMAL : priority,
                receiveCancelled,
                owner,
                orderCounter.incrementAndGet()
        );
        listeners.computeIfAbsent(eventType, ignored -> new CopyOnWriteArrayList<>()).add(registered);
        listenerCache.clear();
        return new EventSubscription(this, eventType, registered);
    }

    void unsubscribe(Class<? extends AuraEvent> eventType, RegisteredListener<?> listener) {
        CopyOnWriteArrayList<RegisteredListener<?>> registeredListeners = listeners.get(eventType);
        if (registeredListeners == null) {
            return;
        }
        registeredListeners.remove(listener);
        if (registeredListeners.isEmpty()) {
            listeners.remove(eventType);
        }
        listenerCache.clear();
    }

    @SuppressWarnings("unchecked")
    private EventSubscription registerMethod(Object owner, Method method, SubscribeEvent annotation) {
        if (method.getParameterCount() != 1) {
            throw new EventRegistrationException("@SubscribeEvent method must have exactly one event parameter: " + method);
        }

        Class<?> parameterType = method.getParameterTypes()[0];
        if (!AuraEvent.class.isAssignableFrom(parameterType)) {
            throw new EventRegistrationException("@SubscribeEvent parameter must implement AuraEvent: " + method);
        }

        method.setAccessible(true);
        Class<? extends AuraEvent> eventType = (Class<? extends AuraEvent>) parameterType;
        MethodHandle handle;
        try {
            handle = MethodHandles.privateLookupIn(owner.getClass(), MethodHandles.lookup()).unreflect(method).bindTo(owner);
        } catch (IllegalAccessException exception) {
            throw new EventRegistrationException("Cannot access @SubscribeEvent method: " + method, exception);
        }
        EventListener<AuraEvent> reflectedListener = event -> {
            try {
                handle.invoke(event);
            } catch (Throwable throwable) {
                if (throwable instanceof Exception exception) {
                    throw exception;
                }
                if (throwable instanceof Error error) {
                    throw error;
                }
                throw new EventDispatchException(event, throwable);
            }
        };

        return subscribe((Class<AuraEvent>) eventType, annotation.priority(), annotation.receiveCancelled(), reflectedListener, owner);
    }

    private RegisteredListener<?>[] getListeners(Class<? extends AuraEvent> eventType) {
        return listenerCache.computeIfAbsent(eventType, this::resolveListeners);
    }

    private RegisteredListener<?>[] resolveListeners(Class<? extends AuraEvent> eventType) {
        List<RegisteredListener<?>> resolved = new ArrayList<>();
        for (Map.Entry<Class<? extends AuraEvent>, CopyOnWriteArrayList<RegisteredListener<?>>> entry : listeners.entrySet()) {
            if (entry.getKey().isAssignableFrom(eventType)) {
                resolved.addAll(entry.getValue());
            }
        }
        resolved.sort(Comparator
                .comparingInt((RegisteredListener<?> listener) -> listener.getPriority().getOrder())
                .thenComparingLong(RegisteredListener::getOrder));
        return resolved.toArray(RegisteredListener<?>[]::new);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void invoke(RegisteredListener<?> listener, AuraEvent event) {
        try {
            ((RegisteredListener) listener).getListener().invoke(event);
        } catch (Throwable throwable) {
            // One broken listener must not abort the remaining handlers or the whole
            // client tick (inside a bot tick that disconnect the bot).
            System.err.println("[EventBus] handler failed for "
                    + event.getClass().getSimpleName() + ": " + throwable);
            throwable.printStackTrace();
        }
    }
}
