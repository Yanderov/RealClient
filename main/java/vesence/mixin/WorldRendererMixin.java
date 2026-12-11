package vesence.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.renderengine.EntityFramebufferCaptureManager;
import vesence.renderengine.FrameEntityIndex;
import vesence.renderengine.FrameEntityRenderStateCache;
import vesence.event.EventManager;
import vesence.event.render.EventRender3D;
import vesence.event.render.WorldRenderEvent;
import vesence.renderengine.providers.GlState;
import vesence.module.impl.visuals.Ambience;
import vesence.module.impl.visuals.ImpactNova;
import vesence.module.impl.visuals.ChunksAnimation;
import vesence.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
@Mixin({ WorldRenderer.class })
public class WorldRendererMixin {
   @Unique
   private final MatrixStack vesence$eventMatrixStack = new MatrixStack();
   @Unique
   private float vesence$chunksAnimationOffset;

   @Inject(method = "drawEntityOutlinesFramebuffer", at = @At("HEAD"), cancellable = true, require = 0)
   private void vesence$impactNovaOutline(CallbackInfo ci) {
      if (Vesence.get == null || Vesence.get.manager == null) return;
      ImpactNova nova = Vesence.get.manager.get(ImpactNova.class);
      if (nova == null || !nova.enable || !nova.updateNova()) return;
      net.minecraft.client.gl.Framebuffer outline = ((WorldRendererAccessor) (Object) this)
              .vesence$getEntityOutlineFramebufferRaw();
      if (outline == null) return;
      nova.renderNova(outline);
      ci.cancel();
   }

   @Inject(method = "render", at = @At("HEAD"))
   private void vesence$chunksAnimationHead(
           ObjectAllocator allocator,
           RenderTickCounter tickCounter,
           boolean renderBlockOutline,
           Camera camera,
           Matrix4f positionMatrix,
           Matrix4f basicProjectionMatrix,
           Matrix4f projectionMatrix,
           GpuBufferSlice fog,
           Vector4f fogColor,
           boolean shouldRenderSky,
           CallbackInfo ci) {
      MinecraftClient frameClient = MinecraftClient.getInstance();
      net.minecraft.client.world.ClientWorld frameWorld = frameClient != null ? frameClient.world : null;
      FrameEntityIndex.beginFrame(frameWorld);
      FrameEntityRenderStateCache.beginFrame(frameWorld);
      vesence.module.impl.visuals.ShaderESP esp = vesence.module.impl.visuals.ShaderESP.INSTANCE;
      if (esp != null) {
         esp.beginCaptureFrame(camera);
      }
      ChunksAnimation anim = ChunksAnimation.INSTANCE;
      vesence$chunksAnimationOffset = 0.0F;
      if (anim != null && anim.enable) {
         float offset = anim.computeOffsetY();
         vesence$chunksAnimationOffset = offset;
         if (offset != 0.0F) {
            positionMatrix.translate(0.0F, offset, 0.0F);
         }
      }
   }

   @Inject(method = { "render" }, at = { @At("RETURN") })
   private void publishWorldRenderEvent(
           ObjectAllocator allocator,
           RenderTickCounter tickCounter,
           boolean renderBlockOutline,
           Camera camera,
           Matrix4f positionMatrix,
           Matrix4f basicProjectionMatrix,
           Matrix4f projectionMatrix,
           GpuBufferSlice fog,
           Vector4f fogColor,
           boolean shouldRenderSky,
           CallbackInfo ci) {

      ChunksAnimation anim = ChunksAnimation.INSTANCE;
      float animationOffset = vesence$chunksAnimationOffset;
      vesence$chunksAnimationOffset = 0.0F;
      if (anim != null && animationOffset != 0.0F) {
         positionMatrix.translate(0.0F, -animationOffset, 0.0F);
      }

      try {
         vesence.module.impl.visuals.KillEffect killEffect = vesence.module.impl.visuals.KillEffect.INSTANCE;
         if (killEffect != null && killEffect.isMatrixRenderingActive() && camera != null) {
            killEffect.renderScanWaves(basicProjectionMatrix, positionMatrix, camera.getCameraPos());
         }
      } catch (Exception ignored) {
      }

      try {
         vesence.module.impl.visuals.Ambience ambience = vesence.module.impl.visuals.Ambience.getInstance();
         if (ambience != null && ambience.isBlurEnabled()) {
            ambience.renderFogBlur();
         }
      } catch (Exception ignored) {
      }

      MatrixStack stack = vesence$eventMatrixStack;
      while (!stack.isEmpty()) stack.pop();
      stack.loadIdentity();
      stack.multiplyPositionMatrix(positionMatrix);

      vesence.utils.other.Mathf.captureProjectionMatrices(basicProjectionMatrix, positionMatrix);

      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && vesence$needsWorldRenderEvent()) {
         GameRenderer gameRenderer = client.gameRenderer;
         if (gameRenderer != null && camera != null) {
            GlState.Snapshot snapshot = GlState.push();
            vesence.utils.render.world.WorldRenderer worldRenderer = null;

            try {
               worldRenderer = vesence.utils.render.world.WorldRenderer.begin(client, tickCounter, camera,
                       positionMatrix, projectionMatrix);
               float frameDepth = worldRenderer.tickDelta();

               try {
                  EventManager.call(new WorldRenderEvent(client, gameRenderer, worldRenderer, frameDepth));
               } finally {
                  if (worldRenderer != null) {
                     try {
                        worldRenderer.flush();
                     } finally {
                        worldRenderer.close();
                     }
                  }
               }
            } finally {
               GlState.pop(snapshot);
            }
         }
      }
      EventRender3D render3DEvent = EventRender3D.borrowed(stack, tickCounter.getTickProgress(true),
              basicProjectionMatrix, projectionMatrix, camera);
      EventManager.call(render3DEvent);

      try {
         Ambience ambience = Ambience.getInstance();
         if (ambience != null) {
            float tickDelta = tickCounter.getTickProgress(true);
            if (ambience.isVolumetricFogEnabled()) {
               ambience.renderVolumetricFog(basicProjectionMatrix, positionMatrix, tickDelta);
            }
            ambience.renderWinterFrost(basicProjectionMatrix, positionMatrix);
            ambience.renderWetWorld(basicProjectionMatrix, positionMatrix, tickDelta);
            ambience.renderWinterSnowfall(basicProjectionMatrix, positionMatrix);
         }
      } catch (Exception exception) {
         System.err.println("[RealClient] World ambience frame error: " + exception.getMessage());
      }

      EntityFramebufferCaptureManager.getInstance().endFrame();
   }

   private static boolean vesence$needsWorldRenderEvent() {
      if (Vesence.get == null || Vesence.get.manager == null) {
         return false;
      }
      vesence.module.impl.visuals.Chams chams =
              Vesence.get.manager.get(vesence.module.impl.visuals.Chams.class);
      if (chams != null && chams.enable) {
         return true;
      }
      return false;
   }

}
