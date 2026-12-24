package realclient.module.impl.combat;

import java.util.Optional;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class CrystalAuraState {
    public static boolean isBoxValid(Box box, Vec3d vec, float value, float delta, double alpha) {
        return alpha > 0.0 && (box.contains(vec) || box.raycast(vec, vec.add(Vec3d.fromPolar(delta, value).multiply(alpha))).isPresent());
    }

    private CrystalAuraState() {
    }

    public static Vec3d interpolateBounds(Box box, Vec3d vec, float value, float delta, double alpha) {
        if (alpha <= 0.0) {
            return null;
        }
        Vec3d otherVec = Vec3d.fromPolar(delta, value);
        if (box.contains(vec)) {
            return vec.add(otherVec.multiply(0.01));
        }
        Optional<Vec3d> opt = box.contract(0.02).raycast(vec, vec.add(otherVec.multiply(alpha)));
        if (opt.isPresent()) {
            return opt.get();
        }
        Vec3d nextVec = new Vec3d(
            MathHelper.clamp(vec.x, box.minX + 0.02, box.maxX - 0.02),
            MathHelper.clamp(vec.y, box.minY + 0.02, box.maxY - 0.02),
            MathHelper.clamp(vec.z, box.minZ + 0.02, box.maxZ - 0.02)
        );
        return vec.squaredDistanceTo(nextVec) <= alpha * alpha ? nextVec : null;
    }
}
