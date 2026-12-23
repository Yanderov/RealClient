package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.movement.FreecamState;
import realclient.module.impl.visuals.SmoothCamera;

/** Smooth Camera: запоминает камеру до серверной телепортации и запускает плавный переход (Silent ClientTrapPacketMixin). */
@Environment(EnvType.CLIENT)
@Mixin(ClientPlayNetworkHandler.class)
public abstract class SmoothCameraTeleportMixin {

    @Unique
    private ClientPlayerEntity realclient$teleportPlayer;
    @Unique
    private Vec3d realclient$beforeTeleport = Vec3d.ZERO;
    @Unique
    private Vec3d realclient$beforeTeleportCamera = Vec3d.ZERO;

    @Inject(method = "onPlayerPositionLook", at = @At("HEAD"))
    private void realclient$captureTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo callback) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.isOnThread()) {
            this.realclient$teleportPlayer = null;
            if (SmoothCamera.getEnabled() != null
                && FreecamState.pos == null
                && client.player != null
                && client.player.age >= 5) {
                Camera camera = client.gameRenderer.getCamera();
                if (camera.isReady() && camera.getFocusedEntity() == client.player) {
                    this.realclient$teleportPlayer = client.player;
                    this.realclient$beforeTeleport = client.player.getEntityPos();
                    this.realclient$beforeTeleportCamera = camera.getCameraPos();
                }
            }
        }
    }

    @Inject(method = "onPlayerPositionLook", at = @At("TAIL"))
    private void realclient$animateTeleport(PlayerPositionLookS2CPacket packet, CallbackInfo callback) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = this.realclient$teleportPlayer;
        this.realclient$teleportPlayer = null;
        SmoothCamera module = SmoothCamera.getEnabled();
        if (module != null && player != null && player == client.player
            && this.realclient$beforeTeleport.squaredDistanceTo(player.getEntityPos()) >= 0.25) {
            module.onTeleport(player, this.realclient$beforeTeleportCamera);
        }
    }
}
