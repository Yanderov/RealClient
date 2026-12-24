package realclient.mixin.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConnection;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Unique private boolean realclient$restoreAttackYaw;
    @Unique private float realclient$attackYawBefore;

    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void realclient$attackHead(Entity target, CallbackInfo ci) {
        realclient$restoreAttackYaw = false;
        if ((Object) this != MinecraftClient.getInstance().player) return;
        Angle angle = AngleConnection.INSTANCE.getMoveRotation();
        if (angle != null) {
            PlayerEntity player = (PlayerEntity) (Object) this;
            realclient$attackYawBefore = player.getYaw();
            realclient$restoreAttackYaw = true;
            player.setYaw(angle.getYaw());
        }
    }

    @Inject(method = "attack", at = @At("RETURN"), require = 0)
    private void realclient$attackReturn(Entity target, CallbackInfo ci) {
        if (realclient$restoreAttackYaw) {
            ((PlayerEntity) (Object) this).setYaw(realclient$attackYawBefore);
            realclient$restoreAttackYaw = false;
        }
    }
}
