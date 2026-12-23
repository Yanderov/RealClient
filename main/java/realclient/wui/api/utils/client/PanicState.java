package realclient.wui.api.utils.client;

/** The client has no panic mode; kept for the wonderful UI code that checks it. */
public final class PanicState {
    private PanicState() {
    }

    public static boolean isActive() {
        return false;
    }
}
