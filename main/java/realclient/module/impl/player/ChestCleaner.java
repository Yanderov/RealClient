package realclient.module.impl.player;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ButtonSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.player.chestcleaner.TrashItems;
import realclient.module.impl.player.chestcleaner.TrashListScreen;

/**
 * Drops junk out of an open chest, one stack at a time. In "Trash" mode only items marked
 * in the menu (Open menu, seeded with a starter list) are thrown; "All" empties the container.
 */
@IModule(name = "ChestCleaner", description = "Drops junk from an open chest", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class ChestCleaner extends Module {
    private final ModeSetting mode = new ModeSetting("Mode", "Trash", "Trash", "All");
    private final ButtonSetting menu = new ButtonSetting("Open menu", () -> mc.setScreen(new TrashListScreen()));
    private final BooleanSetting skipShulkers = new BooleanSetting("Skip shulkers", true);
    private final BooleanSetting skipEnchanted = new BooleanSetting("Skip enchanted", true);
    private final SliderSetting delay = new SliderSetting("Delay (ms)", 120.0, 0.0, 1000.0, 20.0);

    private long lastDropAt;

    public ChestCleaner() {
        addSettings(new Setting[]{mode, menu, skipShulkers, skipEnchanted, delay});
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) return;
        if (!(mc.currentScreen instanceof HandledScreen<?> screen) || screen instanceof InventoryScreen) return;
        var handler = screen.getScreenHandler();
        if (!(handler instanceof GenericContainerScreenHandler || handler instanceof ShulkerBoxScreenHandler)) return;

        long now = System.currentTimeMillis();
        if (now - this.lastDropAt < this.delay.get().longValue()) return;

        for (Slot slot : handler.slots) {
            if (slot.inventory == mc.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (stack.isEmpty() || !isJunk(stack)) continue;
            // Button 1 with THROW drops the whole stack.
            mc.interactionManager.clickSlot(handler.syncId, slot.id, 1, SlotActionType.THROW, mc.player);
            this.lastDropAt = now;
            return;
        }
    }

    private boolean isJunk(ItemStack stack) {
        if (this.skipShulkers.get()
                && Registries.ITEM.getId(stack.getItem()).getPath().contains("shulker")) {
            return false;
        }
        if (this.skipEnchanted.get() && stack.hasEnchantments()) return false;
        if (this.mode.is("All")) return true;

        // Trash mode: only items marked in the menu (seeded with a starter list on first run).
        return TrashItems.containsKey(stack);
    }
}
