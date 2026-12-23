package realclient.module.impl.combat.newreleon;

public final class NEWColorUtil {
    private NEWColorUtil() {
    }
    public static int rgba(int red, int green, int blue, int alpha) {
        return (alpha & 255) << 24 | (red & 255) << 16 | (green & 255) << 8 | blue & 255;
    }
}
