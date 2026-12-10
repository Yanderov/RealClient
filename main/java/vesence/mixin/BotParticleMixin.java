package vesence.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vesence.bots.BotContext;

@Mixin(value = ParticleManager.class, priority = 900)
public class BotParticleMixin {
    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("HEAD"), cancellable = true)
    private void vesence$botParticleEffect(ParticleEffect effect, double x, double y, double z, double vx, double vy,
                                           double vz, CallbackInfoReturnable<Particle> cir) {
        if (BotContext.background()) cir.setReturnValue(null);
    }

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void vesence$botParticle(Particle particle, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }

    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;)V",
            at = @At("HEAD"), cancellable = true)
    private void vesence$botEmitter(Entity entity, ParticleEffect effect, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }

    @Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;I)V",
            at = @At("HEAD"), cancellable = true)
    private void vesence$botTimedEmitter(Entity entity, ParticleEffect effect, int age, CallbackInfo ci) {
        if (BotContext.background()) ci.cancel();
    }
}
