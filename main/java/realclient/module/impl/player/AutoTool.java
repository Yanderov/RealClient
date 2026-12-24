package realclient.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import realclient.event.EventInit;
import realclient.event.impl.BlockBreakingEvent;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.ModeSetting;

/**
 * AutoTool (Dimasik port): Режим Обычный/Скрытый. While breaking, selects the
 * hotbar item with the highest mining speed for the targeted block and returns
 * to the previous slot afterwards; in Скрытый mode the held-item tooltip is
 * suppressed (kept in sync with the pre-existing Skycore statics used by mixins).
 */
@IModule(name = "AutoTool", description = "Автоматически берет в руку лучший инструмент для ломания блока", category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoTool extends Module {
    private static AutoTool instance;

    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный", "Скрытый");
    private int savedSlot = -1;
    private int appliedSlot = -1;
    private Object owner;
    private boolean hiddenActive;
    private boolean running;
    private int suppressTicks;
    private int visualSlot = -1;

    public AutoTool() {
        instance = this;
        this.addSettings(mode);
    }

    public static AutoTool getInstance() {
        return instance;
    }

    public boolean isRunning() {
        return this.running;
    }

    public boolean isValid() {
        if (mc.player != null && mc.world != null) {
            this.running = true;
            return true;
        }
        return false;
    }

    public static boolean shouldSuppressHeldItemTooltip() {
        AutoTool tool = instance;
        return tool != null && tool.enable && tool.suppressTicks > 0;
    }

    public static int getVisualSlot() {
        AutoTool tool = instance;
        return tool != null && tool.enable ? tool.visualSlot : -1;
    }

    private boolean isReady() {
        return mc.player != null && mc.world != null && mc.player.isAlive()
            && mc.currentScreen == null && !mc.player.isUsingItem()
            && mc.options.attackKey.isPressed();
    }

    private void refresh() {
        this.savedSlot = -1;
        this.appliedSlot = -1;
        this.owner = null;
        this.hiddenActive = false;
    }

    private void select() {
        if (this.savedSlot != -1 && mc.player != null && this.owner == mc.player
            && mc.player.getInventory().getSelectedSlot() == this.appliedSlot) {
            mc.player.getInventory().setSelectedSlot(this.savedSlot);
            if (this.hiddenActive) {
                this.suppressTicks = 6;
                suppressHeldItemTooltip();
            }
        }
        refresh();
    }

    /** Best hotbar slot for breaking the given block state, or -1. */
    int findBestSlot(BlockState state) {
        if (mc.player == null || state == null || state.isAir()) return -1;
        int best = -1;
        float bestSpeed = 1.0F;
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

    public void handleBlockState(BlockState state) {
        if (this.running && mc.player != null) selectBlockState(state);
    }

    private void selectBlockState(BlockState state) {
        if (this.owner != mc.player || (this.appliedSlot != -1 && mc.player.getInventory().getSelectedSlot() != this.appliedSlot)) {
            refresh();
        }
        if (this.savedSlot != -1 && this.hiddenActive != this.mode.is("Скрытый")) {
            select();
        }
        if (state != null && !state.isAir()) {
            int best = findBestSlot(state);
            if (best < 0) {
                select();
            } else {
                int selected = mc.player.getInventory().getSelectedSlot();
                if (this.savedSlot == -1) {
                    if (best == selected) return;
                    this.savedSlot = selected;
                    this.owner = mc.player;
                    this.hiddenActive = this.mode.is("Скрытый");
                }
                mc.player.getInventory().setSelectedSlot(best);
                this.appliedSlot = best;
                if (this.hiddenActive) {
                    this.suppressTicks = 4;
                    suppressHeldItemTooltip();
                }
            }
        }
    }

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

    @EventInit
    public void onBlockBreak(BlockBreakingEvent event) {
        if (mc.world == null) return;
        BlockState state = mc.world.getBlockState(event.getBlockPos());
        if (this.running || this.isReady()) selectBlockState(state);
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (this.suppressTicks > 0) {
            this.suppressTicks--;
            suppressHeldItemTooltip();
        }
        this.running = false;
        if (this.savedSlot != -1) {
            if (!this.isReady() || !(mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK)) {
                select();
            } else if (mc.crosshairTarget instanceof BlockHitResult blockHit) {
                selectBlockState(mc.world.getBlockState(hit.getBlockPos()));
            }
        } else if (this.isReady() && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            this.running = true;
            selectBlockState(mc.world.getBlockState(hit.getBlockPos()));
        }
    }

    public void tick() {
        if (this.running) {
            this.running = false;
            select();
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.running = false;
        select();
        refresh();
        this.suppressTicks = 0;
        this.visualSlot = -1;
        super.onDisable();
    }
}
