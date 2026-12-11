package vesence.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.utils.player.InventoryActionUtil;
import vesence.utils.swap.InventoryUtils;

/**
 * Automatically takes the best tool for the block being mined (ported from Dimasik's
 * AutoTool): while the attack key is held on a block, the fastest hotbar tool is selected;
 * "Обычный" selects locally, "Скрытый" only sends the slot packet. The previous slot is
 * restored after the attack key is released.
 */
@IModule(name = "AutoTool", description = "Автоматически берет в руку лучший инструмент для ломания блока", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTool extends Module {
    private final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный", "Скрытый");

    private int toolSlot = -1;
    private int prevSlot = -1;

    public AutoTool() {
        addSettings(new Setting[]{mode});
    }

    @Override
    public void onDisable() {
        if (this.prevSlot >= 0 && mc.player != null) {
            applySelect(this.prevSlot);
        }
        this.toolSlot = -1;
        this.prevSlot = -1;
        super.onDisable();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.options.attackKey.isPressed()) {
            if (mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == Type.BLOCK) {
                int best = findBestTool(mc.world.getBlockState(hit.getBlockPos()));
                if (this.prevSlot == -1) {
                    this.prevSlot = mc.player.getInventory().getSelectedSlot();
                }
                this.toolSlot = best;
                if (best >= 0) applySelect(best);
            }
        } else if (this.prevSlot != -1) {
            applySelect(this.prevSlot);
            this.prevSlot = -1;
            this.toolSlot = -1;
        }
    }

    private void applySelect(int slot) {
        if (mode.is("Обычный")) {
            InventoryActionUtil.selectSlot(slot);
        } else {
            InventoryUtils.selectSlotSilent(slot);
        }
    }

    private int findBestTool(BlockState state) {
        int best = -1;
        float bestSpeed = 1.0F;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            float speed = stack.getMiningSpeedMultiplier(state);
            if (speed > 1.0F && speed > bestSpeed) {
                bestSpeed = speed;
                best = slot;
            }
        }
        return best;
    }
}
