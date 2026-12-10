package ru.zov.implement.features.modules.combat.killaura.util;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;

public final class AuraGuiAttackPolicy {
    public static boolean blocksAttack(boolean enabled, Screen screen) {
        return blocksServerContainer(
                enabled,
                screen instanceof GenericContainerScreen);
    }

    static boolean blocksServerContainer(
            boolean enabled,
            boolean serverContainerOpen) {
        return enabled && serverContainerOpen;
    }

    private AuraGuiAttackPolicy() {
    }
}
