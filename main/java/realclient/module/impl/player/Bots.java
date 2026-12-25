package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import realclient.bots.BotManager;
import realclient.bots.ui.BotsScreen;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * SantaClient's bots: extra accounts that live inside the running game. Each one can be watched, controlled from
 * the keyboard ("Играть"), sent messages from the menu and set to mine on its own.
 */
@IModule(name = "Bots", description = "Bot Control", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class Bots extends Module {
    private static Bots instance;

    private final ButtonSetting open = new ButtonSetting("Open Menu", Bots::openMenu);
    private final SliderSetting maxBots = new SliderSetting("Max Bots", 5.0, 1.0, 15.0, 1.0);
    private final BooleanSetting chat = new BooleanSetting("Bot Chat To Chat", false);
    private final BooleanSetting autoMine = new BooleanSetting("Bot AutoMine", false);
    private final SliderSetting first = (SliderSetting) new SliderSetting("First Anarchy", 1.0, 1.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());
    private final SliderSetting last = (SliderSetting) new SliderSetting("Last Anarchy", 12.0, 1.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());
    private final BooleanSetting loop = new BooleanSetting("Loop", true);
    private final SliderSetting rotation = (SliderSetting) new SliderSetting("Rotation Speed", 25.0, 5.0, 60.0, 1.0)
            .hidden(() -> !autoMine.get());

    public Bots() {
        instance = this;
        addSettings(new Setting[]{open, maxBots, chat, autoMine, first, last, loop, rotation});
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
    }
}
