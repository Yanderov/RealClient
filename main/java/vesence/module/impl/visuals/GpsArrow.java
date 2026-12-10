package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.gps.GpsController;

/** Look of the ".gps" arrow. The arrow itself is switched by the command; these settings always apply. */
@IModule(name = "GPS Arrow", description = "Цвет, размер и свечение стрелки .gps (включать не нужно)", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class GpsArrow extends Module {
    private static final BooleanSetting THEME_COLOR = new BooleanSetting("Цвет темы", true);
    private static final HueSetting COLOR = (HueSetting) new HueSetting("Цвет стрелки", 200.0F)
            .hidden(THEME_COLOR::get);
    private static final SliderSetting SIZE = new SliderSetting("Размер стрелки", 1.0, 0.5, 2.5, 0.05);
    private static final SliderSetting GLOW_SIZE = new SliderSetting("Размер свечения", 12.0, 0.0, 40.0, 1.0);
    private static final SliderSetting GLOW_STRENGTH = new SliderSetting("Сила свечения", 0.6, 0.0, 1.0, 0.05);

    public GpsArrow() {
        addSettings(new Setting[]{THEME_COLOR, COLOR, SIZE, GLOW_SIZE, GLOW_STRENGTH});
    }

    @Override
    public void onDisable() {
        // Switching the marker module off removes the arrow instead of leaving it on screen.
        GpsController.stop();
        super.onDisable();
    }

    public static int color() {
        return THEME_COLOR.get() ? Renderer2D.ColorUtil.getClientColor() : (COLOR.getRGB() | 0xFF000000);
    }

    public static float size() {
        return SIZE.get().floatValue();
    }

    public static float glowSize() {
        return GLOW_SIZE.get().floatValue();
    }

    public static float glowStrength() {
        return GLOW_STRENGTH.get().floatValue();
    }
}
