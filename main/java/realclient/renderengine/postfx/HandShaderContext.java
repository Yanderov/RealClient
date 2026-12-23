package realclient.renderengine.postfx;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

final class HandShaderContext {
    private final MinecraftClient client = MinecraftClient.getInstance();

    private GpuTexture sceneBeforeTexture;
    private GpuTexture sceneAfterTexture;
    private GpuTextureView sceneBeforeView;
    private GpuTextureView sceneAfterView;

    private GpuTexture depthBeforeTexture;
    private GpuTexture depthAfterTexture;
    private GpuTextureView depthBeforeView;
    private GpuTextureView depthAfterView;

    private GpuTexture maskTexture;
    private GpuTextureView maskView;

    private int width;
    private int height;
    private boolean sceneCaptured;
    private boolean afterCaptured;

    int width() { return width; }
    int height() { return height; }
    GpuTextureView sceneBefore() { return sceneBeforeView; }
    GpuTextureView sceneAfter() { return sceneAfterView; }
    GpuTextureView depthBefore() { return depthBeforeView; }
    GpuTextureView depthAfter() { return depthAfterView; }
    GpuTextureView mask() { return maskView; }
    boolean isAfterCaptured() { return afterCaptured; }

    boolean captureBefore() {
        if (sceneCaptured) return true;

        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return false;

        ensureAllocated(framebuffer.textureWidth, framebuffer.textureHeight);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(
            framebuffer.getColorAttachment(), sceneBeforeTexture,
            0, 0, 0, 0, 0, width, height
        );
        if (framebuffer.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(
                framebuffer.getDepthAttachment(), depthBeforeTexture,
                0, 0, 0, 0, 0, width, height
            );
        }

        sceneCaptured = true;
        afterCaptured = false;
        return true;
    }

    boolean captureAfter() {
        if (!sceneCaptured) return false;
        if (afterCaptured) return true;

        Framebuffer framebuffer = client.getFramebuffer();
        if (framebuffer == null || framebuffer.getColorAttachment() == null) return false;

        ensureAllocated(framebuffer.textureWidth, framebuffer.textureHeight);
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(
            framebuffer.getColorAttachment(), sceneAfterTexture,
            0, 0, 0, 0, 0, width, height
        );
        if (framebuffer.getDepthAttachment() != null) {
            encoder.copyTextureToTexture(
                framebuffer.getDepthAttachment(), depthAfterTexture,
                0, 0, 0, 0, 0, width, height
            );
        }

        afterCaptured = true;
        return true;
    }

    void endFrame() {
        sceneCaptured = false;
        afterCaptured = false;
    }

    void close() {
        releaseAll();
        width = 0;
        height = 0;
        endFrame();
    }

    private void ensureAllocated(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height && sceneBeforeTexture != null) return;
        releaseAll();

        sceneBeforeTexture = createTexture("hand_shader_scene_before", TextureFormat.RGBA8, newWidth, newHeight);
        sceneBeforeView = RenderSystem.getDevice().createTextureView(sceneBeforeTexture);
        sceneAfterTexture = createTexture("hand_shader_scene_after", TextureFormat.RGBA8, newWidth, newHeight);
        sceneAfterView = RenderSystem.getDevice().createTextureView(sceneAfterTexture);
        depthBeforeTexture = createTexture("hand_shader_depth_before", TextureFormat.DEPTH32, newWidth, newHeight);
        depthBeforeView = RenderSystem.getDevice().createTextureView(depthBeforeTexture);
        depthAfterTexture = createTexture("hand_shader_depth_after", TextureFormat.DEPTH32, newWidth, newHeight);
        depthAfterView = RenderSystem.getDevice().createTextureView(depthAfterTexture);
        maskTexture = createTexture("hand_shader_mask", TextureFormat.RGBA8, newWidth, newHeight);
        maskView = RenderSystem.getDevice().createTextureView(maskTexture);

        width = newWidth;
        height = newHeight;
    }

    private static GpuTexture createTexture(String name, TextureFormat format, int width, int height) {
        return RenderSystem.getDevice().createTexture(
            () -> "realclient:" + name,
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
            format, width, height, 1, 1
        );
    }

    private void releaseAll() {
        sceneBeforeView = close(sceneBeforeView);
        sceneBeforeTexture = close(sceneBeforeTexture);
        sceneAfterView = close(sceneAfterView);
        sceneAfterTexture = close(sceneAfterTexture);
        depthBeforeView = close(depthBeforeView);
        depthBeforeTexture = close(depthBeforeTexture);
        depthAfterView = close(depthAfterView);
        depthAfterTexture = close(depthAfterTexture);
        maskView = close(maskView);
        maskTexture = close(maskTexture);
    }

    private static GpuTexture close(GpuTexture texture) {
        if (texture != null) texture.close();
        return null;
    }

    private static GpuTextureView close(GpuTextureView view) {
        if (view != null) view.close();
        return null;
    }
}
