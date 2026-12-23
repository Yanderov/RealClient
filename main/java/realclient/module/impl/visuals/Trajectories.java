package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.util.List;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import org.joml.Matrix4f;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.render.ColorUtil;

@IModule(name = "Trajectories", description = "Показывает траекторию предмета в руке", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Trajectories extends Module {

   private static final int MAX_STEPS = 440;
   private static final double SIMULATION_STEP = 0.5;
   private static final double SPLASH_RADIUS = 4.0;
   private static final double WATER_DRAG_SQRT = Math.sqrt(0.8);
   private static final ProjectileParams THROWABLE_PARAMS = new ProjectileParams(1.5, 0.03, 0.99);
   private static final ProjectileParams POTION_PARAMS = new ProjectileParams(0.5, 0.05, 0.99);
   private static final ProjectileParams CROSSBOW_PARAMS = new ProjectileParams(3.15, 0.05, 0.99);
   private static final ProjectileParams TRIDENT_PARAMS = new ProjectileParams(2.5, 0.05, 0.99);
   private static final ProjectileParams[] BOW_PARAMS = createBowParams();
   private static final Identifier GLOW_TEXTURE = Identifier.of("realclient", "textures/trajectories/glow.png");

   private static final RenderPipeline LINES_PIPELINE = RenderPipelines.register(
         RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
               .withLocation(Identifier.of("realclient", "pipeline/world/trajectory_lines"))
               .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINES)
               .withCull(false)
               .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
               .withDepthWrite(false)
               .withBlend(BlendFunction.LIGHTNING)
               .build());

   private static final RenderLayer LINES_LAYER = RenderLayer.of(
         "realclient_trajectory_lines",
         RenderSetup.builder(LINES_PIPELINE).expectedBufferSize(65536).translucent().build());

   private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
         RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
               .withLocation(Identifier.of("realclient", "pipeline/world/trajectory_glow"))
               .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
               .withCull(false)
               .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
               .withDepthWrite(false)
               .withBlend(BlendFunction.TRANSLUCENT)
               .build());

   private static final RenderLayer GLOW_LAYER = RenderLayer.of(
         "realclient_trajectory_glow",
         RenderSetup.builder(GLOW_PIPELINE).expectedBufferSize(524288).translucent()
               .texture("Sampler0", GLOW_TEXTURE).build());
   private static final int IMPACT_SEGMENTS = 48;
   private static final int POTION_VALID_COLOR = ColorUtil.getColor(70, 255, 105, 255);
   private static final int POTION_INVALID_COLOR = ColorUtil.getColor(255, 70, 70, 255);
   private static final double[] IMPACT_COS = new double[IMPACT_SEGMENTS + 1];
   private static final double[] IMPACT_SIN = new double[IMPACT_SEGMENTS + 1];
   static {
      for (int i = 0; i <= IMPACT_SEGMENTS; i++) {
         double angle = Math.PI * 2.0 * i / IMPACT_SEGMENTS;
         IMPACT_COS[i] = Math.cos(angle);
         IMPACT_SIN[i] = Math.sin(angle);
      }
   }

   private final SliderSetting lineWidth = new SliderSetting("Ширина линии", 2.2, 0.5, 5.0, 0.1, false);
   private final BooleanSetting glow = new BooleanSetting("Свечение", true);
   private final SliderSetting glowSize = new SliderSetting("Размер свечения", 1.0, 0.2, 3.0, 0.1, false)
         .hidden(() -> !glow.get());
   private final SliderSetting impactSize = new SliderSetting("Размер метки", 1.0, 0.3, 3.0, 0.1, false);
   private final BooleanSetting bowToggle = new BooleanSetting("Лук", true);
   private final BooleanSetting crossbowToggle = new BooleanSetting("Арбалет", true);
   private final BooleanSetting tridentToggle = new BooleanSetting("Трезубец", true);
   private final BooleanSetting pearlToggle = new BooleanSetting("Перла", true);

   private BufferAllocator allocator;
   private Immediate immediate;
   private ProjectileParams heldProjectileParams;
   private final BlockPos.Mutable simulationBlockPos = new BlockPos.Mutable();
   private final Vec3d[] shotDirections = new Vec3d[3];
   private final PredictionResult[] predictionResults = {
         new PredictionResult(), new PredictionResult(), new PredictionResult()
   };

   public Trajectories() {
      this.addSettings(new Setting[]{this.lineWidth, this.glow, this.glowSize, this.impactSize,
            this.bowToggle, this.crossbowToggle, this.tridentToggle, this.pearlToggle});
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.resetBuffer();
   }

   private void resetBuffer() {
      if (this.allocator != null) {
         try {
            this.allocator.close();
         } catch (Exception ignored) {
         }
         this.allocator = null;
         this.immediate = null;
      }
   }

   @EventInit
   public void onRender3D(EventRender3D event) {
      if (mc.player == null || mc.world == null) {
         return;
      }
      ItemStack stack = this.getHeldProjectileStack();
      if (stack.isEmpty()) {
         return;
      }
      ProjectileParams params = this.heldProjectileParams;
      if (params == null) {
         return;
      }

      float tickDelta = event.getTickDelta();
      Vec3d startPos = mc.player.getCameraPosVec(tickDelta);
      int directionCount = this.prepareShotDirections(stack, tickDelta);
      int resultCount = 0;
      boolean potion = isPotion(stack);

      for (int i = 0; i < directionCount; i++) {
         PredictionResult result = this.predictionResults[resultCount];
         this.predict(mc.player, params, startPos, this.shotDirections[i], potion, result);
         if (result.pointCount >= 2) {
            resultCount++;
         }
      }

      if (resultCount == 0) {
         return;
      }

      MatrixStack matrices = event.getMatrixStack();
      Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
      float beamScale = Math.max(0.2F, this.lineWidth.get().floatValue() / 2.2F);
      int themeColor = ColorUtil.fade();
      if ((themeColor >> 24 & 0xFF) == 0) {
         themeColor |= 0xFF000000;
      }

      if (this.allocator == null) {
         this.allocator = new BufferAllocator(262144);
         this.immediate = VertexConsumerProvider.immediate(this.allocator);
      }

      matrices.push();
      try {
         matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
         Matrix4f matrix = matrices.peek().getPositionMatrix();

         if (potion) {
            for (int i = 0; i < resultCount; i++) {
               PredictionResult result = this.predictionResults[i];
               result.playerInPotionRadius = result.hitPos != null
                     && this.hasPlayerInSplashRadius(result.hitPos);
            }
         }

         VertexConsumer lineBuffer = this.immediate.getBuffer(LINES_LAYER);
         for (int i = 0; i < resultCount; i++) {
            PredictionResult result = this.predictionResults[i];
            this.drawTrajectoryLine(lineBuffer, matrix, result.points, result.pointCount,
                  brighten(themeColor, 0.42F, 245));
            if (result.entityHit != null && result.entityHit.isAlive()) {
               this.drawEntityBox(lineBuffer, matrix, result.entityHit, ColorUtil.getColor(255, 70, 70, 210));
            } else if (result.blockHit != null) {
               this.drawImpactMarker(lineBuffer, matrix, result.hitPos, result.blockHit.getSide(),
                     ColorUtil.replAlpha(themeColor, 245), beamScale * this.impactSize.get().floatValue());
            }
         }

         if (this.glow.get()) {
            VertexConsumer glowBuffer = this.immediate.getBuffer(GLOW_LAYER);
            for (int i = 0; i < resultCount; i++) {
               PredictionResult result = this.predictionResults[i];
               if (potion && result.hitPos != null) {
                  int potionColor = result.playerInPotionRadius
                        ? POTION_VALID_COLOR : POTION_INVALID_COLOR;
                  this.drawPotionRadiusGlow(glowBuffer, matrix, result.hitPos, potionColor);
               }
            }
         }

         this.immediate.draw();
      } catch (Exception e) {
         this.resetBuffer();
      } finally {
         matrices.pop();
      }
   }

   private ItemStack getHeldProjectileStack() {
      ItemStack main = mc.player.getMainHandStack();
      this.heldProjectileParams = main.isEmpty() ? null : this.getParams(main);
      if (this.heldProjectileParams != null) {
         return main;
      }
      ItemStack off = mc.player.getOffHandStack();
      this.heldProjectileParams = off.isEmpty() ? null : this.getParams(off);
      return this.heldProjectileParams != null ? off : ItemStack.EMPTY;
   }

   private ProjectileParams getParams(ItemStack stack) {
      if (stack.isOf(Items.ENDER_PEARL)) {
         return this.pearlToggle.get() ? THROWABLE_PARAMS : null;
      } else if (stack.isOf(Items.SNOWBALL) || stack.isOf(Items.EGG)) {
         return THROWABLE_PARAMS;
      } else if (stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION)) {
         return POTION_PARAMS;
      } else if (stack.isOf(Items.BOW)) {
         if (!this.bowToggle.get()) {
            return null;
         }

         if (!mc.player.isUsingItem() || mc.player.getActiveItem() != stack) return BOW_PARAMS[20];
         int useTicks = stack.getMaxUseTime(mc.player) - mc.player.getItemUseTimeLeft();
         return BOW_PARAMS[MathHelper.clamp(useTicks, 0, 20)];
      } else if (stack.isOf(Items.CROSSBOW)) {
         if (!this.crossbowToggle.get()) {
            return null;
         }

         return !CrossbowItem.isCharged(stack) ? null : CROSSBOW_PARAMS;
      } else if (stack.isOf(Items.TRIDENT)) {
         return this.tridentToggle.get() ? TRIDENT_PARAMS : null;
      } else {
         return null;
      }
   }

   private int prepareShotDirections(ItemStack stack, float tickDelta) {
      Vec3d baseDir = mc.player.getRotationVec(tickDelta).normalize();
      if (stack.isOf(Items.CROSSBOW) && getEnchantmentLevel(stack, Enchantments.MULTISHOT) > 0) {
         float baseYaw = (float)(MathHelper.atan2(baseDir.z, baseDir.x) * (180.0 / Math.PI)) - 90.0F;
         float basePitch = (float)(-(MathHelper.atan2(baseDir.y, MathHelper.sqrt((float)(baseDir.x * baseDir.x + baseDir.z * baseDir.z))) * (180.0 / Math.PI)));
         this.shotDirections[0] = this.getDirectionFromYawPitch(baseYaw - 10.0F, basePitch);
         this.shotDirections[1] = baseDir;
         this.shotDirections[2] = this.getDirectionFromYawPitch(baseYaw + 10.0F, basePitch);
         return 3;
      } else {
         this.shotDirections[0] = baseDir;
         return 1;
      }
   }

   private Vec3d getDirectionFromYawPitch(float yawDeg, float pitchDeg) {
      float yaw = yawDeg * (float) (Math.PI / 180.0);
      float pitch = pitchDeg * (float) (Math.PI / 180.0);
      float x = MathHelper.sin(-yaw - (float) Math.PI) * -MathHelper.cos(-pitch);
      float y = MathHelper.sin(-pitch);
      float z = MathHelper.cos(-yaw - (float) Math.PI) * -MathHelper.cos(-pitch);
      return new Vec3d(x, y, z).normalize();
   }

   private void predict(PlayerEntity player, ProjectileParams params, Vec3d startPos, Vec3d direction,
                         boolean stopOnEntity, PredictionResult result) {
      Vec3d pos = startPos;
      double directionLength = Math.sqrt(direction.lengthSquared());
      double velocityScale = directionLength > 1.0E-8 ? params.velocity / directionLength : 0.0;
      double motionX = direction.x * velocityScale;
      double motionY = direction.y * velocityScale;
      double motionZ = direction.z * velocityScale;
      Vec3d[] points = result.points;
      Vec3d[] traceEnds = result.traceEnds;
      int count = 0;
      points[count++] = startPos;
      BlockHitResult terminalBlockHit = null;

      for (int i = 0; i < MAX_STEPS; i++) {
         Vec3d next = new Vec3d(
                 pos.x + motionX * SIMULATION_STEP,
                 pos.y + motionY * SIMULATION_STEP,
                 pos.z + motionZ * SIMULATION_STEP);
         traceEnds[count - 1] = next;

         BlockHitResult blockHit = mc.world.raycast(new RaycastContext(pos, next, ShapeType.COLLIDER, FluidHandling.NONE, player));
         if (blockHit.getType() == HitResult.Type.BLOCK) {
            points[count++] = blockHit.getPos();
            terminalBlockHit = blockHit;
            break;
         }

         points[count++] = next;
         pos = next;
         this.simulationBlockPos.set(MathHelper.floor(next.x), MathHelper.floor(next.y), MathHelper.floor(next.z));
         boolean inWater = mc.world.getBlockState(this.simulationBlockPos).isOf(Blocks.WATER);
         double drag = inWater ? WATER_DRAG_SQRT : params.sqrtDrag;
         motionX *= drag;
         motionY = motionY * drag - params.gravity * 0.5;
         motionZ *= drag;
         if (next.y <= mc.world.getBottomY()) {
            break;
         }
      }

      TrajectoryEntityHit trajectoryHit = this.findFirstEntityHit(points, traceEnds, count, player);
      Entity entityHit = trajectoryHit == null ? null : trajectoryHit.entity;
      Vec3d entityHitPos = trajectoryHit == null ? null : trajectoryHit.hitPos;

      if (stopOnEntity && trajectoryHit != null) {
         int lastSegment = count - 2;
         Vec3d segmentStart = points[trajectoryHit.segmentIndex];
         boolean beforeTerminalBlock = terminalBlockHit == null
               || trajectoryHit.segmentIndex < lastSegment
               || segmentStart.squaredDistanceTo(trajectoryHit.hitPos)
               <= segmentStart.squaredDistanceTo(terminalBlockHit.getPos());
         if (beforeTerminalBlock) {
            count = trajectoryHit.segmentIndex + 2;
            points[count - 1] = trajectoryHit.hitPos;
            result.set(count, null, trajectoryHit.hitPos, trajectoryHit.entity, trajectoryHit.hitPos);
            return;
         }
      }

      Vec3d hitPos = terminalBlockHit != null
            ? terminalBlockHit.getPos()
            : entityHitPos != null ? entityHitPos : points[count - 1];
      result.set(count, terminalBlockHit, hitPos, entityHit, entityHitPos);
   }

   private TrajectoryEntityHit findFirstEntityHit(Vec3d[] points, Vec3d[] traceEnds,
                                                   int pointCount, Entity owner) {
      if (pointCount < 2) {
         return null;
      }

      double minX = points[0].x;
      double minY = points[0].y;
      double minZ = points[0].z;
      double maxX = minX;
      double maxY = minY;
      double maxZ = minZ;
      for (int i = 0; i < pointCount - 1; i++) {
         Vec3d end = traceEnds[i];
         minX = Math.min(minX, end.x);
         minY = Math.min(minY, end.y);
         minZ = Math.min(minZ, end.z);
         maxX = Math.max(maxX, end.x);
         maxY = Math.max(maxY, end.y);
         maxZ = Math.max(maxZ, end.z);
      }

      Box trajectoryBounds = new Box(minX, minY, minZ, maxX, maxY, maxZ).expand(1.0);
      List<Entity> candidates = mc.world.getOtherEntities(owner, trajectoryBounds,
            entity -> entity != null && entity.isAlive() && entity.canHit());
      if (candidates.isEmpty()) {
         return null;
      }

      for (int segmentIndex = 0; segmentIndex < pointCount - 1; segmentIndex++) {
         Vec3d from = points[segmentIndex];
         Vec3d to = traceEnds[segmentIndex];
         Box segmentSearch = new Box(from, to).expand(1.0);
         Entity closest = null;
         Vec3d closestHit = null;
         double closestDistance = Double.MAX_VALUE;

         for (Entity entity : candidates) {
            if (!entity.getBoundingBox().intersects(segmentSearch)) {
               continue;
            }
            Optional<Vec3d> hit = entity.getBoundingBox().expand(0.3).raycast(from, to);
            if (hit.isPresent()) {
               Vec3d hitPos = hit.get();
               double distance = from.squaredDistanceTo(hitPos);
               if (distance < closestDistance) {
                  closestDistance = distance;
                  closest = entity;
                  closestHit = hitPos;
               }
            }
         }

         if (closest != null) {
            return new TrajectoryEntityHit(segmentIndex, closest, closestHit);
         }
      }

      return null;
   }

   private void drawTrajectoryLine(VertexConsumer buffer, Matrix4f matrix, Vec3d[] points, int pointCount, int color) {
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      int a = color >> 24 & 0xFF;

      for (int i = 0; i < pointCount - 1; i++) {
         Vec3d start = points[i];
         Vec3d end = points[i + 1];
         buffer.vertex(matrix, (float)start.x, (float)start.y, (float)start.z).color(r, g, b, a);
         buffer.vertex(matrix, (float)end.x, (float)end.y, (float)end.z).color(r, g, b, a);
      }
   }

   private void drawImpactMarker(VertexConsumer buffer, Matrix4f matrix, Vec3d pos, Direction side,
                                 int color, float scale) {
      double nx = side.getOffsetX(), ny = side.getOffsetY(), nz = side.getOffsetZ();
      double ux, uy, uz;
      if (side != Direction.UP && side != Direction.DOWN) {
         ux = -nz;
         uy = 0.0;
         uz = nx;
      } else {
         ux = 1.0;
         uy = 0.0;
         uz = 0.0;
      }
      double vx = ny * uz - nz * uy;
      double vy = nz * ux - nx * uz;
      double vz = nx * uy - ny * ux;
      double centerX = pos.x + nx * 0.004;
      double centerY = pos.y + ny * 0.004;
      double centerZ = pos.z + nz * 0.004;
      double radius = 0.35 * scale;
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      int a = color >> 24 & 0xFF;
      double previousX = 0.0, previousY = 0.0, previousZ = 0.0;

      for (int i = 0; i <= IMPACT_SEGMENTS; i++) {
         double cosRadius = IMPACT_COS[i] * radius;
         double sinRadius = IMPACT_SIN[i] * radius;
         double pointX = centerX + ux * cosRadius + vx * sinRadius;
         double pointY = centerY + uy * cosRadius + vy * sinRadius;
         double pointZ = centerZ + uz * cosRadius + vz * sinRadius;
         if (i != 0) {
            buffer.vertex(matrix, (float)previousX, (float)previousY, (float)previousZ).color(r, g, b, a);
            buffer.vertex(matrix, (float)pointX, (float)pointY, (float)pointZ).color(r, g, b, a);
         }

         previousX = pointX;
         previousY = pointY;
         previousZ = pointZ;
      }

      buffer.vertex(matrix, (float)(centerX - ux * radius), (float)(centerY - uy * radius), (float)(centerZ - uz * radius)).color(r, g, b, a);
      buffer.vertex(matrix, (float)(centerX + ux * radius), (float)(centerY + uy * radius), (float)(centerZ + uz * radius)).color(r, g, b, a);
      buffer.vertex(matrix, (float)(centerX - vx * radius), (float)(centerY - vy * radius), (float)(centerZ - vz * radius)).color(r, g, b, a);
      buffer.vertex(matrix, (float)(centerX + vx * radius), (float)(centerY + vy * radius), (float)(centerZ + vz * radius)).color(r, g, b, a);
   }

   private void drawEntityBox(VertexConsumer buffer, Matrix4f matrix, Entity entity, int color) {
      Box box = entity.getBoundingBox();
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      int a = color >> 24 & 0xFF;
      this.vertexBox(buffer, matrix, box, r, g, b, a);
   }

   private void vertexBox(VertexConsumer buffer, Matrix4f matrix, Box box, int r, int g, int b, int a) {
      float minX = (float)box.minX;
      float minY = (float)box.minY;
      float minZ = (float)box.minZ;
      float maxX = (float)box.maxX;
      float maxY = (float)box.maxY;
      float maxZ = (float)box.maxZ;
      this.line(buffer, matrix, minX, minY, minZ, maxX, minY, minZ, r, g, b, a);
      this.line(buffer, matrix, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, a);
      this.line(buffer, matrix, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, a);
      this.line(buffer, matrix, minX, minY, maxZ, minX, minY, minZ, r, g, b, a);
      this.line(buffer, matrix, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, a);
      this.line(buffer, matrix, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, a);
      this.line(buffer, matrix, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, a);
      this.line(buffer, matrix, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, a);
      this.line(buffer, matrix, minX, minY, minZ, minX, maxY, minZ, r, g, b, a);
      this.line(buffer, matrix, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, a);
      this.line(buffer, matrix, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, a);
      this.line(buffer, matrix, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, a);
   }

   private void line(VertexConsumer buffer, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, int r, int g, int b, int a) {
      buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a);
      buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a);
   }

   private void drawPotionRadiusGlow(VertexConsumer buffer, Matrix4f matrix, Vec3d pos, int indicatorColor) {
      int color = ColorUtil.replAlpha(indicatorColor, 105);
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      int a = color >> 24 & 0xFF;
      float radius = (float) SPLASH_RADIUS * this.glowSize.get().floatValue();
      float cx = (float) pos.x;
      float cy = (float) (pos.y + 0.012);
      float cz = (float) pos.z;
      buffer.vertex(matrix, cx - radius, cy, cz - radius).texture(0.0F, 0.0F).color(r, g, b, a);
      buffer.vertex(matrix, cx - radius, cy, cz + radius).texture(0.0F, 1.0F).color(r, g, b, a);
      buffer.vertex(matrix, cx + radius, cy, cz + radius).texture(1.0F, 1.0F).color(r, g, b, a);
      buffer.vertex(matrix, cx + radius, cy, cz - radius).texture(1.0F, 0.0F).color(r, g, b, a);
   }

   private boolean hasPlayerInSplashRadius(Vec3d pos) {
      double radiusSq = SPLASH_RADIUS * SPLASH_RADIUS;
      for (PlayerEntity player : realclient.renderengine.FrameEntityIndex.players(mc.world)) {
         if (player == null || player == mc.player || !player.isAlive() || player.isSpectator()) continue;
         Box box = player.getBoundingBox().expand(0.25);
         double closestX = Math.max(box.minX, Math.min(pos.x, box.maxX));
         double closestY = Math.max(box.minY, Math.min(pos.y, box.maxY));
         double closestZ = Math.max(box.minZ, Math.min(pos.z, box.maxZ));
         double dx = pos.x - closestX;
         double dy = pos.y - closestY;
         double dz = pos.z - closestZ;
         if (dx * dx + dy * dy + dz * dz <= radiusSq) {
            return true;
         }
      }
      return false;
   }

   private static boolean isPotion(ItemStack stack) {
      return stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION);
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

   private static int getEnchantmentLevel(ItemStack stack, RegistryKey<Enchantment> enchantmentKey) {
      ItemEnchantmentsComponent enchantments = stack.getOrDefault(DataComponentTypes.ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);

      for (RegistryEntry<Enchantment> enchantment : enchantments.getEnchantments()) {
         if (enchantment.matchesKey(enchantmentKey)) {
            return enchantments.getLevel(enchantment);
         }
      }

      return 0;
   }

   private static ProjectileParams[] createBowParams() {
      ProjectileParams[] params = new ProjectileParams[21];
      for (int useTicks = 0; useTicks <= 20; useTicks++) {
         float power = useTicks / 20.0F;
         power = (power * power + power * 2.0F) / 3.0F;
         power = Math.min(power, 1.0F);
         double velocity = 3.0 * power;
         if (velocity > 0.01) params[useTicks] = new ProjectileParams(velocity, 0.05, 0.99);
      }
      return params;
   }

   private record TrajectoryEntityHit(int segmentIndex, Entity entity, Vec3d hitPos) {
   }

   private static final class PredictionResult {
      private final Vec3d[] points = new Vec3d[MAX_STEPS + 1];
      private final Vec3d[] traceEnds = new Vec3d[MAX_STEPS];
      private int pointCount;
      private BlockHitResult blockHit;
      private Vec3d hitPos;
      private Entity entityHit;
      private Vec3d entityHitPos;
      private boolean playerInPotionRadius;

      private void set(int pointCount, BlockHitResult blockHit, Vec3d hitPos,
                       Entity entityHit, Vec3d entityHitPos) {
         this.pointCount = pointCount;
         this.blockHit = blockHit;
         this.hitPos = hitPos;
         this.entityHit = entityHit;
         this.entityHitPos = entityHitPos;
      }
   }

   private static final class ProjectileParams {
      private final double velocity;
      private final double gravity;
      private final double drag;
      private final double sqrtDrag;

      private ProjectileParams(double velocity, double gravity, double drag) {
         this.velocity = velocity;
         this.gravity = gravity;
         this.drag = drag;
         this.sqrtDrag = Math.sqrt(drag);
      }
   }
}
