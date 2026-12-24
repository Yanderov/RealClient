package realclient.module.impl.movement;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import realclient.RealClient;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;

/**
 * Yarn port of Dimasik's ElytraMotionReallyWorldState: temporarily forces AirStuck
 * into its ReallyWorld mode while ElytraMotion's freeze is active, restoring the
 * previous mode (and optionally zeroing velocity) when the freeze ends.
 * Source Module.reset()/perform() map to AirStuck's enable/disable lifecycle:
 * reset -> sync() (enable + ReallyWorld), perform -> flush() (disable) via onEnable/onDisable.
 */
public final class ElytraMotionReallyWorldState {
    private static ElytraMotion elytraMotionModule;
    private static AirStuck airStuckModule;
    private static ModeSetting currentModeSetting;
    private static String text;
    private static boolean enabled;
    private static double amount;

    public static void update() {
        if (elytraMotionModule != null) {
            AirStuck otherAirStuckModule = airStuckModule;
            ModeSetting otherModeSetting = currentModeSetting;
            String otherText = text;
            boolean flag = enabled;
            elytraMotionModule = null;
            airStuckModule = null;
            currentModeSetting = null;
            text = null;
            if (otherAirStuckModule != null && otherAirStuckModule.enable) {
                otherAirStuckModule.flush();
            }

            if (otherModeSetting != null) {
                otherModeSetting.set(otherText);
            }
            if (!flag && MinecraftClient.getInstance().player != null) {
                MinecraftClient.getInstance().player.setVelocity(Vec3d.ZERO);
            }
        }
    }

    private ElytraMotionReallyWorldState() {
    }

    public static void applyElytraMotionModule(ElytraMotion otherElytraMotionModule, double value, boolean flag) {
        if (elytraMotionModule == null) {
            AirStuck otherAirStuckModule = RealClient.get == null || RealClient.get.manager == null
                    ? null : RealClient.get.manager.get(AirStuck.class);
            if (otherAirStuckModule != null && !otherAirStuckModule.enable) {
                ModeSetting otherModeSetting = null;

                for (Setting setting : otherAirStuckModule.getSettings()) {
                    if (setting instanceof ModeSetting nextModeSetting && "Режим".equals(nextModeSetting.name)) {
                        otherModeSetting = nextModeSetting;
                    }
                }

                if (otherModeSetting != null) {
                    elytraMotionModule = otherElytraMotionModule;
                    airStuckModule = otherAirStuckModule;
                    currentModeSetting = otherModeSetting;
                    text = otherModeSetting.get();
                    enabled = flag;
                    amount = value;
                    otherModeSetting.set("ReallyWorld");
                    otherAirStuckModule.sync();
                }
            }
        }
    }

    public static void calculate() {
        if (elytraMotionModule != null) {
            LivingEntity entity = realclient.module.impl.combat.aura.AttackAura.getInstance() == null
                    ? null : realclient.module.impl.combat.aura.AttackAura.getInstance().getTarget();
            boolean flag = false;

            for (Setting setting : elytraMotionModule.getSettings()) {
                if (setting instanceof ModeSetting otherModeSetting && "Мод".equals(otherModeSetting.name)) {
                    flag = otherModeSetting.is("ReallyWorld");
                }
            }

            if (!elytraMotionModule.enable
                || !flag
                || airStuckModule == null
                || !airStuckModule.enable
                || MinecraftClient.getInstance().player == null
                || MinecraftClient.getInstance().world == null
                || !MinecraftClient.getInstance().player.isAlive()
                || entity == null
                || !entity.isAlive()
                || MinecraftClient.getInstance().player.getEyePos().distanceTo(entity.getBoundingBox().getCenter()) >= amount
                || realclient.module.impl.combat.ElytraTarget.getInstance().selectLiving(entity)) {
                update();
            }
        }
    }
}
