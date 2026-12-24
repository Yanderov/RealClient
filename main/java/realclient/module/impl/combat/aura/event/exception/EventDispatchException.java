package realclient.module.impl.combat.aura.event.exception;

import realclient.module.impl.combat.aura.event.AuraEvent;

public class EventDispatchException extends EventException {
    public EventDispatchException(AuraEvent event, Throwable cause) {
        super("Failed to dispatch event: " + (event == null ? "null" : event.getClass().getName()), cause);
    }
}
