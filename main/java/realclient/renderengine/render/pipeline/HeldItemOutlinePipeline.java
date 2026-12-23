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

public final class HeldItemOutlinePipeline implements AutoCloseable {
   private ShaderProgram shader;
   private int vao;
   private int framebuffer;
   private boolean failed;

   public void render(GpuTexture colorTarget, GpuTexture mask, int width, int height,
                      int themeColor, float selectionPulse, float strength, boolean selected) {
      int targetId = textureId(colorTarget);
      int maskId = textureId(mask);
      if (targetId == 0 || maskId == 0 || width <= 0 || height <= 0) return;

      ensureInitialized();
      if (shader == null) return;
      GlState.Snapshot state = GlState.push(1);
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
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDepthMask(false);
         GL11.glColorMask(true, true, true, true);
         GL11.glEnable(GL11.GL_BLEND);
         GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                 GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

         shader.use();
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskId);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
         GL20.glUniform1i(shader.getUniformLocation("ItemMask"), 0);
         GL20.glUniform2f(shader.getUniformLocation("Resolution"), width, height);
         GL20.glUniform2f(shader.getUniformLocation("OutlineWidths"), 1.35F, 4.75F);
         GL20.glUniform4f(shader.getUniformLocation("ThemeColor"),
                 ((themeColor >>> 16) & 255) / 255.0F,
                 ((themeColor >>> 8) & 255) / 255.0F,
                 (themeColor & 255) / 255.0F, 1.0F);
         GL20.glUniform4f(shader.getUniformLocation("Dynamics"),
                 (System.currentTimeMillis() % 120000L) / 1000.0F,
                 selectionPulse, strength, selected ? 1.0F : 0.0F);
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
                 "assets/realclient/shaders/core/held_item_editor_outline.vsh",
                 "assets/realclient/shaders/core/held_item_editor_outline.fsh");
         vao = GL30.glGenVertexArrays();
         framebuffer = GL30.glGenFramebuffers();
      } catch (Throwable error) {
         failed = true;
         shader = null;
         System.err.println("[RealClient][HeldItemOutline] Shader initialization failed: " + error.getMessage());
      }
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
