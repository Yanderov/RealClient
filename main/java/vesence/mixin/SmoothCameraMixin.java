package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.movement.FreecamState;
import vesence.module.impl.visuals.CameraClip;
import vesence.module.impl.visuals.SmoothCamera;

/** Smooth Camera: сглаживание камеры третьего лица и переход при телепортации (Phobia CameraMixin). */
@Environment(EnvType.CLIENT)
@Mixin(value = Camera.class, priority = 1100)
public abstract class SmoothCameraMixin {

    @Shadow
    private boolean thirdPerson;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Unique
    private Entity vesence$smoothFocused;

    @Unique
    private boolean vesence$smoothInitialized;
    @Unique
    private Vec3d vesence$smoothPosition;
    @Unique
    private float vesence$smoothYaw;
    @Unique
    private float vesence$smoothPitch;

    @Inject(method = "update", at = @At("RETURN"))
    private void vesence$smoothThirdPersonCamera(World world, Entity focused, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
        Camera camera = (Camera) (Object) this;
        SmoothCamera module = SmoothCamera.getEnabled();
        MinecraftClient client = MinecraftClient.getInstance();
        if (module == null || focused == null || FreecamState.pos != null || FreecamState.exiting) {
            this.vesence$resetSmooth();
            return;
        }
        // Camera entity changed (bot session switch): the smoothed yaw/pitch/position of the
        // previous session must not sweep the view across the new session's angles.
        if (focused != this.vesence$smoothFocused) {
            this.vesence$smoothFocused = focused;
            this.vesence$resetSmooth();
        }
        Vec3d cameraPos = camera.getCameraPos();
        float cameraYaw = camera.getYaw();
        float cameraPitch = camera.getPitch();
        Vec3d teleported = module.teleportPosition(focused, cameraPos);
        if (client.options.getPerspective().isFirstPerson() || !this.thirdPerson) {
            this.vesence$resetSmooth();
            if (teleported != null) {
                this.setPos(teleported);
            }
        } else if (teleported != null) {
            this.vesence$smoothPosition = teleported;
            this.vesence$smoothYaw = cameraYaw;
            this.vesence$smoothPitch = cameraPitch;
            this.vesence$smoothInitialized = true;
            this.setPos(teleported);
        } else if (this.vesence$smoothInitialized && this.vesence$smoothPosition != null) {
            float factor = module.smoothingFactor();
            this.vesence$smoothYaw = this.vesence$smoothYaw + MathHelper.wrapDegrees(cameraYaw - this.vesence$smoothYaw) * factor;
            this.vesence$smoothPitch = this.vesence$smoothPitch + (cameraPitch - this.vesence$smoothPitch) * factor;
            Vec3d next = this.vesence$smoothPosition.lerp(cameraPos, factor);
            Vec3d offset = next.subtract(cameraPos);
            if (offset.lengthSquared() > 64.0) {
                next = cameraPos.add(offset.normalize().multiply(8.0));
            }
            // The lerped position can cut through terrain on fast turns: never leave the camera
            // inside a solid block (that is the random black-screen flash at some angles).
            if (client.world != null) {
                var blockPos = net.minecraft.util.math.BlockPos.ofFloored(next);
                if (!client.world.getBlockState(blockPos).getCollisionShape(client.world, blockPos).isEmpty()) {
                    next = cameraPos;
                }
            }
            if (!CameraClip.isActive() && client.world != null) {
                BlockHitResult hit = client.world.raycast(new RaycastContext(
                    cameraPos, next, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, focused));
                if (hit.getType() != HitResult.Type.MISS) {
                    Vec3d back = cameraPos.subtract(hit.getPos());
                    next = back.lengthSquared() > 0.0 ? hit.getPos().add(back.normalize().multiply(0.15)) : cameraPos;
                }
            }
            this.vesence$smoothPosition = next;
            this.setRotation(this.vesence$smoothYaw, this.vesence$smoothPitch);
            this.setPos(this.vesence$smoothPosition);
        } else {
            this.vesence$smoothPosition = cameraPos;
            this.vesence$smoothYaw = cameraYaw;
            this.vesence$smoothPitch = cameraPitch;
            this.vesence$smoothInitialized = true;
        }
    }

    @Unique
    private void vesence$resetSmooth() {
        this.vesence$smoothInitialized = false;
        this.vesence$smoothPosition = null;
    }
}
