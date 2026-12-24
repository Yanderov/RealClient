package realclient.module.impl.combat.aura.event;

public abstract class CancellableEvent implements AuraEvent, Cancellable {
    private boolean cancelled;

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}
