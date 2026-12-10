package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;

/**
 * One switch for the client-styled vanilla UI: chat, tab, inventories/containers, buttons and hotbar.
 * Every element and its animation can be turned on or off separately.
 */
@IModule(name = "Beautify", description = "Стиль клиента для чата, таба, инвентаря и хотбара", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class Beautify extends Module {
    private static Beautify instance;

    /** True while a styled container screen draws its background: vanilla container textures are skipped. */
    public static boolean suppressContainerTextures;

    private static final BooleanSetting CHAT = new BooleanSetting("Чат", true);
    private static final BooleanSetting TAB = new BooleanSetting("Таб", true);
    private static final BooleanSetting INVENTORY = new BooleanSetting("Инвентарь и контейнеры", true);
    private static final BooleanSetting BUTTONS = new BooleanSetting("Кнопки", true);
    private static final BooleanSetting HOTBAR = new BooleanSetting("Хотбар", true);
    public static final MultiBooleanSetting elements = new MultiBooleanSetting("Элементы",
            CHAT, TAB, INVENTORY, BUTTONS, HOTBAR);

    private static final BooleanSetting ANIM_CHAT = new BooleanSetting("Чат", true);
    private static final BooleanSetting ANIM_TAB = new BooleanSetting("Таб", true);
    private static final BooleanSetting ANIM_INVENTORY = new BooleanSetting("Инвентарь", true);
    public static final MultiBooleanSetting animations = new MultiBooleanSetting("Анимации",
            ANIM_CHAT, ANIM_TAB, ANIM_INVENTORY);

    private static final BooleanSetting CUSTOM_FONT = new BooleanSetting("Кастомный шрифт", true)
            .description("Выключено - клиент использует стандартный шрифт Minecraft");
    private static final BooleanSetting CHAT_TYPING_SOUND = new BooleanSetting("Звук ввода в чате", true);
    private static final vesence.module.api.setting.impl.BindSettings HISTORY_KEY =
            new vesence.module.api.setting.impl.BindSettings("Окно истории чата", -1);
    private boolean historyKeyDown;

    public Beautify() {
        instance = this;
        this.defaultEnabled = true;
        addSettings(new Setting[]{elements, animations, CUSTOM_FONT,
                CustomChat.opacity, CustomChat.inputField, CHAT_TYPING_SOUND, HISTORY_KEY,
                CustomTab.showPing, CustomTab.showHeads});
    }

    private static boolean on() {
        Beautify module = instance;
        return module != null && module.enable;
    }

    public static boolean chat() { return on() && CHAT.get(); }
    public static boolean tab() { return on() && TAB.get(); }
    public static boolean inventory() { return on() && INVENTORY.get(); }
    public static boolean buttons() { return on() && BUTTONS.get(); }
    public static boolean hotbar() { return on() && HOTBAR.get(); }

    public static boolean chatTypingSound() { return on() && CHAT_TYPING_SOUND.get(); }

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
        if (vesence.Vesence.get == null || vesence.Vesence.get.manager == null) return;
        vesence.module.api.Module chat = vesence.Vesence.get.manager.get(CustomChat.class);
        vesence.module.api.Module tab = vesence.Vesence.get.manager.get(CustomTab.class);
        if (chat != null && !chat.enable) chat.setState(true);
        if (tab != null && !tab.enable) tab.setState(true);
    }

    /** Runs every client tick (registered in Vesence), so the font switch also works while Beautify is off. */
    public static void tickFont() {
        if (mc.getResourcePackManager() != null) {
            vesence.utils.font.GameFontScale.applyPackEnabled(CUSTOM_FONT.get());
            vesence.utils.resource.PackPriority.tick();
        }
    }

    @vesence.event.EventInit
    public void onUpdate(vesence.event.impl.EventUpdate event) {
        enableHelpers();
        boolean down = mc.currentScreen == null && HISTORY_KEY.isPressed();
        if (down && !historyKeyDown) mc.setScreen(new vesence.ui.ChatHistoryScreen());
        historyKeyDown = down;
    }

    public static boolean animateChat() { return ANIM_CHAT.get(); }
    public static boolean animateTab() { return ANIM_TAB.get(); }
    public static boolean animateInventory() { return ANIM_INVENTORY.get(); }
}
