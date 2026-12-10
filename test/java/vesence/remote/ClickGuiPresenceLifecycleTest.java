package vesence.remote;

import org.junit.jupiter.api.Test;
import vesence.remote.ClickGuiPresenceService.GuiSnapshot;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ClickGuiPresenceLifecycleTest {
    @Test
    void freshOpenSnapshotSurvivesZeroVisibilityEntranceFrame() {
        long openedAt = 10_000L;
        GuiSnapshot snapshot = snapshot(true, openedAt, openedAt);

        assertTrue(snapshot.visibility(openedAt) <= 0.001F);
        assertFalse(snapshot.expired(openedAt));
        assertTrue(snapshot.visibility(openedAt + 220L) > 0.99F);
        assertFalse(snapshot.expired(openedAt + 20_000L));
        assertTrue(snapshot.expired(openedAt + 20_000L + 261L));
    }

    @Test
    void closedSnapshotLivesThroughExitAnimation() {
        long closedAt = 20_000L;
        GuiSnapshot snapshot = snapshot(false, closedAt, closedAt - 1_000L);

        assertFalse(snapshot.expired(closedAt));
        assertTrue(snapshot.visibility(closedAt + 100L) > 0.0F);
        assertTrue(snapshot.expired(closedAt + 261L));
    }

    private static GuiSnapshot snapshot(boolean open, long transitionAt, long receivedAt) {
        return new GuiSnapshot(UUID.randomUUID(), "Player", "play.example.org", "category",
                "COMBAT", "Aura", "", 0.5F, 0.5F, false, 0L,
                0xFFB77AFA, List.of(), List.of(), List.of(),
                1.0F, 0.0F, 0.0F, open,
                transitionAt, receivedAt, 1L);
    }
}
