package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

/**
 * One switch for the client-styled vanilla UI: chat, tab, inventories/containers, buttons and hotbar.
 * Every element and its animation can be turned on or off separately.
 */
@IModule(name = "Beautify", description = "Client style for chat, tab, inventory and hotbar", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Beautify extends Module {
    private static Beautify instance;

    /** True while a styled container screen draws its background: vanilla container textures are skipped. */
    public static boolean suppressContainerTextures;

    private static final BooleanSetting CHAT = new BooleanSetting("Chat", true);
    private static final BooleanSetting TAB = new BooleanSetting("Tab", true);
    private static final BooleanSetting INVENTORY = new BooleanSetting("Inventory And Containers", true);
    private static final BooleanSetting BUTTONS = new BooleanSetting("Buttons", true);
    private static final BooleanSetting HOTBAR = new BooleanSetting("Hotbar", true);
    public static final MultiBooleanSetting elements = new MultiBooleanSetting("Elements",
            CHAT, TAB, INVENTORY, BUTTONS, HOTBAR);

    private static final BooleanSetting ANIM_CHAT = new BooleanSetting("Chat", true);
    private static final BooleanSetting ANIM_TAB = new BooleanSetting("Tab", true);
    private static final BooleanSetting ANIM_INVENTORY = new BooleanSetting("Inventory", true);
    public static final MultiBooleanSetting animations = new MultiBooleanSetting("Animations",
            ANIM_CHAT, ANIM_TAB, ANIM_INVENTORY);

    /** Panel surface for Beautify-drawn screens: classic blur or glass. */
    public static final ModeSetting shader = new ModeSetting("Shader", "Blur", "Blur", "Glass");

    private static final BooleanSetting CUSTOM_FONT = new BooleanSetting("Custom Font", true)
            .description("Выключено - клиент использует стандартный шрифт Minecraft");
    private static final BooleanSetting CHAT_TYPING_SOUND = new BooleanSetting("Chat Input Sound", true);
    private static final realclient.module.api.setting.impl.BindSettings HISTORY_KEY =
            new realclient.module.api.setting.impl.BindSettings("Окно истории чата", -1);
    private boolean historyKeyDown;

    // Transferred from the removed Better Minecraft module: smooth scroll, chat letter
    // animation and the hotbar value display type. Replace Bar / Replace Buttons are
    // the HOTBAR / BUTTONS elements above (single source of truth, no duplicates).
    private static final BooleanSetting ANIMATIONS_ENABLED = new BooleanSetting("Animations", false);
    private static final BooleanSetting CINEMATIC_CAMERA_ENABLED = new BooleanSetting("Cinematic Camera", false);
    private static final BooleanSetting CAMERA_CLIP_ENABLED = new BooleanSetting("Camera Clip", false);
    private Animations animationsModule;
    private InterpolateF5 cinematicCameraModule;
    private CameraClip cameraClipModule;

    public Beautify() {
        instance = this;
        this.defaultEnabled = true;
        addSettings(new Setting[]{elements, animations, shader, CUSTOM_FONT,
                CustomChat.opacity, CustomChat.inputField, CHAT_TYPING_SOUND, HISTORY_KEY,
                CustomTab.showPing, CustomTab.showHeads,
                realclient.module.impl.misc.BetterMinecraft.smoothScroll,
                realclient.module.impl.misc.BetterMinecraft.chatLetterAnimation,
                realclient.module.impl.misc.BetterMinecraft.animationSpeed,
                realclient.module.impl.misc.BetterMinecraft.valuesDisplayType});
    }

    private static boolean on() {
        Beautify module = instance;
        return module != null && module.enable;
    }

    /** Whether Beautify itself is switched on (used by the transferred engine gates). */
    public static boolean isOn() {
        return on();
    }

    /** Glass panel surface chosen in Beautify settings. Glass is HUD-only now; Beautify surfaces always use blur. */
    public static boolean isGlass() {
        return false;
    }

    /** Standalone menus (Bots, Marks, panels) opened from the GUI: glass when Beautify says Glass or the ClickGUI shader is Glass. */
    public static boolean menuGlass() {
        return isGlass() || realclient.module.impl.misc.ClickGui.isGlassStyle();
    }

    /** Attaches the three moved helper modules (Camera Clip, Cinematic Camera, Animations). */
    public void attachMovedModules(Animations animations, InterpolateF5 cinematicCamera, CameraClip cameraClip) {
        this.animationsModule = animations;
        this.cinematicCameraModule = cinematicCamera;
        this.cameraClipModule = cameraClip;
        addMovedModuleSettings(ANIMATIONS_ENABLED, animations);
        addMovedModuleSettings(CINEMATIC_CAMERA_ENABLED, cinematicCamera);
        addMovedModuleSettings(CAMERA_CLIP_ENABLED, cameraClip);
    }

    private void addMovedModuleSettings(BooleanSetting enabled, Module component) {
        if (component == null) return;
        this.addSetting(enabled);
        for (Setting<?> setting : component.getSettings()) {
            java.util.function.Supplier<Boolean> originalHidden = setting.hidden;
            setting.hidden = () -> !enabled.get() || Boolean.TRUE.equals(originalHidden.get());
            this.addSetting(setting);
        }
    }

    public void synchronizeMovedModules() {
        synchronizeMovedModule(ANIMATIONS_ENABLED, this.animationsModule);
        synchronizeMovedModule(CINEMATIC_CAMERA_ENABLED, this.cinematicCameraModule);
        synchronizeMovedModule(CAMERA_CLIP_ENABLED, this.cameraClipModule);
    }

    private void synchronizeMovedModule(BooleanSetting enabled, Module component) {
        if (component == null) return;
        boolean targetState = this.enable && enabled.get();
        if (component.enable != targetState) {
            component.setState(targetState);
        }
    }

    private void disableMovedModules() {
        disableMovedModule(this.animationsModule);
        disableMovedModule(this.cinematicCameraModule);
        disableMovedModule(this.cameraClipModule);
    }

    private void disableMovedModule(Module component) {
        if (component != null && component.enable) {
            component.setState(false);
        }
    }

    public static boolean chat() { return on() && CHAT.get(); }
    public static boolean tab() { return on() && TAB.get(); }
    public static boolean inventory() { return on() && INVENTORY.get(); }
    public static boolean buttons() { return on() && BUTTONS.get(); }
    public static boolean hotbar() { return on() && HOTBAR.get(); }

    public static boolean chatTypingSound() { return on() && CHAT_TYPING_SOUND.get(); }

    @Override
    public void onDisable() {
        disableMovedModules();
        super.onDisable();
    }

    @Override
    public void onEnable() {
        super.onEnable();
        enableHelpers();
    }

    /**
     * Chat and tab are drawn by two hidden helper modules. They could end up switched off in the saved config
     * (they are not in the GUI, so nothing switched them back on) and then Beautify did nothing for chat and tab.
     */
    private void enableHelpers() {
        if (realclient.RealClient.get == null || realclient.RealClient.get.manager == null) return;
        realclient.module.api.Module chat = realclient.RealClient.get.manager.get(CustomChat.class);
        realclient.module.api.Module tab = realclient.RealClient.get.manager.get(CustomTab.class);
        if (chat != null && !chat.enable) chat.setState(true);
        if (tab != null && !tab.enable) tab.setState(true);
    }

    /** Runs every client tick (registered in RealClient), so the font switch also works while Beautify is off. */
    public static void tickFont() {
        if (mc == null) {
            mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc == null) return;
        }
        if (mc.getResourcePackManager() != null) {
            realclient.utils.font.GameFontScale.applyPackEnabled(CUSTOM_FONT.get());
            realclient.utils.resource.PackPriority.tick();
        }
    }

    @realclient.event.EventInit
    public void onUpdate(realclient.event.impl.EventUpdate event) {
        enableHelpers();
        synchronizeMovedModules();
        boolean down = mc.currentScreen == null && HISTORY_KEY.isPressed();
        if (down && !historyKeyDown) mc.setScreen(new realclient.ui.ChatHistoryScreen());
        historyKeyDown = down;
    }

    public static boolean animateChat() { return ANIM_CHAT.get(); }
    public static boolean animateTab() { return ANIM_TAB.get(); }
    public static boolean animateInventory() { return ANIM_INVENTORY.get(); }
}
