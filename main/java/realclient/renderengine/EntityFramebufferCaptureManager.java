package realclient.renderengine;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.Window;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.OutlineVertexConsumerProvider;
import net.minecraft.client.render.model.ModelBaker;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderDispatcher;
import org.joml.Quaternionf;
import org.joml.Matrix4f;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.providers.GlState;

@Environment(EnvType.CLIENT)
public final class EntityFramebufferCaptureManager {
   private static final int CAPTURE_BUFFER_CAPACITY_BYTES = 2097152;
   private static final Logger LOGGER = LogManager.getLogger("EntityFramebufferCapture");
   private static final EntityFramebufferCaptureManager INSTANCE = new EntityFramebufferCaptureManager("realclient_shader_esp_capture", true);
   private static volatile int activeCapturePasses;
   /** Entity renderers called while their commands are submitted into a capture queue (not the world pass). */
   private static int activeSubmissions;

   private final String framebufferName;

   private volatile SimpleFramebuffer captureFramebuffer;
   private volatile boolean enabled;
   private volatile boolean frameAvailable;
   private volatile boolean executingCapturePass;
   private volatile boolean captureFrameActive;
   private volatile boolean submittedThisFrame;
   private volatile int submittedEntityCount;
   private volatile boolean reportedSuccessfulCapture;
   private volatile int framebufferWidth = -1;
   private volatile int framebufferHeight = -1;

   private BufferAllocator captureAllocator;
   private Immediate captureConsumers;
   private BufferAllocator captureEffectAllocator;
   private Immediate captureEffectConsumers;
   private final ArrayList<BufferAllocator> captureLayerAllocators = new ArrayList<>();
   private final ArrayList<BufferAllocator> captureEffectLayerAllocators = new ArrayList<>();
   private OutlineVertexConsumerProvider captureOutlineConsumers;
   private OrderedRenderCommandQueueImpl captureQueue;
   private RenderDispatcher captureDispatcher;
   private final CameraRenderState cameraRenderState = new CameraRenderState();
   private final Quaternionf cameraOrientation = new Quaternionf();
   private final Matrix4f frameWorldViewMatrix = new Matrix4f();
   private final ArrayList<MatrixStack> captureMatrixPool = new ArrayList<>();
   private int captureMatrixCursor;
   private double frameCameraX;
   private double frameCameraY;
   private double frameCameraZ;
   private EntityRenderManager frameEntityRenderManager;
   private BlockPos cameraBlockPos;

   private EntityFramebufferCaptureManager(String framebufferName, boolean ignored) {
      this.framebufferName = framebufferName;
   }

   public EntityFramebufferCaptureManager(String framebufferName) {
      this(framebufferName == null || framebufferName.isBlank() ? "realclient_entity_capture" : framebufferName, true);
   }

   public static EntityFramebufferCaptureManager getInstance() {
      return INSTANCE;
   }

   public static boolean isAnyCaptureActive() {
      return activeCapturePasses > 0 || activeSubmissions > 0;
   }

   public void setEnabled(boolean enabled) {
      if (this.enabled != enabled) {
         this.enabled = enabled;
         if (!enabled) {
            this.frameAvailable = false;
            this.executingCapturePass = false;
            this.captureFrameActive = false;
            this.submittedThisFrame = false;
            this.submittedEntityCount = 0;
            this.framebufferWidth = -1;
            this.framebufferHeight = -1;
            this.disposeRenderResources();
            this.deleteFramebuffer();
         }
      }
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public boolean hasCapturedFrame() {
      return this.enabled && this.frameAvailable && extractColorTextureId(this.captureFramebuffer) > 0;
   }

   public boolean isExecutingCapturePass() {
      return this.executingCapturePass;
   }

   public boolean isCaptureFrameActive() {
      return this.enabled && this.captureFrameActive && this.captureFramebuffer != null;
   }

   public int getCapturedColorTextureId() {
      return this.hasCapturedFrame() ? extractColorTextureId(this.captureFramebuffer) : 0;
   }

   public int getCapturedDepthTextureId() {
      if (!this.hasCapturedFrame() || this.captureFramebuffer == null
            || !(this.captureFramebuffer.getDepthAttachment() instanceof GlTexture depthTexture)) {
         return 0;
      }
      return depthTexture.getGlId();
   }

   public void invalidateFrame() {
      this.resetFrameState();
   }

   public void beginFrame(Vec3d cameraPos, Quaternionf cameraRotation, Matrix4f worldViewMatrix) {
      if (!this.enabled) {
         this.resetFrameState();
         return;
      }
      Objects.requireNonNull(cameraPos, "cameraPos");
      Objects.requireNonNull(cameraRotation, "cameraRotation");
      Objects.requireNonNull(worldViewMatrix, "worldViewMatrix");

      MinecraftClient client = MinecraftClient.getInstance();
      if (client == null || client.world == null || client.gameRenderer == null) {
         this.resetFrameState();
         return;
      }
      if (client.gameRenderer.isRenderingPanorama()) {
         this.resetFrameState();
         return;
      }
      Framebuffer mainFramebuffer = client.getFramebuffer();
      if (mainFramebuffer == null) {
         this.resetFrameState();
         return;
      }
      Window window = client.getWindow();
      int width = window != null ? window.getFramebufferWidth() : mainFramebuffer.textureWidth;
      int height = window != null ? window.getFramebufferHeight() : mainFramebuffer.textureHeight;
      if (width <= 0 || height <= 0) {
         this.resetFrameState();
         return;
      }
      if (!this.ensureCaptureFramebuffer(width, height)) {
         this.resetFrameState();
         return;
      }

      SimpleFramebuffer framebuffer = this.captureFramebuffer;
      if (framebuffer == null) {
         this.resetFrameState();
         return;
      }
      GpuTextureView colorView = framebuffer.getColorAttachmentView();
      if (colorView == null || colorView.isClosed()) {
         this.resetFrameState();
         return;
      }

      try {
         GpuTextureView depthView = framebuffer.getDepthAttachmentView();

         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glColorMask(true, true, true, true);
         GL11.glDepthMask(true);
         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
         GpuTexture colorTexture = colorView.texture();
         if (depthView != null && !depthView.isClosed()) {
            encoder.clearColorAndDepthTextures(colorTexture, 0, depthView.texture(), 1.0);
         } else {
            encoder.clearColorTexture(colorTexture, 0);
         }
      } catch (RuntimeException var10) {
         LOGGER.warn("Failed to clear capture framebuffer", var10);
         this.resetFrameState();
         return;
      }

      if (!this.ensureRenderResources()) {
         this.resetFrameState();
         return;
      }

      try {
         this.captureQueue.onNextFrame();
         this.captureQueue.clear();
      } catch (RuntimeException ignored) {
      }

      this.cameraRenderState.pos = cameraPos;
      this.cameraRenderState.entityPos = cameraPos;
      int blockX = MathHelper.floor(cameraPos.x);
      int blockY = MathHelper.floor(cameraPos.y);
      int blockZ = MathHelper.floor(cameraPos.z);
      if (this.cameraBlockPos == null
              || this.cameraBlockPos.getX() != blockX
              || this.cameraBlockPos.getY() != blockY
              || this.cameraBlockPos.getZ() != blockZ) {
         this.cameraBlockPos = new BlockPos(blockX, blockY, blockZ);
      }
      this.cameraRenderState.blockPos = this.cameraBlockPos;
      this.cameraRenderState.orientation = this.cameraOrientation.set(cameraRotation);
      this.cameraRenderState.initialized = true;
      this.frameCameraX = cameraPos.x;
      this.frameCameraY = cameraPos.y;
      this.frameCameraZ = cameraPos.z;
      this.frameWorldViewMatrix.set(worldViewMatrix);
      this.frameEntityRenderManager = client.getEntityRenderDispatcher();
      this.captureMatrixCursor = 0;

      this.frameAvailable = false;
      this.submittedThisFrame = false;
      this.submittedEntityCount = 0;
      this.captureFrameActive = true;
   }

   public void captureEntity(Entity entity, float tickDelta) {
      if (!this.enabled || !this.captureFrameActive || this.executingCapturePass) {
         return;
      }
      Objects.requireNonNull(entity, "entity");
      if (this.captureQueue == null) {
         return;
      }
      EntityRenderManager dispatcher = this.frameEntityRenderManager;
      if (dispatcher == null) {
         return;
      }

      try {

         EntityRenderState state = FrameEntityRenderStateCache.get(entity, tickDelta, EntityRenderState.class);
         if (state == null) {
            state = dispatcher.getAndUpdateRenderState(entity, tickDelta);
            FrameEntityRenderStateCache.remember(entity, tickDelta, state);
         }
         if (state == null) {
            return;
         }
         MatrixStack captureMatrices = this.acquireCaptureMatrices();
         double renderX = state.x - this.frameCameraX;
         double renderY = state.y - this.frameCameraY;
         double renderZ = state.z - this.frameCameraZ;
         activeSubmissions++;
         try {
            dispatcher.render(state, this.cameraRenderState, renderX, renderY, renderZ, captureMatrices, this.captureQueue);
         } finally {
            activeSubmissions--;
         }
         this.submittedThisFrame = true;
         this.submittedEntityCount++;
      } catch (RuntimeException var16) {
         LOGGER.warn("Failed to submit entity {} into capture queue", entity.getName().getString(), var16);
      }
   }

   private MatrixStack acquireCaptureMatrices() {
      MatrixStack matrices;
      if (this.captureMatrixCursor < this.captureMatrixPool.size()) {
         matrices = this.captureMatrixPool.get(this.captureMatrixCursor);
      } else {
         matrices = new MatrixStack();
         this.captureMatrixPool.add(matrices);
      }
      this.captureMatrixCursor++;
      while (!matrices.isEmpty()) {
         matrices.pop();
      }
      matrices.loadIdentity();
      matrices.multiplyPositionMatrix(this.frameWorldViewMatrix);
      return matrices;
   }

   public void endFrame() {
      if (!this.captureFrameActive) {
         this.frameAvailable = this.frameAvailable && extractColorTextureId(this.captureFramebuffer) > 0;
         return;
      }
      this.captureFrameActive = false;

      SimpleFramebuffer framebuffer = this.captureFramebuffer;
      if (framebuffer == null || this.captureDispatcher == null || !this.submittedThisFrame) {
         this.frameAvailable = false;
         return;
      }
      GpuTextureView colorView = framebuffer.getColorAttachmentView();
      if (colorView == null || colorView.isClosed()) {
         this.frameAvailable = false;
         return;
      }
      GpuTextureView depthView = framebuffer.getDepthAttachmentView();

      GpuTextureView previousColorOverride = RenderSystem.outputColorTextureOverride;
      GpuTextureView previousDepthOverride = RenderSystem.outputDepthTextureOverride;
      RenderSystem.outputColorTextureOverride = colorView;
      RenderSystem.outputDepthTextureOverride = (depthView != null && !depthView.isClosed()) ? depthView : null;
      this.executingCapturePass = true;
      activeCapturePasses++;
      long measurement = realclient.utils.debug.FreezeWatchdog.measureEnter();

      try {

         this.captureOutlineConsumers.setColor(0);
         this.captureDispatcher.render();
         this.captureDispatcher.endLayeredCustoms();
         this.flushCaptureConsumers();
         this.frameAvailable = true;
      } catch (RuntimeException var9) {
         LOGGER.warn("Failed to flush capture queue", var9);
         this.frameAvailable = false;
         this.disposeRenderResources();
      } finally {
         activeCapturePasses = Math.max(0, activeCapturePasses - 1);
         this.executingCapturePass = false;
         RenderSystem.outputColorTextureOverride = previousColorOverride;
         RenderSystem.outputDepthTextureOverride = previousDepthOverride;
         realclient.utils.debug.FreezeWatchdog.measureExit("entitycapture.flush", measurement);
      }

      this.frameAvailable = this.frameAvailable && extractColorTextureId(this.captureFramebuffer) > 0;
      if (this.frameAvailable && !this.reportedSuccessfulCapture) {
         this.reportedSuccessfulCapture = true;
         LOGGER.info("{}: captured {} entities into texture {} ({}x{})", this.framebufferName,
                 this.submittedEntityCount, extractColorTextureId(this.captureFramebuffer),
                 this.framebufferWidth, this.framebufferHeight);
      }
   }

   public void renderFramebuffer(Renderer2D renderer, int viewportWidth, int viewportHeight) {
      if (renderer != null && viewportWidth > 0 && viewportHeight > 0 && this.hasCapturedFrame()) {
         int textureId = extractColorTextureId(this.captureFramebuffer);
         if (textureId > 0) {
            renderer.drawPremultipliedRgbaTexture(textureId, 0.0F, 0.0F, viewportWidth, viewportHeight);
         }
      }
   }

   private void flushCaptureConsumers() {
      if (this.captureConsumers == null) return;

      this.captureConsumers.draw();
      if (this.captureEffectConsumers != null) {
         this.captureEffectConsumers.draw();
      }
      if (this.captureOutlineConsumers != null) {
         this.captureOutlineConsumers.draw();
      }
   }

   private boolean ensureRenderResources() {
      if (this.captureDispatcher != null && this.captureQueue != null && this.captureAllocator != null
              && this.captureConsumers != null && this.captureEffectAllocator != null
              && this.captureEffectConsumers != null && this.captureOutlineConsumers != null) {
         return true;
      }
      MinecraftClient client = MinecraftClient.getInstance();
      if (client == null) {
         return false;
      }
      try {
         if (this.captureAllocator == null) {
            this.captureAllocator = new BufferAllocator(CAPTURE_BUFFER_CAPACITY_BYTES);
         }
         if (this.captureConsumers == null) {

            SequencedMap<RenderLayer, BufferAllocator> layerBuffers = new LinkedHashMap<>();
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getEntitySolid());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getEntityCutout());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getItemTranslucentCull());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getBlockTranslucentCull());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getShieldPatterns());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getBeds());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getShulkerBoxes());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getSign());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getHangingSign());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, TexturedRenderLayers.getChest());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, RenderLayers.armorEntityGlint());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, RenderLayers.glint());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, RenderLayers.glintTranslucent());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, RenderLayers.entityGlint());
            this.addCaptureLayer(layerBuffers, this.captureLayerAllocators, RenderLayers.waterMask());
            this.captureConsumers = VertexConsumerProvider.immediate(layerBuffers, this.captureAllocator);
         }
         if (this.captureEffectAllocator == null) {
            this.captureEffectAllocator = new BufferAllocator(CAPTURE_BUFFER_CAPACITY_BYTES);
         }
         if (this.captureEffectConsumers == null) {
            SequencedMap<RenderLayer, BufferAllocator> effectLayerBuffers = new LinkedHashMap<>();
            for (RenderLayer layer : ModelBaker.BLOCK_DESTRUCTION_RENDER_LAYERS) {
               this.addCaptureLayer(effectLayerBuffers, this.captureEffectLayerAllocators, layer);
            }
            this.captureEffectConsumers = VertexConsumerProvider.immediate(
                    effectLayerBuffers, this.captureEffectAllocator);
         }
         if (this.captureOutlineConsumers == null) {
            this.captureOutlineConsumers = new OutlineVertexConsumerProvider();
         }
         if (this.captureQueue == null) {
            this.captureQueue = new OrderedRenderCommandQueueImpl();
         }
         if (this.captureDispatcher == null) {
            this.captureDispatcher = new RenderDispatcher(
                    this.captureQueue,
                    client.getBlockRenderManager(),
                    this.captureConsumers,
                    client.getAtlasManager(),

                    this.captureOutlineConsumers,
                    this.captureEffectConsumers,
                    client.textRenderer);
         }
         return true;
      } catch (RuntimeException var2) {
         LOGGER.warn("Failed to allocate capture render resources", var2);
         this.disposeRenderResources();
         return false;
      }
   }

   private void disposeRenderResources() {
      if (this.captureDispatcher != null) {
         try {
            this.captureDispatcher.close();
         } catch (RuntimeException ignored) {
         }
         this.captureDispatcher = null;
      }
      this.captureQueue = null;
      this.captureConsumers = null;
      this.captureEffectConsumers = null;
      this.captureOutlineConsumers = null;
      this.closeAllocators(this.captureLayerAllocators);
      this.closeAllocators(this.captureEffectLayerAllocators);
      if (this.captureAllocator != null) {
         try {
            this.captureAllocator.close();
         } catch (RuntimeException ignored) {
         }
         this.captureAllocator = null;
      }
      if (this.captureEffectAllocator != null) {
         try {
            this.captureEffectAllocator.close();
         } catch (RuntimeException ignored) {
         }
         this.captureEffectAllocator = null;
      }
   }

   private void addCaptureLayer(SequencedMap<RenderLayer, BufferAllocator> layerBuffers,
                                ArrayList<BufferAllocator> ownedAllocators, RenderLayer layer) {
      if (layer == null || layerBuffers.containsKey(layer)) {
         return;
      }
      BufferAllocator allocator = new BufferAllocator(Math.max(1, layer.getExpectedBufferSize()));
      layerBuffers.put(layer, allocator);
      ownedAllocators.add(allocator);
   }

   private void closeAllocators(ArrayList<BufferAllocator> allocators) {
      for (BufferAllocator allocator : allocators) {
         try {
            allocator.close();
         } catch (RuntimeException ignored) {
         }
      }
      allocators.clear();
   }

   private boolean ensureCaptureFramebuffer(int width, int height) {
      SimpleFramebuffer framebuffer = this.captureFramebuffer;
      if (framebuffer == null) {
         try {
            framebuffer = new SimpleFramebuffer(this.framebufferName, width, height, true);
            this.captureFramebuffer = framebuffer;
            this.framebufferWidth = width;
            this.framebufferHeight = height;
         } catch (RuntimeException var6) {
            LOGGER.warn("Failed to create capture framebuffer {}x{}", width, height, var6);
            this.captureFramebuffer = null;
            this.framebufferWidth = -1;
            this.framebufferHeight = -1;
            return false;
         }
      }

      if (this.framebufferWidth != width || this.framebufferHeight != height) {
         try {
            forgetFramebufferTextures(framebuffer);
            framebuffer.resize(width, height);
            this.framebufferWidth = width;
            this.framebufferHeight = height;
         } catch (RuntimeException var5) {
            LOGGER.warn("Failed to resize capture framebuffer to {}x{}", width, height, var5);
            this.deleteFramebuffer();
            this.framebufferWidth = -1;
            this.framebufferHeight = -1;
            return false;
         }
      }

      return hasColorAttachment(framebuffer);
   }

   private void deleteFramebuffer() {
      Framebuffer framebuffer = this.captureFramebuffer;
      if (framebuffer != null) {
         try {
            forgetFramebufferTextures(framebuffer);
            framebuffer.delete();
         } catch (RuntimeException var3) {
            LOGGER.warn("Failed to delete capture framebuffer", var3);
         }
         this.captureFramebuffer = null;
      }
   }

   private static void forgetFramebufferTextures(Framebuffer framebuffer) {
      if (framebuffer == null) return;
      if (framebuffer.getColorAttachment() instanceof GlTexture colorTexture) {
         GlState.forgetTexture2D(colorTexture.getGlId());
      }
      if (framebuffer.getDepthAttachment() instanceof GlTexture depthTexture) {
         GlState.forgetTexture2D(depthTexture.getGlId());
      }
   }

   private void resetFrameState() {
      this.frameAvailable = false;
      this.captureFrameActive = false;
      this.submittedThisFrame = false;
      this.submittedEntityCount = 0;
   }

   private static boolean hasColorAttachment(Framebuffer framebuffer) {
      if (framebuffer == null) {
         return false;
      }
      return framebuffer.getColorAttachment() instanceof GlTexture glTexture && glTexture.getGlId() > 0;
   }

   private static int extractColorTextureId(Framebuffer framebuffer) {
      if (framebuffer == null) {
         return 0;
      }
      return framebuffer.getColorAttachment() instanceof GlTexture glTexture ? glTexture.getGlId() : 0;
   }
}
