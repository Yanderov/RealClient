package realclient.zenith;

/**
 * Zenith's "inventory" settings (stand still / custom click handling around inventory clicks).
 * This client does not have that mode, so every query answers "off" and the code ported from Zenith
 * takes its plain click path.
 */
public final class InventorySetting {
    public static final InventorySetting INSTANCE = new InventorySetting();

    private InventorySetting() {
    }

    public boolean isSelected2() {
        return false;
    }

    public boolean isSelected3() {
        return false;
    }

    public boolean check() {
        return false;
    }

    public boolean isCustom() {
        return false;
    }
}
