package realclient.module.impl.combat.aura;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class AttackAuraTransferredRotationRangeTest {
    @Test
    void onlyTransferredRotationsCompensateNewRaycastInset() {
        assertEquals(3.25F, AttackAura.resolveSpookyAnkaRayRange(3.0F, true, false), 1.0E-6F);
        assertEquals(3.0F, AttackAura.resolveSpookyAnkaRayRange(3.0F, false, false), 1.0E-6F);
        assertEquals(3.0F, AttackAura.resolveSpookyAnkaRayRange(3.0F, true, true), 1.0E-6F);
    }
}
