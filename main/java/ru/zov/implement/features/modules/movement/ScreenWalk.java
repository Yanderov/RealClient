package ru.zov.implement.features.modules.movement;

import java.util.Arrays;

public final class ScreenWalk {
    private static final String[] MODES = {
            "FunTime", "SpookyTime", "HolyWorld", "ReallyWorld", "CopyTime", "Vanilla"
    };
    private static String bypassMode = "FunTime";

    private ScreenWalk() {}

    public static String getBypassMode() {
        return bypassMode;
    }

    public static void setBypassMode(String mode) {
        bypassMode = Arrays.stream(MODES)
                .filter(candidate -> candidate.equalsIgnoreCase(mode))
                .findFirst()
                .orElse("Vanilla");
    }

    public static boolean isBypassMode(String... modes) {
        String selected = getBypassMode();
        return Arrays.stream(modes).anyMatch(selected::equalsIgnoreCase);
    }
}
