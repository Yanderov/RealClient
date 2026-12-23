package realclient.module.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ModuleToggleTest {
    private static final class Probe extends Module {
        int enables;
        int disables;
        boolean failEnable;
        boolean failDisable;

        Probe() {
            super("Probe", Category.MISC);
        }

        @Override
        public void onEnable() {
            if (failEnable) throw new IllegalStateException("boom");
            enables++;
        }

        @Override
        public void onDisable() {
            if (failDisable) throw new IllegalStateException("boom");
            disables++;
        }
    }

    @Test
    void setStateIsIdempotent() {
        Probe probe = new Probe();
        probe.setState(true);
        probe.setState(true);
        assertTrue(probe.enable);
        assertEquals(1, probe.enables);

        probe.setState(false);
        probe.setState(false);
        assertFalse(probe.enable);
        assertEquals(1, probe.disables);
    }

    @Test
    void failedEnableRollsBackToDisabled() {
        Probe probe = new Probe();
        probe.failEnable = true;
        probe.setState(true);
        assertFalse(probe.enable);

        probe.failEnable = false;
        probe.setState(true);
        assertTrue(probe.enable);
    }

    @Test
    void failedDisableStillEndsDisabled() {
        Probe probe = new Probe();
        probe.setState(true);
        probe.failDisable = true;
        probe.setState(false);
        assertFalse(probe.enable);
    }
}
