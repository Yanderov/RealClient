package realclient.module.impl.combat.aura.crit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttackSequenceTest {
    @Test
    void sprintResetAttackAndSwingHaveTheExactDeltaOrder() {
        List<String> trace = new ArrayList<>();
        AttackSequence.execute(true,
                () -> trace.add("lastSprinting=false"),
                () -> trace.add("localSprinting=false"),
                () -> trace.add("STOP_SPRINTING"),
                () -> trace.add("ATTACK"),
                () -> trace.add("SWING"));

        assertEquals(List.of(
                "lastSprinting=false",
                "localSprinting=false",
                "STOP_SPRINTING",
                "ATTACK",
                "SWING"), trace);
    }

    @Test
    void nonSprintBranchOnlyAttacksThenSwings() {
        List<String> trace = new ArrayList<>();
        AttackSequence.execute(false,
                () -> trace.add("lastSprinting=false"),
                () -> trace.add("localSprinting=false"),
                () -> trace.add("STOP_SPRINTING"),
                () -> trace.add("ATTACK"),
                () -> trace.add("SWING"));

        assertEquals(List.of("ATTACK", "SWING"), trace);
    }
}
