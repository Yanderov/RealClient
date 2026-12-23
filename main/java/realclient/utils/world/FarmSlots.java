package realclient.utils.world;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import realclient.utils.rotation.RotationAngle;
import realclient.utils.rotation.impl.Rotation;
import realclient.utils.rotation.impl.URotations;

/** Вспомогательные функции CropFarmer: выбор предметов в инвентаре, ввод и мягкий поворот к блоку (порт SlotSelector/InputDirection из zenith). */
@Environment(EnvType.CLIENT)
public final class FarmSlots {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static boolean rotated;

    private FarmSlots() {
    }

    public static int computeValue(Item item) {
        for (int i = 35; i >= 0; i--) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                return i;
            }
        }
        return -1;
    }

    public static int getItem(Class<? extends Item> type) {
        for (int i = 8; i >= 0; i--) {
            if (type.isInstance(mc.player.getInventory().getStack(i).getItem())) {
                return i;
            }
        }
        return -1;
    }

    /** Уровень «Удачи» на предмете: помечает «рабочие» инструменты, которые нельзя трогать как семена/урожай. */
    public static int fortune(ItemStack stack) {
        return mc.world != null && !stack.isEmpty()
                ? mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT)
                        .getOptional(Enchantments.FORTUNE)
                        .map(enchantment -> EnchantmentHelper.getLevel(enchantment, stack))
                        .orElse(0)
                : 0;
    }

    /** Достаёт из инвентаря предмет с «Удачей» в хотбар/руку. @return true, если ждём завершения обмена. */
    public static boolean check() {
        int slotId = -1;
        int best = 0;
        for (int i = 0; i < 36; i++) {
            int level = fortune(mc.player.getInventory().getStack(i));
            if (level > best) {
                slotId = i;
                best = level;
            }
        }
        if (slotId < 0) {
            return false;
        }
        if (slotId < 9) {
            select(slotId);
            return false;
        }
        int button = freeHotbarSlot();
        if (button >= 0 && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
            mc.interactionManager.clickSlot(0, slotId, button, SlotActionType.SWAP, mc.player);
            select(button);
            return true;
        }
        return true;
    }

    private static int freeHotbarSlot() {
        int selected = mc.player.getInventory().getSelectedSlot();
        for (int i = 0; i < 9; i++) {
            if (i != selected && mc.player.getInventory().getStack(i).isEmpty()) {
                return i;
            }
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (slot != selected
                    && fortune(stack) == 0
                    && !(stack.getItem() instanceof HoeItem)
                    && !stack.isOf(Items.PLAYER_HEAD)
                    && !stack.isOf(Items.TOTEM_OF_UNDYING)
                    && !stack.isOf(Items.WHEAT_SEEDS)
                    && !stack.isOf(Items.BEETROOT_SEEDS)
                    && !stack.isOf(Items.POTATO)
                    && !stack.isOf(Items.CARROT)) {
                return slot;
            }
        }
        // Hotbar full of protected items: fall back to any non-valuable slot (the displaced
        // item just moves to the hoe's inventory slot, nothing is lost), and ultimately to
        // the selected slot itself so the hoe always ends up usable.
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isOf(Items.PLAYER_HEAD) && !stack.isOf(Items.TOTEM_OF_UNDYING)) {
                return slot;
            }
        }
        return selected;
    }

    public static int getStack2(Item item) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(item) && fortune(stack) == 0) {
                return i;
            }
        }
        return -1;
    }

    public static int computeValue2(Item item) {
        return findInHotbarOrSwap(item, true);
    }

    private static int findInHotbarOrSwap(Item item, boolean plain) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(item) && (!plain || fortune(stack) == 0)) {
                return i;
            }
        }
        int slotId = plain ? getStack2(item) : computeValue(item);
        int button = freeHotbarSlot();
        if (slotId >= 0 && button >= 0 && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
            mc.interactionManager.clickSlot(0, slotId, button, SlotActionType.SWAP, mc.player);
            return -2;
        }
        return -1;
    }

    /** Слот мотыги в хотбаре (при необходимости переносит из инвентаря). */
    public static int getStack() {
        int hoe = getItem(HoeItem.class);
        if (hoe >= 0) {
            return hoe;
        }
        for (int i = 9; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof HoeItem) {
                return findInHotbarOrSwap(stack.getItem(), false);
            }
        }
        return -1;
    }

    public static void select(int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.interactionManager.syncSelectedSlot();
    }

    public static boolean isPhysicallyDown(KeyBinding key) {
        // A background bot must never read the main account's keyboard: while the main
        // player walks, CropFarmer would take its manual-override branch and freeze.
        // Instead, report the bot's own synthetic PlayerInput state.
        if (realclient.bots.BotContext.background()) {
            try {
                if (mc.player == null || mc.player.input == null) return false;
                net.minecraft.util.PlayerInput input = mc.player.input.playerInput;
                if (key == mc.options.forwardKey) return input.forward();
                if (key == mc.options.backKey) return input.backward();
                if (key == mc.options.leftKey) return input.left();
                if (key == mc.options.rightKey) return input.right();
                if (key == mc.options.jumpKey) return input.jump();
                if (key == mc.options.sneakKey) return input.sneak();
                if (key == mc.options.sprintKey) return input.sprint();
            } catch (Throwable ignored) {
            }
            return false;
        }
        InputUtil.Key bound = InputUtil.fromTranslationKey(key.getBoundKeyTranslationKey());
        return bound.getCategory() == InputUtil.Type.MOUSE
                ? GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), bound.getCode()) == 1
                : bound.getCode() >= 0 && InputUtil.isKeyPressed(mc.getWindow(), bound.getCode());
    }

    public static void setPressed(KeyBinding key) {
        key.setPressed(isPhysicallyDown(key));
    }

    /** Плавно разворачивает взгляд к центру блока (silent-ротация клиента). */
    public static void lookAt(BlockPos pos, int timeoutTicks) {
        Vec3d eye = mc.player.getEyePos();
        RotationAngle target = RotationAngle.lookAt(Vec3d.ofCenter(pos), eye);
        URotations.update(new Rotation(target.getYaw(), target.getPitch()), 70.0F, 50.0F, 180.0F, 180.0F, Math.max(1, timeoutTicks), 1, false);
        rotated = true;
    }

    public static void release() {
        if (rotated) {
            URotations.beginReset(180.0F, 180.0F);
            rotated = false;
        }
    }

    public static MoveInput hypot(double x, double y, float yawDegrees) {
        double hypot = Math.hypot(x, y);
        double rad = Math.toRadians(yawDegrees);
        if (hypot <= 0.15) {
            return new MoveInput(0.0F, 0.0F);
        }
        double x2 = (y * Math.cos(rad) - x * Math.sin(rad)) / hypot;
        double y2 = (x * Math.cos(rad) + y * Math.sin(rad)) / hypot;
        int octant = (int) Math.round(Math.atan2(y2, x2) / (Math.PI / 4));
        return new MoveInput(
                Math.abs(octant) < 2 ? 1.0F : (Math.abs(octant) > 2 ? -1.0F : 0.0F),
                octant > 0 && octant < 4 ? 1.0F : (octant < 0 && octant > -4 ? -1.0F : 0.0F));
    }

    public static int computeValue(int slot, int containerSize) {
        int value = slot - containerSize;
        return value < 27 ? value + 9 : value - 27;
    }

    public static boolean isValidFlag(boolean isCrop, int fortune, boolean flag) {
        return isCrop && fortune == 0 && !flag;
    }

    public record MoveInput(float forward, float strafe) {
    }
}
