package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Environment(EnvType.CLIENT)
@Mixin(HandledScreens.class)
public interface HandledScreensInvoker {
    @Invoker("getProvider")
    static <T extends ScreenHandler> HandledScreens.Provider<T, ?> silentrot$invseeConstructor(ScreenHandlerType<T> type) {
        throw new AssertionError();
    }
}
