package realclient.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

/** Independent logic port of Delta's Sound Reducer. */
@Environment(EnvType.CLIENT)
@IModule(name = "Sound Reducer", description = "Уменьшает громкость выбранных игровых звуков", category = Category.PLAYER, bind = -1)
public final class DeltaSoundReducer extends Module {
    private static DeltaSoundReducer instance;

    private final ModeSetting mode = new ModeSetting("Способ обработки звуков", "Приглушение",
            "Приглушение", "Отключение");
    private final SliderSetting volume = (SliderSetting) new SliderSetting("Громкость производящего звука", 0.5, 0.0, 1.0, 0.01)
            .hidden(() -> !mode.is("Приглушение"));
    private final MultiBooleanSetting sounds = new MultiBooleanSetting("Выберите звуки",
            new BooleanSetting("Бросание зелий/опыта", true),
            new BooleanSetting("Взрыв Крипера", false),
            new BooleanSetting("Взрыв TNT", false),
            new BooleanSetting("Наковальни", true),
            new BooleanSetting("Выстрел лука", false),
            new BooleanSetting("Крик Гаста", false),
            new BooleanSetting("Шаги скелета", false),
            new BooleanSetting("Звук портала в ад", false),
            new BooleanSetting("Ивента", true),
            new BooleanSetting("Иссушения", true),
            new BooleanSetting("Фантомы", true),
            new BooleanSetting("Трезубца", true),
            new BooleanSetting("Тотема", false),
            new BooleanSetting("Вардена", false),
            new BooleanSetting("Скалк Сенсор", false));

    public DeltaSoundReducer() {
        instance = this;
        addSettings(mode, sounds, volume);
    }

    public static float adjustVolume(String path, float original) {
        DeltaSoundReducer module = instance;
        if (module == null || !module.enable || path == null || !module.matches(path)) return original;
        return module.mode.is("Отключение") ? 0.0F : original * module.volume.get().floatValue();
    }

    private boolean matches(String path) {
        return sounds.get("Бросание зелий/опыта") && (path.contains("splash_potion") || path.contains("experience_orb") || path.contains("lingering_potion"))
                || sounds.get("Взрыв Крипера") && (path.contains("creeper") || path.contains("generic") && path.contains("explode"))
                || sounds.get("Взрыв TNT") && (path.contains("tnt") || path.contains("generic") && path.contains("explode"))
                || sounds.get("Наковальни") && path.contains("anvil")
                || sounds.get("Выстрел лука") && (path.contains("arrow") || path.contains("bow"))
                || sounds.get("Крик Гаста") && path.contains("ghast")
                || sounds.get("Шаги скелета") && path.contains("skeleton") && !path.contains("skeleton_horse")
                || sounds.get("Звук портала в ад") && path.contains("portal")
                || sounds.get("Ивента") && path.contains("entity.ender_dragon.ambient")
                || sounds.get("Иссушения") && path.contains("wither") && !path.contains("wither_skeleton")
                || sounds.get("Фантомы") && path.contains("phantom")
                || sounds.get("Трезубца") && path.contains("trident")
                || sounds.get("Тотема") && path.contains("totem")
                || sounds.get("Вардена") && path.contains("warden")
                || sounds.get("Скалк Сенсор") && path.contains("sculk");
    }
}
