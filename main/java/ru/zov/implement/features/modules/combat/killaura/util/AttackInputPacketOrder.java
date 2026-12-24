package ru.zov.implement.features.modules.combat.killaura.util;

import java.util.Objects;

public final class AttackInputPacketOrder {
    public static void execute(
            Runnable sendNeutralInput,
            Runnable sendAttack,
            Runnable restoreInput) {
        Objects.requireNonNull(sendNeutralInput, "sendNeutralInput");
        Objects.requireNonNull(sendAttack, "sendAttack");
        Objects.requireNonNull(restoreInput, "restoreInput");

        sendNeutralInput.run();
        try {
            sendAttack.run();
        } finally {
            restoreInput.run();
        }
    }

    private AttackInputPacketOrder() {
    }
}
