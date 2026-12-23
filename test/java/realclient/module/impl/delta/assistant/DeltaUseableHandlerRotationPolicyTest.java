package realclient.module.impl.delta.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeltaUseableHandlerRotationPolicyTest {
    @Test
    void directionalItemsClaimAuraRotationAtTheExactDonorTaskTicks() {
        for (int selected = 0; selected < 5; selected++) {
            boolean[] items = new boolean[5];
            items[selected] = true;
            assertTrue(claims(-1, items));
            assertTrue(claims(0, items));
            assertFalse(claims(1, items));
        }
    }

    @Test
    void nondirectionalAssistantItemsDoNotTakeAuraRotation() {
        assertFalse(claims(-1, new boolean[5]));
        assertFalse(claims(0, new boolean[5]));
    }

    private static boolean claims(int ticks, boolean[] items) {
        return DeltaUseableHandler.claimsAuraRotation(
                ticks, items[0], items[1], items[2], items[3], items[4]);
    }
}
