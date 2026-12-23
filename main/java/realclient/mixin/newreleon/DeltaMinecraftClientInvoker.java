package realclient.mixin.newreleon;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftClient.class)
public interface DeltaMinecraftClientInvoker {
    @Invoker("doAttack")
    boolean deltaCrit$invokeDoAttack();

    @Invoker("doItemUse")
    void realclient$invokeDoItemUse();
}
