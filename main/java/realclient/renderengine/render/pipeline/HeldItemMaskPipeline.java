package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;

public final class HeldItemMaskPipeline implements AutoCloseable {
   private ShaderProgram shader;
   private int vao;
   private int framebuffer;
   private boolean failed;

   public void render(GpuTexture target, GpuTexture beforeColor, GpuTexture afterColor,
                      GpuTexture beforeDepth, GpuTexture afterDepth, int width, int height) {
      int targetId = textureId(target);
      int beforeColorId = textureId(beforeColor);
      int afterColorId = textureId(afterColor);
      int beforeDepthId = textureId(beforeDepth);
      int afterDepthId = textureId(afterDepth);
      if (targetId == 0 || beforeColorId == 0 || afterColorId == 0
              || beforeDepthId == 0 || afterDepthId == 0 || width <= 0 || height <= 0) return;

      ensureInitialized();
      if (shader == null) return;
      GlState.Snapshot state = GlState.push(4);
      try {
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
         GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                 GL11.GL_TEXTURE_2D, targetId, 0);
         if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) return;
         GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
         GL11.glViewport(0, 0, width, height);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDepthMask(false);
         GL11.glColorMask(true, true, true, true);

         shader.use();
         bindTexture(0, beforeColorId, "BeforeColor");
         bindTexture(1, afterColorId, "AfterColor");
         bindTexture(2, beforeDepthId, "BeforeDepth");
         bindTexture(3, afterDepthId, "AfterDepth");
         GL20.glUniform1f(shader.getUniformLocation("ColorThreshold"), 0.0025F);
         GL20.glUniform1f(shader.getUniformLocation("DepthThreshold"), 0.000015F);
         GL30.glBindVertexArray(vao);
         GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
      } finally {
         GlState.pop(state);
      }
   }

   private void ensureInitialized() {
      if (shader != null || failed) return;
      try {
         shader = ShaderProgram.fromResources(
                 "assets/realclient/shaders/core/held_item_editor_mask.vsh",
                 "assets/realclient/shaders/core/held_item_editor_mask.fsh");
         vao = GL30.glGenVertexArrays();
         framebuffer = GL30.glGenFramebuffers();
      } catch (Throwable error) {
         // A missing shader must never crash the render thread (e.g. build output replaced
         // mid-session): disable this pass for the rest of the run instead.
         failed = true;
         shader = null;
         System.err.println("[RealClient][HeldItemMask] Shader initialization failed: " + error.getMessage());
      }
   }

   private void bindTexture(int unit, int texture, String uniform) {
      GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
      GL20.glUniform1i(shader.getUniformLocation(uniform), unit);
   }

   private static int textureId(GpuTexture texture) {
      return texture instanceof GlTexture glTexture ? glTexture.getGlId() : 0;
   }

   @Override
   public void close() {
      if (shader != null) shader.delete();
      if (vao != 0) GL30.glDeleteVertexArrays(vao);
      if (framebuffer != 0) GL30.glDeleteFramebuffers(framebuffer);
      shader = null;
      vao = 0;
      framebuffer = 0;
      failed = false;
   }
}
