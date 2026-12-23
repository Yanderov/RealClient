package realclient.utils.player;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ServerAssistUseGuardTest {
    @Test
    void nestedScopesRestoreTheCallingThread() {
        assertFalse(ServerAssistUseGuard.isActive());
        try (ServerAssistUseGuard.Scope first = ServerAssistUseGuard.enter()) {
            assertTrue(ServerAssistUseGuard.isActive());
            try (ServerAssistUseGuard.Scope second = ServerAssistUseGuard.enter()) {
                assertTrue(ServerAssistUseGuard.isActive());
            }
            assertTrue(ServerAssistUseGuard.isActive());
        }
        assertFalse(ServerAssistUseGuard.isActive());
    }

    @Test
    void doubleCloseCannotReleaseAnOuterScope() {
        try (ServerAssistUseGuard.Scope outer = ServerAssistUseGuard.enter()) {
            ServerAssistUseGuard.Scope inner = ServerAssistUseGuard.enter();
            inner.close();
            inner.close();
            assertTrue(ServerAssistUseGuard.isActive());
        }
        assertFalse(ServerAssistUseGuard.isActive());
    }
}
