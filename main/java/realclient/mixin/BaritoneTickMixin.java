package realclient.mixin;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.utils.IPlayerContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Baritone на каждом тике пересоздаёт BlockStateInterface, копируя все загруженные чанки (чем больше дальность
 * прорисовки, тем дороже). Пока Baritone ничего не делает (нет пути и активных процессов) копия никому не нужна,
 * поэтому в простое она не создаётся. Как только появляется цель/процесс, снимок создаётся как обычно.
 */
@Mixin(targets = "baritone.bu", remap = false)
public abstract class BaritoneTickMixin {
    @WrapOperation(method = "onTick", at = @At(value = "NEW", target = "baritone/ff"), remap = false, require = 0)
    private baritone.ff realclient$skipWhenIdle(IPlayerContext context, boolean copyLoadedChunks, Operation<baritone.ff> original) {
        if (isIdle()) {
            return null;
        }
        return original.call(context, copyLoadedChunks);
    }

    private static boolean isIdle() {
        try {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            return !baritone.getPathingBehavior().isPathing()
                    && baritone.getPathingBehavior().getGoal() == null
                    && !baritone.getCustomGoalProcess().isActive()
                    && !baritone.getMineProcess().isActive()
                    && !baritone.getBuilderProcess().isActive()
                    && !baritone.getExploreProcess().isActive()
                    && !baritone.getFarmProcess().isActive()
                    && !baritone.getFollowProcess().isActive()
                    && !baritone.getGetToBlockProcess().isActive()
                    && !baritone.getElytraProcess().isActive();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
