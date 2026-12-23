package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.fog.StatusEffectFogModifier;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.visuals.NoRender;

@Environment(EnvType.CLIENT)
@Mixin(StatusEffectFogModifier.class)
public abstract class NoRenderStatusEffectFogModifierMixin {
    @Shadow
    public abstract RegistryEntry<StatusEffect> getStatusEffect();

    @Inject(method = "shouldApply", at = @At("HEAD"), cancellable = true)
    private void realclient$hideBadEffectFog(
            CameraSubmersionType submersionType,
            Entity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (!NoRender.shouldHideBadEffectVisuals()) {
            return;
        }
        RegistryEntry<StatusEffect> effect = this.getStatusEffect();
        if (effect == StatusEffects.BLINDNESS || effect == StatusEffects.DARKNESS) {
            cir.setReturnValue(false);
        }
    }
}
