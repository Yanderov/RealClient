package realclient.module.impl.combat.newreleon.event.exception;

import realclient.module.impl.combat.newreleon.event.NEWEvent;

public class NEWEventDispatchException extends NEWEventException {
    public NEWEventDispatchException(NEWEvent event, Throwable cause) {
        super("Failed to dispatch event: " + (event == null ? "null" : event.getClass().getName()), cause);
    }
}
