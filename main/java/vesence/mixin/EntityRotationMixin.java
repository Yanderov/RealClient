package vesence.mixin;

import vesence.utils.phobia.access.EntityRotationAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Environment(EnvType.CLIENT)
@Mixin(Entity.class)
public abstract class EntityRotationMixin implements EntityRotationAccessor {

    @Unique
    private float phobia$resolvedYaw;

    @Unique
    private float phobia$resolvedPitch;

    @Unique
    private boolean phobia$resolved;

    @Override
    public float phobia$resolvedYaw() {
        return this.phobia$resolved ? this.phobia$resolvedYaw : ((Entity) (Object) this).getYaw();
    }

    @Override
    public float phobia$resolvedPitch() {
        return this.phobia$resolved ? this.phobia$resolvedPitch : ((Entity) (Object) this).getPitch();
    }

    @Override
    public void phobia$resolve(float yaw, float pitch) {
        this.phobia$resolved = true;
        this.phobia$resolvedYaw = yaw;
        this.phobia$resolvedPitch = pitch;
    }
}
