package realclient.utils.silentrot.access;

import net.minecraft.util.math.Vec3d;

/** Целевые позиция/углы интерполяции сущности (аналог InterpolationHandler.target() из Silent). */
public interface PositionInterpolatorTargets {
    /** Целевая позиция или null, если сервер ещё не присылал. */
    Vec3d silentrot$targetPos();

    float silentrot$targetYaw(float fallback);

    float silentrot$targetPitch(float fallback);
}
