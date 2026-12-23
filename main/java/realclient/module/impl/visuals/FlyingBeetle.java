package realclient.module.impl.visuals;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumerProvider.Immediate;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import realclient.event.EventInit;
import realclient.event.player.EventMotion;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;

@IModule(
   name = "Flying Beetle",
   description = "Falling rain, comets and crystal storms that shatter on impact",
   category = Category.VISUALS,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class FlyingBeetle extends Module {
   private static final Identifier GLOW_TEXTURE = Identifier.of("realclient", "textures/world/dashbloom.png");
   private static final Identifier SOFT_GLOW_TEXTURE = Identifier.of("realclient", "textures/world/dashbloomsample.png");

   private static final RenderPipeline PARTICLE_PIPELINE = RenderPipelines.register(
      RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
         .withLocation(Identifier.of("realclient", "flying_beetle_particles"))
         .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
         .withCull(false)
         .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
         .withDepthWrite(false)
         .withBlend(BlendFunction.ADDITIVE)
         .build()
   );
   private static final RenderPipeline GLOW_PIPELINE = RenderPipelines.register(
      RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_TEX_COLOR_SNIPPET})
         .withLocation(Identifier.of("realclient", "flying_beetle_glow"))
         .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, DrawMode.QUADS)
         .withCull(false)
         .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
         .withDepthWrite(false)
         .withBlend(BlendFunction.ADDITIVE)
         .build()
   );
   private static final RenderLayer PARTICLE_LAYER = RenderLayer.of(
      "flying_beetle_particles",
      RenderSetup.builder(PARTICLE_PIPELINE).expectedBufferSize(8192).translucent().build()
   );
   private static final RenderLayer GLOW_LAYER = RenderLayer.of(
      "flying_beetle_glow",
      RenderSetup.builder(GLOW_PIPELINE).expectedBufferSize(4096).translucent().texture("Sampler0", GLOW_TEXTURE).build()
   );
   private static final RenderLayer SOFT_GLOW_LAYER = RenderLayer.of(
      "flying_beetle_soft_glow",
      RenderSetup.builder(GLOW_PIPELINE).expectedBufferSize(4096).translucent().texture("Sampler0", SOFT_GLOW_TEXTURE).build()
   );

   private static final int MAX_FALLING = 128;
   private static final int MAX_FRAGMENTS = 224;
   private static final int MAX_WAVES = 36;
   private static final int RING_SEGMENTS = 48;
   private static final double[] RING_COS = new double[RING_SEGMENTS + 1];
   private static final double[] RING_SIN = new double[RING_SEGMENTS + 1];

   static {
      for (int i = 0; i <= RING_SEGMENTS; i++) {
         double angle = Math.PI * 2.0 * i / RING_SEGMENTS;
         RING_COS[i] = Math.cos(angle);
         RING_SIN[i] = Math.sin(angle);
      }
   }

   public static final ModeSetting preset = new ModeSetting(
      "Preset", "Comets", "Rain", "Comets", "Crystal Storm"
   );

   private final List<FallingBody> falling = new ArrayList<>();
   private final List<ImpactFragment> fragments = new ArrayList<>();
   private final List<ImpactWave> waves = new ArrayList<>();
   private ClientWorld trackedWorld;
   private Preset activePreset = Preset.COMETS;
   private double spawnBudget;
   private BufferAllocator renderAllocator;
   private Immediate renderImmediate;
   private final Matrix4f billboardMatrix = new Matrix4f();

   public FlyingBeetle() {
      this.addSettings(new Setting[]{preset});
   }

   @Override
   public void onEnable() {
      this.resetEffect();
      this.releaseRenderBuffers();
      super.onEnable();
   }

   @Override
   public void onDisable() {
      this.resetEffect();
      this.releaseRenderBuffers();
      super.onDisable();
   }

   @EventInit
   public void onMotion(EventMotion event) {
      if (mc.player == null || mc.world == null) {
         this.resetEffect();
         return;
      }

      Preset selected = Preset.fromSetting();
      if (this.trackedWorld != mc.world || selected != this.activePreset) {
         this.resetEffect();
         this.trackedWorld = mc.world;
         this.activePreset = selected;
      }

      this.spawnBudget = Math.min(8.0, this.spawnBudget + this.activePreset.spawnRate);
      while (this.spawnBudget >= 1.0 && this.falling.size() < Math.min(MAX_FALLING, this.activePreset.maxBodies)) {
         this.falling.add(this.spawnBody(this.activePreset));
         this.spawnBudget -= 1.0;
      }

      Iterator<FallingBody> bodyIterator = this.falling.iterator();
      while (bodyIterator.hasNext()) {
         FallingBody body = bodyIterator.next();
         BlockHitResult hit = body.tick();
         if (hit != null) {
            this.createImpact(body, hit.getPos());
            body.beginImpact(hit.getPos());
         }
         if (body.expired()) {
            bodyIterator.remove();
         }
      }

      Iterator<ImpactFragment> fragmentIterator = this.fragments.iterator();
      while (fragmentIterator.hasNext()) {
         ImpactFragment fragment = fragmentIterator.next();
         fragment.tick();
         if (fragment.expired()) {
            fragmentIterator.remove();
         }
      }

      Iterator<ImpactWave> waveIterator = this.waves.iterator();
      while (waveIterator.hasNext()) {
         ImpactWave wave = waveIterator.next();
         wave.age++;
         if (wave.age > wave.life) {
            waveIterator.remove();
         }
      }
   }

   @EventInit
   public void onRender3D(EventRender3D event) {
      if (mc.player == null || mc.world == null || (this.falling.isEmpty() && this.fragments.isEmpty() && this.waves.isEmpty())) {
         return;
      }

      this.ensureRenderBuffers();
      try {
         Matrix4f worldMatrix = event.getMatrixStack().peek().getPositionMatrix();
         Quaternionf cameraRotation = event.cameraRotationView();
         Vec3d camera = event.getCameraPos();
         float tickDelta = MathHelper.clamp(event.getTickDelta(), 0.0F, 1.0F);

         VertexConsumer particles = this.renderImmediate.getBuffer(PARTICLE_LAYER);
         for (FallingBody body : this.falling) {
            this.renderBodyGeometry(body, tickDelta, particles, worldMatrix, camera, cameraRotation);
         }
         for (ImpactFragment fragment : this.fragments) {
            this.renderFragmentGeometry(fragment, tickDelta, particles, worldMatrix, camera, cameraRotation);
         }
         for (ImpactWave wave : this.waves) {
            this.renderWaveGeometry(wave, tickDelta, particles, worldMatrix, camera);
         }

         VertexConsumer glow = this.renderImmediate.getBuffer(GLOW_LAYER);
         for (FallingBody body : this.falling) {
            this.renderBodyGlow(body, tickDelta, glow, worldMatrix, camera, cameraRotation, false);
         }
         for (ImpactFragment fragment : this.fragments) {
            this.renderFragmentGlow(fragment, tickDelta, glow, worldMatrix, camera, cameraRotation, false);
         }
         for (ImpactWave wave : this.waves) {
            this.renderWaveGlow(wave, tickDelta, glow, worldMatrix, camera, cameraRotation, false);
         }

         VertexConsumer softGlow = this.renderImmediate.getBuffer(SOFT_GLOW_LAYER);
         for (FallingBody body : this.falling) {
            this.renderBodyGlow(body, tickDelta, softGlow, worldMatrix, camera, cameraRotation, true);
         }
         for (ImpactFragment fragment : this.fragments) {
            this.renderFragmentGlow(fragment, tickDelta, softGlow, worldMatrix, camera, cameraRotation, true);
         }
         for (ImpactWave wave : this.waves) {
            this.renderWaveGlow(wave, tickDelta, softGlow, worldMatrix, camera, cameraRotation, true);
         }

         this.renderImmediate.draw();
      } catch (RuntimeException exception) {

         this.releaseRenderBuffers();
         throw exception;
      }
   }

   private void ensureRenderBuffers() {
      if (this.renderAllocator == null) {
         this.renderAllocator = new BufferAllocator(1_572_864);
         this.renderImmediate = VertexConsumerProvider.immediate(this.renderAllocator);
      }
   }

   private void releaseRenderBuffers() {
      if (this.renderAllocator != null) {
         try {
            this.renderAllocator.close();
         } catch (Exception ignored) {
         }
      }
      this.renderAllocator = null;
      this.renderImmediate = null;
   }

   private FallingBody spawnBody(Preset type) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      double angle = random.nextDouble(0.0, Math.PI * 2.0);
      double distance = Math.sqrt(random.nextDouble()) * type.radius;
      double x = mc.player.getX() + Math.cos(angle) * distance;
      double z = mc.player.getZ() + Math.sin(angle) * distance;

      BlockPos top = mc.world.getTopPosition(Heightmap.Type.MOTION_BLOCKING, BlockPos.ofFloored(x, mc.player.getY(), z));
      double minimumY = mc.player.getY() + type.minHeight;
      double y = Math.max(minimumY, top.getY() + random.nextDouble(type.surfaceHeightMin, type.surfaceHeightMax));
      y = Math.min(y, mc.world.getTopYInclusive() - 1.25);

      Vec3d velocity;
      int color;
      float size;
      int maxAge;
      if (type == Preset.RAIN) {
         velocity = new Vec3d(random.nextDouble(-0.018, 0.018), random.nextDouble(-0.62, -0.43), random.nextDouble(-0.018, 0.018));
         color = random.nextBoolean() ? rgb(98, 205, 255) : rgb(170, 235, 255);
         size = (float)random.nextDouble(0.024, 0.043);
         maxAge = random.nextInt(70, 105);
      } else if (type == Preset.COMETS) {
         double flightAngle = random.nextDouble(0.0, Math.PI * 2.0);
         double horizontal = random.nextDouble(0.065, 0.14);
         velocity = new Vec3d(Math.cos(flightAngle) * horizontal, random.nextDouble(-0.30, -0.19), Math.sin(flightAngle) * horizontal);
         color = random.nextDouble() < 0.16 ? rgb(98, 225, 255) : (random.nextBoolean() ? rgb(255, 142, 48) : rgb(255, 206, 82));
         size = (float)random.nextDouble(0.19, 0.31);
         maxAge = random.nextInt(95, 135);
      } else {
         velocity = new Vec3d(random.nextDouble(-0.035, 0.035), random.nextDouble(-0.16, -0.09), random.nextDouble(-0.035, 0.035));
         int pick = random.nextInt(3);
         color = pick == 0 ? rgb(119, 232, 255) : pick == 1 ? rgb(181, 116, 255) : rgb(255, 128, 220);
         size = (float)random.nextDouble(0.16, 0.27);
         maxAge = random.nextInt(110, 155);
      }

      return new FallingBody(type, new Vec3d(x, y, z), velocity, color, size, maxAge, random.nextDouble(0.0, Math.PI * 2.0));
   }

   private void createImpact(FallingBody body, Vec3d hitPos) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      Vec3d origin = hitPos.add(0.0, 0.025, 0.0);

      if (body.type == Preset.RAIN) {
         for (int i = 0; i < 2; i++) {
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            double speed = random.nextDouble(0.035, 0.105);
            this.addFragment(new ImpactFragment(
               FragmentStyle.DROPLET,
               origin,
               new Vec3d(Math.cos(angle) * speed, random.nextDouble(0.07, 0.16), Math.sin(angle) * speed),
               body.color,
               (float)random.nextDouble(0.018, 0.032),
               random.nextInt(11, 18),
               0.018,
               random.nextFloat() * 360.0F
            ));
         }
         this.addWave(new ImpactWave(origin, body.color, 0.04F, 0.62F, 0.045F, 11, 0, 0.0F));
         return;
      }

      if (body.type == Preset.COMETS) {
         int fragmentCount = random.nextInt(10, 15);
         for (int i = 0; i < fragmentCount; i++) {
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            double speed = random.nextDouble(0.075, 0.29);
            this.addFragment(new ImpactFragment(
               FragmentStyle.SPARK,
               origin,
               new Vec3d(Math.cos(angle) * speed, random.nextDouble(0.09, 0.34), Math.sin(angle) * speed),
               i % 4 == 0 ? rgb(255, 245, 205) : body.color,
               (float)random.nextDouble(0.025, 0.065),
               random.nextInt(18, 31),
               0.022,
               random.nextFloat() * 360.0F
            ));
         }
         this.addWave(new ImpactWave(origin, body.color, 0.12F, 2.45F, 0.15F, 19, 0, 2.1F));
         this.addWave(new ImpactWave(origin, rgb(255, 238, 190), 0.08F, 1.45F, 0.065F, 16, 4, 0.8F));
         return;
      }

      for (int i = 0; i < 8; i++) {
         double angle = random.nextDouble(0.0, Math.PI * 2.0);
         double speed = random.nextDouble(0.055, 0.19);
         int shardColor = i % 3 == 0 ? rgb(115, 235, 255) : i % 3 == 1 ? rgb(192, 126, 255) : rgb(255, 140, 224);
         this.addFragment(new ImpactFragment(
            FragmentStyle.SHARD,
            origin,
            new Vec3d(Math.cos(angle) * speed, random.nextDouble(0.10, 0.29), Math.sin(angle) * speed),
            shardColor,
            (float)random.nextDouble(0.055, 0.12),
            random.nextInt(22, 37),
            0.016,
            random.nextFloat() * 360.0F
         ));
      }
      this.addWave(new ImpactWave(origin, body.color, 0.08F, 1.35F, 0.09F, 17, 0, 1.15F));
      this.addWave(new ImpactWave(origin, rgb(210, 185, 255), 0.04F, 0.88F, 0.035F, 14, 3, 0.35F));
   }

   private void addFragment(ImpactFragment fragment) {
      if (this.fragments.size() >= MAX_FRAGMENTS) {
         return;
      }
      this.fragments.add(fragment);
   }

   private void addWave(ImpactWave wave) {
      if (this.waves.size() >= MAX_WAVES) {
         return;
      }
      this.waves.add(wave);
   }

   private void renderBodyGeometry(
      FallingBody body,
      float tickDelta,
      VertexConsumer particles,
      Matrix4f worldMatrix,
      Vec3d camera,
      Quaternionf cameraRotation
   ) {
      Vec3d position = lerp(body.previous, body.position, tickDelta);
      float alpha = bodyAlpha(body, tickDelta);
      if (alpha <= 0.01F || position.squaredDistanceTo(camera) > 3600.0) {
         return;
      }

      if (body.type == Preset.RAIN) {
         Vec3d direction = safeNormalize(body.velocity, new Vec3d(0.0, -1.0, 0.0));
         Vec3d tail = position.subtract(direction.multiply(1.1 + body.size * 8.0));
         drawRibbon(particles, worldMatrix, position, tail, camera, body.size * 1.8F, withAlpha(body.color, (int)(190 * alpha)), withAlpha(body.color, 0));
         drawRibbon(particles, worldMatrix, position, tail, camera, body.size * 0.55F, withAlpha(rgb(230, 250, 255), (int)(225 * alpha)), withAlpha(body.color, 0));
         return;
      }

      if (body.type == Preset.COMETS) {
         drawTrail(body, position, camera, particles, worldMatrix, alpha);
         return;
      }

      Vec3d direction = safeNormalize(body.velocity, new Vec3d(0.0, -1.0, 0.0));
      Vec3d tail = position.subtract(direction.multiply(0.72));
      drawRibbon(particles, worldMatrix, position, tail, camera, body.size * 0.13F, withAlpha(body.color, (int)(130 * alpha)), withAlpha(body.color, 0));
      float spin = (body.age + tickDelta) * 12.0F + (float)Math.toDegrees(body.phase);
      this.renderDiamondGeometry(particles, worldMatrix, position, camera, cameraRotation, body.color, body.size, alpha, spin);
   }

   private void renderBodyGlow(
      FallingBody body,
      float tickDelta,
      VertexConsumer glow,
      Matrix4f worldMatrix,
      Vec3d camera,
      Quaternionf cameraRotation,
      boolean soft
   ) {
      Vec3d position = lerp(body.previous, body.position, tickDelta);
      float alpha = bodyAlpha(body, tickDelta);
      if (alpha <= 0.01F || position.squaredDistanceTo(camera) > 3600.0) {
         return;
      }

      Vec3d glowPosition = body.impactAge >= 0
         ? position.add(0.0, 0.045 + body.size * (soft ? 1.9 : 1.15), 0.0)
         : position;

      if (body.type == Preset.RAIN) {
         this.emitGlow(glow, worldMatrix, glowPosition, camera, cameraRotation, body.color,
            (int)((soft ? 22.0F : 66.0F) * alpha), body.size * (soft ? 13.5F : 4.7F), 0.0F);
         return;
      }

      if (body.type == Preset.COMETS) {
         this.emitGlow(glow, worldMatrix, glowPosition, camera, cameraRotation, body.color,
            (int)((soft ? 30.0F : 80.0F) * alpha), body.size * (soft ? 11.0F : 5.25F), 0.0F);
         if (!soft) {
            this.emitGlow(glow, worldMatrix, glowPosition, camera, cameraRotation, rgb(255, 248, 225),
               (int)(128.0F * alpha), body.size * 1.22F, 0.0F);
         }
         return;
      }

      this.emitGlow(glow, worldMatrix, glowPosition, camera, cameraRotation, body.color,
         (int)((soft ? 28.0F : 68.0F) * alpha), body.size * (soft ? 8.8F : 4.05F), 0.0F);
      if (!soft) {
         this.emitGlow(glow, worldMatrix, glowPosition, camera, cameraRotation, rgb(255, 255, 255),
            (int)(100.0F * alpha), body.size * 0.9F, 0.0F);
      }

      for (int side = -1; side <= 1; side += 2) {
         double orbit = body.phase + (body.age + tickDelta) * 0.24 + side * Math.PI * 0.5;
         Vec3d spark = glowPosition.add(Math.cos(orbit) * body.size * 1.8, Math.sin(orbit * 0.7) * body.size, Math.sin(orbit) * body.size * 1.8);
         this.emitGlow(glow, worldMatrix, spark, camera, cameraRotation, body.color,
            (int)((soft ? 18.0F : 56.0F) * alpha), body.size * (soft ? 1.85F : 0.78F), 0.0F);
      }
   }

   private void drawTrail(FallingBody body, Vec3d head, Vec3d camera, VertexConsumer buffer, Matrix4f matrix, float alpha) {
      Vec3d start = head;
      int visible = Math.min(14, body.trail.size());
      int index = 0;
      for (Vec3d point : body.trail) {
         if (index >= visible) {
            break;
         }
         float progress = (index + 1.0F) / (visible + 1.0F);
         float width = body.size * (0.52F * (1.0F - progress) + 0.04F);
         int startAlpha = (int)(alpha * 185.0F * (1.0F - progress * 0.55F));
         int endAlpha = (int)(alpha * 165.0F * (1.0F - progress) * (1.0F - progress));
         drawRibbon(buffer, matrix, start, point, camera, width, withAlpha(body.color, startAlpha), withAlpha(body.color, endAlpha));
         start = point;
         index++;
      }
   }

   private void renderFragmentGeometry(
      ImpactFragment fragment,
      float tickDelta,
      VertexConsumer particles,
      Matrix4f worldMatrix,
      Vec3d camera,
      Quaternionf cameraRotation
   ) {
      Vec3d position = lerp(fragment.previous, fragment.position, tickDelta);
      float life = fragmentAlpha(fragment, tickDelta);
      if (life <= 0.01F) {
         return;
      }

      if (fragment.style == FragmentStyle.DROPLET) {
         Vec3d direction = safeNormalize(fragment.velocity, new Vec3d(0.0, -1.0, 0.0));
         drawRibbon(particles, worldMatrix, position, position.subtract(direction.multiply(0.22)), camera, fragment.size, withAlpha(fragment.color, (int)(210 * life)), withAlpha(fragment.color, 0));
      } else if (fragment.style == FragmentStyle.SPARK) {
         Vec3d direction = safeNormalize(fragment.velocity, new Vec3d(0.0, -1.0, 0.0));
         drawRibbon(particles, worldMatrix, position, position.subtract(direction.multiply(0.42)), camera, fragment.size, withAlpha(fragment.color, (int)(230 * life)), withAlpha(fragment.color, 0));
      } else {
         this.renderDiamondGeometry(
            particles,
            worldMatrix,
            position,
            camera,
            cameraRotation,
            fragment.color,
            fragment.size,
            life,
            fragment.spin + (fragment.age + tickDelta) * 18.0F
         );
      }
   }

   private void renderFragmentGlow(
      ImpactFragment fragment,
      float tickDelta,
      VertexConsumer glow,
      Matrix4f worldMatrix,
      Vec3d camera,
      Quaternionf cameraRotation,
      boolean soft
   ) {
      Vec3d position = lerp(fragment.previous, fragment.position, tickDelta);
      float life = fragmentAlpha(fragment, tickDelta);
      if (life <= 0.01F || fragment.style == FragmentStyle.DROPLET) {
         return;
      }
      if (fragment.settled) {
         position = position.add(0.0, 0.025 + fragment.size * (soft ? 1.8 : 1.05), 0.0);
      }
      float size = fragment.size * (fragment.style == FragmentStyle.SPARK ? (soft ? 9.0F : 4.0F) : (soft ? 5.7F : 2.55F));
      int alpha = (int)(life * (soft ? 22.0F : 62.0F));
      this.emitGlow(glow, worldMatrix, position, camera, cameraRotation, fragment.color, alpha, size, 0.0F);
   }

   private void renderWaveGeometry(
      ImpactWave wave,
      float tickDelta,
      VertexConsumer particles,
      Matrix4f worldMatrix,
      Vec3d camera
   ) {
      float localAge = wave.age + tickDelta - wave.delay;
      if (localAge < 0.0F) {
         return;
      }
      float duration = Math.max(1.0F, wave.life - wave.delay);
      float progress = MathHelper.clamp(localAge / duration, 0.0F, 1.0F);
      float fade = smoothStep(Math.min(1.0F, localAge / 2.5F)) * smoothStep(1.0F - progress);
      float easedProgress = 1.0F - (float)Math.pow(1.0F - progress, 3.0);
      float radius = MathHelper.lerp(easedProgress, wave.startRadius, wave.endRadius);
      drawHorizontalRing(
         particles,
         worldMatrix,
         wave.position,
         camera,
         radius,
         Math.max(0.012F, wave.width * (1.0F - progress * 0.65F)),
         withAlpha(wave.color, (int)(165 * fade))
      );
   }

   private void renderWaveGlow(
      ImpactWave wave,
      float tickDelta,
      VertexConsumer glow,
      Matrix4f worldMatrix,
      Vec3d camera,
      Quaternionf cameraRotation,
      boolean soft
   ) {
      float localAge = wave.age + tickDelta - wave.delay;
      if (localAge < 0.0F || wave.flashSize <= 0.0F) {
         return;
      }
      float progress = MathHelper.clamp(localAge / Math.max(1.0F, wave.life - wave.delay), 0.0F, 1.0F);
      float fade = smoothStep(Math.min(1.0F, localAge / 2.5F)) * smoothStep(1.0F - progress);
      float baseFlash = wave.flashSize * (0.45F + progress * 0.9F);

      float flash = baseFlash * (soft ? 2.55F : 0.82F);

      Vec3d position = wave.position.add(0.0, 0.11 + baseFlash * (soft ? 0.3 : 0.22), 0.0);
      this.emitGlow(glow, worldMatrix, position, camera, cameraRotation, wave.color,
         (int)((soft ? 22.0F : 54.0F) * fade), flash, 0.0F);
      if (!soft) {
         this.emitGlow(glow, worldMatrix, position, camera, cameraRotation, rgb(255, 255, 255),
            (int)(38.0F * fade), flash * 0.14F, 0.0F);
      }
   }

   private void renderDiamondGeometry(
      VertexConsumer particles,
      Matrix4f worldMatrix,
      Vec3d position,
      Vec3d camera,
      Quaternionf cameraRotation,
      int color,
      float size,
      float alpha,
      float spin
   ) {
      Matrix4f matrix = this.billboardMatrix(worldMatrix, position, camera, cameraRotation, spin);
      drawDiamondQuad(particles, matrix, size, size * 1.55F, withAlpha(color, (int)(220.0F * alpha)));
      drawDiamondQuad(particles, matrix, size * 0.34F, size * 0.92F, withAlpha(rgb(255, 255, 255), (int)(235.0F * alpha)));
   }

   private void emitGlow(
      VertexConsumer glow,
      Matrix4f worldMatrix,
      Vec3d position,
      Vec3d camera,
      Quaternionf cameraRotation,
      int color,
      int alpha,
      float size,
      float spin
   ) {
      if (alpha <= 0 || size <= 0.0F) {
         return;
      }
      drawGlowQuad(glow, this.billboardMatrix(worldMatrix, position, camera, cameraRotation, spin), size, color, alpha);
   }

   private Matrix4f billboardMatrix(Matrix4f worldMatrix, Vec3d position, Vec3d camera, Quaternionf cameraRotation, float spin) {
      this.billboardMatrix.set(worldMatrix)
         .translate((float)(position.x - camera.x), (float)(position.y - camera.y), (float)(position.z - camera.z))
         .rotate(cameraRotation);
      if (spin != 0.0F) {
         this.billboardMatrix.rotateZ((float)Math.toRadians(spin));
      }
      return this.billboardMatrix;
   }

   private static float bodyAlpha(FallingBody body, float tickDelta) {
      float age = body.age + tickDelta;
      float alpha = smoothStep(Math.min(1.0F, age / 8.0F))
         * smoothStep(MathHelper.clamp((body.maxAge - age) / 14.0F, 0.0F, 1.0F));
      if (body.impactAge >= 0) {
         float exit = 1.0F - (body.impactAge + tickDelta) / body.impactFadeTicks;
         alpha *= smoothStep(exit);
      }
      return alpha;
   }

   private static float fragmentAlpha(ImpactFragment fragment, float tickDelta) {
      float age = fragment.age + tickDelta;
      float fadeIn = smoothStep(Math.min(1.0F, age / 3.0F));
      float fadeOut = smoothStep(MathHelper.clamp((fragment.life - age) / 10.0F, 0.0F, 1.0F));
      return fadeIn * fadeOut;
   }

   private static float smoothStep(float value) {
      float t = MathHelper.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void drawRibbon(
      VertexConsumer buffer,
      Matrix4f matrix,
      Vec3d start,
      Vec3d end,
      Vec3d camera,
      float width,
      int startColor,
      int endColor
   ) {
      Vec3d direction = end.subtract(start);
      if (direction.lengthSquared() < 1.0E-7) {
         return;
      }
      direction = direction.normalize();
      Vec3d view = camera.subtract(start);
      if (view.lengthSquared() < 1.0E-7) {
         view = new Vec3d(0.0, 1.0, 0.0);
      } else {
         view = view.normalize();
      }
      Vec3d side = direction.crossProduct(view);
      if (side.lengthSquared() < 1.0E-7) {
         side = direction.crossProduct(new Vec3d(0.0, 1.0, 0.0));
      }
      if (side.lengthSquared() < 1.0E-7) {
         side = new Vec3d(1.0, 0.0, 0.0);
      } else {
         side = side.normalize();
      }

      Vec3d startOffset = side.multiply(width);
      Vec3d endOffset = side.multiply(width * 0.32F);
      vertex(buffer, matrix, start.add(startOffset).subtract(camera), startColor);
      vertex(buffer, matrix, start.subtract(startOffset).subtract(camera), startColor);
      vertex(buffer, matrix, end.subtract(endOffset).subtract(camera), endColor);
      vertex(buffer, matrix, end.add(endOffset).subtract(camera), endColor);
   }

   private static void drawHorizontalRing(
      VertexConsumer buffer,
      Matrix4f matrix,
      Vec3d center,
      Vec3d camera,
      float radius,
      float width,
      int color
   ) {
      double y = center.y + 0.018 - camera.y;
      float inner = Math.max(0.0F, radius - width);
      float outer = radius + width;
      for (int i = 0; i < RING_SEGMENTS; i++) {
         double cos0 = RING_COS[i];
         double sin0 = RING_SIN[i];
         double cos1 = RING_COS[i + 1];
         double sin1 = RING_SIN[i + 1];
         vertex(buffer, matrix, center.x + cos0 * outer - camera.x, y, center.z + sin0 * outer - camera.z, color);
         vertex(buffer, matrix, center.x + cos0 * inner - camera.x, y, center.z + sin0 * inner - camera.z, color);
         vertex(buffer, matrix, center.x + cos1 * inner - camera.x, y, center.z + sin1 * inner - camera.z, color);
         vertex(buffer, matrix, center.x + cos1 * outer - camera.x, y, center.z + sin1 * outer - camera.z, color);
      }
   }

   private static void drawDiamondQuad(VertexConsumer buffer, Matrix4f matrix, float width, float height, int color) {
      vertex(buffer, matrix, 0.0, height, 0.0, color);
      vertex(buffer, matrix, width, 0.0, 0.0, color);
      vertex(buffer, matrix, 0.0, -height, 0.0, color);
      vertex(buffer, matrix, -width, 0.0, 0.0, color);
   }

   private static void drawGlowQuad(VertexConsumer buffer, Matrix4f matrix, float size, int color, int alpha) {
      if (alpha <= 0) {
         return;
      }
      float half = size * 0.5F;
      int red = color >> 16 & 0xFF;
      int green = color >> 8 & 0xFF;
      int blue = color & 0xFF;
      buffer.vertex(matrix, -half, -half, 0.0F).texture(0.0F, 1.0F).color(red, green, blue, alpha);
      buffer.vertex(matrix, half, -half, 0.0F).texture(1.0F, 1.0F).color(red, green, blue, alpha);
      buffer.vertex(matrix, half, half, 0.0F).texture(1.0F, 0.0F).color(red, green, blue, alpha);
      buffer.vertex(matrix, -half, half, 0.0F).texture(0.0F, 0.0F).color(red, green, blue, alpha);
   }

   private static void vertex(VertexConsumer buffer, Matrix4f matrix, Vec3d point, int color) {
      vertex(buffer, matrix, point.x, point.y, point.z, color);
   }

   private static void vertex(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, int color) {
      buffer.vertex(matrix, (float)x, (float)y, (float)z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24);
   }

   private static Vec3d lerp(Vec3d from, Vec3d to, float delta) {
      return from.add(to.subtract(from).multiply(delta));
   }

   private static Vec3d safeNormalize(Vec3d vector, Vec3d fallback) {
      return vector.lengthSquared() < 1.0E-7 ? fallback : vector.normalize();
   }

   private static int rgb(int red, int green, int blue) {
      return 0xFF000000 | red << 16 | green << 8 | blue;
   }

   private static int withAlpha(int color, int alpha) {
      return MathHelper.clamp(alpha, 0, 255) << 24 | color & 0x00FFFFFF;
   }

   private BlockHitResult collideWithWorld(Vec3d from, Vec3d to, BlockPos.Mutable probe) {
      probe.set(MathHelper.floor(to.x), MathHelper.floor(to.y), MathHelper.floor(to.z));
      boolean nearSolid = !mc.world.getBlockState(probe).getCollisionShape(mc.world, probe).isEmpty();
      if (!nearSolid) {
         probe.set(
            MathHelper.floor((from.x + to.x) * 0.5),
            MathHelper.floor((from.y + to.y) * 0.5),
            MathHelper.floor((from.z + to.z) * 0.5)
         );
         nearSolid = !mc.world.getBlockState(probe).getCollisionShape(mc.world, probe).isEmpty();
      }
      if (!nearSolid) {
         return null;
      }

      BlockHitResult hit = mc.world.raycast(new RaycastContext(
         from,
         to,
         RaycastContext.ShapeType.COLLIDER,
         RaycastContext.FluidHandling.NONE,
         mc.player
      ));
      return hit.getType() == HitResult.Type.BLOCK ? hit : null;
   }

   private void resetEffect() {
      this.falling.clear();
      this.fragments.clear();
      this.waves.clear();
      this.spawnBudget = 0.0;
      this.trackedWorld = null;
   }

   private enum Preset {
      RAIN(2.15, 120, 18.0, 11.0, 8.0, 15.0),
      COMETS(0.14, 14, 23.0, 17.0, 12.0, 22.0),
      CRYSTAL_STORM(0.42, 36, 17.0, 14.0, 9.0, 18.0);

      private final double spawnRate;
      private final int maxBodies;
      private final double radius;
      private final double minHeight;
      private final double surfaceHeightMin;
      private final double surfaceHeightMax;

      Preset(double spawnRate, int maxBodies, double radius, double minHeight, double surfaceHeightMin, double surfaceHeightMax) {
         this.spawnRate = spawnRate;
         this.maxBodies = maxBodies;
         this.radius = radius;
         this.minHeight = minHeight;
         this.surfaceHeightMin = surfaceHeightMin;
         this.surfaceHeightMax = surfaceHeightMax;
      }

      private static Preset fromSetting() {
         if (preset.is("Rain")) {
            return RAIN;
         }
         if (preset.is("Crystal Storm")) {
            return CRYSTAL_STORM;
         }
         return COMETS;
      }
   }

   private enum FragmentStyle {
      DROPLET,
      SPARK,
      SHARD
   }

   private final class FallingBody {
      private final Preset type;
      private Vec3d position;
      private Vec3d previous;
      private Vec3d velocity;
      private final int color;
      private final float size;
      private final int maxAge;
      private final double phase;
      private final Deque<Vec3d> trail = new ArrayDeque<>(16);
      private final BlockPos.Mutable collisionProbe = new BlockPos.Mutable();
      private final int impactFadeTicks;
      private int age;
      private int impactAge = -1;

      private FallingBody(Preset type, Vec3d position, Vec3d velocity, int color, float size, int maxAge, double phase) {
         this.type = type;
         this.position = position;
         this.previous = position;
         this.velocity = velocity;
         this.color = color;
         this.size = size;
         this.maxAge = maxAge;
         this.phase = phase;
         this.impactFadeTicks = type == Preset.RAIN ? 4 : type == Preset.COMETS ? 8 : 6;
      }

      private BlockHitResult tick() {
         this.age++;
         this.previous = this.position;

         if (this.impactAge >= 0) {
            this.impactAge++;
            this.velocity = Vec3d.ZERO;

            if (!this.trail.isEmpty()) {
               this.trail.removeLast();
            }
            return null;
         }

         if (this.type == Preset.RAIN) {
            double wind = Math.sin(this.phase + this.age * 0.11) * 0.00075;
            this.velocity = new Vec3d((this.velocity.x + wind) * 0.992, this.velocity.y - 0.012, this.velocity.z * 0.992);
         } else if (this.type == Preset.COMETS) {
            double curve = Math.sin(this.phase + this.age * 0.075) * 0.0012;
            this.velocity = new Vec3d(this.velocity.x + curve, this.velocity.y - 0.021, this.velocity.z - curve * 0.55);
         } else {
            double spiral = Math.sin(this.phase + this.age * 0.18) * 0.0026;
            this.velocity = new Vec3d(this.velocity.x * 0.992 + spiral, this.velocity.y - 0.009, this.velocity.z * 0.992 + Math.cos(this.phase + this.age * 0.18) * 0.0026);
         }

         Vec3d next = this.position.add(this.velocity);
         BlockHitResult hit = collideWithWorld(this.position, next, this.collisionProbe);
         if (hit != null) {
            this.position = hit.getPos();
            return hit;
         }

         this.position = next;
         if (this.type != Preset.RAIN) {

            this.trail.addFirst(this.previous);
            while (this.trail.size() > (this.type == Preset.COMETS ? 14 : 6)) {
               this.trail.removeLast();
            }
         }
         return null;
      }

      private void beginImpact(Vec3d hitPosition) {
         this.position = hitPosition;
         this.velocity = Vec3d.ZERO;
         this.impactAge = 0;
      }

      private boolean expired() {
         if (this.impactAge >= 0) {
            return this.impactAge > this.impactFadeTicks;
         }
         if (this.age > this.maxAge || this.position.y < mc.world.getBottomY() - 4.0) {
            return true;
         }
         double maxDistance = this.type.radius + 42.0;
         return this.position.squaredDistanceTo(mc.player.getEntityPos()) > maxDistance * maxDistance;
      }
   }

   private final class ImpactFragment {
      private final FragmentStyle style;
      private Vec3d position;
      private Vec3d previous;
      private Vec3d velocity;
      private final int color;
      private final float size;
      private final int life;
      private final double gravity;
      private final float spin;
      private final BlockPos.Mutable collisionProbe = new BlockPos.Mutable();
      private int age;
      private int bounces;
      private boolean settled;

      private ImpactFragment(FragmentStyle style, Vec3d position, Vec3d velocity, int color, float size, int life, double gravity, float spin) {
         this.style = style;
         this.position = position;
         this.previous = position;
         this.velocity = velocity;
         this.color = color;
         this.size = size;
         this.life = life;
         this.gravity = gravity;
         this.spin = spin;
      }

      private void tick() {
         this.age++;
         this.previous = this.position;
         if (this.settled) {
            return;
         }
         this.velocity = new Vec3d(this.velocity.x * 0.975, this.velocity.y - this.gravity, this.velocity.z * 0.975);
         Vec3d next = this.position.add(this.velocity);
         BlockHitResult hit = collideWithWorld(this.position, next, this.collisionProbe);
         if (hit != null) {
            this.position = hit.getPos().add(0.0, 0.018, 0.0);
            if (this.bounces == 0 && this.style != FragmentStyle.DROPLET) {
               this.velocity = new Vec3d(this.velocity.x * 0.38, Math.abs(this.velocity.y) * 0.24, this.velocity.z * 0.38);
               this.bounces++;
            } else {
               this.velocity = Vec3d.ZERO;
               this.settled = true;
            }
         } else {
            this.position = next;
         }
      }

      private boolean expired() {
         return this.age > this.life;
      }
   }

   private static final class ImpactWave {
      private final Vec3d position;
      private final int color;
      private final float startRadius;
      private final float endRadius;
      private final float width;
      private final int life;
      private final int delay;
      private final float flashSize;
      private int age;

      private ImpactWave(Vec3d position, int color, float startRadius, float endRadius, float width, int life, int delay, float flashSize) {
         this.position = position;
         this.color = color;
         this.startRadius = startRadius;
         this.endRadius = endRadius;
         this.width = width;
         this.life = life;
         this.delay = delay;
         this.flashSize = flashSize;
      }
   }
}
