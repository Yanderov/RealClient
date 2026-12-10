package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import vesence.access.IPlayerMoveC2SPacketAccess;

@Environment(EnvType.CLIENT)
@Mixin(PlayerMoveC2SPacket.class)
public abstract class PlayerMoveC2SPacketMixin implements IPlayerMoveC2SPacketAccess {
    @Shadow @Final @Mutable private double y;
    @Shadow @Final @Mutable private boolean onGround;

    @Override
    public double vesence$getY() {
        return this.y;
    }

    @Override
    public void vesence$setY(double y) {
        this.y = y;
    }

    @Override
    public boolean vesence$isOnGround() {
        return this.onGround;
    }

    @Override
    public void vesence$setOnGround(boolean onGround) {
        this.onGround = onGround;
    }
}
