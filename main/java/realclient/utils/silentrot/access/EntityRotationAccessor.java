package realclient.utils.silentrot.access;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** «Разрешённые» серверные углы сущности (ElytraTarget/Silent): реализует EntityRotationMixin. */
@Environment(EnvType.CLIENT)
public interface EntityRotationAccessor {
    float silentrot$resolvedYaw();

    float silentrot$resolvedPitch();

    void silentrot$resolve(float yaw, float pitch);
}
