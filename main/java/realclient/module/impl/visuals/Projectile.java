package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.FrameEntityIndex;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.other.Mathf;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontRegistry;

@IModule(name = "Projectile", description = "Траектория снарядов", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Projectile extends Module {

   private static final Identifier BLOOM_TEXTURE = Identifier.of("realclient", "textures/world/dashbloom.png");
   private static final ItemStack PEARL_ICON = new ItemStack(Items.ENDER_PEARL);
   private static final ItemStack TRIDENT_ICON = new ItemStack(Items.TRIDENT);
   private static final ItemStack ARROW_ICON = new ItemStack(Items.ARROW);

   private static final RenderPipeline BLOOM_PIPELINE = RenderPipelines.register(
         RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
               .withLocation(Identifier.of("realclient", "projectile_bloom"))
               .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
               .withCull(false)
               .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
               .withDepthWrite(false)
               .withBlend(BlendFunction.LIGHTNING)
               .build());
   private static final RenderLayer BLOOM_LAYER = RenderLayer.of(
         "projectile_bloom",
         RenderSetup.builder(BLOOM_PIPELINE)
               .expectedBufferSize(262144)
               .translucent()
               .texture("Sampler0", BLOOM_TEXTURE)
               .build());

   // Continuous trajectory lines (replacing the old per-sample bloom dots).
   private static final RenderPipeline LINE_PIPELINE = RenderPipelines.register(
         RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
               .withLocation(Identifier.of("realclient", "projectile_line"))
               .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINES)
               .withCull(false)
               .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
               .withDepthWrite(false)
               .withBlend(BlendFunction.TRANSLUCENT)
               .build());
   private static final RenderLayer LINE_LAYER = RenderLayer.of(
         "projectile_line",
         RenderSetup.builder(LINE_PIPELINE)
               .expectedBufferSize(262144)
               .translucent()
               .build());

   private final HueSetting trajectoryColor = new HueSetting("Цвет траектории", 66.0F, 0.85F, 1.0F);
   private final SliderSetting size = new SliderSetting("Размер", 1.2F, 0.6F, 2.4F, 0.1F, false);
   private final BooleanSetting glow = new BooleanSetting("Свечение", true);
   private final SliderSetting thickness = new SliderSetting("Толщина", 1.0F, 0.3F, 3.0F, 0.1F, false);
   private final BooleanSetting pearls = new BooleanSetting("Жемчуг", true);
   private final BooleanSetting arrows = new BooleanSetting("Стрелы", true);
   private final BooleanSetting tridents = new BooleanSetting("Трезубец", true);
   private final BooleanSetting items = new BooleanSetting("Падающие предметы", true);

   private final List<ImpactPoint> impactPoints = new ArrayList<>();
   private final List<ImpactPoint> impactPointPool = new ArrayList<>();
   private final List<Vec3d> trajectoryPoints = new ArrayList<>(301);
   private final HashSet<Integer> aliveEntityIds = new HashSet<>();
   private final java.util.Map<Integer, Anim> animations = new java.util.HashMap<>();
   private final Map<Integer, UseMarker> useMarkers = new java.util.HashMap<>();
   private final Matrix4f lastProjectionMatrix = new Matrix4f();
   private final Quaternionf lastCameraRotation = new Quaternionf();
   private final Quaternionf inverseCameraRotation = new Quaternionf();
   private final Matrix4f billboardMatrix = new Matrix4f();
   private final Vector3f projectionPosition = new Vector3f();
   private final Vector4f projectionClip = new Vector4f();
   private final Vector3f screenPosition = new Vector3f();
   private final Vector3f markerTopScreen = new Vector3f();
   private final Vector3f markerBottomScreen = new Vector3f();
   private final BlockPos.Mutable simulationBlockPos = new BlockPos.Mutable();
   private Vec3d lastCameraPos = Vec3d.ZERO;
   private float lastTickDelta;
   private boolean hasMatrices;

   private BufferAllocator allocator;
   private Immediate immediate;

   public Projectile() {
      this.addSettings(new Setting[]{this.trajectoryColor, this.size, this.glow, this.thickness,
            this.pearls, this.arrows, this.tridents, this.items});
   }

   @EventInit
   public void onRender3D(EventRender3D event) {
      if (mc.world == null || mc.player == null) return;

      impactPoints.clear();
      hasMatrices = true;
      lastProjectionMatrix.set(event.projectionMatrixView());
      lastCameraPos = event.getCameraPos();
      lastCameraRotation.set(event.cameraRotationView());
      lastTickDelta = event.getTickDelta();

      MatrixStack matrices = event.getMatrixStack();
      Camera camera = mc.gameRenderer.getCamera();
      Vec3d cameraPos = camera.getCameraPos();
      Quaternionf cameraRotation = camera.getRotation();
      float tickDelta = event.getTickDelta();

      if (allocator == null) {
         allocator = new BufferAllocator(262144);
         immediate = VertexConsumerProvider.immediate(allocator);
      }

      try {
         Box searchBox = mc.player.getBoundingBox().expand(128.0D);
         float visualScale = size.get().floatValue();
         float quadSize = visualScale * 0.2F * thickness.get().floatValue();
         VertexConsumer buffer = null;

         matrices.push();
         try {
            matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
            Matrix4f worldMatrix = matrices.peek().getPositionMatrix();

            for (Entity entity : FrameEntityIndex.entities(mc.world)) {
               if (!entity.isAlive() || !searchBox.intersects(entity.getBoundingBox())) continue;
               ProjectileType type = this.classify(entity);
               if (type == null || this.hasLanded(entity)) continue;

               List<Vec3d> points = simulate(entity, type, tickDelta);
               if (points.size() < 2) continue;

               float seconds = (points.size() - 1) / 20.0F;
               Vec3d endPos = points.get(points.size() - 1);
               if (!(entity instanceof ItemEntity)) {
                  ImpactPoint impact = obtainImpactPoint(impactPoints.size());
                  impact.set(endPos, seconds, this.iconFor(entity, type), entity.getId());
                  impactPoints.add(impact);
               }
               // Continuous segmented line along the whole trajectory, fading with distance.
               VertexConsumer lines = immediate.getBuffer(LINE_LAYER);
               int baseColor = ColorUtil.themed(this.trajectoryColor);
               int baseR = (baseColor >> 16) & 0xFF;
               int baseG = (baseColor >> 8) & 0xFF;
               int baseB = baseColor & 0xFF;
               int baseA = (baseColor >> 24) & 0xFF;
               int segments = points.size() - 1;
               for (int i = 0; i < segments; i++) {
                  Vec3d startPos = points.get(i);
                  Vec3d endPos2 = points.get(i + 1);
                  float f0 = segments <= 1 ? 0.0F : i / (float) segments;
                  float f1 = segments <= 1 ? 1.0F : (i + 1) / (float) segments;
                  int a0 = Math.round(baseA * (1.0F - 0.75F * f0));
                  int a1 = Math.round(baseA * (1.0F - 0.75F * f1));
                  lines.vertex(worldMatrix, (float) startPos.x, (float) startPos.y, (float) startPos.z)
                        .color(baseR / 255.0F, baseG / 255.0F, baseB / 255.0F, a0 / 255.0F);
                  lines.vertex(worldMatrix, (float) endPos2.x, (float) endPos2.y, (float) endPos2.z)
                        .color(baseR / 255.0F, baseG / 255.0F, baseB / 255.0F, a1 / 255.0F);
               }

               // One soft bloom at the landing point instead of hundreds of dots along the path.
               if (glow.get()) {
                  if (buffer == null) {
                     buffer = immediate.getBuffer(BLOOM_LAYER);
                  }
                  float glowSize = visualScale * 0.35F * thickness.get().floatValue();
                  billboardMatrix.set(worldMatrix)
                        .translate((float) endPos.x, (float) endPos.y, (float) endPos.z)
                        .rotate(cameraRotation);
                  addBloomQuad(buffer, billboardMatrix,
                        -glowSize, -glowSize, glowSize * 2.0F, glowSize * 2.0F,
                        baseR, baseG, baseB, Math.round(baseA * 0.75F));
               }
            }
         } finally {
            matrices.pop();
         }

         immediate.draw();
      } catch (Exception e) {
         resetBuffer();
      }
   }

   @EventInit
   public void onRender2D(EventScreen event) {
      if (!hasMatrices || mc.player == null) return;

      Renderer2D renderer = event.renderer();
      float guiScale = (float) Mathf.getScaleFactor();
      float visualScale = size.get().floatValue();
      long now = System.currentTimeMillis();

      this.aliveEntityIds.clear();
      for (ImpactPoint impact : impactPoints) {
         this.aliveEntityIds.add(impact.entityId);
      }

      java.util.Iterator<java.util.Map.Entry<Integer, Anim>> it = animations.entrySet().iterator();
      while (it.hasNext()) {
         java.util.Map.Entry<Integer, Anim> entry = it.next();
         Anim anim = entry.getValue();
         boolean present = this.aliveEntityIds.contains(entry.getKey());
         anim.update(now, present);
         if (!present && anim.value <= 0.001F) {
            it.remove();
         }
      }

      for (ImpactPoint impact : impactPoints) {
         Anim anim = animations.computeIfAbsent(impact.entityId, k -> new Anim(now));
         float progress = anim.value;
         if (progress <= 0.001F) continue;

         anim.smooth(impact.pos, now);
         if (!worldToScreen(anim.smoothX, anim.smoothY, anim.smoothZ, this.screenPosition)) continue;

         float alpha = MathHelper.clamp(progress, 0.0F, 1.0F);

         boolean hasIcon = impact.icon != null && !impact.icon.isEmpty();

         float cx = this.screenPosition.x;
         float cy = this.screenPosition.y;
         float radius = 9.0F * guiScale * visualScale;

         int circleAlpha = (int) (100 * alpha);
         renderer.blur(cx - radius, cy - radius, radius * 2.0f, radius * 2.0f, 10, 25, alpha);
         renderer.rect(cx - radius, cy - radius, radius * 2.0f, radius * 2.0f, 25, ColorUtil.getColor(0, 0, 0, circleAlpha));

         if (hasIcon) {
            float iconSize = 12 * guiScale * visualScale;
            DrawContextDraw(event, impact.icon, cx - 0.5f, cy - 0.5f, iconSize, guiScale, alpha);
         }

         String text = formatOneDecimal(impact.seconds) + " сек";
         float textSize = 24 * visualScale;
         float textWidth = renderer.measureText(FontRegistry.SF_MEDIUM, text, textSize).width;
         float textX = cx - textWidth / 2.0F;
         float textY = cy + radius + 6.5f * guiScale * visualScale;
         int textColor = ColorUtil.replAlpha(-1, (int) (255 * alpha));
         renderer.text(FontRegistry.SF_MEDIUM, textX, textY, textSize, text, textColor);
      }

      this.renderPlayerUseMarkers(event, renderer, guiScale, visualScale, now);
   }

   private void renderPlayerUseMarkers(EventScreen event, Renderer2D renderer, float guiScale, float visualScale, long now) {
      if (mc.world == null) return;

      for (UseMarker marker : this.useMarkers.values()) {
         marker.seenThisFrame = false;
      }

      for (PlayerEntity player : realclient.renderengine.FrameEntityIndex.players(mc.world)) {
         if (player == mc.player || !player.isAlive() || player.isSpectator()
               || player.squaredDistanceTo(mc.player) > 128.0D * 128.0D
               || !player.isUsingItem()) {
            continue;
         }

         ItemStack activeStack = player.getActiveItem();
         if (activeStack.isEmpty()) continue;

         int duration = markerUseDuration(player, activeStack);

         float usedTicks = player.getItemUseTime() + this.lastTickDelta;
         float useProgress = MathHelper.clamp(usedTicks / duration, 0.0F, 1.0F);
         double x = MathHelper.lerp(this.lastTickDelta, player.lastX, player.getX());
         double y = MathHelper.lerp(this.lastTickDelta, player.lastY, player.getY())
               + 1.15D;
         double z = MathHelper.lerp(this.lastTickDelta, player.lastZ, player.getZ());

         UseMarker marker = this.useMarkers.computeIfAbsent(player.getId(), key -> new UseMarker(now));
         marker.capture(new Vec3d(x, y, z), activeStack, useProgress, now);
      }

      Iterator<Map.Entry<Integer, UseMarker>> iterator = this.useMarkers.entrySet().iterator();
      while (iterator.hasNext()) {
         UseMarker marker = iterator.next().getValue();
         marker.update(now);
         if (!marker.isVisible(now) && marker.alpha <= 0.001F) {
            iterator.remove();
            continue;
         }
         if (marker.alpha <= 0.001F || marker.stack.isEmpty()) continue;

         float markerPadding = 23.0F * guiScale * visualScale;
         if (!worldToScreenVisible(marker.position.x, marker.position.y, marker.position.z,
               markerPadding, this.screenPosition)) {
            continue;
         }

         float projectedEntityHeight = projectedMarkerEntityHeight(marker.position);
         drawUseMarker(event, renderer, marker, guiScale, visualScale, projectedEntityHeight);
      }
   }

   private void drawUseMarker(EventScreen event, Renderer2D renderer, UseMarker marker,
                              float guiScale, float visualScale, float projectedEntityHeight) {
      float alpha = MathHelper.clamp(marker.alpha, 0.0F, 1.0F);
      float cx = Math.round(this.screenPosition.x * 2.0F) * 0.5F;
      float cy = Math.round(this.screenPosition.y * 2.0F) * 0.5F;
      float fallbackRadius = 11.5F * guiScale * visualScale;
      float minRadius = 7.0F * guiScale * visualScale;
      float maxRadius = 16.0F * guiScale * visualScale;
      float radius = projectedEntityHeight > 0.0F
            ? MathHelper.clamp(projectedEntityHeight * 0.09F * visualScale, minRadius, maxRadius)
            : fallbackRadius;
      float relativeScale = radius / Math.max(fallbackRadius, 0.001F);
      float ringRadius = radius + 2.25F * guiScale * visualScale * relativeScale;
      float thickness = Math.max(1.25F, 2.0F * guiScale * visualScale * relativeScale);

      int theme = Renderer2D.ColorUtil.getClientColor();
      int background = ColorUtil.getColor(10, 11, 15, (int) (188.0F * alpha));
      int ringBackground = ColorUtil.getColor(255, 255, 255, (int) (48.0F * alpha));
      int progressStart = ColorUtil.replAlpha(theme, (int) (235.0F * alpha));
      int progressEnd = brighten(theme, 0.55F, (int) (245.0F * alpha));

      renderer.blur(cx - radius, cy - radius, radius * 2.0F, radius * 2.0F,
            Math.max(8.0F, radius * 0.75F), 24, alpha);
      renderer.circle(cx, cy, radius, 0.0F, 1.0F, background);
      drawContinuousArc(renderer, cx, cy, ringRadius, thickness,
            0.0F, 360.0F, ringBackground, ringBackground);

      float progress = MathHelper.clamp(marker.progress, 0.0F, 1.0F);
      if (progress > 0.002F) {
         drawGradientProgressArc(renderer, cx, cy, ringRadius, thickness,
               progress, progressStart, progressEnd);
      }

      float iconSize = 16.0F * guiScale * visualScale * relativeScale;
      DrawContextDraw(event, marker.stack, cx, cy, iconSize, guiScale, alpha);
   }

   private float projectedMarkerEntityHeight(Vec3d markerPosition) {

      boolean hasBottom = worldToScreen(markerPosition.x, markerPosition.y - 1.05D,
            markerPosition.z, this.markerBottomScreen);
      boolean hasTop = worldToScreen(markerPosition.x, markerPosition.y + 0.65D,
            markerPosition.z, this.markerTopScreen);
      if (!hasBottom || !hasTop) return 0.0F;
      return Math.abs(this.markerBottomScreen.y - this.markerTopScreen.y);
   }

   private static int markerUseDuration(PlayerEntity player, ItemStack stack) {
      int duration = stack.getMaxUseTime(player);
      UseAction action = stack.getUseAction();
      if (action == UseAction.BOW) return 20;
      if (action == UseAction.CROSSBOW) return 25;
      if (action == UseAction.SPEAR) return 10;
      if (action == UseAction.BLOCK) return 20;
      if (action == UseAction.BRUSH) return 10;
      return duration > 0 && duration <= 200 ? duration : 40;
   }

   private static void drawGradientProgressArc(Renderer2D renderer, float cx, float cy,
                                               float radius, float thickness, float progress,
                                               int startColor, int endColor) {
      float span = Math.max(0.5F, 360.0F * MathHelper.clamp(progress, 0.0F, 1.0F));
      drawContinuousArc(renderer, cx, cy, radius, thickness,
            -90.0F, span, startColor, endColor);
   }

   private static void drawContinuousArc(Renderer2D renderer, float cx, float cy,
                                         float radius, float thickness, float startDeg,
                                         float spanDeg, int startColor, int endColor) {
      float capRadius = Math.max(0.75F, thickness * 0.55F);
      float arcLength = (float) (Math.toRadians(spanDeg) * radius);
      float pointSpacing = Math.max(0.75F, capRadius * 0.62F);
      int points = Math.max(2, Math.min(180, (int) Math.ceil(arcLength / pointSpacing) + 1));

      for (int i = 0; i < points; i++) {
         float progressAlongArc = i / (float) (points - 1);
         int color = ColorUtil.interpolate(startColor, endColor, progressAlongArc);
         drawArcCap(renderer, cx, cy, radius,
               startDeg + spanDeg * progressAlongArc, capRadius, color);
      }
   }

   private static void drawArcCap(Renderer2D renderer, float cx, float cy, float radius,
                                  float angleDeg, float capRadius, int color) {
      double angle = Math.toRadians(angleDeg);
      float x = cx + (float) Math.cos(angle) * radius;
      float y = cy + (float) Math.sin(angle) * radius;
      renderer.circle(x, y, capRadius, 0.0F, 1.0F, color);
   }

   private void DrawContextDraw(EventScreen event, ItemStack stack, float cx, float cy, float iconSize, float guiScale, float alpha) {
      net.minecraft.client.gui.DrawContext ctx = event.drawContext();
      if (ctx == null) return;

      float scaledCx = cx / guiScale;
      float scaledCy = cy / guiScale;

      float itemScale = (iconSize / guiScale) / 16.0F;

      ctx.getMatrices().pushMatrix();
      ctx.getMatrices().translate(scaledCx, scaledCy);
      ctx.getMatrices().scale(itemScale, itemScale);
      ctx.drawItem(stack, -8, -8);
      ctx.getMatrices().popMatrix();
   }

   @Override
   public void onDisable() {
      impactPoints.clear();
      impactPointPool.clear();
      trajectoryPoints.clear();
      aliveEntityIds.clear();
      animations.clear();
      useMarkers.clear();
      hasMatrices = false;
      resetBuffer();
      super.onDisable();
   }

   private void resetBuffer() {
      if (allocator != null) {
         try {
            allocator.close();
         } catch (Exception ignored) {
         }
         allocator = null;
         immediate = null;
      }
   }

   private boolean hasLanded(Entity entity) {
      if (entity.isOnGround()) {
         return true;
      }

      return entity.getVelocity().lengthSquared() < 1.0E-4;
   }

   private ProjectileType classify(Entity entity) {
      if (entity instanceof EnderPearlEntity) {
         return pearls.get() ? ProjectileType.PEARL : null;
      }
      if (entity instanceof net.minecraft.entity.projectile.TridentEntity) {
         return tridents.get() ? ProjectileType.PROJECTILE : null;
      }
      if (entity instanceof PersistentProjectileEntity) {
         return arrows.get() ? ProjectileType.PROJECTILE : null;
      }
      if (entity instanceof ItemEntity) {
         return items.get() ? ProjectileType.ITEM : null;
      }
      return null;
   }

   private ItemStack iconFor(Entity entity, ProjectileType type) {
      if (entity instanceof ItemEntity itemEntity) {
         return itemEntity.getStack();
      }
      if (type == ProjectileType.PEARL) {
         return PEARL_ICON;
      }
      if (entity instanceof net.minecraft.entity.projectile.TridentEntity) {
         return TRIDENT_ICON;
      }
      return ARROW_ICON;
   }

   private static void addBloomQuad(VertexConsumer buffer, Matrix4f matrix, float x, float y, float w, float h, int r, int g, int b, int a) {
      float x2 = x + w;
      float y2 = y + h;
      buffer.vertex(matrix, x, y, 0).texture(0, 0).color(r, g, b, a);
      buffer.vertex(matrix, x, y2, 0).texture(0, 1).color(r, g, b, a);
      buffer.vertex(matrix, x2, y2, 0).texture(1, 1).color(r, g, b, a);
      buffer.vertex(matrix, x2, y, 0).texture(1, 0).color(r, g, b, a);
   }

   private static int brighten(int color, float amount, int alpha) {
      float clamped = MathHelper.clamp(amount, 0.0F, 1.0F);
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      r = Math.round(MathHelper.lerp(clamped, r, 255));
      g = Math.round(MathHelper.lerp(clamped, g, 255));
      b = Math.round(MathHelper.lerp(clamped, b, 255));
      return ColorUtil.getColor(r, g, b, alpha);
   }

   private boolean worldToScreen(double worldX, double worldY, double worldZ, Vector3f destination) {
      if (mc == null || mc.getWindow() == null) return false;

      this.projectionPosition.set(
            (float) (worldX - lastCameraPos.x),
            (float) (worldY - lastCameraPos.y),
            (float) (worldZ - lastCameraPos.z));

      this.inverseCameraRotation.set(lastCameraRotation).conjugate();
      this.projectionPosition.rotate(this.inverseCameraRotation);

      this.projectionClip.set(this.projectionPosition.x, this.projectionPosition.y, this.projectionPosition.z, 1.0F);
      lastProjectionMatrix.transform(this.projectionClip);

      float w = this.projectionClip.w;
      if (w <= 0.00001F) return false;

      float ndcX = this.projectionClip.x / w;
      float ndcY = this.projectionClip.y / w;
      float ndcZ = this.projectionClip.z / w;

      float scaledWidth = mc.getWindow().getScaledWidth();
      float scaledHeight = mc.getWindow().getScaledHeight();
      float screenX = (ndcX * 0.5F + 0.5F) * scaledWidth;
      float screenY = (1.0F - (ndcY * 0.5F + 0.5F)) * scaledHeight;

      if (Float.isNaN(screenX) || Float.isNaN(screenY) || Float.isInfinite(screenX) || Float.isInfinite(screenY)) {
         return false;
      }
      if (screenX < -400 || screenY < -400 || screenX > scaledWidth + 400 || screenY > scaledHeight + 400) {
         return false;
      }

      float guiScale = (float) Mathf.getScaleFactor();
      destination.set(screenX * guiScale, screenY * guiScale, ndcZ);
      return true;
   }

   private boolean worldToScreenVisible(double worldX, double worldY, double worldZ,
                                        float padding, Vector3f destination) {
      if (mc == null || mc.getWindow() == null) return false;

      this.projectionPosition.set(
            (float) (worldX - lastCameraPos.x),
            (float) (worldY - lastCameraPos.y),
            (float) (worldZ - lastCameraPos.z));
      this.inverseCameraRotation.set(lastCameraRotation).conjugate();
      this.projectionPosition.rotate(this.inverseCameraRotation);
      this.projectionClip.set(this.projectionPosition.x, this.projectionPosition.y,
            this.projectionPosition.z, 1.0F);
      lastProjectionMatrix.transform(this.projectionClip);

      float w = this.projectionClip.w;
      if (w <= 0.00001F) return false;

      float ndcX = this.projectionClip.x / w;
      float ndcY = this.projectionClip.y / w;
      float ndcZ = this.projectionClip.z / w;
      float scaledWidth = mc.getWindow().getScaledWidth();
      float scaledHeight = mc.getWindow().getScaledHeight();
      float screenX = (ndcX * 0.5F + 0.5F) * scaledWidth;
      float screenY = (1.0F - (ndcY * 0.5F + 0.5F)) * scaledHeight;
      if (!Float.isFinite(screenX) || !Float.isFinite(screenY)) return false;

      float guiScale = (float) Mathf.getScaleFactor();
      float logicalPadding = padding / Math.max(guiScale, 0.001F);
      float minX = Math.min(logicalPadding, scaledWidth * 0.5F);
      float minY = Math.min(logicalPadding, scaledHeight * 0.5F);
      if (ndcZ < -1.0F || ndcZ > 1.0F
            || screenX < minX || screenX > scaledWidth - minX
            || screenY < minY || screenY > scaledHeight - minY) {
         return false;
      }

      destination.set(screenX * guiScale, screenY * guiScale, ndcZ);
      return true;
   }

   private String formatOneDecimal(float value) {
      int scaled = Math.round(value * 10.0F);
      return (scaled / 10) + "." + Math.abs(scaled % 10);
   }

   private List<Vec3d> simulate(Entity entity, ProjectileType type, float tickDelta) {
      this.trajectoryPoints.clear();
      Vec3d pos = new Vec3d(
            MathHelper.lerp(tickDelta, entity.lastX, entity.getX()),
            MathHelper.lerp(tickDelta, entity.lastY, entity.getY()),
            MathHelper.lerp(tickDelta, entity.lastZ, entity.getZ()));

      Vec3d motion = entity.getVelocity();
      this.trajectoryPoints.add(pos);

      if (motion.lengthSquared() < 1.0E-6) {
         return this.trajectoryPoints;
      }

      double velocityX = motion.x;
      double velocityY = motion.y;
      double velocityZ = motion.z;

      double gravity = type.gravity;
      double airDrag = type.airDrag;
      double waterDrag = type.waterDrag;

      for (int i = 0; i < 300; i++) {
         Vec3d lastPos = pos;
         Vec3d nextPos = pos.add(velocityX, velocityY, velocityZ);

         BlockHitResult hit = mc.world.raycast(new RaycastContext(
               lastPos,
               nextPos,
               RaycastContext.ShapeType.COLLIDER,
               RaycastContext.FluidHandling.NONE,
               mc.player));

         if (hit.getType() == HitResult.Type.BLOCK) {
            this.trajectoryPoints.add(hit.getPos());
            break;
         }

         this.trajectoryPoints.add(nextPos);
         pos = nextPos;

         this.simulationBlockPos.set(MathHelper.floor(pos.x), MathHelper.floor(pos.y), MathHelper.floor(pos.z));
         boolean inWater = mc.world.getBlockState(this.simulationBlockPos).isOf(Blocks.WATER);
         double drag = inWater ? waterDrag : airDrag;
         velocityX *= drag;
         velocityY = velocityY * drag - gravity;
         velocityZ *= drag;

         if (type == ProjectileType.ITEM && Math.abs(velocityY) < 1.0E-3
               && velocityX * velocityX + velocityZ * velocityZ < 1.0E-4) {
            break;
         }

         if (pos.y <= mc.world.getBottomY()) break;
      }

      return this.trajectoryPoints;
   }

   private ImpactPoint obtainImpactPoint(int index) {
      if (index == this.impactPointPool.size()) this.impactPointPool.add(new ImpactPoint());
      return this.impactPointPool.get(index);
   }

   private static final class ImpactPoint {
      private Vec3d pos;
      private float seconds;
      private ItemStack icon;
      private int entityId;

      private void set(Vec3d pos, float seconds, ItemStack icon, int entityId) {
         this.pos = pos;
         this.seconds = seconds;
         this.icon = icon;
         this.entityId = entityId;
      }
   }

   private static final class Anim {
      private static final float SPEED = 0.004F;
      private float value;
      private long lastTime;
      private long lastSmoothTime;
      private double smoothX;
      private double smoothY;
      private double smoothZ;
      private boolean hasSmoothPosition;

      private Anim(long now) {
         this.value = 0.0F;
         this.lastTime = now;
         this.lastSmoothTime = now;
         this.hasSmoothPosition = false;
      }

      private void update(long now, boolean appearing) {
         float dt = Math.max(0.0F, Math.min(100.0F, now - this.lastTime));
         this.lastTime = now;
         float step = SPEED * dt;
         if (appearing) {
            this.value = Math.min(1.0F, this.value + step);
         } else {
            this.value = Math.max(0.0F, this.value - step);
         }
      }

      private void smooth(Vec3d target, long now) {
         float dt = Math.max(0.0F, Math.min(100.0F, now - this.lastSmoothTime));
         this.lastSmoothTime = now;

         double dx = target.x - this.smoothX;
         double dy = target.y - this.smoothY;
         double dz = target.z - this.smoothZ;
         if (!this.hasSmoothPosition || dx * dx + dy * dy + dz * dz > 64.0) {
            this.smoothX = target.x;
            this.smoothY = target.y;
            this.smoothZ = target.z;
            this.hasSmoothPosition = true;
            return;
         }

         double factor = 1.0 - Math.exp(-dt / 55.0);
         this.smoothX += dx * factor;
         this.smoothY += dy * factor;
         this.smoothZ += dz * factor;
      }
   }

   private static final class UseMarker {
      private static final long MISSED_FRAME_GRACE_MS = 55L;
      private Vec3d position = Vec3d.ZERO;
      private ItemStack stack = ItemStack.EMPTY;
      private float progress;
      private float alpha;
      private long lastSeenTime;
      private long lastUpdateTime;
      private boolean seenThisFrame;

      private UseMarker(long now) {
         this.lastSeenTime = now;
         this.lastUpdateTime = now;
      }

      private void capture(Vec3d position, ItemStack stack, float progress, long now) {
         boolean changedItem = this.stack.isEmpty()
               || !ItemStack.areItemsAndComponentsEqual(this.stack, stack);
         boolean resumed = now - this.lastSeenTime > MISSED_FRAME_GRACE_MS;
         this.position = position;
         this.seenThisFrame = true;
         this.lastSeenTime = now;
         if (changedItem || resumed) {
            this.stack = stack.copy();
         }

         this.progress = progress;
      }

      private void update(long now) {
         float dt = Math.max(0.0F, Math.min(100.0F, now - this.lastUpdateTime));
         this.lastUpdateTime = now;
         if (!this.isVisible(now)) {
            this.alpha = 0.0F;
            this.stack = ItemStack.EMPTY;
            return;
         }

         float factor = 1.0F - (float) Math.exp(-dt / 55.0F);
         this.alpha += (1.0F - this.alpha) * factor;
      }

      private boolean isVisible(long now) {
         if (this.seenThisFrame) return true;
         if (this.progress >= 0.985F) return false;
         return now - this.lastSeenTime <= MISSED_FRAME_GRACE_MS;
      }
   }

   private enum ProjectileType {

      PEARL(0.03, 0.99, 0.8),
      PROJECTILE(0.05, 0.99, 0.6),
      ITEM(0.04, 0.98, 0.99);

      private final double gravity;
      private final double airDrag;
      private final double waterDrag;

      ProjectileType(double gravity, double airDrag, double waterDrag) {
         this.gravity = gravity;
         this.airDrag = airDrag;
         this.waterDrag = waterDrag;
      }
   }
}
