package realclient.utils.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class NEWTriggerTimingIntegrationTest {
    private static final Path STRIKE = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/aura/attack/NEWStrikeManager.java");
    private static final Path SPRINT = Path.of(
            "main/java/realclient/module/impl/combat/newreleon/NEWTriggerSprintCoordinator.java");

    @Test
    void triggerUsesOneCycleTimingInsteadOfTheOldFixedDelayGate() throws IOException {
        String source = Files.readString(STRIKE);
        int start = source.indexOf("void handleTriggerAttack");
        int end = source.indexOf("boolean preAttackEntity", start);
        String triggerPath = source.substring(start, end);

        assertTrue(triggerPath.contains("triggerTiming.updateTarget"));
        assertTrue(triggerPath.contains("canAttackTrigger(config, triggerBot, 1)"));
        assertTrue(triggerPath.contains("isTriggerTimingReady(triggerBot, 0)"));
        assertTrue(triggerPath.contains("triggerTiming.finishAttempt"));
        assertFalse(triggerPath.contains("attackTimer.finished(triggerBot.getAttackDelayMs())"));
        assertFalse(triggerPath.contains("getCriticalLookAheadTicks"));
    }

    @Test
    void criticalGateMatchesThePrePredictionImplementation() throws IOException {
        String source = Files.readString(STRIKE);
        int start = source.indexOf("private boolean canCritTrigger");
        int end = source.indexOf("private boolean shouldResetSprintForAttack", start);
        String criticalPath = source.substring(start, end);

        assertTrue(criticalPath.contains("clickScheduler.isCooldownComplete(false, ticks)"));
        assertTrue(criticalPath.contains("hasCriticalAttackStrength(ticks)"));
        assertTrue(criticalPath.contains("return isActualTriggerCriticalState(simulated)"));
        assertTrue(source.contains("simulated.fallDistance > 0.0F"));
        assertTrue(source.contains("simulated.velocity.y < 0.0D"));
        assertFalse(source.contains("criticalHorizon"));
    }

    @Test
    void sprintResetUsesTheSamePredictedAttackWindow() throws IOException {
        String source = Files.readString(SPRINT);
        assertTrue(source.contains("isTriggerAttackReadyWithin(triggerBot, RELEASE_TICKS)"));
        assertFalse(source.contains("cooldownThreshold"));
        assertFalse(source.contains("nextThreshold()"));
    }
}
