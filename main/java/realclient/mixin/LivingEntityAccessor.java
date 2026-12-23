package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Environment(EnvType.CLIENT)
@Mixin({LivingEntity.class})
public interface LivingEntityAccessor {
    @Accessor("ticksSinceLastAttack")
    int getTicksSinceLastAttack();

    @Accessor("ticksSinceLastAttack")
    void setTicksSinceLastAttack(int value);

    @Accessor("ticksSinceHandEquipping")
    int getTicksSinceHandEquipping();

    @Accessor("ticksSinceHandEquipping")
    void setTicksSinceHandEquipping(int value);

    @Accessor("jumpingCooldown")
    int getJumpingCooldown();

    @Accessor("jumpingCooldown")
    void setJumpingCooldown(int value);
}
