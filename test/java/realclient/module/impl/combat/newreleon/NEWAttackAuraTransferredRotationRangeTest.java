package realclient.module.impl.combat.newreleon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class NEWAttackAuraTransferredRotationRangeTest {
    @Test
    void onlyTransferredRotationsCompensateNewRaycastInset() {
        assertEquals(3.25F, NEWAttackAura.resolveSpookyAnkaRayRange(3.0F, true, false), 1.0E-6F);
        assertEquals(3.0F, NEWAttackAura.resolveSpookyAnkaRayRange(3.0F, false, false), 1.0E-6F);
        assertEquals(3.0F, NEWAttackAura.resolveSpookyAnkaRayRange(3.0F, true, true), 1.0E-6F);
    }
}
