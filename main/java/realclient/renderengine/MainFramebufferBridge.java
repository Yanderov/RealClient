package realclient.renderengine;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

@Environment(EnvType.CLIENT)
public final class MainFramebufferBridge {
    private static int framebuffer;
    private static int attachedTexture;
    private static int attachedWidth;
    private static int attachedHeight;
    private static boolean complete;
    private static long contextGeneration = Long.MIN_VALUE;

    private MainFramebufferBridge() {}

    public static boolean bind(MinecraftClient client) {
        Framebuffer main = client == null ? null : client.getFramebuffer();
        if (main == null || !(main.getColorAttachment() instanceof GlTexture color)) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            return false;
        }

        long generation = GlContextManager.getContextGeneration();
        if (contextGeneration != generation) {
            contextGeneration = generation;
            framebuffer = 0;
            attachedTexture = 0;
            complete = false;
        }

        int texture = color.getGlId();
        if (texture <= 0) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            return false;
        }
        if (framebuffer == 0) framebuffer = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);

        // Always re-attach: after F11 / resize Minecraft recreates the texture and the driver may reuse the
        // same GL id, so an id comparison alone would keep drawing into the deleted (orphaned) texture.
        GL30.glFramebufferTexture2D(
                GL30.GL_FRAMEBUFFER,
                GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D,
                texture,
                0
        );
        if (attachedTexture != texture || attachedWidth != main.textureWidth || attachedHeight != main.textureHeight) {
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            attachedTexture = texture;
            attachedWidth = main.textureWidth;
            attachedHeight = main.textureHeight;
            complete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        }
        if (!complete) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            return false;
        }
        return true;
    }

    public static void reset() {
        if (framebuffer != 0) {
            try { GL30.glDeleteFramebuffers(framebuffer); } catch (Throwable ignored) {}
        }
        framebuffer = 0;
        attachedTexture = 0;
        attachedWidth = 0;
        attachedHeight = 0;
        complete = false;
        contextGeneration = Long.MIN_VALUE;
    }
}
