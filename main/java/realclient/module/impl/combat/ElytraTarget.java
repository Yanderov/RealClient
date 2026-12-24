package realclient.module.impl.combat;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.module.impl.combat.aura.AttackAura;

/**
 * Skycore ElytraTarget port: predicts the aura target's future position while
 * gliding (look-vector, movement-delta or Bravoffa head-rotation modes), keeps
 * motion-compatibility gating for ElytraMotion, and renders the predicted
 * position as a square or player-sized box with a smoothed visual position.
 * The gliding-velocity slowdown uses the exact tz flight simulation
 * (flightRaw/flightStep/limitResponseSpeed, constants decoded) hooked into
 * LivingEntity.calcGlidingVelocity; hh/hi booster branches stay inactive.
 */
@IModule(name = "ElytraTarget", description = "Преследует игрока на элитрах", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraTarget extends Module {

    private static ElytraTarget INSTANCE;

    public static Vec3d predictPos = Vec3d.ZERO;

    public final SliderSetting attackRange = new SliderSetting("Дистанция атаки", 3.0, 1.0, 5.0, 0.1);
    public final ModeSetting predictionMode = new ModeSetting("Режим предикта", "По взгляду", "По взгляду", "По движению", "Bravoffa");
    public final SliderSetting jarPredictStrength = new SliderSetting("Сила предикта", 3.0, 1.5, 10.0, 0.5);
    public final BooleanSetting drawPredict = new BooleanSetting("Рендерить предикт", true);
    public final BooleanSetting slowdown = new BooleanSetting("Замедление", true);
    public final ModeSetting marker = new ModeSetting("Отображение", "Модель игрока", "Квадрат", "Модель игрока");
    public final BooleanSetting filled = new BooleanSetting("Filled", false)
            .hidden(() -> !marker.is("Квадрат"));
    public final SliderSetting fillOpacity = new SliderSetting("Opacity", 35.0, 0.0, 100.0, 1.0)
            .hidden(() -> !(filled.get() && marker.is("Квадрат")));

    private LivingEntity visualTarget;
    private Vec3d currentVisualPos = Vec3d.ZERO;
    private Vec3d previousVisualPos = Vec3d.ZERO;
    private int visualTick;
    private boolean responsePending;

    private BufferAllocator allocator;
    private VertexConsumerProvider.Immediate immediate;

    private static final RenderPipeline LINE_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "elytra_target_line"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.LINES)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final RenderLayer LINE_LAYER = RenderLayer.of("elytra_target_line",
            RenderSetup.builder(LINE_PIPELINE).expectedBufferSize(1024).translucent().build());

    private static final RenderPipeline FILL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("realclient", "elytra_target_fill"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.LIGHTNING)
                    .build());
    private static final RenderLayer FILL_LAYER = RenderLayer.of("elytra_target_fill",
            RenderSetup.builder(FILL_PIPELINE).expectedBufferSize(2048).translucent().build());

    public ElytraTarget() {
        INSTANCE = this;
        addSettings(attackRange, predictionMode, jarPredictStrength, drawPredict, slowdown, marker, filled, fillOpacity);
    }

    public static ElytraTarget getInstance() {
        return INSTANCE;
    }

    /** Skycore ck.aura(): the combat aura module, or null. */
    public static AttackAura aura() {
        return AttackAura.getInstance();
    }

    @Override
    public void onDisable() {
        predictPos = Vec3d.ZERO;
        resetVisualPosition();
        responsePending = false;
        if (allocator != null) {
            try { allocator.close(); } catch (Throwable ignored) {
            }
            allocator = null;
            immediate = null;
        }
        super.onDisable();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        preTick();
    }

    private void preTick() {
        if (!enable) return;
        if (mc.player == null) return;
        if (!mc.player.isGliding()) {
            responsePending = false;
        }
    }

    public boolean isOvertakeActive() {
        return enable && responsePending;
    }

    private boolean isBravoffa() {
        return predictionMode.is("Bravoffa");
    }

    static boolean isBelowMotionLimit(double speedBps) {
        return Double.isFinite(speedBps) && speedBps < 20.0;
    }

    public static double speedBps(LivingEntity entity) {
        if (entity == null) return Double.POSITIVE_INFINITY;
        Vec3d delta = entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ);
        return Math.hypot(delta.x, delta.z) * 20.0;
    }

    public boolean isMotionCompatible(LivingEntity entity) {
        if (entity == null) return true;
        if (!entity.isGliding()) return true;
        if (isOvertakeActive() && isBravoffa()) return true;
        return isBelowMotionLimit(speedBps(entity));
    }

    public boolean isPredicting(LivingEntity entity) {
        if (entity == null) return false;
        if (mc.player == null || !mc.player.isGliding()) return false;
        return isBravoffa() || isMotionCompatible(entity);
    }

    public Vec3d predict(LivingEntity entity, Vec3d base) {
        if (entity == null || base == null) return base;
        if (isBravoffa()) {
            Vec3d look = Vec3d.fromPolar(entity.getPitch(), entity.getHeadYaw());
            return base.add(look.multiply(jarPredictStrength.get()));
        }
        if (predictionMode.is("По движению")) {
            Vec3d delta = entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ);
            return base.add(delta);
        }
        // "По взгляду"
        if (!isPredicting(entity)) return base;
        return base.add(entity.getRotationVector().multiply(jarPredictStrength.get()));
    }

    public Vec3d predictDonor(LivingEntity entity) {
        if (entity == null) return null;
        if (mc.player != null && mc.player.isGliding()) {
            return predict(entity, entity.getEyePos());
        }
        Vec3d base = entity.getEntityPos().add(0.0, entity.getHeight() / 2.0, 0.0);
        return predict(entity, base);
    }

    /** Skycore: a firework was used on the aura target — arm the overtake response when in attack range. */
    public void onFirework(LivingEntity entity) {
        if (entity == null || mc.player == null) return;
        AttackAura aura = aura();
        LivingEntity current = aura != null ? aura.getTarget() : null;
        if (entity != current) return;
        Vec3d eye = mc.player.getEyePos();
        Vec3d closest = closestPoint(eye, entity.getBoundingBox());
        responsePending = eye.distanceTo(closest) <= attackRange.get();
    }

    public Vec3d onGlidingVelocity(Vec3d velocity) {
        if (!enable || mc.player == null || !mc.player.isGliding()) return velocity;
        if (!responsePending) return velocity;
        responsePending = false;

        AttackAura aura = aura();
        LivingEntity target = aura != null ? aura.getTarget() : null;
        Vec3d look = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
        double scaleH = 1.7;
        double scaleY = 1.7;

        if (slowdown.get() && target != null) {
            Vec3d eye = mc.player.getEyePos();
            Vec3d targetEye = target.getEyePos();
            if (eye.distanceTo(targetEye.add(target.getVelocity())) < 2.0) {
                float len = (float) target.getVelocity().length();
                scaleH = len;
                scaleY = len;
            }
            Vec3d desired = flightStep(mc.player, look.multiply(scaleH, scaleY, scaleH), 1.0);
            return limitResponseSpeed(velocity, desired);
        }

        if (target == null) return velocity;
        Vec3d stepped = flightStep(mc.player, mc.player.getVelocity(), 3.2);
        Vec3d tiny = target.getVelocity().multiply(1.0E-5);
        if (mc.player.getEyePos().distanceTo(target.getEyePos().add(target.getVelocity())) < 4.5
                && target.isGliding()
                && Math.hypot(target.getVelocity().x, target.getVelocity().z) != 0.0) {
            return limitResponseSpeed(velocity, stepped.add(tiny));
        }
        return velocity;
    }

    /** tz.flightStep: flightRaw(player, velocity, scale, 0.04) with vanilla drag factors. */
    public Vec3d flightStep(ClientPlayerEntity player, Vec3d velocity, double scale) {
        Vec3d raw = flightRaw(player, velocity, scale, 0.04);
        return raw.multiply(0.9900000095367432, 0.9800000190734863, 0.9900000095367432);
    }

    /** tz.flightRaw: one vanilla gliding physics step with thrust scale parameters. */
    public Vec3d flightRaw(ClientPlayerEntity player, Vec3d velocity, double scaleA, double scaleB) {
        Vec3d look = player.getRotationVector();
        float pitchRad = player.getPitch() * 0.017453292F;
        double lookH = Math.sqrt(look.x * look.x + look.z * look.z);
        double velH = velocity.horizontalLength();
        double gravity = player.getAttributeValue(EntityAttributes.GRAVITY);
        if (player.hasStatusEffect(StatusEffects.SLOW_FALLING)) {
            gravity = Math.min(gravity, 0.01);
        }
        double cosSq = MathHelper.square(Math.cos(pitchRad));
        Vec3d v = velocity.add(0.0, gravity * (-1.0 + cosSq * 0.75), 0.0);
        if (v.y < 0.0 && lookH > 0.0) {
            double lift = v.y * -0.1 * cosSq;
            v = v.add(look.x * lift / lookH, lift, look.z * lift / lookH);
        }
        if (pitchRad < 0.0F && lookH > 0.0) {
            double thrust = velH * (-MathHelper.sin(pitchRad)) * scaleB;
            v = v.add(-look.x * thrust / lookH, thrust * scaleA, -look.z * thrust / lookH);
        }
        if (!(lookH > 0.0)) return v;
        return v.add((look.x / lookH * velH - v.x) * 0.1, 0.0, (look.z / lookH * velH - v.z) * 0.1);
    }

    /** tz.limitResponseSpeed: scale desired horizontal velocity down to the current speed when faster. */
    public static Vec3d limitResponseSpeed(Vec3d current, Vec3d desired) {
        double currentH = current.horizontalLength();
        double desiredH = desired.horizontalLength();
        if (desiredH <= currentH) return desired;
        double scale = currentH / desiredH;
        return new Vec3d(desired.x * scale, desired.y, desired.z * scale);
    }

    public void renderPredictCube(EventRender3D event) {
        if (!drawPredict.get() || mc.player == null || mc.world == null) {
            predictPos = Vec3d.ZERO;
            resetVisualPosition();
            return;
        }
        AttackAura aura = aura();
        LivingEntity target = aura != null ? aura.getTarget() : null;
        if (target == null) {
            predictPos = Vec3d.ZERO;
            resetVisualPosition();
            return;
        }

        Vec3d donor = predictDonor(target);
        if (donor == null) {
            predictPos = Vec3d.ZERO;
            resetVisualPosition();
            return;
        }
        predictPos = donor;

        float partial = event.getTickDelta();
        Vec3d visual = smoothVisualPosition(target, donor, partial, mc.player.age);
        int color = vibrantThemeColor(Renderer2D.ColorUtil.getClientColor());

        float w = target.getWidth();
        float h = target.getHeight();
        Box box = new Box(
                visual.x - w / 2.0, visual.y - h / 2.0, visual.z - w / 2.0,
                visual.x + w / 2.0, visual.y + h / 2.0, visual.z + w / 2.0);

        if (allocator == null) {
            allocator = new BufferAllocator(8192);
            immediate = VertexConsumerProvider.immediate(allocator);
        }
        try {
            Matrix4f matrix = event.getMatrixStack().peek().getPositionMatrix();
            Vec3d camera = event.getCameraPos();

            boolean showFilled = marker.is("Квадрат") && filled.get();
            if (showFilled) {
                int fillColor = withAlpha(color, (int) Math.round(fillOpacity.get() * 2.549999952316284));
                VertexConsumer fillBuffer = immediate.getBuffer(FILL_LAYER);
                emitFilledBox(fillBuffer, matrix, box, camera, fillColor);
            }
            VertexConsumer lineBuffer = immediate.getBuffer(LINE_LAYER);
            emitBoxLines(lineBuffer, matrix, box, camera, color);
            immediate.draw();
        } catch (Throwable error) {
            if (allocator != null) {
                try { allocator.close(); } catch (Throwable ignored) {
                }
                allocator = null;
                immediate = null;
            }
        }
    }

    @EventInit
    public void onRender(EventRender3D event) {
        if (enable) {
            renderPredictCube(event);
        }
    }

    private Vec3d smoothVisualPosition(LivingEntity entity, Vec3d pos, float partial, int tick) {
        if (entity == null || pos == null) return null;
        if (visualTarget != entity) {
            visualTarget = entity;
            currentVisualPos = pos;
            previousVisualPos = currentVisualPos;
            visualTick = tick;
        } else if (tick != visualTick) {
            previousVisualPos = currentVisualPos;
            currentVisualPos = pos;
            visualTick = tick;
        }
        float t = MathHelper.clamp(partial, 0.0F, 1.0F);
        return previousVisualPos.lerp(currentVisualPos, t);
    }

    private void resetVisualPosition() {
        visualTarget = null;
        currentVisualPos = Vec3d.ZERO;
        previousVisualPos = currentVisualPos;
        visualTick = 0;
    }

    static Vec3d closestPoint(Vec3d point, Box box) {
        return new Vec3d(
                MathHelper.clamp(point.x, box.minX, box.maxX),
                MathHelper.clamp(point.y, box.minY, box.maxY),
                MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    static int vibrantThemeColor(int argb) {
        float[] hsb = java.awt.Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
        hsb[1] = Math.min(1.0F, hsb[1] * 1.15F + 0.05F);
        hsb[2] = Math.min(1.0F, hsb[2] * 1.1F);
        int rgb = java.awt.Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        return (argb & 0xFF000000) | (rgb & 0x00FFFFFF);
    }

    static int withAlpha(int argb, int alpha) {
        int a = MathHelper.clamp(alpha, 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private void emitBoxLines(VertexConsumer buf, Matrix4f matrix, Box box, Vec3d camera, int argb) {
        float r = ((argb >> 16) & 0xFF) / 255.0F;
        float g = ((argb >> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        float a = ((argb >> 24) & 0xFF) / 255.0F;
        if (a == 0.0F) a = 1.0F;
        float x0 = (float) (box.minX - camera.x), x1 = (float) (box.maxX - camera.x);
        float y0 = (float) (box.minY - camera.y), y1 = (float) (box.maxY - camera.y);
        float z0 = (float) (box.minZ - camera.z), z1 = (float) (box.maxZ - camera.z);
        emitLine(buf, matrix, x0, y0, z0, x1, y0, z0, r, g, b, a);
        emitLine(buf, matrix, x0, y1, z0, x1, y1, z0, r, g, b, a);
        emitLine(buf, matrix, x0, y0, z1, x1, y0, z1, r, g, b, a);
        emitLine(buf, matrix, x0, y1, z1, x1, y1, z1, r, g, b, a);
        emitLine(buf, matrix, x0, y0, z0, x0, y1, z0, r, g, b, a);
        emitLine(buf, matrix, x1, y0, z0, x1, y1, z0, r, g, b, a);
        emitLine(buf, matrix, x0, y0, z1, x0, y1, z1, r, g, b, a);
        emitLine(buf, matrix, x1, y0, z1, x1, y1, z1, r, g, b, a);
        emitLine(buf, matrix, x0, y0, z0, x0, y0, z1, r, g, b, a);
        emitLine(buf, matrix, x1, y0, z0, x1, y0, z1, r, g, b, a);
        emitLine(buf, matrix, x0, y1, z0, x0, y1, z1, r, g, b, a);
        emitLine(buf, matrix, x1, y1, z0, x1, y1, z1, r, g, b, a);
    }

    private void emitLine(VertexConsumer buf, Matrix4f matrix,
                          float x0, float y0, float z0, float x1, float y1, float z1,
                          float r, float g, float b, float a) {
        buf.vertex(matrix, x0, y0, z0).color(r, g, b, a);
        buf.vertex(matrix, x1, y1, z1).color(r, g, b, a);
    }

    private void emitFilledBox(VertexConsumer buf, Matrix4f matrix, Box box, Vec3d camera, int argb) {
        float r = ((argb >> 16) & 0xFF) / 255.0F;
        float g = ((argb >> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        float a = ((argb >> 24) & 0xFF) / 255.0F;
        float x0 = (float) (box.minX - camera.x), x1 = (float) (box.maxX - camera.x);
        float y0 = (float) (box.minY - camera.y), y1 = (float) (box.maxY - camera.y);
        float z0 = (float) (box.minZ - camera.z), z1 = (float) (box.maxZ - camera.z);
        // -z, +z, -x, +x, -y, +y faces
        emitQuad(buf, matrix, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a);
        emitQuad(buf, matrix, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, r, g, b, a);
        emitQuad(buf, matrix, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, r, g, b, a);
        emitQuad(buf, matrix, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        emitQuad(buf, matrix, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, r, g, b, a);
        emitQuad(buf, matrix, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a);
    }

    private void emitQuad(VertexConsumer buf, Matrix4f matrix,
                          float ax, float ay, float az, float bx, float by, float bz,
                          float cx, float cy, float cz, float dx, float dy, float dz,
                          float r, float g, float b, float a) {
        buf.vertex(matrix, ax, ay, az).color(r, g, b, a);
        buf.vertex(matrix, bx, by, bz).color(r, g, b, a);
        buf.vertex(matrix, cx, cy, cz).color(r, g, b, a);
        buf.vertex(matrix, dx, dy, dz).color(r, g, b, a);
    }
}
