package realclient.module.impl.visuals;

import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.ThemeSetting;
import realclient.module.Theme;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;

@IModule(name = "Theme", description = "Управление темой оформления", category = Category.VISUALS, bind = 0)
public class ThemeModule extends Module {

    public final ThemeSetting theme = new ThemeSetting("Тема клиента", Theme.Lavender);

    public ThemeModule() {
        this.addSettings(theme);
        this.hiddenFromGui = true;

        setState(true);
    }

    @Override
    public void onEnable() {
        super.onEnable();
    }

    @Override
    public void onDisable() {

        super.onDisable();
        this.enable = true;
        super.onEnable();
    }

    public static Theme getCurrentTheme() {
        try {
            ThemeModule tm = (ThemeModule) RealClient.get.manager.get(ThemeModule.class);
            if (tm != null && tm.theme != null) {
                return tm.theme.get();
            }
        } catch (Exception ignored) {}
        return Theme.Lavender;
    }

    public static Theme getPreviousTheme() {
        try {
            ThemeModule tm = (ThemeModule) RealClient.get.manager.get(ThemeModule.class);
            if (tm != null && tm.theme != null) {
                return tm.theme.getPrevious();
            }
        } catch (Exception ignored) {}
        return Theme.Lavender;
    }

    public static float getThemeTransition() {
        try {
            ThemeModule tm = (ThemeModule) RealClient.get.manager.get(ThemeModule.class);
            if (tm != null && tm.theme != null) {
                return tm.theme.getTransition();
            }
        } catch (Exception ignored) {}
        return 1.0f;
    }

    @EventInit
    public void onRender(EventScreen event) {
        theme.transitionAnim.update();
        theme.transitionAnim.run(1.0, 0.4, Easings.CUBIC_OUT);

        for (Theme t : theme.themes) {
            Animation2 anim = theme.themeAnimations.get(t);
            if (anim != null) {
                anim.update();
                anim.run(t == theme.get() ? 1.0 : 0.0, 0.5, Easings.BACK_OUT, true);
            }
        }
    }
}
