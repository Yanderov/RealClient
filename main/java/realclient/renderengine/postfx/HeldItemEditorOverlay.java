package realclient.renderengine.postfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;
import realclient.module.impl.visuals.ViewModelEditorController;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.pipeline.HeldItemMaskPipeline;
import realclient.renderengine.render.pipeline.HeldItemOutlinePipeline;
import realclient.utils.render.ColorUtil;

import java.nio.ByteBuffer;
import java.util.EnumMap;

public final class HeldItemEditorOverlay {
   private static final HeldItemEditorOverlay INSTANCE = new HeldItemEditorOverlay();

   private final MinecraftClient client = MinecraftClient.getInstance();
   private final EnumMap<Hand, GpuTexture> masks = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTextureView> maskViews = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTexture> beforeColors = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTexture> afterColors = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTexture> beforeDepths = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTexture> afterDepths = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTextureView> beforeColorViews = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTextureView> afterColorViews = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTextureView> beforeDepthViews = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, GpuTextureView> afterDepthViews = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, Boolean> ready = new EnumMap<>(Hand.class);
   private final EnumMap<Hand, Item> renderedItems = new EnumMap<>(Hand.class);

   private HeldItemMaskPipeline maskPipeline;
   private HeldItemOutlinePipeline outlinePipeline;
   private int width;
   private int height;
   private int readFramebuffer;
   private boolean frameActive;
   private Hand pendingHand;
   private Item pendingItem;

   private HeldItemEditorOverlay() {
      ready.put(Hand.MAIN_HAND, false);
      ready.put(Hand.OFF_HAND, false);
   }

   public static HeldItemEditorOverlay getInstance() {
      return INSTANCE;
   }

   public void beginFrame() {
      frameActive = ViewModelEditorController.isActive();
      pendingHand = null;
      pendingItem = null;
      ready.put(Hand.MAIN_HAND, false);
      ready.put(Hand.OFF_HAND, false);
      renderedItems.clear();
      if (!frameActive) return;

      Framebuffer framebuffer = client.getFramebuffer();
      if (framebuffer == null || framebuffer.getColorAttachment() == null) {
         frameActive = false;
         return;
      }
      int frameWidth = framebuffer.textureWidth;
      int frameHeight = framebuffer.textureHeight;
      if (frameWidth <= 0 || frameHeight <= 0) {
         frameActive = false;
         return;
      }
      ensure(frameWidth, frameHeight);
   }

   public void beginItem(Hand hand, ItemStack stack) {
      if (hand == null || stack == null || stack.isEmpty()) return;
      if (!frameActive || pendingHand != null) return;
      ensureHandResources(hand);

      flushVanillaQueue();
      copyMainFramebuffer(beforeColors.get(hand), beforeDepths.get(hand));
      pendingHand = hand;
      pendingItem = stack.getItem();
   }

   public void finishItem(Hand hand) {
      if (!frameActive || pendingHand != hand) {
         return;
      }
      flushVanillaQueue();
      copyMainFramebuffer(afterColors.get(hand), afterDepths.get(hand));

      GpuTexture maskTexture = masks.get(hand);
      if (maskTexture != null) {
         maskPipeline.render(maskTexture, beforeColors.get(hand), afterColors.get(hand),
                 beforeDepths.get(hand), afterDepths.get(hand), width, height);
         ready.put(hand, true);
         renderedItems.put(hand, pendingItem);
      }
      pendingHand = null;
      pendingItem = null;
   }

   public void finishFrame() {
      pendingHand = null;
      pendingItem = null;
      if (!frameActive) return;
      frameActive = false;

   }

   public void renderOverlay() {
      if (!ViewModelEditorController.isActive()) return;

      Hand selected = ViewModelEditorController.getSelectedHand();
      Hand hovered = ViewModelEditorController.getHoveredHand();

      if (hovered != null && hovered != selected && isReady(hovered)) {
         renderOutline(hovered, 0.82F, false);
      }
      if (selected != null && isReady(selected)) {
         renderOutline(selected, 1.0F, true);
      }
   }

   private void renderOutline(Hand hand, float strength, boolean selected) {
      GpuTexture maskTexture = masks.get(hand);
      Framebuffer framebuffer = client.getFramebuffer();
      if (maskTexture == null || framebuffer == null || framebuffer.getColorAttachment() == null) return;
      outlinePipeline.render(framebuffer.getColorAttachment(), maskTexture, width, height,
              ColorUtil.theme(255), ViewModelEditorController.getSelectionPulse(), strength, selected);
   }

   public Hand pickHand(double guiX, double guiY, Hand preferred) {
      boolean offHandHit = hitTest(Hand.OFF_HAND, guiX, guiY);
      boolean mainHandHit = hitTest(Hand.MAIN_HAND, guiX, guiY);

      if (offHandHit) return Hand.OFF_HAND;
      if (mainHandHit) return Hand.MAIN_HAND;
      return ViewModelEditorController.pickProjectedHand(guiX, guiY, preferred);
   }

   public boolean isReady(Hand hand) {
      return hand != null && Boolean.TRUE.equals(ready.get(hand)) && maskViews.get(hand) != null;
   }

   public Item getRenderedItem(Hand hand) {
      return renderedItems.get(hand);
   }

   public boolean hitTest(Hand hand, double guiX, double guiY) {
      if (!isReady(hand) || width <= 0 || height <= 0) return false;
      GpuTexture mask = masks.get(hand);
      if (!(mask instanceof GlTexture glTexture) || glTexture.getGlId() <= 0) return false;

      int scaledWidth = client.getWindow().getScaledWidth();
      int scaledHeight = client.getWindow().getScaledHeight();
      if (scaledWidth <= 0 || scaledHeight <= 0
              || guiX < 0.0 || guiY < 0.0 || guiX >= scaledWidth || guiY >= scaledHeight) return false;
      int pixelX = Math.max(0, Math.min(width - 1,
              (int) Math.floor(guiX * width / scaledWidth)));
      int pixelY = Math.max(0, Math.min(height - 1,
              (int) Math.floor((scaledHeight - 1.0 - guiY) * height / scaledHeight)));
      int radiusX = Math.max(1, (int) Math.ceil(3.0 * width / scaledWidth));
      int radiusY = Math.max(1, (int) Math.ceil(3.0 * height / scaledHeight));
      int minX = Math.max(0, pixelX - radiusX);
      int minY = Math.max(0, pixelY - radiusY);
      int maxX = Math.min(width - 1, pixelX + radiusX);
      int maxY = Math.min(height - 1, pixelY + radiusY);
      int readWidth = maxX - minX + 1;
      int readHeight = maxY - minY + 1;

      GlState.Snapshot snapshot = GlState.push();
      try (MemoryStack memory = MemoryStack.stackPush()) {
         if (readFramebuffer == 0) readFramebuffer = GL30.glGenFramebuffers();
         GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
         GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                 GL11.GL_TEXTURE_2D, glTexture.getGlId(), 0);
         if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            return false;
         }
         GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
         int previousPackAlignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
         try {
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            ByteBuffer pixels = memory.malloc(readWidth * readHeight);
            GL11.glReadPixels(minX, minY, readWidth, readHeight,
                    GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, pixels);
            for (int index = 0; index < readWidth * readHeight; index++) {
               if ((pixels.get(index) & 0xFF) >= 96) return true;
            }
            return false;
         } finally {
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, previousPackAlignment);
         }
      } finally {
         GlState.pop(snapshot);
      }
   }

   public void invalidate() {
      frameActive = false;
      pendingHand = null;
      pendingItem = null;
      ready.put(Hand.MAIN_HAND, false);
      ready.put(Hand.OFF_HAND, false);
      renderedItems.clear();
      closeTextures();
      if (readFramebuffer != 0) {
         GL30.glDeleteFramebuffers(readFramebuffer);
         readFramebuffer = 0;
      }
      if (maskPipeline != null) maskPipeline.close();
      if (outlinePipeline != null) outlinePipeline.close();
      maskPipeline = null;
      outlinePipeline = null;
   }

   private void flushVanillaQueue() {
      client.gameRenderer.getEntityRenderDispatcher().render();
      client.getBufferBuilders().getEntityVertexConsumers().draw();
   }

   private void copyMainFramebuffer(GpuTexture colorTarget, GpuTexture depthTarget) {
      Framebuffer framebuffer = client.getFramebuffer();
      if (framebuffer == null || framebuffer.getColorAttachment() == null || colorTarget == null) return;
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      encoder.copyTextureToTexture(framebuffer.getColorAttachment(), colorTarget,
              0, 0, 0, 0, 0, width, height);
      if (framebuffer.getDepthAttachment() != null && depthTarget != null) {
         encoder.copyTextureToTexture(framebuffer.getDepthAttachment(), depthTarget,
                 0, 0, 0, 0, 0, width, height);
      }
   }

   private void ensure(int newWidth, int newHeight) {
      if (newWidth == width && newHeight == height && width > 0) return;
      closeTextures();
      width = newWidth;
      height = newHeight;
      if (maskPipeline == null) maskPipeline = new HeldItemMaskPipeline();
      if (outlinePipeline == null) outlinePipeline = new HeldItemOutlinePipeline();

   }

   private void ensureHandResources(Hand hand) {
      if (beforeColors.containsKey(hand)) return;
      String key = "held_item_editor_" + hand.name().toLowerCase();
      GpuTexture beforeColor = texture(key + "_before_color", TextureFormat.RGBA8);
      GpuTexture afterColor = texture(key + "_after_color", TextureFormat.RGBA8);
      GpuTexture beforeDepth = texture(key + "_before_depth", TextureFormat.DEPTH32);
      GpuTexture afterDepth = texture(key + "_after_depth", TextureFormat.DEPTH32);
      beforeColors.put(hand, beforeColor);
      afterColors.put(hand, afterColor);
      beforeDepths.put(hand, beforeDepth);
      afterDepths.put(hand, afterDepth);
      beforeColorViews.put(hand, view(beforeColor));
      afterColorViews.put(hand, view(afterColor));
      beforeDepthViews.put(hand, view(beforeDepth));
      afterDepthViews.put(hand, view(afterDepth));

      GpuTexture mask = texture(key + "_mask", TextureFormat.RGBA8);
      masks.put(hand, mask);
      maskViews.put(hand, view(mask));
   }

   private GpuTexture texture(String name, TextureFormat format) {
      return RenderSystem.getDevice().createTexture(() -> "realclient:" + name,
              GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING
                      | GpuTexture.USAGE_RENDER_ATTACHMENT,
              format, width, height, 1, 1);
   }

   private GpuTextureView view(GpuTexture texture) {
      return RenderSystem.getDevice().createTextureView(texture);
   }

   private void closeTextures() {
      closeViews(beforeColorViews); closeTextures(beforeColors);
      closeViews(afterColorViews); closeTextures(afterColors);
      closeViews(beforeDepthViews); closeTextures(beforeDepths);
      closeViews(afterDepthViews); closeTextures(afterDepths);
      for (GpuTextureView view : maskViews.values()) close(view);
      for (GpuTexture texture : masks.values()) close(texture);
      maskViews.clear();
      masks.clear();
      width = 0;
      height = 0;
   }

   private void closeViews(EnumMap<Hand, GpuTextureView> resources) {
      for (GpuTextureView resource : resources.values()) close(resource);
      resources.clear();
   }

   private void closeTextures(EnumMap<Hand, GpuTexture> resources) {
      for (GpuTexture resource : resources.values()) close(resource);
      resources.clear();
   }

   private void close(AutoCloseable resource) {
      try {
         if (resource != null) resource.close();
      } catch (Exception ignored) {
      }
   }
}
