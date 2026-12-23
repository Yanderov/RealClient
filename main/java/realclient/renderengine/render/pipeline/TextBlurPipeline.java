package realclient.renderengine.render.pipeline;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class TextBlurPipeline {
    private static final float[] IDENTITY_MATRIX = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    private ShaderProgram shader;
    private int vao, vbo, ubo;
    private ByteBuffer dataBuffer;
    private boolean initialized = false;
    private int viewportLocation = -1;
    private int matrixLocation = -1;
    private int sourceLocation = -1;
    private int atlasLocation = -1;
    private int configuredSourceTexture;
    private int configuredAtlasTexture;
    private GlState.Snapshot batchState;
    private boolean batchActive;

    private void ensureInitialized() {
        if (initialized) return;
        try {
            shader = ShaderProgram.fromResources("assets/realclient/shaders/core/textblur.vsh", "assets/realclient/shaders/core/textblur.fsh");

            int blockIndex = GL31.glGetUniformBlockIndex(shader.id(), "TextBlurData");
            if (blockIndex != -1) GL31.glUniformBlockBinding(shader.id(), blockIndex, 0);

            ubo = GL30.glGenBuffers();
            GL30.glBindBuffer(GL31.GL_UNIFORM_BUFFER, ubo);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, 80, GL15.GL_DYNAMIC_DRAW);
            GL30.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);

            dataBuffer = MemoryUtil.memAlloc(80).order(ByteOrder.nativeOrder());

            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            float[] vertices = { 0f, 0f, 1f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 0f, 1f };
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 0, 0);
            GL30.glBindVertexArray(0);
            viewportLocation = shader.getUniformLocation("uViewport");
            matrixLocation = shader.getUniformLocation("uMatrix");
            sourceLocation = shader.getUniformLocation("uSource");
            atlasLocation = shader.getUniformLocation("uAtlas");
            initialized = true;
        } catch (Exception e) {
            System.err.println("TextBlurPipeline initialization failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public boolean beginBatch(int atlasTexId, float[] matrix, float viewW, float viewH) {
        if (viewW <= 0 || viewH <= 0 || atlasTexId <= 0) return false;
        try {
            ensureInitialized();
            if (!initialized || shader == null) return false;
            if (batchActive) endBatch();

            batchState = GlState.push();
            Framebuffer mainFb = MinecraftClient.getInstance().getFramebuffer();
            int srcTexId = extractGlTexId(mainFb);
            if (srcTexId == 0) {
                GlState.pop(batchState);
                batchState = null;
                return false;
            }

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, batchState.drawFramebuffer);
            GL11.glViewport(0, 0, (int) viewW, (int) viewH);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);

            shader.use();
            GL20.glUniform2f(viewportLocation, viewW, viewH);
            float[] transform = matrix != null && matrix.length >= 9 ? matrix : IDENTITY_MATRIX;
            GL20.glUniformMatrix3fv(matrixLocation, false, transform);

            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, srcTexId);
            if (configuredSourceTexture != srcTexId) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                configuredSourceTexture = srcTexId;
            }
            if (sourceLocation != -1) GL20.glUniform1i(sourceLocation, 0);

            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlasTexId);
            if (configuredAtlasTexture != atlasTexId) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                configuredAtlasTexture = atlasTexId;
            }
            if (atlasLocation != -1) GL20.glUniform1i(atlasLocation, 1);

            GL30.glBindVertexArray(vao);
            batchActive = true;
            return true;
        } catch (Exception e) {
            if (batchState != null) {
                try { GlState.pop(batchState); } catch (Exception ignored) {}
                batchState = null;
            }
            batchActive = false;
            return false;
        }
    }

    public void endBatch() {
        if (!batchActive && batchState == null) return;
        try {
            GL30.glBindVertexArray(0);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        } finally {
            GlState.Snapshot state = batchState;
            batchState = null;
            batchActive = false;
            if (state != null) GlState.pop(state);
        }
    }

    private void cleanup() {
        try {
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
            if (vbo != 0) GL15.glDeleteBuffers(vbo);
            if (ubo != 0) GL15.glDeleteBuffers(ubo);
            vao = 0; vbo = 0; ubo = 0;
        } catch (Exception ignored) {}
    }

    public void drawGlyph(int atlasTexId, float pxRange, float atlasW, float atlasH,
                          float x, float y, float w, float h,
                          float u0, float v0, float u1, float v1,
                          float blurRadius, int color, float[] matrix, float viewW, float viewH) {
        if (viewW <= 0 || viewH <= 0 || atlasTexId <= 0) return;
        boolean ownBatch = false;
        try {
            if (!batchActive) {
                if (!beginBatch(atlasTexId, matrix, viewW, viewH)) return;
                ownBatch = true;
            }

                dataBuffer.clear();

                dataBuffer.putFloat(x); dataBuffer.putFloat(y); dataBuffer.putFloat(w); dataBuffer.putFloat(h);

                dataBuffer.putFloat(u0); dataBuffer.putFloat(v0); dataBuffer.putFloat(u1); dataBuffer.putFloat(v1);

                dataBuffer.putFloat(blurRadius); dataBuffer.putFloat(pxRange); dataBuffer.putFloat(atlasW); dataBuffer.putFloat(atlasH);

                float a = ((color >> 24) & 0xFF) / 255f;
                float r = ((color >> 16) & 0xFF) / 255f;
                float g = ((color >> 8) & 0xFF) / 255f;
                float b = (color & 0xFF) / 255f;
                dataBuffer.putFloat(r); dataBuffer.putFloat(g); dataBuffer.putFloat(b); dataBuffer.putFloat(a);

                dataBuffer.putFloat(viewW); dataBuffer.putFloat(viewH); dataBuffer.putFloat(0f); dataBuffer.putFloat(0f);
                dataBuffer.flip();

                GL30.glBindBuffer(GL31.GL_UNIFORM_BUFFER, ubo);
                GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0, dataBuffer);
                GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 0, ubo);

                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        } catch (Exception e) {
            System.err.println("TextBlurPipeline draw failed: " + e.getMessage());
        } finally {
            if (ownBatch) endBatch();
        }
    }

    private static int extractGlTexId(Framebuffer framebuffer) {
        if (framebuffer == null) return 0;
        try {
            GpuTextureView view = framebuffer.getColorAttachmentView();
            if (view != null && !view.isClosed()) {
                if (view.texture() instanceof GlTexture glTex) return glTex.getGlId();
            }
        } catch (Exception ignored) {}
        try {
            if (framebuffer.getColorAttachment() instanceof GlTexture glTex) return glTex.getGlId();
        } catch (Exception ignored) {}
        return 0;
    }

    public void close() {
        endBatch();
        if (shader != null) shader.delete();
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
        if (vbo != 0) GL15.glDeleteBuffers(vbo);
        if (ubo != 0) GL15.glDeleteBuffers(ubo);
        if (dataBuffer != null) MemoryUtil.memFree(dataBuffer);
        initialized = false;
    }
}
