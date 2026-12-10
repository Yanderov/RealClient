package vesence.mixin;

import vesence.utils.phobia.access.PositionInterpolatorTargets;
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
    private Vec3d phobia$targetPos;

    @Unique
    private float phobia$targetYaw;

    @Unique
    private float phobia$targetPitch;

    @Inject(method = "refreshPositionAndAngles", at = @At("HEAD"))
    private void phobia$captureTarget(Vec3d pos, float yaw, float pitch, CallbackInfo callback) {
        this.phobia$targetPos = pos;
        this.phobia$targetYaw = yaw;
        this.phobia$targetPitch = pitch;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void phobia$clearTarget(CallbackInfo callback) {
        this.phobia$targetPos = null;
    }

    @Override
    public Vec3d phobia$targetPos() {
        return this.phobia$targetPos;
    }

    @Override
    public float phobia$targetYaw(float fallback) {
        return this.phobia$targetPos == null ? fallback : this.phobia$targetYaw;
    }

    @Override
    public float phobia$targetPitch(float fallback) {
        return this.phobia$targetPos == null ? fallback : this.phobia$targetPitch;
    }
}
