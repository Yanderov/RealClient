package realclient.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.delta.DeltaStructures;
import realclient.module.impl.delta.DeltaUseTracker;

@Mixin(ClientWorld.class)
public abstract class DeltaClientWorldEventsMixin {
    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void delta$blockChanged(BlockPos position, BlockState state, int flags, CallbackInfo ci) {
        ClientWorld world = (ClientWorld) (Object) this;
        DeltaStructures.onBlockChanged(position, world.getBlockState(position), state);
        if (net.minecraft.client.MinecraftClient.getInstance().isOnThread()) {
            realclient.event.EventManager.call(new realclient.zenith.event.ZBlockUpdateEvent(
                    position.toImmutable(), state, world.getBlockState(position)));
        }
    }

    @Inject(method = "addEntity", at = @At("RETURN"))
    private void zenith$entityAdded(Entity entity, CallbackInfo ci) {
        realclient.event.EventManager.call(new realclient.zenith.event.ZEntitySpawnEvent(entity));
    }

    @Inject(method = "syncWorldEvent", at = @At("HEAD"))
    private void delta$worldEvent(Entity source, int eventId, BlockPos position, int data, CallbackInfo ci) {
        if (eventId == 2002) DeltaUseTracker.onPotionParticles(data, position);
    }
}
