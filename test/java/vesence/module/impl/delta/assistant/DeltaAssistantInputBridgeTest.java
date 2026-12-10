package vesence.module.impl.delta.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class DeltaAssistantInputBridgeTest {
    @Test
    void clickActionUsesExactDeltaMouseCodes() {
        assertEquals(-100, DeltaBindSetting.mouseCode(0));
        assertEquals(-99, DeltaBindSetting.mouseCode(1));
        assertEquals(-93, DeltaBindSetting.mouseCode(7));
        assertEquals("LMB", DeltaBindSetting.label(-100, "unused"));
        assertEquals("RMB", DeltaBindSetting.label(-99, "unused"));
        assertEquals("MMB", DeltaBindSetting.label(-98, "unused"));
        assertEquals("M4", DeltaBindSetting.label(-97, "unused"));
        assertEquals("M5", DeltaBindSetting.label(-96, "unused"));
    }

    @Test
    void migratesEveryUnambiguousLegacyVesenceMouseCode() {
        assertEquals(-100, DeltaBindSetting.migrateVesenceMouseCode(-100));
        assertEquals(-99, DeltaBindSetting.migrateVesenceMouseCode(-101));
        assertEquals(-93, DeltaBindSetting.migrateVesenceMouseCode(-107));
        assertEquals(82, DeltaBindSetting.migrateVesenceMouseCode(82));
    }
}
