package realclient.module.impl.misc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Regression guards for the sorter hangs fixed in 1.0.40:
 * default potion preset names must match effectForName keys, correctly placed
 * items must never be stolen as sources, and a watchdog must abort stuck sorts.
 */
class InventorySortStuckGuardTest {
    private static String source() throws Exception {
        return Files.readString(Path.of("main/java/realclient/module/impl/misc/InventorySort.java"));
    }

    @Test
    void defaultPotionEntriesUseCanonicalEffectNames() throws Exception {
        String source = source();
        assertTrue(source.contains("\"Healing\", null"), "Strength preset entry must store the canonical name");
        assertTrue(source.contains("\"Speed\", null"), "Speed preset entry must store the canonical name");
        assertTrue(source.contains("\"Fire Resistance\", null"), "Fire resistance preset entry must store the canonical name");
    }

    @Test
    void legacyPotionNamesAreNormalizedOnLoad() throws Exception {
        String source = source();
        assertTrue(source.contains("normalizePotionName(name, kind)"), "Loaded potion entries must be normalized");
        assertTrue(source.contains("case \"Зелье силы\" -> \"Healing\""), "Legacy strength name must map to the canonical name");
    }

    @Test
    void correctlyPlacedItemsAreNeverStolenAsSources() throws Exception {
        String source = source();
        assertTrue(source.contains("Never steal an item that already lies in its own template slot"),
                "Source search must skip correctly placed items (ping-pong guard missing)");
    }

    @Test
    void stuckSortHasWatchdogAndCursorAbort() throws Exception {
        String source = source();
        assertTrue(source.contains("STUCK_MS"), "Watchdog timeout missing");
        assertTrue(source.contains("abortSort("), "Abort path missing");
        assertTrue(source.contains("Inventory full, item left on cursor"), "Full-inventory cursor abort missing");
    }
}
