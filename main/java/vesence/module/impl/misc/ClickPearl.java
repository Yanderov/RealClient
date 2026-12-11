package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import vesence.event.EventInit;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.utils.swap.InventoryUtils;
import vesence.utils.swap.NamedTaskScheduler;

/**
 * Throws an ender pearl by bind (ported from Dimasik's ClickPearl, legit path):
 * hotbar pearl — scheduled select+use+restore; inventory pearl — NamedTaskScheduler
 * legit task (movement-stopped swap into the next free hotbar slot, throw, swap back).
 */
@IModule(name = "ClickPearl", description = "Кидает пёрл по бинду", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class ClickPearl extends Module {
    private final BindSettings throwKey = new BindSettings("Клавиша бросания", -1);
    private final NamedTaskScheduler scheduler = new NamedTaskScheduler();

    private int pearlSlot = -1;
    private boolean pendingThrow;
    private boolean wasDown;

    public ClickPearl() {
        addSettings(new Setting[]{throwKey});
    }

    @Override
    public void onDisable() {
        this.scheduler.getNamedTaskList().clear();
        this.pendingThrow = false;
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        boolean down = throwKey.isPressed();
        if (down && !this.wasDown && mc.currentScreen == null) {
            this.pendingThrow = true;
        }
        this.wasDown = down;

        if (throwPearl()) {
            usePearl();
        }
    }

    private boolean throwPearl() {
        if (!this.pendingThrow) return false;
        this.pendingThrow = false;
        this.pearlSlot = findItemSlot();
        return this.pearlSlot >= 0;
    }

    private void usePearl() {
        int slot = this.pearlSlot;
        if (slot >= 36 && slot <= 44) {
            Runnable equipAndUse = () -> {
                InventoryUtils.selectSlotSilent(slot - 36);
                if (mc.interactionManager != null && mc.player != null) {
                    mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                }
            };
            Runnable restore = () -> InventoryUtils.selectSlotSilent(mc.player.getInventory().getSelectedSlot());
            this.scheduler.scheduleTask("pearl", 1, equipAndUse, restore);
        } else {
            Runnable equipAndUse = () -> {
                int next = this.scheduler.getNextSlot();
                this.scheduler.queueTask(next, slot);
                this.scheduler.sendCloseContainer();
                InventoryUtils.selectSlotSilent(next);
                if (mc.interactionManager != null && mc.player != null) {
                    mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                }
            };
            Runnable restore = () -> {
                InventoryUtils.selectSlotSilent(mc.player.getInventory().getSelectedSlot());
                this.scheduler.queueTask(this.scheduler.getNextSlot(), slot);
                this.scheduler.sendCloseContainer();
            };
            this.scheduler.addNamedTask("pearl", 1, equipAndUse, restore);
        }
    }

    private int findItemSlot() {
        if (mc.player == null) return -1;
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.ENDER_PEARL)) {
                return i < 9 ? i + 36 : i;
            }
        }
        return -1;
    }
}
