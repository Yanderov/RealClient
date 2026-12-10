package vesence.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gui.render.OversizedItemGuiElementRenderer;
import net.minecraft.client.gui.render.state.special.OversizedItemGuiElementRenderState;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.render.item.KeyedItemRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.ui.clickgui.folet.FoletSwordPreview;

@Environment(EnvType.CLIENT)
@Mixin(OversizedItemGuiElementRenderer.class)
public abstract class FoletSwordOversizedPreviewMixin {
    @Unique private AbstractTexture vesence$blockAtlas;
    @Unique private AbstractTexture vesence$itemAtlas;
    @Unique private GpuSampler vesence$previousBlockSampler;
    @Unique private GpuSampler vesence$previousItemSampler;

    @Inject(
            method = "render(Lnet/minecraft/client/gui/render/state/special/OversizedItemGuiElementRenderState;Lnet/minecraft/client/util/math/MatrixStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/KeyedItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"),
            require = 1
    )
    private void vesence$rotateFoletPreview(OversizedItemGuiElementRenderState element,
                                            MatrixStack matrices, CallbackInfo ci) {
        KeyedItemRenderState state = element.guiItemRenderState().state();
        if (state instanceof FoletSwordPreview.PreviewItemRenderState preview) {
            vesence$enableSmoothPreviewSampling();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(preview.yawDegrees()));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(preview.pitchDegrees()));
        }
    }

    @Inject(
            method = "render(Lnet/minecraft/client/gui/render/state/special/OversizedItemGuiElementRenderState;Lnet/minecraft/client/util/math/MatrixStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/command/RenderDispatcher;render()V", shift = At.Shift.AFTER),
            require = 1
    )
    private void vesence$restoreFoletPreviewSampling(OversizedItemGuiElementRenderState element,
                                                      MatrixStack matrices, CallbackInfo ci) {
        if (element.guiItemRenderState().state() instanceof FoletSwordPreview.PreviewItemRenderState) {
            vesence$restoreAtlasSamplers();
        }
    }

    @Unique
    private void vesence$enableSmoothPreviewSampling() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getTextureManager() == null) return;

        GpuSampler linear = RenderSystem.getSamplerCache().get(
                AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, false
        );
        vesence$blockAtlas = client.getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
        vesence$itemAtlas = client.getTextureManager().getTexture(SpriteAtlasTexture.ITEMS_ATLAS_TEXTURE);
        vesence$previousBlockSampler = vesence$blockAtlas.getSampler();
        vesence$previousItemSampler = vesence$itemAtlas.getSampler();
        ((AbstractTextureAccessor) (Object) vesence$blockAtlas).vesence$setSampler(linear);
        if (vesence$itemAtlas != vesence$blockAtlas) {
            ((AbstractTextureAccessor) (Object) vesence$itemAtlas).vesence$setSampler(linear);
        }
    }

    @Unique
    private void vesence$restoreAtlasSamplers() {
        if (vesence$blockAtlas != null && vesence$previousBlockSampler != null) {
            ((AbstractTextureAccessor) (Object) vesence$blockAtlas)
                    .vesence$setSampler(vesence$previousBlockSampler);
        }
        if (vesence$itemAtlas != null && vesence$itemAtlas != vesence$blockAtlas
                && vesence$previousItemSampler != null) {
            ((AbstractTextureAccessor) (Object) vesence$itemAtlas)
                    .vesence$setSampler(vesence$previousItemSampler);
        }
        vesence$blockAtlas = null;
        vesence$itemAtlas = null;
        vesence$previousBlockSampler = null;
        vesence$previousItemSampler = null;
    }
}
