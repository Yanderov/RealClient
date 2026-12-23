package realclient.utils.silentrot.automation;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;

public final class AutomationCoordinator {

    private final EnumMap<AutomationResource, Claim> claims = new EnumMap<>(AutomationResource.class);

    private final IdentityHashMap<AutomationOwner, EnumSet<AutomationResource>> owned = new IdentityHashMap<>();

    public static final AutomationCoordinator INSTANCE = new AutomationCoordinator();

    public synchronized void release(AutomationOwner automationOwner, Set<AutomationResource> automationResources) {
        var enumSet = this.owned.get(automationOwner);
        if (enumSet != null && !automationResources.isEmpty()) {
            for (AutomationResource automationResource : automationResources) {
                Claim claim = this.claims.get(automationResource);
                if (claim != null && claim.owner == automationOwner) {
                    this.claims.remove(automationResource);
                    enumSet.remove(automationResource);
                }
            }
            if (enumSet.isEmpty()) {
                this.owned.remove(automationOwner);
            }
        }
    }

    public boolean acquire(AutomationOwner automationOwner, AutomationPriority automationPriority, AutomationResource automationResource, AutomationResource... automationResources) {
        var enumSet = EnumSet.of(automationResource, automationResources);
        return this.acquire(automationOwner, automationPriority, enumSet);
    }

    public boolean acquire(AutomationOwner automationOwner, AutomationPriority automationPriority, Set<AutomationResource> automationResources, boolean var4) {
        Objects.requireNonNull(automationOwner, "owner");
        Objects.requireNonNull(automationPriority, "priority");
        Objects.requireNonNull(automationResources, "resources");
        if (automationResources.isEmpty()) {
            return true;
        } else {
            Set<AutomationOwner> automationOwners = Collections.newSetFromMap(new IdentityHashMap());
            synchronized (this) {
                var iterator = automationResources.iterator();
                label77: while (true) {
                    if (iterator.hasNext()) {
                        AutomationResource automationResource = (AutomationResource) iterator.next();
                        Claim claim = this.claims.get(automationResource);
                        if (claim == null || 
                            claim.owner == automationOwner || 
                            claim.priority.weight() <= automationPriority.weight() && 
                            (claim.priority.weight() != automationPriority.weight() || 
                            var4)) {
                            continue;
                        }
                        return false;
                    }
                    iterator = automationResources.iterator();
                    while (true) {
                        if (!iterator.hasNext()) {
                            break label77;
                        }
                        AutomationResource automationResource2 = (AutomationResource) iterator.next();
                        Claim claim2 = this.claims.put(automationResource2, new Claim(automationOwner, automationPriority));
                        if (claim2 != null && claim2.owner != automationOwner) {
                            this.removeOwned(claim2.owner, automationResource2);
                            automationOwners.add(claim2.owner);
                        }
                        this.owned.computeIfAbsent(automationOwner, automationOwner2 -> EnumSet.noneOf(AutomationResource.class))
                            .add(automationResource2);
                    }
                }
            }
            automationOwners.forEach(automationOwner3 -> automationOwner3.onAutomationRevoked(RevocationReason.PREEMPTED));
            return true;
        }
    }

    public synchronized boolean isClaimed(AutomationResource automationResource) {
        return this.claims.containsKey(automationResource);
    }

    private AutomationCoordinator() {
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        this.revokeAll(RevocationReason.WORLD_CHANGE);
    }

    public synchronized void release(AutomationOwner automationOwner) {
        EnumSet<AutomationResource> enumSet = this.owned.remove(automationOwner);
        if (enumSet != null) {
            for (AutomationResource automationResource : enumSet) {
                Claim claim = this.claims.get(automationResource);
                if (claim != null && claim.owner == automationOwner) {
                    this.claims.remove(automationResource);
                }
            }
        }
    }

    public void revokeAll(RevocationReason revocationReason) {
        Set<AutomationOwner> automationOwners = Collections.newSetFromMap(new IdentityHashMap<>());
        synchronized (this) {
            automationOwners.addAll(this.owned.keySet());
            this.claims.clear();
            this.owned.clear();
        }
        automationOwners.forEach(automationOwner -> automationOwner.onAutomationRevoked(revocationReason));
    }

    public synchronized String ownerId(AutomationResource automationResource) {
        Claim claim = this.claims.get(automationResource);
        return claim == null ? null : claim.owner.automationId();
    }

    public boolean acquire(AutomationOwner automationOwner, AutomationPriority automationPriority, Set<AutomationResource> automationResources) {
        return this.acquire(automationOwner, automationPriority, automationResources, false);
    }

    public synchronized boolean isClaimedByOther(AutomationOwner automationOwner, AutomationResource automationResource) {
        Claim claim = this.claims.get(automationResource);
        return claim != null && claim.owner != automationOwner;
    }

    public synchronized boolean owns(AutomationOwner automationOwner, AutomationResource automationResource) {
        Claim claim = this.claims.get(automationResource);
        return claim != null && claim.owner == automationOwner;
    }

    private void removeOwned(AutomationOwner automationOwner, AutomationResource automationResource) {
        var enumSet = this.owned.get(automationOwner);
        if (enumSet != null) {
            enumSet.remove(automationResource);
            if (enumSet.isEmpty()) {
                this.owned.remove(automationOwner);
            }
        }
    }

    record Claim(AutomationOwner owner, AutomationPriority priority) {
    }

    public static enum RevocationReason {

        PREEMPTED, WORLD_CHANGE, DISCONNECT, SHUTDOWN
    }
}
