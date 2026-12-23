package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontLoader;
import net.minecraft.client.font.FontManager;
import net.minecraft.resource.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * TrueType providers are loaded on several ForkJoinPool workers at once. FreeType is not
 * thread-safe for a shared library handle, and the bundled TTF font pack made the client
 * crash inside FT_Load_Glyph (the screen just went black). Loading one provider at a time
 * keeps the native calls serialized; the reload still runs off the render thread.
 */
@Environment(EnvType.CLIENT)
@Mixin(FontManager.class)
public class FontLoadSerializationMixin {
    private static final Object REALCLIENT_FONT_LOAD_LOCK = new Object();

    @Redirect(
            method = "method_51616",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/font/FontLoader$Loadable;load(Lnet/minecraft/resource/ResourceManager;)Lnet/minecraft/client/font/Font;"))
    private static Font realclient$serializeFontLoad(FontLoader.Loadable loadable, ResourceManager manager)
            throws java.io.IOException {
        synchronized (REALCLIENT_FONT_LOAD_LOCK) {
            return loadable.load(manager);
        }
    }
}
