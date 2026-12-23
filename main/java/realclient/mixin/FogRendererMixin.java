package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.Ambience;

@Environment(EnvType.CLIENT)
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private static void onGetFogColor(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfoReturnable<Vector4f> cir) {
        Ambience ambience = Ambience.getInstance();
        if (ambience != null && Ambience.isEnabled() && ambience.shouldOverrideFogColor()) {
            int color = ambience.getFogColorValue();
            float r = ((color >> 16) & 0xFF) / 255.0f;
            float g = ((color >> 8) & 0xFF) / 255.0f;
            float b = (color & 0xFF) / 255.0f;
            cir.setReturnValue(new Vector4f(r, g, b, 1.0f));
        }
    }

    @Redirect(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/render/fog/FogData;renderDistanceStart:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void realclient$writeRenderDistanceFogStart(FogData fogData, float original) {
        fogData.renderDistanceStart = realclient$resolveNormalFogDistance(original, true);
    }

    @Redirect(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/render/fog/FogData;renderDistanceEnd:F",
                    opcode = Opcodes.PUTFIELD
            )
    )
    private void realclient$writeRenderDistanceFogEnd(FogData fogData, float original) {
        fogData.renderDistanceEnd = realclient$resolveNormalFogDistance(original, false);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 0,
            argsOnly = true,
            require = 0
    )
    private float realclient$environmentalFogStart(float original) {
        return realclient$resolveFogDistance(original, true, 0);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 1,
            argsOnly = true,
            require = 0
    )
    private float realclient$environmentalFogEnd(float original) {
        return realclient$resolveFogDistance(original, false, 1);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 2,
            argsOnly = true,
            require = 0
    )
    private float realclient$renderDistanceFogStart(float original) {
        return realclient$resolveFogDistance(original, true, 2);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 3,
            argsOnly = true,
            require = 0
    )
    private float realclient$renderDistanceFogEnd(float original) {
        return realclient$resolveFogDistance(original, false, 3);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 4,
            argsOnly = true,
            require = 0
    )
    private float realclient$skyFogEnd(float original) {
        return realclient$resolveFogDistance(original, false, 4);
    }

    @ModifyVariable(
            method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
            at = @At("HEAD"),
            ordinal = 5,
            argsOnly = true,
            require = 0
    )
    private float realclient$cloudFogEnd(float original) {
        return realclient$resolveFogDistance(original, false, 5);
    }

    @Unique
    private static float realclient$resolveFogDistance(float original, boolean start, int channel) {
        Ambience ambience = Ambience.getInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (ambience == null || !Ambience.isEnabled()
                || client == null || client.gameRenderer == null
                || client.world == null || client.player == null) {
            return original;
        }

        // The donor's normal fog changes only the render-distance pair
        // (ordinals 2 and 3) and uses its multipliers without extra clamping.
        if (channel == 2 || channel == 3) {
            return realclient$resolveNormalFogDistance(original, start);
        }
        if (ambience.isFogClearMode() || Ambience.isNormalTypeSelected()) return original;

        // Keep the target client's existing volumetric modes isolated from the
        // normal-fog port.
        Ambience activeAmbience = realclient$activeAmbience();
        if (activeAmbience == null || !activeAmbience.shouldOverrideFogChannel(channel)) return original;
        if (activeAmbience.shouldClearFogChannel(channel)) {
            return start ? 1.0E7F : 1.0E7F + 1.0F;
        }

        float viewDistance = client.gameRenderer.getFarPlaneDistance();
        return start
                ? activeAmbience.getFogStartDistance(viewDistance)
                : activeAmbience.getFogEndDistance(viewDistance);
    }

    @Unique
    private static float realclient$resolveNormalFogDistance(float original, boolean start) {
        Ambience ambience = Ambience.getInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (ambience == null || !Ambience.isEnabled()
                || client == null || client.gameRenderer == null
                || client.world == null || client.player == null) {
            return original;
        }
        if (ambience.isFogClearMode()) {
            return start ? 1.0E7F : 1.0E7F + 1.0F;
        }
        if (!ambience.isFogOverrideMode() || !Ambience.isNormalTypeSelected()) {
            return original;
        }

        float viewDistance = client.gameRenderer.getFarPlaneDistance();
        float fogEnd = viewDistance * ambience.getFogEndMultiplier();
        return start ? fogEnd * ambience.getFogStartMultiplier() : fogEnd;
    }

    @Unique
    private static Ambience realclient$activeAmbience() {
        Ambience ambience = Ambience.getInstance();
        MinecraftClient client = MinecraftClient.getInstance();
        if (ambience == null || !Ambience.isEnabled()
                || client == null || client.gameRenderer == null
                || client.world == null || client.player == null) {
            return null;
        }

        Camera camera = client.gameRenderer.getCamera();
        return ambience.shouldApplyFog(camera) ? ambience : null;
    }
}
