package realclient.mixin.newreleon;

import net.minecraft.client.render.ChunkRenderingDataPreparer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWChunkOcclusionEvent;

@Mixin(ChunkRenderingDataPreparer.class)
public abstract class NEWChunkRenderingDataPreparerMixin {
    @ModifyVariable(method = "updateSectionOcclusionGraph", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean newreleon$disableAdvancedCulling(boolean advancedCulling) {
        NEWChunkOcclusionEvent event = NEWCombatRuntime.postEvent(new NEWChunkOcclusionEvent());
        return event.isCancelled() ? false : advancedCulling;
    }
}
