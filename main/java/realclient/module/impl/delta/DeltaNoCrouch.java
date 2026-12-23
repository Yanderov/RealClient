package realclient.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.util.PlayerInput;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/** Full logic port of Delta 3.0.14 No Crouch. */
@IModule(name = "No Crouch", description = "Убирает замедление от приседания на вашей стороне", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class DeltaNoCrouch extends Module {
    private boolean wasSneaking;

    @EventInit(4)
    private void onInput(EventInput event) {
        boolean sneaking = event.isSneak();
        boolean shouldSend = sneaking || wasSneaking;
        wasSneaking = sneaking;
        if (shouldSend && mc.player != null) {
            mc.player.networkHandler.sendPacket(createInputPacket(event, sneaking));
        }
        event.setSneak(false);
    }

    /**
     * Since 1.21.5 Mojang moved sneaking from ClientCommandC2SPacket to
     * PlayerInputC2SPacket. Keep Delta's server-side sneak bit when vanilla
     * subsequently sends another input update with the locally cleared bit.
     */
    @EventInit(4)
    private void onPacket(EventPacket event) {
        if (!event.isSend() || event.isCancelled()
                || !(event.getPacket() instanceof PlayerInputC2SPacket packet)) return;

        PlayerInput input = packet.input();
        if (input.sneak() == wasSneaking) return;

        event.cancel();
        if (mc.player != null) {
            mc.player.networkHandler.sendPacket(new PlayerInputC2SPacket(new PlayerInput(
                    input.forward(), input.backward(), input.left(), input.right(),
                    input.jump(), wasSneaking, input.sprint())));
        }
    }

    private static PlayerInputC2SPacket createInputPacket(EventInput event, boolean sneaking) {
        return new PlayerInputC2SPacket(new PlayerInput(
                event.getForward() > 0.0F,
                event.getForward() < 0.0F,
                event.getStrafe() > 0.0F,
                event.getStrafe() < 0.0F,
                event.isJump(),
                sneaking,
                event.isSprint()));
    }
}
