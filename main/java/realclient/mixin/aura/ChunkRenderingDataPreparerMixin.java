package realclient.mixin.aura;

import net.minecraft.client.render.ChunkRenderingDataPreparer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.module.impl.combat.aura.CombatRuntime;
import realclient.module.impl.combat.aura.event.impl.ChunkOcclusionEvent;

@Mixin(ChunkRenderingDataPreparer.class)
public abstract class ChunkRenderingDataPreparerMixin {
    @ModifyVariable(method = "updateSectionOcclusionGraph", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean realclient$disableAdvancedCulling(boolean advancedCulling) {
        ChunkOcclusionEvent event = CombatRuntime.postEvent(new ChunkOcclusionEvent());
        return event.isCancelled() ? false : advancedCulling;
    }
}
