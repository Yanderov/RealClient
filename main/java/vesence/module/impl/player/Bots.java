package vesence.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import vesence.bots.BotManager;
import vesence.bots.ui.BotsScreen;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ButtonSetting;
import vesence.module.api.setting.impl.SliderSetting;

/**
 * SantaClient's bots: extra accounts that live inside the running game. Each one can be watched, controlled from
 * the keyboard ("Играть"), sent messages from the menu and set to mine on its own.
 */
@IModule(name = "Bots", description = "Управление ботами", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class Bots extends Module {
    private static Bots instance;

    private final ButtonSetting open = new ButtonSetting("Открыть меню", Bots::openMenu);
    private final BindSettings openKey = new BindSettings("Клавиша меню", 345);
    private final SliderSetting maxBots = new SliderSetting("Макс. ботов", 5.0, 1.0, 15.0, 1.0);
    private final BooleanSetting chat = new BooleanSetting("Чат ботов в чат", false);
    private final BooleanSetting autoMine = new BooleanSetting("AutoMine у ботов", false);
    private final SliderSetting first = (SliderSetting) new SliderSetting("Первая анархия", 1.0, 1.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());
    private final SliderSetting last = (SliderSetting) new SliderSetting("Последняя анархия", 12.0, 1.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());
    private final BooleanSetting loop = new BooleanSetting("По кругу", true);
    private final SliderSetting rotation = (SliderSetting) new SliderSetting("Скорость ротации", 25.0, 5.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());
    private boolean keyWasDown;

    public Bots() {
        instance = this;
        addSettings(new Setting[]{open, openKey, maxBots, chat, autoMine, first, last, loop, rotation});
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BotManager.get().shutdown());
    }

    public static void apply() {
        if (instance == null) return;
        BotManager manager = BotManager.get();
        manager.setMaxBots(instance.maxBots.get().intValue());
        manager.setRelayChat(instance.chat.get());
    }

    public static boolean autoMine() {
        return instance != null && instance.autoMine.get();
    }

    public static int firstAnarchy() {
        return instance == null ? 1 : instance.first.get().intValue();
    }

    public static int lastAnarchy() {
        return instance == null ? 12 : Math.max(firstAnarchy(), instance.last.get().intValue());
    }

    public static boolean loopAnarchies() {
        return instance == null || instance.loop.get();
    }

    public static float rotationSpeed() {
        return instance == null ? 25.0F : instance.rotation.get().floatValue();
    }

    private static void openMenu() {
        apply();
        mc.setScreen(BotsScreen.INSTANCE);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        apply();
        this.keyWasDown = true;
    }

    /** Turning the module on by hand opens the menu; loading a config does not. */
    @Override
    public void toggle() {
        super.toggle();
        if (this.enable && mc.player != null) openMenu();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        apply();
        boolean down = this.openKey.isPressed();
        if (down && !this.keyWasDown && mc.currentScreen == null) openMenu();
        this.keyWasDown = down;
    }
}
