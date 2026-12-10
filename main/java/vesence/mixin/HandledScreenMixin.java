package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.text.Text;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vesence.event.EventManager;
import vesence.event.impl.HandledScreenEvent;
import vesence.module.impl.misc.ItemHelper;
import vesence.module.impl.misc.ItemScroller;

@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {

    @Shadow
    protected Slot focusedSlot;

    @Shadow
    public int backgroundWidth;

    @Shadow
    public int backgroundHeight;

    @Shadow
    protected int x;

    @Shadow
    protected int y;

    @Shadow
    protected abstract Slot getSlotAt(double x, double y);

    @Inject(method = "render", at = @At("RETURN"))
    private void onRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        EventManager.call(new HandledScreenEvent(context, focusedSlot, backgroundWidth, backgroundHeight, this.x, this.y));
        this.vesence$tryItemScrollerQuickMove(this.focusedSlot);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"))
    private void vesence$itemScrollerMouseDragged(Click click, double deltaX, double deltaY,
                                                   CallbackInfoReturnable<Boolean> cir) {
        this.vesence$tryItemScrollerQuickMove(this.getSlotAt(click.x(), click.y()));
    }

    @Unique
    private boolean vesence$tryItemScrollerQuickMove(Slot slot) {
        ItemScroller itemScroller = ItemScroller.INSTANCE;
        if (itemScroller == null || !itemScroller.enable || ItemScroller.mc.player == null
                || ItemScroller.mc.interactionManager == null) {
            return false;
        }

        long window = ItemScroller.mc.getWindow().getHandle();
        boolean leftMousePressed = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean shiftPressed = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS
                || ItemScroller.mc.options.sneakKey.isPressed();

        if (!leftMousePressed || !shiftPressed) {
            itemScroller.resetTimer();
            return false;
        }

        if (slot == null || !slot.hasStack() || !itemScroller.canQuickMove()) {
            return false;
        }

        ItemScroller.mc.interactionManager.clickSlot(
                ItemScroller.mc.player.currentScreenHandler.syncId,
                slot.id,
                0,
                SlotActionType.QUICK_MOVE,
                ItemScroller.mc.player
        );
        return true;
    }

    @Inject(method = "drawSlot", at = @At("HEAD"))
    private void vesence$renderItemHelperHighlight(DrawContext context, Slot slot, int x, int y, CallbackInfo ci) {
        ItemHelper.renderContainerHighlight(context, slot, this.x, this.y);
    }
}
