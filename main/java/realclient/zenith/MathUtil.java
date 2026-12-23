package realclient.zenith;

import java.util.concurrent.ThreadLocalRandom;
import lombok.Generated;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3d;

public final class MathUtil implements MinecraftAccess {
    public static double value = Math.PI * 2;
    private static final int VALUE_65536 = 65536;
    private static final double VALUE = Math.PI * 2;
    private static final double[] VALUES = new double[65536];

    public static double sin(double value2) {
        int value3 = (int)(value2 * 10430.378350470453) & 65535;
        return VALUES[value3];
    }

    public static double cos(double value2) {
        int value3 = (int)(value2 * 10430.378350470453 + 16384.0) & 65535;
        return VALUES[value3];
    }

    public static float computeValue6(float value2, float value3, float value4) {
        float min = Math.min(value4 / value3, 1.0F);
        return value2 * (1.0F + min * min * 0.5F);
    }

    public static float computeValue12(double value2, double value3) {
        return (float)(value2 + (value3 - value2) * Math.random());
    }

    public static double computeValue9(double value2, double x, double x2, double x3, double x4) {
        return Math.pow(1.0 - value2, 3.0) * x
            + 3.0 * value2 * Math.pow(1.0 - value2, 2.0) * x2
            + 3.0 * Math.pow(value2, 2.0) * (1.0 - value2) * x3
            + Math.pow(value2, 3.0) * x4;
    }

    public static int computeValue3(String text, String text2) {
        int length = text.length();
        int length2 = text2.length();
        int[] values = new int[length2 + 1];
        int value2 = 0;

        while (value2 <= length2) {
            values[value2] = value2++;
        }

        for (int i = 1; i <= length; i++) {
            int value3 = values[0];
            values[0] = i;

            for (int i2 = 1; i2 <= length2; i2++) {
                int value4 = values[i2];
                int value5 = text.charAt(i - 1) == text2.charAt(i2 - 1) ? 0 : 1;
                values[i2] = Math.min(Math.min(values[i2] + 1, values[i2 - 1] + 1), value3 + value5);
                value3 = value4;
            }
        }

        return values[length2];
    }

    public static float computeValue5(float value2, float value3) {
        float value4 = (value2 - value3) % 360.0F;
        if (value4 < -180.0F) {
            value4 += 360.0F;
        } else if (value4 > 180.0F) {
            value4 -= 360.0F;
        }

        return value4;
    }

    public static boolean check(double value2, double value3, double x, double y, double width, double height) {
        return value2 >= x && value2 <= x + width && value3 >= y && value3 <= y + height;
    }

    public static boolean isValidValue(double value2, double value3, int value4, int value5, int value6, int value7) {
        return value2 >= value4 && value2 <= value6 && value3 >= value5 && value3 <= value7;
    }

    public static float computeValue7(double red, double red2, double value2) {
        return (float)(red + (red2 - red) * value2);
    }

    public static float computeValue10(float value2, float value3) {
        return Math.max(value2, value3) - Math.min(value2, value3);
    }

    public static double current(double min, double max) {
        if (min == max) {
            return min;
        } else {
            if (min > max) {
                double value2 = min;
                min = max;
                max = value2;
            }

            return ThreadLocalRandom.current().nextDouble() * (max - min) + min;
        }
    }

    public static double round(double value2) {
        return (float)Math.round(value2 * 10.0) / 10.0F;
    }

    public static float round(float x) {
        return Math.round(x * 10.0F) / 10.0F;
    }

    public static double computeValue4(double cooldownProgress, double value2) {
        double value3 = Math.round(cooldownProgress / value2) * value2;
        return Math.round(value3 * 100.0) / 100.0;
    }

    public static Vec3d computeVec(float value2, float value3, double value4) {
        float min = Math.min(value2, value3);
        float x = (float)(Math.cos(min * value / value3) * value4);
        float z = (float)(-Math.sin(min * value / value3) * value4);
        return new Vec3d(x, 0.0, z);
    }

    public static Vector3d createVector3d(Vector3d vec, Vector3d vec2) {
        return new Vector3d(
            getTickProgress(vec.x, vec2.x), getTickProgress(vec.y, vec2.y), getTickProgress(vec.z, vec2.z)
        );
    }

    public static Vec3d createVec3d(Vec3d vec, Vec3d eyePos) {
        return new Vec3d(
            getTickProgress(vec.x, eyePos.x), getTickProgress(vec.y, eyePos.y), getTickProgress(vec.z, eyePos.z)
        );
    }

    public static Vec3d interpolatedPos(Entity player) {
        return player == null
            ? Vec3d.ZERO
            : new Vec3d(
                getTickProgress(player.lastX, player.getX()),
                getTickProgress(player.lastY, player.getY()),
                getTickProgress(player.lastZ, player.getZ())
            );
    }

    public static float getTickProgress2(float start, float end) {
        return MathHelper.lerp(mc.getRenderTickCounter().getTickProgress(false), start, end);
    }

    public static double getTickProgress(double start, double end) {
        return MathHelper.lerp((double)mc.getRenderTickCounter().getTickProgress(false), start, end);
    }

    public static int computeValue(double value2, int start, int end) {
        return (int)MathHelper.lerp(mc.getRenderTickCounter().getFixedDeltaTicks() / value2, (double)start, (double)end);
    }

    public static float getFixedDeltaTicks(double value2, float start, float end) {
        return (float)MathHelper.lerp(mc.getRenderTickCounter().getFixedDeltaTicks() / value2, (double)start, (double)end);
    }

    public static double getFixedDeltaTicks2(double value2, double start, double end) {
        return MathHelper.lerp(mc.getRenderTickCounter().getFixedDeltaTicks() / value2, start, end);
    }

    public static double computeValue8(Vec3d centerPos, Vec3d vec) {
        double dx = centerPos.getX() - vec.getX();
        double dy = centerPos.getY() - vec.getY();
        double dz = centerPos.getZ() - vec.getZ();
        return MathHelper.sqrt((float)(dx * dx + dy * dy + dz * dz));
    }

    public static double computeValue2(double value2) {
        return Math.abs(1.0 + Math.sin(value2)) / 2.0;
    }

    public static float computeValue11(float value2) {
        return (float)Math.sin(value2 * Math.PI / 2.0);
    }

    @Generated
    private MathUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    static {
        for (int i = 0; i < 65536; i++) {
            VALUES[i] = Math.sin(i * (Math.PI * 2) / 65536.0);
        }
    }
}
