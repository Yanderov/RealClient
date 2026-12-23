package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

@IModule(name = "Aspect Ration", description = "Меняет соотношение сторон экрана", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class AspectRatio extends Module {

    public static ModeSetting aspect = new ModeSetting(
            "Соотношение",
            "16:9",
            "16:9", "4:3", "1:1", "16:10", "21:9", "32:9", "5:4", "2:1", "Кастомное"
    );
    public static SliderSetting customAspect = (SliderSetting) new SliderSetting(
            "Сила растяжения", 1.5, 1.0, 3.0, 0.05, false)
            .hidden(() -> !aspect.is("Кастомное"));

    private static AspectRatio instance;

    /** Current horizontal stretch and its rate of change (critically damped spring: no overshoot, no jumps). */
    private float animatedScale = 1.0f;
    private float scaleVelocity = 0.0f;
    private long lastUpdateNanos = 0L;
    /** Spring stiffness: ~0.35 s to settle. */
    private static final float OMEGA = 12.0f;

    public AspectRatio() {
        this.addSettings(new Setting[]{aspect, customAspect});
        instance = this;
    }

    public static boolean isEnabled() {
        return instance != null && instance.enable;
    }

    /** True while the projection must be touched: enabled, or still easing back to 1.0 after being disabled. */
    public static boolean isActive() {
        AspectRatio self = instance;
        return self != null && (self.enable
                || Math.abs(self.animatedScale - 1.0f) > 1.0E-4f || Math.abs(self.scaleVelocity) > 1.0E-4f);
    }

    public static AspectRatio getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        // start from wherever the image currently is (1.0, or mid-way if it was just disabled) and stretch smoothly
        this.lastUpdateNanos = 0L;
    }

    @Override
    public void onDisable() {
        super.onDisable();
        // keep animating back to the normal aspect instead of snapping (see isActive())
        this.lastUpdateNanos = 0L;
    }

    private float computeTargetScale(int fbWidth, int fbHeight) {
        if (fbWidth <= 0 || fbHeight <= 0) return 1.0f;

        float targetAspect = resolveTargetAspect();
        if (targetAspect <= 1.0E-4F) return 1.0f;

        float currentAspect = (float) fbWidth / (float) fbHeight;
        if (Math.abs(currentAspect - targetAspect) < 1.0E-3F) return 1.0f;
        return currentAspect / targetAspect;
    }

    public float computeAnimatedScale(int fbWidth, int fbHeight) {
        float target = this.enable ? computeTargetScale(fbWidth, fbHeight) : 1.0f;

        long now = System.nanoTime();
        if (this.lastUpdateNanos == 0L) {
            // first frame after (re)enabling/disabling: no time step yet, keep the current stretch
            this.lastUpdateNanos = now;
            return this.animatedScale;
        }
        float dt = Math.min(0.1f, (now - this.lastUpdateNanos) / 1.0E9f);
        this.lastUpdateNanos = now;
        stepSpring(target, dt);
        return this.animatedScale;
    }

    /**
     * Critically damped spring toward {@code target}. Unlike a per-frame lerp it is frame-rate independent,
     * starts and stops without a jolt and stays stable when the value is changed again mid-animation
     * (the velocity carries over instead of restarting).
     */
    void stepSpring(float target, float dt) {
        if (dt <= 0.0f) return;
        int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            float accel = OMEGA * OMEGA * (target - this.animatedScale) - 2.0f * OMEGA * this.scaleVelocity;
            this.scaleVelocity += accel * h;
            this.animatedScale += this.scaleVelocity * h;
        }
        if (Math.abs(target - this.animatedScale) < 1.0E-4f && Math.abs(this.scaleVelocity) < 1.0E-3f) {
            this.animatedScale = target;
            this.scaleVelocity = 0.0f;
        }
    }

    float animatedScale() {
        return this.animatedScale;
    }

    private float resolveTargetAspect() {
        if (aspect.is("16:9"))  return 16.0f / 9.0f;
        if (aspect.is("4:3"))   return 4.0f  / 3.0f;
        if (aspect.is("1:1"))   return 1.0f;
        if (aspect.is("16:10")) return 16.0f / 10.0f;
        if (aspect.is("21:9"))  return 21.0f / 9.0f;
        if (aspect.is("32:9"))  return 32.0f / 9.0f;
        if (aspect.is("5:4"))   return 5.0f  / 4.0f;
        if (aspect.is("2:1"))   return 2.0f;

        return (float) customAspect.current;
    }
}
