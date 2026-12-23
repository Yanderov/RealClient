package realclient.mixin;

import realclient.utils.silentrot.access.EntityRotationAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Environment(EnvType.CLIENT)
@Mixin(Entity.class)
public abstract class EntityRotationMixin implements EntityRotationAccessor {

    @Unique
    private float silentrot$resolvedYaw;

    @Unique
    private float silentrot$resolvedPitch;

    @Unique
    private boolean silentrot$resolved;

    @Override
    public float silentrot$resolvedYaw() {
        return this.silentrot$resolved ? this.silentrot$resolvedYaw : ((Entity) (Object) this).getYaw();
    }

    @Override
    public float silentrot$resolvedPitch() {
        return this.silentrot$resolved ? this.silentrot$resolvedPitch : ((Entity) (Object) this).getPitch();
    }

    @Override
    public void silentrot$resolve(float yaw, float pitch) {
        this.silentrot$resolved = true;
        this.silentrot$resolvedYaw = yaw;
        this.silentrot$resolvedPitch = pitch;
    }
}
