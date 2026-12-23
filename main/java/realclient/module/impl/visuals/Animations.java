package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.render.math.animation.AnimationUtils;
import realclient.utils.render.math.animation.anim.util.Easing;
import realclient.utils.render.math.animation.anim.util.Easings;

@IModule(name = "Animations", description = "Анимирует выбранные действия", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Animations extends Module {

    public static MultiBooleanSetting mode = new MultiBooleanSetting(
            "Что анимировать",
            new BooleanSetting("Список игроков", true),
            new BooleanSetting("Инвентарь", true),
            new BooleanSetting("Приближение камеры", false),
            new BooleanSetting("Изменение перспективы", true)
    );

    public static SliderSetting speed = new SliderSetting("Скорость", 12.0, 4.0, 24.0, 1.0, false);

    private static final Easing FIXED_EASE = Easings.CUBIC_OUT;

    private final AnimationUtils playerListAnim = new AnimationUtils(0F, 12.0F, FIXED_EASE);

    private final AnimationUtils inventoryOpenAnim = new AnimationUtils(0.5F, 12.0F, FIXED_EASE);

    private static Animations instance;

    public Animations() {
        this.addSettings(new Setting[]{mode, speed});
        instance = this;
    }

    public static Animations getInstance() {
        return instance;
    }

    public boolean isPlayerListEnabled() {
        return this.enable && mode.get("Список игроков");
    }

    public boolean isInventoryEnabled() {
        return this.enable && mode.get("Инвентарь");
    }

    public boolean isCameraZoomEnabled() {
        return this.enable && mode.get("Приближение камеры");
    }

    public boolean isPerspectiveEnabled() {
        return this.enable && mode.get("Изменение перспективы");
    }

    public Easing currentEase() {
        return FIXED_EASE;
    }

    public float currentSpeed() {
        return (float) speed.current;
    }

    public AnimationUtils playerListAnim() {
        this.playerListAnim.setSpeed((float) speed.current);
        this.playerListAnim.setEasing(FIXED_EASE);
        return this.playerListAnim;
    }

    public AnimationUtils inventoryOpenAnim() {
        this.inventoryOpenAnim.setSpeed((float) speed.current);
        this.inventoryOpenAnim.setEasing(FIXED_EASE);
        return this.inventoryOpenAnim;
    }
}
