package realclient.mixin.aura;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftClient.class)
public interface MinecraftClientInvoker {
    @Invoker("doAttack")
    boolean crit$invokeDoAttack();

    @Invoker("doItemUse")
    void realclient$invokeDoItemUse();
}
