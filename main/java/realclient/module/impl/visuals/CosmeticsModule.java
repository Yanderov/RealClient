package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import realclient.cosmetics.ui.CosmeticsScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.ButtonSetting;

/**
 * Cosmetics. What to wear is chosen in its own menu (the key below, J by default); the module's switch shows or
 * hides the chosen things.
 */
@IModule(name = "Cosmetics", description = "Косметика: выбирается в отдельном меню (J)", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class CosmeticsModule extends Module {
    private static final int KEY_J = 74;

    private final ButtonSetting open = new ButtonSetting("Открыть меню", () -> {
        try {
            mc.setScreen(new CosmeticsScreen());
        } catch (Throwable ignored) {
        }
    });
    public final BindSettings menuKey = new BindSettings("Клавиша меню", KEY_J);
    private boolean keyWasDown;

    public CosmeticsModule() {
        addSettings(new Setting[]{open, menuKey});
        // the key works whether the module is on or off
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean down = menuKey.isPressed();
            if (down && !keyWasDown && client.currentScreen == null && client.player != null) {
                try {
                    client.setScreen(new CosmeticsScreen());
                } catch (Throwable error) {
                    // A class briefly unavailable mid-recompile must not crash the tick thread.
                    System.err.println("[Cosmetics] failed to open menu: " + error);
                }
            }
            keyWasDown = down;
        });
    }

    /** Turns the module on when something is put on. */
    public void show() {
        if (!this.enable) toggle();
    }
}
