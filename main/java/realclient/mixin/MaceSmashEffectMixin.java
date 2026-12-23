package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.module.impl.visuals.HitEffect;

@Environment(EnvType.CLIENT)
@Mixin(ClientWorld.class)
public class MaceSmashEffectMixin {

    @Inject(method = "syncWorldEvent", at = @At("HEAD"))
    private void realclient$onMaceSmashEffect(net.minecraft.entity.Entity sourceEntity, int eventId,
                                            BlockPos position, int data, CallbackInfo ci) {
        if (eventId == WorldEvents.SMASH_ATTACK) {
            HitEffect.onVanillaMaceSmashEffect(position);
        }
    }
}
