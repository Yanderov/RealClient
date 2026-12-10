package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.module.impl.visuals.Beautify;
import vesence.renderengine.render.Renderer2D;

/**
 * Beautify "Инвентарь и контейнеры": the vanilla grey texture of the inventory, chests and shulker boxes is
 * replaced by a dark rounded panel with rounded slot cells (nine-slice GUI sprites, so items, tooltips and the
 * menu blur keep their normal order). Titles become light so they stay readable.
 */
@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class BeautifyHandledScreenMixin<T extends ScreenHandler> extends Screen {
    @Unique
    private static final Identifier VESENCE_PANEL = Identifier.of("vesence", "beautify/panel");
    @Unique
    private static final Identifier VESENCE_SLOT = Identifier.of("vesence", "beautify/slot");
    @Unique
    private static final Identifier VESENCE_INSET = Identifier.of("vesence", "beautify/inset");

    @Shadow protected int x;
    @Shadow protected int y;
    @Shadow protected int backgroundWidth;
    @Shadow protected int backgroundHeight;
    @Shadow @Final protected T handler;

    @Unique
    private long vesence$openedAt;

    protected BeautifyHandledScreenMixin(Text title) {
        super(title);
    }

    @Unique
    private boolean vesence$styled() {
        // only the player inventory and chests (chest, ender chest, barrel, shulker box); other menus stay vanilla
        Object self = this;
        return Beautify.inventory()
                && (self instanceof GenericContainerScreen || self instanceof ShulkerBoxScreen || self instanceof InventoryScreen);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void vesence$beautifyInit(CallbackInfo ci) {
        vesence$openedAt = System.currentTimeMillis();
    }

    @Inject(
            method = "renderBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
                    shift = At.Shift.AFTER
            )
    )
    private void vesence$endSuppress(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Beautify.suppressContainerTextures = false;
    }

    @Inject(
            method = "renderBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void vesence$beautifyPanel(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!vesence$styled()) return;
        Beautify.suppressContainerTextures = true;
        float appear = 1f;
        if (Beautify.animateInventory()) {
            float t = Math.min(1f, (System.currentTimeMillis() - vesence$openedAt) / 180f);
            float inv = 1f - t;
            appear = 1f - inv * inv * inv;
        }
        int alpha = Math.max(0, Math.min(255, (int) (255 * appear)));
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        for (Slot slot : handler.slots) {
            if (slot.isEnabled()) cells.add(new int[]{slot.x, slot.y});
        }
        int[] doll = (Object) this instanceof InventoryScreen ? new int[]{26, 8, 51, 72} : null;
        vesence.ui.ContainerStyle.draw(net.minecraft.client.MinecraftClient.getInstance(),
                x, y, backgroundWidth, backgroundHeight, cells, doll, appear);
    }

    @Redirect(method = "drawForeground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"),
            require = 0)
    private void vesence$beautifyTitle(DrawContext context, TextRenderer textRenderer, Text text, int tx, int ty, int color, boolean shadow) {
        if (vesence$styled()) {
            context.drawText(textRenderer, text, tx, ty, 0xFFE8E8EE, false);
        } else {
            context.drawText(textRenderer, text, tx, ty, color, shadow);
        }
    }
}
