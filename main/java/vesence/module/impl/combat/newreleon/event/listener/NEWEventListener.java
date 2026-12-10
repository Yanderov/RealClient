package vesence.module.impl.combat.newreleon.event.listener;

import vesence.module.impl.combat.newreleon.event.NEWEvent;

@FunctionalInterface
public interface NEWEventListener<T extends NEWEvent> {
    void invoke(T event) throws Exception;
}
