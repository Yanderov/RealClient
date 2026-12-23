package realclient.mixin;

import realclient.utils.silentrot.access.PositionInterpolatorTargets;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(PositionInterpolator.class)
public abstract class PositionInterpolatorTargetMixin implements PositionInterpolatorTargets {

    @Unique
    private Vec3d silentrot$targetPos;

    @Unique
    private float silentrot$targetYaw;

    @Unique
    private float silentrot$targetPitch;

    @Inject(method = "refreshPositionAndAngles", at = @At("HEAD"))
    private void silentrot$captureTarget(Vec3d pos, float yaw, float pitch, CallbackInfo callback) {
        this.silentrot$targetPos = pos;
        this.silentrot$targetYaw = yaw;
        this.silentrot$targetPitch = pitch;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void silentrot$clearTarget(CallbackInfo callback) {
        this.silentrot$targetPos = null;
    }

    @Override
    public Vec3d silentrot$targetPos() {
        return this.silentrot$targetPos;
    }

    @Override
    public float silentrot$targetYaw(float fallback) {
        return this.silentrot$targetPos == null ? fallback : this.silentrot$targetYaw;
    }

    @Override
    public float silentrot$targetPitch(float fallback) {
        return this.silentrot$targetPos == null ? fallback : this.silentrot$targetPitch;
    }
}
