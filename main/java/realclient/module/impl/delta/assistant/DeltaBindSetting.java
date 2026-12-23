package realclient.module.impl.delta.assistant;

import org.lwjgl.glfw.GLFW;
import realclient.module.api.setting.impl.BindSettings;

/** Delta BindSetting semantics and mouse-code convention. */
public final class DeltaBindSetting extends BindSettings {
    private Runnable pressAction;
    private Runnable releaseAction;
    private final int type;

    public DeltaBindSetting(String name, int defaultValue) {
        this(name, defaultValue, 1);
    }

    public DeltaBindSetting(String name, int defaultValue, int type) {
        super(name, defaultValue);
        this.type = type;
    }

    public DeltaBindSetting onPress(Runnable action) {
        this.pressAction = action;
        return this;
    }

    public DeltaBindSetting onRelease(Runnable action) {
        this.releaseAction = action;
        return this;
    }

    public void handle(int inputKey, int action) {
        if (key == -1 || key != inputKey || hidden.get()) return;
        if (action == GLFW.GLFW_PRESS && pressAction != null) {
            pressAction.run();
        } else if (action == GLFW.GLFW_RELEASE && type == 0 && releaseAction != null) {
            releaseAction.run();
        }
    }

    @Override
    public String label() {
        return label(key, super.label());
    }

    public static String label(int key, String keyboardLabel) {
        if (key == -1) return "None";
        int button = mouseButton(key);
        if (button < 0) return keyboardLabel;
        return switch (button) {
            case 0 -> "LMB";
            case 1 -> "RMB";
            case 2 -> "MMB";
            default -> "M" + (button + 1);
        };
    }

    @Override
    public boolean isPressed() {
        if (key == -1) return false;
        int button = mouseButton(key);
        if (button >= 0) {
            return GLFW.glfwGetMouseButton(
                    net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle(), button)
                    == GLFW.GLFW_PRESS;
        }
        return super.isPressed();
    }

    public static int mouseCode(int button) {
        return button < 0 || button > 7 ? button : -100 + button;
    }

    public static int mouseButton(int code) {
        int button = code + 100;
        return button >= 0 && button <= 7 ? button : -1;
    }

    /** One-time conversion from RealClient's old -100-button representation. */
    public static int migrateRealClientMouseCode(int code) {
        if (code > -100 || code < -107) return code;
        return mouseCode(-code - 100);
    }
}
