package realclient.module.impl.combat.newreleon.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;

public final class NEWMathAngle {
    private NEWMathAngle() {
    }

    public static NEWAngle fromVec2f(Vec2f vector) {
        return new NEWAngle(vector.y, vector.x);
    }

    public static NEWAngle fromVec3d(Vec3d vector) {
        return new NEWAngle(
                (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(vector.z, vector.x)) - 90.0),
                (float) MathHelper.wrapDegrees(Math.toDegrees(-Math.atan2(vector.y, Math.hypot(vector.x, vector.z))))
        );
    }

    public static NEWAngle fromTo(Vec3d from, Vec3d to) {
        return fromVec3d(to.subtract(from));
    }

    public static NEWAngle calculateDelta(NEWAngle start, NEWAngle end) {
        return new NEWAngle(
                MathHelper.wrapDegrees(end.getYaw() - start.getYaw()),
                MathHelper.wrapDegrees(end.getPitch() - start.getPitch())
        );
    }

    public static NEWAngle calculateAngle(Vec3d to) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return NEWAngle.DEFAULT;
        }
        return fromVec3d(to.subtract(client.player.getEyePos()));
    }

    public static NEWAngle cameraAngle() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return NEWAngle.DEFAULT;
        }
        return new NEWAngle(client.player.getYaw(), client.player.getPitch());
    }

    public static double difference(NEWAngle first, NEWAngle second) {
        if (first == null || second == null) {
            return 0.0;
        }
        NEWAngle delta = calculateDelta(first, second);
        return Math.hypot(delta.getYaw(), delta.getPitch());
    }
}
