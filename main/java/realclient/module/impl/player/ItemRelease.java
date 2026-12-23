package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.TridentItem;
import net.minecraft.util.Hand;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.swap.InventoryUtils;

@IModule(name = "ItemRelease", description = "Отпускает лук, арбалет и трезубец", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class ItemRelease extends Module {

    private final BooleanSetting bow = new BooleanSetting("Лук", true);
    private final BooleanSetting трезубец = new BooleanSetting("Трезубец", false);
    private final BooleanSetting арбалет = new BooleanSetting("Арбалет", true);
    private final MultiBooleanSetting items = new MultiBooleanSetting("Предметы", bow, трезубец, арбалет);

    private final SliderSetting delay = new SliderSetting("Время натягивания", 4.0, 2.0, 20.0, 0.5);

    /** Charge crossbows in advance, then one key press grabs a loaded crossbow and fires it instantly. */
    private final BooleanSetting crossbowBind = new BooleanSetting("Выстрел арбалетом по бинду", false)
            .description("Берёт заряженный арбалет из хотбара/инвентаря, моментально стреляет и возвращает слот");
    private final BindSettings crossbowKey = new BindSettings("Бинд арбалета", -1).hidden(() -> !crossbowBind.get());
    private boolean wasCrossbowKeyDown;

    public ItemRelease() {
        instance = this;
        this.addSettings(new Setting[]{items, delay, crossbowBind, crossbowKey});
    }

    @EventInit
    public void onUpdate(EventUpdate e) {
        if (mc.player == null) return;

        if (bow.get()) {
            if (mc.player.getMainHandStack().getItem() instanceof BowItem && mc.player.isUsingItem()
                    && mc.player.getItemUseTime() >= delay.get().floatValue()) {
                mc.interactionManager.stopUsingItem(mc.player);
            }
        }

        if (трезубец.get()) {
            if (mc.player.getMainHandStack().getItem() instanceof TridentItem && mc.player.isUsingItem()
                    && mc.player.getItemUseTime() >= 10) {
                mc.interactionManager.stopUsingItem(mc.player);
            }
        }

        if (арбалет.get()) {
            if (mc.player.getMainHandStack().getItem() instanceof CrossbowItem && mc.player.isUsingItem()
                    && mc.player.getItemUseTime() >= CrossbowItem.getPullTime(mc.player.getMainHandStack(), mc.player)) {
                mc.interactionManager.stopUsingItem(mc.player);
            }
        }

        if (restoreSelected >= 0) restoreAfterShot();

        boolean keyDown = crossbowBind.get() && mc.currentScreen == null && crossbowKey.isPressed();
        if (keyDown && !wasCrossbowKeyDown) fireChargedCrossbow();
        wasCrossbowKeyDown = keyDown;
    }

    private static boolean isCharged(ItemStack stack) {
        return stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    private int restoreSelected = -1;
    private int restoreInventorySlot = -1;

    /** Selects the loaded crossbow (or swaps it in from the inventory), uses it like a normal click, restores next tick. */
    private void fireChargedCrossbow() {
        if (mc.getNetworkHandler() == null || mc.world == null || mc.interactionManager == null) return;
        if (isCharged(mc.player.getMainHandStack())) {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            mc.player.swingHand(Hand.MAIN_HAND);
            return;
        }
        if (isCharged(mc.player.getOffHandStack())) {
            mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
            mc.player.swingHand(Hand.OFF_HAND);
            return;
        }
        int selected = mc.player.getInventory().getSelectedSlot();
        for (int slot = 0; slot < 9; slot++) {
            if (isCharged(mc.player.getInventory().getStack(slot))) {
                InventoryUtils.selectSlot(slot);
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                restoreSelected = selected;
                return;
            }
        }
        if (mc.player.currentScreenHandler.syncId != 0) return;
        for (int slot = 9; slot < 36; slot++) {
            if (isCharged(mc.player.getInventory().getStack(slot))) {
                InventoryUtils.swapHotbar(slot, selected);
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                restoreInventorySlot = slot;
                restoreSelected = selected;
                return;
            }
        }
    }

    private void restoreAfterShot() {
        if (restoreInventorySlot >= 9 && mc.player.currentScreenHandler.syncId == 0) {
            InventoryUtils.swapHotbar(restoreInventorySlot, restoreSelected);
        } else if (restoreSelected >= 0) {
            InventoryUtils.selectSlot(restoreSelected);
        }
        restoreInventorySlot = -1;
        restoreSelected = -1;
    }

    private static ItemRelease instance;

    public static ItemRelease getInstance() {
        return instance;
    }
}
