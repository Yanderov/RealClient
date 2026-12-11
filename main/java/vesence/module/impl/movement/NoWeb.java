package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.mixin.ClientPlayerInteractionManagerAccessor;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * Free movement in cobwebs (ported from Dimasik's NoWeb): ReallyWorld locks Y and applies
 * a fixed motion speed, Custom uses the sliders, Break additionally sends a
 * STOP_DESTROY_BLOCK at the web once per entry (gated by NoWebController).
 */
@IModule(name = "NoWeb", description = "Свободное перемещение в паутине", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class NoWeb extends Module {
    private final ModeSetting mode = new ModeSetting("Мод", "ReallyWorld", "ReallyWorld", "Break", "Custom");
    private final SliderSetting speed = (SliderSetting) new SliderSetting("Скорость", 0.21, 0.1, 1.0, 0.01)
            .hidden(() -> !mode.is("Custom"));
    private final SliderSetting speedY = (SliderSetting) new SliderSetting("Скорость по Y", 0.9, 0.1, 2.0, 0.01)
            .hidden(() -> !mode.is("Custom"));

    private boolean wasInWeb;

    public NoWeb() {
        addSettings(new Setting[]{mode, speed, speedY});
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.player == null || mc.world == null) {
            this.wasInWeb = false;
            return;
        }
        BlockPos webPos = findCobweb();
        boolean inWeb = webPos != null;
        if (!inWeb) {
            this.wasInWeb = false;
            return;
        }

        if (mode.is("Break") && !this.wasInWeb
                && (NoWebController.INSTANCE == null || NoWebController.INSTANCE.enable)
                && mc.interactionManager != null) {
            try {
                ((ClientPlayerInteractionManagerAccessor) mc.interactionManager)
                        .invokeSendSequencedPacket(mc.world, sequence -> new PlayerActionC2SPacket(
                                PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, webPos, Direction.UP, sequence));
            } catch (Throwable ignored) {
            }
        }
        this.wasInWeb = true;

        double ySpeed = mode.is("Custom") ? speedY.get().doubleValue() : 0.9;
        double y = 0.0;
        if (mc.options.jumpKey.isPressed()) y = ySpeed;
        else if (mc.options.sneakKey.isPressed()) y = -ySpeed;

        double moveSpeed = mode.is("Custom") ? speed.get().doubleValue() : 0.21;
        Vec3d velocity = mc.player.getVelocity();
        Vec2f input = mc.player.input.getMovementInput();
        if (input.length() > 0.01F) {
            double yawRad = Math.toRadians(mc.player.getYaw());
            double forwardX = -Math.sin(yawRad);
            double forwardZ = Math.cos(yawRad);
            double leftX = forwardZ;
            double leftZ = -forwardX;
            double wishX = forwardX * input.y + leftX * input.x;
            double wishZ = forwardZ * input.y + leftZ * input.x;
            double length = Math.hypot(wishX, wishZ);
            if (length > 1.0E-4) {
                mc.player.setVelocity(wishX / length * moveSpeed, y, wishZ / length * moveSpeed);
                return;
            }
        }
        mc.player.setVelocity(velocity.x, y, velocity.z);
    }

    private BlockPos findCobweb() {
        var box = mc.player.getBoundingBox();
        BlockPos min = BlockPos.ofFloored(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (mc.world.getBlockState(pos).isOf(Blocks.COBWEB)) return pos.toImmutable();
        }
        return null;
    }
}
