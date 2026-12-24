package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** AutoTool held-item tooltip suppression timers (overlay message + item highlight). */
@Environment(EnvType.CLIENT)
@Mixin(InGameHud.class)
public interface InGameHudSuppressAccessor {

    @Accessor("overlayRemaining")
    void setOverlayRemaining(int value);

    @Accessor("heldItemTooltipFade")
    void setHeldItemTooltipFade(int value);
}
