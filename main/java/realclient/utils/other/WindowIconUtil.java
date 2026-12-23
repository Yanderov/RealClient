package realclient.utils.other;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

public final class WindowIconUtil {

    private static final int[] ICON_SIZES = {32, 256};

    private WindowIconUtil() {
    }

    public static void setWindowIcon(Window window, InputStream input) throws IOException {
        if (input == null) {
            throw new IOException("Missing /vecence_3.png window icon resource");
        }

        NativeImage[] images = new NativeImage[ICON_SIZES.length];
        ByteBuffer[] pixels = new ByteBuffer[ICON_SIZES.length];
        try (NativeImage source = NativeImage.read(input);
             MemoryStack stack = MemoryStack.stackPush()) {
            GLFWImage.Buffer icons = GLFWImage.malloc(ICON_SIZES.length, stack);
            for (int i = 0; i < ICON_SIZES.length; i++) {
                int size = ICON_SIZES[i];
                NativeImage image = new NativeImage(size, size, false);
                source.resizeSubRectTo(0, 0, source.getWidth(), source.getHeight(), image);
                images[i] = image;

                ByteBuffer data = MemoryUtil.memAlloc(size * size * 4);
                data.asIntBuffer().put(image.copyPixelsAbgr());
                pixels[i] = data;

                icons.position(i);
                icons.width(size);
                icons.height(size);
                icons.pixels(data);
            }

            icons.position(0);
            if (GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WAYLAND) {
                GLFW.glfwSetWindowIcon(window.getHandle(), icons);
            }
        } finally {
            for (NativeImage image : images) {
                if (image != null) image.close();
            }
            for (ByteBuffer data : pixels) {
                if (data != null) MemoryUtil.memFree(data);
            }
        }
    }
}
