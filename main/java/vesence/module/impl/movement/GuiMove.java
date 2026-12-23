package vesence.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.CloseScreenS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.ClickSlotEvent;
import vesence.event.impl.EventPacket;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.event.player.EventInput;
import vesence.event.player.ScreenCloseEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.impl.movement.guimove.GuiKeys;
import vesence.module.impl.movement.guimove.InventoryPacketHolder;

/**
 * Walk with the inventory open, ReallyWorld mode only (ported from zenith's GuiWalk).
 * Inventory clicks made while walking are held back; closing the screen stops the player, replays the clicks and
 * only then sends the close packet. Sneaking from inside a screen is never allowed.
 */
@IModule(
        name = "GuiMove",
        description = "Позволяет двигаться с открытым инвентарём (ReallyWorld)",
        category = Category.MOVEMENT,
        bind = -1)
@Environment(EnvType.CLIENT)
public final class GuiMove extends Module {
    private final InventoryPacketHolder holder = new InventoryPacketHolder();

    @Override
    public void onDisable() {
        holder.disable();
        super.onDisable();
    }

    public boolean pending() {
        return holder.pending();
    }

    public boolean holdsSlot(int slot) {
        return holder.holdsSlot(slot);
    }

    @EventInit(0)
    public void onInput(EventInput event) {
        if (vesence.bots.BotContext.background()) return;
        if (holder.isBlocking()) {
            holder.applyBlock(event);
        } else if (GuiKeys.walkAllowed()) {
            event.setForward(axis(GuiKeys.isHeld(mc.options.forwardKey), GuiKeys.isHeld(mc.options.backKey)));
            event.setStrafe(axis(GuiKeys.isHeld(mc.options.leftKey), GuiKeys.isHeld(mc.options.rightKey)));
            event.setJump(GuiKeys.isHeld(mc.options.jumpKey));
            event.setSprint(GuiKeys.isHeld(mc.options.sprintKey));
            // zenith takes sneak from the game input here; sneaking inside a GUI is not allowed
            event.setSneak(false);
        }
    }

    /** Applied late, after the other modules, so nothing can start a jump or sneak while the player is being stopped. */
    @EventInit(4)
    public void onInputLate(EventInput event) {
        if (vesence.bots.BotContext.background()) return;
        holder.applyBlock(event);
    }

    private static float axis(boolean positive, boolean negative) {
        return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F);
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (vesence.bots.BotContext.background()) return;
        if (event.isCancelled()) return;
        if (event.isSend() && event.getPacket() instanceof ClickSlotC2SPacket click && mc.isOnThread()) {
            if (holder.hold(click)) event.cancel();
        } else if (event.isReceive() && event.getPacket() instanceof CloseScreenS2CPacket close && close.getSyncId() == 0) {
            event.cancel();
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        if (vesence.bots.BotContext.background()) return;
        holder.tick();
    }

    @EventInit
    public void onClickSlot(ClickSlotEvent event) {
        if (vesence.bots.BotContext.background()) return;
        if (holder.shouldCancelClick(event.getButton(), event.getActionType())) event.cancel();
    }

    @EventInit
    public void onScreenClose(ScreenCloseEvent event) {
        if (vesence.bots.BotContext.background()) return;
        if (holder.interceptClose()) event.cancel();
    }
}
