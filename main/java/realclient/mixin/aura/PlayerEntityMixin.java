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
    @Unique private boolean aura$restoreAttackYaw;
    @Unique private float aura$attackYawBefore;

    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void aura$attackHead(Entity target, CallbackInfo ci) {
        aura$restoreAttackYaw = false;
        if ((Object) this != MinecraftClient.getInstance().player) return;
        Angle angle = AngleConnection.INSTANCE.getMoveRotation();
        if (angle != null) {
            PlayerEntity player = (PlayerEntity) (Object) this;
            aura$attackYawBefore = player.getYaw();
            aura$restoreAttackYaw = true;
            player.setYaw(angle.getYaw());
        }
    }

    @Inject(method = "attack", at = @At("RETURN"), require = 0)
    private void aura$attackReturn(Entity target, CallbackInfo ci) {
        if (aura$restoreAttackYaw) {
            ((PlayerEntity) (Object) this).setYaw(aura$attackYawBefore);
            aura$restoreAttackYaw = false;
        }
    }
}
