package realclient.module.impl.combat.aura.utils;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public final class FinalVector {
    private FinalVector() {
    }

    public static Vec3d expensiveUpgradePoint(Entity entity) {
        return FromVector.hitbox(entity, 1, 1, 1, 4);
    }

    public static Vec3d mincedPoint(Entity entity) {
        return FromVector.getBestPoint(net.minecraft.client.MinecraftClient.getInstance().player.getEyePos(), entity);
    }

    public static Vec3d celestialPoint(Entity entity) {
        return FromVector.closest(entity);
    }

    public static Vec3d randomPoint(Entity entity) {
        return FromVector.custom(entity, 75, 1000);
    }

    public static Vec3d expensivePoint(Entity entity) {
        return FromVector.brain(entity, 2, 3);
    }
}
