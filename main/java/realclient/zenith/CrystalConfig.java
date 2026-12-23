package realclient.zenith;

public record CrystalConfig(
    boolean reallyWorld,
    float placeRange,
    float breakRange,
    int actions,
    int placeDelay,
    int breakDelay,
    float rotationSpeed,
    CrystalConfig.SwapMode swap,
    boolean instantBreak,
    boolean instantPlace,
    boolean varyRotation,
    boolean throughWalls,
    boolean strictReach,
    boolean noRotate,
    boolean sameTickChain,
    boolean packetMine,
    boolean idPredict
) {
    public static final CrystalConfig CRYSTAL_CONFIG = new CrystalConfig(
        false, 4.5F, 3.0F, 1, 0, 0, 180.0F, CrystalConfig.SwapMode.KEEP, false, false, true, false, true, false, false, false, false
    );
    public static final CrystalConfig CRYSTAL_CONFIG2 = new CrystalConfig(
        true, 4.5F, 3.0F, 2, 0, 0, 180.0F, CrystalConfig.SwapMode.KEEP, true, false, true, false, true, false, false, false, false
    );
    public static final CrystalConfig[] CRYSTAL_CONFIGS = new CrystalConfig[]{
        CRYSTAL_CONFIG, CRYSTAL_CONFIG2
    };

    public CrystalConfig(
        boolean flag,
        float value,
        float value2,
        int max,
        int value3,
        int value4,
        float value5,
        CrystalConfig.SwapMode swapMode,
        boolean isEnabled,
        boolean flag2,
        boolean isEnabled2,
        boolean isEnabled3,
        boolean isEnabled4
    ) {
        this(flag, value, value2, max, value3, value4, value5, swapMode, isEnabled, flag2, isEnabled2, isEnabled3, isEnabled4, false, false, false, false);
    }

    public static enum SwapMode {
        KEEP,
        SILENT,
        OFF;
    }
}
