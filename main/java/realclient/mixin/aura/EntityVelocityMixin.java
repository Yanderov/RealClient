package realclient.mixin.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.event.impl.PlayerVelocityStrafeEvent;

@Mixin(Entity.class)
public abstract class EntityVelocityMixin {
    @Unique
    private Vec3d realclient$velocityBefore;

    @Inject(method = "updateVelocity", at = @At("HEAD"))
    private void realclient$velocityHead(float speed, Vec3d movementInput, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        realclient$velocityBefore = self == MinecraftClient.getInstance().player ? self.getVelocity() : null;
    }

    @Inject(method = "updateVelocity", at = @At("TAIL"))
    private void realclient$velocityTail(float speed, Vec3d movementInput, CallbackInfo ci) {
        if (realclient$velocityBefore == null) return;
        Entity self = (Entity) (Object) this;
        Vec3d appliedVelocity = self.getVelocity().subtract(realclient$velocityBefore);
        PlayerVelocityStrafeEvent event = CombatRuntime.postEvent(
                new PlayerVelocityStrafeEvent(movementInput, speed, self.getYaw(), appliedVelocity));
        if (!event.getVelocity().equals(appliedVelocity)) {
            self.setVelocity(realclient$velocityBefore.add(event.getVelocity()));
        }
        realclient$velocityBefore = null;
    }
}
