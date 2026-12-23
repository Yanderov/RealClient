package realclient.module.impl.combat.newreleon.event;

public abstract class NEWCancellableEvent implements NEWEvent, NEWCancellable {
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
