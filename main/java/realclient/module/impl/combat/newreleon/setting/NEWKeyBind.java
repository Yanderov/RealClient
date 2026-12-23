package realclient.module.impl.combat.newreleon.setting;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

public final class NEWKeyBind {
    public static final NEWKeyBind NONE = new NEWKeyBind(NEWInputType.NONE, -1);

    private final NEWInputType type;
    private final int code;

    private NEWKeyBind(NEWInputType type, int code) {
        this.type = type == null ? NEWInputType.NONE : type;
        this.code = code;
    }

    public static NEWKeyBind keyboard(int key) {
        return key < 0 ? NONE : new NEWKeyBind(NEWInputType.KEYBOARD, key);
    }

    public static NEWKeyBind mouse(int button) {
        return button < 0 ? NONE : new NEWKeyBind(NEWInputType.MOUSE, button);
    }

    public static NEWKeyBind of(NEWInputType type, int code) {
        return switch (type == null ? NEWInputType.NONE : type) {
            case KEYBOARD -> keyboard(code);
            case MOUSE -> mouse(code);
            case NONE -> NONE;
        };
    }

    public NEWInputType getType() {
        return type;
    }

    public int getCode() {
        return code;
    }

    public boolean isBound() {
        return type != NEWInputType.NONE && code >= 0;
    }

    public boolean isDown(long windowHandle) {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        if (minecraft != null && minecraft.currentScreen != null) return false;
        return switch (type) {
            case KEYBOARD -> GLFW.glfwGetKey(windowHandle, code) == GLFW.GLFW_PRESS;
            case MOUSE -> GLFW.glfwGetMouseButton(windowHandle, code) == GLFW.GLFW_PRESS;
            case NONE -> false;
        };
    }
}
