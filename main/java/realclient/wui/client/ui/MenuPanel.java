package realclient.wui.client.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.Window;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.render.RenderEvent;
import realclient.wui.api.QClient;
import realclient.wui.api.utils.animation.AnimationUtils;
import realclient.wui.api.utils.animation.Easings;
import realclient.wui.api.utils.client.ClientSoundPlayer;
import realclient.wui.api.utils.render.WContext;
import realclient.wui.api.utils.render.WRender;
import realclient.wui.client.modules.Module;
import realclient.wui.client.ui.clickgui.ClickGuiInputHandler;
import realclient.wui.client.ui.clickgui.ClickGuiRenderer;
import realclient.wui.client.ui.clickgui.ClickGuiSettingRenderer;
import realclient.wui.client.ui.clickgui.ClickGuiState;
import realclient.wui.client.ui.clickgui.ClickGuiThemeSelector;

/**
 * The wonderful ClickGUI. Input comes through the Screen; drawing happens in the client's late render
 * pass (after the vanilla GUI flush), so the panels are on top of the hotbar and chat.
 */
public class MenuPanel extends Screen implements QClient {
    private static final ClickGuiState SHARED_STATE = new ClickGuiState();
    private static boolean hookRegistered;

    private final int categoryCount = Module.ModuleCategory.values().length;
    private final ClickGuiState state = SHARED_STATE;
    private final ClickGuiThemeSelector themeSelector = new ClickGuiThemeSelector();
    private final ClickGuiRenderer renderer = new ClickGuiRenderer(state, new ClickGuiSettingRenderer(), themeSelector);
    private final ClickGuiInputHandler inputHandler = new ClickGuiInputHandler(state, themeSelector);
    private final AnimationUtils openAnimation = new AnimationUtils(0f, 7.5f, Easings.CUBIC_OUT);
    private final WContext context = new WContext(null);
    private final double[] cursorX = new double[1];
    private final double[] cursorY = new double[1];
    private boolean closing;
    private boolean closeSoundPlayed;

    public MenuPanel() {
        super(Text.of("ClickGui"));
        state.refreshModules();
        realclient.utils.render.utils.SoundUtil.playUi("gui_open", 0.6F, 60L);
    }

    /** True while a text box of the menu has the keyboard (walking must not type into it). */
    public static boolean isTyping() {
        return SHARED_STATE.isSearchActive() || SHARED_STATE.getEditingTextSetting() != null;
    }

    public static void registerRenderHook() {
        if (hookRegistered) return;
        hookRegistered = true;
        EventManager.register(new Object() {
            @EventInit
            public void onRender(RenderEvent event) {
                MinecraftClient client = event.client();
                if (client != null && client.currentScreen instanceof MenuPanel panel) {
                    WRender.begin(event.renderer(), null);
                    try {
                        panel.renderPass();
                    } finally {
                        WRender.end();
                    }
                }
            }
        });
    }

    private Window getWindow() {
        return mc == null ? null : mc.getWindow();
    }

    private void syncLayout() {
        Window window = getWindow();
        if (window != null) {
            state.updatePosition(window, categoryCount);
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    private void renderPass() {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        GLFW.glfwGetCursorPos(window.getHandle(), cursorX, cursorY);
        int mouseX = (int) (cursorX[0] * window.getScaledWidth() / Math.max(1, window.getWidth()));
        int mouseY = (int) (cursorY[0] * window.getScaledHeight() / Math.max(1, window.getHeight()));

        realclient.utils.render.utils.ClientSound.tickPreset();
        updateAnimation();
        float progress = getAnimationProgress();
        if (closing && progress <= 0.001f) {
            if (mc != null && mc.currentScreen == this) {
                mc.setScreen(null);
            }
            return;
        }

        state.updatePosition(window, categoryCount);
        state.setRenderOffsetY(getPanelOffsetY(progress));
        renderer.render(context, mouseX, mouseY, window, progress);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closing) return true;
        syncLayout();
        state.setRenderOffsetY(getPanelOffsetY(getAnimationProgress()));
        return inputHandler.mouseClicked(click.x(), click.y(), click.button(), getWindow())
                || super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (closing) return true;
        syncLayout();
        boolean handled = inputHandler.mouseReleased(click.button());
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
        return handled || super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (closing) return true;
        syncLayout();
        state.setRenderOffsetY(getPanelOffsetY(getAnimationProgress()));
        return inputHandler.mouseDragged(click.x(), click.y(), click.button())
                || super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (closing) return true;
        syncLayout();
        state.setRenderOffsetY(getPanelOffsetY(getAnimationProgress()));
        return inputHandler.mouseScrolled(mouseX, mouseY, verticalAmount)
                || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (closing) return true;
        if (inputHandler.keyPressed(input.key(), input.modifiers())) {
            saveConfig();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            startClosing();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (closing) return true;
        boolean handled = inputHandler.charTyped((char) input.codepoint());
        if (handled) saveConfig();
        return handled || super.charTyped(input);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void close() {
        startClosing();
    }

    @Override
    public void removed() {
        if (!closeSoundPlayed) {
            closeSoundPlayed = true;
            realclient.utils.render.utils.SoundUtil.playUi("gui_close", 0.6F, 60L);
        }
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
        super.removed();
    }

    private static void saveConfig() {
        if (realclient.RealClient.get != null && realclient.RealClient.get.configManager != null) {
            realclient.RealClient.get.configManager.autoSave();
        }
    }

    private void startClosing() {
        if (closing) {
            return;
        }
        closing = true;
        openAnimation.setEasing(Easings.CUBIC_IN);
        if (!closeSoundPlayed) {
            closeSoundPlayed = true;
            realclient.utils.render.utils.SoundUtil.playUi("gui_close", 0.6F, 60L);
        }
    }

    private void updateAnimation() {
        if (closing) {
            openAnimation.update(0.0f);
        } else {
            openAnimation.setEasing(Easings.CUBIC_OUT);
            openAnimation.update(1.0f);
        }
    }

    private float getAnimationProgress() {
        return MathHelper.clamp(openAnimation.getValue(), 0.0f, 1.0f);
    }

    private float getPanelOffsetY(float progress) {
        return (1.0f - progress) * 22.0f;
    }
}
