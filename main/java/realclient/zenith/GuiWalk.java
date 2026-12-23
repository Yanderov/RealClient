package realclient.zenith;

/** Zenith's GuiWalk delays inventory clicks while a screen is open; absent here, so nothing is ever pending. */
public final class GuiWalk {
    public static final GuiWalk INSTANCE = new GuiWalk();

    private GuiWalk() {
    }

    public boolean isValidValue(int slot) {
        return false;
    }

    public boolean pending() {
        return false;
    }

    public void run4() {
    }

    public void run3() {
    }
}
