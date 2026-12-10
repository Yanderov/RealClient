package vesence.utils.phobia.access;

import net.minecraft.util.math.Vec3d;

/** Целевые позиция/углы интерполяции сущности (аналог InterpolationHandler.target() из Phobia). */
public interface PositionInterpolatorTargets {
    /** Целевая позиция или null, если сервер ещё не присылал. */
    Vec3d phobia$targetPos();

    float phobia$targetYaw(float fallback);

    float phobia$targetPitch(float fallback);
}
