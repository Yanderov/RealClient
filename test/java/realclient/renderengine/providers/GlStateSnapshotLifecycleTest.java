package realclient.renderengine.providers;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

final class GlStateSnapshotLifecycleTest {
    private final ArrayDeque<GlState.Snapshot> activeSnapshots =
            snapshotDeque("ACTIVE_SNAPSHOTS");
    private final ArrayDeque<GlState.Snapshot> snapshotPool =
            snapshotDeque("SNAPSHOT_POOL");

    @AfterEach
    void clearThreadLocalState() {
        activeSnapshots.clear();
        snapshotPool.clear();
    }

    @Test
    void manualRestoreReleaseRemovesActiveSnapshotAndPoolsItOnce() {
        GlState.Snapshot snapshot = new GlState.Snapshot();
        activeSnapshots.offerFirst(snapshot);

        GlState.releaseWithoutRestore(snapshot);

        assertEquals(0, activeSnapshots.size());
        assertEquals(1, snapshotPool.size());
        assertSame(snapshot, snapshotPool.peekFirst());

        GlState.releaseWithoutRestore(snapshot);
        assertEquals(1, snapshotPool.size(), "release must remain idempotent");
    }

    @SuppressWarnings("unchecked")
    private static ArrayDeque<GlState.Snapshot> snapshotDeque(String fieldName) {
        try {
            Field field = GlState.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            ThreadLocal<ArrayDeque<GlState.Snapshot>> threadLocal =
                    (ThreadLocal<ArrayDeque<GlState.Snapshot>>) field.get(null);
            return threadLocal.get();
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Unable to inspect GlState snapshot lifecycle", exception);
        }
    }
}
