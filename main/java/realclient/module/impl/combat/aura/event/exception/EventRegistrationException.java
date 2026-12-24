package realclient.module.impl.combat.aura.event.exception;

public class EventRegistrationException extends EventException {
    public EventRegistrationException(String message) {
        super(message);
    }

    public EventRegistrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
