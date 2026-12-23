package realclient.ui;

public final class MainScreenHelper {
    public static boolean bypassOnce = false;
    public static boolean allowVanillaTitleOnce = false;
    public static boolean allowVanillaMultiplayerOnce = false;

    private MainScreenHelper() {}

    public static void allowVanillaMenuChain() {
        allowVanillaTitleOnce = true;
        allowVanillaMultiplayerOnce = true;
    }

    public static void clearVanillaBypass() {
        allowVanillaTitleOnce = false;
        allowVanillaMultiplayerOnce = false;
    }
}
