package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec2f;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.AutoTotem;
import realclient.utils.combat.ServerActionCoordinator;

@IModule(name = "AutoArmor", description = "Автоматически одевает броню", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoArmor extends Module {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.FEET,
            EquipmentSlot.LEGS,
            EquipmentSlot.CHEST,
            EquipmentSlot.HEAD
    };

    public static AutoArmor INSTANCE;

    private final SliderSetting delay = new SliderSetting("Задержка", 25.0, 1.0, 1000.0, 1.0);
    private long lastEquipTime = 0L;

    public AutoArmor() {
        INSTANCE = this;
        this.addSettings(new Setting[]{this.delay});
    }

    @EventInit
    public void onEvent(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }

        AutoTotem autoTotem = AutoTotem.INSTANCE;
        if (ServerActionCoordinator.isCombatBlocked()
                || autoTotem != null && autoTotem.shouldPrioritizeInventorySwap()) {
            return;
        }

        if (this.isMoving()) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        if ((double) (currentTime - this.lastEquipTime) < this.delay.get()) {
            return;
        }

        for (int i = 0; i < 4; i++) {
            ItemStack currentArmor = mc.player.getEquippedStack(ARMOR_SLOTS[i]);
            if (!currentArmor.isEmpty()) {
                continue;
            }

            for (int j = 0; j < 36; j++) {
                ItemStack stack = mc.player.getInventory().getStack(j);
                if (!stack.isEmpty()
                        && this.getArmorSlotIndex(stack) == i) {
                    int slotToEquip = j;
                    if (j < 9) {
                        slotToEquip = j + 36;
                    }

                    mc.interactionManager.clickSlot(
                            0,
                            slotToEquip,
                            0,
                            SlotActionType.QUICK_MOVE,
                            mc.player
                    );
                    this.lastEquipTime = currentTime;
                    return;
                }
            }
        }
    }

    private boolean isMoving() {
        Vec2f movement = mc.player.input.getMovementInput();
        return movement.x != 0.0F || movement.y != 0.0F;
    }

    private int getArmorSlotIndex(ItemStack stack) {
        if (!stack.contains(DataComponentTypes.ATTRIBUTE_MODIFIERS)) {
            return -1;
        }

        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        if (equippable == null) {
            return -1;
        }

        EquipmentSlot slot = equippable.slot();
        if (slot == EquipmentSlot.HEAD) {
            return 3;
        } else if (slot == EquipmentSlot.CHEST) {
            return 2;
        } else if (slot == EquipmentSlot.LEGS) {
            return 1;
        } else if (slot == EquipmentSlot.FEET) {
            return 0;
        }
        return -1;
    }
}
