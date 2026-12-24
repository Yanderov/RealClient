package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.hit.BlockHitResult;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

/**
 * Skycore AutoTool port: while the attack key is held and the crosshair is on a
 * block, temporarily selects the hotbar item that breaks that block fastest
 * (for cobweb: the shears with the highest Efficiency level, requiring > 4),
 * then restores the previous slot once the attack key is released.
 */
@IModule(name = "AutoTool", description = "Берёт из хотбара самый быстрый предмет для ломания", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoTool extends Module {

    private static AutoTool instance;

    private int suppressTicks;
    private int postRestoreTicks;
    private int visualSlot = -1;
    private boolean swapping;
    private int oldSlot = -1;

    public AutoTool() {
        instance = this;
    }

    public static AutoTool getInstance() {
        return instance;
    }

    @Override
    public void onDisable() {
        if (mc.player != null && swapping && oldSlot >= 0 && oldSlot <= 8) {
            swapToSlot(oldSlot);
        }
        oldSlot = -1;
        swapping = false;
        suppressTicks = 0;
        postRestoreTicks = 0;
        visualSlot = -1;
        super.onDisable();
    }

    @EventInit
    public void onPreTick(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;

        if (suppressTicks > 0) {
            suppressTicks--;
            suppressHeldItemTooltip();
            return;
        }
        if (postRestoreTicks > 0) {
            postRestoreTicks--;
            suppressHeldItemTooltip();
            return;
        }

        if (!swapping) {
            visualSlot = -1;
        }

        if (mc.currentScreen != null) return;

        if (mc.crosshairTarget instanceof BlockHitResult blockHit && mc.options.attackKey.isPressed()) {
            BlockState state = mc.world.getBlockState(blockHit.getBlockPos());
            int best = findBestSlot(state);
            if (best == -1) return;

            oldSlot = mc.player.getInventory().getSelectedSlot();
            if (best != oldSlot) {
                visualSlot = -1;
                suppressTicks = 4;
                postRestoreTicks = 0;
                suppressHeldItemTooltip();
                swapping = true;
                swapToSlot(best);
                return;
            }
        }

        if (swapping) {
            restoreSlot();
        }
    }

    int findBestSlot(BlockState state) {
        if (mc.player == null || state == null) return -1;

        if (state.isOf(Blocks.COBWEB)) {
            int shears = findEfficiencyShearsSlot(5);
            if (shears != -1) return shears;
        }

        float bestSpeed = 1.0F;
        int best = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = slot;
            }
        }
        return best;
    }

    private int findEfficiencyShearsSlot(int thresholdParam) {
        int best = -1;
        int bestEfficiency = thresholdParam - 1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isOf(Items.SHEARS)) continue;
            int efficiency = getEfficiencyLevel(stack);
            if (efficiency > bestEfficiency) {
                bestEfficiency = efficiency;
                best = slot;
            }
        }
        return best;
    }

    private static int getEfficiencyLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        var world = net.minecraft.client.MinecraftClient.getInstance().world;
        if (world == null) return 0;
        return world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT)
                .getOptional(Enchantments.EFFICIENCY)
                .map(entry -> EnchantmentHelper.getLevel(entry, stack))
                .orElse(0);
    }

    private void restoreSlot() {
        int slot = oldSlot;
        if (slot < 0 || slot > 8) {
            oldSlot = -1;
            swapping = false;
            return;
        }
        swapToSlot(slot);
        visualSlot = slot;
        postRestoreTicks = 10;
        visualSlot = -1;
        suppressTicks = 6;
        suppressHeldItemTooltip();
        oldSlot = -1;
        swapping = false;
    }

    private void swapToSlot(int slot) {
        if (mc.player == null || slot < 0 || slot > 8) return;
        mc.player.getInventory().setSelectedSlot(slot);
    }

    /** Skycore suppressHeldItemTooltip: zero the overlay-message and held-item highlight timers. */
    private void suppressHeldItemTooltip() {
        try {
            if (mc.inGameHud != null) {
                realclient.mixin.InGameHudSuppressAccessor hud =
                        (realclient.mixin.InGameHudSuppressAccessor) (Object) mc.inGameHud;
                hud.setOverlayRemaining(0);
                hud.setHeldItemTooltipFade(0);
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean shouldSuppressHeldItemTooltip() {
        AutoTool tool = instance;
        return tool != null && tool.enable && (tool.suppressTicks > 0 || tool.postRestoreTicks > 0);
    }

    public static int getVisualSlot() {
        AutoTool tool = instance;
        return tool != null && tool.enable ? tool.visualSlot : -1;
    }
}
