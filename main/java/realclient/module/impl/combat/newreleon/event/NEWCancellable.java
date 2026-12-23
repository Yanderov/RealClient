package realclient.module.impl.combat.newreleon.event;

public interface NEWCancellable {
    boolean isCancelled();

    void setCancelled(boolean cancelled);

    default void cancel() {
        setCancelled(true);
    }
}
