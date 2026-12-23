package realclient.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.BakedGlyphImpl;
import net.minecraft.client.font.GlyphAtlasTexture;
import net.minecraft.client.font.GlyphMetrics;
import net.minecraft.client.font.UploadableGlyph;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Glyphs are uploaded the moment a letter is first drawn. The client's own renderer binds textures directly, so
 * the game's cache of the bound texture can be out of date and the new letter lands in the wrong texture and stays
 * invisible. Make the cache and the real GL state agree before every upload.
 */
@Environment(EnvType.CLIENT)
@Mixin(GlyphAtlasTexture.class)
public class GlyphUploadSyncMixin {
    @Inject(method = "bake", at = @At("HEAD"))
    private void realclient$syncTextureState(GlyphMetrics metrics, UploadableGlyph glyph, CallbackInfoReturnable<BakedGlyphImpl> cir) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(0);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
    }
}
