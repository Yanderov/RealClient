package realclient.mixin.aura;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.RealClientIntegration;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.event.impl.CameraPositionEvent;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getYaw(F)F"))
    private float realclient$yaw(float original) {
        Angle angle = realclient$legitAngle();
        return angle != null ? angle.getYaw() : original;
    }

    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getPitch(F)F"))
    private float realclient$pitch(float original) {
        Angle angle = realclient$legitAngle();
        return angle != null ? angle.getPitch() : original;
    }

    private Angle realclient$legitAngle() {
        if (RealClientIntegration.isFreeLookActive()) {
            return null;
        }
        AttackAura aura = AttackAura.getInstance();
        return aura != null && aura.isEnabled() && aura.isLegitMode()
                ? AngleConnection.INSTANCE.getCurrentAngle() : null;
    }

    @Inject(method = "setPos(Lnet/minecraft/util/math/Vec3d;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void realclient$cameraPosition(Vec3d pos, CallbackInfo ci) {
        CameraPositionEvent event = CombatRuntime.postEvent(new CameraPositionEvent(pos));
        Vec3d nextPos = event.getPos();
        if (nextPos == null || !Double.isFinite(nextPos.x) || !Double.isFinite(nextPos.y) || !Double.isFinite(nextPos.z)) return;
        if (nextPos.squaredDistanceTo(pos) <= 1.0E-8D) return;
        setPos(nextPos.x, nextPos.y, nextPos.z);
        ci.cancel();
    }
}
