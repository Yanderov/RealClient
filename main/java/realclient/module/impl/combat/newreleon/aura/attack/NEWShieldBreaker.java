package realclient.module.impl.combat.newreleon.aura.attack;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WeaponComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import realclient.module.impl.delta.assistant.DeltaInventoryHandler;
import realclient.module.impl.combat.newreleon.NEWIMinecraft;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.utils.swap.InventoryUtils;
import ru.zov.implement.features.modules.combat.killaura.util.SwapUtil;

/**
 * Shield breaking transaction adapted from Silent's wc controller.
 * The selected slot and any inventory-to-hotbar swap are restored even if
 * the attack call fails.
 */
public final class NEWShieldBreaker implements NEWIMinecraft {
    public boolean tryBreakShield(PlayerEntity target) {
        return tryBreakShield(target, () -> mc.interactionManager.attackEntity(mc.player, target));
    }

    public boolean tryBreakShield(PlayerEntity target, Runnable attackAction) {
        MinecraftClient client = mc;
        ClientPlayerEntity player = client.player;
        if (client.interactionManager == null
                || player == null
                || target == null
                || attackAction == null
                || !target.isAlive()
                || !target.isBlocking()
                || hasPendingInventoryAction()) {
            return false;
        }

        int previousSlot = player.getInventory().getSelectedSlot();
        int weaponSlot = findDisablingWeapon(player, previousSlot);
        if (weaponSlot < 0) {
            return false;
        }

        boolean inventorySwap = weaponSlot >= 9;
        if (inventorySwap && !canSwapInventoryItem(player)) {
            return false;
        }

        int attackSlot = inventorySwap ? (previousSlot == 8 ? 7 : 8) : weaponSlot;
        boolean swapped = false;
        try {
            if (inventorySwap) {
                swapPlayerInventorySlot(client, player, weaponSlot, attackSlot);
                swapped = true;
            }
            player.getInventory().setSelectedSlot(attackSlot);
            client.interactionManager.syncSelectedSlot();
            attackAction.run();
            player.swingHand(Hand.MAIN_HAND);
        } finally {
            player.getInventory().setSelectedSlot(previousSlot);
            try {
                client.interactionManager.syncSelectedSlot();
            } finally {
                if (swapped) {
                    swapPlayerInventorySlot(client, player, weaponSlot, attackSlot);
                }
            }
        }

        return true;
    }

    private static int findDisablingWeapon(ClientPlayerEntity player, int preferredSlot) {
        if (preferredSlot >= 0 && preferredSlot < 36
                && disablesBlocking(player.getInventory().getStack(preferredSlot))) {
            return preferredSlot;
        }
        for (int slot = 0; slot < 36; slot++) {
            if (disablesBlocking(player.getInventory().getStack(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean disablesBlocking(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        WeaponComponent weapon = stack.get(DataComponentTypes.WEAPON);
        return (weapon != null && weapon.disableBlockingForSeconds() > 0.0F)
                || stack.isIn(ItemTags.AXES);
    }

    private static boolean canSwapInventoryItem(ClientPlayerEntity player) {
        return player.currentScreenHandler == player.playerScreenHandler
                && player.playerScreenHandler.getCursorStack().isEmpty();
    }

    private static void swapPlayerInventorySlot(
            MinecraftClient client,
            ClientPlayerEntity player,
            int inventorySlot,
            int hotbarSlot) {
        // Go through InventoryUtils.click: it sends the standStill zero-input/stop-sprint
        // first. ReallyWorld's anticheat cancels inventory clicks made while moving,
        // so a raw clickSlot here silently never swapped the axe in.
        InventoryUtils.click(inventorySlot, hotbarSlot, SlotActionType.SWAP);
    }

    private static boolean hasPendingInventoryAction() {
        NEWAttackAura aura = NEWAttackAura.getInstance();
        return !SwapUtil.isIdle()
                || !DeltaInventoryHandler.INSTANCE.tasks().isEmpty()
                || aura != null && aura.isAutoMaceActionPending();
    }
}
