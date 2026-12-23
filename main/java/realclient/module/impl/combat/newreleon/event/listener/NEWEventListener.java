package realclient.module.impl.combat.newreleon.event.listener;

import realclient.module.impl.combat.newreleon.event.NEWEvent;

@FunctionalInterface
public interface NEWEventListener<T extends NEWEvent> {
    void invoke(T event) throws Exception;
}
