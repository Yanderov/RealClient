package realclient.renderengine.render;

import java.nio.FloatBuffer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.util.math.Box;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.providers.ShaderProgram;

@Environment(EnvType.CLIENT)
public final class WaveBlockOverlayRenderer {
    private static final int STRIDE = 5 * Float.BYTES;
    private static final int MAX_VERTICES = 36;
    private static WaveBlockOverlayRenderer instance;

    private final float[] vertices = new float[MAX_VERTICES * 5];
    private int vertexCount;
    private ShaderProgram shader;
    private int vao, vbo, drawFbo;
    private int attachedColorTexture;
    private int attachedWidth;
    private int attachedHeight;
    private boolean framebufferComplete;
    private boolean failed;

    public static WaveBlockOverlayRenderer getInstance() {
        if (instance == null) instance = new WaveBlockOverlayRenderer();
        return instance;
    }

    public void render(Matrix4f modelView, Matrix4f projection, Box box, String mode, float alpha, int[] palette) {
        if (shader != null && !GL20.glIsProgram(shader.id())) {
            // the program disappeared (resource reload / context change): build it again instead of staying off
            invalidate();
        }
        ensureInitialized();
        if (shader == null || alpha <= 0.0F || palette == null || palette.length == 0) return;
        Framebuffer target = MinecraftClient.getInstance().getFramebuffer();
        if (target == null || !(target.getColorAttachment() instanceof GlTexture colorTexture)) return;
        if (drawFbo == 0) drawFbo = GL30.glGenFramebuffers();

        buildVisibleFaces(box);
        GlState.Snapshot state = GlState.push();
        try {

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, drawFbo);
            int colorTextureId = colorTexture.getGlId();
            // Re-attach every frame: after F11 / a window resize Minecraft recreates its color texture and the
            // driver often hands out the SAME GL id again.  Comparing ids then skipped the re-attach and the
            // shader kept drawing into the deleted (orphaned) texture - only the outline stayed visible.
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, colorTextureId, 0);
            if (attachedColorTexture != colorTextureId || attachedWidth != target.textureWidth
                    || attachedHeight != target.textureHeight || !framebufferComplete) {
                attachedColorTexture = colorTextureId;
                attachedWidth = target.textureWidth;
                attachedHeight = target.textureHeight;
                framebufferComplete =
                    GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
            }
            if (!framebufferComplete) return;
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GL11.glViewport(0, 0, target.textureWidth, target.textureHeight);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);

            shader.use();
            setMatrix("ModelViewMat", modelView);
            setMatrix("ProjMat", projection);
            GL20.glUniform1f(shader.getUniformLocation("time"), (System.currentTimeMillis() % 10_000_000L) / 1000.0F);
            GL20.glUniform2f(shader.getUniformLocation("resolution"), 512.0F, 512.0F);
            GL20.glUniform1f(shader.getUniformLocation("alpha"), Math.min(1.0F, alpha) * 0.85F);
            GL20.glUniform1i(shader.getUniformLocation("mode"), modeIndex(mode));
            setColor("themeColorA", palette[0]);
            setColor("themeColorB", palette[Math.min(1, palette.length - 1)]);
            setColor("themeColorC", palette[Math.min(2, palette.length - 1)]);
            GL20.glUniform1i(shader.getUniformLocation("themeColorCount"), Math.min(3, palette.length));

            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) vertices.length * Float.BYTES, GL15.GL_STREAM_DRAW);
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, vertices);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertexCount);
        } finally {
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL20.glUseProgram(0);
            GlState.pop(state);
        }
    }

    private void setColor(String uniform, int color) {
        GL20.glUniform3f(shader.getUniformLocation(uniform),
            ((color >>> 16) & 255) / 255.0F,
            ((color >>> 8) & 255) / 255.0F,
            (color & 255) / 255.0F);
    }

    private void ensureInitialized() {
        if (shader != null || failed) return;
        try {
            shader = ShaderProgram.fromResources("assets/realclient/shaders/core/block_overlay.vsh",
                "assets/realclient/shaders/core/block_overlay.fsh");
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) vertices.length * Float.BYTES, GL15.GL_STREAM_DRAW);
            int pos = GL20.glGetAttribLocation(shader.id(), "Position");
            int uv = GL20.glGetAttribLocation(shader.id(), "UV0");
            GL20.glVertexAttribPointer(pos, 3, GL11.GL_FLOAT, false, STRIDE, 0L);
            GL20.glEnableVertexAttribArray(pos);
            GL20.glVertexAttribPointer(uv, 2, GL11.GL_FLOAT, false, STRIDE, 3L * Float.BYTES);
            GL20.glEnableVertexAttribArray(uv);
            GL30.glBindVertexArray(0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        } catch (RuntimeException exception) {
            failed = true;
            System.err.println("[RealClient][BlockOverlay] Shader initialization failed: " + exception.getMessage());
        }
    }

    private void setMatrix(String uniform, Matrix4f matrix) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buffer = stack.mallocFloat(16);
            matrix.get(buffer);
            GL20.glUniformMatrix4fv(shader.getUniformLocation(uniform), false, buffer);
        }
    }

    private static int modeIndex(String mode) {
        if ("Rainbow".equalsIgnoreCase(mode)) return 1;
        if ("Water".equalsIgnoreCase(mode)) return 2;
        if ("Ocean".equalsIgnoreCase(mode)) return 3;
        return 0;
    }

    private void buildVisibleFaces(Box b) {
        int i = 0;

        if (0.0 < b.minZ) {
            i = quad(i,b.minX,b.minY,b.minZ,b.maxX,b.minY,b.minZ,b.maxX,b.maxY,b.minZ,b.minX,b.maxY,b.minZ);
        } else if (0.0 > b.maxZ) {
            i = quad(i,b.maxX,b.minY,b.maxZ,b.minX,b.minY,b.maxZ,b.minX,b.maxY,b.maxZ,b.maxX,b.maxY,b.maxZ);
        }
        if (0.0 > b.maxY) {
            i = quad(i,b.minX,b.maxY,b.minZ,b.maxX,b.maxY,b.minZ,b.maxX,b.maxY,b.maxZ,b.minX,b.maxY,b.maxZ);
        } else if (0.0 < b.minY) {
            i = quad(i,b.minX,b.minY,b.maxZ,b.maxX,b.minY,b.maxZ,b.maxX,b.minY,b.minZ,b.minX,b.minY,b.minZ);
        }
        if (0.0 < b.minX) {
            i = quad(i,b.minX,b.minY,b.maxZ,b.minX,b.minY,b.minZ,b.minX,b.maxY,b.minZ,b.minX,b.maxY,b.maxZ);
        } else if (0.0 > b.maxX) {
            i = quad(i,b.maxX,b.minY,b.minZ,b.maxX,b.minY,b.maxZ,b.maxX,b.maxY,b.maxZ,b.maxX,b.maxY,b.minZ);
        }
        vertexCount = i / 5;
    }

    private int quad(int i, double x0,double y0,double z0,double x1,double y1,double z1,double x2,double y2,double z2,double x3,double y3,double z3) {
        i = vertex(i,x0,y0,z0,0,0); i = vertex(i,x1,y1,z1,1,0); i = vertex(i,x2,y2,z2,1,1);
        i = vertex(i,x0,y0,z0,0,0); i = vertex(i,x2,y2,z2,1,1); return vertex(i,x3,y3,z3,0,1);
    }
    private int vertex(int i,double x,double y,double z,float u,float v) {
        vertices[i++]=(float)x; vertices[i++]=(float)y; vertices[i++]=(float)z; vertices[i++]=u; vertices[i++]=v; return i;
    }

    public void invalidate() {
        if (shader != null) { shader.delete(); shader = null; }
        if (vbo != 0) { GL15.glDeleteBuffers(vbo); vbo = 0; }
        if (vao != 0) { GL30.glDeleteVertexArrays(vao); vao = 0; }
        if (drawFbo != 0) { GL30.glDeleteFramebuffers(drawFbo); drawFbo = 0; }
        attachedColorTexture = 0;
        attachedWidth = 0;
        attachedHeight = 0;
        framebufferComplete = false;
        failed = false;
    }
}
