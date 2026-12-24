package realclient.module.impl.combat.aura.setting;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

public final class KeyBind {
    public static final KeyBind NONE = new KeyBind(InputType.NONE, -1);

    private final InputType type;
    private final int code;

    private KeyBind(InputType type, int code) {
        this.type = type == null ? InputType.NONE : type;
        this.code = code;
    }

    public static KeyBind keyboard(int key) {
        return key < 0 ? NONE : new KeyBind(InputType.KEYBOARD, key);
    }

    public static KeyBind mouse(int button) {
        return button < 0 ? NONE : new KeyBind(InputType.MOUSE, button);
    }

    public static KeyBind of(InputType type, int code) {
        return switch (type == null ? InputType.NONE : type) {
            case KEYBOARD -> keyboard(code);
            case MOUSE -> mouse(code);
            case NONE -> NONE;
        };
    }

    public InputType getType() {
        return type;
    }

    public int getCode() {
        return code;
    }

    public boolean isBound() {
        return type != InputType.NONE && code >= 0;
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
