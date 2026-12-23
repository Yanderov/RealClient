package realclient.module.impl.combat.newreleon.aura.deltacrit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeltaMovementPolicyTest {
    @Test
    void sameYawPreservesForwardInput() {
        DeltaMovementPolicy.Direction result = DeltaMovementPolicy.correct(1.0F, 0.0F, 0.0F, 0.0F);
        assertEquals(1.0F, result.forward());
        assertEquals(0.0F, result.strafe());
    }

    @Test
    void quarterTurnUsesTheSameDiscreteSearchAsDeltaMoveUtil() {
        DeltaMovementPolicy.Direction right = DeltaMovementPolicy.correct(1.0F, 0.0F, 90.0F, 0.0F);
        assertEquals(0.0F, right.forward());
        assertEquals(-1.0F, right.strafe());

        DeltaMovementPolicy.Direction left = DeltaMovementPolicy.correct(1.0F, 0.0F, -90.0F, 0.0F);
        assertEquals(0.0F, left.forward());
        assertEquals(1.0F, left.strafe());
    }

    @Test
    void noMovementRemainsNoMovement() {
        DeltaMovementPolicy.Direction result = DeltaMovementPolicy.correct(0.0F, 0.0F, 137.0F, -42.0F);
        assertEquals(0.0F, result.forward());
        assertEquals(0.0F, result.strafe());
    }
}
