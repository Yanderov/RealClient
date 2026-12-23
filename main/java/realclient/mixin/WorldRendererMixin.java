package realclient.mixin;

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
import realclient.RealClient;
import realclient.renderengine.EntityFramebufferCaptureManager;
import realclient.renderengine.FrameEntityIndex;
import realclient.renderengine.FrameEntityRenderStateCache;
import realclient.event.EventManager;
import realclient.event.render.EventRender3D;
import realclient.event.render.WorldRenderEvent;
import realclient.renderengine.providers.GlState;
import realclient.module.impl.visuals.Ambience;
import realclient.module.impl.visuals.ChunksAnimation;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
@Mixin({ WorldRenderer.class })
public class WorldRendererMixin {
   @Unique
   private final MatrixStack realclient$eventMatrixStack = new MatrixStack();
   @Unique
   private float realclient$chunksAnimationOffset;

   @Inject(method = "render", at = @At("HEAD"))
   private void realclient$chunksAnimationHead(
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
      realclient.module.impl.visuals.ShaderESP esp = realclient.module.impl.visuals.ShaderESP.INSTANCE;
      if (esp != null) {
         esp.beginCaptureFrame(camera);
      }
      ChunksAnimation anim = ChunksAnimation.INSTANCE;
      realclient$chunksAnimationOffset = 0.0F;
      if (anim != null && anim.enable) {
         float offset = anim.computeOffsetY();
         realclient$chunksAnimationOffset = offset;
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
      float animationOffset = realclient$chunksAnimationOffset;
      realclient$chunksAnimationOffset = 0.0F;
      if (anim != null && animationOffset != 0.0F) {
         positionMatrix.translate(0.0F, -animationOffset, 0.0F);
      }

      try {
         realclient.module.impl.visuals.Ambience ambience = realclient.module.impl.visuals.Ambience.getInstance();
         if (ambience != null && ambience.isBlurEnabled()) {
            ambience.renderFogBlur();
         }
      } catch (Exception ignored) {
      }

      MatrixStack stack = realclient$eventMatrixStack;
      while (!stack.isEmpty()) stack.pop();
      stack.loadIdentity();
      stack.multiplyPositionMatrix(positionMatrix);

      realclient.utils.other.Mathf.captureProjectionMatrices(basicProjectionMatrix, positionMatrix);

      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && realclient$needsWorldRenderEvent()) {
         GameRenderer gameRenderer = client.gameRenderer;
         if (gameRenderer != null && camera != null) {
            GlState.Snapshot snapshot = GlState.push();
            realclient.utils.render.world.WorldRenderer worldRenderer = null;

            try {
               worldRenderer = realclient.utils.render.world.WorldRenderer.begin(client, tickCounter, camera,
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

   private static boolean realclient$needsWorldRenderEvent() {
      if (RealClient.get == null || RealClient.get.manager == null) {
         return false;
      }
      realclient.module.impl.misc.RWHelper rwHelper =
              RealClient.get.manager.get(realclient.module.impl.misc.RWHelper.class);
      if (rwHelper != null && rwHelper.enable) {
         return true;
      }
      realclient.module.impl.visuals.Ambience ambience =
              RealClient.get.manager.get(realclient.module.impl.visuals.Ambience.class);
      return ambience != null && ambience.enable;
   }

}
