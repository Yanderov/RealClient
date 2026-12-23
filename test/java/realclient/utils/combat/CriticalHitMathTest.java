package realclient.utils.combat;

import org.junit.jupiter.api.Test;

public final class CriticalHitMathTest {
    @Test
    public void validatesCriticalTimingPolicy() {
        check("real falling", CriticalHitMath.isRealFallingWindow(false, -0.10D, 0.10F));
        check("ascending is not critical", !CriticalHitMath.isRealFallingWindow(false, 0.10D, 0.0F));
        check("ground is not critical", !CriticalHitMath.isRealFallingWindow(true, -0.10D, 0.10F));
        check("zero fall distance is not critical", !CriticalHitMath.isRealFallingWindow(false, -0.10D, 0.0F));
        check("vanilla critical predicate",
                CriticalHitMath.isVanillaCriticalState(0.10D, false, false, false, false, false, false));
        check("vanilla sprint rejects critical",
                !CriticalHitMath.isVanillaCriticalState(0.10D, false, false, false, false, false, true));
        check("vanilla water rejects critical",
                !CriticalHitMath.isVanillaCriticalState(0.10D, false, false, true, false, false, false));
        check("vanilla ground rejects critical",
                !CriticalHitMath.isVanillaCriticalState(0.10D, true, false, false, false, false, false));

        check("sword cooldown", CriticalHitMath.cooldownMillis(1.6D, 0.93F) == 582L);
        check("fast cooldown floor", CriticalHitMath.cooldownMillis(100.0D, 0.50F) == 150L);
        check("invalid cooldown fallback", CriticalHitMath.cooldownMillis(0.0D, 0.93F) == 500L);
        check("vanilla cooldown is strictly above point nine",
                !CriticalHitMath.isVanillaAttackCharged(0.90F, 0.90F));
        check("weapon cooldown threshold is enforced",
                !CriticalHitMath.isVanillaAttackCharged(0.92F, 0.93F));
        check("charged weapon is accepted",
                CriticalHitMath.isVanillaAttackCharged(0.93F, 0.93F));
        check("full TPS keeps cooldown",
                CriticalHitMath.tpsAdjustedCooldown(582L, 20.0F) == 582L);
        check("half TPS doubles cooldown",
                CriticalHitMath.tpsAdjustedCooldown(582L, 10.0F) == 1164L);
        check("TPS cooldown is bounded",
                CriticalHitMath.tpsAdjustedCooldown(582L, 0.1F) == 3000L);

        check("ground without jump has no prediction",
                CriticalHitMath.predictFirstFallingTick(true, false, 0.0D, 0.0F, 0.42D, 12) == -1);
        check("ground jump predicts descent",
                CriticalHitMath.predictFirstFallingTick(true, true, 0.0D, 0.0F, 0.42D, 12) == 7);
        check("ascending predicts descent",
                CriticalHitMath.predictFirstFallingTick(false, false, 0.10D, 0.0F, 0.42D, 12) == 3);
        check("prearm window",
                CriticalHitMath.predictFirstFallingTick(false, false, 0.02D, 0.0F, 0.42D, 12) == 2);
        check("real window is current tick",
                CriticalHitMath.predictFirstFallingTick(false, false, -0.10D, 0.10F, 0.42D, 12) == 0);

        check("real window authorizes",
                CriticalHitMath.shouldOpenAttackWindow(false, true, false, false, true, 0));
        check("restricted state does not stall",
                CriticalHitMath.shouldOpenAttackWindow(false, false, true, false, true, -1));
        check("smart ground fallback",
                CriticalHitMath.shouldOpenAttackWindow(true, false, false, true, false, -1));
        check("smart jump waits",
                !CriticalHitMath.shouldOpenAttackWindow(true, false, false, true, true, 7));
        check("prediction never authorizes",
                !CriticalHitMath.shouldOpenAttackWindow(true, false, false, false, true, 1));
        check("strict mode rejects ordinary hit",
                !CriticalHitMath.shouldOpenAttackWindow(false, false, false, true, false, -1));

        check("real critical is classified explicitly",
                CriticalHitMath.classifyAttackWindow(
                        false, true, false, false, true, 0)
                        == CriticalHitMath.AttackWindow.REAL_CRITICAL);
        check("impossible critical is an ordinary fallback",
                CriticalHitMath.classifyAttackWindow(
                        false, false, true, false, true, -1)
                        == CriticalHitMath.AttackWindow.ORDINARY_CRITICAL_IMPOSSIBLE);
        check("smart ground fallback is classified explicitly",
                CriticalHitMath.classifyAttackWindow(
                        true, false, false, true, false, -1)
                        == CriticalHitMath.AttackWindow.ORDINARY_SMART_FALLBACK);
        check("jump intent remains waiting even in smart mode",
                CriticalHitMath.classifyAttackWindow(
                        true, false, false, true, true, 7)
                        == CriticalHitMath.AttackWindow.WAITING_FOR_CRITICAL);

    }

    private static void check(String name, boolean condition) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }

    private CriticalHitMathTest() {
    }
}
