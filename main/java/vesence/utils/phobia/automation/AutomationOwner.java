package vesence.utils.phobia.automation;

import vesence.utils.phobia.automation.AutomationCoordinator.RevocationReason;

public interface AutomationOwner {

    default String automationId() {
        return this.getClass().getSimpleName();
    }

    default void onAutomationRevoked(RevocationReason revocationReason) {
    }
}
