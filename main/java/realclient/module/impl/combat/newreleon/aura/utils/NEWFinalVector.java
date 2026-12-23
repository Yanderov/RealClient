package realclient.module.impl.combat.newreleon.aura.utils;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

public final class NEWFinalVector {
    private NEWFinalVector() {
    }

    public static Vec3d expensiveUpgradePoint(Entity entity) {
        return NEWFromVector.hitbox(entity, 1, 1, 1, 4);
    }

    public static Vec3d mincedPoint(Entity entity) {
        return NEWFromVector.getBestPoint(net.minecraft.client.MinecraftClient.getInstance().player.getEyePos(), entity);
    }

    public static Vec3d celestialPoint(Entity entity) {
        return NEWFromVector.closest(entity);
    }

    public static Vec3d randomPoint(Entity entity) {
        return NEWFromVector.custom(entity, 75, 1000);
    }

    public static Vec3d expensivePoint(Entity entity) {
        return NEWFromVector.brain(entity, 2, 3);
    }
}
