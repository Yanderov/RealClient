package realclient.utils.silentrot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import realclient.module.api.Module;
import realclient.zenith.RotationAngle;
import realclient.zenith.ZRotation;

/**
 * Замена RotationManager из Silent поверх ротационного конвейера клиента (NEWAngleConnection через ZRotation):
 * портированные модули вызывают те же setRotation/apply/isActive/getServer*, а запрос уходит в общий конвейер.
 */
public final class SilentRotation {
    /** Модуль, от имени которого идут запросы (владелец ротации). */
    private static Module provider;

    private SilentRotation() {
    }

    public static void use(Module module) {
        provider = module;
    }

    public static boolean isActive() {
        return ZRotation.currentOrNull() != null;
    }

    public static float getServerYaw() {
        return ZRotation.lastServer().getYaw();
    }

    public static float getServerPitch() {
        return ZRotation.lastServer().getPitch();
    }

    public static float getFreeYaw() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? 0.0F : mc.player.getYaw();
    }

    public static float getFreePitch() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? 0.0F : mc.player.getPitch();
    }

    public static void setRotation(float yaw, float pitch) {
        if (provider == null) {
            return;
        }
        ZRotation.request(new RotationAngle(yaw, MathHelper.clamp(pitch, -90.0F, 90.0F)), 20, 1, provider);
    }

    /** Повернуть относительно текущей серверной ротации (RotationManager.apply). */
    public static void apply(float deltaYaw, float deltaPitch) {
        setRotation(getServerYaw() + deltaYaw, getServerPitch() + deltaPitch);
    }

    /** Ротации запрашиваются на один тик, отдельно сбрасывать нечего. */
    public static void clear() {
    }
}
