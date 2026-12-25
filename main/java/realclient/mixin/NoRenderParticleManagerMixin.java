package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.visuals.NoRender;

@Environment(EnvType.CLIENT)
@Mixin(ParticleManager.class)
public class NoRenderParticleManagerMixin {
    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;I)V", at = @At("HEAD"), cancellable = true)
    private void onAddEmitter(net.minecraft.entity.Entity entity, net.minecraft.particle.ParticleEffect parameters, int maxAge, CallbackInfo ci) {
        if (RealClient.get.manager.get(NoRender.class).enable && NoRender.elements.get("Totem Particles") && parameters.getType() == net.minecraft.particle.ParticleTypes.TOTEM_OF_UNDYING) {
            ci.cancel();
        }
    }

    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("HEAD"), cancellable = true)
    private void realclient$onAddParticle(ParticleEffect parameters, double x, double y, double z,
                                       double vx, double vy, double vz, CallbackInfoReturnable<Particle> cir) {
        if (parameters == null) return;
        ParticleType<?> type = parameters.getType();

        if (NoRender.isElementActive("Particles") && type != ParticleTypes.FIREWORK) {
            cir.setReturnValue(null);
            return;
        }

        if (NoRender.isElementActive("Hit Particles")) {
            if (type == ParticleTypes.CRIT || type == ParticleTypes.ENCHANTED_HIT || type == ParticleTypes.SWEEP_ATTACK) {
                cir.setReturnValue(null);
            }
        }
    }
}
