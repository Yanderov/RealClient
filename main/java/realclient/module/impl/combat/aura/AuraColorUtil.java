package realclient.module.impl.combat.aura;

public final class AuraColorUtil {
    private AuraColorUtil() {
    }
    public static int rgba(int red, int green, int blue, int alpha) {
        return (alpha & 255) << 24 | (red & 255) << 16 | (green & 255) << 8 | blue & 255;
    }
}
