package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.sound.Source;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the OpenAL source id for DynamicSurroundings EFX filtering. */
@Environment(EnvType.CLIENT)
@Mixin(Source.class)
public interface SoundSourceAccessor {

    @Accessor("pointer")
    int realclient$getPointer();
}
