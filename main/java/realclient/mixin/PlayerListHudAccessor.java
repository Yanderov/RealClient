package realclient.mixin;

import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerListHud.class)
public interface PlayerListHudAccessor {
    @Accessor("header")
    Text realclient$getHeader();

    @Accessor("footer")
    Text realclient$getFooter();

    @org.spongepowered.asm.mixin.gen.Invoker("collectPlayerEntries")
    java.util.List<net.minecraft.client.network.PlayerListEntry> realclient$collectPlayerEntries();
}
