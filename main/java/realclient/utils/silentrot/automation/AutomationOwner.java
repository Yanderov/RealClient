package realclient.utils.silentrot.automation;

import realclient.utils.silentrot.automation.AutomationCoordinator.RevocationReason;

public interface AutomationOwner {

    default String automationId() {
        return this.getClass().getSimpleName();
    }

    default void onAutomationRevoked(RevocationReason revocationReason) {
    }
}
