package realclient.utils.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ServerActionLockStateTest {
    @Test
    void ownerLeaseBlocksOtherActionsAndExpires() {
        ServerActionLockState state = new ServerActionLockState();
        assertTrue(state.tryAcquire("assist", 100, 2));
        assertFalse(state.tryAcquire("elytra", 101, 2));
        assertTrue(state.isBlocked(102));
        assertFalse(state.isBlocked(103));
        assertTrue(state.tryAcquire("elytra", 103, 2));
    }

    @Test
    void releaseKeepsShortPostActionHold() {
        ServerActionLockState state = new ServerActionLockState();
        assertTrue(state.tryAcquire("assist", 20, 3));
        state.release("assist", 21, 2);
        assertFalse(state.isOwnedBy("assist", 21));
        assertTrue(state.isBlocked(23));
        assertFalse(state.tryAcquire("elytra", 23, 2));
        assertFalse(state.isBlocked(24));
        assertTrue(state.tryAcquire("elytra", 24, 2));
    }

    @Test
    void wrongOwnerCannotRefreshOrRelease() {
        ServerActionLockState state = new ServerActionLockState();
        assertTrue(state.tryAcquire("assist", 5, 2));
        assertFalse(state.refresh("other", 6, 20));
        state.release("other", 6, 20);
        assertTrue(state.isOwnedBy("assist", 6));
    }

    @Test
    void emergencyOwnerCanPreemptNormalAction() {
        ServerActionLockState state = new ServerActionLockState();
        assertTrue(state.tryAcquire("assist", 10, 5));
        state.forceAcquire("totem", 11, 2);
        assertFalse(state.isOwnedBy("assist", 11));
        assertTrue(state.isOwnedBy("totem", 11));
    }

    @Test
    void expiredOwnerCannotReviveItsLease() {
        ServerActionLockState state = new ServerActionLockState();
        assertTrue(state.tryAcquire("assist", 10, 2));
        assertFalse(state.refresh("assist", 13, 4));
        assertFalse(state.isBlocked(13));
    }
}
