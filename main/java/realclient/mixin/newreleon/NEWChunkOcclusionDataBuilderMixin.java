package realclient.mixin.newreleon;

import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.combat.newreleon.NEWCombatRuntime;
import realclient.module.impl.combat.newreleon.event.impl.NEWChunkOcclusionEvent;

@Mixin(ChunkOcclusionDataBuilder.class)
public abstract class NEWChunkOcclusionDataBuilderMixin {
    @Inject(method = "markClosed", at = @At("HEAD"), cancellable = true)
    private void newreleon$skipOpaqueOcclusion(BlockPos pos, CallbackInfo ci) {
        NEWChunkOcclusionEvent event = NEWCombatRuntime.postEvent(new NEWChunkOcclusionEvent());
        if (event.isCancelled()) ci.cancel();
    }
}
