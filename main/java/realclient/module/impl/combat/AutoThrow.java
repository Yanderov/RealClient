package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AttackAura;

/**
 * Dimasik AutoThrow port: throws a splash healing potion at the aura target that
 * is drinking a splash potion (or on bind). Compatible with AutoPotion: never
 * starts while AutoPotion is busy, and AutoPotion checks {@link #isBusy()} back.
 */
@IModule(name = "AutoThrow", description = "Автоматически бросает взрывное зелье исцеления", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoThrow extends Module {
    private static AutoThrow instance;

    private final ModeSetting mode = new ModeSetting("Режим", "Автоматический", "Автоматический", "По бинду");
    private final BindSettings button = new BindSettings("Кнопка", -1)
            .hidden(() -> !mode.is("По бинду"));
    private final SliderSetting healthTargets = new SliderSetting("Здоровье цели", 15.0, 1.0, 20.0, 0.5)
            .hidden(() -> !mode.is("Автоматический"));
    private final SliderSetting distance = new SliderSetting("Дистанция", 3.0, 1.0, 6.0, 0.1)
            .hidden(() -> !mode.is("Автоматический"));
    private Stage stage = Stage.IDLE;
    private int count = -1;
    private int total = -1;
    private int limit;
    private int ticks;
    private boolean enabled;
    private boolean active;
    private long timestamp;

    public AutoThrow() {
        instance = this;
        this.addSettings(mode, button, healthTargets, distance);
    }

    public static AutoThrow getInstance() {
        return instance;
    }

    public static boolean isBusy() {
        return instance != null && instance.enable && instance.stage != Stage.IDLE;
    }

    private int calculate() {
        for (int i = 0; i < 9; i++) {
            if (this.isValidItemStack(mc.player.getInventory().getStack(i))) {
                return i;
            }
        }
        for (int j = 9; j < 36; j++) {
            if (this.isValidItemStack(mc.player.getInventory().getStack(j))) {
                return j;
            }
        }
        return -1;
    }

    private void handle(boolean flag) {
        if (flag && this.isValid()) {
            if (this.active && this.count >= 9) {
                mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, this.count, 8, SlotActionType.SWAP, mc.player);
            }
            this.sendCount(this.total);
        }
        this.stage = Stage.IDLE;
        this.count = -1;
        this.total = -1;
        this.limit = 0;
        this.ticks = 0;
        this.enabled = false;
        this.active = false;
    }

    private void update(boolean flag) {
        if (this.isValid() && mc.currentScreen == null && this.stage == Stage.IDLE) {
            if (AutoPotion.isBusy()) {
                return;
            }
            int index = this.calculate();
            if (index < 0) {
                if (flag && mc.player != null) {
                    mc.player.sendMessage(Text.literal("В инвентаре нет взрывного зелья исцеления."), false);
                }
            } else {
                this.count = index;
                this.total = mc.player.getInventory().getSelectedSlot();
                this.enabled = index < 9;
                this.active = false;
                this.limit = 0;
                this.ticks = 0;
                this.stage = Stage.EQUIP;
            }
        }
    }

    private boolean isValid() {
        return mc.player != null && mc.world != null && mc.interactionManager != null && mc.getNetworkHandler() != null;
    }

    private void select() {
        if (!this.isValidItemStack(mc.player.getMainHandStack())) {
            this.handle(true);
        } else {
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            this.timestamp = System.nanoTime();
            this.limit = 1;
            this.stage = Stage.RESTORE;
        }
    }

    private void tick() {
        if (!this.active) {
            this.sendCount(this.total);
            this.handle(false);
        } else {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, this.count, 8, SlotActionType.SWAP, mc.player);
            this.active = false;
            this.sendCount(this.total);
            this.handle(false);
        }
    }

    private boolean isValidItemStack(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isOf(Items.SPLASH_POTION) && this.isStackValid(stack);
    }

    private boolean isValidLiving(LivingEntity entity) {
        return entity.isUsingItem() && entity.getItemUseTime() >= 10 && !entity.getActiveItem().isOf(Items.SPLASH_POTION) && this.isStackValid(entity.getActiveItem());
    }

    private void handle() {
        if (this.enabled) {
            this.sendCount(this.count);
            this.limit = 1;
            this.stage = Stage.THROW;
        } else {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, this.count, 8, SlotActionType.SWAP, mc.player);
            this.active = true;
            this.sendCount(8);
            this.limit = 1;
            this.stage = Stage.THROW;
        }
    }

    private void sendCount(int index) {
        if (index >= 0 && index <= 8 && mc.player.getInventory().getSelectedSlot() != index) {
            mc.player.getInventory().setSelectedSlot(index);
            if (mc.player.networkHandler != null) {
                mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(index));
            }
        }
    }

    @Override
    public void onEnable() {
        this.timestamp = 0L;
        this.handle(false);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.handle(true);
        super.onDisable();
    }

    private boolean isStackValid(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            PotionContentsComponent potionContents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potionContents == null) {
                return false;
            }
            for (StatusEffectInstance mobEffectInstance : potionContents.getEffects()) {
                if (mobEffectInstance.getEffectType().equals(StatusEffects.INSTANT_HEALTH)) {
                    return true;
                }
            }
            return false;
        } else {
            return false;
        }
    }

    private void refresh() {
        if (++this.ticks > 60 || mc.player.isDead()) {
            this.handle(true);
        } else if (this.limit > 0) {
            this.limit--;
        } else {
            switch (this.stage) {
                case EQUIP:
                    this.handle();
                    break;
                case THROW:
                    this.select();
                    break;
                case RESTORE:
                    this.tick();
            }
        }
    }

    private boolean isEntityValid(LivingEntity entity) {
        Vec3d vec = mc.player.getEyePos();
        Vec3d otherVec = vec.add(mc.player.getRotationVec(1.0F).multiply(this.distance.get() + 1.0));
        Box box = entity.getBoundingBox().expand(0.15);
        return box.contains(vec) || box.raycast(vec, otherVec).isPresent();
    }

    @EventInit
    public void onPlayerTickEvent(EventUpdate event) {
        if (mode.is("По бинду") && button.isPressed() && mc.currentScreen == null && this.stage == Stage.IDLE) {
            this.update(true);
        }
        if (!this.isValid()) {
            this.handle(false);
        } else if (this.stage != Stage.IDLE) {
            this.refresh();
        } else if (mode.is("Автоматический") && mc.currentScreen == null && System.nanoTime() - this.timestamp >= 5000000000L) {
            AttackAura aura = AttackAura.getInstance();
            LivingEntity entity = aura == null ? null : aura.getTarget();
            if (entity instanceof PlayerEntity
                && entity.isAlive()
                && this.isValidLiving(entity)
                && !(entity.getHealth() + entity.getAbsorptionAmount() >= this.healthTargets.get())
                && !(mc.player.distanceTo(entity) > this.distance.get())
                && this.isEntityValid(entity)) {
                this.update(false);
            }
        }
    }

    private enum Stage {
        IDLE,
        EQUIP,
        THROW,
        RESTORE
    }
}
