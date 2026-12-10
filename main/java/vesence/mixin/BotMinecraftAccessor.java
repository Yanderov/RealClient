package vesence.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftClient.class)
public interface BotMinecraftAccessor {
    /** Hands the world to the renderer, particles and window title without creating a new one. */
    @Invoker("setWorld")
    void vesence$setWorld(ClientWorld world, boolean stopSounds);
}
