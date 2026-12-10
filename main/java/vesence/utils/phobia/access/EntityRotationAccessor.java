package vesence.utils.phobia.access;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** «Разрешённые» серверные углы сущности (ElytraTarget/Phobia): реализует EntityRotationMixin. */
@Environment(EnvType.CLIENT)
public interface EntityRotationAccessor {
    float phobia$resolvedYaw();

    float phobia$resolvedPitch();

    void phobia$resolve(float yaw, float pitch);
}
