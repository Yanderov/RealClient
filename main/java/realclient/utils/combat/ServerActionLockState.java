package realclient.utils.combat;

public final class ServerActionLockState {
    private String owner;
    private long leaseUntilAge = Long.MIN_VALUE;
    private long holdUntilAge = Long.MIN_VALUE;

    public boolean tryAcquire(String requestedOwner, long playerAge, int leaseTicks) {
        if (requestedOwner == null || requestedOwner.isBlank() || leaseTicks <= 0) {
            return false;
        }
        expire(playerAge);
        if (owner == null && playerAge <= holdUntilAge) {
            return false;
        }
        if (owner != null && !owner.equals(requestedOwner)) {
            return false;
        }
        owner = requestedOwner;
        leaseUntilAge = Math.max(leaseUntilAge, playerAge + leaseTicks);
        return true;
    }

    public boolean refresh(String requestedOwner, long playerAge, int leaseTicks) {
        expire(playerAge);
        if (owner == null || !owner.equals(requestedOwner)) {
            return false;
        }
        leaseUntilAge = Math.max(leaseUntilAge, playerAge + Math.max(1, leaseTicks));
        return true;
    }

    public void forceAcquire(String requestedOwner, long playerAge, int leaseTicks) {
        if (requestedOwner == null || requestedOwner.isBlank() || leaseTicks <= 0) return;
        owner = requestedOwner;
        leaseUntilAge = playerAge + leaseTicks;
    }

    public void release(String requestedOwner, long playerAge, int postHoldTicks) {
        expire(playerAge);
        if (owner == null || !owner.equals(requestedOwner)) {
            return;
        }
        owner = null;
        leaseUntilAge = Long.MIN_VALUE;
        if (postHoldTicks > 0) {
            holdUntilAge = Math.max(holdUntilAge, playerAge + postHoldTicks);
        }
    }

    public boolean isBlocked(long playerAge) {
        expire(playerAge);
        return owner != null || playerAge <= holdUntilAge;
    }

    public boolean isOwnedBy(String requestedOwner, long playerAge) {
        expire(playerAge);
        return owner != null && owner.equals(requestedOwner);
    }

    public String owner(long playerAge) {
        expire(playerAge);
        return owner;
    }

    public void reset() {
        owner = null;
        leaseUntilAge = Long.MIN_VALUE;
        holdUntilAge = Long.MIN_VALUE;
    }

    private void expire(long playerAge) {
        if (owner != null && playerAge > leaseUntilAge) {
            owner = null;
            leaseUntilAge = Long.MIN_VALUE;
        }
        if (playerAge > holdUntilAge) {
            holdUntilAge = Long.MIN_VALUE;
        }
    }
}
