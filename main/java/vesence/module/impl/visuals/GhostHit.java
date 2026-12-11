package vesence.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import vesence.access.ILivingEntityRendererAccess;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.player.AttackEvent;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;

/**
 * Ghost copies of hit players ported from Dimasik's GhostHit: on attack (and on totem pop)
 * the target's model is captured and re-rendered rising and fading with the dead_chams
 * shader, plus glow billboards and sparks. Glow edge pass draws a slightly scaled copy.
 */
@IModule(name = "GhostHit", description = "Призрак цели при ударе и тотеме", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class GhostHit extends Module {
    private static final Identifier GLOW_TEXTURE = Identifier.of("vesence", "textures/ghosthit/glow.png");

    private static final RenderPipeline MODEL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/ghost_hit_model"))
                    .withVertexShader(Identifier.of("vesence", "core/dead_chams_model"))
                    .withFragmentShader(Identifier.of("vesence", "core/dead_chams"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final RenderPipeline QUAD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("vesence", "pipeline/ghost_hit_quad"))
                    .withVertexShader(Identifier.of("vesence", "core/dead_chams"))
                    .withFragmentShader(Identifier.of("vesence", "core/dead_chams"))
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.ADDITIVE)
                    .build());

    private final SliderSetting timeLife = new SliderSetting("Время жизни", 1450.0, 300.0, 4000.0, 10.0);
    private final SliderSetting riseHeight = new SliderSetting("Высота подъёма", 1.85, 0.0, 5.0, 0.05);
    private final SliderSetting opacity = new SliderSetting("Прозрачность", 0.55, 0.05, 1.0, 0.01);
    private final SliderSetting glow = new SliderSetting("Свечение", 1.0, 0.0, 2.0, 0.05);
    private final SliderSetting glowSize = (SliderSetting) new SliderSetting("Размер свечения", 1.15, 0.4, 2.5, 0.05)
            .hidden(() -> glow.get() <= 0.0);
    private final BooleanSetting glowEdges = new BooleanSetting("Свечение по краям", true);
    private final SliderSetting edgeSharpness = (SliderSetting) new SliderSetting("Резкость краёв", 2.5, 0.5, 6.0, 0.1)
            .hidden(() -> !glowEdges.get());
    private final BooleanSetting sparks = new BooleanSetting("Искры", true);
    private final SliderSetting sparkCount = (SliderSetting) new SliderSetting("Кол-во искр", 14.0, 2.0, 40.0, 1.0)
            .hidden(() -> !sparks.get());
    private final SliderSetting maxGhosts = new SliderSetting("Макс. призраков", 7.0, 1.0, 20.0, 1.0);
    private final BooleanSetting totem = new BooleanSetting("Тотем", true);
    private final BooleanSetting rainbowGlow = new BooleanSetting("Радужное свечение", false);
    private final BooleanSetting themeColor = (BooleanSetting) new BooleanSetting("Цвет темы", true)
            .hidden(() -> rainbowGlow.get());
    private final ModeSetting colorPreset = (ModeSetting) new ModeSetting("Цвет", "Theme",
            "Theme", "Purple", "Red", "Green", "Blue", "Gold", "Cyan")
            .hidden(() -> rainbowGlow.get() || themeColor.get());

    private final CopyOnWriteArrayList<GhostInstance> ghosts = new CopyOnWriteArrayList<>();
    private BufferAllocator allocator;
    private int ghostCounter;

    public GhostHit() {
        addSettings(new Setting[]{timeLife, riseHeight, opacity, glow, glowSize, glowEdges, edgeSharpness,
                sparks, sparkCount, maxGhosts, totem, rainbowGlow, themeColor, colorPreset});
    }

    @Override
    public void onDisable() {
        ghosts.clear();
        if (allocator != null) {
            allocator.close();
            allocator = null;
        }
        super.onDisable();
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (!enable || mc.player == null || mc.world == null) return;
        if (event.getTarget() instanceof AbstractClientPlayerEntity target
                && target != mc.player && target.isAlive()) {
            captureGhost(target, false);
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!enable || !totem.get() || mc.player == null || mc.world == null || event.isSend()) return;
        if (event.getPacket() instanceof EntityStatusS2CPacket packet && packet.getStatus() == 35) {
            if (packet.getEntity(mc.world) instanceof AbstractClientPlayerEntity target
                    && target != mc.player && target.isAlive()) {
                captureGhost(target, true);
            }
        }
    }

    private void captureGhost(AbstractClientPlayerEntity target, boolean isTotem) {
        try {
            EntityRenderer<?, ?> raw = mc.getEntityRenderDispatcher().getRenderer(target);
            if (!(raw instanceof LivingEntityRenderer<?, ?, ?> renderer)) return;
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity, LivingEntityRenderState> typed =
                    (EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer;
            LivingEntityRenderState state = typed.createRenderState();
            typed.updateRenderState(target, state, 1.0F);
            @SuppressWarnings({"unchecked", "rawtypes"})
            EntityModel model = ((LivingEntityRenderer) renderer).getModel();
            if (model == null) return;
            @SuppressWarnings("rawtypes")
            Identifier texture = ((LivingEntityRenderer) renderer).getTexture(state);
            ILivingEntityRendererAccess access = renderer instanceof ILivingEntityRendererAccess acc ? acc : null;
            ghosts.removeIf(g -> g.entityId == target.getId());
            ghosts.add(new GhostInstance(state, model, texture, access,
                    target.getLerpedPos(1.0F), System.nanoTime(), state.baseScale, target.getHeight(),
                    ghostCounter++, target.getId(), isTotem,
                    isTotem ? 2_000_000_000L : (long) (timeLife.get().doubleValue() * 1_000_000.0)));
            int max = Math.max(1, Math.round(maxGhosts.get().floatValue()));
            while (ghosts.size() > max) ghosts.remove(0);
        } catch (Throwable error) {
            System.err.println("[RealClient] GhostHit capture error: " + error);
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (ghosts.isEmpty() || mc.player == null || mc.world == null) return;
        try {
            renderGhosts(event);
        } catch (Throwable error) {
            System.err.println("[RealClient] GhostHit render error: " + error);
            ghosts.clear();
            if (allocator != null) {
                allocator.close();
                allocator = null;
            }
        }
    }

    private void renderGhosts(EventRender3D event) {
        long now = System.nanoTime();
        ghosts.removeIf(g -> (now - g.startNanos) >= g.lifeNanos);
        if (ghosts.isEmpty()) return;
        if (allocator == null) allocator = new BufferAllocator(262144);

        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null) return;
        Vec3d camera = event.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();

        AbstractTexture glowTexture = mc.getTextureManager().getTexture(GLOW_TEXTURE);
        var glowView = glowTexture != null ? glowTexture.getGlTextureView() : null;

        for (GhostInstance ghost : ghosts) {
            float progress = (now - ghost.startNanos) / (float) ghost.lifeNanos;
            if (progress < 0.0F || progress >= 1.0F) continue;
            float fade = easeOut2(progress);
            if (fade <= 0.01F) continue;
            float rise = riseHeight.get().floatValue() * easeOutCubic(progress);
            int baseColor = ghostColor(ghost, now);
            float modelAlpha = (ghost.totem ? Math.min(1.0F, opacity.get().floatValue() * 1.35F)
                    : opacity.get().floatValue()) * fade;
            Vec3d pos = ghost.position.add(0.0, rise, 0.0);

            if (glowEdges.get()) {
                float edge = 0.14F / Math.max(0.05F, edgeSharpness.get().floatValue());
                float pulse = 1.0F + 0.18F * (float) Math.sin(progress * 3.2F + ghost.index);
                int edgeColor = withAlpha(baseColor, modelAlpha * 0.5F * pulse);
                drawModel(matrices, framebuffer, ghost, pos, camera,
                        ghost.scale * (1.0F + edge), edgeColor);
            }
            int modelColor = withAlpha(ghost.totem ? 0x00FF00 : baseColor, modelAlpha);
            drawModel(matrices, framebuffer, ghost, pos, camera, ghost.scale, modelColor);

            if (glowView != null && (glow.get() > 0.0F || sparks.get())) {
                drawQuads(matrices, framebuffer, glowView, ghost, pos, camera, now, progress, fade, baseColor);
            }
        }
    }

    private void drawModel(MatrixStack matrices, Framebuffer framebuffer, GhostInstance ghost,
                           Vec3d pos, Vec3d camera, float scale, int color) {
        AbstractTexture texture = mc.getTextureManager().getTexture(ghost.texture);
        if (texture == null) return;
        var textureView = texture.getGlTextureView();
        if (textureView == null || textureView.isClosed()) return;

        matrices.push();
        BuiltBuffer built = null;
        try {
            setupModelMatrix(matrices, ghost, pos, camera, scale);
            ghost.model.setAngles(ghost.state);
            BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                    VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            ghost.model.render(matrices, builder, 15728880, 0, color);
            built = builder.end();
            if (built == null) return;
            var params = built.getDrawParameters();
            if (params.indexCount() <= 0) return;
            uploadPass(framebuffer, MODEL_PIPELINE, "Sampler0", textureView, built, params.vertexCount());
        } finally {
            matrices.pop();
            if (built != null) built.close();
        }
    }

    private void drawQuads(MatrixStack matrices, Framebuffer framebuffer, com.mojang.blaze3d.textures.GpuTextureView glowView,
                           GhostInstance ghost, Vec3d pos, Vec3d camera, long now, float progress, float fade, int baseColor) {
        float seconds = (now - ghost.startNanos) / 1.0E9F;
        float rise = riseHeight.get().floatValue() * easeOutCubic(progress);
        BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE_COLOR);
        int count = 0;

        if (glow.get() > 0.0F) {
            float pulse = 1.0F + 0.15F * (float) Math.sin(seconds * 3.4F + ghost.index);
            float size = glowSize.get().floatValue() * pulse;
            Vec3d center = ghost.position.add(0.0, rise + 1.0, 0.0);
            count += billboard(builder, matrices, camera, center, size * 1.6F, size * 2.0F,
                    withAlpha(baseColor, MathHelper.clamp(glow.get().floatValue() * fade * 0.18F, 0.0F, 1.0F)));
            count += billboard(builder, matrices, camera, center, size * 0.85F, size * 1.05F,
                    withAlpha(baseColor, MathHelper.clamp(glow.get().floatValue() * fade * 0.35F, 0.0F, 1.0F)));
        }

        if (sparks.get()) {
            int sparkTotal = Math.max(2, Math.round(sparkCount.get().floatValue()));
            Random random = new Random(ghost.index * 9176L + 1L);
            for (int i = 0; i < sparkTotal; i++) {
                float phase = random.nextFloat();
                float cycle = (seconds * (0.4F + random.nextFloat() * 0.5F) + phase) % 1.0F;
                double angle = random.nextFloat() * Math.PI * 2.0;
                double radius = 0.25 + random.nextFloat() * 0.45;
                double orbitPulse = Math.sin(seconds * 2.5 + i) * 0.12;
                float sparkFade = (1.0F - cycle) * fade;
                if (sparkFade <= 0.02F) continue;
                Vec3d center = new Vec3d(
                        ghost.position.x + Math.cos(angle) * radius + orbitPulse,
                        ghost.position.y + 0.1 + cycle * (rise + 2.1),
                        ghost.position.z + Math.sin(angle) * radius);
                float size = 0.1F + 0.1F * (1.0F - cycle);
                count += billboard(builder, matrices, camera, center, size, size,
                        withAlpha(baseColor, MathHelper.clamp(sparkFade * 1.1F, 0.0F, 1.0F)));
            }
        }

        // Orbiting ring of small billboards around the ghost centre.
        Vec3d ringCenter = ghost.position.add(0.0, rise + ghost.height * 0.5 + 0.18, 0.0);
        float ringRadius = 0.34F;
        float ringSpin = seconds * 1.15F;
        for (int i = 0; i < 16; i++) {
            double angle = ringSpin + i * (Math.PI * 2.0 / 16.0);
            Vec3d center = new Vec3d(
                    ringCenter.x + Math.cos(angle) * ringRadius,
                    ringCenter.y + Math.sin(seconds * 3.1F + i) * 0.025,
                    ringCenter.z + Math.sin(angle) * ringRadius);
            count += billboard(builder, matrices, camera, center, 0.11F, 0.11F,
                    withAlpha(baseColor, MathHelper.clamp(fade * 0.5F, 0.0F, 1.0F)));
        }

        if (count == 0) return;
        BuiltBuffer built = builder.end();
        if (built == null) return;
        try {
            uploadPass(framebuffer, QUAD_PIPELINE, "Sampler0", glowView, built,
                    built.getDrawParameters().vertexCount());
        } finally {
            built.close();
        }
    }

    private int billboard(BufferBuilder builder, MatrixStack matrices, Vec3d camera, Vec3d center,
                          float width, float height, int color) {
        int alpha = color >>> 24;
        if (alpha <= 1) return 0;
        matrices.push();
        matrices.translate((float) (center.x - camera.x), (float) (center.y - camera.y), (float) (center.z - camera.z));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mc.gameRenderer.getCamera().getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mc.gameRenderer.getCamera().getPitch()));
        Matrix4f mat = matrices.peek().getPositionMatrix();
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        builder.vertex(mat, -hw, -hh, 0.0F).texture(0.0F, 1.0F).color(r, g, b, alpha);
        builder.vertex(mat, -hw, hh, 0.0F).texture(0.0F, 0.0F).color(r, g, b, alpha);
        builder.vertex(mat, hw, hh, 0.0F).texture(1.0F, 0.0F).color(r, g, b, alpha);
        builder.vertex(mat, hw, -hh, 0.0F).texture(1.0F, 1.0F).color(r, g, b, alpha);
        matrices.pop();
        return 4;
    }

    private void uploadPass(Framebuffer framebuffer, RenderPipeline pipeline, String sampler,
                            com.mojang.blaze3d.textures.GpuTextureView textureView,
                            BuiltBuffer built, int vertexCount) {
        var params = built.getDrawParameters();
        if (params.indexCount() <= 0) return;
        var device = RenderSystem.getDevice();
        GpuBuffer vertexBuffer = device.createBuffer(() -> "vesence-ghost-hit-verts",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, built.getBuffer().duplicate());
        var sequential = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
        GpuBuffer indexBuffer = sequential.getIndexBuffer(params.indexCount());
        try {
            CommandEncoder encoder = device.createCommandEncoder();
            RenderPass pass = encoder.createRenderPass(() -> "ghostHit",
                    framebuffer.getColorAttachmentView(), OptionalInt.empty(),
                    framebuffer.getDepthAttachmentView(), OptionalDouble.empty());
            try {
                RenderSystem.bindDefaultUniforms(pass);
                pass.setPipeline(pipeline);
                pass.bindTexture(sampler, textureView, RenderSystem.getSamplerCache().get(pipeline == QUAD_PIPELINE
                        ? com.mojang.blaze3d.textures.FilterMode.LINEAR
                        : com.mojang.blaze3d.textures.FilterMode.NEAREST));
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indexBuffer, sequential.getIndexType());
                pass.drawIndexed(params.indexCount(), 1, 0, 0);
            } finally {
                pass.close();
            }
        } finally {
            vertexBuffer.close();
        }
    }

    private void setupModelMatrix(MatrixStack matrices, GhostInstance ghost,
                                  Vec3d pos, Vec3d camera, float scale) {
        LivingEntityRenderState state = ghost.state;
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        if (state.sleepingDirection != null) {
            float eyeOffset = state.standingEyeHeight - 0.1F;
            matrices.translate(-state.sleepingDirection.getOffsetX() * eyeOffset, 0.0F,
                    -state.sleepingDirection.getOffsetZ() * eyeOffset);
        }
        matrices.scale(scale, scale, scale);
        ILivingEntityRendererAccess access = ghost.access;
        if (access != null) {
            access.vesence$invokeSetupTransforms(state, matrices, state.bodyYaw, scale);
            matrices.scale(-1.0F, -1.0F, 1.0F);
            access.vesence$invokeScale(state, matrices);
        } else {
            matrices.scale(-1.0F, -1.0F, 1.0F);
        }
        matrices.translate(0.0F, -1.501F, 0.0F);
    }

    private int ghostColor(GhostInstance ghost, long nowNanos) {
        if (ghost.totem) return 0x00FF00;
        if (rainbowGlow.get()) {
            float hue = ((nowNanos / 8_000_000L + ghost.index * 40L) % 360L) / 360.0F;
            return Color.HSBtoRGB(hue, 1.0F, 1.0F) & 0xFFFFFF;
        }
        if (themeColor.get()) return Renderer2D.ColorUtil.getClientColor() & 0xFFFFFF;
        return switch (colorPreset.get()) {
            case "Purple" -> 0xA855F7;
            case "Red" -> 0xFF4D4D;
            case "Green" -> 0x4DFF88;
            case "Blue" -> 0x4DA6FF;
            case "Gold" -> 0xFFC14D;
            case "Cyan" -> 0x4DFFF2;
            default -> Renderer2D.ColorUtil.getClientColor() & 0xFFFFFF;
        };
    }

    private float easeOutCubic(float p) {
        float q = 1.0F - p;
        return 1.0F - q * q * q;
    }

    private float easeOut2(float p) {
        float q = MathHelper.clamp(p / 0.08F, 0.0F, 1.0F);
        float r = 1.0F - p;
        return q * r * r;
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = MathHelper.clamp(Math.round(alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static final class GhostInstance {
        final LivingEntityRenderState state;
        @SuppressWarnings("rawtypes")
        final EntityModel model;
        final Identifier texture;
        final ILivingEntityRendererAccess access;
        final Vec3d position;
        final long startNanos;
        final float scale;
        final float height;
        final int index;
        final int entityId;
        final boolean totem;
        final long lifeNanos;

        GhostInstance(LivingEntityRenderState state, @SuppressWarnings("rawtypes") EntityModel model, Identifier texture,
                      ILivingEntityRendererAccess access,
                      Vec3d position, long startNanos, float scale, float height, int index, int entityId,
                      boolean totem, long lifeNanos) {
            this.state = state;
            this.model = model;
            this.texture = texture;
            this.access = access;
            this.position = position;
            this.startNanos = startNanos;
            this.scale = scale;
            this.height = height;
            this.index = index;
            this.entityId = entityId;
            this.totem = totem;
            this.lifeNanos = lifeNanos;
        }
    }
}
