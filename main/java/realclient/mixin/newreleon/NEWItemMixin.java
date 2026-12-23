package realclient.mixin.newreleon;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

@Mixin(Item.class)
public abstract class NEWItemMixin {
    @Redirect(method = "raycast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/PlayerEntity;getPitch()F"), require = 0)
    private static float newreleon$pitch(PlayerEntity player) {
        return NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? NEWAngleConnection.INSTANCE.getPacketPitch() : player.getPitch();
    }

    @Redirect(method = "raycast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/player/PlayerEntity;getYaw()F"), require = 0)
    private static float newreleon$yaw(PlayerEntity player) {
        return NEWAngleConnection.INSTANCE.shouldApplyPacketRotation()
                ? NEWAngleConnection.INSTANCE.getPacketYaw() : player.getYaw();
    }
}
