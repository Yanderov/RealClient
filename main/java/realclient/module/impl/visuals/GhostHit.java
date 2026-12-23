package realclient.module.impl.visuals;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.awt.Color;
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
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import realclient.access.ILivingEntityRendererAccess;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.player.AttackEvent;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;

/**
 * Ghost copies of hit players ported from Dimasik's GhostHit: on attack (and on totem pop)
 * the target's model is captured and re-rendered rising and fading with the dead_chams
 * shader, plus glow billboards, sparks and (for totem ghosts only) the orbiting rings.
 * Glow edge pass draws a slightly scaled copy below the main copy.
 */
@IModule(name = "GhostHit", description = "Призрак цели при ударе и тотеме", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class GhostHit extends Module {
    private static final Identifier GLOW_TEXTURE = Identifier.of("realclient", "textures/ghosthit/glow.png");

    private static final RenderPipeline MODEL_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/ghost_hit_model"))
                    .withVertexShader(Identifier.of("realclient", "core/dead_chams_model"))
                    .withFragmentShader(Identifier.of("realclient", "core/dead_chams"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
                    .withSampler("Sampler0")
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build());
    private static final RenderPipeline QUAD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                    .withLocation(Identifier.of("realclient", "pipeline/ghost_hit_quad"))
                    .withVertexShader(Identifier.of("realclient", "core/dead_chams"))
                    .withFragmentShader(Identifier.of("realclient", "core/dead_chams"))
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
            .hidden(() -> glow.get().floatValue() <= 0.0F);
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
    public void onEnable() {
        ghosts.clear();
        super.onEnable();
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
                removeInstance(target.getId());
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
            ghosts.add(new GhostInstance(state, model, texture, access,
                    target.getLerpedPos(1.0F), System.nanoTime(), state.baseScale, target.getHeight(), mc.world,
                    ghostCounter++, target.getId(), isTotem,
                    isTotem ? 2_000_000_000L : (long) (timeLife.get().doubleValue() * 1_000_000.0)));
            trimInstances();
        } catch (Throwable error) {
            System.err.println("[RealClient] GhostHit capture error: " + error);
        }
    }

    private void trimInstances() {
        int max = Math.round(maxGhosts.get().floatValue());
        while (ghosts.size() > max) {
            ghosts.remove(0);
        }
    }

    private void removeInstance(int entityId) {
        for (GhostInstance ghost : ghosts) {
            if (ghost.entityId == entityId) {
                ghosts.remove(ghost);
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (ghosts.isEmpty() || mc.player == null || mc.world == null) return;
        try {
            if (allocator == null) allocator = new BufferAllocator(262144);
            renderGhosts(event);
            renderBillboards(event);
        } catch (Throwable error) {
            System.err.println("[RealClient] GhostHit render error: " + error);
            ghosts.clear();
            if (allocator != null) {
                allocator.close();
                allocator = null;
            }
        }
    }

    // Model pass (source: renderGhosts -> render(PoseStack, LevelRenderState, ...)).
    private void renderGhosts(EventRender3D event) {
        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null) return;
        Vec3d camera = event.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();
        long now = System.nanoTime();

        for (GhostInstance ghost : ghosts) {
            if (ghost.level != mc.world) {
                ghosts.remove(ghost);
                continue;
            }
            float progress = (float) (now - ghost.startNanos) / (float) ghost.lifeNanos;
            if (progress >= 1.0F) {
                ghosts.remove(ghost);
                continue;
            }
            float modelAlpha = (ghost.totem ? Math.min(1.0F, opacity.get().floatValue() * 1.35F)
                    : opacity.get().floatValue()) * easeOut2(progress);
            if (modelAlpha <= 0.01F) continue;
            Vec3d pos = ghost.position.add(0.0, easeOut(progress), 0.0);
            int color = getColor(ghost, now);

            if (glowEdges.get()) {
                float edge = 0.14F / edgeSharpness.get().floatValue();
                float edgePulse = 0.82F + 0.18F * (float) Math.sin(getProgress(ghost, now) * 3.2F + ghost.index);
                Vec3d edgePos = pos.add(0.0, -edge * 0.9, 0.0);
                drawModel(matrices, framebuffer, ghost, edgePos, camera,
                        ghost.scale * (1.0F + edge), withAlpha(color, modelAlpha * 0.5F * edgePulse));
            }
            int mainColor = ghost.totem ? color : 0xFFFFFF;
            drawModel(matrices, framebuffer, ghost, pos, camera, ghost.scale, withAlpha(mainColor, modelAlpha));
        }
    }

    // Billboard pass (source: second half of onWorldRender). The source's
    // !Rain.getEnabled6() gate has no equivalent here and is dropped.
    private void renderBillboards(EventRender3D event) {
        if (ghosts.isEmpty()) return;
        boolean doGlow = glow.get().floatValue() > 0.0F;
        boolean doSparks = sparks.get();
        boolean anyTotem = false;
        for (GhostInstance ghost : ghosts) {
            if (ghost.totem) {
                anyTotem = true;
                break;
            }
        }
        if (!doGlow && !doSparks && !anyTotem) return;

        AbstractTexture glowTexture = mc.getTextureManager().getTexture(GLOW_TEXTURE);
        var glowView = glowTexture != null ? glowTexture.getGlTextureView() : null;
        if (glowView == null) return;
        Framebuffer framebuffer = mc.getFramebuffer();
        if (framebuffer == null) return;

        long now = System.nanoTime();
        Vec3d camera = event.getCameraPos();
        float yaw = mc.gameRenderer.getCamera().getYaw();
        float pitch = mc.gameRenderer.getCamera().getPitch();
        MatrixStack matrices = event.getMatrixStack();

        BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE_COLOR);
        int count = 0;
        for (GhostInstance ghost : ghosts) {
            if (ghost.level != mc.world) continue;
            float progress = (float) (now - ghost.startNanos) / (float) ghost.lifeNanos;
            if (progress >= 1.0F) continue;
            float fade = easeOut2(progress);
            if (fade <= 0.01F) continue;
            float rise = easeOut(progress);
            float seconds = getProgress(ghost, now);
            int color = getColor(ghost, now);
            if (doGlow) {
                count += renderGlow(builder, matrices, ghost, camera, yaw, pitch, rise, fade, seconds, color);
            }
            if (doSparks) {
                count += renderSparks(builder, matrices, ghost, camera, yaw, pitch, rise, fade, seconds, color);
            }
            if (ghost.totem) {
                count += renderTotemBillboards(builder, matrices, ghost, camera, yaw, pitch, rise, fade, seconds, color);
            }
        }

        BuiltBuffer built = builder.end();
        if (built == null) return;
        try {
            if (count > 0) {
                uploadPass(framebuffer, QUAD_PIPELINE, "Sampler0", glowView, built,
                        built.getDrawParameters().vertexCount());
            }
        } finally {
            built.close();
        }
    }

    // Source: render(BufferBuilder, PoseStack, instance, camPos, yaw, pitch, rise, fade, seconds, color).
    private int renderGlow(BufferBuilder builder, MatrixStack matrices, GhostInstance ghost, Vec3d camera,
                           float yaw, float pitch, float rise, float fade, float seconds, int color) {
        float glowValue = glow.get().floatValue();
        float size = glowSize.get().floatValue();
        float pulse = 0.85F + 0.15F * (float) Math.sin(seconds * 3.4F + ghost.index);
        double x = ghost.position.x - camera.x;
        double y = ghost.position.y + rise + 1.0 - camera.y;
        double z = ghost.position.z - camera.z;
        int count = 0;
        count += billboard(builder, matrices, x, y, z,
                3.1F * size * pulse, 5.2F * size * pulse, 0.0F, yaw, pitch,
                withAlpha(color, MathHelper.clamp(glowValue * fade * 0.18F, 0.0F, 1.0F)));
        count += billboard(builder, matrices, x, y, z,
                1.7F * size * pulse, 2.9F * size * pulse, 0.0F, yaw, pitch,
                withAlpha(color, MathHelper.clamp(glowValue * fade * 0.35F, 0.0F, 1.0F)));
        return count;
    }

    private int renderSparks(BufferBuilder builder, MatrixStack matrices, GhostInstance ghost, Vec3d camera,
                             float yaw, float pitch, float rise, float fade, float seconds, int color) {
        int sparkTotal = Math.round(sparkCount.get().floatValue());
        Random random = new Random(ghost.index * 9176L + 1L);
        int count = 0;
        for (int i = 0; i < sparkTotal; i++) {
            float phase = random.nextFloat();
            float cycle = (seconds * (0.4F + random.nextFloat() * 0.5F) + phase) % 1.0F;
            double angle = random.nextFloat() * Math.PI * 2.0;
            double radius = 0.25 + random.nextFloat() * 0.45;
            double orbitPulse = Math.sin(seconds * 2.5 + i) * 0.12;
            float sparkFade = (1.0F - cycle) * fade;
            if (sparkFade <= 0.02F) continue;
            double x = ghost.position.x + Math.cos(angle) * radius + orbitPulse - camera.x;
            double y = ghost.position.y + 0.1 + cycle * (rise + 2.1) - camera.y;
            double z = ghost.position.z + Math.sin(angle) * radius - camera.z;
            float size = 0.1F + 0.1F * (1.0F - cycle);
            count += billboard(builder, matrices, x, y, z, size, size, 0.0F, yaw, pitch,
                    withAlpha(color, MathHelper.clamp(sparkFade * 1.1F, 0.0F, 1.0F)));
        }
        return count;
    }

    // Source: renderGhost(...) - totem ghosts only.
    private int renderTotemBillboards(BufferBuilder builder, MatrixStack matrices, GhostInstance ghost, Vec3d camera,
                                      float yaw, float pitch, float rise, float fade, float seconds, int color) {
        double centerY = ghost.position.y + rise + ghost.height * 0.95 + 0.18;
        double x = ghost.position.x - camera.x;
        double y = centerY - camera.y;
        double z = ghost.position.z - camera.z;
        float pulse = 0.94F + 0.06F * (float) Math.sin(seconds * 5.2F + ghost.index);
        float ringAlpha = MathHelper.clamp(fade * 1.15F, 0.0F, 1.0F);
        int count = 0;
        count += billboard(builder, matrices, x, y, z,
                0.55F * pulse, 0.18F * pulse, 0.0F, yaw, pitch,
                withAlpha(color, MathHelper.clamp(fade * 0.55F, 0.0F, 1.0F)));
        count += billboard(builder, matrices, x, y, z,
                0.28F * pulse, 0.09F * pulse, 0.0F, yaw, pitch,
                withAlpha(65382, MathHelper.clamp(fade * 0.9F, 0.0F, 1.0F)));
        int segments = 32;
        float spin = seconds * 1.15F;
        count += renderRing(builder, matrices, ghost, camera, yaw, pitch, centerY, 0.34F, spin, 0.11F,
                segments, color, ringAlpha);
        count += renderRing(builder, matrices, ghost, camera, yaw, pitch, centerY, 0.28F, -spin * 0.65F, 0.075F,
                segments, 65348, ringAlpha);
        return count;
    }

    private int renderRing(BufferBuilder builder, MatrixStack matrices, GhostInstance ghost, Vec3d camera,
                           float yaw, float pitch, double centerY, float radius, float spin, float size,
                           int segments, int color, float alpha) {
        int count = 0;
        for (int i = 0; i < segments; i++) {
            double angle = spin + i * (Math.PI * 2 / segments);
            double x = ghost.position.x + Math.cos(angle) * radius - camera.x;
            double y = centerY + Math.sin(angle) * 0.025 - camera.y;
            double z = ghost.position.z + Math.sin(angle) * radius - camera.z;
            count += billboard(builder, matrices, x, y, z, size, size, 0.0F, yaw, pitch, withAlpha(color, alpha));
        }
        return count;
    }

    // Source: renderBillboard(...) with POSITION_TEX_COLOR vertices.
    private int billboard(BufferBuilder builder, MatrixStack matrices, double x, double y, double z,
                          float width, float height, float roll, float yaw, float pitch, int color) {
        if ((color >>> 24) <= 1) return 0;
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        Matrix4f mat = matrices.peek().getPositionMatrix();
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        int a = color >>> 24, r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        builder.vertex(mat, -hw, -hh, 0.0F).texture(0.0F, 0.0F).color(r, g, b, a);
        builder.vertex(mat, -hw, hh, 0.0F).texture(0.0F, 1.0F).color(r, g, b, a);
        builder.vertex(mat, hw, hh, 0.0F).texture(1.0F, 1.0F).color(r, g, b, a);
        builder.vertex(mat, hw, -hh, 0.0F).texture(1.0F, 0.0F).color(r, g, b, a);
        matrices.pop();
        return 4;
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

    private void uploadPass(Framebuffer framebuffer, RenderPipeline pipeline, String sampler,
                            com.mojang.blaze3d.textures.GpuTextureView textureView,
                            BuiltBuffer built, int vertexCount) {
        var params = built.getDrawParameters();
        if (params.indexCount() <= 0) return;
        var device = RenderSystem.getDevice();
        GpuBuffer vertexBuffer = device.createBuffer(() -> "realclient-ghost-hit-verts",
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
            access.realclient$invokeSetupTransforms(state, matrices, state.bodyYaw, scale);
            matrices.scale(-1.0F, -1.0F, 1.0F);
            access.realclient$invokeScale(state, matrices);
        } else {
            matrices.scale(-1.0F, -1.0F, 1.0F);
        }
        matrices.translate(0.0F, -1.501F, 0.0F);
    }

    private int getColor(GhostInstance ghost, long nowNanos) {
        if (ghost.totem) return 65280;
        if (rainbowGlow.get()) {
            float hue = (float) ((nowNanos / 8_000_000L + ghost.index * 40L) % 360L) / 360.0F;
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

    private float easeOut(float p) {
        float q = 1.0F - p;
        return riseHeight.get().floatValue() * (1.0F - q * q * q);
    }

    private float easeOut2(float p) {
        float q = MathHelper.clamp(p / 0.08F, 0.0F, 1.0F);
        float r = 1.0F - p;
        return q * r * r;
    }

    private float getProgress(GhostInstance ghost, long nowNanos) {
        return (float) (nowNanos - ghost.startNanos) / 1.0E9F;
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
        final ClientWorld level;
        final int index;
        final int entityId;
        final boolean totem;
        final long lifeNanos;

        GhostInstance(LivingEntityRenderState state, @SuppressWarnings("rawtypes") EntityModel model, Identifier texture,
                      ILivingEntityRendererAccess access,
                      Vec3d position, long startNanos, float scale, float height, ClientWorld level, int index, int entityId,
                      boolean totem, long lifeNanos) {
            this.state = state;
            this.model = model;
            this.texture = texture;
            this.access = access;
            this.position = position;
            this.startNanos = startNanos;
            this.scale = scale;
            this.height = height;
            this.level = level;
            this.index = index;
            this.entityId = entityId;
            this.totem = totem;
            this.lifeNanos = lifeNanos;
        }
    }
}
