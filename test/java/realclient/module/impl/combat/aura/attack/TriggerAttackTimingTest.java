package realclient.module.impl.combat.aura.attack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

final class TriggerAttackTimingTest {
    @Test
    void profileStaysStableForTheWholeAttempt() {
        TriggerAttackTiming timing = new TriggerAttackTiming(new Random(42L));
        timing.updateTarget(7, 1_000L);

        float threshold = timing.getCooldownThreshold();
        long delay = timing.getNaturalDelayMs();
        timing.updateTarget(7, 5_000L);

        assertEquals(threshold, timing.getCooldownThreshold());
        assertEquals(delay, timing.getNaturalDelayMs());
    }

    @Test
    void attemptRequiresBothTimeAndRolledCooldownThreshold() {
        TriggerAttackTiming timing = new TriggerAttackTiming(new Random(77L));
        timing.updateTarget(3, 10_000L);
        long required = timing.getNaturalDelayMs();
        float threshold = timing.getCooldownThreshold();

        assertFalse(timing.isReady(required - 1L, 10_000L + required - 1L,
                0L, 0, 1.0F));
        assertFalse(timing.isReady(required, 10_000L + required,
                0L, 0, Math.max(0.0F, threshold - 0.001F)));
        assertTrue(timing.isReady(required, 10_000L + required,
                0L, 0, threshold));
        assertFalse(timing.isReady(99L, 10_100L,
                0L, 100, 1.0F));
    }

    @Test
    void consumedAttemptRollsANewProfileAndHitChanceOnlyOnce() {
        TriggerAttackTiming timing = new TriggerAttackTiming(new Random(1234L));
        timing.updateTarget(11, 1_000L);
        float oldThreshold = timing.getCooldownThreshold();
        long oldDelay = timing.getNaturalDelayMs();

        boolean firstChance = timing.consumeHitChance(true, 50.0F);
        assertEquals(firstChance, timing.consumeHitChance(true, 50.0F));
        timing.finishAttempt(2_000L);

        assertTrue(oldThreshold != timing.getCooldownThreshold()
                || oldDelay != timing.getNaturalDelayMs());
    }
}
