package realclient.module.impl.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;

import java.nio.FloatBuffer;

final class SphericalPlasmaRenderer {
    private static final long GROWTH_DURATION_MS = 1300L;
    private static final float[] CUBE_POSITIONS = {

            -1,-1, 1,  1,-1, 1,  1, 1, 1,  -1,-1, 1,  1, 1, 1, -1, 1, 1,

             1,-1,-1, -1,-1,-1, -1, 1,-1,   1,-1,-1, -1, 1,-1,  1, 1,-1,

             1,-1, 1,  1,-1,-1,  1, 1,-1,   1,-1, 1,  1, 1,-1,  1, 1, 1,

            -1,-1,-1, -1,-1, 1, -1, 1, 1,  -1,-1,-1, -1, 1, 1, -1, 1,-1,

            -1, 1, 1,  1, 1, 1,  1, 1,-1,  -1, 1, 1,  1, 1,-1, -1, 1,-1,

            -1,-1,-1,  1,-1,-1,  1,-1, 1,  -1,-1,-1,  1,-1, 1, -1,-1, 1
    };
    private static final float[] CUBE = buildCube();

    private ShaderProgram shader;
    private boolean failed;
    private int vao;
    private int vbo;
    private int drawFbo;
    private int attachedColor;
    private int attachedDepth;
    private boolean framebufferComplete;
    private int targetId = Integer.MIN_VALUE;
    private long bornAt;

    void reset() {
        targetId = Integer.MIN_VALUE;
        bornAt = 0L;
    }

    void render(MatrixStack matrices, LivingEntity target, float tickDelta, float moduleAlpha,
                int color, boolean throughWalls, Matrix4f projection) {
        if (target == null || moduleAlpha <= 0.002F) return;
        ensureInitialized();
        if (shader == null) return;

        long now = System.currentTimeMillis();
        if (targetId != target.getId() || bornAt == 0L) {
            targetId = target.getId();
            bornAt = now;
        }

        float progress = MathHelper.clamp((now - bornAt) / (float) GROWTH_DURATION_MS, 0.0F, 1.0F);
        float growth = progress * progress * (3.0F - 2.0F * progress);
        if (growth <= 0.001F) return;

        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        double x = MathHelper.lerp(tickDelta, target.lastRenderX, target.getX());
        double baseY = MathHelper.lerp(tickDelta, target.lastRenderY, target.getY());
        double z = MathHelper.lerp(tickDelta, target.lastRenderZ, target.getZ());
        float height = Math.max(1.0F, target.getHeight());
        float fullRadius = Math.max(height * 0.58F, target.getWidth() * 0.95F);
        float radius = fullRadius * growth;
        double centerY = baseY + radius;
        float cameraX = (float) ((camera.x - x) / radius);
        float cameraY = (float) ((camera.y - centerY) / radius);
        float cameraZ = (float) ((camera.z - z) / radius);

        Matrix4f modelView = new Matrix4f(matrices.peek().getPositionMatrix())
                .translate((float) (x - camera.x), (float) (centerY - camera.y), (float) (z - camera.z))
                .scale(radius);
        draw(modelView, projection, cameraX, cameraY, cameraZ,
                (now % 10_000_000L) * 0.001F, moduleAlpha, color,
                8, throughWalls,
                Math.abs(cameraX) < 1.0F && Math.abs(cameraY) < 1.0F && Math.abs(cameraZ) < 1.0F);
    }

    private void draw(Matrix4f modelView, Matrix4f projection, float cameraX, float cameraY, float cameraZ,
                      float time, float opacity, int color, int samples,
                      boolean throughWalls, boolean cameraInsideCube) {
        Framebuffer framebuffer = MinecraftClient.getInstance().getFramebuffer();
        if (framebuffer == null || !(framebuffer.getColorAttachment() instanceof GlTexture colorTexture)) return;
        int colorId = colorTexture.getGlId();
        int depthId = framebuffer.getDepthAttachment() instanceof GlTexture depthTexture
                ? depthTexture.getGlId() : 0;

        GlState.Snapshot state = GlState.push(1);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, drawFbo);
            // re-attach every frame: textures recreated on F11/resize may reuse the same GL ids
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, colorId, 0);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                    GL11.GL_TEXTURE_2D, depthId, 0);
            if (attachedColor != colorId || attachedDepth != depthId) {
                attachedColor = colorId;
                attachedDepth = depthId;
                framebufferComplete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)
                        == GL30.GL_FRAMEBUFFER_COMPLETE;
            }
            if (!framebufferComplete) return;

            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glViewport(0, 0, framebuffer.textureWidth, framebuffer.textureHeight);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            GL11.glDepthMask(false);
            if (!throughWalls && depthId > 0) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);

            shader.use();
            matrixUniform("ModelViewMat", modelView);
            matrixUniform("ProjMat", projection);
            GL20.glUniform3f(shader.getUniformLocation("CameraPosition"), cameraX, cameraY, cameraZ);
            GL20.glUniform3f(shader.getUniformLocation("ThemeColor"),
                    (color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            GL20.glUniform1f(shader.getUniformLocation("Opacity"), opacity);
            GL20.glUniform1f(shader.getUniformLocation("Time"), time);
            GL20.glUniform1i(shader.getUniformLocation("SampleCount"), samples);
            GL20.glUniform1i(shader.getUniformLocation("CameraInsideCube"), cameraInsideCube ? 1 : 0);

            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, CUBE.length / 6);
        } finally {
            GL11.glCullFace(GL11.GL_BACK);
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL20.glUseProgram(0);
            GlState.pop(state);
        }
    }

    private void ensureInitialized() {
        if (shader != null || failed) return;
        try {
            shader = ShaderProgram.fromResources(
                    "assets/realclient/shaders/core/targetesp_spherical_plasma_direct.vsh",
                    "assets/realclient/shaders/core/targetesp_spherical_plasma_direct.fsh");
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            drawFbo = GL30.glGenFramebuffers();
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, CUBE, GL15.GL_STATIC_DRAW);
            int position = shader.getAttributeLocation("Position");
            GL20.glVertexAttribPointer(position, 3, GL11.GL_FLOAT, false, 6 * Float.BYTES, 0L);
            GL20.glEnableVertexAttribArray(position);
            int normal = shader.getAttributeLocation("Normal");
            GL20.glVertexAttribPointer(normal, 3, GL11.GL_FLOAT, false, 6 * Float.BYTES, 3L * Float.BYTES);
            GL20.glEnableVertexAttribArray(normal);
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        } catch (RuntimeException exception) {
            failed = true;
            System.err.println("[RealClient][SphericalPlasma] Initialization failed: " + exception.getMessage());
        }
    }

    private void matrixUniform(String name, Matrix4f matrix) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            GL20.glUniformMatrix4fv(shader.getUniformLocation(name), false, buffer);
        }
    }

    private static float[] buildCube() {
        float[] result = new float[CUBE_POSITIONS.length * 2];
        float[][] normals = {
                {0, 0, 1}, {0, 0, -1}, {1, 0, 0},
                {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}
        };
        int out = 0;
        for (int vertex = 0; vertex < CUBE_POSITIONS.length / 3; vertex++) {
            int position = vertex * 3;
            float[] normal = normals[vertex / 6];
            result[out++] = CUBE_POSITIONS[position];
            result[out++] = CUBE_POSITIONS[position + 1];
            result[out++] = CUBE_POSITIONS[position + 2];
            result[out++] = normal[0];
            result[out++] = normal[1];
            result[out++] = normal[2];
        }
        return result;
    }
}
