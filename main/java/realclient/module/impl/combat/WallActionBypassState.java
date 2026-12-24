package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PendingUpdateManager;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;

/**
 * Yarn port of Dimasik's WallActionBypassState.
 * Source: offhand totem required, ViaVersion protocol >= 1.21 (or absent), and the
 * rotation packet is created through a block-state prediction sequence.
 * RealClient has no ViaVersion target-version query, so the protocol gate is
 * satisfied when no ViaFabricPlus integration is present (matching source's
 * null-protocol branch), and the sequence comes from the world's pending update
 * manager, exactly as PlayerInteractionHelper.sendUsePacket does.
 */
@Environment(EnvType.CLIENT)
public final class WallActionBypassState {
    private WallActionBypassState() {
    }

    public static boolean isValid() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null
                && mc.world != null
                && mc.getNetworkHandler() != null
                && mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
    }

    public static Packet<?> scanPacket(float value, float delta) {
        if (!isValid()) {
            return null;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        PendingUpdateManager pending = null;
        try {
            pending = mc.world.getPendingUpdateManager().incrementSequence();
            return new PlayerInteractItemC2SPacket(Hand.OFF_HAND, pending.getSequence(), value, delta);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (pending != null) {
                try {
                    pending.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
