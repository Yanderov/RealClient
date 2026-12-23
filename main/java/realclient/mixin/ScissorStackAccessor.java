package realclient.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DrawContext.ScissorStack.class)
public interface ScissorStackAccessor {
   @Invoker("peekLast")
   ScreenRect realclient$peekLast();
}
