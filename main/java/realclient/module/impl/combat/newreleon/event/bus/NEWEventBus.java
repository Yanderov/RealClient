package realclient.module.impl.combat.newreleon.event.bus;

import realclient.module.impl.combat.newreleon.event.NEWCancellable;
import realclient.module.impl.combat.newreleon.event.NEWEvent;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.exception.NEWEventDispatchException;
import realclient.module.impl.combat.newreleon.event.exception.NEWEventRegistrationException;
import realclient.module.impl.combat.newreleon.event.listener.NEWEventListener;
import realclient.module.impl.combat.newreleon.event.listener.NEWRegisteredListener;
import realclient.module.impl.combat.newreleon.event.types.NEWEventPriority;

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

public final class NEWEventBus {
    private final Map<Class<? extends NEWEvent>, CopyOnWriteArrayList<NEWRegisteredListener<?>>> listeners = new ConcurrentHashMap<>();
    private final Map<Class<? extends NEWEvent>, NEWRegisteredListener<?>[]> listenerCache = new ConcurrentHashMap<>();
    private final Map<Object, List<NEWEventSubscription>> ownerSubscriptions = Collections.synchronizedMap(new IdentityHashMap<>());
    private final AtomicLong orderCounter = new AtomicLong();

    public <T extends NEWEvent> NEWEventSubscription subscribe(Class<T> eventType, NEWEventListener<? super T> listener) {
        return subscribe(eventType, NEWEventPriority.NORMAL, false, listener, listener);
    }

    public <T extends NEWEvent> NEWEventSubscription subscribe(Class<T> eventType,
                                                        NEWEventPriority priority,
                                                        NEWEventListener<? super T> listener) {
        return subscribe(eventType, priority, false, listener, listener);
    }

    public <T extends NEWEvent> NEWEventSubscription subscribe(Class<T> eventType,
                                                        NEWEventPriority priority,
                                                        boolean receiveCancelled,
                                                        NEWEventListener<? super T> listener) {
        return subscribe(eventType, priority, receiveCancelled, listener, listener);
    }

    public void register(Object owner) {
        if (owner == null) {
            throw new NEWEventRegistrationException("NEWEvent owner cannot be null");
        }

        // Re-registering the same owner must not leave the previous listeners in the bus:
        // they were never unsubscribed and every handler would run twice after a reload.
        List<NEWEventSubscription> old = ownerSubscriptions.remove(owner);
        if (old != null) {
            for (NEWEventSubscription subscription : old) {
                subscription.unsubscribe();
            }
        }

        List<NEWEventSubscription> subscriptions = new ArrayList<>();
        try {
            for (Method method : owner.getClass().getDeclaredMethods()) {
                NEWSubscribeEvent annotation = method.getAnnotation(NEWSubscribeEvent.class);
                if (annotation == null) {
                    continue;
                }
                subscriptions.add(registerMethod(owner, method, annotation));
            }
        } catch (RuntimeException failure) {
            // A malformed handler must not leave the already subscribed ones untracked.
            for (NEWEventSubscription subscription : subscriptions) {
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

        List<NEWEventSubscription> subscriptions = ownerSubscriptions.remove(owner);
        if (subscriptions == null) {
            return;
        }
        for (NEWEventSubscription subscription : subscriptions) {
            subscription.unsubscribe();
        }
    }

    public <T extends NEWEvent> T post(T event) {
        if (event == null) {
            throw new NEWEventDispatchException(null, new NullPointerException("event"));
        }

        NEWRegisteredListener<?>[] eventListeners = getListeners(event.getClass());
        for (NEWRegisteredListener<?> listener : eventListeners) {
            if (event instanceof NEWCancellable cancellable && cancellable.isCancelled() && !listener.isReceiveCancelled()) {
                continue;
            }
            invoke(listener, event);
        }
        return event;
    }

    @SuppressWarnings("unchecked")
    private <T extends NEWEvent> NEWEventSubscription subscribe(Class<T> eventType,
                                                         NEWEventPriority priority,
                                                         boolean receiveCancelled,
                                                         NEWEventListener<? super T> listener,
                                                         Object owner) {
        if (eventType == null) {
            throw new NEWEventRegistrationException("NEWEvent type cannot be null");
        }
        if (listener == null) {
            throw new NEWEventRegistrationException("NEWEvent listener cannot be null");
        }

        NEWRegisteredListener<T> registered = new NEWRegisteredListener<>(
                eventType,
                listener,
                priority == null ? NEWEventPriority.NORMAL : priority,
                receiveCancelled,
                owner,
                orderCounter.incrementAndGet()
        );
        listeners.computeIfAbsent(eventType, ignored -> new CopyOnWriteArrayList<>()).add(registered);
        listenerCache.clear();
        return new NEWEventSubscription(this, eventType, registered);
    }

    void unsubscribe(Class<? extends NEWEvent> eventType, NEWRegisteredListener<?> listener) {
        CopyOnWriteArrayList<NEWRegisteredListener<?>> registeredListeners = listeners.get(eventType);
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
    private NEWEventSubscription registerMethod(Object owner, Method method, NEWSubscribeEvent annotation) {
        if (method.getParameterCount() != 1) {
            throw new NEWEventRegistrationException("@NEWSubscribeEvent method must have exactly one event parameter: " + method);
        }

        Class<?> parameterType = method.getParameterTypes()[0];
        if (!NEWEvent.class.isAssignableFrom(parameterType)) {
            throw new NEWEventRegistrationException("@NEWSubscribeEvent parameter must implement NEWEvent: " + method);
        }

        method.setAccessible(true);
        Class<? extends NEWEvent> eventType = (Class<? extends NEWEvent>) parameterType;
        MethodHandle handle;
        try {
            handle = MethodHandles.privateLookupIn(owner.getClass(), MethodHandles.lookup()).unreflect(method).bindTo(owner);
        } catch (IllegalAccessException exception) {
            throw new NEWEventRegistrationException("Cannot access @NEWSubscribeEvent method: " + method, exception);
        }
        NEWEventListener<NEWEvent> reflectedListener = event -> {
            try {
                handle.invoke(event);
            } catch (Throwable throwable) {
                if (throwable instanceof Exception exception) {
                    throw exception;
                }
                if (throwable instanceof Error error) {
                    throw error;
                }
                throw new NEWEventDispatchException(event, throwable);
            }
        };

        return subscribe((Class<NEWEvent>) eventType, annotation.priority(), annotation.receiveCancelled(), reflectedListener, owner);
    }

    private NEWRegisteredListener<?>[] getListeners(Class<? extends NEWEvent> eventType) {
        return listenerCache.computeIfAbsent(eventType, this::resolveListeners);
    }

    private NEWRegisteredListener<?>[] resolveListeners(Class<? extends NEWEvent> eventType) {
        List<NEWRegisteredListener<?>> resolved = new ArrayList<>();
        for (Map.Entry<Class<? extends NEWEvent>, CopyOnWriteArrayList<NEWRegisteredListener<?>>> entry : listeners.entrySet()) {
            if (entry.getKey().isAssignableFrom(eventType)) {
                resolved.addAll(entry.getValue());
            }
        }
        resolved.sort(Comparator
                .comparingInt((NEWRegisteredListener<?> listener) -> listener.getPriority().getOrder())
                .thenComparingLong(NEWRegisteredListener::getOrder));
        return resolved.toArray(NEWRegisteredListener<?>[]::new);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void invoke(NEWRegisteredListener<?> listener, NEWEvent event) {
        try {
            ((NEWRegisteredListener) listener).getListener().invoke(event);
        } catch (Throwable throwable) {
            // One broken listener must not abort the remaining handlers or the whole
            // client tick (inside a bot tick that disconnect the bot).
            System.err.println("[NEWEventBus] handler failed for "
                    + event.getClass().getSimpleName() + ": " + throwable);
            throwable.printStackTrace();
        }
    }
}
