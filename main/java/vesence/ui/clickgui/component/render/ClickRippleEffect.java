package vesence.ui.clickgui.component.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import vesence.renderengine.providers.GlState;
import vesence.renderengine.providers.ShaderProgram;
import vesence.renderengine.render.Renderer2D;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class ClickRippleEffect {

    private static final int RIPPLES_PER_BATCH = 8;
    private static final long EFFECT_DURATION_MS = 1200L;
    private static final String VERTEX_SHADER =
            "assets/vesence/shaders/core/gui_ripple_effect.vsh";
    private static final String FRAGMENT_SHADER =
            "assets/vesence/shaders/core/gui_ripple_effect.fsh";

    private static final List<Ripple> RIPPLES = new ArrayList<>();
    private static ShaderProgram shader;
    private static int vao;
    private static int sourceTexture;
    private static int textureWidth;
    private static int textureHeight;
    private static boolean sourceSrgb;
    private static boolean initFailed;

    private ClickRippleEffect() {
    }

    public static void addRipple(float x, float y) {
        RIPPLES.add(new Ripple(x, y, System.currentTimeMillis()));
    }

    public static void render(Renderer2D renderer, float framebufferScale) {
        long now = System.currentTimeMillis();
        pruneFinished(now);
        if (renderer == null || RIPPLES.isEmpty()) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        if (width <= 1 || height <= 1) return;

        renderer.flush();
        GlState.Snapshot state = GlState.push();
        try {
            if (!ensureInitialized()) return;
            ensureSourceTexture(width, height, state.framebufferSrgbEnabled);
            if (sourceTexture == 0) return;

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glColorMask(true, true, true, true);
            GL11.glDepthMask(false);
            if (state.framebufferSrgbEnabled) GL11.glEnable(GL30.GL_FRAMEBUFFER_SRGB);
            else GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);

            float scale = Math.max(0.0001f, framebufferScale);
            for (int batchStart = 0; batchStart < RIPPLES.size(); batchStart += RIPPLES_PER_BATCH) {
                int count = Math.min(RIPPLES_PER_BATCH, RIPPLES.size() - batchStart);

                captureFramebuffer(state, width, height);

                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, state.drawFramebuffer);
                if (state.drawBuffer != GL11.GL_NONE) {
                    GL11.glDrawBuffer(state.drawBuffer);
                }
                GL11.glViewport(0, 0, width, height);

                shader.use();
                GL30.glBindVertexArray(vao);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexture);
                setUniform1i("uSource", 0);
                setUniform2f("uResolution", width, height);
                setUniform1i("uRippleCount", count);

                for (int i = 0; i < count; i++) {
                    Ripple ripple = RIPPLES.get(batchStart + i);
                    float elapsedSeconds = (now - ripple.startTime) / 1000.0f;
                    setUniform2f("uCenters[" + i + "]", ripple.x * scale, ripple.y * scale);
                    setUniform1f("uTimes[" + i + "]", elapsedSeconds);
                }

                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            }
        } catch (Throwable error) {
            System.err.println("[ClickRippleEffect] Render failed: " + error.getMessage());
        } finally {
            GlState.pop(state);
        }
    }

    public static void clear() {
        RIPPLES.clear();
    }

    public static void close() {
        clear();
        releaseSourceTexture();
        try {
            if (shader != null) shader.delete();
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
        } catch (Throwable ignored) {
        }
        shader = null;
        vao = 0;
        initFailed = false;
    }

    private static void pruneFinished(long now) {
        Iterator<Ripple> iterator = RIPPLES.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().startTime >= EFFECT_DURATION_MS) {
                iterator.remove();
            }
        }
    }

    private static boolean ensureInitialized() {
        if (shader != null && vao != 0) {
            try {
                if (GL20.glIsProgram(shader.id()) && GL30.glIsVertexArray(vao)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            close();
        }
        if (initFailed) return false;

        try {
            shader = ShaderProgram.fromResources(VERTEX_SHADER, FRAGMENT_SHADER);
            vao = GL30.glGenVertexArrays();
            return true;
        } catch (Throwable error) {
            System.err.println("[ClickRippleEffect] Shader initialization failed: " + error.getMessage());
            close();
            initFailed = true;
            return false;
        }
    }

    private static void ensureSourceTexture(int width, int height, boolean srgb) {
        if (sourceTexture != 0 && textureWidth == width && textureHeight == height && sourceSrgb == srgb) {
            return;
        }

        releaseSourceTexture();
        textureWidth = width;
        textureHeight = height;
        sourceSrgb = srgb;
        sourceTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexture);
        int internalFormat = srgb ? GL21.GL_SRGB8_ALPHA8 : GL11.GL_RGBA8;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFormat, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    private static void captureFramebuffer(GlState.Snapshot state, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, state.drawFramebuffer);
        if (state.drawBuffer != GL11.GL_NONE) {
            GL11.glReadBuffer(state.drawBuffer);
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
    }

    private static void releaseSourceTexture() {
        if (sourceTexture != 0) {
            try {
                GlState.forgetTexture2D(sourceTexture);
                GL11.glDeleteTextures(sourceTexture);
            } catch (Throwable ignored) {
            }
        }
        sourceTexture = 0;
        textureWidth = 0;
        textureHeight = 0;
    }

    private static void setUniform1i(String name, int value) {
        int location = shader.getUniformLocation(name);
        if (location != -1) GL20.glUniform1i(location, value);
    }

    private static void setUniform1f(String name, float value) {
        int location = shader.getUniformLocation(name);
        if (location != -1) GL20.glUniform1f(location, value);
    }

    private static void setUniform2f(String name, float x, float y) {
        int location = shader.getUniformLocation(name);
        if (location != -1) GL20.glUniform2f(location, x, y);
    }

    private record Ripple(float x, float y, long startTime) {
    }
}
