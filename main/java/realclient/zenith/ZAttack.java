package realclient.zenith;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;

/** Attack helper from Zenith's AttackUtil. */
public final class ZAttack {
    /** Counts attacks for the Neuro rotation nets (they watch the attack cooldown reset). */
    public static volatile int attackCounter;

    private ZAttack() {
    }

    public static void attackEntity(Entity target) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.interactionManager == null || target == null) {
            return;
        }
        mc.interactionManager.attackEntity(mc.player, target);
        mc.player.swingHand(Hand.MAIN_HAND);
        attackCounter++;
    }
}
