package realclient.mixin.newreleon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.NEWRealClientIntegration;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.event.impl.NEWCameraPositionEvent;

@Mixin(Camera.class)
public abstract class NEWCameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getYaw(F)F"))
    private float newreleon$yaw(float original) {
        NEWAngle angle = newreleon$legitAngle();
        return angle != null ? angle.getYaw() : original;
    }

    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getPitch(F)F"))
    private float newreleon$pitch(float original) {
        NEWAngle angle = newreleon$legitAngle();
        return angle != null ? angle.getPitch() : original;
    }

    private NEWAngle newreleon$legitAngle() {
        if (NEWRealClientIntegration.isFreeLookActive()) {
            return null;
        }
        NEWAttackAura aura = NEWAttackAura.getInstance();
        return aura != null && aura.isEnabled() && aura.isLegitMode()
                ? NEWAngleConnection.INSTANCE.getCurrentAngle() : null;
    }

    @Inject(method = "setPos(Lnet/minecraft/util/math/Vec3d;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void newreleon$cameraPosition(Vec3d pos, CallbackInfo ci) {
        NEWCameraPositionEvent event = NEWCombatRuntime.postEvent(new NEWCameraPositionEvent(pos));
        Vec3d nextPos = event.getPos();
        if (nextPos == null || !Double.isFinite(nextPos.x) || !Double.isFinite(nextPos.y) || !Double.isFinite(nextPos.z)) return;
        if (nextPos.squaredDistanceTo(pos) <= 1.0E-8D) return;
        setPos(nextPos.x, nextPos.y, nextPos.z);
        ci.cancel();
    }
}
