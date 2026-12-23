package realclient.mixin;

import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.bots.BotContext;

/** The renderer holds the world on screen: block and chunk changes of a background world are not for it. */
@Mixin(value = WorldRenderer.class, priority = 900)
public class BotWorldRendererMixin {
    @Inject(method = {
            "updateBlock",
            "scheduleBlockRenders",
            "scheduleBlockRerenderIfNeeded",
            "scheduleChunkRenders3x3x3",
            "scheduleChunkRenders",
            "scheduleChunkRender(III)V",
            "scheduleNeighborUpdates",
            "onChunkUnload",
            "scheduleTerrainUpdate"
    }, at = @At("HEAD"), cancellable = true)
    private void realclient$botWorldChange(CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
