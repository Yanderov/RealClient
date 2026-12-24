package realclient.mixin.aura;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import realclient.module.impl.combat.aura.AngleConnection;

@Mixin(Item.class)
public abstract class ItemMixin {
    @Redirect(method = "raycast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/PlayerEntity;getPitch()F"), require = 0)
    private static float realclient$pitch(PlayerEntity player) {
        return AngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? AngleConnection.INSTANCE.getPacketPitch() : player.getPitch();
    }

    @Redirect(method = "raycast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/PlayerEntity;getYaw()F"), require = 0)
    private static float realclient$yaw(PlayerEntity player) {
        return AngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? AngleConnection.INSTANCE.getPacketYaw() : player.getYaw();
    }
}
