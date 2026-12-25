package realclient.renderengine.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import java.awt.Color;
import java.lang.reflect.Method;
import java.util.*;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import org.joml.Quaternionf;
import org.joml.Vector2d;
import org.joml.Vector3f;
import org.lwjgl.opengl.*;
import realclient.module.Theme;
import realclient.module.impl.misc.ClickGui;
import realclient.renderengine.providers.GlBackend;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import realclient.renderengine.render.pipeline.BlurPipeline;
import realclient.renderengine.render.pipeline.BlurSquirclePipeline;
import realclient.renderengine.render.pipeline.FrameBlurCache;
import realclient.renderengine.render.pipeline.ShapePipeline;
import realclient.renderengine.render.pipeline.TextBlurPipeline;
import realclient.renderengine.render.pipeline.ImageBlurPipeline;
import realclient.renderengine.render.pipeline.LayerBlurPipeline;
import realclient.renderengine.render.pipeline.BlendModePipeline;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontFormat;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.text.TextRenderer;
import realclient.utils.render.text.AnimatedString;
import realclient.renderengine.utils.MathHelper;
import realclient.renderengine.utils.animation.anim2.Interpolator;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;

@Environment(EnvType.CLIENT)
public final class Renderer2D {
   private final GlBackend backend;
   private final ArrayDeque<Renderer2D.ClipState> clipStack = new ArrayDeque<>();
   private final PrimitiveFloatStack alphaStack = new PrimitiveFloatStack();

   private float cachedAlpha = 1.0F;
   private float fontWeight = 0.0f;
   private final PrimitiveFloatStack fontWeightStack = new PrimitiveFloatStack();
   private final TransformStack transformStack = new TransformStack();
   private Map<String, TextRenderer> idToTextRenderer = new HashMap<>();
   private final ShapeBatcher batcher;
   private boolean frameBegun = false;
   private final Animation2 guiGlassTransition = new Animation2();
   private long guiGlassTransitionFrame = Long.MIN_VALUE;
   private int frameWidth = 0;
   private int frameHeight = 0;
   public static MinecraftClient mc = MinecraftClient.getInstance();
   /** True while the HUD draws: panels get no colored shadow/glow. */
   public static boolean suppressShadows;
   private int liquidGlassVao;
   private int liquidGlassVbo;
   private int liquidGlassIbo;
   private boolean liquidGlassInitialized = false;
   private static final float[] IDENTITY = {1,0,0, 0,1,0, 0,0,1};
   private static final float[] FULLSCREEN_VERTICES = {
         -1.0f, -1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
         -1.0f,  1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
          1.0f,  1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
          1.0f, -1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f
   };
   private final float[] liquidGlassVertices = new float[36];
   private final float[] rainVertices = new float[36];
   private BlurPipeline blurPipeline;
   private BlurSquirclePipeline blurSquirclePipeline;
   private TextBlurPipeline textBlurPipeline;
   private ImageBlurPipeline imageBlurPipeline;
   private LayerBlurPipeline layerBlurPipeline;
   private int layerBlurDepth;
   private BlendModePipeline blendModePipeline;
   private ShapePipeline squirclePipeline;
   private realclient.renderengine.render.pipeline.SquircleTexturePipeline squircleTexturePipeline;
   private ShaderProgram liquidGlassShader;
   private ShaderProgram rainShader;
   private int rainVao;
   private int rainVbo;
   private int rainIbo;
   private boolean rainInitialized = false;
   private ShaderProgram skyShader;
   private ShaderProgram skyShaderStorm;
   private ShaderProgram skyShaderSunset;
   private int skyShaderVao;
   private int skyShaderVbo;
   private int skyShaderIbo;
   private boolean skyShaderInitialized = false;
   private ShaderProgram orbBgShader;
   private ShaderProgram orbBg2Shader;
   private int orbBgVao;
   private int orbBgVbo;
   private int orbBgIbo;
   private boolean orbBgInitialized = false;
   private boolean orbBg2Initialized = false;
   private ShaderProgram orbBgRoundedShader;
   private ShaderProgram orbBg2RoundedShader;
   private boolean orbBgRoundedInitialized = false;
   private boolean orbBg2RoundedInitialized = false;
   private int previewVao = 0;
   private int previewVbo = 0;
   private int previewIbo = 0;
   private int orbBgFbo = 0;
   private int orbBgTex = 0;
   private int orbBgFboW = 0;
   private int orbBgFboH = 0;

   public boolean isInBatch() {
      return this.frameBegun;
   }

   public Renderer2D(GlBackend backend) {
      if (backend == null) {
         throw new IllegalArgumentException("GlBackend cannot be null");
      } else {
         this.backend = backend;
         this.batcher = new ShapeBatcher(backend);
         this.resetAlphaStack();
         this.guiGlassTransition.set(0.0);
      }
   }

   /**
    * Backdrop-blur cache epoch.  It advances twice per frame: when the HUD pass starts and when the late
    * (ClickGUI) pass starts.  A snapshot taken in the late pass already contains the HUD text, so the next HUD
    * pass must not reuse it (that showed blurred HUD letters under the pills - "glowing" text with a GUI open).
    * It must NOT advance on every begin(): buttons, chat lines and nametags each call begin(), and a fresh
    * Gaussian pass per call made everything lag.
    */
   private static long blurEpoch;

   public static long getBlurEpoch() {
      return blurEpoch;
   }

   public static void nextBlurEpoch() {
      blurEpoch++;
   }

   public void begin(int width, int height) {
      if (width > 0 && height > 0) {
         if (this.frameBegun) {
            this.forceEnd();
         }

         try {
            this.frameBegun = true;
            this.frameWidth = width;
            this.frameHeight = height;
            if (this.backend != null) {
               RenderFrameMetrics.getInstance().beginFrame(width, height);
               this.backend.beginFrame(width, height);
               this.backend.setScissorEnabled(false);
            }

            this.clearClipStack();
            this.transformStack.clear();
            this.resetAlphaStack();
         } catch (Exception var4) {
            this.frameBegun = false;
            System.err.println("Error in Renderer2D.begin(): " + var4.getMessage());
            var4.printStackTrace();
            throw new RuntimeException("Failed to begin render frame", var4);
         }
      } else {
         throw new IllegalArgumentException("Width and height must be positive, got: " + width + "x" + height);
      }
   }

   public void begin(DrawContext context) {
      if (context != null) {
         this.begin(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
      }
   }

   public void reset() {
      if (blurPipeline != null) { blurPipeline.close(); blurPipeline = null; }
      if (blurSquirclePipeline != null) { blurSquirclePipeline.close(); blurSquirclePipeline = null; }
      realclient.renderengine.render.pipeline.FrameBlurCache.close();
      if (textBlurPipeline != null) { textBlurPipeline.close(); textBlurPipeline = null; }
      if (imageBlurPipeline != null) { imageBlurPipeline.close(); imageBlurPipeline = null; }
      if (layerBlurPipeline != null) { layerBlurPipeline.close(); layerBlurPipeline = null; }
      if (blendModePipeline != null) { blendModePipeline.close(); blendModePipeline = null; }
      if (squirclePipeline != null) { squirclePipeline.delete(); squirclePipeline = null; }
      if (squircleTexturePipeline != null) { squircleTexturePipeline.delete(); squircleTexturePipeline = null; }
      LunaBackdropRenderer.reset();
      deleteProgram(skyShader); skyShader = null;
      deleteProgram(skyShaderStorm); skyShaderStorm = null;
      deleteProgram(skyShaderSunset); skyShaderSunset = null;
      deleteVertexResources(skyShaderVao, skyShaderVbo, skyShaderIbo);
      skyShaderVao = skyShaderVbo = skyShaderIbo = 0;
      skyShaderInitialized = false;
      deleteProgram(liquidGlassShader); liquidGlassShader = null;
      deleteVertexResources(liquidGlassVao, liquidGlassVbo, liquidGlassIbo);
      liquidGlassVao = liquidGlassVbo = liquidGlassIbo = 0;
      liquidGlassInitialized = false;
      deleteProgram(rainShader); rainShader = null;
      deleteVertexResources(rainVao, rainVbo, rainIbo);
      rainVao = rainVbo = rainIbo = 0;
      rainInitialized = false;
      deleteProgram(orbBgShader); orbBgShader = null;
      deleteProgram(orbBg2Shader); orbBg2Shader = null;
      deleteVertexResources(orbBgVao, orbBgVbo, orbBgIbo);
      orbBgVao = orbBgVbo = orbBgIbo = 0;
      orbBgInitialized = false;
      orbBg2Initialized = false;
      deleteProgram(orbBgRoundedShader); orbBgRoundedShader = null;
      deleteProgram(orbBg2RoundedShader); orbBg2RoundedShader = null;
      orbBgRoundedInitialized = false;
      orbBg2RoundedInitialized = false;
      if (orbBgFbo != 0) GL30.glDeleteFramebuffers(orbBgFbo);
      if (orbBgTex != 0) GL11.glDeleteTextures(orbBgTex);
      orbBgFbo = 0;
      orbBgTex = 0;
      orbBgFboW = 0;
      orbBgFboH = 0;
      deleteVertexResources(previewVao, previewVbo, previewIbo);
      previewVao = 0;
      previewVbo = 0;
      previewIbo = 0;
      idToTextRenderer.clear();
      clearClipStack();
      transformStack.clear();
      alphaStack.clear();
      cachedAlpha = 1.0F;
      fontWeightStack.clear();
      frameBegun = false;
   }

   private static void deleteProgram(ShaderProgram program) {
      if (program != null) {
         try { program.delete(); } catch (Throwable ignored) {}
      }
   }

   private static void deleteVertexResources(int vao, int vbo, int ibo) {
      try {
         if (vao != 0) GL30.glDeleteVertexArrays(vao);
         if (vbo != 0) GL15.glDeleteBuffers(vbo);
         if (ibo != 0) GL15.glDeleteBuffers(ibo);
      } catch (Throwable ignored) {}
   }

   public static void clearImageTextureCache() {

      for (Integer id : imageTextureCache.values()) {
         try {
            if (id != null && id > 0 && GL11.glIsTexture(id)) {
               GL11.glDeleteTextures(id);
            }
         } catch (Exception ignored) {
         }
      }
      imageTextureCache.clear();

      textureManagerBacked.clear();
      textureManagerConfigured.clear();
   }

   private boolean transformHasRotation(float[] m) {
      return Math.abs(m[1]) > 1.0E-6F || Math.abs(m[3]) > 1.0E-6F;
   }

   private float[] toGlMatrix(float[] m) {
      float[] out = SCRATCH_GL_MATRIX.get();
      out[0] = m[0]; out[1] = m[3]; out[2] = m[6];
      out[3] = m[1]; out[4] = m[4]; out[5] = m[7];
      out[6] = m[2]; out[7] = m[5]; out[8] = m[8];
      return out;
   }

   public void drawSquircle(float x, float y, float width, float height, float squirt, BorderRadius borderRadius, int color) {
      drawSquircle2(x, y, width, height, borderRadius, color, squirt);
   }

   public void drawSquircle2(float x, float y, float w, float h, BorderRadius borderRadius, int color, float squirt) {
      this.ensureFrame();
      this.batcher.flush();
      if (squirclePipeline == null) squirclePipeline = new ShapePipeline("squircle");
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         if (transformHasRotation(m)) {
            squirclePipeline.draw(x, y, w, h, scratchRadii(borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(), borderRadius.topRightRadius(), borderRadius.bottomRightRadius()), modulatedColor, 1.0f, squirt, toGlMatrix(m), this.frameWidth, this.frameHeight);
            return;
         }
         float nx = m[0] * x + m[1] * y + m[2];
         float ny = m[3] * x + m[4] * y + m[5];
         float nw = m[0] * w;
         float nh = m[4] * h;
         squirclePipeline.draw(nx, ny, nw, nh, scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0], borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]), modulatedColor, 1.0f, squirt, IDENTITY, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void drawSquircleOutline(float x, float y, float width, float height, float squirt, BorderRadius borderRadius, int color, float thickness) {
      this.ensureFrame();
      this.batcher.flush();
      if (squirclePipeline == null) squirclePipeline = new ShapePipeline("squircle");
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         if (transformHasRotation(m)) {
            squirclePipeline.drawOutline(x, y, width, height, scratchRadii(borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(), borderRadius.topRightRadius(), borderRadius.bottomRightRadius()), modulatedColor, 1.0f, squirt, thickness, toGlMatrix(m), this.frameWidth, this.frameHeight);
            return;
         }
         float nx = m[0] * x + m[1] * y + m[2];
         float ny = m[3] * x + m[4] * y + m[5];
         float nw = m[0] * width;
         float nh = m[4] * height;
         squirclePipeline.drawOutline(nx, ny, nw, nh, scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0], borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]), modulatedColor, 1.0f, squirt, thickness, IDENTITY, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void drawSquircleShadow(float x, float y, float width, float height, float squirt, BorderRadius borderRadius, float blurStrength, float spread, int color) {
      this.ensureFrame();
      this.batcher.flush();
      if (squirclePipeline == null) squirclePipeline = new ShapePipeline("squircle");
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         if (transformHasRotation(m)) {
            squirclePipeline.drawShadow(x, y, width, height, scratchRadii(borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(), borderRadius.topRightRadius(), borderRadius.bottomRightRadius()), modulatedColor, 1.0f, squirt, blurStrength, spread, toGlMatrix(m), this.frameWidth, this.frameHeight);
            return;
         }
         float nx = m[0] * x + m[1] * y + m[2];
         float ny = m[3] * x + m[4] * y + m[5];
         float nw = m[0] * width;
         float nh = m[4] * height;
         squirclePipeline.drawShadow(nx, ny, nw, nh, scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0], borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]), modulatedColor, 1.0f, squirt, blurStrength, spread, IDENTITY, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void drawSquircleGradient(float x, float y, float width, float height, float squirt, BorderRadius borderRadius, int c00, int c10, int c11, int c01) {
      this.ensureFrame();
      this.batcher.flush();
      if (squirclePipeline == null) squirclePipeline = new ShapePipeline("squircle");
      int nc00 = this.modulateColor(c00);
      int nc10 = this.modulateColor(c10);
      int nc11 = this.modulateColor(c11);
      int nc01 = this.modulateColor(c01);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         if (transformHasRotation(m)) {
            squirclePipeline.drawGradient(x, y, width, height, scratchRadii(borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(), borderRadius.topRightRadius(), borderRadius.bottomRightRadius()), nc00, nc10, nc11, nc01, 1.0f, squirt, toGlMatrix(m), this.frameWidth, this.frameHeight);
            return;
         }
         float nx = m[0] * x + m[1] * y + m[2];
         float ny = m[3] * x + m[4] * y + m[5];
         float nw = m[0] * width;
         float nh = m[4] * height;
         squirclePipeline.drawGradient(nx, ny, nw, nh, scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0], borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]), nc00, nc10, nc11, nc01, 1.0f, squirt, IDENTITY, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void drawSquircleGradientOutline(float x, float y, float width, float height, float squirt, BorderRadius borderRadius, int c00, int c10, int c11, int c01, float thickness) {
      this.ensureFrame();
      this.batcher.flush();
      if (squirclePipeline == null) squirclePipeline = new ShapePipeline("squircle");
      int nc00 = this.modulateColor(c00);
      int nc10 = this.modulateColor(c10);
      int nc11 = this.modulateColor(c11);
      int nc01 = this.modulateColor(c01);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         if (transformHasRotation(m)) {
            squirclePipeline.drawGradientOutline(x, y, width, height, scratchRadii(borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(), borderRadius.topRightRadius(), borderRadius.bottomRightRadius()), nc00, nc10, nc11, nc01, 1.0f, squirt, thickness, toGlMatrix(m), this.frameWidth, this.frameHeight);
            return;
         }
         float nx = m[0] * x + m[1] * y + m[2];
         float ny = m[3] * x + m[4] * y + m[5];
         float nw = m[0] * width;
         float nh = m[4] * height;
         squirclePipeline.drawGradientOutline(nx, ny, nw, nh, scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0], borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]), nc00, nc10, nc11, nc01, 1.0f, squirt, thickness, IDENTITY, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }
   private void forceEnd() {
      try {
         if (this.batcher != null) {
            this.batcher.flush();
         }

         if (this.backend != null) {
            this.backend.endFrame();
         }

         RenderFrameMetrics.getInstance().endFrame();
      } catch (Exception var5) {
      } finally {
         this.frameBegun = false;
         this.frameWidth = 0;
         this.frameHeight = 0;
         this.clearClipStack();
         this.transformStack.clear();
         this.resetAlphaStack();
      }
   }

   private void ensureFrame() {
      if (!this.frameBegun) {
         throw new IllegalStateException("begin() must be called before issuing draw commands");
      } else if (this.backend == null) {
         throw new IllegalStateException("Renderer2D backend is null - initialization failed");
      } else if (this.batcher == null) {
         throw new IllegalStateException("Renderer2D batcher is null - initialization failed");
      }
   }

   public void rect(float x, float y, float w, float h, int rgbaPremul) {
      this.ensureFrame();
      this.batcher.enqueueRect(x, y, w, h, 0.0F, 0.0F, 0.0F, 0.0F, this.modulateColor(rgbaPremul),
              this.transformStack.current());
   }

   public void rect(float x, float y, float w, float h, float rounding, float squirt, int rgbaPremul) {
      float r1 = rounding * squirt / 2.0f;
      this.rect(x, y, w, h, r1, r1, r1, r1, rgbaPremul);
   }

   public void rect(float x, float y, float w, float h, float rounding, int rgbaPremul) {
      float r1 = rounding;
      this.rect(x, y, w, h, r1, r1, r1, r1, rgbaPremul);
   }

   public void rect(float x, float y, float w, float h, float roundTopLeft, float roundTopRight, float roundBottomRight,
                    float roundBottomLeft, int rgbaPremul) {
      this.ensureFrame();
      float[] radii = scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
      normalizeCornerRadii(w, h, radii);
      this.batcher.enqueueRect(x, y, w, h, radii[0], radii[1], radii[2], radii[3], this.modulateColor(rgbaPremul),
              this.transformStack.current());
   }

   public void drawRgbaTexture(int texture, float x, float y, float w, float h) {
      this.drawRgbaTextureInternal(texture, x, y, w, h, -1, true, false);
   }

   public void drawRgbaTexture(int texture, float x, float y, float w, float h, int tintRgba) {
      this.drawRgbaTextureInternal(texture, x, y, w, h, tintRgba, true, false);
   }

   public void drawRgbaTexture(int texture, float x, float y, float w, float h, int tintRgba, boolean flipVertically) {
      this.drawRgbaTextureInternal(texture, x, y, w, h, tintRgba, flipVertically, false);
   }

   public void drawPremultipliedRgbaTexture(int texture, float x, float y, float w, float h) {
      this.drawRgbaTextureInternal(texture, x, y, w, h, -1, true, true);
   }

   public void drawPremultipliedRgbaTexture(int texture, float x, float y, float w, float h, int tintRgba,
                                            boolean flipVertically) {
      this.drawRgbaTextureInternal(texture, x, y, w, h, tintRgba, flipVertically, true);
   }

   public void drawRgbaTextureWithUV(int texture, float x, float y, float w, float h, float u0, float v0, float u1,
                                     float v1) {
      this.ensureFrame();
      if (texture > 0) {
         this.backend.drawRgbaTexturedQuad(texture, x, y, w, h, u0, v0, u1, v1, this.modulateColor(-1),
                 this.transformStack.current(), false);
      }
   }

   public void drawRgbaTextureWithUVRounded(int texture, float x, float y, float w, float h, float u0, float v0,
                                             float u1, float v1, float rounding) {
      this.ensureFrame();
      if (texture > 0) {
         this.backend.drawRgbaTexturedQuadRounded(texture, x, y, w, h, u0, v0, u1, v1, rounding, this.modulateColor(-1),
                 this.transformStack.current(), false);
      }
   }

   public static int getMcFramebufferTex() {
      if (mc == null || mc.getFramebuffer() == null) return 0;
      try {
         var view = mc.getFramebuffer().getColorAttachmentView();
         if (view != null && !view.isClosed()) {
            var tex = view.texture();
            if (tex instanceof GlTexture glTex) return glTex.getGlId();
         }
      } catch (Exception ignored) {}
      try {
         if (mc.getFramebuffer().getColorAttachment() instanceof GlTexture glTex) return glTex.getGlId();
      } catch (Exception ignored) {}
      return 0;
   }

   public void drawRgbaTextureWithUVRoundedNearest(int texture, float x, float y, float w, float h, float u0, float v0,
                                                   float u1, float v1, float rounding) {
      this.ensureFrame();
      if (texture > 0) {
         float[] radii = scratchRadii(rounding, rounding, rounding, rounding);
         normalizeCornerRadii(w, h, radii);
         this.backend.useNearestFilter(texture);
         this.backend.drawRgbaTexturedQuadRounded(texture, x, y, w, h, u0, v0, u1, v1, radii[0], this.modulateColor(-1),
                 this.transformStack.current(), false);
      }
   }

   public void drawRgbaTextureWithUVSquircle(int texture, float x, float y, float w, float h,
                                             float u0, float v0, float u1, float v1, BorderRadius borderRadius, float cornerSmoothness, boolean nearest) {
      this.ensureFrame();
      this.batcher.flush();
      if (texture <= 0) return;

      if (squircleTexturePipeline == null) {
         squircleTexturePipeline = new realclient.renderengine.render.pipeline.SquircleTexturePipeline();
      }

      int modulatedColor = this.modulateColor(-1);
      float[] m = this.transformStack.current();
      float nx = m[0] * x + m[1] * y + m[2];
      float ny = m[3] * x + m[4] * y + m[5];
      float nw = m[0] * w;
      float nh = m[4] * h;

      squircleTexturePipeline.draw(texture, nx, ny, nw, nh, u0, v0, u1, v1,
              scratchRadii(borderRadius.topLeftRadius() * m[0], borderRadius.bottomLeftRadius() * m[0],
                      borderRadius.topRightRadius() * m[0], borderRadius.bottomRightRadius() * m[0]),
              modulatedColor, 1.0f, cornerSmoothness, IDENTITY, this.frameWidth, this.frameHeight, nearest);
   }

   public void drawImage(int texture, float x, float y, float w, float h) {
      this.drawImage(texture, x, y, w, h, -1);
   }

   public void drawImage(int texture, float x, float y, float w, float h, int tintRgba) {
      this.drawImage(texture, x, y, w, h, tintRgba, false);
   }

   public void drawImage(int texture, float x, float y, float w, float h, int tintRgba, boolean flipVertically) {
      this.drawImage(texture, x, y, w, h, tintRgba, flipVertically, 0.0f);
   }

   public void drawImage(int texture, float x, float y, float w, float h, int tintRgba, boolean flipVertically, float rounding) {
      this.ensureFrame();
      if (texture <= 0) {
         return;
      }

      float v0 = flipVertically ? 1.0F : 0.0F;
      float v1 = flipVertically ? 0.0F : 1.0F;

      if (rounding > 0.0f) {
         this.backend.drawRgbaTexturedQuadRounded(
                 texture, x, y, w, h,
                 0.0F, v0, 1.0F, v1,
                 rounding,
                 this.modulateColor(tintRgba),
                 this.transformStack.current(),
                 false
         );
      } else {
         this.backend.drawRgbaTexturedQuad(
                 texture, x, y, w, h,
                 0.0F, v0, 1.0F, v1,
                 this.modulateColor(tintRgba),
                 this.transformStack.current(),
                 false
         );
      }
   }

   public void drawImage(int texture, float x, float y, float w, float h, float rounding) {
      this.drawImage(texture, x, y, w, h, -1, false, rounding);
   }

   private static final Map<Identifier, Integer> imageTextureCache = new HashMap<>();

   private static final java.util.Set<Identifier> textureManagerBacked = new java.util.HashSet<>();

   private static final Map<Identifier, Integer> textureManagerConfigured = new HashMap<>();
   private final Set<Integer> highQualityMipmappedTextures = new HashSet<>();

   private int resolveTextureId(Identifier identifier) {

      if (identifier.getPath().endsWith(".png")) {

         int live = resolveFromTextureManager(identifier);
         if (live > 0) {
            textureManagerBacked.add(identifier);
            Integer prevConfigured = textureManagerConfigured.get(identifier);
            if (prevConfigured == null || prevConfigured != live) {
               configureLinearClamp(live);
               textureManagerConfigured.put(identifier, live);
            }
            return live;
         }

         textureManagerConfigured.remove(identifier);

         if (textureManagerBacked.contains(identifier)) {
            return 0;
         }
      }

      Integer cached = imageTextureCache.get(identifier);
      if (cached != null && cached > 0) {
         return cached;
      }

      if (cached != null) {
         imageTextureCache.remove(identifier);
      }

      try {
         var resource = mc.getResourceManager().getResource(identifier);
         if (resource.isPresent()) {
            InputStream is = resource.get().getInputStream();
            int texId = uploadImageToGl(is);
            if (texId > 0) {
               imageTextureCache.put(identifier, texId);
               return texId;
            }
         }
      } catch (Exception e) {
         System.err.println("[Renderer2D] ResourceManager failed for " + identifier + ": " + e.getMessage());
      }

      try {
         String path = "assets/" + identifier.getNamespace() + "/" + identifier.getPath();
         InputStream is = Renderer2D.class.getClassLoader().getResourceAsStream(path);
         if (is != null) {
            int texId = uploadImageToGl(is);
            if (texId > 0) {
               imageTextureCache.put(identifier, texId);
               return texId;
            }
         }
      } catch (Exception e) {
         System.err.println("[Renderer2D] ClassLoader failed for " + identifier + ": " + e.getMessage());
      }

      return 0;
   }

   private int resolveFromTextureManager(Identifier identifier) {
      try {
         var tex = mc.getTextureManager().getTexture(identifier);
         if (tex != null) {
            var view = tex.getGlTextureView();
            if (view != null && view.texture() instanceof net.minecraft.client.texture.GlTexture glTex) {
               int id = glTex.getGlId();
               if (id > 0) {
                  return id;
               }
            }
         }
      } catch (Exception e) {

      }
      return 0;
   }

   private void configureLinearClamp(int id) {
      this.batcher.flush();
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
   }

   private int uploadImageToGl(InputStream is) throws Exception {
      this.batcher.flush();
      BufferedImage img = ImageIO.read(is);
      is.close();
      if (img == null) {
         System.err.println("[Renderer2D] ImageIO.read returned null");
         return 0;
      }

      int w = img.getWidth();
      int h = img.getHeight();
      System.err.println("[Renderer2D] Image size: " + w + "x" + h);

      BufferedImage converted = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      converted.getGraphics().drawImage(img, 0, 0, null);

      int[] pixels = new int[w * h];
      converted.getRGB(0, 0, w, h, pixels, 0, w);

      ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
      for (int row = h - 1; row >= 0; row--) {
         for (int col = 0; col < w; col++) {
            int p = pixels[row * w + col];
            buf.put((byte)((p >> 16) & 0xFF));
            buf.put((byte)((p >> 8) & 0xFF));
            buf.put((byte)(p & 0xFF));
            buf.put((byte)((p >> 24) & 0xFF));
         }
      }
      buf.flip();

      int texId = GL11.glGenTextures();
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
      GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 33071);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 33071);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

      System.err.println("[Renderer2D] Uploaded GL texture id=" + texId);
      return texId;
   }

   public void drawImage(Identifier identifier, float x, float y, float w, float h) {
      int texId = this.resolveTextureId(identifier);
      if (texId > 0) {
         this.drawImage(texId, x, y, w, h);
      } else {

         this.drawRect(x, y, w, h, 0xFF0066FF);
      }
   }

   public void drawImage(Identifier identifier, float x, float y, float w, float h, int tintRgba) {
      int texId = this.resolveTextureId(identifier);
      if (texId > 0) this.drawImage(texId, x, y, w, h, tintRgba);
   }

   public void drawImageBlurred(Identifier identifier, float x, float y, float w, float h,
                                float blurRadius, int tintRgba) {
      this.ensureFrame();
      int texture = this.resolveTextureId(identifier);
      if (texture <= 0 || w <= 0.0f || h <= 0.0f || blurRadius <= 0.0f) return;
      if (this.imageBlurPipeline == null) this.imageBlurPipeline = new ImageBlurPipeline();
      this.imageBlurPipeline.draw(this, texture, x, y, w, h, blurRadius, tintRgba);
   }

   public void drawBlurredLayer(float x, float y, float w, float h,
                                float blurRadius, float opacity, Runnable layerContent) {
      this.ensureFrame();
      if (layerContent == null || w <= 0.0f || h <= 0.0f || opacity <= 0.002f) return;

      float safeOpacity = Math.max(0.0f, Math.min(1.0f, opacity));

      if (blurRadius <= 0.002f) {
         this.drawLayerContentDirect(layerContent, safeOpacity);
         return;
      }

      if (this.layerBlurDepth > 0) {
         this.drawLayerContentDirect(layerContent, safeOpacity);
         return;
      }

      if (this.layerBlurPipeline == null) this.layerBlurPipeline = new LayerBlurPipeline();
      this.layerBlurDepth++;
      try {
         this.layerBlurPipeline.draw(this, x, y, w, h, blurRadius, safeOpacity, layerContent);
      } finally {
         this.layerBlurDepth--;
      }
   }

   private void drawLayerContentDirect(Runnable layerContent, float opacity) {
      if (opacity >= 0.998f) {
         layerContent.run();
         return;
      }
      this.pushAlpha(opacity);
      try {
         layerContent.run();
      } finally {
         this.popAlpha();
      }
   }

   public void drawImage(Identifier identifier, float x, float y, float w, float h, int tintRgba, boolean flipVertically) {
      int texId = this.resolveTextureId(identifier);
      if (texId > 0) this.drawImage(texId, x, y, w, h, tintRgba, flipVertically);
   }

   public void drawImage(Identifier identifier, float x, float y, float w, float h, int tintRgba, boolean flipVertically, float rounding) {
      int texId = this.resolveTextureId(identifier);
      if (texId > 0) this.drawImage(texId, x, y, w, h, tintRgba, flipVertically, rounding);
   }

   public void drawImageRegion(Identifier identifier, float x, float y, float w, float h,
                               float u0, float v0, float u1, float v1, int tintRgba,
                               boolean nearestFilter) {
      this.ensureFrame();
      int texture = this.resolveTextureId(identifier);
      if (texture <= 0) return;
      this.backend.drawRgbaTexturedQuad(texture, x, y, w, h, u0, v0, u1, v1,
              this.modulateColor(tintRgba), this.transformStack.current(), false);
      if (nearestFilter) this.backend.useNearestFilter(texture);
   }

   public void drawImageRegionHighQuality(
           Identifier identifier,
           float x, float y, float w, float h,
           float u0, float v0, float u1, float v1,
           int tintRgba) {
      this.ensureFrame();
      int texture = this.resolveTextureId(identifier);
      if (texture <= 0 || w <= 0.0f || h <= 0.0f) return;
      this.configureHighQualityMipmaps(texture);
      this.backend.drawRgbaTexturedQuad(
              texture, x, y, w, h,
              u0, v0, u1, v1,
              this.modulateColor(tintRgba),
              this.transformStack.current(), false);
   }

   public void drawImageHighQuality(Identifier identifier, float x, float y, float w, float h) {
      this.drawImageHighQuality(identifier, x, y, w, h, -1);
   }

   public void drawImageHighQuality(Identifier identifier, float x, float y, float w, float h, int tintRgba) {
      this.ensureFrame();
      int texture = this.resolveTextureId(identifier);
      if (texture <= 0 || w <= 0.0f || h <= 0.0f) return;
      this.configureHighQualityMipmaps(texture);

      float drawX = x;
      float drawY = y;
      float drawW = w;
      float drawH = h;
      float[] transform = this.transformStack.current();

      if (Math.abs(transform[1]) < 0.00001f && Math.abs(transform[3]) < 0.00001f
              && Math.abs(transform[0]) > 0.00001f && Math.abs(transform[4]) > 0.00001f) {
         float screenLeft = transform[0] * x + transform[2];
         float screenTop = transform[4] * y + transform[5];
         float screenRight = transform[0] * (x + w) + transform[2];
         float screenBottom = transform[4] * (y + h) + transform[5];

         float snappedLeft = Math.round(screenLeft);
         float snappedTop = Math.round(screenTop);
         float snappedRight = Math.round(screenRight);
         float snappedBottom = Math.round(screenBottom);
         if (snappedRight == snappedLeft) snappedRight += Math.signum(transform[0]);
         if (snappedBottom == snappedTop) snappedBottom += Math.signum(transform[4]);

         drawX = (snappedLeft - transform[2]) / transform[0];
         drawY = (snappedTop - transform[5]) / transform[4];
         drawW = (snappedRight - snappedLeft) / transform[0];
         drawH = (snappedBottom - snappedTop) / transform[4];
      }

      this.backend.drawRgbaTexturedQuad(texture, drawX, drawY, drawW, drawH,
              0.0f, 0.0f, 1.0f, 1.0f,
              this.modulateColor(tintRgba), transform, false);
   }

   private void configureHighQualityMipmaps(int texture) {
      if (!this.highQualityMipmappedTextures.add(texture)) return;
      this.batcher.flush();

      int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
      int sourceWidth = GL11.glGetTexLevelParameteri(
              GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
      int sourceHeight = GL11.glGetTexLevelParameteri(
              GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
      int maxDimension = Math.max(sourceWidth, sourceHeight);
      int maxMipmapLevel = maxDimension > 0
              ? 31 - Integer.numberOfLeadingZeros(maxDimension) : 0;
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, maxMipmapLevel);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);

      GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.85f);
      GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
   }

   private void drawRgbaTextureInternal(
           int texture, float x, float y, float w, float h, int tintRgba, boolean flipVertically,
           boolean preservePremultipliedColor) {
      this.ensureFrame();
      if (texture > 0) {
         float v0 = flipVertically ? 1.0F : 0.0F;
         float v1 = flipVertically ? 0.0F : 1.0F;
         this.backend
                 .drawRgbaTexturedQuad(
                         texture, x, y, w, h, 0.0F, v0, 1.0F, v1, this.modulateColor(tintRgba),
                         this.transformStack.current(), preservePremultipliedColor);
      }
   }

   public void end() {
      if (this.frameBegun) {
         try {
            if (this.batcher != null) {
               this.batcher.flush();
            }

            if (this.backend != null) {
               this.backend.endFrame();
            }

            RenderFrameMetrics.getInstance().endFrame();
         } catch (Exception var5) {
            System.err.println("Error in Renderer2D.end(): " + var5.getMessage());
            var5.printStackTrace();
         } finally {
            this.frameBegun = false;
            this.frameWidth = 0;
            this.frameHeight = 0;
            this.clearClipStack();
            this.transformStack.clear();
            this.resetAlphaStack();
         }
      }
   }

   public void flush() {
      this.ensureFrame();
      this.batcher.flush();
   }

   public float[] getCurrentTransformMatrix() {
      this.ensureFrame();
      return this.transformStack.current().clone();
   }

   public void copyCurrentTransformMatrix(float[] destination) {
      this.ensureFrame();
      if (destination == null || destination.length < 9) {
         throw new IllegalArgumentException("Transform destination must contain at least 9 floats");
      }
      System.arraycopy(this.transformStack.current(), 0, destination, 0, 9);
   }

   public float getCurrentAlphaMultiplier() {
      this.ensureFrame();
      return this.currentAlphaMultiplier();
   }

   public int getFrameWidth() {
      this.ensureFrame();
      return this.frameWidth;
   }

   public int getFrameHeight() {
      this.ensureFrame();
      return this.frameHeight;
   }

   public int[] getCurrentClipRect() {
      this.ensureFrame();
      Renderer2D.ClipState clip = this.clipStack.peek();
      return clip == null ? null : new int[]{clip.x, clip.y, clip.w, clip.h};
   }

   public boolean copyCurrentClipRect(int[] destination) {
      this.ensureFrame();
      if (destination == null || destination.length < 4) {
         throw new IllegalArgumentException("Clip destination must contain at least 4 integers");
      }
      Renderer2D.ClipState clip = this.clipStack.peek();
      if (clip == null) {
         return false;
      }
      destination[0] = clip.x;
      destination[1] = clip.y;
      destination[2] = clip.w;
      destination[3] = clip.h;
      return true;
   }

   public void pushBlendMode(BlendMode mode) {
      this.ensureFrame();
      this.batcher.flush();
      (mode == null ? BlendMode.NORMAL : mode).apply();
   }

   public void popBlendMode() {
      this.ensureFrame();
      this.batcher.flush();
      BlendMode.restoreDefault();
   }

   public void drawBlendRect(float x, float y, float w, float h, BorderRadius borderRadius, int color, BlendMode mode) {
      this.drawBlendRect(x, y, w, h, borderRadius, color, 2.0F, mode);
   }

   public void drawBlendRect(float x, float y, float w, float h, BorderRadius borderRadius, int color, float squirt, BlendMode mode) {
      this.ensureFrame();
      if (mode == null || !mode.isSoft()) {

         this.drawSquircle(x, y, w, h, squirt, borderRadius, color);
         return;
      }
      this.batcher.flush();
      if (this.blendModePipeline == null) {
         this.blendModePipeline = new BlendModePipeline();
      }
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      float[] gl = this.toGlMatrix(m);
      float[] radii = scratchRadii(
            borderRadius.topLeftRadius(), borderRadius.bottomLeftRadius(),
            borderRadius.topRightRadius(), borderRadius.bottomRightRadius());
      this.blendModePipeline.drawBlend(x, y, w, h, radii, modulatedColor, squirt, mode.softId(), gl, this.frameWidth, this.frameHeight);
   }

   public void pushClipRect(int x, int y, int w, int h) {
      this.pushRoundedClipRect((float) x, (float) y, (float) w, (float) h, 0.0F, 0.0F, 0.0F, 0.0F);
   }
   public void pushClipRect(float x, float y, float w, float h) {
      this.pushRoundedClipRect(x, y, w, h, 0.0F, 0.0F, 0.0F, 0.0F);
   }

   public void pushRoundedClipRect(float x, float y, float w, float h, float roundTopLeft, float roundTopRight,
                                   float roundBottomRight, float roundBottomLeft) {
      this.ensureFrame();
      Renderer2D.ClipState incoming = Renderer2D.ClipState.fromRect(
              x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, this.transformStack.current());
      Renderer2D.ClipState applied;
      if (this.clipStack.isEmpty()) {
         applied = incoming;
      } else {
         Renderer2D.ClipState current = this.clipStack.peek();
         applied = Renderer2D.ClipState.intersect(current, incoming);
         if (applied != incoming) Renderer2D.ClipState.release(incoming);
      }

      this.clipStack.push(applied);
      this.applyClipState(applied);
   }

   public void popClipRect() {
      this.ensureFrame();
      if (!this.clipStack.isEmpty()) {
         Renderer2D.ClipState removed = this.clipStack.pop();
         if (this.clipStack.isEmpty()) {
            this.backend.setScissorEnabled(false);
         } else {
            this.applyClipState(this.clipStack.peek());
         }
         Renderer2D.ClipState.release(removed);
      }
   }

   private void clearClipStack() {
      while (!this.clipStack.isEmpty()) {
         Renderer2D.ClipState.release(this.clipStack.pop());
      }
   }

   private void applyClipState(Renderer2D.ClipState state) {
      if (state == null) {
         this.backend.setScissorEnabled(false);
      } else {
         this.backend.setScissorEnabled(true);
         this.backend
                 .setScissorRect(
                         state.x(), state.y(), state.w(), state.h(), state.roundTopLeft(), state.roundTopRight(),
                         state.roundBottomRight(), state.roundBottomLeft());
      }
   }

   private void beginPipelineClip() {
      Renderer2D.ClipState c = this.clipStack.peek();
      if (c == null || c.w() <= 0 || c.h() <= 0) {
         return;
      }
      int sx = c.x();
      int sy = this.frameHeight - (c.y() + c.h());
      int sw = Math.max(0, c.w());
      int sh = Math.max(0, c.h());
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      GL11.glScissor(sx, sy, sw, sh);
   }

   private void endPipelineClip() {

      GL11.glDisable(GL11.GL_SCISSOR_TEST);
   }

   /** HUD panels have no glow / colored shadow: this does nothing. */
   public void hudShadow(float x, float y, float w, float h, float rounding, float blurStrength, float spread, int rgbaPremul) {
   }

   public void rectOutline(float x, float y, float w, float h, int rgbaPremul, float thickness) {
      this.ensureFrame();
      float renderThickness = Math.max(thickness, 0.1F);
      float offset = renderThickness / 2.0F;
      x -= offset;
      y -= offset;
      w += renderThickness;
      h += renderThickness;
      int color = this.modulateColor(rgbaPremul);
      if (thickness < 1.0F) {
         float alphaFactor = thickness;
         int a = color >>> 24 & 0xFF;
         int na = Math.round(a * alphaFactor);
         color = na << 24 | (color & 0x00FFFFFF);
      }
      this.batcher
              .enqueueRectOutline(x, y, w, h, 0.0F, 0.0F, 0.0F, 0.0F, color,
                      Math.max(1.0F, renderThickness), this.transformStack.current());
   }

   public void rectOutline(float x, float y, float w, float h, float rounding, float squirt, int rgbaPremul, float thickness) {
      float r1 = rounding * squirt / 2.0f;
      this.rectOutline(x, y, w, h, r1, r1, r1, r1, rgbaPremul, thickness);
   }
   public void rectOutline(float x, float y, float w, float h, float rounding, int rgbaPremul, float thickness) {
      float r1 = rounding;
      this.rectOutline(x, y, w, h, r1, r1, r1, r1, rgbaPremul, thickness);
   }

   public void rectOutline(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           int rgbaPremul,
           float thickness) {
      this.ensureFrame();
      float[] radii = scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
      float renderThickness = Math.max(thickness, 0.1F);
      float offset = renderThickness / 2.0F;
      x -= offset;
      y -= offset;
      w += renderThickness;
      h += renderThickness;
      normalizeCornerRadii(w, h, radii);
      int color = this.modulateColor(rgbaPremul);
      if (thickness < 1.0F) {
         float alphaFactor = thickness;
         int a = color >>> 24 & 0xFF;
         int na = Math.round(a * alphaFactor);
         color = na << 24 | (color & 0x00FFFFFF);
      }
      this.batcher
              .enqueueRectOutline(
                      x, y, w, h, radii[0], radii[1], radii[2], radii[3], color,
                      Math.max(1.0F, renderThickness), this.transformStack.current());
   }

   public void gradient(float x, float y, float w, float h, int c00, int c10, int c11, int c01) {
      this.gradient(x, y, w, h, 0.0F, 0.0F, 0.0F, 0.0F, c00, c10, c11, c01, false);
   }

   public void gradient(float x, float y, float w, float h, int c00, int c10, int c11, int c01, boolean anim) {
      this.gradient(x, y, w, h, 0.0F, 0.0F, 0.0F, 0.0F, c00, c10, c11, c01, anim);
   }

   public void animatedGradientBar(float x, float y, float w, float h,
                                   int startColor, int endColor, float speed, float phase) {
      float time = System.nanoTime() / 1_000_000_000.0f * speed + phase;
      float leftProgress = 0.5f + 0.5f * (float)Math.sin(time);
      float rightProgress = 0.5f + 0.5f * (float)Math.sin(time + 1.65f);
      int leftColor = ColorUtil.interpolateColor(startColor, endColor, leftProgress);
      int rightColor = ColorUtil.interpolateColor(startColor, endColor, rightProgress);
      this.gradient(x, y, w, h, leftColor, rightColor, rightColor, leftColor);
   }

   public void gradient(float x, float y, float w, float h, float rounding, int c00, int c10, int c11, int c01) {
      this.gradient(x, y, w, h, rounding, rounding, rounding, rounding, c00, c10, c11, c01, false);
   }

   public void gradient(float x, float y, float w, float h, float rounding, int c00, int c10, int c11, int c01, boolean anim) {
      this.gradient(x, y, w, h, rounding, rounding, rounding, rounding, c00, c10, c11, c01, anim);
   }

   public void gradient(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           int c00,
           int c10,
           int c11,
           int c01) {
      this.gradient(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, c00, c10, c11, c01, false);
   }

   public void gradient(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           int c00,
           int c10,
           int c11,
           int c01,
           boolean anim) {
      this.ensureFrame();
      float[] radii = scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
      normalizeCornerRadii(w, h, radii);
      int nc00 = this.modulateColor(c00);
      int nc10 = this.modulateColor(c10);
      int nc11 = this.modulateColor(c11);
      int nc01 = this.modulateColor(c01);
      if (anim) {
         float t = (float)((System.currentTimeMillis() % 10000L) / 200.0);
         float offset = t * 0.4f;
         int idx = (int)offset;
         float frac = offset - idx;
         int a = gradientCorner(nc00, nc10, nc11, nc01, idx);
         int b = gradientCorner(nc00, nc10, nc11, nc01, idx + 1);
         int c = gradientCorner(nc00, nc10, nc11, nc01, idx + 2);
         int d = gradientCorner(nc00, nc10, nc11, nc01, idx + 3);
         nc00 = Renderer2D.ColorUtil.interpolateColor(a, b, (double)frac);
         nc10 = Renderer2D.ColorUtil.interpolateColor(b, c, (double)frac);
         nc11 = Renderer2D.ColorUtil.interpolateColor(c, d, (double)frac);
         nc01 = Renderer2D.ColorUtil.interpolateColor(d, a, (double)frac);
      }
      this.batcher
              .enqueueGradient(
                      x,
                      y,
                      w,
                      h,
                      radii[0],
                      radii[1],
                      radii[2],
                      radii[3],
                      nc00,
                      nc10,
                      nc11,
                      nc01,
                      this.transformStack.current());
   }

   public void gradientOutline(float x, float y, float w, float h, float rounding, int c00, int c10, int c11, int c01, float thickness) {
      this.gradientOutline(x, y, w, h, rounding, rounding, rounding, rounding, c00, c10, c11, c01, thickness, false);
   }

   public void gradientOutline(float x, float y, float w, float h, float rounding, int c00, int c10, int c11, int c01, float thickness, boolean anim) {
      this.gradientOutline(x, y, w, h, rounding, rounding, rounding, rounding, c00, c10, c11, c01, thickness, anim);
   }

   public void gradientOutline(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           int c00,
           int c10,
           int c11,
           int c01,
           float thickness) {
      this.gradientOutline(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, c00, c10, c11, c01, thickness, false);
   }

   public void gradientOutline(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           int c00,
           int c10,
           int c11,
           int c01,
           float thickness,
           boolean anim) {
      this.ensureFrame();
      float[] radii = scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
      x--;
      y--;
      w += 2.0F;
      h += 2.0F;
      normalizeCornerRadii(w, h, radii);
      int nc00 = this.modulateColor(c00);
      int nc10 = this.modulateColor(c10);
      int nc11 = this.modulateColor(c11);
      int nc01 = this.modulateColor(c01);
      if (anim) {
         float t = (float)((System.currentTimeMillis() % 3000) / 3000.0);
         float offset = t * 4.0f;
         int idx = (int)offset;
         float frac = offset - idx;
         int a = gradientCorner(nc00, nc10, nc11, nc01, idx);
         int b = gradientCorner(nc00, nc10, nc11, nc01, idx + 1);
         int c = gradientCorner(nc00, nc10, nc11, nc01, idx + 2);
         int d = gradientCorner(nc00, nc10, nc11, nc01, idx + 3);
         nc00 = Renderer2D.ColorUtil.interpolateColor(a, b, (double)frac);
         nc10 = Renderer2D.ColorUtil.interpolateColor(b, c, (double)frac);
         nc11 = Renderer2D.ColorUtil.interpolateColor(c, d, (double)frac);
         nc01 = Renderer2D.ColorUtil.interpolateColor(d, a, (double)frac);
      }
      this.batcher
              .enqueueGradientOutline(
                      x, y, w, h, radii[0], radii[1], radii[2], radii[3],
                      nc00,
                      nc10,
                      nc11,
                      nc01,
                      Math.max(1.0F, thickness),
                      this.transformStack.current());
   }

   public void horizontalGradient(float x, float y, float w, float h, int leftColor, int rightColor) {
      this.gradient(x, y, w, h, leftColor, rightColor, rightColor, leftColor);
   }

   public void horizontalGradient(float x, float y, float w, float h, float rounding, int leftColor, int rightColor) {
      this.gradient(x, y, w, h, rounding, leftColor, rightColor, rightColor, leftColor);
   }

   public void horizontalGradient(
           float x, float y, float w, float h, float roundTopLeft, float roundTopRight, float roundBottomRight,
           float roundBottomLeft, int leftColor, int rightColor) {
      this.gradient(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, leftColor, rightColor,
              rightColor, leftColor);
   }

   public void verticalGradient(float x, float y, float w, float h, int topColor, int bottomColor) {
      this.gradient(x, y, w, h, topColor, topColor, bottomColor, bottomColor);
   }

   public void verticalGradient(float x, float y, float w, float h, float rounding, int topColor, int bottomColor) {
      this.gradient(x, y, w, h, rounding, topColor, topColor, bottomColor, bottomColor);
   }

   public void drawRect(float x, float y, float w, float h, int rgbaPremul) {
      this.rect(x, y, w, h, rgbaPremul);
   }

   private void drawLiquidGlassInternal(
           float x,
           float y,
           float w,
           float h,
           int color,
           float globalAlpha,
           float refractZoom,
           float distortionStrength,
           float shapeRoundness,
           float blurPixelStep,
           float tintStrength,
           float glowIntensity,
           float glowSpeed) {
      this.ensureFrame();
      this.batcher.flush();

      int modulatedColor = this.modulateColor(color);
      float modulatedGlobalAlpha = globalAlpha * this.currentAlphaMultiplier();
      this.ensureLiquidGlassInitialized();
      GlState.Snapshot state = GlState.push();

      try {
         this.liquidGlassShader.use();
         this.setLiquidGlassMatrix("uMatrix", this.transformStack.current());
         this.setLiquidGlassUniform("uViewport", (float)this.frameWidth, (float)this.frameHeight);
         this.setLiquidGlassUniform("iTime", (float)(System.currentTimeMillis() % 1000000L) / 1000.0F);
         this.setLiquidGlassUniform("Size", w, h);
         this.setLiquidGlassUniform("GlobalAlpha", modulatedGlobalAlpha);
         this.setLiquidGlassUniform("GlassRefractZoom", refractZoom);
         this.setLiquidGlassUniform("GlassDistortionStrength", distortionStrength);
         this.setLiquidGlassUniform("GlassRoundness", shapeRoundness);
         this.setLiquidGlassUniform("GlassBlurPixelStep", blurPixelStep);
         this.setLiquidGlassUniform("GlassTintStrength", tintStrength);
         this.setLiquidGlassUniform("GlassGlowIntensity", glowIntensity);
         this.setLiquidGlassUniform("GlassGlowSpeed", glowSpeed);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, getMcFramebufferTex());
         int samplerLoc = this.liquidGlassShader.getUniformLocation("Sampler0");
         if (samplerLoc != -1) {
            GL20.glUniform1i(samplerLoc, 0);
         }

         float r = (float)(modulatedColor >> 16 & 255) / 255.0F;
         float g = (float)(modulatedColor >> 8 & 255) / 255.0F;
         float b = (float)(modulatedColor & 255) / 255.0F;
         float a = (float)(modulatedColor >> 24 & 255) / 255.0F;
         setShaderVertex(this.liquidGlassVertices, 0, x, y, 0.0F, 0.0F, r, g, b, a);
         setShaderVertex(this.liquidGlassVertices, 1, x, y + h, 0.0F, 1.0F, r, g, b, a);
         setShaderVertex(this.liquidGlassVertices, 2, x + w, y + h, 1.0F, 1.0F, r, g, b, a);
         setShaderVertex(this.liquidGlassVertices, 3, x + w, y, 1.0F, 0.0F, r, g, b, a);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.liquidGlassVbo);
         GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, this.liquidGlassVertices);
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL30.glBindVertexArray(this.liquidGlassVao);
         GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
         GL30.glBindVertexArray(0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
      } finally {
         GlState.pop(state);
      }
   }

   public void drawLiquidGlass(float x, float y, float w, float h, int color, float round,float power) {
      this.drawLiquidGlassRect(x, y, w, h, round, power * 2, color);
   }

   /** LunaWare liquid-glass API with explicit tint and effect controls. */
   public void glass(float x, float y, float w, float h, float rounding, Color tint, float alpha,
                     float distortion, float edgeLight, float shine, float blurStrength,
                     float innerDistortion, boolean innerBlur) {
      this.ensureFrame();
      this.batcher.flush();
      LunaBackdropRenderer.drawGlass(x, y, w, h, rounding, tint, alpha, distortion, edgeLight, shine,
              blurStrength, innerDistortion, innerBlur, this.transformStack.current(), this.frameWidth, this.frameHeight);
   }

   /**
    * Shared background for every client GUI surface.  Keeping it here makes
    * ClickGUI, overlays and compact panels visually identical.
    */
   public void drawGuiBackground(float x, float y, float w, float h, float rounding, float alpha) {
      drawGuiBackground(x, y, w, h, rounding, alpha, true);
   }

   public void drawGuiBackground(float x, float y, float w, float h, float rounding,
                                 float alpha, boolean allowBlur) {
      if (w <= 0.0f || h <= 0.0f || alpha <= 0.001f) return;
      // Rects and blur are modulated by the renderer alpha stack internally;
      // liquid glass is an immediate shader pass, so it needs that alpha here.
      float surfaceAlpha = Math.max(0.0f, Math.min(1.0f, alpha))
              * Math.max(0.0f, Math.min(1.0f, ClickGui.guiAlpha.get().floatValue()));
      float glassAlpha = surfaceAlpha * cachedAlpha;
      float safeCorner = Math.max(0.0f, Math.min(rounding, Math.min(w, h) * 0.5f));
      float blurStrength = ClickGui.blurStrength.get().floatValue();
      if (ClickGui.shadowGUI.get()) {
         shadow(x, y, w, h, safeCorner, ClickGui.shadowStrength.get().floatValue(), 0,
                 realclient.utils.render.ColorUtil.multAlpha(ColorUtil.getColor(0,0,0), ClickGui.shadowAlpha.get().floatValue() * alpha));
      }
      long styleFrame = realclient.RealClient.getRenderFrameId();
      if (guiGlassTransitionFrame != styleFrame) {
         guiGlassTransitionFrame = styleFrame;
         guiGlassTransition.update();
         guiGlassTransition.run(ClickGui.isGuiLiquidGlass() ? 1.0 : 0.0, 0.28, Easings.CUBIC_OUT, true);
      }
      float glassMix = Math.max(0.0f, Math.min(1.0f, (float) guiGlassTransition.get()));
      float minimalMix = 1.0f - glassMix;
      if (allowBlur && ClickGui.blurGui.get() && minimalMix > 0.0001f) {
         blur(x, y, w, h, blurStrength, safeCorner, surfaceAlpha * minimalMix);
      }
      if (glassMix > 0.0001f) {
         glass(x, y, w, h, safeCorner, realclient.utils.render.ColorUtil.glassTint(), glassAlpha * glassMix,
                 ClickGui.silaBlurs.get().floatValue(), 2.0f, 1.0f,
                 allowBlur && ClickGui.blurGui.get() ? Math.min(4.0f, blurStrength / 25.0f) : 0.0f,
                 18.0f, allowBlur && ClickGui.blurGui.get());
      }
      float userAlpha = Math.max(0.0f, Math.min(1.0f, ClickGui.guiAlpha.get().floatValue()));
      float baseOverlay = (155.0f * minimalMix + 80.0f * glassMix) * userAlpha;
      // The last 15% of the slider fades the overlay to fully opaque, so the
      // maximum setting really removes transparency (base overlay tops out at ~60%).
      float opaqueT = Math.max(0.0f, Math.min(1.0f, (userAlpha - 0.85f) / 0.15f));
      float overlayAlpha = (baseOverlay + (255.0f - baseOverlay) * opaqueT)
              * Math.max(0.0f, Math.min(1.0f, alpha));
      rect(x, y, w, h, safeCorner, new Color(0, 0, 0, Math.round(overlayAlpha)).getRGB());
   }

   public void refreshGlassBackground(float blurStrength) {
      this.ensureFrame();
      this.batcher.flush();
      LunaBackdropRenderer.refresh(blurStrength, this.frameWidth, this.frameHeight);
   }

   private void ensureSkyShaderInitialized() {
      if (this.skyShaderInitialized) return;
      this.skyShader = ShaderProgram.fromResources("assets/realclient/shaders/core/skyshader.vsh", "assets/realclient/shaders/core/skyshader.fsh");
      this.skyShaderStorm = ShaderProgram.fromResources("assets/realclient/shaders/core/skyshader.vsh", "assets/realclient/shaders/core/skyshader_storm.fsh");
      this.skyShaderSunset = ShaderProgram.fromResources("assets/realclient/shaders/core/skyshader.vsh", "assets/realclient/shaders/core/skyshader_sunset.fsh");
      this.skyShaderVao = GL30.glGenVertexArrays();
      this.skyShaderVbo = GL15.glGenBuffers();
      this.skyShaderIbo = GL15.glGenBuffers();
      GL30.glBindVertexArray(this.skyShaderVao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.skyShaderVbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 144L, GL15.GL_DYNAMIC_DRAW);
      GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.skyShaderIbo);
      GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);

      int posAttrib = GL20.glGetAttribLocation(this.skyShader.id(), "Position");
      if (posAttrib != -1) {
         GL20.glEnableVertexAttribArray(posAttrib);
         GL20.glVertexAttribPointer(posAttrib, 3, GL11.GL_FLOAT, false, 36, 0L);
      }

      int posAttribStorm = GL20.glGetAttribLocation(this.skyShaderStorm.id(), "Position");
      if (posAttribStorm != -1) {
         GL20.glEnableVertexAttribArray(posAttribStorm);
         GL20.glVertexAttribPointer(posAttribStorm, 3, GL11.GL_FLOAT, false, 36, 0L);
      }
      int posAttribSunset = GL20.glGetAttribLocation(this.skyShaderSunset.id(), "Position");
      if (posAttribSunset != -1) {
         GL20.glEnableVertexAttribArray(posAttribSunset);
         GL20.glVertexAttribPointer(posAttribSunset, 3, GL11.GL_FLOAT, false, 36, 0L);
      }
      GL30.glBindVertexArray(0);
      this.skyShaderInitialized = true;
   }

   public void drawSkyShader(MatrixStack matrices, Camera camera) {
      this.drawSkyShader(matrices, camera, 0);
   }

   public void drawSkyShader(MatrixStack matrices, Camera camera, int shaderIndex) {
      this.ensureSkyShaderInitialized();
      GlState.Snapshot state = GlState.push();
      try {
         ShaderProgram active = this.skyShader;
         if (shaderIndex == 1) active = this.skyShaderStorm;
         else if (shaderIndex == 2) active = this.skyShaderSunset;
         active.use();

         int width = mc.getWindow().getFramebufferWidth();
         int height = mc.getWindow().getFramebufferHeight();

         float time = (float)(System.currentTimeMillis() % 1000000L) / 1000.0F;
         float yaw = camera.getYaw();
         float pitch = camera.getPitch();
         float fov = mc.options.getFov().getValue().floatValue();
         float focal = (float) (1.0 / (2.0 * Math.tan(Math.toRadians(fov / 2.0))));

         int color = realclient.renderengine.render.Renderer2D.ColorUtil.getClientColor();
         float r = ((color >> 16) & 0xFF) / 255.0f;
         float g = ((color >> 8) & 0xFF) / 255.0f;
         float b = (color & 0xFF) / 255.0f;

         int color2 = realclient.renderengine.render.Renderer2D.ColorUtil.getClientColor2();
         float r2 = ((color2 >> 16) & 0xFF) / 255.0f;
         float g2 = ((color2 >> 8) & 0xFF) / 255.0f;
         float b2 = (color2 & 0xFF) / 255.0f;

         GL20.glUniform2f(active.getUniformLocation("resolution"), (float)width, (float)height);
         GL20.glUniform1f(active.getUniformLocation("time"), time);
         GL20.glUniform1f(active.getUniformLocation("alpha"), 1.0f);
         GL20.glUniform1f(active.getUniformLocation("yaw"), yaw);
         GL20.glUniform1f(active.getUniformLocation("pitch"), pitch);
         GL20.glUniform1f(active.getUniformLocation("focal"), focal);

         if (shaderIndex == 0) {

            GL20.glUniform3f(active.getUniformLocation("clientColor"), r, g, b);
         } else {

            GL20.glUniform3f(active.getUniformLocation("PrimaryColor"), r, g, b);
            GL20.glUniform3f(active.getUniformLocation("SecondaryColor"), r2, g2, b2);
            GL20.glUniform3f(active.getUniformLocation("AccentColor"), r, g, b);
            if (shaderIndex == 2) {

               float sunYaw = (float) Math.toRadians(-yaw + 180.0f);
               float sunPitch = (float) Math.toRadians(6.0f);
               float sx = (float)(Math.cos(sunPitch) * Math.cos(sunYaw));
               float sy = (float) Math.sin(sunPitch);
               float sz = (float)(Math.cos(sunPitch) * Math.sin(sunYaw));
               GL20.glUniform3f(active.getUniformLocation("SunDir"), sx, sy, sz);
               GL20.glUniform1f(active.getUniformLocation("Haze"), 0.6f);
            }
         }

         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.skyShaderVbo);
         GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, FULLSCREEN_VERTICES);

         GL11.glEnable(GL11.GL_BLEND);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glEnable(GL11.GL_DEPTH_TEST);
         GL11.glDepthFunc(GL11.GL_LEQUAL);
         GL11.glDepthMask(false);

         GL30.glBindVertexArray(this.skyShaderVao);
         GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
         GL30.glBindVertexArray(0);
         GL11.glDepthMask(true);
         GL11.glEnable(GL11.GL_DEPTH_TEST);
      } finally {
         GlState.pop(state);
      }
   }

   private void ensureOrbBgInitialized() {
      if (this.orbBgInitialized) return;
      this.orbBgShader = ShaderProgram.fromResources("assets/realclient/shaders/core/orb_bg.vsh", "assets/realclient/shaders/core/orb_bg.fsh");
      this.orbBgVao = GL30.glGenVertexArrays();
      this.orbBgVbo = GL15.glGenBuffers();
      this.orbBgIbo = GL15.glGenBuffers();
      GL30.glBindVertexArray(this.orbBgVao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.orbBgVbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 144L, GL15.GL_DYNAMIC_DRAW);
      GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.orbBgIbo);
      GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);

      int posAttrib = GL20.glGetAttribLocation(this.orbBgShader.id(), "Position");
      if (posAttrib != -1) {
         GL20.glEnableVertexAttribArray(posAttrib);
         GL20.glVertexAttribPointer(posAttrib, 3, GL11.GL_FLOAT, false, 36, 0L);
      }
      GL30.glBindVertexArray(0);

      this.orbBgFbo = GL30.glGenFramebuffers();
      this.orbBgTex = GL11.glGenTextures();
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.orbBgTex);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 33071);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 33071);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

      this.orbBgInitialized = true;
   }

   private void ensureOrbBg2Initialized() {
      if (this.orbBg2Initialized) return;
      this.orbBg2Shader = ShaderProgram.fromResources("assets/realclient/shaders/core/orb_bg2.vsh", "assets/realclient/shaders/core/orb_bg2.fsh");
      this.orbBg2Initialized = true;
   }

   public void drawOrbBackground() {
      this.drawOrbBackground(0);
   }

   public void drawOrbBackground(int shaderIndex) {
      this.ensureFrame();
      this.batcher.flush();
      this.ensureOrbBgInitialized();
      if (shaderIndex == 1) this.ensureOrbBg2Initialized();

      int width = mc.getWindow().getFramebufferWidth();
      int height = mc.getWindow().getFramebufferHeight();
      int halfW = Math.max(1, width / 2);
      int halfH = Math.max(1, height / 2);

      if (this.orbBgFboW != halfW || this.orbBgFboH != halfH) {
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.orbBgTex);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, halfW, halfH, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.orbBgFbo);
         GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, 36064, GL11.GL_TEXTURE_2D, this.orbBgTex, 0);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
         this.orbBgFboW = halfW;
         this.orbBgFboH = halfH;
      }

      float time = (float)(System.currentTimeMillis() % 1000000L) / 1000.0F;

      int color = Renderer2D.ColorUtil.getClientColor();
      float r = ((color >> 16) & 0xFF) / 255.0f;
      float g = ((color >> 8) & 0xFF) / 255.0f;
      float b = (color & 0xFF) / 255.0f;

      float mx = (float)(Math.sin(time * 0.05) * 0.2 + 0.5) * halfW;
      float my = (float)(Math.cos(time * 0.03) * 0.1 + 0.5) * halfH;

      GlState.Snapshot state = GlState.push();
      try {
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.orbBgFbo);
         GL11.glViewport(0, 0, halfW, halfH);

         ShaderProgram activeShader = (shaderIndex == 1 && this.orbBg2Shader != null) ? this.orbBg2Shader : this.orbBgShader;
         activeShader.use();
         GL20.glUniform2f(activeShader.getUniformLocation("iResolution"), (float)halfW, (float)halfH);
         GL20.glUniform1f(activeShader.getUniformLocation("iTime"), time);
         GL20.glUniform2f(activeShader.getUniformLocation("iMouse"), mx, my);
         GL20.glUniform3f(activeShader.getUniformLocation("clientColor"), r, g, b);

         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.orbBgVbo);
         GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, FULLSCREEN_VERTICES);

         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_CULL_FACE);

         GL30.glBindVertexArray(this.orbBgVao);
         GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
         GL30.glBindVertexArray(0);

         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.orbBgFbo);
         GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.drawFramebuffer);
         GL30.glBlitFramebuffer(0, 0, halfW, halfH, 0, 0, width, height,
                 GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
         GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
      } finally {
         GlState.pop(state);
      }
   }

   private int[] shaderPreviewFbo = new int[2];
   private int[] shaderPreviewTex = new int[2];
   private boolean[] shaderPreviewReady = new boolean[2];
   private int shaderPreviewW = 0;
   private int shaderPreviewH = 0;

   private void ensureOrbBgRoundedInitialized() {
      if (this.orbBgRoundedInitialized) return;
      this.orbBgRoundedShader = ShaderProgram.fromResources("assets/realclient/shaders/core/orb_bg_rounded.vsh", "assets/realclient/shaders/core/orb_bg_rounded.fsh");
      if (this.previewVao == 0) {
         this.previewVao = GL30.glGenVertexArrays();
         this.previewVbo = GL15.glGenBuffers();
         this.previewIbo = GL15.glGenBuffers();
         GL30.glBindVertexArray(this.previewVao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.previewVbo);
         GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 144L, GL15.GL_DYNAMIC_DRAW);
         GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.previewIbo);
         GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);
         int posAttrib = GL20.glGetAttribLocation(this.orbBgRoundedShader.id(), "Position");
         if (posAttrib != -1) {
            GL20.glEnableVertexAttribArray(posAttrib);
            GL20.glVertexAttribPointer(posAttrib, 3, GL11.GL_FLOAT, false, 36, 0L);
         }
         GL30.glBindVertexArray(0);
      }
      this.orbBgRoundedInitialized = true;
   }

   private void ensureOrbBg2RoundedInitialized() {
      if (this.orbBg2RoundedInitialized) return;
      this.orbBg2RoundedShader = ShaderProgram.fromResources("assets/realclient/shaders/core/orb_bg2_rounded.vsh", "assets/realclient/shaders/core/orb_bg2_rounded.fsh");
      this.orbBg2RoundedInitialized = true;
   }

   public void drawShaderPreview(int shaderIndex, float x, float y, float w, float h, float rounding) {
      this.ensureFrame();
      this.batcher.flush();
      this.ensureOrbBgRoundedInitialized();
      if (shaderIndex == 1) this.ensureOrbBg2RoundedInitialized();

      float time = (float)(System.currentTimeMillis() % 1000000L) / 1000.0F;
      int color = Renderer2D.ColorUtil.getClientColor();
      float cr = ((color >> 16) & 0xFF) / 255.0f;
      float cg = ((color >> 8) & 0xFF) / 255.0f;
      float cb = (color & 0xFF) / 255.0f;
      float mx = (float)(Math.sin(time * 0.05) * 0.2 + 0.5) * w;
      float my = (float)(Math.cos(time * 0.03) * 0.1 + 0.5) * h;

      float[] mat = this.transformStack.current();
      float sx = mat[0] * x + mat[2];
      float sy = mat[4] * y + mat[5];
      float sw = mat[0] * w;
      float sh = mat[4] * h;
      int fbW = this.frameWidth;
      int fbH = this.frameHeight;

      int fboW = Math.max(512, (int)Math.ceil(sw * 4.0f));
      int fboH = Math.max(512, (int)Math.ceil(sh * 4.0f));

      fboW = Math.min(fboW, 4096);
      fboH = Math.min(fboH, 4096);

      int si = shaderIndex;
      if (this.shaderPreviewFbo[si] == 0) {
         this.shaderPreviewFbo[si] = GL30.glGenFramebuffers();
         this.shaderPreviewTex[si] = GL11.glGenTextures();
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.shaderPreviewTex[si]);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 33071);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 33071);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         this.shaderPreviewReady[si] = false;
      }
      if (this.shaderPreviewW != fboW || this.shaderPreviewH != fboH || !this.shaderPreviewReady[si]) {
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.shaderPreviewTex[si]);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, fboW, fboH, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.shaderPreviewFbo[si]);
         GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, 36064, GL11.GL_TEXTURE_2D, this.shaderPreviewTex[si], 0);
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
         this.shaderPreviewW = fboW;
         this.shaderPreviewH = fboH;
         this.shaderPreviewReady[si] = true;
      }

      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.previewVbo);
      GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, FULLSCREEN_VERTICES);

      GlState.Snapshot state = GlState.push();
      try {

         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.shaderPreviewFbo[si]);
         GL11.glViewport(0, 0, fboW, fboH);

         GL11.glEnable(GL11.GL_BLEND);
         GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

         ShaderProgram shader = (shaderIndex == 1) ? this.orbBg2RoundedShader : this.orbBgRoundedShader;
         shader.use();

         GL20.glUniform2f(shader.getUniformLocation("uOffset"), 0.0f, 0.0f);
         GL20.glUniform2f(shader.getUniformLocation("uSize"), (float)fboW, (float)fboH);
         GL20.glUniform2f(shader.getUniformLocation("uViewport"), (float)fboW, (float)fboH);

         GL20.glUniform2f(shader.getUniformLocation("iResolution"), (float)fboW, (float)fboH);
         GL20.glUniform1f(shader.getUniformLocation("iTime"), time);
         GL20.glUniform2f(shader.getUniformLocation("iMouse"), mx / sw * fboW, my / sh * fboH);
         GL20.glUniform3f(shader.getUniformLocation("clientColor"), cr, cg, cb);
         GL20.glUniform1f(shader.getUniformLocation("uRounding"), mat[0] * rounding / sw * fboW);
         GL20.glUniform1f(shader.getUniformLocation("uAlpha"), this.currentAlphaMultiplier());

         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_CULL_FACE);

         GL30.glBindVertexArray(this.previewVao);
         GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
         GL30.glBindVertexArray(0);

         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.shaderPreviewFbo[si]);
         GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.drawFramebuffer);
         GL30.glBlitFramebuffer(
                 0, 0, fboW, fboH,
                 (int)sx, (int)sy, (int)(sx + sw), (int)(sy + sh),
                 GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
      } finally {
         GlState.pop(state);
      }
   }

   private int shaderPreviewMaskColor = 0;
   public void setShaderPreviewMaskColor(int color) {
      this.shaderPreviewMaskColor = color;
   }

   public void drawRainTexture(int texture, float x, float y, float w, float h, float mouseX, float mouseY) {
      this.drawRainTexture(texture, x, y, w, h, mouseX, mouseY, 1.0F);
   }

   public void drawRainTexture(int texture, float x, float y, float w, float h, float mouseX, float mouseY, float intensity) {
      float timeSeconds = (float)(System.currentTimeMillis() % 1000000L) / 1000.0F;
      this.drawRainTexture(texture, x, y, w, h, mouseX, mouseY, intensity, timeSeconds);
   }

   public void drawRainTexture(int texture, float x, float y, float w, float h, float mouseX, float mouseY, float intensity, float timeSeconds) {
      this.ensureFrame();
      this.batcher.flush();
      if (texture <= 0) {
         return;
      }

      this.ensureRainInitialized();
      GlState.Snapshot state = GlState.push();

      try {
         this.rainShader.use();
         this.setRainMatrix("uMatrix", this.transformStack.current());
         this.setRainUniform("uViewport", (float)this.frameWidth, (float)this.frameHeight);
         this.setRainUniform("Size", w, h);
         this.setRainUniform("iTime", Math.max(0.0F, timeSeconds));
         this.setRainUniform("uAlpha", this.currentAlphaMultiplier());
         this.setRainUniform("uRainAmount", clamp01(intensity));
         float localMouseX = clamp01((mouseX - x) / Math.max(w, 1.0F));
         float localMouseY = 1.0F - clamp01((mouseY - y) / Math.max(h, 1.0F));
         this.setRainUniform("uMouse", localMouseX, localMouseY);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
         int samplerLoc = this.rainShader.getUniformLocation("Sampler0");
         if (samplerLoc != -1) {
            GL20.glUniform1i(samplerLoc, 0);
         }

         setShaderVertex(this.rainVertices, 0, x, y, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F);
         setShaderVertex(this.rainVertices, 1, x, y + h, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
         setShaderVertex(this.rainVertices, 2, x + w, y + h, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);
         setShaderVertex(this.rainVertices, 3, x + w, y, 1.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.rainVbo);
         GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, this.rainVertices);
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL30.glBindVertexArray(this.rainVao);
         GL11.glDrawElements(GL11.GL_TRIANGLES, 6, GL11.GL_UNSIGNED_INT, 0L);
         GL30.glBindVertexArray(0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
      } finally {
         GlState.pop(state);
      }
   }

   public void drawLiquidGlassRect(float x, float y, float w, float h, float rounding, float distortionStrength, int color) {
      int modulatedColor = this.modulateColor(color);
      float alpha = ((modulatedColor >>> 24) & 0xFF) / 255.0F;
      Color tint = new Color((modulatedColor >>> 16) & 0xFF, (modulatedColor >>> 8) & 0xFF,
              modulatedColor & 0xFF, 18);
      this.glass(x, y, w, h, Math.max(0.0F, rounding), tint, alpha * 0.9F,
              Math.max(0.0F, distortionStrength), 3.5F, 1.0F, 1.0F,
              Math.max(0.0F, distortionStrength), true);
   }

   private static float computeLiquidGlassRoundness(float rounding, float w, float h) {
      float minSide = Math.max(1.0F, Math.min(Math.abs(w), Math.abs(h)));
      float roundRatio = clamp01(rounding / (minSide * 0.5F));
      return 6.0f + roundRatio * 6.0f;
   }

   private void ensureLiquidGlassInitialized() {
      if (this.liquidGlassInitialized) {
         return;
      }

      this.liquidGlassShader = ShaderProgram.fromResources("assets/realclient/shaders/core/liquidglass.vsh", "assets/realclient/shaders/core/liquidglass.fsh");
      this.liquidGlassVao = GL30.glGenVertexArrays();
      this.liquidGlassVbo = GL15.glGenBuffers();
      this.liquidGlassIbo = GL15.glGenBuffers();
      GL30.glBindVertexArray(this.liquidGlassVao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.liquidGlassVbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 144L, GL15.GL_DYNAMIC_DRAW);
      GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.liquidGlassIbo);
      GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);
      this.setupLiquidGlassAttributes();
      GL30.glBindVertexArray(0);
      this.liquidGlassInitialized = true;
   }

   private void ensureRainInitialized() {
      if (this.rainInitialized) {
         return;
      }

      this.rainShader = ShaderProgram.fromResources("assets/realclient/shaders/core/main_menu_rain.vsh", "assets/realclient/shaders/core/main_menu_rain.fsh");
      this.rainVao = GL30.glGenVertexArrays();
      this.rainVbo = GL15.glGenBuffers();
      this.rainIbo = GL15.glGenBuffers();
      GL30.glBindVertexArray(this.rainVao);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.rainVbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, 144L, GL15.GL_DYNAMIC_DRAW);
      GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.rainIbo);
      GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1, 2, 0, 2, 3}, GL15.GL_STATIC_DRAW);
      this.setupRainAttributes();
      GL30.glBindVertexArray(0);
      this.rainInitialized = true;
   }

   public void warmupMenuShaders() {
      GlState.Snapshot state = GlState.push();
      try {
         ensureRainInitialized();
      } catch (Throwable error) {
         deleteProgram(this.rainShader);
         this.rainShader = null;
         deleteVertexResources(this.rainVao, this.rainVbo, this.rainIbo);
         this.rainVao = this.rainVbo = this.rainIbo = 0;
         this.rainInitialized = false;
         System.err.println("[Renderer2D] Main-menu shader warmup failed: " + error.getMessage());
      } finally {

         GlState.pop(state);
      }
   }

   private void setupLiquidGlassAttributes() {
      int posLoc = GL20.glGetAttribLocation(this.liquidGlassShader.id(), "Position");
      if (posLoc != -1) {
         GL20.glEnableVertexAttribArray(posLoc);
         GL20.glVertexAttribPointer(posLoc, 3, GL11.GL_FLOAT, false, 36, 0L);
      }

      int uvLoc = GL20.glGetAttribLocation(this.liquidGlassShader.id(), "UV0");
      if (uvLoc != -1) {
         GL20.glEnableVertexAttribArray(uvLoc);
         GL20.glVertexAttribPointer(uvLoc, 2, GL11.GL_FLOAT, false, 36, 12L);
      }

      int colorLoc = GL20.glGetAttribLocation(this.liquidGlassShader.id(), "Color");
      if (colorLoc != -1) {
         GL20.glEnableVertexAttribArray(colorLoc);
         GL20.glVertexAttribPointer(colorLoc, 4, GL11.GL_FLOAT, false, 36, 20L);
      }
   }

   private void setupRainAttributes() {
      int posLoc = GL20.glGetAttribLocation(this.rainShader.id(), "Position");
      if (posLoc != -1) {
         GL20.glEnableVertexAttribArray(posLoc);
         GL20.glVertexAttribPointer(posLoc, 3, GL11.GL_FLOAT, false, 36, 0L);
      }

      int uvLoc = GL20.glGetAttribLocation(this.rainShader.id(), "UV0");
      if (uvLoc != -1) {
         GL20.glEnableVertexAttribArray(uvLoc);
         GL20.glVertexAttribPointer(uvLoc, 2, GL11.GL_FLOAT, false, 36, 12L);
      }

      int colorLoc = GL20.glGetAttribLocation(this.rainShader.id(), "Color");
      if (colorLoc != -1) {
         GL20.glEnableVertexAttribArray(colorLoc);
         GL20.glVertexAttribPointer(colorLoc, 4, GL11.GL_FLOAT, false, 36, 20L);
      }
   }

   private void setLiquidGlassMatrix(String name, float[] mat) {
      int loc = this.liquidGlassShader.getUniformLocation(name);
      if (loc != -1) {
         GL20.glUniformMatrix3fv(loc, false, mat);
      }
   }

   private void setRainMatrix(String name, float[] mat) {
      int loc = this.rainShader.getUniformLocation(name);
      if (loc != -1) {
         GL20.glUniformMatrix3fv(loc, false, mat);
      }
   }

   private void setLiquidGlassUniform(String name, float... values) {
      int loc = this.liquidGlassShader.getUniformLocation(name);
      if (loc == -1) {
         return;
      }

      if (values.length == 1) {
         GL20.glUniform1f(loc, values[0]);
      } else if (values.length == 2) {
         GL20.glUniform2f(loc, values[0], values[1]);
      } else if (values.length == 3) {
         GL20.glUniform3f(loc, values[0], values[1], values[2]);
      } else if (values.length == 4) {
         GL20.glUniform4f(loc, values[0], values[1], values[2], values[3]);
      }
   }

   private void setRainUniform(String name, float... values) {
      int loc = this.rainShader.getUniformLocation(name);
      if (loc == -1) {
         return;
      }

      if (values.length == 1) {
         GL20.glUniform1f(loc, values[0]);
      } else if (values.length == 2) {
         GL20.glUniform2f(loc, values[0], values[1]);
      } else if (values.length == 3) {
         GL20.glUniform3f(loc, values[0], values[1], values[2]);
      } else if (values.length == 4) {
         GL20.glUniform4f(loc, values[0], values[1], values[2], values[3]);
      }
   }

   public void drawGradient(float x, float y, float w, float h, int c00, int c10, int c11, int c01) {
      this.gradient(x, y, w, h, c00, c10, c11, c01);
   }

   public void drawBlur(float x, float y, float w, float h, float radius, float[] radii, int color) {
      this.drawBlur(x, y, w, h, radius, radii, color,
              Math.max(0.0F, Math.min(4.0F, radius / 25.0F)));
   }

   public void drawBlur(float x, float y, float w, float h, float radius, float[] radii, int color, float blurStrength) {
      this.ensureFrame();
      this.batcher.flush();
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      boolean hasRotation = Math.abs(m[1]) > 1.0E-6F || Math.abs(m[3]) > 1.0E-6F;

      this.beginPipelineClip();
      try {
         float[] gl = hasRotation ? this.blurMatrixScratch : m;
         if (hasRotation) {
            gl[0] = m[0]; gl[1] = m[1]; gl[2] = m[2];
            gl[3] = m[3]; gl[4] = m[4]; gl[5] = m[5];
         }
         float shapeRadius = 0.0F;
         if (radii != null) {
            for (float corner : radii) shapeRadius = Math.max(shapeRadius, Math.abs(corner));
         }
         LunaBackdropRenderer.drawBlur(
                 x, y, w, h, shapeRadius,
                 ((modulatedColor >>> 24) & 0xFF) / 255.0F,
                 blurStrength, gl, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void beginBlurLayer() {
      this.ensureFrame();
      this.batcher.flush();
      // Luna backdrop blur snapshots the main framebuffer itself and caches it
      // once per frame. The old layer snapshot path used a queued GPU copy and
      // corrupted Compact ClickGUI on its first blur draw.
   }

   public void endBlurLayer() {
      this.batcher.flush();
   }

   public void blur(float x, float y, float w, float h, float radius, float rounding, float alpha) {
      int color = java.awt.Color.TRANSLUCENT;
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] r = this.blurRadiiInput;
      r[0] = rounding; r[1] = rounding; r[2] = rounding; r[3] = rounding;
      this.drawBlur(x, y, w, h, radius, r, c);
   }

   public void blur(float x, float y, float w, float h, float radius, float rounding,
                    float alpha, float blurStrength) {
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] r = this.blurRadiiInput;
      r[0] = rounding; r[1] = rounding; r[2] = rounding; r[3] = rounding;
      this.drawBlur(x, y, w, h, radius, r, c, blurStrength);
   }

   public void blur(float x, float y, float w, float h, float radius, float rounding) {
      this.blur(x, y, w, h, radius, rounding, 1.0f);
   }

   public void blur(float x, float y, float w, float h, float radius, float roundTL, float roundTR, float roundBR, float roundBL, float alpha) {
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] r = this.blurRadiiInput;
      r[0] = roundTL; r[1] = roundTR; r[2] = roundBR; r[3] = roundBL;
      this.drawBlur(x, y, w, h, radius, r, c);
   }

   public void blur(float x, float y, float w, float h, float radius, BorderRadius borderRadius, float alpha) {
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] r = this.blurRadiiInput;
      r[0] = borderRadius.topLeftRadius(); r[1] = borderRadius.topRightRadius();
      r[2] = borderRadius.bottomRightRadius(); r[3] = borderRadius.bottomLeftRadius();
      this.drawBlur(x, y, w, h, radius, r, c);
   }

   public void blur(float x, float y, float w, float h, float radius, BorderRadius borderRadius) {
      this.blur(x, y, w, h, radius, borderRadius, 1.0f);
   }

   public void blur(float x, float y, float w, float h, float radius, float squirt, BorderRadius borderRadius, float alpha) {
      this.blurSquircle(x, y, w, h, radius, squirt, borderRadius, alpha);
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float squirt, BorderRadius borderRadius, float alpha) {
      this.blurSquircle(x, y, w, h, blurRadius, squirt, borderRadius, alpha,
              Math.max(0.0F, Math.min(4.0F, blurRadius / 25.0F)));
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float squirt,
                            BorderRadius borderRadius, float alpha, float blurStrength) {
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] radii = this.blurRadiiInput;
      radii[0] = borderRadius.topLeftRadius();
      radii[1] = borderRadius.bottomLeftRadius();
      radii[2] = borderRadius.topRightRadius();
      radii[3] = borderRadius.bottomRightRadius();
      this.drawBlurSquircle(x, y, w, h, blurRadius, radii, c, squirt, blurStrength);
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float squirt, BorderRadius borderRadius) {
      this.blurSquircle(x, y, w, h, blurRadius, squirt, borderRadius, 1.0f);
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float rounding, float squirt, float alpha) {
      this.blurSquircle(x, y, w, h, blurRadius, squirt, BorderRadius.all(rounding), alpha);
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float rounding, float squirt) {
      this.blurSquircle(x, y, w, h, blurRadius, rounding, squirt, 1.0f);
   }

   public void blurSquircle(float x, float y, float w, float h, float blurRadius, float roundTL, float roundTR, float roundBR, float roundBL, float squirt, float alpha) {
      int c = ((int)(alpha * 255) & 0xFF) << 24;
      float[] radii = this.blurRadiiInput;
      radii[0] = roundTL;
      radii[1] = roundBL;
      radii[2] = roundTR;
      radii[3] = roundBR;
      this.drawBlurSquircle(x, y, w, h, blurRadius, radii, c, squirt);
   }

   private final float[] blurRadiiScratch = new float[4];
   private final float[] blurMatrixScratch = new float[9];
   private final float[] blurRadiiInput = new float[4];

   private void drawBlurSquircle(float x, float y, float w, float h, float blurRadius, float[] radii, int color, float squirt) {
      this.drawBlurSquircle(x, y, w, h, blurRadius, radii, color, squirt,
              Math.max(0.0F, Math.min(4.0F, blurRadius / 25.0F)));
   }

   private void drawBlurSquircle(float x, float y, float w, float h, float blurRadius, float[] radii, int color, float squirt, float blurStrength) {
      this.ensureFrame();
      this.batcher.flush();
      int modulatedColor = this.modulateColor(color);
      float[] m = this.transformStack.current();
      this.beginPipelineClip();
      try {
         float shapeRadius = 0.0F;
         for (float corner : radii) shapeRadius = Math.max(shapeRadius, Math.abs(corner));
         LunaBackdropRenderer.drawBlur(x, y, w, h, shapeRadius,
                 ((modulatedColor >>> 24) & 0xFF) / 255.0F,
                 blurStrength, m, this.frameWidth, this.frameHeight);
      } finally {
         this.endPipelineClip();
      }
   }

   public void drawRgbaTextureWithUVRoundedTint(int texture, float x, float y, float w, float h, float u0, float v0,
                                                float u1, float v1, float rounding, int tintRgba) {
      this.ensureFrame();
      if (texture > 0) {
         this.backend.drawRgbaTexturedQuadRounded(texture, x, y, w, h, u0, v0, u1, v1, rounding,
                 this.modulateColor(tintRgba), this.transformStack.current(), false);
      }
   }

   public void drawCircle(float cx, float cy, float radius, int rgbaPremul) {
      this.circle(cx, cy, radius, 0.0F, 1.0F, rgbaPremul);
   }

   public void drawRectOutline(float x, float y, float w, float h, float thickness, int rgbaPremul) {
      this.rectOutline(x, y, w, h, rgbaPremul, thickness);
   }

   public void text(FontObject fo, String text, float x, float y, float size, int rgbaPremul) {
      text = realclient.utils.lang.Lang.tr(text);
      this.text(fo, x, y, size, text, rgbaPremul);
   }

   public float measureTextHeight(FontObject fo, String text, float size) {
      return this.measureText(fo, text, size).height;
   }

   public void verticalGradient(
           float x, float y, float w, float h, float roundTopLeft, float roundTopRight, float roundBottomRight,
           float roundBottomLeft, int topColor, int bottomColor) {
      this.gradient(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, topColor, topColor,
              bottomColor, bottomColor);
   }

   public void circle(float cx, float cy, float radius, float startDeg, float pct, int rgbaPremul) {
      this.ensureFrame();
      this.batcher.enqueueCircle(cx, cy, radius, startDeg, pct, this.modulateColor(rgbaPremul),
              this.transformStack.current());
   }

   public void ring(float cx, float cy, float radius, float thickness, float startDeg, float pct, int fillColor, int bgColor, int innerColor) {
      this.circle(cx, cy, radius, 0.0F, 1.0F, bgColor);
      if (pct > 0.005F) {
         this.circle(cx, cy, radius, startDeg, pct, fillColor);
      }
      this.circle(cx, cy, radius - thickness, 0.0F, 1.0F, innerColor);
   }

   public void circleOutline(float cx, float cy, float radius, float startDeg, float pct, int rgbaPremul, float thickness) {
      this.ensureFrame();
      this.batcher.enqueueCircleOutline(cx, cy, radius, startDeg, pct, this.modulateColor(rgbaPremul), thickness,
              this.transformStack.current());
   }

   public void shadow(float x, float y, float w, float h, float rounding, float blurStrength, float spread,
                      int rgbaPremul) {
      this.shadow(x, y, w, h, rounding, rounding, rounding, rounding, blurStrength, spread, rgbaPremul);
   }

   public void shadowFill(float x, float y, float w, float h, float rounding, float blurStrength, float spread,
                          int rgbaPremul) {
      this.shadowFill(x, y, w, h, rounding, rounding, rounding, rounding,
              blurStrength, spread, rgbaPremul);
   }

   public void shadowFill(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           float blurStrength,
           float spread,
           int rgbaPremul) {
      if (w <= 0.0F || h <= 0.0F) return;
      this.shadow(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft,
              blurStrength, spread, rgbaPremul);
      this.rect(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, rgbaPremul);
   }

   public void shadow(
           float x,
           float y,
           float w,
           float h,
           float roundTopLeft,
           float roundTopRight,
           float roundBottomRight,
           float roundBottomLeft,
           float blurStrength,
           float spread,
           int rgbaPremul) {
      this.ensureFrame();
      if (suppressShadows) return;
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         float safeBlur = Math.max(0.0F, blurStrength);
         float safeSpread = Math.max(0.0F, spread);
         if (!(safeBlur <= 0.0F) || !(safeSpread <= 0.0F)) {
            // Keep draw order: the batched geometry drawn before this shadow must reach
            // the screen first. The old full-frame source snapshot here was consumed by
            // blur pipelines that are no longer used, so it was a full-screen GPU copy
            // (and a large GL state save/restore) for nothing.
            this.batcher.flush();
            float[] radii = scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
            normalizeCornerRadii(w, h, radii);
            this.backend
                    .drawDropShadowRect(
                            x, y, w, h, radii[0], radii[1], radii[2], radii[3], safeBlur, safeSpread,
                            this.modulateColor(rgbaPremul), this.transformStack.current());
         }
      }
   }

   public void steppedRect(float rightX, float topY, float[] widths, float[] heights,
                           int rowCount, float rounding, int color) {
      this.ensureFrame();
      if (rowCount <= 0) return;
      rowCount = Math.min(rowCount, 16);

      float maxW = 0, secondMaxW = 0;
      float totalH = 0;
      for (int i = 0; i < rowCount; i++) {
         float w = widths[i];
         if (w >= maxW) { secondMaxW = maxW; maxW = w; }
         else if (w > secondMaxW) { secondMaxW = w; }
         totalH += heights[i];
      }
      float targetW = rowCount <= 1 ? maxW : Math.max(secondMaxW, maxW * 0.65f);
      if (targetW < 0.5f || totalH < 0.5f) return;

      float x = rightX - targetW;
      int c = this.modulateColor(color);
      float[] transform = this.transformStack.current();

      this.batcher.enqueueRect(x, topY, targetW, totalH, rounding, rounding, rounding, rounding, c, transform);
   }

   public static void setupRender(boolean bloom) {
      if (bloom) {
         GlStateManager._enableBlend();
         GL11.glBlendFunc(770, 771);
         GlStateManager._disableCull();
         GlStateManager._blendFuncSeparate(770, 771, 1, 0);
         GlStateManager._colorMask(true, true, true, true);
      } else {
         GlStateManager._colorMask(true, true, true, true);
         GlStateManager._enableBlend();
      }
   }

   public static void endRender(boolean bloom) {
      if (bloom) {
         GlStateManager._colorMask(true, true, true, true);
         GlStateManager._blendFuncSeparate(770, 771, 1, 0);
         GlStateManager._enableCull();
         GlStateManager._disableBlend();
      } else {
         GlStateManager._colorMask(true, true, true, true);
         GlStateManager._enableBlend();
      }
   }

   public static void endBuilding(BufferBuilder bb) {
   }

   private static int clampToViewportFloor(float value, int viewportMax) {
      int floored = (int) Math.floor(value);
      if (floored < 0) {
         return 0;
      } else {
         return floored > viewportMax ? viewportMax : floored;
      }
   }

   private static int clampToViewportCeil(float value, int viewportMax) {
      int ceiled = (int) Math.ceil(value);
      if (ceiled < 0) {
         return 0;
      } else {
         return ceiled > viewportMax ? viewportMax : ceiled;
      }
   }

   private static Renderer2D.Bounds computeTransformedBounds(float[] matrix, float x, float y, float w, float h) {
      float x1 = x + w;
      float y1 = y + h;
      float wx0y0x = transformX(matrix, x, y);
      float wx0y0y = transformY(matrix, x, y);
      float wx1y0x = transformX(matrix, x1, y);
      float wx1y0y = transformY(matrix, x1, y);
      float wx1y1x = transformX(matrix, x1, y1);
      float wx1y1y = transformY(matrix, x1, y1);
      float wx0y1x = transformX(matrix, x, y1);
      float wx0y1y = transformY(matrix, x, y1);
      float minX = Math.min(Math.min(wx0y0x, wx1y0x), Math.min(wx1y1x, wx0y1x));
      float maxX = Math.max(Math.max(wx0y0x, wx1y0x), Math.max(wx1y1x, wx0y1x));
      float minY = Math.min(Math.min(wx0y0y, wx1y0y), Math.min(wx1y1y, wx0y1y));
      float maxY = Math.max(Math.max(wx0y0y, wx1y0y), Math.max(wx1y1y, wx0y1y));
      return new Renderer2D.Bounds(minX, minY, maxX, maxY);
   }

   private static float transformX(float[] matrix, float px, float py) {
      return matrix != null && matrix.length >= 6 ? matrix[0] * px + matrix[1] * py + matrix[2] : px;
   }

   private static float transformY(float[] matrix, float px, float py) {
      return matrix != null && matrix.length >= 6 ? matrix[3] * px + matrix[4] * py + matrix[5] : py;
   }

   public void setTransform(float[] m3) {
      this.ensureFrame();
      this.transformStack.clear();
      this.transformStack.replaceTop(m3);
   }

   public void pushRotation(float degrees) {
      this.ensureFrame();
      this.transformStack.pushRotation(degrees);
   }

   public void pushRotationAround(float degrees, float originX, float originY) {
      this.ensureFrame();
      this.transformStack.pushRotation(degrees, originX, originY);
   }

   public void popRotation() {
      this.ensureFrame();
      this.transformStack.pop();
   }

   public void pushTranslation(float tx, float ty) {
      this.ensureFrame();
      this.transformStack.pushTranslation(tx, ty);
   }

   public void popTransform() {
      this.ensureFrame();
      this.transformStack.pop();
   }

   public void pushScale(float scale) {
      this.pushScale(scale, scale);
   }

   public void pushScale(float sx, float sy) {
      this.ensureFrame();
      this.transformStack.pushScale(sx, sy, 0.0F, 0.0F);
   }

   public void pushScaleCentered(float scale) {
      this.pushScaleCentered(scale, scale);
   }

   public void pushScaleCentered(float sx, float sy) {
      this.ensureFrame();
      if (this.frameWidth > 0 && this.frameHeight > 0) {
         this.transformStack.pushScale(sx, sy, this.frameWidth * 0.5F, this.frameHeight * 0.5F);
      } else {
         throw new IllegalStateException(
                 "Cannot compute frame center before begin(width, height) is called with positive dimensions");
      }
   }

   public void pushScale(float scale, float originX, float originY) {
      this.pushScale(scale, scale, originX, originY);
   }

   public void pushScale(float sx, float sy, float originX, float originY) {
      this.ensureFrame();
      this.transformStack.pushScale(sx, sy, originX, originY);
   }

   public void popScale() {
      this.ensureFrame();
      this.transformStack.pop();
   }

   public void pushAlpha(float alpha) {
      this.ensureFrame();
      float parent = this.currentAlphaMultiplier();
      float clamped = clamp01(alpha);
      float combined = parent * clamped;
      this.alphaStack.push(combined);
      this.cachedAlpha = combined;
   }

   public void popAlpha() {
      this.ensureFrame();
      if (this.alphaStack.size() > 1) {
         this.alphaStack.popOr(1.0F);
      }

      this.cachedAlpha = this.alphaStack.peekOr(1.0F);
   }

   public void pushFontWeight(float weight) {
      this.ensureFrame();
      this.fontWeightStack.push(this.fontWeight);
      this.fontWeight = weight;
   }

   public void popFontWeight() {
      this.ensureFrame();
      if (!this.fontWeightStack.isEmpty()) {
         this.fontWeight = this.fontWeightStack.popOr(0.0F);
      } else {
         this.fontWeight = 0.0f;
      }
   }

   public float currentFontWeight() {
      return this.fontWeight;
   }

   public void registerTextRenderer(String fontId, TextRenderer tr) {
      if (tr != null) {
         this.idToTextRenderer.put(fontId, tr);
      }
   }

   public void registerTextRenderer(FontObject fo, TextRenderer tr) {
      if (tr != null) {
         this.idToTextRenderer.put(fo.id, tr);
      }
   }

   private boolean drawInlineFontText(FontObject defaultFont, float x, float y, float size,
                                      String text, int rgbaPremul, String alignKey,
                                      float letterSpacing) {
      if (!FontFormat.contains(text)) return false;
      RichFontLayout layout = this.buildRichFontLayout(defaultFont, text, size, letterSpacing);
      float baselineY = y;
      int color = this.modulateColor(rgbaPremul);
      String align = alignKey == null ? "l" : alignKey.toLowerCase(Locale.ROOT);

      for (RichFontLine line : layout.lines) {
         float penX = x;
         if ("c".equals(align)) penX -= line.width * 0.5f;
         else if ("r".equals(align)) penX -= line.width;

         boolean hasPreviousText = false;
         for (RichFontRun run : line.runs) {
            if (hasPreviousText) penX += letterSpacing;
            TextRenderer renderer = this.idToTextRenderer.get(run.font.id);
            if (renderer != null) {
               renderer.drawText(penX, baselineY, size / 2.0f, run.text, color, "l",
                     this.transformStack.current(), letterSpacing, this.fontWeight);
            }
            penX += run.width;
            hasPreviousText = true;
         }
         baselineY += line.height;
      }
      return true;
   }

   private boolean drawInlineFontGradient(FontObject defaultFont, float x, float y, float size,
                                          String text, int[] gradientColors, boolean animated,
                                          float speed, String alignKey, float letterSpacing) {
      if (!FontFormat.contains(text)) return false;
      RichFontLayout layout = this.buildRichFontLayout(defaultFont, text, size, letterSpacing);
      int[] colors = gradientColors;
      if (colors == null || colors.length == 0) colors = new int[]{-1};
      int[] modulated = new int[colors.length];
      for (int i = 0; i < colors.length; i++) modulated[i] = this.modulateColor(colors[i]);

      float baselineY = y;
      String align = alignKey == null ? "l" : alignKey.toLowerCase(Locale.ROOT);
      for (RichFontLine line : layout.lines) {
         float penX = x;
         if ("c".equals(align)) penX -= line.width * 0.5f;
         else if ("r".equals(align)) penX -= line.width;

         boolean hasPreviousText = false;
         float consumed = 0.0f;
         for (RichFontRun run : line.runs) {
            if (hasPreviousText) {
               penX += letterSpacing;
               consumed += letterSpacing;
            }
            TextRenderer renderer = this.idToTextRenderer.get(run.font.id);
            if (renderer != null) {
               int[] runColors = animated
                     ? modulated
                     : sliceGradient(modulated,
                           line.width <= 0.0f ? 0.0f : consumed / line.width,
                           line.width <= 0.0f ? 1.0f : (consumed + run.width) / line.width);
               renderer.drawText(penX, baselineY, size / 2.0f, run.text, runColors,
                     animated, speed, "l", this.transformStack.current(), letterSpacing, this.fontWeight);
            }
            penX += run.width;
            consumed += run.width;
            hasPreviousText = true;
         }
         baselineY += line.height;
      }
      return true;
   }

   private static int[] sliceGradient(int[] colors, float from, float to) {
      if (colors == null || colors.length <= 1) return colors;
      float start = clamp01(Math.min(from, to));
      float end = clamp01(Math.max(from, to));
      int samples = Math.max(2, (int) Math.ceil((end - start) * (colors.length - 1) * 4.0f) + 1);
      int[] sliced = new int[samples];
      for (int i = 0; i < samples; i++) {
         float t = samples == 1 ? start : start + (end - start) * i / (samples - 1.0f);
         sliced[i] = sampleGradient(colors, t);
      }
      return sliced;
   }

   private RichFontLayout buildRichFontLayout(FontObject defaultFont, String text, float size,
                                              float letterSpacing) {
      String content = text == null ? "" : text;
      java.util.ArrayList<RichFontLine> lines = new java.util.ArrayList<>();
      FontObject currentFont = defaultFont;
      float maxWidth = 0.0f;
      float totalHeight = 0.0f;
      boolean anyVisibleText = false;

      int lineStart = 0;
      while (lineStart <= content.length()) {
         int newline = content.indexOf('\n', lineStart);
         int lineEnd = newline >= 0 ? newline : content.length();
         String rawLine = content.substring(lineStart, lineEnd);
         java.util.ArrayList<RichFontRun> runs = new java.util.ArrayList<>();
         Matcher fontMatcher = FontFormat.PATTERN.matcher(rawLine);
         String activeColorMarker = "";
         int cursor = 0;
         float lineWidth = 0.0f;
         float lineHeight = this.fontLineHeight(currentFont, size);
         boolean hasPreviousText = false;

         while (fontMatcher.find()) {
            String segment = rawLine.substring(cursor, fontMatcher.start());
            RichFontRun run = this.createRichFontRun(
                  currentFont, activeColorMarker, segment, size, letterSpacing);
            if (run != null) {
               if (hasPreviousText) lineWidth += letterSpacing;
               runs.add(run);
               lineWidth += run.width;
               lineHeight = Math.max(lineHeight, run.height);
               hasPreviousText = true;
               anyVisibleText = true;
            }
            activeColorMarker = activeColorAfter(segment, activeColorMarker);
            FontObject requestedFont = FontRegistry.find(fontMatcher.group(1));
            if (requestedFont != null && this.idToTextRenderer.containsKey(requestedFont.id)) {
               currentFont = requestedFont;
               lineHeight = Math.max(lineHeight, this.fontLineHeight(currentFont, size));
            }
            cursor = fontMatcher.end();
         }

         String tail = rawLine.substring(cursor);
         RichFontRun tailRun = this.createRichFontRun(
               currentFont, activeColorMarker, tail, size, letterSpacing);
         if (tailRun != null) {
            if (hasPreviousText) lineWidth += letterSpacing;
            runs.add(tailRun);
            lineWidth += tailRun.width;
            lineHeight = Math.max(lineHeight, tailRun.height);
            anyVisibleText = true;
         }

         lines.add(new RichFontLine(runs, lineWidth, lineHeight));
         maxWidth = Math.max(maxWidth, lineWidth);
         totalHeight += lineHeight;
         if (newline < 0) break;
         lineStart = newline + 1;
      }

      if (!anyVisibleText && content.indexOf('\n') < 0) totalHeight = 0.0f;
      return new RichFontLayout(lines, maxWidth, totalHeight);
   }

   private RichFontRun createRichFontRun(FontObject font, String activeColorMarker, String segment,
                                         float size, float letterSpacing) {
      if (segment == null || segment.isEmpty()) return null;
      String visible = ColorFormat.strip(segment);
      if (visible == null || visible.isEmpty()) return null;
      TextRenderer renderer = this.idToTextRenderer.get(font.id);
      if (renderer == null) return null;
      String renderText = activeColorMarker.isEmpty() ? segment : activeColorMarker + segment;
      TextRenderer.TextMetrics metrics = renderer.measureText(renderText, size / 2.0f, letterSpacing);
      return new RichFontRun(font, renderText, metrics.width, metrics.height);
   }

   private float fontLineHeight(FontObject font, float size) {
      TextRenderer renderer = font == null ? null : this.idToTextRenderer.get(font.id);
      if (renderer == null) return 0.0f;
      return renderer.measureText("Ag", size / 2.0f).height;
   }

   private static String activeColorAfter(String text, String currentMarker) {
      if (text == null || text.indexOf("${") < 0) return currentMarker;
      Matcher matcher = ColorFormat.PATTERN.matcher(text);
      String result = currentMarker;
      while (matcher.find()) result = matcher.group(1) == null ? "" : matcher.group();
      return result;
   }

   private static final class RichFontRun {
      private final FontObject font;
      private final String text;
      private final float width;
      private final float height;

      private RichFontRun(FontObject font, String text, float width, float height) {
         this.font = font;
         this.text = text;
         this.width = width;
         this.height = height;
      }
   }

   private static final class RichFontLine {
      private final java.util.List<RichFontRun> runs;
      private final float width;
      private final float height;

      private RichFontLine(java.util.List<RichFontRun> runs, float width, float height) {
         this.runs = runs;
         this.width = width;
         this.height = height;
      }
   }

   private static final class RichFontLayout {
      private final java.util.List<RichFontLine> lines;
      private final float width;
      private final float height;

      private RichFontLayout(java.util.List<RichFontLine> lines, float width, float height) {
         this.lines = lines;
         this.width = width;
         this.height = height;
      }
   }

   public TransformStack getTransformStack() {
      return this.transformStack;
   }

   public void text(FontObject fo, float x, float y, float size, String s, int rgbaPremul) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (!(size <= 0.0F)) {
         if (this.drawInlineFontText(fo, x, y, size, s, rgbaPremul, "l", 0.0f)) return;
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr != null) {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(rgbaPremul), "l", this.transformStack.current(), 0f, this.fontWeight);
         }
      }
   }

   public float animatedString(FontObject fo, Object animationKey, float x, float y, float size,
                               String s, int rgbaPremul, float layerX, float layerY,
                               float layerWidth, float layerHeight, float maximumBlur) {
      return this.animatedString(fo, animationKey, x, y, size, s, rgbaPremul,
            layerX, layerY, layerWidth, layerHeight, maximumBlur, "l");
   }

   public float animatedString(FontObject fo, Object animationKey, float x, float y, float size,
                               String s, int rgbaPremul, float layerX, float layerY,
                               float layerWidth, float layerHeight, float maximumBlur,
                               String alignKey) {
      this.ensureFrame();
      if (fo == null) throw new IllegalArgumentException("FontObject must not be null");
      if (size <= 0.0f || layerWidth <= 0.0f || layerHeight <= 0.0f) return 0.0f;
      return AnimatedString.draw(this, fo, animationKey, s, x, y, size, rgbaPremul,
            layerX, layerY, layerWidth, layerHeight, maximumBlur, alignKey);
   }

   public float animatedString(FontObject fo, Object animationKey, float x, float y, float size,
                               String s, int rgbaPremul) {
      String value = s == null ? "" : s;
      float blur = 8.0f;
      float width = Math.max(1.0f, this.measureText(fo, value, size).width);
      float height = Math.max(size, this.measureText(fo, "Ag", size).height);
      return this.animatedString(fo, animationKey, x, y, size, value, rgbaPremul,
            x - blur, y - height - blur, width + blur * 2.0f,
            height + blur * 2.0f, blur);
   }

   public float text(FontObject fo, float x, float y, float size, String s, int rgbaPremul, boolean animationSymbols) {
      s = realclient.utils.lang.Lang.tr(s);
      if (!animationSymbols || FontFormat.contains(s)) {
         this.text(fo, x, y, size, s, rgbaPremul);
         return this.measureText(fo, s == null ? "" : s, size).width;
      }
      String key = "anim|" + fo.id + "|" + size + "|" + Math.round(x) + "|" + Math.round(y);
      return realclient.utils.render.text.AnimatedText.draw(this, fo, key, s, x, y, size, rgbaPremul,
            realclient.utils.render.text.AnimatedText.ALIGN_LEFT);
   }

   public float textCenter(FontObject fo, float x, float y, float size, String s, int rgbaPremul, boolean animationSymbols) {
      if (!animationSymbols || FontFormat.contains(s)) {
         this.textCenter(fo, x, y, size, s, rgbaPremul);
         return this.measureText(fo, s == null ? "" : s, size).width;
      }
      String key = "animC|" + fo.id + "|" + size + "|" + Math.round(x) + "|" + Math.round(y);
      return realclient.utils.render.text.AnimatedText.draw(this, fo, key, s, x, y, size, rgbaPremul,
            realclient.utils.render.text.AnimatedText.ALIGN_CENTER);
   }

   public float textRight(FontObject fo, float x, float y, float size, String s, int rgbaPremul, boolean animationSymbols) {
      if (!animationSymbols || FontFormat.contains(s)) {
         this.textRight(fo, x, y, size, s, rgbaPremul);
         return this.measureText(fo, s == null ? "" : s, size).width;
      }
      String key = "animR|" + fo.id + "|" + size + "|" + Math.round(x) + "|" + Math.round(y);
      return realclient.utils.render.text.AnimatedText.draw(this, fo, key, s, x, y, size, rgbaPremul,
            realclient.utils.render.text.AnimatedText.ALIGN_RIGHT);
   }

   public void textBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float blurRadius) {
      this.textBlur(fo, x, y, size, s, rgbaPremul, "l", 0.0F, blurRadius);
   }

   public void textBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float letterSpacing, float blurRadius) {
      this.textBlur(fo, x, y, size, s, rgbaPremul, "l", letterSpacing, blurRadius);
   }

   public void textBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul, String alignKey, float blurRadius) {
      this.textBlur(fo, x, y, size, s, rgbaPremul, alignKey, 0.0F, blurRadius);
   }

   public void textCenterBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float blurRadius) {
      this.textBlur(fo, x, y, size, s, rgbaPremul, "c", 0.0F, blurRadius);
   }

   public void textRightBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float blurRadius) {
      this.textBlur(fo, x, y, size, s, rgbaPremul, "r", 0.0F, blurRadius);
   }

   public void textBlur(FontObject fo, float x, float y, float size, String s, int rgbaPremul,
                        String alignKey, float letterSpacing, float blurRadius) {
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      }
      if (size <= 0.0F || s == null || s.isEmpty() || blurRadius <= 0.0F) {

         if (size > 0.0F && s != null && !s.isEmpty()) {
            this.text(fo, x, y, size, s, rgbaPremul, alignKey, letterSpacing);
         }
         return;
      }
      TextRenderer tr = this.idToTextRenderer.get(fo.id);
      if (tr == null) return;

      this.batcher.flush();
      if (this.textBlurPipeline == null) {
         this.textBlurPipeline = new TextBlurPipeline();
      }

      final int color = this.modulateColor(rgbaPremul);
      final int atlas = tr.fontAtlasTextureId();
      final float pxRange = tr.fontPxRange();
      final float atlasW = tr.fontAtlasWidth();
      final float atlasH = tr.fontAtlasHeight();
      final float[] m = this.transformStack.current();
      final float fw = this.frameWidth;
      final float fh = this.frameHeight;
      final float[] gl = this.toGlMatrix(m);

      if (this.textBlurPipeline.beginBatch(atlas, gl, fw, fh)) {
         try {
            tr.forEachGlyphQuad(x, y, size / 2.0F, s, alignKey, letterSpacing, (gx, gy, gw, gh, u0, v0, u1, v1) ->
                  this.textBlurPipeline.drawGlyph(atlas, pxRange, atlasW, atlasH, gx, gy, gw, gh, u0, v0, u1, v1,
                        blurRadius, color, gl, fw, fh));
         } finally {
            this.textBlurPipeline.endBatch();
         }
      }
   }

   public void textBlur(FontObject fo, float x, float y, float size, String s, int[] gradientColors,
                        float letterSpacing, float blurRadius) {
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      }
      if (gradientColors == null || gradientColors.length < 2) {
         int c = (gradientColors != null && gradientColors.length == 1) ? gradientColors[0] : 0xFFFFFFFF;
         this.textBlur(fo, x, y, size, s, c, "l", letterSpacing, blurRadius);
         return;
      }
      if (size <= 0.0F || s == null || s.isEmpty() || blurRadius <= 0.0F) {
         if (size > 0.0F && s != null && !s.isEmpty()) {
            this.text(fo, x, y, size, s, gradientColors, false, 3.0F, "l", letterSpacing);
         }
         return;
      }
      TextRenderer tr = this.idToTextRenderer.get(fo.id);
      if (tr == null) return;

      this.batcher.flush();
      if (this.textBlurPipeline == null) {
         this.textBlurPipeline = new TextBlurPipeline();
      }

      final int atlas = tr.fontAtlasTextureId();
      final float pxRange = tr.fontPxRange();
      final float atlasW = tr.fontAtlasWidth();
      final float atlasH = tr.fontAtlasHeight();
      final float[] m = this.transformStack.current();
      final float fw = this.frameWidth;
      final float fh = this.frameHeight;
      final float[] gl = this.toGlMatrix(m);

      float measured = this.measureText(fo, s, size).width;
      final float textW = measured <= 0 ? 1f : measured;
      final float startX = x;
      final int[] grad = gradientColors;

      if (this.textBlurPipeline.beginBatch(atlas, gl, fw, fh)) {
         try {
            tr.forEachGlyphQuad(x, y, size / 2.0F, s, "l", letterSpacing, (gx, gy, gw, gh, u0, v0, u1, v1) -> {
               float tpos = Math.max(0f, Math.min(1f, (gx + gw * 0.5f - startX) / textW));
               int gc = this.modulateColor(sampleGradient(grad, tpos));
               this.textBlurPipeline.drawGlyph(atlas, pxRange, atlasW, atlasH, gx, gy, gw, gh, u0, v0, u1, v1,
                     blurRadius, gc, gl, fw, fh);
            });
         } finally {
            this.textBlurPipeline.endBatch();
         }
      }
   }

   private static int sampleGradient(int[] colors, float t) {
      if (colors == null || colors.length == 0) return 0xFFFFFFFF;
      if (colors.length == 1) return colors[0];
      float scaled = t * (colors.length - 1);
      int idx = (int) Math.floor(scaled);
      if (idx >= colors.length - 1) return colors[colors.length - 1];
      float f = scaled - idx;
      int c0 = colors[idx], c1 = colors[idx + 1];
      int a = (int) (((c0 >>> 24) & 0xFF) + (((c1 >>> 24) & 0xFF) - ((c0 >>> 24) & 0xFF)) * f);
      int r = (int) (((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * f);
      int g = (int) (((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * f);
      int b = (int) ((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * f);
      return (a << 24) | (r << 16) | (g << 8) | b;
   }

   public void text(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float letterSpacing) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (!(size <= 0.0F)) {
         if (this.drawInlineFontText(fo, x, y, size, s, rgbaPremul, "l", letterSpacing)) return;
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr != null) {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(rgbaPremul), "l", this.transformStack.current(), letterSpacing, this.fontWeight);
         }
      }
   }

   public void textCenter(FontObject fo, float x, float y, float size, String s, int rgbaPremul) {
      this.text(fo, x, y, size, s, rgbaPremul, "c");
   }

   public void textCenter(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float letterSpacing) {
      this.text(fo, x, y, size, s, rgbaPremul, "c", letterSpacing);
   }

   public void textRight(FontObject fo, float x, float y, float size, String s, int rgbaPremul) {
      this.text(fo, x, y, size, s, rgbaPremul, "r");
   }

   public void textRight(FontObject fo, float x, float y, float size, String s, int rgbaPremul, float letterSpacing) {
      this.text(fo, x, y, size, s, rgbaPremul, "r", letterSpacing);
   }

   public void textCenter(FontObject fo, float x, float y, float size, String s, int[] gradientColors) {
      this.text(fo, x, y, size, s, gradientColors, false, 3.0F, "c");
   }

   public void textCenter(FontObject fo, float x, float y, float size, String s, int[] gradientColors, float speed) {
      this.text(fo, x, y, size, s, gradientColors, true, speed, "c");
   }

   public void textRight(FontObject fo, float x, float y, float size, String s, int[] gradientColors) {
      this.text(fo, x, y, size, s, gradientColors, false, 3.0F, "r");
   }

   public void textRight(FontObject fo, float x, float y, float size, String s, int[] gradientColors, float speed) {
      this.text(fo, x, y, size, s, gradientColors, true, speed, "r");
   }

   public void text(FontObject fo, float x, float y, float size, String s, int rgbaPremul, String alignKey) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (!(size <= 0.0F)) {
         if (this.drawInlineFontText(fo, x, y, size, s, rgbaPremul, alignKey, 0.0f)) return;
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr != null) {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(rgbaPremul), alignKey, this.transformStack.current(), 0f, this.fontWeight);
         }
      }
   }

   public void text(FontObject fo, float x, float y, float size, String s, int rgbaPremul, String alignKey, float letterSpacing) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (!(size <= 0.0F)) {
         if (this.drawInlineFontText(fo, x, y, size, s, rgbaPremul, alignKey, letterSpacing)) return;
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr != null) {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(rgbaPremul), alignKey, this.transformStack.current(), letterSpacing, this.fontWeight);
         }
      }
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors) {
      s = realclient.utils.lang.Lang.tr(s);
      this.text(fo, x, y, size, s, gradientColors, false, 3.0F, "l");
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, float speed) {
      s = realclient.utils.lang.Lang.tr(s);
      this.text(fo, x, y, size, s, gradientColors, true, speed, "l");
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, String alignKey) {
      s = realclient.utils.lang.Lang.tr(s);
      this.text(fo, x, y, size, s, gradientColors, false, 3.0F, alignKey);
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, boolean animated, float speed, String alignKey) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (size <= 0.0F) {
         return;
      }
      if (this.drawInlineFontGradient(fo, x, y, size, s, gradientColors,
            animated, speed, alignKey, 0.0f)) return;
      TextRenderer tr = this.idToTextRenderer.get(fo.id);
      if (tr != null) {
         if (gradientColors != null) {
            int[] modulated = new int[gradientColors.length];
            for (int i = 0; i < gradientColors.length; i++) {
               modulated[i] = this.modulateColor(gradientColors[i]);
            }
            tr.drawText(x, y, size / 2.0F, s, modulated, animated, speed, alignKey,
                    this.transformStack.current(), 0f, this.fontWeight);
         } else {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(-1), alignKey,
                    this.transformStack.current(), 0f, this.fontWeight);
         }
      }
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, boolean animated, float speed, String alignKey, float letterSpacing) {
      s = realclient.utils.lang.Lang.tr(s);
      this.ensureFrame();
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (size <= 0.0F) {
         return;
      }
      if (this.drawInlineFontGradient(fo, x, y, size, s, gradientColors,
            animated, speed, alignKey, letterSpacing)) return;
      TextRenderer tr = this.idToTextRenderer.get(fo.id);
      if (tr != null) {
         if (gradientColors != null) {
            int[] modulated = new int[gradientColors.length];
            for (int i = 0; i < gradientColors.length; i++) {
               modulated[i] = this.modulateColor(gradientColors[i]);
            }
            tr.drawText(x, y, size / 2.0F, s, modulated, animated, speed, alignKey,
                    this.transformStack.current(), letterSpacing, this.fontWeight);
         } else {
            tr.drawText(x, y, size / 2.0F, s, this.modulateColor(-1), alignKey,
                    this.transformStack.current(), letterSpacing, this.fontWeight);
         }
      }
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, boolean animated, float speed, float letterSpacing) {
      s = realclient.utils.lang.Lang.tr(s);
      this.text(fo, x, y, size, s, gradientColors, animated, speed, "l", letterSpacing);
   }

   public void text(FontObject fo, float x, float y, float size, String s, int[] gradientColors, float speed, float letterSpacing) {
      s = realclient.utils.lang.Lang.tr(s);
      this.text(fo, x, y, size, s, gradientColors, false, speed, "l", letterSpacing);
   }

   public TextRenderer.TextMetrics measureText(FontObject fo, String text, float size) {
      text = realclient.utils.lang.Lang.tr(text);
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (size <= 0.0F) {
         return new TextRenderer.TextMetrics(0.0F, 0.0F);
      } else {
         String content = text == null ? "" : text;
         if (FontFormat.contains(content)) {
            RichFontLayout layout = this.buildRichFontLayout(fo, content, size, 0.0f);
            return new TextRenderer.TextMetrics(layout.width, layout.height);
         }
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr == null) {
            return new TextRenderer.TextMetrics(0.0F, 0.0F);
         } else {
            return tr.measureText(content, size / 2.0F);
         }
      }
   }

   public TextRenderer.TextMetrics measureText(FontObject fo, String text, float size, float letterSpacing) {
      text = realclient.utils.lang.Lang.tr(text);
      if (fo == null) {
         throw new IllegalArgumentException("FontObject must not be null");
      } else if (size <= 0.0F) {
         return new TextRenderer.TextMetrics(0.0F, 0.0F);
      } else {
         String content = text == null ? "" : text;
         if (FontFormat.contains(content)) {
            RichFontLayout layout = this.buildRichFontLayout(fo, content, size, letterSpacing);
            return new TextRenderer.TextMetrics(layout.width, layout.height);
         }
         TextRenderer tr = this.idToTextRenderer.get(fo.id);
         if (tr == null) {
            return new TextRenderer.TextMetrics(0.0F, 0.0F);
         } else {
            return tr.measureText(content, size / 2.0F, letterSpacing);
         }
      }
   }

   private void resetAlphaStack() {
      this.alphaStack.clear();
      this.alphaStack.push(1.0F);
      this.cachedAlpha = 1.0F;
   }

   private float currentAlphaMultiplier() {

      return this.cachedAlpha;
   }

   private int modulateColor(int rgbaPremul) {
      float factor = this.currentAlphaMultiplier();
      if (factor >= 0.999F) {
         return rgbaPremul;
      } else {
         int a = rgbaPremul >>> 24 & 0xFF;
         int r = rgbaPremul >>> 16 & 0xFF;
         int g = rgbaPremul >>> 8 & 0xFF;
         int b = rgbaPremul & 0xFF;
         int na = scaleChannel(a, factor);
         int nr = scaleChannel(r, factor);
         int ng = scaleChannel(g, factor);
         int nb = scaleChannel(b, factor);
         return na << 24 | nr << 16 | ng << 8 | nb;
      }
   }

   private static int scaleChannel(int value, float factor) {
      float scaled = value * factor;
      if (scaled <= 0.0F) {
         return 0;
      } else {
         return scaled >= 255.0F ? 255 : Math.round(scaled);
      }
   }

   private static float clamp01(float value) {
      if (value < 0.0F) {
         return 0.0F;
      } else {
         return value > 1.0F ? 1.0F : value;
      }
   }

   private static int gradientCorner(int c00, int c10, int c11, int c01, int index) {
      return switch (Math.floorMod(index, 4)) {
         case 0 -> c00;
         case 1 -> c10;
         case 2 -> c11;
         default -> c01;
      };
   }

   private static final ThreadLocal<float[]> SCRATCH_RADII = ThreadLocal.withInitial(() -> new float[4]);
   private static final ThreadLocal<float[]> SCRATCH_GL_MATRIX = ThreadLocal.withInitial(() -> new float[9]);

   private static float[] scratchRadii(float topLeft, float topRight, float bottomRight, float bottomLeft) {
      float[] r = SCRATCH_RADII.get();
      r[0] = topLeft;
      r[1] = topRight;
      r[2] = bottomRight;
      r[3] = bottomLeft;
      return r;
   }

   private static void normalizeCornerRadii(float w, float h, float[] radii) {
      if (radii != null && radii.length >= 4) {
         float absW = Math.abs(w);
         float absH = Math.abs(h);

         for (int i = 0; i < 4; i++) {
            float value = radii[i];
            if (!Float.isFinite(value)) {
               value = 0.0F;
            }

            radii[i] = Math.max(0.0F, value);
         }

         if (!(absW <= 0.0F) && !(absH <= 0.0F)) {
            float maxR = Math.min(absW, absH) * 0.5F;

            for (int i = 0; i < 4; i++) {
               radii[i] = Math.min(radii[i], maxR);
            }
         } else {
            Arrays.fill(radii, 0.0F);
         }
      } else {
         throw new IllegalArgumentException("radii");
      }
   }

   private static boolean nearlyEqual(float a, float b) {
      return Math.abs(a - b) <= 1.0E-4F;
   }

   private static boolean nearlyZero(float value) {
      return Math.abs(value) <= 1.0E-4F;
   }

   private static boolean isIdentityTransform(float[] matrix) {
      return matrix != null && matrix.length >= 9
              ? nearlyEqual(matrix[0], 1.0F)
                && nearlyZero(matrix[1])
                && nearlyZero(matrix[2])
                && nearlyZero(matrix[3])
                && nearlyEqual(matrix[4], 1.0F)
                && nearlyZero(matrix[5])
                && nearlyZero(matrix[6])
                && nearlyZero(matrix[7])
                && nearlyEqual(matrix[8], 1.0F)
              : true;
   }

   private static boolean isAxisAlignedTransform(float[] matrix) {
      return matrix != null && matrix.length >= 9
              ? nearlyZero(matrix[1]) && nearlyZero(matrix[3]) && nearlyZero(matrix[6]) && nearlyZero(matrix[7])
                && nearlyEqual(matrix[8], 1.0F)
              : true;
   }

   private static float transformPointX(float[] matrix, float x, float y) {
      return matrix != null && matrix.length >= 9 ? matrix[0] * x + matrix[1] * y + matrix[2] : x;
   }

   private static float transformPointY(float[] matrix, float x, float y) {
      return matrix != null && matrix.length >= 9 ? matrix[3] * x + matrix[4] * y + matrix[5] : y;
   }

   private static float computeRadiusScale(float[] matrix) {
      if (matrix != null && matrix.length >= 9) {
         float scaleX = Math.abs(matrix[0]);
         float scaleY = Math.abs(matrix[4]);
         float minScale = Math.min(scaleX, scaleY);
         return minScale <= 1.0E-4F ? 0.0F : minScale;
      } else {
         return 1.0F;
      }
   }

   public static void setupOrientationMatrix(MatrixStack matrix, float x, float y, float z) {
      setupOrientationMatrix(matrix, (double) x, (double) y, (double) z);
   }

   public static void setupOrientationMatrix(MatrixStack matrix, double x, double y, double z) {
      Camera camera = mc.getEntityRenderDispatcher().camera;
      Vec3d renderPos = camera.getCameraPos();
      matrix.translate(x - renderPos.x, y - renderPos.y, z - renderPos.z);
   }

   private static java.lang.reflect.Method cachedGetFovMethod;
   private static boolean getFovMethodResolved = false;

   public static Vector2d project2D(double x, double y, double z) {
      Camera camera = mc.getEntityRenderDispatcher().camera;
      if (camera == null) {
         return new Vector2d(0.0, 0.0);
      } else {
         Vec3d cameraPosition = camera.getCameraPos();
         Quaternionf cameraRotation = new Quaternionf(camera.getRotation());
         cameraRotation.conjugate();
         Vector3f relativePosition = new Vector3f(
                 (float) (cameraPosition.x - x), (float) (cameraPosition.y - y), (float) (cameraPosition.z - z));
         relativePosition.rotate(cameraRotation);
         float tickDelta = mc.getRenderTickCounter().getDynamicDeltaTicks();
         if ((Boolean) mc.options.getBobView().getValue()
                 && mc.getCameraEntity() instanceof PlayerEntity playerEntity) {
            float walkedDistance = 0.0f;
            float deltaDistance = 0.0f;
            float interpolatedDistance = -(walkedDistance + deltaDistance * tickDelta);
            float cameraYaw = camera.getYaw();
            float bobAngleX = Math.abs((float) Math.cos(interpolatedDistance * (float) Math.PI - 0.2F) * cameraYaw)
                    * 5.0F;
            Quaternionf bobQuaternionX = new Quaternionf().rotateAxis((float) Math.toRadians(bobAngleX),
                    new Vector3f(1.0F, 0.0F, 0.0F));
            bobQuaternionX.conjugate();
            relativePosition.rotate(bobQuaternionX);
            float bobAngleZ = (float) Math.sin(interpolatedDistance * (float) Math.PI) * cameraYaw * 3.0F;
            Quaternionf bobQuaternionZ = new Quaternionf().rotateAxis((float) Math.toRadians(bobAngleZ),
                    new Vector3f(0.0F, 0.0F, 1.0F));
            bobQuaternionZ.conjugate();
            relativePosition.rotate(bobQuaternionZ);
            Vector3f bobTranslation = new Vector3f(
                    (float) Math.sin(interpolatedDistance * (float) Math.PI) * cameraYaw * 0.5F,
                    -Math.abs((float) Math.cos(interpolatedDistance * (float) Math.PI) * cameraYaw),
                    0.0F);
            bobTranslation.y = -bobTranslation.y;
            relativePosition.add(bobTranslation);
         }

         double fieldOfView = 70.0;

         try {
            if (!getFovMethodResolved) {
               try {
                  cachedGetFovMethod = GameRenderer.class.getDeclaredMethod("getFov", Camera.class, float.class, boolean.class);
                  cachedGetFovMethod.setAccessible(true);
               } catch (NoSuchMethodException ignored) {}
               getFovMethodResolved = true;
            }
            if (cachedGetFovMethod != null) {
               fieldOfView = (Double) cachedGetFovMethod.invoke(mc.gameRenderer, camera, tickDelta, true);
            } else {
               fieldOfView = (double) ((Integer) mc.options.getFov().getValue()).intValue();
            }
         } catch (Exception var22) {
            double fovSetting = (double) ((Integer) mc.options.getFov().getValue()).intValue();
            fieldOfView = fovSetting;
         }

         float halfHeight = mc.getWindow().getScaledHeight() / 2.0F;
         float scaleFactor = halfHeight / (relativePosition.z() * (float) Math.tan(Math.toRadians(fieldOfView / 2.0)));
         return relativePosition.z() < 0.0F
                 ? new Vector2d(
                 -relativePosition.x() * scaleFactor + mc.getWindow().getScaledWidth() / 2,
                 mc.getWindow().getScaledHeight() / 2 - relativePosition.y() * scaleFactor)
                 : null;
      }
   }

   @Environment(EnvType.CLIENT)
   private record Bounds(float minX, float minY, float maxX, float maxY) {
   }

   @Environment(EnvType.CLIENT)
   private static final class ClipState {
      private static final ThreadLocal<ArrayDeque<ClipState>> POOL =
              ThreadLocal.withInitial(ArrayDeque::new);
      private int x;
      private int y;
      private int w;
      private int h;
      private float roundTopLeft;
      private float roundTopRight;
      private float roundBottomRight;
      private float roundBottomLeft;

      private static ClipState obtain(int x, int y, int w, int h, float roundTopLeft, float roundTopRight,
                                      float roundBottomRight, float roundBottomLeft) {
         ClipState state = POOL.get().pollFirst();
         if (state == null) state = new ClipState();
         state.x = x;
         state.y = y;
         state.w = w;
         state.h = h;
         state.roundTopLeft = roundTopLeft;
         state.roundTopRight = roundTopRight;
         state.roundBottomRight = roundBottomRight;
         state.roundBottomLeft = roundBottomLeft;
         return state;
      }

      private static void release(ClipState state) {
         if (state != null) POOL.get().offerFirst(state);
      }

      private int x() { return x; }
      private int y() { return y; }
      private int w() { return w; }
      private int h() { return h; }
      private float roundTopLeft() { return roundTopLeft; }
      private float roundTopRight() { return roundTopRight; }
      private float roundBottomRight() { return roundBottomRight; }
      private float roundBottomLeft() { return roundBottomLeft; }
      private static Renderer2D.ClipState fromRect(
              float x, float y, float w, float h, float roundTopLeft, float roundTopRight, float roundBottomRight,
              float roundBottomLeft) {
         return fromRect(x, y, w, h, roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft, null);
      }

      private static Renderer2D.ClipState fromRect(
              float x, float y, float w, float h, float roundTopLeft, float roundTopRight, float roundBottomRight,
              float roundBottomLeft, float[] transform) {
         if (Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(w) && Float.isFinite(h)) {
            boolean hasTransform = transform != null && transform.length >= 9
                    && !Renderer2D.isIdentityTransform(transform);
            float[] radii = Renderer2D.scratchRadii(roundTopLeft, roundTopRight, roundBottomRight, roundBottomLeft);
            Renderer2D.normalizeCornerRadii(Math.abs(w), Math.abs(h), radii);
            if (!hasTransform) {
               float left = (float) Math.floor(Math.min(x, x + w));
               float top = (float) Math.floor(Math.min(y, y + h));
               float right = (float) Math.ceil(Math.max(x, x + w));
               float bottom = (float) Math.ceil(Math.max(y, y + h));
               int ix = (int) left;
               int iy = (int) top;
               int iw = Math.max(0, (int) (right - left));
               int ih = Math.max(0, (int) (bottom - top));
               return iw > 0 && ih > 0
                       ? Renderer2D.ClipState.obtain(ix, iy, iw, ih, radii[0], radii[1], radii[2], radii[3])
                       : Renderer2D.ClipState.obtain(ix, iy, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F);
            } else {
               float x2 = x + w;
               float y2 = y + h;
               float minX = Float.POSITIVE_INFINITY;
               float minY = Float.POSITIVE_INFINITY;
               float maxX = Float.NEGATIVE_INFINITY;
               float maxY = Float.NEGATIVE_INFINITY;

               for (int i = 0; i < 4; i++) {
                  float px = (i & 1) == 0 ? x : x2;
                  float py = (i & 2) == 0 ? y : y2;
                  float tx = Renderer2D.transformPointX(transform, px, py);
                  float ty = Renderer2D.transformPointY(transform, px, py);
                  if (!Float.isFinite(tx) || !Float.isFinite(ty)) {
                     return Renderer2D.ClipState.obtain(0, 0, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F);
                  }

                  if (tx < minX) {
                     minX = tx;
                  }

                  if (tx > maxX) {
                     maxX = tx;
                  }

                  if (ty < minY) {
                     minY = ty;
                  }

                  if (ty > maxY) {
                     maxY = ty;
                  }
               }

               float left = (float) Math.floor(Math.min(minX, maxX));
               float top = (float) Math.floor(Math.min(minY, maxY));
               float right = (float) Math.ceil(Math.max(minX, maxX));
               float bottom = (float) Math.ceil(Math.max(minY, maxY));
               int ix = (int) left;
               int iy = (int) top;
               int iw = Math.max(0, (int) (right - left));
               int ih = Math.max(0, (int) (bottom - top));
               if (iw > 0 && ih > 0) {
                  if (Renderer2D.isAxisAlignedTransform(transform)) {
                     float radiusScale = Renderer2D.computeRadiusScale(transform);
                     if (radiusScale > 0.0F) {
                        for (int i = 0; i < radii.length; i++) {
                           radii[i] *= radiusScale;
                        }
                     } else {
                        Arrays.fill(radii, 0.0F);
                     }
                  } else {
                     Arrays.fill(radii, 0.0F);
                  }

                  Renderer2D.normalizeCornerRadii(Math.abs(right - left), Math.abs(bottom - top), radii);
                  return Renderer2D.ClipState.obtain(ix, iy, iw, ih, radii[0], radii[1], radii[2], radii[3]);
               } else {
                  return Renderer2D.ClipState.obtain(ix, iy, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F);
               }
            }
         } else {
            return Renderer2D.ClipState.obtain(0, 0, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F);
         }
      }

      private static Renderer2D.ClipState intersect(Renderer2D.ClipState a, Renderer2D.ClipState b) {
         if (a == null) {
            return b;
         } else if (b == null) {
            return a;
         } else {
            int nx = Math.max(a.x, b.x);
            int ny = Math.max(a.y, b.y);
            int nr = Math.min(a.x + a.w, b.x + b.w);
            int nb = Math.min(a.y + a.h, b.y + b.h);
            int nw = Math.max(0, nr - nx);
            int nh = Math.max(0, nb - ny);
            if (nw <= 0 || nh <= 0) {
               return Renderer2D.ClipState.obtain(nx, ny, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F);
            } else if (matchesRect(nx, ny, nw, nh, b)) {
               return Renderer2D.ClipState.obtain(nx, ny, nw, nh, b.roundTopLeft, b.roundTopRight, b.roundBottomRight,
                       b.roundBottomLeft);
            } else {
               return matchesRect(nx, ny, nw, nh, a)
                       ? Renderer2D.ClipState.obtain(nx, ny, nw, nh, a.roundTopLeft, a.roundTopRight, a.roundBottomRight,
                       a.roundBottomLeft)
                       : Renderer2D.ClipState.obtain(nx, ny, nw, nh, 0.0F, 0.0F, 0.0F, 0.0F);
            }
         }
      }

      private static boolean matchesRect(int x, int y, int w, int h, Renderer2D.ClipState other) {
         return other != null && other.x == x && other.y == y && other.w == w && other.h == h;
      }
   }

   private static void setShaderVertex(float[] vertices, int index, float x, float y, float u, float v,
                                       float r, float g, float b, float a) {
      int offset = index * 9;
      vertices[offset] = x;
      vertices[offset + 1] = y;
      vertices[offset + 2] = 0.0F;
      vertices[offset + 3] = u;
      vertices[offset + 4] = v;
      vertices[offset + 5] = r;
      vertices[offset + 6] = g;
      vertices[offset + 7] = b;
      vertices[offset + 8] = a;
   }

   private static final class PrimitiveFloatStack {
      private float[] values = new float[8];
      private int size;

      void clear() {
         size = 0;
      }

      void push(float value) {
         if (size == values.length) values = Arrays.copyOf(values, values.length * 2);
         values[size++] = value;
      }

      float popOr(float fallback) {
         return size == 0 ? fallback : values[--size];
      }

      float peekOr(float fallback) {
         return size == 0 ? fallback : values[size - 1];
      }

      boolean isEmpty() {
         return size == 0;
      }

      int size() {
         return size;
      }
   }

   @Environment(EnvType.CLIENT)
   public static class ColorUtil {
      public static float getRedf(int color) {
         return ColorUtility.redf(color);
      }

      public static float getGreenf(int color) {
         return ColorUtility.greenf(color);
      }

      public static float getBluef(int color) {
         return ColorUtility.bluef(color);
      }

      public static float getAlphaf(int color) {
         return ColorUtility.alphaf(color);
      }

      public static Color injectAlpha(Color color, int alpha) {
         return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
      }

      public static Color TwoColoreffect(Color color, Color color2, double n) {
         float clamp = MathHelper.clamp((float) Math.sin((Math.PI * 6) * (n / 4.0 % 1.0)) / 2.0F + 0.5F, 0.0F, 1.0F);
         return new Color(
                 MathHelper.lerp(color.getRed() / 255.0F, color2.getRed() / 255.0F, clamp),
                 MathHelper.lerp(color.getGreen() / 255.0F, color2.getGreen() / 255.0F, clamp),
                 MathHelper.lerp(color.getBlue() / 255.0F, color2.getBlue() / 255.0F, clamp),
                 MathHelper.lerp(color.getAlpha() / 255.0F, color2.getAlpha() / 255.0F, clamp));
      }

      public static Color setAlpha(Color c, int alpha) {
         return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
      }

      public static int setAlpha(int color, int alpha) {
         return color & 16777215 | alpha << 24;
      }

      public static int getClientColor() {
         return getClientColorMain();
      }

      public static int getClientColor1() {
         if (isCustomColor()) return applyOpacity(customRGB(), 255);
         return applyOpacity(transitionedThemeColor(0, 0), 255);
      }

      public static int getClientColor2() {
         if (isCustomColor()) return applyOpacity(customAt(0.5f), 255);
         Theme theme = getTheme();
         if (theme == null) theme = Theme.Lavender;
         int count = Math.max(1, Math.min(3, theme.getColorCount()));
         int index = count > 1 ? Math.round(360.0f / count) : 0;
         return applyOpacity(transitionedThemeColor(0, index), 255);
      }

      public static int getClientColorMain() {
         if (isCustomColor()) return customRGB();
         Theme current = getTheme();
         Theme previous = getPreTheme();
         if (current == null) current = Theme.Lavender;
         if (previous == null) previous = current;
         float transition = realclient.module.impl.visuals.ThemeModule.getThemeTransition();
         int now = current.getMixedColor().getRGB();
         int before = previous.getMixedColor().getRGB();
         return interpolate(now, before, 1.0f - transition);
      }

      private static Theme getTheme() {
         return realclient.module.impl.visuals.ThemeModule.getCurrentTheme();
      }

      /**
       * Single accent resolver for the whole client: when the ClickGUI color mode is
       * "Custom"/"Custom Gradient" the user's own hues win; otherwise ("Theme") every
       * consumer follows the Wonderful theme picked in the ClickGUI theme panel.
       */
      public static boolean isCustomColor() {
         try {
            return realclient.module.impl.misc.ClickGui.isCustomColor();
         } catch (Throwable ignored) {
            return false;
         }
      }

      private static int customRGB() {
         return customAt(0f);
      }

      /** Custom theme color: one color, or a moving blend of two for "Custom Gradient". phase 0..1 offsets the blend. */
      private static int customAt(float phase) {
         try {
            if (realclient.module.impl.misc.ClickGui.isCustomGradient()) {
               int c1 = realclient.module.impl.misc.ClickGui.customColor.getRGBAWithAlpha() | 0xFF000000;
               int c2 = realclient.module.impl.misc.ClickGui.customColor2.getRGBAWithAlpha() | 0xFF000000;
               float speed = realclient.module.impl.misc.ClickGui.gradientSpeed.get().floatValue();
               float t = (phase + (System.currentTimeMillis() / 1000.0F) * 0.08F * speed) % 1.0F;
               if (t < 0) t += 1.0F;
               float tri = t < 0.5F ? t * 2.0F : 2.0F - t * 2.0F;
               return interpolate(c1, c2, tri);
            }
            if (realclient.module.impl.misc.ClickGui.isCustomColor()) {
               return realclient.module.impl.misc.ClickGui.customColor.getRGBAWithAlpha() | 0xFF000000;
            }
            return realclient.wui.Wonderful.INSTANCE.themeStorage.getThemes().getTheme().color[0] | 0xFF000000;
         } catch (Throwable t) {
            return 0xFFF5F5F5;
         }
      }

      private static Theme getPreTheme() {
         return realclient.module.impl.visuals.ThemeModule.getPreviousTheme();
      }

      private static int sampleTheme(Theme theme, int speed, int index) {
         if (theme == null) theme = Theme.Lavender;

         float phase = index / 360.0f;
         return theme.sample(phase);
      }

      private static int transitionedThemeColor(int speed, int index) {
         Theme theme = getTheme();
         Theme previous = getPreTheme();
         float transition = realclient.module.impl.visuals.ThemeModule.getThemeTransition();
         int current = sampleTheme(theme, speed, index);
         int before = sampleTheme(previous, speed, index);
         return interpolate(current, before, 1.0f - transition);
      }

      public static int[] getClientColor(int speed, int alpha) {
         if (isCustomColor()) {
            return new int[] {
                    applyOpacity(customAt(0f), alpha),
                    applyOpacity(customAt(0.25f), alpha),
                    applyOpacity(customAt(0.5f), alpha),
                    applyOpacity(customAt(0.75f), alpha)
            };
         }
         return new int[] {
                 applyOpacity(transitionedThemeColor(speed, 0), alpha),
                 applyOpacity(transitionedThemeColor(speed, 90), alpha),
                 applyOpacity(transitionedThemeColor(speed, 180), alpha),
                 applyOpacity(transitionedThemeColor(speed, 270), alpha)
         };
      }

      public static int[] getClientPalette(int alpha) {
         if (isCustomColor()) {
            return new int[] {applyOpacity(customRGB(), alpha)};
         }

         Theme theme = getTheme();
         if (theme == null) theme = Theme.Lavender;
         int count = Math.max(1, Math.min(3, theme.getColorCount()));
         int[] palette = new int[count];
         for (int i = 0; i < count; i++) {
            int index = Math.round(i * 360.0f / count);
            palette[i] = applyOpacity(transitionedThemeColor(0, index), alpha);
         }
         return palette;
      }

      public static int fillClientPalette(int alpha, int[] destination) {
         if (destination == null || destination.length == 0) return 0;
         if (isCustomColor()) {
            destination[0] = applyOpacity(customRGB(), alpha);
            return 1;
         }

         Theme theme = getTheme();
         if (theme == null) theme = Theme.Lavender;
         int count = Math.min(destination.length, Math.max(1, Math.min(3, theme.getColorCount())));
         for (int i = 0; i < count; i++) {
            int index = Math.round(i * 360.0f / count);
            destination[i] = applyOpacity(transitionedThemeColor(0, index), alpha);
         }
         return count;
      }

      public static int getClientGradientColor(float position, int alpha) {
         if (isCustomColor()) return applyOpacity(customRGB(), alpha);
         position -= (float) Math.floor(position);
         return applyOpacity(transitionedThemeColor(0, Math.round(position * 360.0f)), alpha);
      }

      public static int getBackGroundColor(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index);
      }

      public static int getBackGroundTwoColor(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index + 120);
      }

      public static int getOutLineColor(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index + 240);
      }

      public static int getMainColor(int speed, int index) {
         if (isCustomColor()) return applyOpacity(customRGB(), index);
         return transitionedThemeColor(speed, index);
      }

      public static int getMainColor2(int speed, int index) {
         if (isCustomColor()) return applyOpacity(customRGB(), index);
         return transitionedThemeColor(speed, index + 120);
      }

      public static int getTextColor(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index);
      }

      public static int getTextTwoColor(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index + 120);
      }

      public Color interpolate(Color color1, Color color2, double amount) {
         amount = 1.0 - amount;
         amount = (float) MathHelper.clamp(amount, 0.0, 1.0);
         return new Color(
                 Interpolator.lerp(color1.getRed(), color2.getRed(), amount),
                 Interpolator.lerp(color1.getGreen(), color2.getGreen(), amount),
                 Interpolator.lerp(color1.getBlue(), color2.getBlue(), amount),
                 Interpolator.lerp(color1.getAlpha(), color2.getAlpha(), amount));
      }

      public static Color interpolateTwoColors(int speed, int index, Color start, Color end, boolean trueColor) {
         int angle = 0;
         if (speed == 0) {
            angle = index % 360;
         } else {
            angle = (int) ((System.currentTimeMillis() / speed + index) % 360L);
         }

         angle = (angle >= 180 ? 360 - angle : angle) * 2;
         return trueColor ? interpolateColorHue(start, end, angle / 360.0F)
                 : interpolateColorC(start, end, angle / 360.0F);
      }

      public static Color interpolateColorHue(Color color1, Color color2, float amount) {
         amount = Math.min(1.0F, Math.max(0.0F, amount));
         float[] color1HSB = Color.RGBtoHSB(color1.getRed(), color1.getGreen(), color1.getBlue(), null);
         float[] color2HSB = Color.RGBtoHSB(color2.getRed(), color2.getGreen(), color2.getBlue(), null);
         Color resultColor = Color.getHSBColor(
                 MathHelper.lerp(color1HSB[0], color2HSB[0], amount),
                 MathHelper.lerp(color1HSB[1], color2HSB[1], amount),
                 MathHelper.lerp(color1HSB[2], color2HSB[2], amount));
         return new Color(
                 resultColor.getRed(),
                 resultColor.getGreen(),
                 resultColor.getBlue(),
                 (int) MathHelper.lerp((float) color1.getAlpha(), (float) color2.getAlpha(), amount));
      }

      public static Color interpolateColorC(Color color1, Color color2, float amount) {
         return new Color(
                 MathHelper.lerp((float) color1.getRed(), (float) color2.getRed(), amount),
                 MathHelper.lerp((float) color1.getGreen(), (float) color2.getGreen(), amount),
                 MathHelper.lerp((float) color1.getBlue(), (float) color2.getBlue(), amount),
                 MathHelper.lerp((float) color1.getAlpha(), (float) color2.getAlpha(), amount));
      }

      public static int gradient2(int color1, int color2, int speed, int index) {
         double angle = (System.currentTimeMillis() / speed + index) % 360L;
         double var13;
         float ratio = (float) ((var13 = angle % 360.0) / 360.0);
         int red = (int) (red(color1) * (1.0F - ratio) + red(color2) * ratio);
         int green = (int) (green(color1) * (1.0F - ratio) + green(color2) * ratio);
         int blue = (int) (blue(color1) * (1.0F - ratio) + blue(color2) * ratio);
         return getColor(red, green, blue, 255);
      }

      public static int interpolate(int color1, int color2, double amount) {
         amount = (float) MathHelper.clamp(amount, 0.0, 1.0);
         return getColor(
                 Interpolator.lerp(red(color1), red(color2), amount),
                 Interpolator.lerp(green(color1), green(color2), amount),
                 Interpolator.lerp(blue(color1), blue(color2), amount),
                 Interpolator.lerp(alpha(color1), alpha(color2), amount));
      }

      public static int[] getRainbowColor(int speed) {
         int[] color1 = new int[4];
         if (speed == 0) {
            speed = 1;
         }

         color1[0] = rainbow(speed, 1, 1.0F, 1.0F, 1.0F);
         color1[1] = rainbow(speed, 90, 1.0F, 1.0F, 1.0F);
         color1[2] = rainbow(speed, 180, 1.0F, 1.0F, 1.0F);
         color1[3] = rainbow(speed, 270, 1.0F, 1.0F, 1.0F);
         return color1;
      }

      public static int rainbow(int speed, int index, float saturation, float brightness, float opacity) {
         int angle = (int) ((System.currentTimeMillis() / speed + index) % 360L);
         float hue = angle / 360.0F;
         int color = Color.HSBtoRGB(hue, saturation, brightness);
         return getColor(red(color), green(color), blue(color), Math.max(0, Math.min(255, (int) (opacity * 255.0F))));
      }

      public static int gradient(int speed, int index, int... colors) {
         int angle = (int) ((System.currentTimeMillis() / speed + index) % 360L);
         angle = (angle > 180 ? 360 - angle : angle) + 180;
         int colorIndex = (int) (angle / 360.0F * colors.length);
         if (colorIndex == colors.length) {
            colorIndex--;
         }

         int color1 = colors[colorIndex];
         int color2 = colors[colorIndex == colors.length - 1 ? 0 : colorIndex + 1];
         return interpolateColor(color1, color2, angle / 360.0F * colors.length - colorIndex);
      }

      public static final int PURPLE = rgba(157, 121, 255, 255);
      public static final int PINK = rgba(255, 121, 230, 255);
      public static final int TRANSPARENT_WHITE = rgba(255, 255, 255, 100);
      public static final int TRANSPARENT_BLACK = rgba(0, 0, 0, 100);

      public static int interpolateColor(int color1, int color2, double offset) {
         double inverse = 1.0 - offset;
         return rgba(
                 (int) (red(color1) * inverse + red(color2) * offset),
                 (int) (green(color1) * inverse + green(color2) * offset),
                 (int) (blue(color1) * inverse + blue(color2) * offset),
                 (int) (alpha(color1) * inverse + alpha(color2) * offset));
      }

      public static float[] getRGBAf(int c) {
         return new float[] { red(c) / 255.0F, green(c) / 255.0F, blue(c) / 255.0F, alpha(c) / 255.0F };
      }

      public static int skyRainbow(int speed, int index) {
         double angle = (int) ((System.currentTimeMillis() / speed + index) % 360L);
         double var4;
         return Color
                 .getHSBColor((var4 = angle % 360.0) / 360.0 < 0.5 ? -((float) (var4 / 360.0)) : (float) (var4 / 360.0),
                         0.5F, 1.0F)
                 .hashCode();
      }

      public static int[] getAstolfoColor(int speed) {
         int[] color1 = new int[4];
         if (speed == 0) {
            int var2 = 1;
         }

         color1[0] = skyRainbow(25, 1);
         color1[1] = skyRainbow(25, 90);
         color1[2] = skyRainbow(25, 180);
         color1[3] = skyRainbow(25, 270);
         return color1;
      }

      public static int applyOpacity(int n, float f) {
         return rgba2(getRedInt(n), getGreenInt(n), getBlueInt(n), (int) (getAlphaInt(n) * f / 255.0F));
      }

      public static int rgba2(int n, int n2, int n3, int n4) {
         return n4 << 24 | n << 16 | n2 << 8 | n3;
      }

      public static int getRedInt(int n) {
         return n >> 16 & 0xFF;
      }

      public static int getGreenInt(int n) {
         return n >> 8 & 0xFF;
      }

      public static int getBlueInt(int n) {
         return n & 0xFF;
      }

      public static int getAlphaInt(int n) {
         return n >> 24 & 0xFF;
      }

      public static float[] getColorComps(Color color) {
         return new float[] { color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F,
                 color.getAlpha() / 255.0F };
      }

      public static int getClientColorOne(int speed, int index) {
         if (isCustomColor()) return customRGB();
         return transitionedThemeColor(speed, index);
      }

      public static int swapAlpha(int color, float alpha) {
         int f = color >> 16 & 0xFF;
         int f1 = color >> 8 & 0xFF;
         int f2 = color & 0xFF;
         return getColor(f, f1, f2, (int) alpha);
      }

      public static Color getColor(int color) {
         int r = color >> 16 & 0xFF;
         int g = color >> 8 & 0xFF;
         int b = color & 0xFF;
         int a = color >> 24 & 0xFF;
         return new Color(r, g, b, a);
      }

      public static int replAlpha(int c, int a) {
         return getColor(red(c), green(c), blue(c), a);
      }

      public static int multDark(int c, float brpc) {
         return getColor(red(c) * brpc, green(c) * brpc, blue(c) * brpc, (float) alpha(c));
      }

      public static int red(int c) {
         return ColorUtility.red(c);
      }

      public static int green(int c) {
         return ColorUtility.green(c);
      }

      public static int blue(int c) {
         return ColorUtility.blue(c);
      }

      public static int alpha(int c) {
         return ColorUtility.alpha(c);
      }

      public static int getColor(float r, float g, float b, float a) {
         return getColor((int) r, (int) g, (int) b, (int) a);
      }

      public static int getColor(int red, int green, int blue) {
         return getColor(red, green, blue, 255);
      }

      public static int getColor(int red, int green, int blue, int alpha) {
         int color = 0;
         color |= alpha << 24;
         color |= red << 16;
         color |= green << 8;
         return color | blue;
      }

      public static int getRed(int color) {
         return ColorUtility.red(color);
      }

      public static int getGreen(int color) {
         return ColorUtility.green(color);
      }

      public static int getBlue(int color) {
         return ColorUtility.blue(color);
      }

      public static int getAlpha(int color) {
         return ColorUtility.alpha(color);
      }

      public static float[] rgb(int color) {
         return new float[] { (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F,
                 (color >> 24 & 0xFF) / 255.0F };
      }

      public static int rgba(int r, int g, int b, int a) {
         return a << 24 | r << 16 | g << 8 | b;
      }

      public static int colorToHex(Color color) {
         int a = color.getAlpha();
         int r = color.getRed();
         int g = color.getGreen();
         int b = color.getBlue();
         return a << 24 | r << 16 | g << 8 | b;
      }

      public static float[] rgba(int color) {
         return new float[] { (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F,
                 (color >> 24 & 0xFF) / 255.0F };
      }
   }
}
