package realclient.module.impl.extra;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

/** Independent logic port of donor's Sound Reducer. */
@Environment(EnvType.CLIENT)
@IModule(name = "Sound Reducer", description = "Lowers volume of selected game sounds", category = Category.PLAYER, bind = -1)
public final class SoundReducer extends Module {
    private static SoundReducer instance;

    private final ModeSetting mode = new ModeSetting("Sound Processing Mode", "Mute",
            "Mute", "Off");
    private final SliderSetting volume = (SliderSetting) new SliderSetting("Source Sound Volume", 0.5, 0.0, 1.0, 0.01)
            .hidden(() -> !mode.is("Mute"));
    private final MultiBooleanSetting sounds = new MultiBooleanSetting("Select Sounds",
            new BooleanSetting("Potion/XP Throwing", true),
            new BooleanSetting("Creeper Explosion", false),
            new BooleanSetting("TNT Explosion", false),
            new BooleanSetting("Anvils", true),
            new BooleanSetting("Bow Shot", false),
            new BooleanSetting("Ghast Cry", false),
            new BooleanSetting("Skeleton Steps", false),
            new BooleanSetting("Nether Portal Sound", false),
            new BooleanSetting("Event", true),
            new BooleanSetting("Wither", true),
            new BooleanSetting("Phantoms", true),
            new BooleanSetting("Trident", true),
            new BooleanSetting("Totem", false),
            new BooleanSetting("Warden", false),
            new BooleanSetting("Sculk Sensor", false));

    public SoundReducer() {
        instance = this;
        addSettings(mode, sounds, volume);
    }

    public static float adjustVolume(String path, float original) {
        SoundReducer module = instance;
        if (module == null || !module.enable || path == null || !module.matches(path)) return original;
        return module.mode.is("Off") ? 0.0F : original * module.volume.get().floatValue();
    }

    private boolean matches(String path) {
        return sounds.get("Potion/XP Throwing") && (path.contains("splash_potion") || path.contains("experience_orb") || path.contains("lingering_potion"))
                || sounds.get("Creeper Explosion") && (path.contains("creeper") || path.contains("generic") && path.contains("explode"))
                || sounds.get("TNT Explosion") && (path.contains("tnt") || path.contains("generic") && path.contains("explode"))
                || sounds.get("Anvils") && path.contains("anvil")
                || sounds.get("Bow Shot") && (path.contains("arrow") || path.contains("bow"))
                || sounds.get("Ghast Cry") && path.contains("ghast")
                || sounds.get("Skeleton Steps") && path.contains("skeleton") && !path.contains("skeleton_horse")
                || sounds.get("Nether Portal Sound") && path.contains("portal")
                || sounds.get("Event") && path.contains("entity.ender_dragon.ambient")
                || sounds.get("Wither") && path.contains("wither") && !path.contains("wither_skeleton")
                || sounds.get("Phantoms") && path.contains("phantom")
                || sounds.get("Trident") && path.contains("trident")
                || sounds.get("Totem") && path.contains("totem")
                || sounds.get("Warden") && path.contains("warden")
                || sounds.get("Sculk Sensor") && path.contains("sculk");
    }
}
