package realclient.zenith;

import lombok.Generated;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class RotationUtil implements MinecraftAccess {
    public static RotationAngle createRotationAngle() {
        return new RotationAngle(mc.player.getYaw(), mc.player.getPitch());
    }

    public static RotationAngle hypot(Vec3d vec) {
        return new RotationAngle(
            (float)MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(vec.z, vec.x)) - 90.0),
            (float)MathHelper.wrapDegrees(Math.toDegrees(-Math.atan2(vec.y, Math.hypot(vec.x, vec.z))))
        );
    }

    public static RotationAngle getEyePos(Vec3d pos) {
        return hypot(pos.subtract(mc.player.getEyePos()));
    }

    @Generated
    private RotationUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }
}
