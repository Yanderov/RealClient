package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Environment(EnvType.CLIENT)
@Mixin({Mouse.class})
public interface MouseAccessor {
   @Accessor("cursorLocked")
   boolean getCursorLocked();

   @Accessor("cursorDeltaX")
   void setCursorDeltaX(double value);

   @Accessor("cursorDeltaY")
   void setCursorDeltaY(double value);
}
