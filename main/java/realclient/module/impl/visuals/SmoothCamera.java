package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.silentrot.render.SpawnCameraAnimation;

/** Smooth Camera — порт SmoothCameraModule из Silent: плавная камера и быстрые плавные переходы при телепортации. */
@IModule(name = "Smooth Camera", description = "Плавная камера и быстрые плавные переходы при телепортации в любом виде", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class SmoothCamera extends Module {

    private static SmoothCamera instance;

    private Entity teleportPlayer;
    private final SpawnCameraAnimation teleport = new SpawnCameraAnimation();
    private Object teleportLevel;

    public final SliderSetting smooth = new SliderSetting("Smoothness", 0.08, 0.01, 0.3, 0.01);

    public SmoothCamera() {
        instance = this;
        this.addSettings(new Setting[]{this.smooth});
    }

    /** Включённый модуль или null (Silent SmoothCameraModule.getEnabled). */
    public static SmoothCamera getEnabled() {
        return instance != null && instance.enable ? instance : null;
    }

    public float smoothingFactor() {
        return this.smooth.get().floatValue();
    }

    @Override
    public void onDisable() {
        this.teleport.reset();
        this.teleportPlayer = null;
        this.teleportLevel = null;
        super.onDisable();
    }

    public Vec3d teleportPosition(Entity entity, Vec3d vector) {
        if (entity == this.teleportPlayer && mc.world == this.teleportLevel && entity.isAlive()) {
            Vec3d sampled = this.teleport.sample(vector, System.nanoTime());
            if (sampled == null) {
                this.teleportPlayer = null;
                this.teleportLevel = null;
            }
            return sampled;
        } else {
            this.teleport.reset();
            this.teleportPlayer = null;
            this.teleportLevel = null;
            return null;
        }
    }

    public void onTeleport(Entity player, Vec3d vector) {
        this.teleportPlayer = player;
        this.teleportLevel = mc.world;
        this.teleport.start(vector, System.nanoTime());
    }
}
