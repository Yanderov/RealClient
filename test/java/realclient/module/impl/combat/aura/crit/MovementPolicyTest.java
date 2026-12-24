package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MovementPolicyTest {
    @Test
    void sameYawPreservesForwardInput() {
        MovementPolicy.Direction result = MovementPolicy.correct(1.0F, 0.0F, 0.0F, 0.0F);
        assertEquals(1.0F, result.forward());
        assertEquals(0.0F, result.strafe());
    }

    @Test
    void quarterTurnUsesTheSameDiscreteSearchAsDeltaMoveUtil() {
        MovementPolicy.Direction right = MovementPolicy.correct(1.0F, 0.0F, 90.0F, 0.0F);
        assertEquals(0.0F, right.forward());
        assertEquals(-1.0F, right.strafe());

        MovementPolicy.Direction left = MovementPolicy.correct(1.0F, 0.0F, -90.0F, 0.0F);
        assertEquals(0.0F, left.forward());
        assertEquals(1.0F, left.strafe());
    }

    @Test
    void noMovementRemainsNoMovement() {
        MovementPolicy.Direction result = MovementPolicy.correct(0.0F, 0.0F, 137.0F, -42.0F);
        assertEquals(0.0F, result.forward());
        assertEquals(0.0F, result.strafe());
    }
}
