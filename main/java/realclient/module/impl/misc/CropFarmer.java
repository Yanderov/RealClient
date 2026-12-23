package realclient.module.impl.misc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.RealClient;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.EventInput;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.chat.ClientChat;
import realclient.utils.rotation.RotationAngle;
import realclient.utils.rotation.impl.Rotation;
import realclient.utils.rotation.impl.URotations;
import realclient.utils.world.FarmSlots;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

@IModule(
        name = "CropFarmer",
        description = "Выращивает урожай и относит его в выбранные сундуки",
        category = Category.PVE,
        bind = -1
)
@Environment(EnvType.CLIENT)
public final class CropFarmer extends Module {
    private static final String RETURN_CUSTOM = "Своя команда";
    private final ModeSetting kultura = new ModeSetting("Культура", "Пшеница", "Пшеница", "Картошка", "Морковь", "Свекла");
    private final ModeSetting vozvraschenieNaUchastok = new ModeSetting(
            "Возвращение на участок", "/home", "/home", "/clanhome", RETURN_CUSTOM);
    private final BindSettings vybratHranilische = new BindSettings("Выбрать хранилище", -1);
    private final BooleanSetting delitsyaProgressom = new BooleanSetting("Делиться прогрессом", false);
    private final BooleanSetting invSell = new BooleanSetting("InvSell", false);
    private AutoSell invSellAutoSell;
    private boolean invSellPause;
    private boolean invSellEnabledSell;
    private int invSellStartTicks;
    private int invSellCooldownUntil;
    private final SliderSetting sphereCooldown = new SliderSetting("КД шара (сек)", 4.0, 0.0, 30.0, 0.5);
    private long lastSphereUseAt;
    private int sphereSneakTicks;
    private boolean storageKeyDown;
    private final List<BlockPos> poses3 = new ArrayList<>();
    private final List<BlockPos> poses2 = new ArrayList<>();
    private final Set<BlockPos> poses = new HashSet<>();
    private final Map<BlockPos, Integer> valueByPos = new HashMap<>();
    private final Map<UUID, Integer> valueByUuid = new HashMap<>();
    private BlockPos pos;
    private BlockPos pos3;
    private BlockPos vec;
    private UUID uuid;
    private int ticks;
    private int value6;
    private int ticks4 = -1;
    private int ticks3;
    private int value5;
    private int ticks5;
    private int value2;
    private int value3;
    private int value4 = -1;
    private int value;
    private int ticks6;
    private double VALUE_DOUBLE_MAX_VALUE = Double.MAX_VALUE;
    private int ticks2 = -1;
    private int selectedSlot = -1;
    private ItemStack stack = ItemStack.EMPTY;
    private boolean flag;
    private String text = "";
    private long lastTime;
    private BlockPos pos2;
    private boolean flag2;
    private int ticks7;
    private final Map<BlockPos, Integer> valueByPos2 = new HashMap<>();
    public String text2 = "home";

    public void strip(String string) {
        string = string.strip();

        while (string.startsWith("/")) {
            string = string.substring(1);
        }

        if (!string.isBlank()) {
            this.text2 = string;
            this.vozvraschenieNaUchastok.currentMode = RETURN_CUSTOM;
            this.vozvraschenieNaUchastok.index = this.vozvraschenieNaUchastok.modes.indexOf(RETURN_CUSTOM);
        }
    }

    public String getText3() {
        return this.vozvraschenieNaUchastok.is(RETURN_CUSTOM) ? this.text2 : this.vozvraschenieNaUchastok.get().substring(1);
    }

    private Block getBlock() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> Blocks.POTATOES;
            case "Морковь" -> Blocks.CARROTS;
            case "Свекла" -> Blocks.BEETROOTS;
            default -> Blocks.WHEAT;
        };
    }

    private Item getItem() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> Items.POTATO;
            case "Морковь" -> Items.CARROT;
            case "Свекла" -> Items.BEETROOT_SEEDS;
            default -> Items.WHEAT_SEEDS;
        };
    }

    private boolean isOf(ItemStack stack2) {
        return stack2.isOf(Items.WHEAT)
            || stack2.isOf(Items.WHEAT_SEEDS)
            || stack2.isOf(Items.POTATO)
            || stack2.isOf(Items.POISONOUS_POTATO)
            || stack2.isOf(Items.CARROT)
            || stack2.isOf(Items.BEETROOT)
            || stack2.isOf(Items.BEETROOT_SEEDS);
    }

    private boolean check() {
        int stack2 = this.getStack();

        for (int i = 0; i < 36; i++) {
            if (this.isValidStack(mc.player.getInventory().getStack(i), i, stack2)) {
                return true;
            }
        }

        return false;
    }

    private int getStack() {
        for (int i = 0; i < 36; i++) {
            ItemStack stack2 = mc.player.getInventory().getStack(i);
            if (stack2.isOf(this.getItem()) && FarmSlots.fortune(stack2) == 0) {
                return i;
            }
        }

        return -1;
    }

    private boolean isValidStack(ItemStack stack2, int value7, int stack3) {
        return FarmSlots.isValidFlag(this.isOf(stack2), FarmSlots.fortune(stack2), value7 == stack3);
    }

    public CropFarmer() {
        addSettings(kultura, vozvraschenieNaUchastok, vybratHranilische, delitsyaProgressom, invSell, sphereCooldown);
    }

    @EventInit
    public void onUpdate(EventUpdate tickEvent) {
        if (mc.player != null && mc.world != null && mc.interactionManager != null) {
            this.setSprinting();
        }
    }

    @EventInit
    public void onInput(EventInput inputEvent) {
        if (mc.player != null && mc.world != null) {
            this.jump(inputEvent);
        }
    }

    @EventInit
    public void onKeyPoll(EventUpdate event) {
        boolean down = this.vybratHranilische.isPressed();
        if (down && !this.storageKeyDown && mc.player != null && mc.world != null && mc.currentScreen == null) {
            this.toImmutable();
        }

        this.storageKeyDown = down;
    }

    /** InvSell bridge: true while farming is paused for an AutoSell session. */
    private boolean tickInvSellBridge() {
        if (!this.invSellPause) {
            if (!this.invSell.get() || this.ticks < this.invSellCooldownUntil
                    || mc.currentScreen != null || this.vec != null || this.ticks4 >= 0) {
                return false;
            }
            if (!this.inventoryFull()) {
                return false;
            }
            AutoSell sell = this.autoSellModule();
            if (sell == null) {
                this.invSellCooldownUntil = this.ticks + 200;
                ClientChat.info("CropFarmer", "InvSell: AutoSell module not found, continuing without selling");
                return false;
            }
            if (!sell.hasSellableItems() && !sell.isBusy()) {
                this.invSellCooldownUntil = this.ticks + 200;
                ClientChat.info("CropFarmer", "InvSell: nothing to sell (AutoSell selection is empty?)");
                return false;
            }
            this.startInvSell(sell);
            return true;
        }

        this.run2();
        AutoSell sell = this.invSellAutoSell;
        boolean unavailable = sell == null || !sell.enable;
        boolean done = !unavailable && !sell.hasSellableItems() && !sell.isBusy();
        boolean timedOut = this.ticks - this.invSellStartTicks > 1200;
        if (done || unavailable || timedOut) {
            this.endInvSell(unavailable ? "InvSell: AutoSell unavailable, resuming farming"
                    : timedOut ? "InvSell: sell timed out, resuming farming"
                    : "InvSell: inventory sold, resuming farming");
        }
        return true;
    }

    private void startInvSell(AutoSell sell) {
        this.invSellPause = true;
        this.invSellAutoSell = sell;
        this.invSellStartTicks = this.ticks;
        this.updateUuid();
        this.run2();
        this.invSellEnabledSell = !sell.enable;
        if (this.invSellEnabledSell) {
            sell.setState(true);
        }
        ClientChat.info("CropFarmer", "InvSell: inventory full, selling via AutoSell");
    }

    private void endInvSell(String message) {
        if (this.invSellEnabledSell && this.invSellAutoSell != null && this.invSellAutoSell.enable) {
            this.invSellAutoSell.setState(false);
        }
        boolean timedOut = message != null && message.contains("timed out");
        this.invSellPause = false;
        this.invSellAutoSell = null;
        this.invSellEnabledSell = false;
        this.invSellCooldownUntil = this.ticks + (timedOut ? 600 : 200);
        if (message != null) {
            ClientChat.info("CropFarmer", message);
        }
    }

    private boolean inventoryFull() {
        if (mc.player == null) {
            return false;
        }
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private AutoSell autoSellModule() {
        try {
            return RealClient.get != null && RealClient.get.manager != null
                    ? RealClient.get.manager.get(AutoSell.class) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void setSprinting() {
        this.ticks++;
        if (this.sphereSneakTicks > 0) {
            this.sphereSneakTicks--;
            if (this.sphereSneakTicks == 0 && mc.options != null) {
                mc.options.sneakKey.setPressed(false);
            }
        }
        this.flag2 = false;
        if (this.tickInvSellBridge()) {
            return;
        }
        if (this.isKeyPressed() && mc.currentScreen == null) {
            this.run2();
        } else {
            mc.player.setSprinting(false);
            this.valueByPos2.entrySet().removeIf(entry -> entry.getValue() <= this.ticks);
            if (this.value4 >= 0) {
                this.run2();
                if (this.ticks >= this.value4) {
                    mc.player.networkHandler.sendChatCommand(this.getText3());
                    this.value4 = -1;
                    this.value = this.ticks + 100;
                }
            } else if (this.ticks < this.value) {
                this.run2();
            } else if (this.ticks2 >= 0) {
                this.updateEntities();
            } else {
                this.valueByUuid.entrySet().removeIf(entry2 -> entry2.getValue() <= this.ticks);
                this.valueByPos.entrySet().removeIf(entry3 -> entry3.getValue() <= this.ticks);
                if (!this.text.equals(this.kultura.get())) {
                    this.text = this.kultura.get();
                    this.updateUuid();
                    this.valueByUuid.clear();
                }

                if (!this.poses3.isEmpty() && this.pos == null && this.pos3 == null) {
                    // Chest selected but no area corners yet: without this the harvest list stays
                    // empty and the module silently stands still ("выбрал сундук, а он не копает").
                    this.defaultArea();
                }

                if (this.poses3.isEmpty()) {
                    this.run2();
                } else if (this.vec != null && mc.currentScreen instanceof GenericContainerScreen) {
                    this.flag = true;
                    this.ticks4 = -1;
                    this.unload();
                } else {
                    if (this.flag) {
                        this.flag = false;
                        this.vec = null;
                    }

                    if (mc.currentScreen != null) {
                        this.run2();
                    } else {
                        if (this.ticks4 >= 0) {
                            this.run2();
                            if (this.ticks - this.ticks4 < 40) {
                                return;
                            }

                            this.ticks4 = -1;
                            this.value6 = this.ticks + 5;
                            if (++this.value2 >= 3) {
                                this.valueByPos.put(this.vec, this.ticks + 200);
                                this.vec = null;
                                this.value2 = 0;
                            }
                        }

                        if (!this.check() || FarmSlots.computeValue(Items.AIR) != -1 && this.vec == null) {
                            this.vec = null;
                            if (!this.poses2.isEmpty() && this.pos != null && this.pos3 != null) {
                                BlockPos pos4 = null;
                                boolean flag3 = false;
                                boolean flag4 = false;
                                double maxValue = Double.MAX_VALUE;
                                int slot = FarmSlots.getStack2(this.getItem());

                                for (BlockPos pos5 : this.poses2) {
                                    BlockState blockState = mc.world.getBlockState(pos5);
                                    if (!this.valueByPos2.containsKey(pos5)) {
                                        boolean flag5 = blockState.isOf(this.getBlock())
                                            && blockState.getBlock() instanceof CropBlock var11
                                            && var11.isMature(blockState);
                                        boolean flag6 = blockState.isOf(Blocks.FARMLAND) && mc.world.getBlockState(pos5.up()).isAir() && slot != -1;
                                        boolean flag7 = (
                                                blockState.isOf(Blocks.DIRT)
                                                    || blockState.isOf(Blocks.GRASS_BLOCK)
                                                    || blockState.isOf(Blocks.DIRT_PATH)
                                                    || blockState.isOf(Blocks.COARSE_DIRT)
                                                    || blockState.isOf(Blocks.ROOTED_DIRT)
                                            )
                                            && mc.world.getBlockState(pos5.up()).isAir();
                                        if ((flag5 || flag6 || flag7)
                                            && (
                                                !flag7
                                                    || FarmSlots.getItem(HoeItem.class) >= 0
                                                    || mc.player.getOffHandStack().getItem() instanceof HoeItem
                                                    || !IntStream.range(9, 36).noneMatch(slot2 -> mc.player.getInventory().getStack(slot2).getItem() instanceof HoeItem)
                                            )) {
                                            BlockPos vec2 = !flag5 && !flag7 ? pos5.up() : pos5;
                                            double squaredDistanceTo = mc.player.getEntityPos().squaredDistanceTo(Vec3d.ofCenter(vec2));
                                            if (squaredDistanceTo < maxValue) {
                                                maxValue = squaredDistanceTo;
                                                pos4 = vec2;
                                                flag3 = flag5;
                                                flag4 = flag7;
                                            }
                                        }
                                    }
                                }

                                if (pos4 != null) {
                                    this.updateUuid();
                                    if (flag3 && FarmSlots.check()) {
                                        this.run2();
                                    } else {
                                        BlockPos vec3 = !flag3 && !flag4 ? pos4.down() : pos4;
                                        FarmSlots.lookAt(vec3, 10);
                                        BlockHitResult outlineShape = this.getOutlineShape(vec3);
                                        if (outlineShape != null) {
                                            this.run2();
                                            if (this.ticks < this.ticks7) {
                                                return;
                                            }

                                            if (flag3) {
                                                mc.interactionManager.attackBlock(pos4, outlineShape.getSide());
                                                mc.player.swingHand(Hand.MAIN_HAND);
                                                this.ticks7 = this.ticks + 3;
                                                this.current(
                                                    5000L,
                                                    "Собираю " + this.getText(),
                                                    "Продолжаю сбор " + this.getText2(),
                                                    "Убираю созревший урожай: " + this.getText(),
                                                    "Выращиваю " + this.computeText(),
                                                    "Работаю на участке: " + this.kultura.get().toLowerCase(Locale.ROOT)
                                                );
                                            } else if (flag4) {
                                                this.updateItem(vec3, outlineShape);
                                            } else {
                                                this.select(pos4, slot);
                                            }
                                        } else {
                                            this.updateRotationManager(pos4);
                                        }
                                    }
                                } else {
                                    ItemEntity itemEntity = null;
                                    maxValue = Double.MAX_VALUE;

                                    for (Entity entity : mc.world.getEntities()) {
                                        if (entity instanceof ItemEntity var22
                                            && var22.isAlive()
                                            && this.isOf(var22.getStack())
                                            && !this.valueByUuid.containsKey(var22.getUuid())
                                            && this.isValidPos(var22.getBlockPos())) {
                                            double distanceSq = mc.player.getEntityPos().squaredDistanceTo(var22.getEntityPos());
                                            if (distanceSq < maxValue) {
                                                maxValue = distanceSq;
                                                itemEntity = var22;
                                            }
                                        }
                                    }

                                    if (itemEntity == null) {
                                        this.updateUuid();
                                        if (this.check()) {
                                            this.vec = this.poses3
                                                .stream()
                                                .filter(pos6 -> !this.poses.contains(pos6) && !this.valueByPos.containsKey(pos6))
                                                .findFirst()
                                                .orElse(null);
                                            if (this.vec != null) {
                                                this.updateBlockState();
                                                return;
                                            }
                                        }

                                        this.floorDiv();
                                    } else {
                                        if (!itemEntity.getUuid().equals(this.uuid)) {
                                            this.uuid = itemEntity.getUuid();
                                            this.value5 = this.ticks5 = this.ticks;
                                            this.VALUE_DOUBLE_MAX_VALUE = maxValue;
                                        } else if (maxValue < this.VALUE_DOUBLE_MAX_VALUE - 0.04) {
                                            this.ticks5 = this.ticks;
                                            this.VALUE_DOUBLE_MAX_VALUE = maxValue;
                                        }

                                        if (maxValue <= 4.0 && this.ticks - this.ticks5 >= 40) {
                                            this.ticks2 = this.ticks;
                                            // Sphere use (SphereHelper principle): the sphere triggers
                                            // from the OFFHAND while sneaking, so no swap is needed at
                                            // all. The old code raw-swapped the sphere into the main
                                            // hand with a bare clickSlot while moving (server rolled
                                            // it back) and then never used or sneaked with it.
                                            long nowMs = System.currentTimeMillis();
                                            long cooldownMs = (long) (this.sphereCooldown.get().doubleValue() * 1000.0);
                                            if (nowMs - this.lastSphereUseAt >= cooldownMs
                                                    && mc.player.getOffHandStack().isOf(Items.PLAYER_HEAD) && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
                                                this.lastSphereUseAt = nowMs;
                                                if (mc.options != null) {
                                                    mc.options.sneakKey.setPressed(true);
                                                }
                                                this.sphereSneakTicks = 6;
                                            }
                                        } else if (this.ticks - this.value5 < 120 && this.ticks - this.ticks5 < 60) {
                                            this.current(
                                                5000L,
                                                "Подбираю " + this.getText4(),
                                                "Подбираю оставшийся урожай: " + this.getText4(),
                                                "Забираю урожай: " + this.kultura.get().toLowerCase(Locale.ROOT)
                                            );
                                            if (maxValue < 0.25) {
                                                this.run2();
                                            } else {
                                                this.updateRotationManager(itemEntity.getBlockPos());
                                            }
                                        } else {
                                            this.valueByUuid.put(this.uuid, this.ticks + 600);
                                            this.updateUuid();
                                            this.run2();
                                            if (++this.value3 >= 3 && this.ticks >= this.ticks6 && mc.getNetworkHandler() != null) {
                                                mc.player.networkHandler.sendChatCommand("spawn");
                                                this.value4 = this.ticks + 20;
                                                this.ticks6 = this.ticks + 1200;
                                                this.value3 = 0;
                                            }
                                        }
                                    }
                                }
                            } else {
                                this.run2();
                            }
                        } else {
                            if (this.vec == null
                                || this.poses.contains(this.vec)
                                || !this.poses3.contains(this.vec)) {
                                this.vec = this.poses3
                                    .stream()
                                    .filter(pos7 -> !this.poses.contains(pos7) && !this.valueByPos.containsKey(pos7))
                                    .min(Comparator.comparingDouble(vec4 -> mc.player.getEntityPos().squaredDistanceTo(Vec3d.ofCenter(vec4))))
                                    .orElse(null);
                            }

                            if (this.vec == null) {
                                this.run2();
                                if (this.poses.containsAll(this.poses3)) {
                                    ClientChat.info("CropFarmer", "Storages are full. Free space and restart harvesting.");
                                    this.toggle();
                                }
                            } else {
                                this.updateBlockState();
                            }
                        }
                    }
                }
            }
        }
    }

    private void updateEntities() {
        ItemEntity itemEntity = null;

        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof ItemEntity var4 && var4.isAlive() && var4.getUuid().equals(this.uuid)) {
                itemEntity = var4;
                break;
            }
        }

        if (itemEntity != null && this.ticks - this.ticks2 < 40 && mc.currentScreen == null) {
            if (mc.player.getEntityPos().squaredDistanceTo(itemEntity.getEntityPos()) > 0.09) {
                this.updateRotationManager(itemEntity.getBlockPos());
            } else {
                this.run2();
            }
        } else {
            if (itemEntity != null) {
                this.valueByUuid.put(itemEntity.getUuid(), this.ticks + 600);
            }

            this.updateUuid();
            this.run2();
        }
    }

    private void setPressed() {
        this.ticks2 = -1;
        this.sphereSneakTicks = 0;
        FarmSlots.setPressed(mc.options.sneakKey);

        this.selectedSlot = -1;
        this.stack = ItemStack.EMPTY;
    }

    private void unload() {
        this.run2();
        ScreenHandler currentScreenHandler = mc.player.currentScreenHandler;
        int value7 = currentScreenHandler.slots.size() - 36;
        this.value2 = 0;
        if (!this.check()) {
            mc.player.closeHandledScreen();
            this.flag = false;
            this.vec = null;
        } else if (this.ticks >= this.ticks3) {
            for (int i = value7; i < currentScreenHandler.slots.size(); i++) {
                ItemStack stack2 = currentScreenHandler.getSlot(i).getStack();
                int value8 = FarmSlots.computeValue(i, value7);
                if (this.isValidStack(stack2, value8, this.getStack())) {
                    boolean flag3 = false;

                    for (int index = 0; index < value7; index++) {
                        Slot slot = currentScreenHandler.getSlot(index);
                        ItemStack stack3 = slot.getStack();
                        if (slot.canInsert(stack2)
                            && (stack3.isEmpty() || ItemStack.areItemsAndComponentsEqual(stack3, stack2) && stack3.getCount() < slot.getMaxItemCount(stack2))) {
                            flag3 = true;
                            break;
                        }
                    }

                    if (flag3) {
                        mc.interactionManager.clickSlot(currentScreenHandler.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
                        this.ticks3 = this.ticks + 5;
                        return;
                    }
                }
            }

            this.poses.add(this.vec);
            mc.player.closeHandledScreen();
            this.flag = false;
            this.vec = null;
        }
    }

    private BlockHitResult values(Vec3d start) {
        for (Direction direction : Direction.values()) {
            Vec3d vec2 = Vec3d.ofCenter(this.vec).add(direction.getOffsetX() * 0.49, direction.getOffsetY() * 0.49, direction.getOffsetZ() * 0.49);
            if (!(start.distanceTo(vec2) > mc.player.getBlockInteractionRange() - 0.1)) {
                BlockHitResult raycast = mc.world.raycast(new RaycastContext(start, vec2, ShapeType.OUTLINE, FluidHandling.NONE, mc.player));
                if (raycast.getType() == Type.BLOCK && raycast.getBlockPos().equals(this.vec)) {
                    return raycast;
                }
            }
        }

        return null;
    }

    private void updateBlockState() {
        if (!mc.world.getBlockState(this.vec).isOf(Blocks.CHEST) && !mc.world.getBlockState(this.vec).isOf(Blocks.TRAPPED_CHEST)) {
            this.poses3.remove(this.vec);
            this.vec = null;
        } else {
            BlockHitResult hitResult = this.values(mc.player.getEyePos());
            if (hitResult != null) {
                this.run2();
                FarmSlots.lookAt(this.vec, 10);
                if (this.ticks >= this.value6) {
                    mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hitResult);
                    mc.player.swingHand(Hand.MAIN_HAND);
                    this.ticks4 = this.ticks;
                    this.value6 = this.ticks + 10;
                }
            } else {
                this.current(2000L, "Переношу урожай в хранилище");
                BlockPos blockPos = mc.player.getBlockPos();
                java.util.ArrayDeque<net.minecraft.util.math.BlockPos> deque = new ArrayDeque();
                java.util.HashMap<net.minecraft.util.math.BlockPos, net.minecraft.util.math.BlockPos> map = new HashMap();
                deque.add(blockPos);
                map.put(blockPos, blockPos);
                BlockPos key = null;
                BlockPos pos4 = blockPos;
                double squaredDistance = blockPos.getSquaredDistance(this.vec);

                while (!deque.isEmpty() && map.size() < 700) {
                    BlockPos value7 = (BlockPos)deque.remove();
                    double squaredDistance2 = value7.getSquaredDistance(this.vec);
                    if (squaredDistance2 < squaredDistance) {
                        pos4 = value7;
                        squaredDistance = squaredDistance2;
                    }

                    Vec3d start = new Vec3d(value7.getX() + 0.5, mc.player.getEyeY(), value7.getZ() + 0.5);
                    if (this.values(start) != null) {
                        key = value7;
                        break;
                    }

                    for (Direction direction : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                        BlockPos key2 = value7.offset(direction);
                        if (!map.containsKey(key2)
                            && Math.abs(key2.getX() - blockPos.getX()) <= 12
                            && Math.abs(key2.getZ() - blockPos.getZ()) <= 12
                            && this.isSpaceEmpty(key2)) {
                            map.put(key2, value7);
                            deque.add(key2);
                        }
                    }
                }

                if (key == null && squaredDistance > 16.0 && !pos4.equals(blockPos)) {
                    key = pos4;
                }

                if (key == null) {
                    this.valueByPos.put(this.vec, this.ticks + 200);
                    this.vec = null;
                    this.run2();
                } else {
                    while (!((BlockPos)map.get(key)).equals(blockPos) && !key.equals(blockPos)) {
                        key = (BlockPos)map.get(key);
                    }

                    this.updateRotationManager(key);
                }
            }
        }
    }

    private boolean isSpaceEmpty(BlockPos pos4) {
        Box box = mc.player.getBoundingBox().offset(pos4.getX() + 0.5 - mc.player.getX(), 0.01, pos4.getZ() + 0.5 - mc.player.getZ());
        BlockPos pos5 = BlockPos.ofFloored(pos4.getX() + 0.5, mc.player.getY() - 0.15, pos4.getZ() + 0.5);
        return mc.world.isSpaceEmpty(mc.player, box) && !mc.world.getBlockState(pos5).getCollisionShape(mc.world, pos5).isEmpty();
    }

    private void select(BlockPos pos4, int slot) {
        slot = FarmSlots.computeValue2(this.getItem());
        if (slot >= 0) {
            FarmSlots.select(slot);
            ActionResult interactBlock = mc.interactionManager
                .interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(pos4.down()).add(0.0, 0.435, 0.0), Direction.UP, pos4.down(), false));
            mc.player.swingHand(Hand.MAIN_HAND);
            this.ticks7 = this.ticks + 3;
            if (!interactBlock.isAccepted()) {
                this.valueByPos2.put(pos4.down(), this.ticks + 20);
            }
        }
    }

    private BlockHitResult getOutlineShape(BlockPos pos4) {
        VoxelShape outlineShape = mc.world.getBlockState(pos4).getOutlineShape(mc.world, pos4);
        if (outlineShape.isEmpty()) {
            return null;
        } else {
            Vec3d vec2 = new Vec3d(pos4.getX() + 0.5, pos4.getY() + outlineShape.getBoundingBox().maxY - 0.001, pos4.getZ() + 0.5);
            if (mc.player.getEyePos().distanceTo(vec2) > mc.player.getBlockInteractionRange()) {
                return null;
            } else {
                BlockHitResult raycast = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), vec2, ShapeType.OUTLINE, FluidHandling.NONE, mc.player));
                return raycast.getType() == Type.BLOCK && raycast.getBlockPos().equals(pos4) ? raycast : null;
            }
        }
    }

    private void updateItem(BlockPos blockPos, BlockHitResult outlineShape) {
        // A hoe in the offhand tills directly, no hotbar swap needed.
        if (mc.player.getOffHandStack().getItem() instanceof HoeItem) {
            ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.OFF_HAND,
                    new BlockHitResult(outlineShape.getPos(), Direction.UP, blockPos, false));
            mc.player.swingHand(Hand.OFF_HAND);
            this.ticks7 = this.ticks + 3;
            if (!result.isAccepted()) {
                this.valueByPos2.put(blockPos, this.ticks + 20);
            }
            return;
        }
        int slot = FarmSlots.getStack();
        if (slot >= 0) {
            FarmSlots.select(slot);
            ActionResult interactBlock = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(outlineShape.getPos(), Direction.UP, blockPos, false));
            mc.player.swingHand(Hand.MAIN_HAND);
            this.ticks7 = this.ticks + 3;
            if (!interactBlock.isAccepted()) {
                this.valueByPos2.put(blockPos, this.ticks + 20);
            }
        }
    }

    private boolean isValidPos(BlockPos blockPos) {
        if (this.pos == null || this.pos3 == null) return true;
        return blockPos.getX() >= Math.min(this.pos.getX(), this.pos3.getX())
            && blockPos.getX() <= Math.max(this.pos.getX(), this.pos3.getX())
            && blockPos.getZ() >= Math.min(this.pos.getZ(), this.pos3.getZ())
            && blockPos.getZ() <= Math.max(this.pos.getZ(), this.pos3.getZ())
            && blockPos.getY() >= Math.min(this.pos.getY(), this.pos3.getY()) - 1
            && blockPos.getY() <= Math.max(this.pos.getY(), this.pos3.getY()) + 1;
    }

    private void updateRotationManager(BlockPos blockPos) {
        FarmSlots.lookAt(blockPos, 10);
        this.pos2 = blockPos;
    }

    private void run2() {
        this.pos2 = null;
    }

    private boolean isKeyPressed() {
        return FarmSlots.isPhysicallyDown(mc.options.forwardKey)
            || FarmSlots.isPhysicallyDown(mc.options.backKey)
            || FarmSlots.isPhysicallyDown(mc.options.leftKey)
            || FarmSlots.isPhysicallyDown(mc.options.rightKey);
    }

    private void jump(EventInput inputEvent) {
        boolean isKeyPressed = FarmSlots.isPhysicallyDown(mc.options.forwardKey);
        boolean isKeyPressed2 = FarmSlots.isPhysicallyDown(mc.options.backKey);
        boolean isKeyPressed3 = FarmSlots.isPhysicallyDown(mc.options.leftKey);
        boolean isKeyPressed4 = FarmSlots.isPhysicallyDown(mc.options.rightKey);
        if (!isKeyPressed && !isKeyPressed2 && !isKeyPressed3 && !isKeyPressed4) {
            inputEvent.setForward(0.0F);
            inputEvent.setStrafe(0.0F);
            // Respect the physical sneak key: zeroing it every tick made manual crouching impossible
            // while the module was enabled.
            boolean sneakHeld = FarmSlots.isPhysicallyDown(mc.options.sneakKey);
            inputEvent.setSneak(sneakHeld || this.flag2 || this.ticks2 >= 0);
            // Same for jump: forcing it off here made manual jumping impossible while enabled.
            inputEvent.setJump(FarmSlots.isPhysicallyDown(mc.options.jumpKey));
            if (this.pos2 != null && mc.currentScreen == null) {
                double x = this.pos2.getX() + 0.5 - mc.player.getX();
                double y = this.pos2.getZ() + 0.5 - mc.player.getZ();
                FarmSlots.MoveInput hypot = FarmSlots.hypot(x, y, mc.player.getYaw());
                inputEvent.setForward(hypot.forward());
                inputEvent.setStrafe(hypot.strafe());
            }
        } else {
            inputEvent.setForward((isKeyPressed ? 1 : 0) - (isKeyPressed2 ? 1 : 0));
            inputEvent.setStrafe((isKeyPressed3 ? 1 : 0) - (isKeyPressed4 ? 1 : 0));
        }
    }

    private void floorDiv() {
        if (this.pos == null || this.pos3 == null) {
            this.run2();
            return;
        }
        BlockPos pos4 = new BlockPos(
            Math.floorDiv(this.pos.getX() + this.pos3.getX(), 2),
            mc.player.getBlockY(),
            Math.floorDiv(this.pos.getZ() + this.pos3.getZ(), 2)
        );
        if (!this.isSpaceEmpty(pos4)) {
            final BlockPos searchCenter = pos4;
            pos4 = this.poses2
                .stream()
                .filter(this::isSpaceEmpty)
                .min(Comparator.comparingDouble(pos5 -> pos5.getSquaredDistance(searchCenter)))
                .orElse(pos4);
        }

        double value7 = pos4.getX() + 0.5 - mc.player.getX();
        double value8 = pos4.getZ() + 0.5 - mc.player.getZ();
        if (value7 * value7 + value8 * value8 > 0.16) {
            this.updateRotationManager(pos4);
        } else {
            this.run2();
            this.flag2 = true;
        }
    }

    private void updateUuid() {
        if ((this.ticks2 >= 0 || this.selectedSlot >= 0) && mc.player != null && mc.interactionManager != null) {
            this.setPressed();
        }

        this.uuid = null;
        this.VALUE_DOUBLE_MAX_VALUE = Double.MAX_VALUE;
    }

    private void toImmutable() {
        if (mc.crosshairTarget instanceof BlockHitResult var1) {
            BlockPos immutable = var1.getBlockPos().toImmutable();
            BlockState blockState = mc.world.getBlockState(immutable);
            if (blockState.isOf(Blocks.CHEST) || blockState.isOf(Blocks.TRAPPED_CHEST)) {
                this.poses.remove(immutable);
                this.valueByPos.remove(immutable);
                if (this.poses3.contains(immutable)) {
                    this.poses3.remove(immutable);
                    ClientChat.info("CropFarmer", "Storage excluded from route: " + immutable.toShortString());
                } else {
                    this.poses3.add(immutable);
                    ClientChat.info("CropFarmer", "Storage added to route: " + immutable.toShortString());
                }
            }
        }
    }

    public void run(BlockPos pos4) {
        this.pos = pos4;
        this.clear();
    }

    public void handlePos(BlockPos pos4) {
        this.pos3 = pos4;
        this.clear();
    }

    /** Falls back to a 32x32 area around the player when no corners were ever set. */
    private void defaultArea() {
        BlockPos playerPos = mc.player.getBlockPos();
        this.pos = playerPos.add(-16, -2, -16);
        this.pos3 = playerPos.add(16, 2, 16);
        this.clear();
        ClientChat.info("CropFarmer", "Plot not set — using a 32x32 area around you. Custom borders: .cropfarmer pos1/pos2 at the plot corners.");
    }

    private void clear() {
        this.poses2.clear();
        if (this.pos != null && this.pos3 != null) {
            long value7 = (Math.abs(this.pos.getX() - this.pos3.getX()) + 1L)
                * (Math.abs(this.pos.getY() - this.pos3.getY()) + 2L)
                * (Math.abs(this.pos.getZ() - this.pos3.getZ()) + 1L);
            if (value7 > 65536L) {
                ClientChat.info("CropFarmer", "Plot is too large: choose an area up to 65536 blocks.");
            } else {
                int minX = Math.min(this.pos.getX(), this.pos3.getX());
                int maxX = Math.max(this.pos.getX(), this.pos3.getX());
                int minZ = Math.min(this.pos.getZ(), this.pos3.getZ());
                int maxZ = Math.max(this.pos.getZ(), this.pos3.getZ());
                if (minX == maxX && minZ == maxZ) {
                    // Both corners in one spot (pos1 me + pos2 me): a 1x1 column contains no farm.
                    minX -= 16;
                    maxX += 16;
                    minZ -= 16;
                    maxZ += 16;
                    ClientChat.info("CropFarmer", "Both plot borders are at one point — expanded it to 32x32 around it.");
                }
                BlockPos start = new BlockPos(
                    minX,
                    Math.min(this.pos.getY(), this.pos3.getY()) - 1,
                    minZ
                );
                BlockPos end = new BlockPos(
                    maxX,
                    Math.max(this.pos.getY(), this.pos3.getY()),
                    maxZ
                );

                for (BlockPos pos4 : BlockPos.iterate(start, end)) {
                    this.poses2.add(pos4.toImmutable());
                }
            }
        }
    }

    public String getText() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> "картошку";
            case "Морковь" -> "морковь";
            case "Свекла" -> "свёклу";
            default -> "пшеницу";
        };
    }

    public String getText2() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> "картошки";
            case "Морковь" -> "моркови";
            case "Свекла" -> "свёклы";
            default -> "пшеницы";
        };
    }

    public String computeText() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> "картошечка";
            case "Морковь" -> "морковочка";
            case "Свекла" -> "свёколка";
            default -> "пшеничка";
        };
    }

    public String getText4() {
        String text3 = this.kultura.get();

        return switch (text3) {
            case "Картошка" -> "картошку";
            case "Морковь" -> "морковь";
            case "Свекла" -> "свёклу и семена свёклы";
            default -> "пшеницу и семена пшеницы";
        };
    }

    private void current(long value7, String... texts) {
        if (this.delitsyaProgressom.get() && System.currentTimeMillis() - this.lastTime > value7) {
            int value8 = texts.length == 1 ? 0 : ThreadLocalRandom.current().nextInt(texts.length);
            mc.getNetworkHandler().sendChatMessage(texts[value8]);
            this.lastTime = System.currentTimeMillis();
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.poses.clear();
        this.valueByPos.clear();
        this.valueByUuid.clear();
        this.updateUuid();
        this.valueByPos2.clear();
        this.ticks7 = this.ticks;
        this.pos2 = null;
        this.flag2 = false;
        this.vec = null;
        this.flag = false;
        this.ticks4 = -1;
        this.value6 = this.ticks3 = this.ticks;
        this.value2 = this.value3 = 0;
        this.value4 = -1;
        this.invSellPause = false;
        this.invSellAutoSell = null;
        this.invSellEnabledSell = false;
        this.invSellCooldownUntil = 0;
        this.value = this.ticks;
        this.ticks6 = this.ticks;
        if (mc.player != null && this.poses3.isEmpty()) {
            ClientChat.info("CropFarmer", "Select harvest chests with the storage key.");
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        this.sphereSneakTicks = 0;
        if (mc.options != null) {
            mc.options.sneakKey.setPressed(false);
        }
        if (mc.player != null) {
            FarmSlots.setPressed(mc.options.forwardKey);
            FarmSlots.setPressed(mc.options.jumpKey);
        }

        this.vec = null;
        this.flag = false;
        this.ticks4 = -1;
        this.updateUuid();
        FarmSlots.release();
        this.run2();
        this.flag2 = false;
        this.valueByPos2.clear();
        this.value4 = -1;
        if (this.invSellPause) {
            this.endInvSell(null);
        }
    }
}
