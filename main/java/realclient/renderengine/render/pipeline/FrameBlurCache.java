package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.RealClient;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import realclient.ui.MainScreen;
import realclient.ui.MultiplayerScreen;

import java.nio.ByteBuffer;

public final class FrameBlurCache {

   private static ShaderProgram shader;
   private static boolean initFailed = false;
   private static int vao;
   private static int vbo;

   // Sigma buckets: radii used across the client (10/14/16/18/25...) snap to these,
   // so alternating surfaces in one frame reuse prepared results instead of thrashing
   // a single-entry cache with a full gaussian prep per alternation.
   private static final float[] SIGMA_BUCKETS = {8.5f, 12f, 17f, 25f, 42f};
   private static final int SIGMA_SLOTS = SIGMA_BUCKETS.length;
   private static final long[] slotFrame = {-1L, -1L, -1L, -1L, -1L};
   private static final long[] slotVersion = new long[SIGMA_SLOTS];
   private static final int[][] slotTex = new int[SIGMA_SLOTS][2];
   private static final int[][] slotFbo = new int[SIGMA_SLOTS][2];
   private static final int[] slotW = new int[SIGMA_SLOTS];
   private static final int[] slotH = new int[SIGMA_SLOTS];

   private static int locTex = -1;
   private static int locTexel = -1;
   private static int locDir = -1;
   private static int locSigma = -1;

   private static int resultTex = 0;
   private static int cachedWidth, cachedHeight;
   private static int sourceCopyTex;
   private static int sourceCopyFbo;
   private static GpuTexture sourceCopyGpu;
   private static int sourceCopyW, sourceCopyH;
   private static long sourceCopyFrame = -1L;
   private static long sourceCopyVersion = 0L;
   private static long failedLayerFrame = -1L;
   private static long layerSnapshotFrame = -1L;
   private static boolean layerSnapshotRequested;
   private static int clickGuiCopyTex;
   private static GpuTexture clickGuiCopyGpu;
   private static int clickGuiCopyW, clickGuiCopyH;
   private static long clickGuiCopyFrame = -1L;

   private FrameBlurCache() {
   }

   public static float sigmaForRadius(float blurRadius) {
      return Math.max(blurRadius * 0.85f, 2.0f);
   }

   private static boolean ensureInit() {
      if (shader != null && vao != 0) return true;
      if (initFailed) return false;
      try {
         shader = ShaderProgram.fromResources(
               "assets/realclient/shaders/core/blur_prepass.vsh",
               "assets/realclient/shaders/core/blur_prepass.fsh");
         locTex = shader.getUniformLocation("uTex");
         locTexel = shader.getUniformLocation("uTexel");
         locDir = shader.getUniformLocation("uDir");
         locSigma = shader.getUniformLocation("uSigma");

         int aPosLoc = GL20.glGetAttribLocation(shader.id(), "aPos");
         if (aPosLoc < 0) aPosLoc = 0;

         vao = GL30.glGenVertexArrays();
         vbo = GL15.glGenBuffers();
         GL30.glBindVertexArray(vao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
         float[] verts = {
               -1f, -1f,
                3f, -1f,
               -1f,  3f
         };
         GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STATIC_DRAW);
         GL20.glEnableVertexAttribArray(aPosLoc);
         GL20.glVertexAttribPointer(aPosLoc, 2, GL11.GL_FLOAT, false, 0, 0);
         GL30.glBindVertexArray(0);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
         return true;
      } catch (Exception e) {
         System.err.println("FrameBlurCache init failed: " + e.getMessage());
         e.printStackTrace();
         initFailed = true;
         return false;
      }
   }

   private static int sigmaSlotFor(float sigma) {
      int best = 0;
      float bestDiff = Math.abs(sigma - SIGMA_BUCKETS[0]);
      for (int i = 1; i < SIGMA_BUCKETS.length; i++) {
         float d = Math.abs(sigma - SIGMA_BUCKETS[i]);
         if (d < bestDiff) {
            bestDiff = d;
            best = i;
         }
      }
      return best;
   }

   private static boolean ensureSlotTargets(int slot, int w, int h) {
      if (slotW[slot] == w && slotH[slot] == h && slotTex[slot][0] != 0) return true;
      for (int i = 0; i < 2; i++) {
         if (slotTex[slot][i] != 0) {
            GL11.glDeleteTextures(slotTex[slot][i]);
            slotTex[slot][i] = 0;
         }
         if (slotFbo[slot][i] != 0) {
            GL30.glDeleteFramebuffers(slotFbo[slot][i]);
            slotFbo[slot][i] = 0;
         }
      }
      slotW[slot] = w;
      slotH[slot] = h;
      slotFrame[slot] = -1L;
      for (int i = 0; i < 2; i++) {
         slotTex[slot][i] = GL11.glGenTextures();
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, slotTex[slot][i]);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

         slotFbo[slot][i] = GL30.glGenFramebuffers();
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slotFbo[slot][i]);
         GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, slotTex[slot][i], 0);
         GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
      }
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
      return slotTex[slot][0] != 0 && slotTex[slot][1] != 0;
   }

   public static int prepareForRadius(float blurRadius) {

      int srcTex = 0;
      try {
         MinecraftClient client = MinecraftClient.getInstance();
         int slot = sigmaSlotFor(sigmaForRadius(blurRadius));
         float sigma = SIGMA_BUCKETS[slot];
         long frame = RealClient.getRenderFrameId();
         boolean explicitLayer = layerSnapshotRequested && layerSnapshotFrame == frame;
         if (client == null || client.getWindow() == null || client.getFramebuffer() == null
                 || !explicitLayer && !(client.currentScreen instanceof MainScreen)
                 && !(client.currentScreen instanceof MultiplayerScreen)) {
            return 0;
         }
         if (explicitLayer && failedLayerFrame == frame) return 0;

         srcTex = captureSourceCopy();
         if (srcTex == 0) return 0;

         if (!ensureInit()) return srcTex;

         if (frame == slotFrame[slot] && slotVersion[slot] == sourceCopyVersion
                 && slotTex[slot][1] != 0) {
            resultTex = slotTex[slot][1];
            return resultTex;
         }

         MinecraftClient mc = MinecraftClient.getInstance();
         int fullW = mc.getWindow().getFramebufferWidth();
         int fullH = mc.getWindow().getFramebufferHeight();
         if (fullW <= 0 || fullH <= 0) return 0;

         int halfW = Math.max(1, fullW / 2);
         int halfH = Math.max(1, fullH / 2);

         GlState.Snapshot state = GlState.push();
         try {
            if (!ensureSlotTargets(slot, halfW, halfH)) {
               return 0;
            }

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColorMask(true, true, true, true);
            GL11.glDepthMask(false);

            shader.use();
            GL30.glBindVertexArray(vao);
            GL11.glViewport(0, 0, halfW, halfH);

            float texelX = 1.0f / fullW;
            float texelY = 1.0f / fullH;

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slotFbo[slot][0]);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, srcTex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            if (locTex != -1) GL20.glUniform1i(locTex, 0);
            if (locTexel != -1) GL20.glUniform2f(locTexel, texelX, texelY);
            if (locDir != -1) GL20.glUniform2f(locDir, 1.0f, 0.0f);
            if (locSigma != -1) GL20.glUniform1f(locSigma, sigma);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, slotFbo[slot][1]);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, slotTex[slot][0]);
            if (locTex != -1) GL20.glUniform1i(locTex, 0);
            if (locTexel != -1) GL20.glUniform2f(locTexel, texelX, texelY);
            if (locDir != -1) GL20.glUniform2f(locDir, 0.0f, 1.0f);
            if (locSigma != -1) GL20.glUniform1f(locSigma, sigma);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

            resultTex = slotTex[slot][1];
            cachedWidth = halfW;
            cachedHeight = halfH;
            slotFrame[slot] = frame;
            slotVersion[slot] = sourceCopyVersion;
         } finally {
            GlState.pop(state);
         }
         return resultTex;
      } catch (Exception e) {
         System.err.println("FrameBlurCache.prepareForRadius failed: " + e.getMessage());
         return srcTex;
      }
   }

   public static void captureLiquidBlurFrame() {

   }

   public static int getBlurredTexture() {
      return resultTex;
   }

   public static int getWidth() {
      return cachedWidth;
   }

   public static int getHeight() {
      return cachedHeight;
   }

   private static void releaseTargets() {
      for (int slot = 0; slot < SIGMA_SLOTS; slot++) {
         for (int i = 0; i < 2; i++) {
            if (slotTex[slot][i] != 0) {
               GL11.glDeleteTextures(slotTex[slot][i]);
               slotTex[slot][i] = 0;
            }
            if (slotFbo[slot][i] != 0) {
               GL30.glDeleteFramebuffers(slotFbo[slot][i]);
               slotFbo[slot][i] = 0;
            }
         }
         slotW[slot] = 0;
         slotH[slot] = 0;
         slotFrame[slot] = -1L;
      }
   }

   public static void invalidate() {
      for (int slot = 0; slot < SIGMA_SLOTS; slot++) {
         slotFrame[slot] = -1L;
      }
      resultTex = 0;
   }

   public static void invalidateSourceSnapshot() {
      sourceCopyFrame = -1L;
      invalidate();
   }

   /**
    * Captures the current framebuffer before a shadow is added to it.  Blur
    * primitives rendered later in the same frame can then use this clean
    * snapshot instead of sampling the already-rendered shadow.
    */
   public static void primeSourceSnapshot() {
      try {
         MinecraftClient client = MinecraftClient.getInstance();
         if (client == null) return;

         if (client.currentScreen instanceof realclient.wui.client.ui.MenuPanel) {
            prepareClickGuiSource();
         } else {
            captureSourceCopy();
         }
      } catch (Throwable ignored) {
         // Blur has a framebuffer fallback, so a failed prime must not break UI rendering.
      }
   }

   public static int prepareClickGuiSource() {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getWindow() == null || mc.getFramebuffer() == null) return 0;

         int w = mc.getWindow().getFramebufferWidth();
         int h = mc.getWindow().getFramebufferHeight();
         if (w <= 0 || h <= 0) return 0;

         long frame = RealClient.getRenderFrameId();
         if (clickGuiCopyTex != 0 && clickGuiCopyW == w && clickGuiCopyH == h
                 && clickGuiCopyFrame == frame) {
            return clickGuiCopyTex;
         }

         GpuTexture source = mc.getFramebuffer().getColorAttachment();
         if (source == null || source.isClosed()) return 0;
         if (!ensureClickGuiCopyTarget(source, w, h)) return 0;

         RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                 source, clickGuiCopyGpu, 0, 0, 0, 0, 0, w, h);
         clickGuiCopyFrame = frame;
         return clickGuiCopyTex;
      } catch (Throwable ignored) {
         return 0;
      }
   }

   public static void beginLayerSnapshot() {
      invalidateSourceSnapshot();
      long frame = RealClient.getRenderFrameId();
      layerSnapshotRequested = true;
      layerSnapshotFrame = frame;
      failedLayerFrame = captureActiveFramebufferCopy() == 0 ? frame : -1L;
   }

   public static void endLayerSnapshot() {
      layerSnapshotRequested = false;
      layerSnapshotFrame = -1L;
      failedLayerFrame = -1L;
   }

   public static boolean isLayerSnapshotRequested() {
      return layerSnapshotRequested && layerSnapshotFrame == RealClient.getRenderFrameId();
   }

   public static void close() {
      releaseTargets();
      if (shader != null) {
         shader.delete();
         shader = null;
      }
      if (vao != 0) {
         GL30.glDeleteVertexArrays(vao);
         vao = 0;
      }
      if (vbo != 0) {
         GL15.glDeleteBuffers(vbo);
         vbo = 0;
      }
      initFailed = false;
      invalidate();
      releaseSourceCopy();
      releaseClickGuiCopy();
      sourceCopyW = sourceCopyH = 0;
      sourceCopyFrame = -1L;
      sourceCopyVersion = 0L;
      clickGuiCopyW = clickGuiCopyH = 0;
      clickGuiCopyFrame = -1L;
      failedLayerFrame = -1L;
      layerSnapshotFrame = -1L;
      layerSnapshotRequested = false;
   }

   private static int captureSourceCopy() {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getWindow() == null) return 0;

         if (!(mc.currentScreen instanceof MainScreen)
                 && !(mc.currentScreen instanceof MultiplayerScreen)) {
            return captureActiveFramebufferCopy();
         }

         int w = mc.getWindow().getFramebufferWidth();
         int h = mc.getWindow().getFramebufferHeight();
         if (w <= 0 || h <= 0) return 0;
         long frame = RealClient.getRenderFrameId();
         if (sourceCopyTex != 0 && sourceCopyW == w && sourceCopyH == h && sourceCopyFrame == frame) return sourceCopyTex;

         GpuTexture source = mc.getFramebuffer().getColorAttachment();
         if (source == null || source.isClosed() || !(source instanceof GlTexture)) return 0;

         GlState.Snapshot state = GlState.push();
         try {
            if (!ensureSourceCopyTarget(source, w, h)) return 0;

            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                    source, sourceCopyGpu, 0, 0, 0, 0, 0, w, h);

            sourceCopyFrame = frame;
            sourceCopyVersion++;
            return sourceCopyTex;
         } finally {
            GlState.pop(state);
         }
      } catch (Throwable ignored) {
         return 0;
      }
   }

   private static int captureActiveFramebufferCopy() {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getWindow() == null || mc.getFramebuffer() == null) return 0;
         int w = mc.getWindow().getFramebufferWidth();
         int h = mc.getWindow().getFramebufferHeight();
         if (w <= 0 || h <= 0) return 0;
         long frame = RealClient.getRenderFrameId();
         if (sourceCopyTex != 0 && sourceCopyW == w && sourceCopyH == h
                 && sourceCopyFrame == frame) return sourceCopyTex;

         GpuTexture formatSource = mc.getFramebuffer().getColorAttachment();
         if (formatSource == null || formatSource.isClosed()) return 0;

         GlState.Snapshot state = GlState.push();
         try {
            if (!ensureSourceCopyTarget(formatSource, w, h)) return 0;

            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true, true, true, true);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, state.drawFramebuffer);
            if (state.drawBuffer != GL11.GL_NONE) GL11.glReadBuffer(state.drawBuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sourceCopyFbo);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);

            while (GL11.glGetError() != GL11.GL_NO_ERROR) {

            }
            GL30.glBlitFramebuffer(0, 0, w, h,
                    0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            if (GL11.glGetError() != GL11.GL_NO_ERROR) return 0;

            sourceCopyFrame = frame;
            sourceCopyVersion++;
            return sourceCopyTex;
         } finally {
            GlState.pop(state);
         }
      } catch (Throwable ignored) {
         return 0;
      }
   }

   private static boolean ensureSourceCopyTarget(GpuTexture formatSource, int w, int h) {
      if (sourceCopyGpu != null && !sourceCopyGpu.isClosed()
              && sourceCopyW == w && sourceCopyH == h
              && sourceCopyGpu.getFormat() == formatSource.getFormat()
              && sourceCopyTex != 0 && sourceCopyFbo != 0) {
         return true;
      }

      releaseSourceCopy();
      sourceCopyW = w;
      sourceCopyH = h;
      sourceCopyGpu = RenderSystem.getDevice().createTexture(
              "RealClient layered UI blur snapshot",
              GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING,
              formatSource.getFormat(), w, h, 1, 1);
      if (!(sourceCopyGpu instanceof GlTexture glCopy)) {
         releaseSourceCopy();
         return false;
      }
      sourceCopyTex = glCopy.getGlId();
      if (sourceCopyTex == 0) return false;

      sourceCopyFbo = GL30.glGenFramebuffers();
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sourceCopyFbo);
      GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
              GL11.GL_TEXTURE_2D, sourceCopyTex, 0);
      GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
      if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
         releaseSourceCopy();
         return false;
      }
      return true;
   }

   private static boolean ensureClickGuiCopyTarget(GpuTexture formatSource, int w, int h) {
      if (clickGuiCopyGpu != null && !clickGuiCopyGpu.isClosed()
              && clickGuiCopyW == w && clickGuiCopyH == h
              && clickGuiCopyGpu.getFormat() == formatSource.getFormat()
              && clickGuiCopyTex != 0) {
         return true;
      }

      releaseClickGuiCopy();
      clickGuiCopyW = w;
      clickGuiCopyH = h;
      clickGuiCopyGpu = RenderSystem.getDevice().createTexture(
              "RealClient ClickGUI blur snapshot",
              GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
              formatSource.getFormat(), w, h, 1, 1);
      if (!(clickGuiCopyGpu instanceof GlTexture glCopy)) {
         releaseClickGuiCopy();
         return false;
      }
      clickGuiCopyTex = glCopy.getGlId();
      return clickGuiCopyTex != 0;
   }

   private static void releaseClickGuiCopy() {
      if (clickGuiCopyTex != 0) {
         GlState.forgetTexture2D(clickGuiCopyTex);
      }
      if (clickGuiCopyGpu != null) {
         try {
            if (!clickGuiCopyGpu.isClosed()) clickGuiCopyGpu.close();
         } catch (Throwable ignored) {
         }
      }
      clickGuiCopyGpu = null;
      clickGuiCopyTex = 0;
   }

   private static void releaseSourceCopy() {
      if (sourceCopyFbo != 0) {
         GL30.glDeleteFramebuffers(sourceCopyFbo);
         sourceCopyFbo = 0;
      }
      if (sourceCopyTex != 0) {
         GlState.forgetTexture2D(sourceCopyTex);
      }
      if (sourceCopyGpu != null) {
         try {
            if (!sourceCopyGpu.isClosed()) sourceCopyGpu.close();
         } catch (Throwable ignored) {
         }
      }
      sourceCopyGpu = null;
      sourceCopyTex = 0;
   }

   public static boolean isPreBlurredTexture(int texture) {
      return texture != 0 && texture != sourceCopyTex;
   }
}
