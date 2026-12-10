package vesence.module.impl.player;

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
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.api.setting.impl.StringSetting;

/**
 * Drops junk out of an open chest, one stack at a time. In "Trash" mode only items matching
 * the trash list (comma-separated id/name substrings) are thrown; "All" empties the container.
 */
@IModule(name = "ChestCleaner", description = "Drops junk from an open chest", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class ChestCleaner extends Module {
    private final ModeSetting mode = new ModeSetting("Mode", "Trash", "Trash", "All");
    private final StringSetting trashList = new StringSetting("Trash list", "", 256)
            .hidden(() -> mode.is("All"));
    private final BooleanSetting skipShulkers = new BooleanSetting("Skip shulkers", true);
    private final BooleanSetting skipEnchanted = new BooleanSetting("Skip enchanted", true);
    private final SliderSetting delay = new SliderSetting("Delay (ms)", 120.0, 0.0, 1000.0, 20.0);

    private long lastDropAt;

    public ChestCleaner() {
        addSettings(new Setting[]{mode, trashList, skipShulkers, skipEnchanted, delay});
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

        String list = this.trashList.get();
        if (list == null || list.isBlank()) return false;
        String idPath = Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
        String name = stack.getName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        for (String raw : list.split(",")) {
            String token = raw.trim().toLowerCase(Locale.ROOT);
            if (!token.isEmpty() && (idPath.contains(token) || name.contains(token))) return true;
        }
        return false;
    }
}
