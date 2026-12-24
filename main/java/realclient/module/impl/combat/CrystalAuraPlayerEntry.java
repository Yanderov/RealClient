package realclient.module.impl.combat;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public record CrystalAuraPlayerEntry(PlayerEntity player, Box box, Vec3d center) {
    public CrystalAuraPlayerEntry(PlayerEntity otherPlayer, Box otherBox) {
        this(otherPlayer, otherBox, new Vec3d((otherBox.minX + otherBox.maxX) * 0.5, otherBox.minY, (otherBox.minZ + otherBox.maxZ) * 0.5));
    }
}
