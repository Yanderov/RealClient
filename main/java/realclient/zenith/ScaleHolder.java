package realclient.zenith;

public final class ScaleHolder {
    private static volatile float value = 1.0F;

    private ScaleHolder() {
    }

    public static float getValue() {
        return value;
    }

    public static void handleValue(float value2) {
        if (Float.isFinite(value2) && value2 > 0.0F) {
            value = value2;
        }
    }
}
