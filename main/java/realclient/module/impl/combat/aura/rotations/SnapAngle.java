package realclient.module.impl.combat.aura.rotations;

import java.util.function.DoubleSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;

/**
 * Snap rotation ported from RealClient (decompiled): direct aim while inside the
 * snap window (refreshed whenever the attack is ready), real camera angles otherwise.
 */
public class SnapAngle extends RotateConstructor {

    private final DoubleSupplier snapWindowMs;
    private long lastSnapTime;

    public SnapAngle(DoubleSupplier snapWindowMs) {
        super("Snap");
        this.snapWindowMs = snapWindowMs;
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d vec3d, Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return targetAngle;
        long now = System.currentTimeMillis();
        if (client.player.getAttackCooldownProgress(0.0F) >= 1.0F) {
            lastSnapTime = now;
        }
        if (now - lastSnapTime < snapWindowMs.getAsDouble()) {
            return targetAngle;
        }
        return new Angle(client.player.getYaw(), client.player.getPitch());
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }
}
