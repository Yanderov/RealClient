package realclient.mixin;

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
import realclient.module.impl.movement.FreecamState;
import realclient.module.impl.visuals.CameraClip;
import realclient.module.impl.visuals.SmoothCamera;

/** Smooth Camera: сглаживание камеры третьего лица и переход при телепортации (Silent CameraMixin). */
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
    private Entity realclient$smoothFocused;

    @Unique
    private boolean realclient$smoothInitialized;
    @Unique
    private Vec3d realclient$smoothPosition;
    @Unique
    private float realclient$smoothYaw;
    @Unique
    private float realclient$smoothPitch;

    @Inject(method = "update", at = @At("RETURN"))
    private void realclient$smoothThirdPersonCamera(World world, Entity focused, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
        Camera camera = (Camera) (Object) this;
        SmoothCamera module = SmoothCamera.getEnabled();
        MinecraftClient client = MinecraftClient.getInstance();
        if (module == null || focused == null || FreecamState.pos != null || FreecamState.exiting) {
            this.realclient$resetSmooth();
            return;
        }
        // Camera entity changed (bot session switch): the smoothed yaw/pitch/position of the
        // previous session must not sweep the view across the new session's angles.
        if (focused != this.realclient$smoothFocused) {
            this.realclient$smoothFocused = focused;
            this.realclient$resetSmooth();
        }
        Vec3d cameraPos = camera.getCameraPos();
        float cameraYaw = camera.getYaw();
        float cameraPitch = camera.getPitch();
        Vec3d teleported = module.teleportPosition(focused, cameraPos);
        if (client.options.getPerspective().isFirstPerson() || !this.thirdPerson) {
            this.realclient$resetSmooth();
            if (teleported != null) {
                this.setPos(teleported);
            }
        } else if (teleported != null) {
            this.realclient$smoothPosition = teleported;
            this.realclient$smoothYaw = cameraYaw;
            this.realclient$smoothPitch = cameraPitch;
            this.realclient$smoothInitialized = true;
            this.setPos(teleported);
        } else if (this.realclient$smoothInitialized && this.realclient$smoothPosition != null) {
            float factor = module.smoothingFactor();
            this.realclient$smoothYaw = this.realclient$smoothYaw + MathHelper.wrapDegrees(cameraYaw - this.realclient$smoothYaw) * factor;
            this.realclient$smoothPitch = this.realclient$smoothPitch + (cameraPitch - this.realclient$smoothPitch) * factor;
            Vec3d next = this.realclient$smoothPosition.lerp(cameraPos, factor);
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
            this.realclient$smoothPosition = next;
            this.setRotation(this.realclient$smoothYaw, this.realclient$smoothPitch);
            this.setPos(this.realclient$smoothPosition);
        } else {
            this.realclient$smoothPosition = cameraPos;
            this.realclient$smoothYaw = cameraYaw;
            this.realclient$smoothPitch = cameraPitch;
            this.realclient$smoothInitialized = true;
        }
    }

    @Unique
    private void realclient$resetSmooth() {
        this.realclient$smoothInitialized = false;
        this.realclient$smoothPosition = null;
    }
}
