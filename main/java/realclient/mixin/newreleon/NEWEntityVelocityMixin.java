package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWPlayerVelocityStrafeEvent;

@Mixin(Entity.class)
public abstract class NEWEntityVelocityMixin {
    @Unique
    private Vec3d newreleon$velocityBefore;

    @Inject(method = "updateVelocity", at = @At("HEAD"))
    private void newreleon$velocityHead(float speed, Vec3d movementInput, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        newreleon$velocityBefore = self == MinecraftClient.getInstance().player ? self.getVelocity() : null;
    }

    @Inject(method = "updateVelocity", at = @At("TAIL"))
    private void newreleon$velocityTail(float speed, Vec3d movementInput, CallbackInfo ci) {
        if (newreleon$velocityBefore == null) return;
        Entity self = (Entity) (Object) this;
        Vec3d appliedVelocity = self.getVelocity().subtract(newreleon$velocityBefore);
        NEWPlayerVelocityStrafeEvent event = NEWCombatRuntime.postEvent(
                new NEWPlayerVelocityStrafeEvent(movementInput, speed, self.getYaw(), appliedVelocity));
        if (!event.getVelocity().equals(appliedVelocity)) {
            self.setVelocity(newreleon$velocityBefore.add(event.getVelocity()));
        }
        newreleon$velocityBefore = null;
    }
}
