package realclient.module.impl.combat;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.EndCrystalEntityModel;
import net.minecraft.client.render.entity.state.EndCrystalEntityRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import realclient.event.render.EventRender3D;

/**
 * Verbatim Yarn port of Dimasik CrystalAuraModelState + CrystalAuraGlowState:
 * ghost EndCrystal rendered to an offscreen target with crystal_aura_model
 * (fresnel pearl) pipeline, then composited with crystal_aura_glow
 * (32-sample golden-angle glow, fullscreen triangle) into the main framebuffer.
 * Shaders are the decrypted originals (HCU1 -> crystal_aura_model/glow).
 * Lifecycle: 1200ms spawn-wait, 450ms fade-out, max 32 entries, color 10373375.
 */
@Environment(EnvType.CLIENT)
public final class CrystalAuraModelState {
    private static final Identifier TEXTURES_ENTITY_END = Identifier.ofVanilla("textures/entity/end_crystal/end_crystal.png");
    private static final RenderPipeline MODEL_PIPELINE = net.minecraft.client.gl.RenderPipelines.register(RenderPipeline.builder(net.minecraft.client.gl.RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
        .withLocation(Identifier.of("realclient", "pipeline/crystal_aura_model"))
        .withVertexShader(Identifier.of("realclient", "core/crystal_aura_model"))
        .withFragmentShader(Identifier.of("realclient", "core/crystal_aura_model"))
        .withSampler("Sampler0")
        .withDepthTestFunction(DepthTestFunction.GREATER_DEPTH_TEST)
        .withVertexFormat(net.minecraft.client.render.VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
        .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
        .build());
    private static final RenderPipeline GLOW_PIPELINE = net.minecraft.client.gl.RenderPipelines.register(RenderPipeline.builder()
        .withLocation(Identifier.of("realclient", "pipeline/crystal_aura_glow"))
        .withVertexShader(Identifier.of("realclient", "core/hands_fullscreen"))
        .withFragmentShader(Identifier.of("realclient", "core/crystal_aura_glow"))
        .withVertexFormat(net.minecraft.client.render.VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
        .withUniform("CrystalAuraGlow", net.minecraft.client.gl.UniformType.UNIFORM_BUFFER)
        .withSampler("MaskSampler")
        .withCull(false)
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false)
        .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
        .build());

    private final GlowState glowState = new GlowState();
    private final EndCrystalEntityRenderState endCrystalRenderState = new EndCrystalEntityRenderState();
    private EndCrystalEntityModel endCrystalModel;
    private SimpleFramebuffer textureTarget;
    private final List<TargetCandidate> list = new ArrayList<>();
    private long timestamp;
    private float value;

    public void clear() {
        this.list.clear();
        this.timestamp = 0L;
    }

    private void drawCommandEncoder(
        CommandEncoder commandEncoder, Framebuffer renderTarget, RenderPipeline otherPipeline, GpuBuffer gpuBuffer, GpuBuffer otherGpuBuffer, com.mojang.blaze3d.vertex.VertexFormat.IndexType indexType, int count, AbstractTexture texture
    ) {
        try (RenderPass renderPass = commandEncoder.createRenderPass(
                () -> "crystalAuraGhost", renderTarget.getColorAttachmentView(), java.util.OptionalInt.empty(), renderTarget.getDepthAttachmentView(), OptionalDouble.empty()
            )) {
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setPipeline(otherPipeline);
            renderPass.bindTexture("Sampler0", texture.getGlTextureView(), texture.getSampler());
            renderPass.setVertexBuffer(0, gpuBuffer);
            renderPass.setIndexBuffer(otherGpuBuffer, indexType);
            renderPass.drawIndexed(count, 1, 0, 0);
        }
    }

    public void calculateVec(Vec3d vec) {
        if (vec != null) {
            for (TargetCandidate targetCandidate : this.list) {
                if (targetCandidate.lastTickMs == 0L && !(targetCandidate.vec.squaredDistanceTo(vec) >= 0.25)) {
                    targetCandidate.lastTickMs = System.currentTimeMillis();
                    targetCandidate.active = true;
                    return;
                }
            }
            for (TargetCandidate otherTargetCandidate : this.list) {
                if (otherTargetCandidate.vec.squaredDistanceTo(vec) < 0.25) {
                    return;
                }
            }
            this.calculate(vec);
            TargetCandidate nextTargetCandidate = this.list.get(this.list.size() - 1);
            nextTargetCandidate.lastTickMs = System.currentTimeMillis();
            nextTargetCandidate.active = true;
        }
    }

    private void create(EventRender3D obj, TargetCandidate targetCandidate, long time) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        if (fb == null) {
            return;
        }
        EndCrystalEntityModel model = this.computeEndCrystalModel(mc);
        if (model == null) {
            return;
        }
        float delta = MathHelper.clamp((float) (time - targetCandidate.elapsedMs) / 180.0F, 0.0F, 1.0F);
        float alpha = 1.0F - (float) Math.pow(1.0F - delta, 3.0);
        if (targetCandidate.active && !targetCandidate.enabled) {
            alpha = 1.0F;
        }
        float scale = targetCandidate.lastTickMs == 0L ? 0.0F : MathHelper.clamp((float) (time - targetCandidate.lastTickMs) / 450.0F, 0.0F, 1.0F);
        float offset = alpha * (1.0F - scale) * (1.0F - scale);
        float factor = 0.5F + 0.5F * alpha;
        Vec3d vec = targetCandidate.vec.add(0.0, targetCandidate.active ? 0.5 * (1.0F - (1.0F - scale) * (1.0F - scale)) : 0.0, 0.0);
        Vec3d otherVec = obj.getCameraPos();
        Matrix4f pose = new Matrix4f(obj.getMatrixStack().peek().getPositionMatrix());
        pose.translate((float) (vec.x - otherVec.x), (float) (vec.y - otherVec.y), (float) (vec.z - otherVec.z));
        pose.translate(0.0F, 1.0F, 0.0F);
        pose.scale(factor, factor, factor);
        pose.translate(0.0F, -1.0F, 0.0F);
        pose.scale(2.0F, 2.0F, 2.0F);
        pose.translate(0.0F, -0.5F, 0.0F);
        this.endCrystalRenderState.age = this.value;
        this.endCrystalRenderState.baseVisible = false;
        model.setAngles(this.endCrystalRenderState);
        // Build into a raw BufferBuilder with POSITION_TEXTURE_COLOR matching the model pipeline.
        net.minecraft.client.render.BufferBuilder builder = new net.minecraft.client.render.BufferBuilder(
            new net.minecraft.client.util.BufferAllocator(1 << 20), VertexFormat.DrawMode.QUADS, net.minecraft.client.render.VertexFormats.POSITION_TEXTURE_COLOR);
        net.minecraft.client.util.math.MatrixStack stack = new net.minecraft.client.util.math.MatrixStack();
        stack.peek().getPositionMatrix().set(pose);
        model.render(stack, builder, 15728880, OverlayTexture.DEFAULT_UV, -4426241);
        net.minecraft.client.render.BuiltBuffer built = builder.end();
        if (built == null) {
            return;
        }
        GpuBuffer gpuBuffer = null;
        try {
            var params = built.getDrawParameters();
            int count = params.indexCount();
            var sequential = RenderSystem.getSequentialBuffer(params.mode());
            GpuBuffer otherGpuBuffer = sequential.getIndexBuffer(count);
            com.mojang.blaze3d.vertex.VertexFormat.IndexType indexType = sequential.getIndexType();
            ByteBuffer verts = built.getBuffer().duplicate();
            gpuBuffer = RenderSystem.getDevice().createBuffer(() -> "crystalAuraGhost", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, verts.remaining());
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(gpuBuffer.slice(), verts);
            AbstractTexture texture = mc.getTextureManager().getTexture(TEXTURES_ENTITY_END);
            this.update(fb.textureWidth, fb.textureHeight);
            CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
            commandEncoder.clearColorAndDepthTextures(this.textureTarget.getColorAttachment(), 0, this.textureTarget.getDepthAttachment(), 0.0);
            this.drawCommandEncoder(commandEncoder, this.textureTarget, MODEL_PIPELINE, gpuBuffer, otherGpuBuffer, indexType, count, texture);
            float ratio = (float) Math.max(1.5, vec.distanceTo(otherVec));
            float dist = MathHelper.clamp(fb.textureHeight * 0.08F / ratio, 5.0F, 24.0F);
            this.glowState.createRenderTarget(this.textureTarget, fb, 10373375, dist, offset);
        } finally {
            if (gpuBuffer != null) {
                gpuBuffer.close();
            }
            built.close();
        }
    }

    public boolean isValid(double delta, double alpha, double scale) {
        return this.list.stream().anyMatch(targetCandidate -> Math.abs(delta - targetCandidate.vec.x) < 0.3
            && Math.abs(scale - targetCandidate.vec.z) < 0.3 && Math.abs(alpha - targetCandidate.vec.y) < 0.5);
    }

    public void onRender3DEvent(EventRender3D obj) {
        long time = System.currentTimeMillis();
        float delta = this.timestamp == 0L ? 0.0F : MathHelper.clamp((float) (time - this.timestamp) / 1000.0F, 0.0F, 0.1F);
        this.timestamp = time;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            this.clear();
        } else {
            this.value += delta * 20.0F;
            Iterator<TargetCandidate> iterator = this.list.iterator();
            while (iterator.hasNext()) {
                TargetCandidate targetCandidate = iterator.next();
                if (targetCandidate.lastTickMs == 0L) {
                    boolean flag = !mc.world.getEntitiesByClass(
                        EndCrystalEntity.class,
                        new Box(targetCandidate.vec.add(-0.5, -0.5, -0.5), targetCandidate.vec.add(0.5, 1.0, 0.5)),
                        endCrystal -> endCrystal.isAlive() && endCrystal.getEntityPos().squaredDistanceTo(targetCandidate.vec) < 0.25
                    ).isEmpty();
                    if (flag) {
                        targetCandidate.enabled = true;
                    } else if (targetCandidate.enabled || time - targetCandidate.elapsedMs >= 1200L) {
                        targetCandidate.lastTickMs = time;
                        targetCandidate.active = targetCandidate.enabled;
                    }
                }
                if (targetCandidate.lastTickMs != 0L && time - targetCandidate.lastTickMs >= 450L) {
                    iterator.remove();
                } else {
                    this.create(obj, targetCandidate, time);
                }
            }
        }
    }

    public void calculate(Vec3d vec) {
        if (vec != null) {
            for (TargetCandidate targetCandidate : this.list) {
                if (targetCandidate.lastTickMs == 0L && targetCandidate.vec.squaredDistanceTo(vec) < 0.25) {
                    return;
                }
            }
            if (this.list.size() >= 32) {
                this.list.remove(0);
            }
            this.list.add(new TargetCandidate(vec));
        }
    }

    private void update(int count, int index) {
        count = Math.max(1, count);
        index = Math.max(1, index);
        if (this.textureTarget == null) {
            this.textureTarget = new SimpleFramebuffer("crystal-aura-ghost", count, index, true);
        } else if (this.textureTarget.textureWidth != count || this.textureTarget.textureHeight != index) {
            this.textureTarget.resize(count, index);
        }
    }

    private EndCrystalEntityModel computeEndCrystalModel(MinecraftClient mc) {
        if (this.endCrystalModel == null) {
            try {
                ModelPart root = EndCrystalEntityModel.getTexturedModelData().createModel();
                if (root == null) {
                    return null;
                }
                this.endCrystalModel = new EndCrystalEntityModel(root);
            } catch (Throwable ignored) {
                return null;
            }
        }
        return this.endCrystalModel;
    }

    private static final class TargetCandidate {
        private final Vec3d vec;
        private final long elapsedMs = System.currentTimeMillis();
        private long lastTickMs;
        private boolean enabled;
        private boolean active;

        private TargetCandidate(Vec3d otherVec) {
            this.vec = otherVec;
        }
    }

    /** Verbatim port of CrystalAuraModelStateCrystalAuraGlowState. */
    static final class GlowState {
        public void createRenderTarget(Framebuffer renderTarget, Framebuffer otherRenderTarget, int count, float value, float delta) {
            if (renderTarget != null && otherRenderTarget != null && renderTarget.getColorAttachmentView() != null && !(delta <= 0.0F)) {
                CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
                GpuBuffer gpuBuffer = null;
                try (MemoryStack memoryStack = MemoryStack.stackPush()) {
                    ByteBuffer buffer = Std140Builder.onStack(memoryStack, 48)
                        .putVec4((count >> 16 & 0xFF) / 255.0F, (count >> 8 & 0xFF) / 255.0F, (count & 0xFF) / 255.0F, delta)
                        .putVec4((float) (System.currentTimeMillis() % 100000L) / 1000.0F, value, 0.0F, 0.0F)
                        .putVec2(renderTarget.textureWidth, renderTarget.textureHeight)
                        .get();
                    gpuBuffer = RenderSystem.getDevice().createBuffer(() -> "crystalAuraGlow", 128, buffer);
                    try (RenderPass renderPass = commandEncoder.createRenderPass(() -> "crystalAuraGlow", otherRenderTarget.getColorAttachmentView(), java.util.OptionalInt.empty())) {
                        RenderSystem.bindDefaultUniforms(renderPass);
                        renderPass.bindTexture("MaskSampler", renderTarget.getColorAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
                        renderPass.setUniform("CrystalAuraGlow", gpuBuffer);
                        renderPass.setPipeline(GLOW_PIPELINE);
                        renderPass.draw(3, 1);
                    }
                } finally {
                    if (gpuBuffer != null) {
                        gpuBuffer.close();
                    }
                }
            }
        }
    }
}
