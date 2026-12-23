package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;

@Mixin(PlayerEntity.class)
public abstract class NEWPlayerEntityMixin {
    @Unique private boolean newreleon$restoreAttackYaw;
    @Unique private float newreleon$attackYawBefore;

    @Inject(method = "attack", at = @At("HEAD"), require = 0)
    private void newreleon$attackHead(Entity target, CallbackInfo ci) {
        newreleon$restoreAttackYaw = false;
        if ((Object) this != MinecraftClient.getInstance().player) return;
        NEWAngle angle = NEWAngleConnection.INSTANCE.getMoveRotation();
        if (angle != null) {
            PlayerEntity player = (PlayerEntity) (Object) this;
            newreleon$attackYawBefore = player.getYaw();
            newreleon$restoreAttackYaw = true;
            player.setYaw(angle.getYaw());
        }
    }

    @Inject(method = "attack", at = @At("RETURN"), require = 0)
    private void newreleon$attackReturn(Entity target, CallbackInfo ci) {
        if (newreleon$restoreAttackYaw) {
            ((PlayerEntity) (Object) this).setYaw(newreleon$attackYawBefore);
            newreleon$restoreAttackYaw = false;
        }
    }
}
