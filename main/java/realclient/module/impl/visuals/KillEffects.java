package realclient.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;

/**
 * Порт KillEffects из Dimasik (Mojang -> Yarn), настройки и логика verbatim.
 * Отдельный модуль (не трогает существующий KillEffect).
 *
 * ОТКЛОНЕНИЯ: AttackPhaseEvent.POST -> AttackEvent; AttackAura.getEntity() -> AttackAura.target;
 * ParticlesState меш -> пересборка из рендерера сущности (model.render, захват байтов вершин);
 * MeshData->BuiltBuffer, UniformBuffer -> прямой GpuBuffer + sequential index;
 * HitEffectEntry.evaluate(4096) -> squaredDistanceTo <= 4096; Disconnect -> очистка на смене мира;
 * ColorUtil.sample/resolve -> локальные sampleColor/withAlpha.
 */
@IModule(name = "KillEffects", description = "Эффекты при убийстве и тотеме", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class KillEffects extends Module {
    private static final Identifier BURST_SHADER = Identifier.of("realclient", "core/kill_burst");
    private static final Identifier MODEL_SHADER = Identifier.of("realclient", "core/dead_chams");

    private static final RenderPipeline BURST_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/kill_burst"))
                    .withVertexShader(Identifier.of("realclient", "core/dead_chams"))
                    .withFragmentShader(BURST_SHADER)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.ADDITIVE)
                    .build());
    private static final RenderPipeline MODEL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/kill_model"))
                    .withVertexShader(Identifier.of("realclient", "core/dead_chams"))
                    .withFragmentShader(MODEL_SHADER)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());

    private final ModeSetting mode = new ModeSetting("Режим", "Зеркальный Раскол",
            "Зеркальный Раскол", "Глитч-Распад", "Небесное Копьё", "Сверхновая Звезда");
    private final BooleanSetting bezMobov = new BooleanSetting("Без мобов", false);
    private final BooleanSetting effectTotema = new BooleanSetting("Эффект тотема", true);
    private final BooleanSetting autoColorPod = new BooleanSetting("Авто цвет под тему", true);
    private final HueSetting color = hueSetting("Цвет", -8585238, () -> !autoColorPod.get());
    private final SliderSetting sizeOption = new SliderSetting("Размер", 1.0, 0.4, 2.0, 0.05);
    private final SliderSetting dlitelnost = new SliderSetting("Длительность", 1.8, 0.6, 4.0, 0.1);
    private final SliderSetting density = new SliderSetting("Плотность", 1.0, 0.4, 2.0, 0.1);

    private final List<TrackedState> states = new ArrayList<>();
    private final List<Bounds> boundsItems = new ArrayList<>();
    private Object level;
    private BufferAllocator allocator;
    private GpuBuffer vertexBuffer;
    private int vertexCapacity;

    private static final Matrix4f MATRIX = new Matrix4f();
    private static final int[] INTS = new int[]{0, 1, 1, 2, 2, 3, 3, 0, 4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7};
    private static final float[] FLOATS = new float[]{-1.0F, 1.0F, 1.0F, -1.0F, -1.0F, 1.0F, 1.0F, -1.0F};
    private static final float[] FLOATS_VALUE = new float[]{0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F};
    private static final float[] FLOATS_STATE = new float[]{-1.0F, -1.0F, 1.0F, 1.0F, -1.0F, -1.0F, 1.0F, 1.0F};
    private static final float[] FLOATS_DATA = new float[]{
            1.0F, 0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, -1.0F
    };
    private final Matrix4f matrix = new Matrix4f();
    private final Matrix4f matrix4f = new Matrix4f();
    private final Vector4f vec = new Vector4f();
    private final Vector3f vector3f = new Vector3f();
    private final Vector3f currentVector3f = new Vector3f();
    private final Vector3f lastVector3f = new Vector3f();

    private static HueSetting hueSetting(String name, int argb, java.util.function.Supplier<Boolean> hidden) {
        float[] hsb = java.awt.Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
        HueSetting s = new HueSetting(name, hsb[0] * 106.0F, hsb[1], hsb[2]);
        s.alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        s.hidden(hidden);
        return s;
    }

    private int themeMain() { return Renderer2D.ColorUtil.getClientColor() | 0xFF000000; }
    private int themeMainTwo() { return Renderer2D.ColorUtil.getClientColor2() | 0xFF000000; }
    private int customColor() { return color.getRGBAWithAlpha(); }

    private static int sampleColor(int from, int to, float t) {
        float f = MathHelper.clamp(t, 0.0F, 1.0F);
        int r = (int) Math.round(((from >> 16) & 0xFF) * (1.0F - f) + ((to >> 16) & 0xFF) * f);
        int g = (int) Math.round(((from >> 8) & 0xFF) * (1.0F - f) + ((to >> 8) & 0xFF) * f);
        int b = (int) Math.round((from & 0xFF) * (1.0F - f) + (to & 0xFF) * f);
        int a = (int) Math.round((((from >>> 24) & 0xFF)) * (1.0F - f) + (((to >>> 24) & 0xFF)) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int argb, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255.0F), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public KillEffects() {
        addSettings(new Setting[]{mode, bezMobov, effectTotema, autoColorPod, color, sizeOption, dlitelnost, density});
    }

    @Override
    public void onDisable() {
        clear();
        closeBuffers();
        super.onDisable();
    }

    private void closeBuffers() {
        if (vertexBuffer != null && !vertexBuffer.isClosed()) vertexBuffer.close();
        vertexBuffer = null;
        vertexCapacity = 0;
        if (allocator != null) {
            allocator.close();
            allocator = null;
        }
    }

    private void clear() {
        states.clear();
        boundsItems.clear();
        level = null;
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (!enable || mc.player == null || mc.world == null) return;
        if (event.getTarget() instanceof LivingEntity entity && entity.isAlive()) {
            if (isEntityValid(entity)) {
                if (level != mc.world) {
                    clear();
                    level = mc.world;
                }
                TrackedState state = resolveState(entity);
                if (state == null) states.add(new TrackedState(entity));
                else state.timestamp = System.currentTimeMillis();
            }
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || event.isCancelled()) return;
        if (event.getPacket() instanceof EntityStatusS2CPacket packet) {
            int status = packet.getStatus();
            if (status != 35 && status != 3) return;
            if (mc.world == null) return;
            Object worldAt = mc.world;
            mc.execute(() -> {
                if (!enable || mc.world != worldAt || level != worldAt) return;
                if (packet.getEntity(mc.world) instanceof LivingEntity entity) {
                    TrackedState state = resolveState(entity);
                    if (state != null && System.currentTimeMillis() - state.timestamp < 2500L) {
                        if (status == 35) {
                            if (effectTotema.get()) renderLiving(entity);
                        } else {
                            states.remove(state);
                            renderLiving(entity);
                        }
                    }
                }
            });
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (level != null) {
            if (mc.player != null && mc.world == level) {
                long now = System.currentTimeMillis();
                if (!states.isEmpty()) {
                    LivingEntity auraTarget = realclient.module.impl.combat.aura.AttackAura.target;
                    Iterator<TrackedState> it = states.iterator();
                    while (it.hasNext()) {
                        TrackedState state = it.next();
                        LivingEntity other = state.entity;
                        if (now - state.timestamp >= 2500L) it.remove();
                        else if (other.getHealth() <= 0.0F) {
                            it.remove();
                            renderLiving(other);
                        } else if (other.isRemoved()) it.remove();
                        else if (other == auraTarget) state.timestamp = now;
                    }
                }
                boundsItems.removeIf(b -> now - b.start() >= b.life());
                if (states.isEmpty() && boundsItems.isEmpty()) level = null;
            } else {
                clear();
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (boundsItems.isEmpty() || level != mc.world) return;
        Vec3d cameraPos = event.getCameraPos();
        Matrix4f pose = event.getMatrixStack().peek().getPositionMatrix();
        long now = System.currentTimeMillis();
        double maxDistSq = 4096.0;

        for (Bounds bounds : boundsItems) {
            if (bounds.mesh() != null && !(cameraPos.squaredDistanceTo(bounds.base()) > maxDistSq)) {
                float progress = (float) (now - bounds.start()) / (float) bounds.life();
                if (progress >= 0.0F && progress < 1.0F) {
                    drawBounds(bounds, pose, cameraPos, progress);
                }
            }
        }

        BufferBuilder builder = null;
        for (Bounds bounds : new ArrayList<>(boundsItems)) {
            if (cameraPos.squaredDistanceTo(bounds.base()) > maxDistSq) continue;
            float progress = (float) (now - bounds.start()) / (float) bounds.life();
            if (progress < 0.0F || progress >= 1.0F) continue;
            if (builder == null) {
                ensureAllocator();
                builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            }
            matrix.set(pose)
                    .translate((float) (bounds.base().x - cameraPos.x), (float) (bounds.base().y - cameraPos.y + 0.035F), (float) (bounds.base().z - cameraPos.z));
            matrix.rotateY(bounds.yaw()).scale(bounds.scale());
            float fade = Math.min(1.0F, (1.0F - progress) * 2.5F);
            switch (bounds.style()) {
                case "Зеркальный Раскол" -> interpolateVertices(builder, bounds, progress, fade);
                case "Глитч-Распад" -> processVerticesGlitch(builder, bounds, progress, fade);
                case "Небесное Копьё" -> applySpear(builder, bounds, progress, fade);
                case "Сверхновая Звезда" -> handleSupernova(builder, bounds, progress, fade);
                default -> {
                }
            }
        }
        if (builder != null) drawBuilder(builder, null, "killBursts", BURST_PIPELINE);
    }

    private void ensureAllocator() {
        if (allocator == null) allocator = new BufferAllocator(524288);
    }

    private boolean isEntityValid(LivingEntity entity) {
        return entity != null && entity != mc.player && (!bezMobov.get() || entity instanceof PlayerEntity);
    }

    private TrackedState resolveState(LivingEntity entity) {
        for (TrackedState state : states) if (state.entity == entity) return state;
        return null;
    }

    private void renderLiving(LivingEntity entity) {
        if (!isEntityValid(entity) || mc.world == null) return;
        String style = mode.get();
        int count = Math.round(32.0F * density.get().floatValue());
        int tint = autoColorPod.get() ? themeMain() : customColor();
        int accent = autoColorPod.get() ? themeMainTwo() : tint;
        float phase = ThreadLocalRandom.current().nextFloat() * (float) (Math.PI * 2);
        int[] colors = new int[count];
        for (int i = 0; i < colors.length; i++) colors[i] = sampleColor(tint, accent, hash01(i * 0.41421357F + phase));
        float height = Math.max(0.8F, entity.getHeight()) * 0.48F;
        CapturedMesh mesh = captureMesh(entity);
        long now = System.currentTimeMillis();
        if (boundsItems.size() >= 12) boundsItems.remove(0);
        boundsItems.add(new Bounds(entity.getEntityPos(), height, style, tint, accent,
                sizeOption.get().floatValue(), count, colors, now,
                Math.round(dlitelnost.get().floatValue() * 1000.0F), phase,
                -entity.getBodyYaw() * (float) (Math.PI / 180.0), mesh));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private CapturedMesh captureMesh(LivingEntity entity) {
        try {
            var renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof net.minecraft.client.render.entity.LivingEntityRenderer<?, ?, ?> livingRenderer)) return null;
            EntityModel model = (EntityModel) livingRenderer.getModel();
            if (model == null) return null;
            LivingEntityRenderState state = new LivingEntityRenderState();
            try {
                var method = renderer.getClass().getMethod("createRenderState");
                Object created = method.invoke(renderer);
                if (created instanceof LivingEntityRenderState s) {
                    state = s;
                    var typed = (net.minecraft.client.render.entity.EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
                    typed.updateRenderState(entity, state, 1.0F);
                }
            } catch (Throwable ignored) {
            }
            model.setAngles(state);
            ensureAllocator();
            BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            MatrixStack matrices = new MatrixStack();
            matrices.push();
            model.render(matrices, builder, 15728880, 0, 0xFFFFFFFF);
            matrices.pop();
            BuiltBuffer built = builder.end();
            if (built == null) return null;
            ByteBuffer vertices = built.getBuffer().duplicate();
            Identifier texture = entity instanceof PlayerEntity pl
                    ? ((net.minecraft.client.network.AbstractClientPlayerEntity) pl).getSkin().body().texturePath()
                    : null;
            CapturedMesh captured = new CapturedMesh(vertices, texture);
            built.close();
            return captured;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void drawBounds(Bounds bounds, Matrix4f pose, Vec3d cameraPos, float progress) {
        float dx = (float) (bounds.base().x - cameraPos.x);
        float dy = (float) (bounds.base().y - cameraPos.y);
        float dz = (float) (bounds.base().z - cameraPos.z);
        switch (bounds.style()) {
            case "Зеркальный Раскол" -> {
                if (progress >= 0.22F) return;
                float grow = smoothRange(0.0F, 0.17F, progress);
                float fade = (1.0F - smoothRange(0.17F, 0.22F, progress)) * 0.92F;
                if (fade <= 0.01F) return;
                float jx = MathHelper.sin(progress * 240.0F) * grow * 0.016F;
                float jz = MathHelper.cos(progress * 210.0F) * grow * 0.016F;
                matrix.set(pose).translate(dx + jx, dy, dz + jz);
                drawMesh(bounds, matrix, withAlpha(sampleColor(bounds.tint(), -1, 0.35F + grow * 0.55F), fade));
            }
            case "Сверхновая Звезда" -> {
                if (progress >= 0.23F) return;
                float grow = smoothRange(0.0F, 0.14F, progress);
                float fade = (1.0F - smoothRange(0.08F, 0.23F, progress)) * 0.92F;
                if (fade <= 0.01F) return;
                matrix.set(pose).translate(dx, dy, dz);
                drawMesh(bounds, matrix, withAlpha(sampleColor(bounds.tint(), -1, 0.35F + grow * 0.65F), fade));
            }
            case "Глитч-Распад" -> {
                if (progress >= 0.38F) return;
                float weight = smoothRange(0.0F, 0.28F, progress);
                float fade = 1.0F - smoothRange(0.18F, 0.38F, progress);
                if (fade <= 0.01F) return;
                float spread = (0.06F + weight * 0.24F) * bounds.scale();
                float cos = MathHelper.cos(bounds.yaw());
                float negSin = -MathHelper.sin(bounds.yaw());
                float jitter = MathHelper.sin(progress * 220.0F + bounds.phase()) * weight * 0.12F * bounds.scale();
                ensureAllocator();
                BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
                matrix.set(pose).translate(dx - cos * spread, dy + 0.02F * weight, dz - negSin * spread);
                bounds.mesh().render(builder, matrix, withAlpha(0xFF00E5FF, fade * 0.52F));
                matrix.set(pose).translate(dx + cos * spread, dy - 0.015F * weight, dz + negSin * spread);
                bounds.mesh().render(builder, matrix, withAlpha(0xFFFF3860, fade * 0.52F));
                matrix.set(pose).translate(dx + cos * jitter, dy, dz + negSin * jitter);
                bounds.mesh().render(builder, matrix, withAlpha(sampleColor(bounds.tint(), -1, 0.45F + weight * 0.45F), fade * 0.78F));
                drawBuilder(builder, bounds.mesh().texture(), "killModel", MODEL_PIPELINE);
            }
            case "Небесное Копьё" -> {
                if (progress >= 0.25F) return;
                float fade = (1.0F - smoothRange(0.14F, 0.25F, progress)) * 0.9F;
                if (fade <= 0.01F) return;
                matrix.set(pose).translate(dx, dy, dz);
                int tint = progress >= 0.14F ? -1 : sampleColor(bounds.tint(), -1, 0.45F + progress * 3.0F);
                drawMesh(bounds, matrix, withAlpha(tint, fade));
            }
            default -> {
            }
        }
    }

    private void drawMesh(Bounds bounds, Matrix4f mat, int tintWithAlpha) {
        ensureAllocator();
        BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        bounds.mesh().render(builder, mat, tintWithAlpha);
        drawBuilder(builder, bounds.mesh().texture(), "killModel", MODEL_PIPELINE);
    }

    private void drawBuilder(BufferBuilder builder, Identifier textureId, String label, RenderPipeline pipeline) {
        BuiltBuffer built = builder.end();
        if (built == null) return;
        try {
            var params = built.getDrawParameters();
            int indexCount = params.indexCount();
            if (indexCount <= 0) return;
            ByteBuffer verts = built.getBuffer().duplicate();
            int bytes = verts.remaining();
            if (vertexBuffer == null || vertexCapacity < bytes) {
                if (vertexBuffer != null && !vertexBuffer.isClosed()) vertexBuffer.close();
                vertexBuffer = RenderSystem.getDevice().createBuffer(() -> "kill-effects-verts",
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, bytes);
                vertexCapacity = bytes;
            }
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(vertexBuffer.slice(), verts);
            var sequential = RenderSystem.getSequentialBuffer(params.mode());
            GpuBuffer indexBuffer = sequential.getIndexBuffer(indexCount);
            Framebuffer fb = mc.getFramebuffer();
            if (fb == null) return;
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            try (RenderPass pass = encoder.createRenderPass(() -> label, fb.getColorAttachmentView(), OptionalInt.empty(),
                    fb.getDepthAttachmentView(), OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                pass.setPipeline(pipeline);
                if (textureId != null) {
                    var texture = mc.getTextureManager().getTexture(textureId);
                    if (texture != null) pass.bindTexture("Sampler0", texture.getGlTextureView(), texture.getSampler());
                }
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indexBuffer, sequential.getIndexType());
                pass.drawIndexed(indexCount, 1, 0, 0);
            }
        } finally {
            built.close();
        }
    }

    private static void handleVector4f(Vector4f out, int argb, float alpha) {
        out.set((argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F, alpha);
    }

    private void vertex(BufferBuilder builder, Matrix4f mat, float x, float y, float z, float u, float v, Vector4f color) {
        builder.vertex(mat, x, y, z).texture(u, v).color(color.x, color.y, color.z, color.w);
    }

    private void quadCenter(BufferBuilder builder, Matrix4f mat, Vector4f color, float x, float y, float z, float halfW, float halfH) {
        vertex(builder, mat, x - halfW, y - halfH, z, 0.0F, 0.0F, color);
        vertex(builder, mat, x - halfW, y + halfH, z, 0.0F, 1.0F, color);
        vertex(builder, mat, x + halfW, y + halfH, z, 1.0F, 1.0F, color);
        vertex(builder, mat, x + halfW, y - halfH, z, 1.0F, 0.0F, color);
    }

    private void applyBillboard(BufferBuilder builder, Matrix4f mat, float x, float y, float z,
                                float scale, float offset, float factorCount, int texIndex, int argb, float alpha, float coordScale) {
        if (!(alpha <= 0.005F) && !(offset <= 0.001F)) {
            vector3f.set(x, y, z);
            currentVector3f.set(scale, offset, factorCount);
            mat.transformPosition(vector3f);
            mat.transformPosition(currentVector3f);
            float amount = currentVector3f.x - vector3f.x;
            float weight = currentVector3f.y - vector3f.y;
            float len = (float) Math.hypot(amount, weight);
            if (len >= 1.0E-4F) {
                float half = alpha * coordScale;
                float zOff = -weight / len * half;
                float xOff = amount / len * half;
                float texU = texIndex * 2.0F;
                handleVector4f(vec, argb, alpha);
                vertex(builder, MATRIX, vector3f.x - zOff, vector3f.y - xOff, vector3f.z, texU, 0.0F, vec);
                vertex(builder, MATRIX, vector3f.x + zOff, vector3f.y + xOff, vector3f.z, texU + 1.0F, 0.0F, vec);
                vertex(builder, MATRIX, currentVector3f.x + zOff, currentVector3f.y + xOff, currentVector3f.z, texU + 1.0F, 1.0F, vec);
                vertex(builder, MATRIX, currentVector3f.x - zOff, currentVector3f.y - xOff, currentVector3f.z, texU, 1.0F, vec);
            }
        }
    }

    private void applyBillboard2(BufferBuilder builder, Matrix4f mat, float x, float y, float z,
                                 float scale, float offset, float vertical, int texIndex, int argb, float alpha, float coordScale) {
        if (!(alpha <= 0.005F) && !(scale <= 0.002F) && !(offset <= 0.002F)) {
            vector3f.set(x, y, z);
            mat.transformPosition(vector3f);
            float widthPx = scale * coordScale;
            float heightPx = offset * coordScale;
            float cos = vertical == 0.0F ? 1.0F : MathHelper.cos(vertical);
            float sin = vertical == 0.0F ? 0.0F : MathHelper.sin(vertical);
            float yOff = widthPx * cos;
            float zOff = widthPx * sin;
            float xOff = -heightPx * sin;
            float yOff2 = heightPx * cos;
            float texU = texIndex * 2.0F;
            handleVector4f(vec, argb, alpha);
            vertex(builder, MATRIX, vector3f.x - yOff - xOff, vector3f.y - zOff - yOff2, vector3f.z, texU, 0.0F, vec);
            vertex(builder, MATRIX, vector3f.x - yOff + xOff, vector3f.y - zOff + yOff2, vector3f.z, texU + 1.0F, 1.0F, vec);
            vertex(builder, MATRIX, vector3f.x + yOff + xOff, vector3f.y + zOff + yOff2, vector3f.z, texU + 1.0F, 1.0F, vec);
            vertex(builder, MATRIX, vector3f.x + yOff - xOff, vector3f.y + zOff - yOff2, vector3f.z, texU, 0.0F, vec);
        }
    }

    /**
     * Segment billboard between two points (13-arg form used by shard/streak call sites):
     *quad stretched from (x,y,z) to (x2,y2,z2) with the given width.
     */
    private void applyBillboardSeg(BufferBuilder builder, Matrix4f mat, float x, float y, float z,
                                   float x2, float y2, float z2, float width, int texIndex, int argb, float alpha, float coordScale) {
        if (!(alpha <= 0.005F) && !(width <= 0.001F)) {
            vector3f.set(x, y, z);
            currentVector3f.set(x2, y2, z2);
            mat.transformPosition(vector3f);
            mat.transformPosition(currentVector3f);
            float dx = currentVector3f.x - vector3f.x;
            float dy = currentVector3f.y - vector3f.y;
            float dz = currentVector3f.z - vector3f.z;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len >= 1.0E-4F) {
                float half = width * coordScale * 0.5F;
                float ux = dx / len, uy = dy / len, uz = dz / len;
                // perpendicular in screen plane: cross(dir, view) approximated with Y-up fallback
                float px = -uz, py = 0.0F, pz = ux;
                float pl = (float) Math.sqrt(px * px + pz * pz);
                if (pl < 1.0E-4F) {
                    px = 1.0F; py = 0.0F; pz = 0.0F; pl = 1.0F;
                }
                px = px / pl * half; pz = pz / pl * half; py = py / pl * half;
                float texU = texIndex * 2.0F;
                handleVector4f(vec, argb, alpha);
                vertex(builder, MATRIX, vector3f.x - px, vector3f.y - py, vector3f.z - pz, texU, 0.0F, vec);
                vertex(builder, MATRIX, vector3f.x + px, vector3f.y + py, vector3f.z + pz, texU + 1.0F, 0.0F, vec);
                vertex(builder, MATRIX, currentVector3f.x + px, currentVector3f.y + py, currentVector3f.z + pz, texU + 1.0F, 1.0F, vec);
                vertex(builder, MATRIX, currentVector3f.x - px, currentVector3f.y - py, currentVector3f.z - pz, texU, 1.0F, vec);
            }
        }
    }

    private void applyBillboard(BufferBuilder builder, Matrix4f mat, float halfW, float halfH, int argb, float alpha) {
        handleVector4f(vec, argb, alpha);
        float u = 21.0F;
        vertex(builder, mat, -halfW, -halfH, 0.0F, u, 0.0F, vec);
        vertex(builder, mat, -halfW, halfH, 0.0F, u, 1.0F, vec);
        vertex(builder, mat, halfW, halfH, 0.0F, u + 1.0F, 1.0F, vec);
        vertex(builder, mat, halfW, -halfH, 0.0F, u + 1.0F, 0.0F, vec);
    }

    private void processVertices(BufferBuilder builder, Matrix4f mat, float halfW, float halfH, int texIndex, int argb, float alpha) {
        handleVector4f(vec, argb, alpha);
        float u = texIndex * 2.0F;
        vertex(builder, mat, -halfW, -halfH, 0.0F, u, 0.0F, vec);
        vertex(builder, mat, -halfW, halfH, 0.0F, u, 1.0F, vec);
        vertex(builder, mat, halfW, halfH, 0.0F, u + 1.0F, 1.0F, vec);
        vertex(builder, mat, halfW, -halfH, 0.0F, u + 1.0F, 0.0F, vec);
    }

    private void star(BufferBuilder builder, Matrix4f mat, float yOff, float radius, float phase, int texIndex, int argb, float alpha) {
        float size = radius * 0.32F;
        // Source applyBuilder head: central quad (0.83/1.46 scale, 0.33 alpha).
        handleVector4f(vec, argb, alpha * 0.33F);
        vertex(builder, mat, radius * 0.83F, yOff, 0.0F, texIndex * 2.0F, 0.0F, vec);
        vertex(builder, mat, radius * 0.83F, yOff + radius * 1.46F, 0.0F, texIndex * 2.0F, 1.0F, vec);
        vertex(builder, mat, -radius * 0.83F, yOff + radius * 1.46F, 0.0F, texIndex * 2.0F + 1.0F, 1.0F, vec);
        vertex(builder, mat, -radius * 0.83F, yOff, 0.0F, texIndex * 2.0F + 1.0F, 0.0F, vec);
        float cx = size * MathHelper.cos(phase);
        float cz = size * MathHelper.sin(phase);
        for (int i = 1; i <= 6; i++) {
            float ang = phase + i * (float) (Math.PI / 3);
            float ax = i == 6 ? cx : size * MathHelper.cos(ang);
            float az = i == 6 ? cz : size * MathHelper.sin(ang);
            float bright = 0.32F + 0.47F * Math.max(0.0F, MathHelper.cos(ang - 1.2F));
            for (int s = -1; s <= 1; s += 2) {
                float yy = s > 0 ? radius : -0.78F * radius;
                handleVector4f(vec, argb, alpha * bright * (s > 0 ? 1.0F : 0.61F));
                float u = texIndex * 2.0F;
                vertex(builder, mat, cx, yOff, cz, u, 0.0F, vec);
                vertex(builder, mat, ax, yOff, az, u + 1.0F, 0.0F, vec);
                vertex(builder, mat, 0.0F, yy, 0.0F, u + 0.5F, 1.0F, vec);
                vertex(builder, mat, 0.0F, yy, 0.0F, u + 0.5F, 1.0F, vec);
            }
            cx = ax;
            cz = az;
        }
    }

    private static float smoothRange(float from, float to, float x) {
        float t = resolve((x - from) / (to - from));
        return t * t * (3.0F - 2.0F * t);
    }

    private static float resolve(float value) {
        return value < 0.0F ? 0.0F : Math.min(1.0F, value);
    }

    private static float evaluate(float value) {
        float delta = 1.0F - value;
        return 1.0F - delta * delta * delta;
    }

    private static float expoMeasure(float value) {
        return value >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -9.0 * resolve(value));
    }

    private static float hash01(float value) {
        float s = MathHelper.sin(value * 12.9898F) * 43758.547F;
        return s - (float) Math.floor(s);
    }

    private static int calculateBounds(Bounds bounds, int index) {
        return bounds.colors().length == 0 ? bounds.tint() : bounds.colors()[Math.floorMod(index, bounds.colors().length)];
    }

    private void interpolateVertices(BufferBuilder builder, Bounds bounds, float progress, float fade) {
        float height = bounds.height() / Math.max(0.25F, bounds.scale());
        float grow = smoothRange(0.0F, 0.17F, progress);
        if (progress < 0.21F) {
            float planeFade = (1.0F - smoothRange(0.17F, 0.21F, progress)) * grow;
            handleVector4f(vec, bounds.accent(), planeFade * 0.45F);
            quadCenter(builder, matrix, vec, 0.0F, height, 0.0F, 0.85F, 1.15F);
            for (int i = 0; i < 9; i++) {
                float angle = bounds.phase() + i * 2.399963F;
                float ratio = angle + 1.15F + hash01(i * 3.7F) * 1.4F;
                float distY = height * (0.28F + hash01(i * 5.1F) * 1.55F);
                float coord = height * (0.28F + hash01(i * 7.3F + 2.0F) * 1.55F);
                float amount = 0.34F;
                float weight = Math.min(1.0F, grow * 1.35F);
                float x = MathHelper.cos(angle) * amount;
                float y = MathHelper.sin(angle) * amount;
                float z = MathHelper.lerp(weight, x, MathHelper.cos(ratio) * amount);
                float other = MathHelper.lerp(weight, distY, coord);
                float nextY = MathHelper.lerp(weight, y, MathHelper.sin(ratio) * amount);
                applyBillboardSeg(builder, matrix, x, distY, y, other, nextY, z, 0.022F, 5, -1, planeFade * 0.92F, bounds.scale());
            }
        }
        if (progress >= 0.17F) {
            float t = resolve((progress - 0.17F) / 0.83F);
            float burst = (float) Math.exp(-(progress - 0.17F) * 13.0F);
            if (burst > 0.015F) {
                handleVector4f(vec, bounds.accent(), burst * 0.88F);
                quadCenter(builder, matrix, vec, 0.0F, height, 0.0F, 1.45F, 1.45F);
                applyBillboard(builder, matrix, 0.0F, height, 0.0F, 1.55F * burst, 1.55F * burst, 0.785F, 8, -1, burst * 0.95F, bounds.scale());
                float ring = evaluate(Math.min(1.0F, t * 2.1F)) * 2.25F;
                applyBillboard(builder, matrix, 0.0F, height, 0.0F, ring, ring, 0.0F, 7, -1, burst * 0.82F, bounds.scale());
                star(builder, matrix, 0.02F, ring * 1.12F, bounds.phase(), 7, bounds.tint(), burst * 0.78F);
            }
            int count = 20 + bounds.count() * 2 / 3;
            float alt = t * 1.25F;
            float gravity = 8.6F;
            float srcFade = (1.0F - smoothRange(0.58F, 1.0F, t)) * fade;
            if (srcFade > 0.005F) {
                for (int j = 0; j < count; j++) {
                    float h1 = hash01(bounds.phase() * 13.7F + j * 1.913F);
                    float h2 = hash01(bounds.phase() * 7.3F + j * 3.179F + 11.0F);
                    float h3 = hash01(bounds.phase() * 5.9F + j * 5.431F + 23.0F);
                    float h4 = hash01(bounds.phase() * 3.1F + j * 7.619F + 37.0F);
                    float ang = bounds.phase() + j * 2.399963F;
                    float startR = 0.08F + h1 * 0.34F;
                    float startX = MathHelper.cos(ang) * startR;
                    float startZ = MathHelper.sin(ang) * startR;
                    float startY = 0.14F + h2 * height * 1.92F;
                    float outR = 1.25F + h3 * 2.35F;
                    float outX = MathHelper.cos(ang) * outR;
                    float outZ = MathHelper.sin(ang) * outR;
                    float velY = 0.85F + h4 * 2.75F;
                    float px = startX + outX * alt;
                    float pz = startZ + outZ * alt;
                    float py = startY + velY * alt - 0.5F * gravity * alt * alt;
                    float floorY = 0.05F;
                    if (py < floorY) {
                        float disc = velY * velY + 2.0F * gravity * Math.max(0.0F, startY - floorY);
                        float tHit = (velY + MathHelper.sqrt(disc)) / gravity;
                        float tAfter = Math.max(0.0F, alt - tHit);
                        float bounceVel = MathHelper.sqrt(disc) * 0.42F;
                        px = startX + outX * (tHit + tAfter * 0.62F);
                        pz = startZ + outZ * (tHit + tAfter * 0.62F);
                        py = floorY + Math.max(0.0F, bounceVel * tAfter - 0.5F * gravity * tAfter * tAfter);
                    }
                    float shard = (0.11F + h4 * 0.17F) * (0.45F + 0.55F * srcFade);
                    float mainRot = ang + alt * (5.5F + h1 * 7.5F);
                    float leftRot = h2 * (float) (Math.PI * 2) + alt * (4.5F + h3 * 8.5F);
                    float rightRot = h3 * (float) (Math.PI * 2) + alt * (h4 * 9.0F - 4.5F);
                    float pulse = MathHelper.sin(alt * 9.5F + h1 * 12.0F);
                    pulse *= pulse;
                    pulse *= pulse;
                    int tint = sampleColor(calculateBounds(bounds, j), -1, 0.22F + pulse * 0.72F);
                    matrix4f.set(matrix).translate(px, py, pz).rotateY(mainRot).rotateX(leftRot).rotateZ(rightRot);
                    applyBillboard(builder, matrix4f, shard * 0.78F, shard * 1.18F, tint, srcFade * (0.72F + pulse * 0.28F));
                }
            }
        }
    }

    private void processVerticesGlitch(BufferBuilder builder, Bounds bounds, float progress, float fade) {
        float height = bounds.height() / Math.max(0.25F, bounds.scale());
        float scale = height * 2.08F;
        float offset = 0.42F / Math.max(0.25F, bounds.scale());
        float factor = (1.0F - smoothRange(0.22F, 0.85F, progress)) * fade;
        disk(builder, matrix, height, 0.0F);
        handleVector4f(vec, bounds.tint(), factor * 0.42F);
        quadCenter(builder, matrix, vec, 0.0F, height, 0.0F, 0.95F, 1.15F);
        if (progress < 0.58F) {
            float ratio = MathHelper.sin(progress * 92.0F) > -0.35F ? 1.0F - progress * 1.45F : 0.16F;
            float dist = resolve(ratio) * fade * 0.85F;
            if (dist > 0.02F) {
                for (int i = 0; i < INTS.length; i += 2) {
                    int a = INTS[i];
                    int b = INTS[i + 1];
                    applyBillboardSeg(builder, matrix,
                            FLOATS[a] * offset, 0.02F + FLOATS_VALUE[a] * (scale - 0.02F), FLOATS_STATE[a] * offset,
                            FLOATS[b] * offset, 0.02F + FLOATS_VALUE[b] * (scale - 0.02F), FLOATS_STATE[b] * offset,
                            0.016F, 5, bounds.accent(), dist, bounds.scale());
                }
            }
        }
        if (progress < 0.56F) {
            float coord = (1.0F - smoothRange(0.1F, 0.56F, progress)) * fade;
            for (int j = 0; j < 10; j++) {
                float amount = MathHelper.sin(progress * 64.0F + j * 2.3F) > -0.1F ? 0.88F : 0.22F;
                float weight = coord * amount;
                if (weight <= 0.02F) continue;
                float hx = hash01(j * 4.13F + bounds.phase());
                float hy = hash01(j * 8.71F + 3.0F);
                float hz = hash01(j * 12.29F + 7.0F);
                float y = 0.12F + hx * scale * 1.05F;
                float len = 0.28F + hy * 0.65F;
                float xOff = (hz * 2.0F - 1.0F) * (0.42F + progress * 1.25F);
                float zOff = (hash01(j * 15.7F) * 2.0F - 1.0F) * 0.55F;
                int tint = switch (j % 3) {
                    case 0 -> -16715521;
                    case 1 -> -51067;
                    default -> bounds.accent();
                };
                applyBillboardSeg(builder, matrix, xOff - len, y, zOff, xOff + len, y, zOff,
                        0.026F + hy * 0.024F, 5, tint, weight, bounds.scale());
            }
        }
        int width = 20 + bounds.count() * 2 / 3;
        for (int k = 0; k < width; k++) {
            float h1 = hash01(k * 2.71F + bounds.phase() * 5.0F);
            float h2 = hash01(k * 5.93F + 4.0F);
            float h3 = hash01(k * 9.47F + 8.0F);
            float h4 = hash01(k * 13.81F + 12.0F);
            float delay = 0.04F + h1 * 0.18F;
            float t = resolve((progress - delay) / 0.78F);
            if (t <= 0.0F) continue;
            float ang = bounds.phase() + k * 2.399963F;
            float radius = 0.24F + evaluate(t) * (0.65F + h2 * 1.15F);
            float x = MathHelper.cos(ang) * radius;
            float z = MathHelper.sin(ang) * radius;
            float y = 0.12F + h3 * scale + evaluate(t) * (0.75F + h4 * 1.75F);
            float flicker = 0.58F + 0.42F * MathHelper.sin(progress * 52.0F + k * 3.1F);
            float alpha = (1.0F - t) * fade * flicker;
            if (alpha <= 0.01F) continue;
            float shard = (0.048F + h4 * 0.088F) * (1.0F - t * 0.45F);
            int tint = k % 5 == 0 ? -1 : (k % 4 == 0 ? -16715521 : (k % 7 == 0 ? -51067 : calculateBounds(bounds, k)));
            matrix4f.set(matrix).translate(x, y, z).rotateY(progress * 2.2F + h1 * 6.0F);
            applyBillboard(builder, matrix4f, shard, shard, tint, alpha);
        }
    }

    private void disk(BufferBuilder builder, Matrix4f mat, float radius, float texU) {
        handleVector4f(vec, -1, 1.0F);
        vertex(builder, mat, -radius, -radius, 0.0F, texU, 0.0F, vec);
        vertex(builder, mat, -radius, radius, 0.0F, texU, 1.0F, vec);
        vertex(builder, mat, radius, radius, 0.0F, texU + 1.0F, 1.0F, vec);
        vertex(builder, mat, radius, -radius, 0.0F, texU + 1.0F, 0.0F, vec);
    }

    private void applySpear(BufferBuilder builder, Bounds bounds, float progress, float fade) {
        boolean late = progress >= 0.14F;
        float flash = late ? (float) Math.exp(-(progress - 0.14F) * 11.0F) : 0.0F;
        if (!late) {
            float t = resolve(progress / 0.14F);
            float radius = MathHelper.lerp(evaluate(t), 2.15F, 0.88F);
            star(builder, matrix, 0.02F, radius, bounds.phase() + progress * 5.0F, 7, bounds.accent(), 0.88F);
            float beamY = MathHelper.lerp(t * t * t, 13.5F, 0.0F);
            for (int i = 0; i < 3; i++) {
                matrix4f.set(matrix).translate(0.0F, beamY + 4.5F, 0.0F).rotateY(i * (float) (Math.PI / 3));
                processVertices(builder, matrix4f, 0.24F, 4.5F, 5, -1, 0.95F);
                processVertices(builder, matrix4f, 0.52F, 4.5F, 5, bounds.tint(), 0.72F);
            }
            handleVector4f(vec, -1, 0.95F);
            quadCenter(builder, matrix, vec, 0.0F, beamY + 0.4F, 0.0F, 0.85F, 0.85F);
        } else {
            float ratio = progress - 0.14F;
            float dist = expoMeasure(Math.min(1.0F, ratio / 0.2F));
            float coordFade = (1.0F - smoothRange(0.55F, 1.0F, progress)) * fade;
            if (coordFade > 0.01F) {
                int tint = sampleColor(bounds.tint(), -1, flash * 0.65F);
                star(builder, matrix, 0.015F, 2.35F * dist, bounds.phase(), 12, tint, coordFade * 0.95F);
            }
            float amount = resolve(ratio / 0.55F);
            if (amount < 1.0F) {
                star(builder, matrix, 0.025F, evaluate(amount) * 3.35F, bounds.phase(), 7, -1, (1.0F - amount) * 0.92F);
            }
            float weight = 1.0F - smoothRange(0.14F, 0.74F, progress);
            if (weight > 0.01F) {
                float x = MathHelper.lerp(smoothRange(0.14F, 0.68F, progress), 0.76F, 0.08F);
                float y = x * 0.42F;
                float z = 11.5F;
                for (int j = 0; j < 3; j++) {
                    matrix4f.set(matrix).translate(0.0F, z * 0.5F, 0.0F).rotateY(bounds.phase() + j * (float) (Math.PI / 3));
                    processVertices(builder, matrix4f, x, z * 0.5F, 5, bounds.tint(), weight * 0.68F);
                    processVertices(builder, matrix4f, y, z * 0.5F, 5, -1, weight * 0.96F);
                }
            }
            for (int k = 0; k < 3; k++) {
                float other = resolve((ratio - k * 0.06F) / 0.44F);
                if (other > 0.0F && other < 1.0F) {
                    float next = evaluate(other) * (2.45F + k * 0.75F);
                    float prev = 0.35F + evaluate(other) * (1.25F + k * 0.38F);
                    star(builder, matrix, next, prev, bounds.phase() + k, 7, k == 0 ? -1 : bounds.accent(), (1.0F - other) * 0.88F);
                }
            }
            int index = 16 + bounds.count() / 2;
            for (int idx = 0; idx < index; idx++) {
                float h1 = hash01(idx * 3.73F + bounds.phase());
                float h2 = hash01(idx * 8.19F + 5.0F);
                float h3 = hash01(idx * 14.53F + 11.0F);
                float t = resolve(ratio / (0.46F + h3 * 0.38F));
                if (t >= 1.0F) continue;
                float ang = bounds.phase() + idx * 2.399963F;
                float radius = 0.16F + evaluate(t) * (0.45F + h1 * 1.85F);
                float x = MathHelper.cos(ang) * radius;
                float z = MathHelper.sin(ang) * radius;
                float y = evaluate(t) * (1.45F + h2 * 3.15F);
                float rise = (1.0F - t) * 0.58F;
                int tint = idx % 3 == 0 ? -1 : calculateBounds(bounds, idx);
                applyBillboardSeg(builder, matrix, x, y + rise, z, x, y, z,
                        0.022F + h3 * 0.018F, 6, tint, (1.0F - t) * 0.95F, bounds.scale());
            }
            if (flash > 0.015F) {
                handleVector4f(vec, bounds.accent(), flash * 0.95F);
                quadCenter(builder, matrix, vec, 0.0F, 0.35F, 0.0F, 1.85F, 1.55F);
                applyBillboard(builder, matrix, 0.0F, 0.28F, 0.0F, 3.15F * flash, 0.42F * flash, 0.0F, 8, -1, flash, bounds.scale());
                applyBillboard(builder, matrix, 0.0F, 0.28F, 0.0F, 0.65F * flash, 1.65F * flash, 0.0F, 8, bounds.accent(), flash * 0.85F, bounds.scale());
            }
        }
    }

    private void handleSupernova(BufferBuilder builder, Bounds bounds, float progress, float fade) {
        float height = bounds.height() / Math.max(0.25F, bounds.scale());
        float t = resolve(progress / 0.16F);
        float scalePulse = expoMeasure(Math.min(1.0F, t));
        float offset = scalePulse * fade;
        if (offset <= 0.005F) return;
        float gaussT = (progress - 0.14F) / 0.105F;
        float ratio = (float) Math.exp(-gaussT * gaussT);
        float distT = resolve(progress / 0.58F);
        if (distT < 1.0F) {
            star(builder, matrix, 0.02F, evaluate(distT) * 2.65F, bounds.phase() + progress * 1.4F, 7, bounds.accent(), (1.0F - distT) * 0.82F);
        }
        float rotY = progress * 2.2F + 0.5F;
        float rotAngle = bounds.phase() + progress * 3.1F;
        float rotZ = progress * 1.4F;
        matrix4f.identity().rotateY(rotAngle).rotateX(rotY).rotateZ(rotZ);
        float radiusX = (1.15F + ratio * 1.45F) * offset;
        float radiusY = (0.13F + ratio * 0.12F) * offset;
        float radiusZ = radiusY * 0.42F;
        for (int i = 0; i < FLOATS_DATA.length; i += 3) {
            lastVector3f.set(FLOATS_DATA[i], FLOATS_DATA[i + 1], FLOATS_DATA[i + 2]);
            matrix4f.transformDirection(lastVector3f);
            float x = lastVector3f.x * radiusX;
            float y = height + lastVector3f.y * radiusX;
            float z = lastVector3f.z * radiusX;
            applyBillboardSeg(builder, matrix, 0.0F, height, 0.0F, x, y, z, radiusY, 6, bounds.tint(), offset * 0.78F, bounds.scale());
            applyBillboardSeg(builder, matrix, 0.0F, height, 0.0F, x * 0.86F, height + lastVector3f.y * radiusX * 0.86F, z * 0.86F,
                    radiusZ, 6, -1, offset * 0.98F, bounds.scale());
        }
        float core = (0.28F + ratio * 0.22F) * offset;
        if (core > 0.01F) {
            matrix4f.set(matrix).translate(0.0F, height, 0.0F).rotateY(rotAngle).rotateX(rotY).rotateZ(rotZ);
            int tint = sampleColor(bounds.accent(), -1, 0.62F);
            applyBillboard(builder, matrix4f, core, core, tint, offset);
        }
        for (int j = 0; j < 2; j++) {
            float ringR = (0.72F + j * 0.58F + evaluate(progress) * 0.65F) * offset;
            float ringAngle = (j == 0 ? 1.0F : -1.0F) * progress * (2.6F + j) + j * (float) (Math.PI / 4);
            applyBillboard(builder, matrix, 0.0F, height, 0.0F, ringR * 1.55F, ringR * 0.44F, ringAngle,
                    8, j == 0 ? -1 : bounds.accent(), offset * 0.92F, bounds.scale());
            applyBillboard(builder, matrix, 0.0F, height, 0.0F, ringR * 0.44F, ringR * 1.55F, ringAngle,
                    8, j == 0 ? bounds.accent() : bounds.tint(), offset * 0.92F, bounds.scale());
        }
        int count = 20 + bounds.count() * 2 / 3;
        for (int k = 0; k < count; k++) {
            float h1 = hash01(k * 3.17F + bounds.phase());
            float h2 = hash01(k * 7.43F + 4.0F);
            float h3 = hash01(k * 11.89F + 9.0F);
            float h4 = hash01(k * 17.23F + 15.0F);
            float t2 = resolve((progress - 0.05F) / (0.6F + h1 * 0.35F));
            if (t2 <= 0.0F || t2 >= 1.0F) continue;
            float distR = expoMeasure(t2) * (0.85F + h2 * 2.55F);
            float ang = bounds.phase() + k * 2.399963F + t2 * (k % 2 == 0 ? 0.85F : -0.85F);
            float yOff = h3 * 1.65F - 0.45F;
            float cosFactor = MathHelper.cos(yOff * 0.75F);
            float x = MathHelper.cos(ang) * distR * cosFactor;
            float z = MathHelper.sin(ang) * distR * cosFactor;
            float y = Math.max(0.08F, height + MathHelper.sin(yOff * 0.75F) * distR);
            float flicker = 0.55F + 0.45F * MathHelper.sin(progress * 28.0F + h4 * 14.0F);
            float shard = (0.11F + h4 * 0.24F) * (1.0F - t2 * 0.45F);
            int tint = k % 3 == 0 ? -1 : calculateBounds(bounds, k);
            applyBillboard(builder, matrix, x, y, z, shard, shard, progress * 4.0F + ang,
                    8, tint, (1.0F - t2) * fade * flicker, bounds.scale());
        }
        handleVector4f(vec, bounds.tint(), offset * 0.62F + ratio * 0.48F);
        quadCenter(builder, matrix, vec, 0.0F, height, 0.0F, 1.15F + ratio * 1.45F, 1.15F + ratio * 1.45F);
        handleVector4f(vec, -1, offset * 0.85F + ratio * 0.55F);
        quadCenter(builder, matrix, vec, 0.0F, height, 0.0F, 0.46F + ratio * 0.65F, 0.46F + ratio * 0.65F);
        if (ratio > 0.04F) {
            applyBillboard(builder, matrix, 0.0F, height, 0.0F, 2.85F * ratio, 0.32F * ratio, 0.0F,
                    8, -1, ratio, bounds.scale());
        }
    }

    private static final class TrackedState {
        final LivingEntity entity;
        long timestamp = System.currentTimeMillis();

        TrackedState(LivingEntity entity) {
            this.entity = entity;
        }
    }

    private record Bounds(
            Vec3d base, float height, String style, int tint, int accent, float scale,
            int count, int[] colors, long start, long life, float phase, float yaw, CapturedMesh mesh) {
    }

    private static final class CapturedMesh {
        private final ByteBuffer vertices;
        private final Identifier texture;

        CapturedMesh(ByteBuffer vertices, Identifier texture) {
            this.vertices = vertices;
            this.texture = texture;
        }

        Identifier texture() {
            return texture;
        }

        void render(BufferBuilder builder, Matrix4f mat, int tintWithAlpha) {
            ByteBuffer src = vertices.duplicate();
            float r = ((tintWithAlpha >> 16) & 0xFF) / 255.0F;
            float g = ((tintWithAlpha >> 8) & 0xFF) / 255.0F;
            float b = (tintWithAlpha & 0xFF) / 255.0F;
            float a = ((tintWithAlpha >>> 24) & 0xFF) / 255.0F;
            org.joml.Vector3f pos = new org.joml.Vector3f();
            while (src.remaining() >= 36) {
                pos.set(src.getFloat(), src.getFloat(), src.getFloat());
                float u = src.getFloat();
                float v = src.getFloat();
                src.position(src.position() + 16);
                mat.transformPosition(pos);
                builder.vertex(mat, pos.x, pos.y, pos.z).texture(u, v).color(r, g, b, a);
            }
        }
    }
}
