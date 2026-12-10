package vesence.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.impl.combat.autopotion.PotionPickerScreen;
import vesence.utils.player.InventoryActionUtil;

/**
 * Fast splash-potion throwing (port of Dimasik's PotionSwap wheel): hold the wheel key to
 * open the picker, release it (or click) on a configured potion and it is equipped, thrown
 * and restored to the previous slot automatically.
 */
@IModule(name = "AutoPotion", description = "Быстрый бросок зелий колесом выбора", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoPotion extends Module {
    private enum Phase { IDLE, EQUIP, THROW, RESTORE }

    private final BindSettings wheelKey = new BindSettings("Wheel key", -1);

    private final List<ItemStack> slots = new ArrayList<>();
    private Phase phase = Phase.IDLE;
    private int waitTicks;
    private int potionHandlerSlot = -1;
    private int prevSelected = -1;
    private boolean wasHotbar;
    private boolean equipDone;
    private boolean wasDown;

    public AutoPotion() {
        addSettings(new Setting[]{wheelKey});
    }

    @Override
    public void onDisable() {
        if (mc.currentScreen instanceof PotionPickerScreen) {
            mc.setScreen(null);
        }
        if (this.phase != Phase.IDLE && this.equipDone && canAct()) {
            restoreSelection();
        }
        reset();
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        boolean down = wheelKey.isPressed();
        if (this.phase == Phase.IDLE && canAct() && mc.currentScreen == null && down && !this.wasDown) {
            fillSlotsIfEmpty();
            mc.setScreen(new PotionPickerScreen(this));
        } else if (mc.currentScreen instanceof PotionPickerScreen picker) {
            if (this.wasDown && !down) {
                picker.finishByKeyRelease();
            }
        }
        this.wasDown = down;

        if (this.phase != Phase.IDLE && canAct()) {
            if (this.waitTicks > 0) {
                this.waitTicks--;
            } else {
                switch (this.phase) {
                    case EQUIP -> equip();
                    case THROW -> throwPotion();
                    case RESTORE -> restore();
                    case IDLE -> {
                    }
                }
            }
        }
    }

    public List<ItemStack> getSlots() {
        return slots;
    }

    public void allocateSlot() {
        if (slots.size() < 8) slots.add(ItemStack.EMPTY);
    }

    public void setSlotItem(int index, ItemStack stack) {
        if (index >= 0 && index < slots.size() && isThrowablePotion(stack)) {
            ItemStack copy = stack.copy();
            copy.setCount(1);
            slots.set(index, copy);
        }
    }

    public void removePotion(int index) {
        if (index >= 0 && index < slots.size() && slots.size() > 2) {
            slots.remove(index);
        }
    }

    public List<ItemStack> collectPotions() {
        List<ItemStack> result = new ArrayList<>();
        if (!canAct()) return result;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!isThrowablePotion(stack)) continue;
            boolean duplicate = false;
            for (ItemStack taken : result) {
                if (ItemStack.areItemsAndComponentsEqual(taken, stack)) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                ItemStack copy = stack.copy();
                copy.setCount(1);
                result.add(copy);
            }
        }
        return result;
    }

    public int countInInventory(ItemStack template) {
        if (!canAct() || template == null || template.isEmpty()) return 0;
        int total = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (ItemStack.areItemsAndComponentsEqual(stack, template)) total += stack.getCount();
        }
        return total;
    }

    private void fillSlotsIfEmpty() {
        if (!slots.isEmpty()) return;
        List<ItemStack> potions = collectPotions();
        for (int i = 0; i < 3; i++) {
            slots.add(i < potions.size() ? potions.get(i) : ItemStack.EMPTY);
        }
    }

    public void startSwap(int index) {
        if (!canAct() || this.phase != Phase.IDLE || index < 0 || index >= slots.size()) return;
        ItemStack template = slots.get(index);
        if (template.isEmpty()) return;
        int handlerSlot = findPotionSlot(template);
        if (handlerSlot < 0) return;
        this.potionHandlerSlot = handlerSlot;
        this.prevSelected = mc.player.getInventory().getSelectedSlot();
        this.wasHotbar = handlerSlot >= 36 && handlerSlot <= 44;
        this.phase = Phase.EQUIP;
        this.waitTicks = 0;
    }

    private void equip() {
        if (this.wasHotbar) {
            InventoryActionUtil.selectSlot(this.potionHandlerSlot - 36);
            this.equipDone = true;
            this.waitTicks = 1;
            this.phase = Phase.THROW;
        } else {
            int invSlot = this.potionHandlerSlot; // handler slot == inventory index for main inventory
            if (InventoryActionUtil.swapWithHotbar(invSlot, 8)) {
                InventoryActionUtil.selectSlot(8);
                this.equipDone = true;
                this.waitTicks = 1;
                this.phase = Phase.THROW;
            } else {
                reset();
            }
        }
    }

    private void throwPotion() {
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        mc.player.swingHand(Hand.MAIN_HAND);
        this.waitTicks = 1;
        this.phase = Phase.RESTORE;
    }

    private void restore() {
        restoreSelection();
        reset();
    }

    private void restoreSelection() {
        if (this.wasHotbar) {
            InventoryActionUtil.selectSlot(this.prevSelected);
        } else if (this.equipDone) {
            InventoryActionUtil.swapWithHotbar(this.potionHandlerSlot, 8);
            InventoryActionUtil.selectSlot(this.prevSelected);
        }
    }

    private void reset() {
        this.phase = Phase.IDLE;
        this.waitTicks = 0;
        this.potionHandlerSlot = -1;
        this.prevSelected = -1;
        this.wasHotbar = false;
        this.equipDone = false;
    }

    private boolean canAct() {
        return mc.player != null && mc.world != null && mc.interactionManager != null;
    }

    private int findPotionSlot(ItemStack template) {
        if (template == null || template.isEmpty() || !canAct()) return -1;
        for (int i = 0; i < 36; i++) {
            if (ItemStack.areItemsAndComponentsEqual(mc.player.getInventory().getStack(i), template)) {
                return i < 9 ? i + 36 : i;
            }
        }
        return -1;
    }

    public static boolean isThrowablePotion(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION));
    }
}
