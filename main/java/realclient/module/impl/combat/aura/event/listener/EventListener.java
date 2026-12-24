package realclient.module.impl.combat.aura.event.listener;

import realclient.module.impl.combat.aura.event.AuraEvent;

@FunctionalInterface
public interface EventListener<T extends AuraEvent> {
    void invoke(T event) throws Exception;
}
