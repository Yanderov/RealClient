package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.Ambience;

@Environment(EnvType.CLIENT)
@Mixin(SkyRendering.class)
public class SkyRenderingMixin {

    private static boolean vesence$skyActive() {
        try {
            Ambience amb = Ambience.getInstance();
            return amb != null && amb.enable && Ambience.skyShader.get();
        } catch (Throwable t) {
            return false;
        }
    }

    @Inject(method = "renderTopSky", at = @At("HEAD"), cancellable = true)
    private void vesence$renderTopSky(int color, CallbackInfo ci) {
        if (!vesence$skyActive()) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            Camera camera = mc.gameRenderer != null ? mc.gameRenderer.getCamera() : null;
            if (camera != null) {
                Ambience amb = Ambience.getInstance();
                boolean fogOn = Ambience.fog.is(Ambience.FOG_OVERRIDE) || Ambience.fog.is(Ambience.FOG_CLEAR);
                int fogRgb = amb.getFogColorValue();
                float fogBlend = Ambience.fog.is(Ambience.FOG_OVERRIDE) ? 0.85F : 0.45F;
                vesence.renderengine.render.SkyShaderRenderer.getInstance().render(
                        Ambience.getSkyRenderMode(), camera,
                        Ambience.skySpeed.get().floatValue(), Ambience.skyIntensity.get().floatValue(),
                        fogOn, fogRgb, fogBlend);
            }
        } catch (Exception ignored) {
        }
        ci.cancel();
    }

    @Inject(method = "renderSkyDark", at = @At("HEAD"), cancellable = true)
    private void vesence$renderSkyDark(CallbackInfo ci) {
        if (vesence$skyActive()) ci.cancel();
    }

    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
    private void vesence$renderGlowingSky(net.minecraft.client.util.math.MatrixStack matrices, float tickDelta, int color, CallbackInfo ci) {
        if (vesence$skyActive()) ci.cancel();
    }

    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void vesence$renderEndSky(CallbackInfo ci) {
        if (vesence$skyActive()) ci.cancel();
    }
}
