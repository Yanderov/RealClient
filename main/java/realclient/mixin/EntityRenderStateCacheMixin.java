package realclient.mixin;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.renderengine.FrameEntityRenderStateCache;

@Mixin(EntityRenderer.class)
public abstract class EntityRenderStateCacheMixin {
    @Inject(method = "getAndUpdateRenderState", at = @At("RETURN"))
    private void realclient$rememberFrameState(Entity entity, float tickDelta,
                                             CallbackInfoReturnable<EntityRenderState> cir) {
        FrameEntityRenderStateCache.remember(entity, tickDelta, cir.getReturnValue());
    }
}
