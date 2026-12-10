package vesence.module.impl.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.PlayerScreenHandler;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.lifecycle.ClientTickEvent;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.utils.chat.ClientChat;
import vesence.utils.other.StopWatch;
import vesence.utils.rotation.RotationAngle;
import vesence.utils.rotation.impl.Rotation;
import vesence.utils.rotation.impl.URotations;
import vesence.utils.world.ZRaycast;

@IModule(
        name = "AutoBrew",
        description = "Автоматически варит зелья: берёт ресурсы из сундуков, загружает варочные стойки и складывает результат",
        category = Category.PVE,
        bind = -1
)
@Environment(EnvType.CLIENT)
public final class AutoBrew extends Module {
    private static final long VALUE_50 = 50L;
    private static final long VALUE_75 = 75L;
    private static final long VALUE_20000 = 20000L;
    private static final long VALUE_1500 = 1500L;
    private static final int VALUE_5 = 5;
    private static final int VALUE_3 = 3;
    private static final int VALUE_4 = 4;
    private static final int[] VALUES = new int[]{0, 1, 2};
    private final ModeSetting potion = new ModeSetting("Зелье", BrewTarget.FIRE_RESISTANCE.text,
            BrewTarget.FIRE_RESISTANCE.text, BrewTarget.INVISIBILITY.text, BrewTarget.STRENGTH.text,
            BrewTarget.SPEED.text, BrewTarget.JUMP_BOOST.text);
    private final StopWatch stopWatch = new StopWatch();
    private final List<BlockPos> poses = new ArrayList<>();
    private final List<BlockPos> poses2 = new ArrayList<>();
    private List<Item> items = List.of();
    private Map<Item, Integer> valueByItem = Map.of();
    private AutoBrew.Phase phase = AutoBrew.Phase.IDLE;
    private RotationAngle hypot;
    private BlockPos pos;
    private BlockPos removeFirst;
    private int stack;
    private int min;
    private int value2;
    private int value3;
    private int value4;
    private int value5;
    private int value = -1;
    private int slotId = -1;
    private AutoBrew.TransferPhase transferPhase = AutoBrew.TransferPhase.IDLE;
    private boolean flag;
    private boolean flag2;
    private boolean rotating;
    private AutoBrew.StandPhase standPhase = AutoBrew.StandPhase.SETUP;

    public AutoBrew() {
        addSettings(potion);
    }

    @Override
    public void onEnable() {
        if (mc.player != null && mc.player.networkHandler != null) {
            this.items = this.getItems();
            this.valueByItem = this.computeValueByItem(this.items);
            this.stack = 0;
            this.min = 0;
            this.value2 = 0;
            this.value3 = 0;
            this.value4 = 0;
            this.value5 = 0;
            this.updateSlotId();
            this.flag = false;
            this.flag2 = false;
            this.standPhase = AutoBrew.StandPhase.SETUP;
            this.pos = null;
            this.removeFirst = null;
            this.hypot = null;
            this.poses.clear();
            this.poses2.clear();
            this.updateStack2();
            this.stopWatch.reset();
            super.onEnable();
        } else {
            this.enable = false;
        }
    }

    @Override
    public void onDisable() {
        this.phase = AutoBrew.Phase.IDLE;
        this.hypot = null;
        this.pos = null;
        this.removeFirst = null;
        this.poses.clear();
        this.poses2.clear();
        this.min = 0;
        this.value2 = 0;
        this.standPhase = AutoBrew.StandPhase.SETUP;
        super.onDisable();
    }

    @EventInit
    public void onClientTick(ClientTickEvent clientTickEvent) {
        if (this.hypot != null && mc.player != null) {
            URotations.update(new Rotation(this.hypot.getYaw(), this.hypot.getPitch()), 70.0F, 50.0F, 180.0F, 180.0F, 2, 5, false);
            this.rotating = true;
        } else if (this.rotating) {
            URotations.beginReset(180.0F, 180.0F);
            this.rotating = false;
        }
    }

    @EventInit
    public void onUpdate(EventUpdate tickEvent) {
        if (mc.player != null && mc.world != null && mc.interactionManager != null) {
            switch (this.phase) {
                case IDLE:
                default:
                    break;
                case SCAN_CHESTS:
                    this.setToggled2();
                    break;
                case OPEN_CHEST:
                    this.run2();
                    break;
                case LOOT_CHEST:
                    this.reset4();
                    break;
                case SCAN_OUTPUT_CHESTS:
                    this.removeFirst();
                    break;
                case OPEN_OUTPUT_CHEST:
                    this.run4();
                    break;
                case STORE_RESULTS:
                    this.updateRemoveFirst();
                    break;
                case SCAN_STANDS:
                    this.clear2();
                    break;
                case OPEN_STAND:
                    this.updateHypot();
                    break;
                case LOAD_BOTTLES:
                    this.updateCursorStack5();
                    break;
                case LOAD_FUEL:
                    this.updateCursorStack3();
                    break;
                case LOAD_INGREDIENT:
                    this.run();
                    break;
                case WAIT_PHASE_DELAY:
                    this.run3();
                    break;
                case TAKE_RESULT:
                    this.updateStack();
            }
        } else {
            this.stopModule();
        }
    }

    private void stopModule() {
        if (this.enable) {
            this.toggle();
        }
    }

    private void closeScreen() {
        if (mc.player.currentScreenHandler instanceof PlayerScreenHandler) {
            mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(mc.player.currentScreenHandler.syncId));
        } else {
            mc.player.closeHandledScreen();
        }
    }

    private void clickSlot(int syncId, int slotId, int button, SlotActionType actionType, boolean predict) {
        mc.interactionManager.clickSlot(syncId, slotId, button, actionType, mc.player);
        if (predict) {
            mc.player.currentScreenHandler.onSlotClick(slotId, button, actionType, mc.player);
        }
    }

    private List<BlockPos> nearbyPoses(BlockPos center, int radius, int height) {
        List<BlockPos> list = new ArrayList<>();
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                for (int y = center.getY() - height; y <= center.getY() + height; y++) {
                    list.add(new BlockPos(x, y, z));
                }
            }
        }
        return list;
    }

    private void interactBlock(BlockHitResult hitResult, Hand hand) {
        if (mc.interactionManager.interactBlock(mc.player, hand, hitResult).isAccepted()) {
            mc.player.swingHand(hand);
        }
    }

    private void updateStack2() {
        this.stack = this.entrySet();
        int value6 = this.stack * 3;
        if (this.stack <= 0) {
            if (!this.flag) {
                this.flag = true;
                this.flag2 = false;
                this.phase = AutoBrew.Phase.SCAN_CHESTS;
            } else {
                this.updateName();
                this.stopModule();
            }
        } else {
            ClientChat.info("AutoBrew", "Resources enough for " + value6 + " potions (" + this.stack + " brewing)");
            this.phase = AutoBrew.Phase.SCAN_STANDS;
        }
    }

    private void updateCursorStack7() {
        this.updateCursorStack();
        this.stopModule();
    }

    private void reset3() {
        this.phase = AutoBrew.Phase.OPEN_STAND;
        this.stopWatch.reset();
    }

    private void updateCursorStack() {
        ScreenHandler currentScreenHandler = mc.player.currentScreenHandler;
        if (currentScreenHandler != null && !currentScreenHandler.getCursorStack().isEmpty()) {
            this.handleHandler(currentScreenHandler);
            if (!currentScreenHandler.getCursorStack().isEmpty()) {
                return;
            }
        }

        this.closeScreen();
    }

    private int entrySet() {
        int min2 = this.getStack() / 3;

        for (Entry entry : this.valueByItem.entrySet()) {
            min2 = Math.min(min2, this.computeValue((Item)entry.getKey()) / (Integer)entry.getValue());
        }

        return min2;
    }

    private List<Item> getItems() {
        return BrewTarget.computeBrewTarget(potion.get()).getAll();
    }

    private Map<Item, Integer> computeValueByItem(List<Item> items2) {
        java.util.LinkedHashMap<net.minecraft.item.Item, java.lang.Integer> map = new LinkedHashMap();
        this.handleValueByItem(map, Items.BLAZE_POWDER, 1);

        for (Item key : items2) {
            this.handleValueByItem(map, key, 1);
        }

        return map;
    }

    private void handleValueByItem(Map<Item, Integer> valueByItem2, Item key, int value6) {
        valueByItem2.put(key, valueByItem2.getOrDefault(key, 0) + value6);
    }

    private void updateName() {
        java.util.ArrayList<java.lang.String> list = new ArrayList();
        int stack2 = this.getStack();
        if (stack2 < 3) {
            list.add(Items.POTION.getName().getString() + " " + stack2 + "/3");
        }

        for (Entry entry : this.valueByItem.entrySet()) {
            int value6 = this.computeValue((Item)entry.getKey());
            int value7 = (Integer)entry.getValue();
            if (value6 < value7) {
                list.add(((Item)entry.getKey()).getName().getString() + " " + value6 + "/" + value7);
            }
        }

        String text = potion.get();
        if (list.isEmpty()) {
            ClientChat.info("AutoBrew", "For potion " + text + " resources are enough");
        } else {
            ClientChat.warning("AutoBrew", "Для зелья " + text + " не хватает: " + String.join(", ", list));
        }
    }

    private void setToggled2() {
        this.clear();
        if (this.poses2.isEmpty()) {
            this.updateName();
            this.stopModule();
        } else {
            this.updateCursorStack6();
        }
    }

    private void updateCursorStack6() {
        if (this.poses2.isEmpty()) {
            this.updateCursorStack();
            if (!this.flag2) {
                this.updateName();
                this.stopModule();
            } else {
                this.updateStack2();
            }
        } else {
            this.removeFirst = this.poses2.removeFirst();
            this.phase = AutoBrew.Phase.OPEN_CHEST;
            this.stopWatch.reset();
        }
    }

    private void run2() {
        this.reset(AutoBrew.Phase.LOOT_CHEST, this::updateCursorStack6);
    }

    private void reset4() {
        GenericContainerScreenHandler genericContainerScreenHandler = this.getGenericContainerScreenHandler();
        if (genericContainerScreenHandler == null) {
            this.run2();
        } else if (this.stopWatch.finished(50L)) {
            Slot inventory = this.getInventory(genericContainerScreenHandler);
            if (inventory == null) {
                this.updateCursorStack();
                this.removeFirst = null;
                this.updateCursorStack6();
            } else if (!this.isValidStack2(inventory.getStack())) {
                this.updateCursorStack();
                this.removeFirst = null;
                this.updateCursorStack6();
            } else {
                this.clickSlot(genericContainerScreenHandler.syncId, inventory.id, 0, SlotActionType.QUICK_MOVE, false);
                this.flag2 = true;
                this.stopWatch.reset();
            }
        }
    }

    private Slot getInventory(GenericContainerScreenHandler genericContainerScreenHandler) {
        int size = genericContainerScreenHandler.getInventory().size();

        for (int i = 0; i < size; i++) {
            Slot slot = genericContainerScreenHandler.getSlot(i);
            if (this.isValidStack3(slot.getStack())) {
                return slot;
            }
        }

        return null;
    }

    private boolean isValidStack3(ItemStack stack2) {
        return this.check(stack2) || this.valueByItem.containsKey(stack2.getItem());
    }

    private boolean isValidStack2(ItemStack otherStack) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack2 = mc.player.getInventory().getStack(i);
            if (stack2.isEmpty() || this.isValidStack4(stack2, otherStack) && stack2.getCount() < stack2.getMaxCount()) {
                return true;
            }
        }

        return false;
    }

    private void removeFirst() {
        this.clear();
        this.removeFirst2();
    }

    private void clear() {
        this.poses2.clear();

        for (BlockPos pos2 : this.nearbyPoses(mc.player.getBlockPos(), 5, 3)) {
            BlockPos immutable = pos2.toImmutable();
            if (this.isOf(mc.world.getBlockState(immutable)) && this.getBlockState(immutable) != null) {
                this.poses2.add(immutable);
            }
        }

        this.poses2.sort(Comparator.comparingDouble(pos3 -> pos3.toCenterPos().squaredDistanceTo(mc.player.getEyePos())));
    }

    private void removeFirst2() {
        if (this.poses2.isEmpty()) {
            this.updateCursorStack4();
        } else {
            this.removeFirst = this.poses2.removeFirst();
            this.phase = AutoBrew.Phase.OPEN_OUTPUT_CHEST;
            this.stopWatch.reset();
        }
    }

    private void run4() {
        this.reset(AutoBrew.Phase.STORE_RESULTS, this::removeFirst2);
    }

    private void reset(AutoBrew.Phase phase2, Runnable action) {
        if (this.removeFirst == null) {
            action.run();
        } else if (mc.player.currentScreenHandler instanceof GenericContainerScreenHandler) {
            this.phase = phase2;
            this.hypot = null;
            this.stopWatch.reset();
        } else if (this.stopWatch.finished(1500L)) {
            this.removeFirst = null;
            action.run();
        } else {
            BlockHitResult blockState = this.getBlockState(this.removeFirst);
            if (blockState == null) {
                this.removeFirst = null;
                action.run();
            } else {
                this.hypot = RotationAngle.lookAt(blockState.getPos(), mc.player.getEyePos());
                if (this.isValidPos(this.removeFirst) && this.stopWatch.finished(50L)) {
                    this.interactBlock(blockState, Hand.MAIN_HAND);
                    this.stopWatch.reset();
                }
            }
        }
    }

    private void updateRemoveFirst() {
        GenericContainerScreenHandler genericContainerScreenHandler = this.getGenericContainerScreenHandler();
        if (genericContainerScreenHandler == null) {
            this.run4();
        } else if (this.stopWatch.finished(50L)) {
            Slot slot = this.computeSlot(genericContainerScreenHandler, this::isValidStack);
            if (slot == null) {
                this.updateCursorStack();
                this.updateCursorStack4();
            } else if (!this.isValidGenericContainerScreenHandler(genericContainerScreenHandler, slot.getStack())) {
                this.updateCursorStack();
                this.removeFirst = null;
                this.removeFirst2();
            } else {
                this.clickSlot(genericContainerScreenHandler.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, false);
                this.stopWatch.reset();
            }
        }
    }

    private boolean isValidGenericContainerScreenHandler(GenericContainerScreenHandler genericContainerScreenHandler, ItemStack otherStack) {
        int size = genericContainerScreenHandler.getInventory().size();

        for (int i = 0; i < size; i++) {
            ItemStack stack2 = genericContainerScreenHandler.getSlot(i).getStack();
            if (stack2.isEmpty() || this.isValidStack4(stack2, otherStack) && stack2.getCount() < stack2.getMaxCount()) {
                return true;
            }
        }

        return false;
    }

    private void updateCursorStack4() {
        this.updateCursorStack();
        this.removeFirst = null;
        if (this.stack <= 0) {
            ClientChat.info("AutoBrew", "Auto-brewing finished");
            this.stopModule();
        } else {
            this.updateMin();
        }
    }

    private void clear2() {
        this.poses.clear();

        for (BlockPos pos2 : this.nearbyPoses(mc.player.getBlockPos(), 5, 3)) {
            BlockPos immutable = pos2.toImmutable();
            if (mc.world.getBlockState(immutable).isOf(Blocks.BREWING_STAND) && this.getBlockState(immutable) != null) {
                this.poses.add(immutable);
            }
        }

        this.poses.sort(Comparator.comparingDouble(pos3 -> pos3.toCenterPos().squaredDistanceTo(mc.player.getEyePos())));
        if (this.poses.isEmpty()) {
            ClientChat.warning("AutoBrew", "Рядом нет доступных зельеварок");
            this.stopModule();
        } else {
            this.updateMin();
        }
    }

    private void updateMin() {
        this.min = Math.min(this.stack, this.poses.size());
        this.value2 = 0;
        this.value3 = 0;
        this.standPhase = AutoBrew.StandPhase.SETUP;
        this.reset2();
    }

    private void reset2() {
        if (this.value2 >= this.min) {
            this.updateCursorStack8();
        } else {
            this.pos = this.poses.get(this.value2);
            this.value4 = 0;
            this.value5 = 0;
            this.updateSlotId();
            this.phase = AutoBrew.Phase.OPEN_STAND;
            this.stopWatch.reset();
        }
    }

    private void updateCursorStack2() {
        this.updateCursorStack();
        this.value2++;
        this.reset2();
    }

    private void updateCursorStack8() {
        this.updateCursorStack();
        this.value2 = 0;
        this.updateSlotId();
        if (this.standPhase == AutoBrew.StandPhase.SETUP) {
            this.standPhase = AutoBrew.StandPhase.INGREDIENT_WAIT;
            this.pos = null;
            this.phase = AutoBrew.Phase.WAIT_PHASE_DELAY;
            this.stopWatch.reset();
        } else if (this.standPhase == AutoBrew.StandPhase.INGREDIENT_LOAD) {
            this.standPhase = AutoBrew.StandPhase.INGREDIENT_WAIT;
            this.pos = null;
            this.phase = AutoBrew.Phase.WAIT_PHASE_DELAY;
            this.stopWatch.reset();
        } else {
            this.stack = this.stack - this.min;
            this.phase = AutoBrew.Phase.SCAN_OUTPUT_CHESTS;
            this.stopWatch.reset();
        }
    }

    private void updateHypot() {
        if (this.pos == null) {
            this.phase = AutoBrew.Phase.SCAN_STANDS;
        } else if (mc.player.currentScreenHandler instanceof BrewingStandScreenHandler) {
            this.phase = switch (this.standPhase) {
                case SETUP -> AutoBrew.Phase.LOAD_BOTTLES;
                case INGREDIENT_LOAD -> AutoBrew.Phase.LOAD_INGREDIENT;
                case INGREDIENT_WAIT -> AutoBrew.Phase.LOAD_INGREDIENT;
                case COLLECT -> AutoBrew.Phase.TAKE_RESULT;
            };
            this.value4 = 0;
            this.stopWatch.reset();
            this.hypot = null;
        } else if (this.stopWatch.finished(1500L)) {
            this.pos = null;
            this.phase = AutoBrew.Phase.SCAN_STANDS;
            this.hypot = null;
        } else {
            BlockHitResult blockState = this.getBlockState(this.pos);
            if (blockState == null) {
                this.pos = null;
                this.phase = AutoBrew.Phase.SCAN_STANDS;
                this.hypot = null;
            } else {
                this.hypot = RotationAngle.lookAt(blockState.getPos(), mc.player.getEyePos());
                if (this.isValidPos(this.pos) && this.stopWatch.finished(50L)) {
                    this.interactBlock(blockState, Hand.MAIN_HAND);
                    this.stopWatch.reset();
                }
            }
        }
    }

    private void updateCursorStack5() {
        BrewingStandScreenHandler brewingStandScreenHandler = this.getBrewingStandScreenHandler();
        if (brewingStandScreenHandler == null) {
            this.reset3();
        } else if (this.stopWatch.finished(75L)) {
            if (this.transferPhase == AutoBrew.TransferPhase.IDLE && !brewingStandScreenHandler.getCursorStack().isEmpty()) {
                this.handleHandler(brewingStandScreenHandler);
                this.stopWatch.reset();
            } else if (this.value4 >= VALUES.length) {
                int cursorStack = this.getCursorStack(brewingStandScreenHandler);
                if (cursorStack != -1) {
                    this.value4 = cursorStack;
                    this.stopWatch.reset();
                } else {
                    this.phase = AutoBrew.Phase.LOAD_FUEL;
                    this.stopWatch.reset();
                }
            } else {
                int index = VALUES[this.value4];
                if (this.transferPhase != AutoBrew.TransferPhase.IDLE) {
                    this.isValidHandler(brewingStandScreenHandler, this::check, index);
                    this.stopWatch.reset();
                } else {
                    ItemStack stack2 = brewingStandScreenHandler.getSlot(index).getStack();
                    if (this.check(stack2)) {
                        this.updateSlotId();
                        this.value4++;
                        this.stopWatch.reset();
                    } else if (!stack2.isEmpty()) {
                        this.value5 = 0;
                        this.phase = AutoBrew.Phase.TAKE_RESULT;
                        this.stopWatch.reset();
                    } else if (!this.isValidHandler(brewingStandScreenHandler, this::check, index)) {
                        ClientChat.warning("AutoBrew", "Не найдены бутылочки с водой");
                        this.updateCursorStack7();
                    } else {
                        this.stopWatch.reset();
                    }
                }
            }
        }
    }

    private void updateCursorStack3() {
        BrewingStandScreenHandler brewingStandScreenHandler = this.getBrewingStandScreenHandler();
        if (brewingStandScreenHandler == null) {
            this.reset3();
        } else if (this.stopWatch.finished(50L)) {
            if (this.transferPhase == AutoBrew.TransferPhase.IDLE && !brewingStandScreenHandler.getCursorStack().isEmpty()) {
                this.handleHandler(brewingStandScreenHandler);
                this.stopWatch.reset();
            } else if (this.transferPhase != AutoBrew.TransferPhase.IDLE) {
                this.isValidHandler(brewingStandScreenHandler, stack2 -> stack2.isOf(Items.BLAZE_POWDER), 4);
                this.stopWatch.reset();
            } else if (!brewingStandScreenHandler.getSlot(4).getStack().isEmpty()) {
                int cursorStack = this.getCursorStack(brewingStandScreenHandler);
                if (cursorStack != -1) {
                    this.value4 = cursorStack;
                    this.phase = AutoBrew.Phase.LOAD_BOTTLES;
                    this.stopWatch.reset();
                } else {
                    this.updateSlotId();
                    this.phase = AutoBrew.Phase.LOAD_INGREDIENT;
                }
            } else if (!this.isValidHandler(brewingStandScreenHandler, stack3 -> stack3.isOf(Items.BLAZE_POWDER), 4)) {
                ClientChat.warning("AutoBrew", "Не найдено топливо для зельеварки");
                this.updateCursorStack7();
            } else {
                this.stopWatch.reset();
            }
        }
    }

    private void run() {
        BrewingStandScreenHandler brewingStandScreenHandler = this.getBrewingStandScreenHandler();
        if (brewingStandScreenHandler == null) {
            this.reset3();
        } else if (this.stopWatch.finished(50L)) {
            if (this.transferPhase == AutoBrew.TransferPhase.IDLE && !brewingStandScreenHandler.getCursorStack().isEmpty()) {
                this.handleHandler(brewingStandScreenHandler);
                this.stopWatch.reset();
            } else if (this.value3 >= this.items.size()) {
                this.updateCursorStack2();
            } else {
                Item item = this.items.get(this.value3);
                if (this.transferPhase != AutoBrew.TransferPhase.IDLE) {
                    this.isValidHandler(brewingStandScreenHandler, stack2 -> stack2.isOf(item), 3);
                    this.stopWatch.reset();
                } else if (!brewingStandScreenHandler.getSlot(3).getStack().isEmpty()) {
                    this.updateSlotId();
                    this.updateCursorStack2();
                } else if (!this.isValidHandler(brewingStandScreenHandler, stack3 -> stack3.isOf(item), 3)) {
                    ClientChat.warning("AutoBrew", "Не найден ингредиент: " + item.getName().getString());
                    this.updateCursorStack7();
                } else {
                    this.stopWatch.reset();
                }
            }
        }
    }

    private void run3() {
        if (this.stopWatch.finished(20000L)) {
            this.value3++;
            if (this.value3 >= this.items.size()) {
                this.standPhase = AutoBrew.StandPhase.COLLECT;
            } else {
                this.standPhase = AutoBrew.StandPhase.INGREDIENT_LOAD;
            }

            this.reset2();
        }
    }

    private void updateStack() {
        BrewingStandScreenHandler brewingStandScreenHandler = this.getBrewingStandScreenHandler();
        if (brewingStandScreenHandler == null) {
            this.reset3();
        } else if (this.stopWatch.finished(50L)) {
            if (this.value5 >= VALUES.length) {
                this.updateCursorStack2();
            } else {
                int index = VALUES[this.value5];
                if (brewingStandScreenHandler.getSlot(index).getStack().isEmpty()) {
                    this.value5++;
                    this.stopWatch.reset();
                } else {
                    this.clickSlot(brewingStandScreenHandler.syncId, index, 0, SlotActionType.QUICK_MOVE, false);
                    this.stopWatch.reset();
                }
            }
        }
    }

    private BrewingStandScreenHandler getBrewingStandScreenHandler() {
        return mc.player.currentScreenHandler instanceof BrewingStandScreenHandler var2 ? var2 : null;
    }

    private GenericContainerScreenHandler getGenericContainerScreenHandler() {
        return mc.player.currentScreenHandler instanceof GenericContainerScreenHandler var2 ? var2 : null;
    }

    private int getCursorStack(BrewingStandScreenHandler brewingStandScreenHandler) {
        if (brewingStandScreenHandler.getCursorStack().isEmpty() && this.transferPhase == AutoBrew.TransferPhase.IDLE) {
            for (int i = 0; i < VALUES.length; i++) {
                if (!this.check(brewingStandScreenHandler.getSlot(VALUES[i]).getStack())) {
                    return i;
                }
            }

            return -1;
        } else {
            return 0;
        }
    }

    private boolean isValidHandler(ScreenHandler handler, AutoBrew.ItemMatcher itemMatcher, int index) {
        if (this.transferPhase == AutoBrew.TransferPhase.IDLE) {
            Slot slot = this.computeSlot(handler, itemMatcher);
            if (slot == null) {
                return false;
            } else {
                this.value = slot.id;
                this.slotId = index;
                this.transferPhase = AutoBrew.TransferPhase.PICK_SOURCE;
                this.clickSlot(handler.syncId, slot.id, 0, SlotActionType.PICKUP, false);
                return true;
            }
        } else if (this.slotId != index) {
            this.updateSlotId();
            return true;
        } else if (this.transferPhase == AutoBrew.TransferPhase.PICK_SOURCE) {
            if (handler.getCursorStack().isEmpty()) {
                this.updateSlotId();
                return true;
            } else {
                this.clickSlot(handler.syncId, this.slotId, 1, SlotActionType.PICKUP, false);
                this.transferPhase = AutoBrew.TransferPhase.PLACE_ONE;
                return true;
            }
        } else if (this.transferPhase == AutoBrew.TransferPhase.PLACE_ONE) {
            if (handler.getCursorStack().isEmpty()) {
                this.updateSlotId();
                return true;
            } else {
                this.handleHandler(handler);
                this.transferPhase = AutoBrew.TransferPhase.RETURN_REMAINDER;
                return true;
            }
        } else {
            if (handler.getCursorStack().isEmpty()) {
                this.updateSlotId();
            } else {
                this.handleHandler(handler);
            }

            return true;
        }
    }

    private void updateSlotId() {
        this.value = -1;
        this.slotId = -1;
        this.transferPhase = AutoBrew.TransferPhase.IDLE;
    }

    private void handleHandler(ScreenHandler currentScreenHandler) {
        if (currentScreenHandler.getCursorStack().isEmpty()) {
            this.updateSlotId();
        } else {
            Slot first = this.findFirst(currentScreenHandler, this.value);
            if (this.isValidSlot(first, currentScreenHandler.getCursorStack())) {
                this.clickSlot(currentScreenHandler.syncId, first.id, 0, SlotActionType.PICKUP, false);
            } else {
                first = this.computeSlot(currentScreenHandler, ItemStack::isEmpty);
                if (first != null) {
                    this.clickSlot(currentScreenHandler.syncId, first.id, 0, SlotActionType.PICKUP, false);
                } else {
                    ClientChat.warning("AutoBrew", "Нет свободного слота, чтобы вернуть предмет с курсора");
                }
            }
        }
    }

    private Slot findFirst(ScreenHandler handler, int value6) {
        return handler.slots.stream().filter(slot -> slot.id == value6).findFirst().orElse(null);
    }

    private boolean isValidSlot(Slot first, ItemStack otherStack) {
        return first != null
            && first.inventory instanceof PlayerInventory
            && (first.getStack().isEmpty() || this.isValidStack4(first.getStack(), otherStack) && first.getStack().getCount() < first.getStack().getMaxCount());
    }

    private boolean isValidStack4(ItemStack stack2, ItemStack otherStack) {
        return ItemStack.areItemsAndComponentsEqual(stack2, otherStack);
    }

    private Slot computeSlot(ScreenHandler handler, AutoBrew.ItemMatcher itemMatcher) {
        return handler.slots
            .stream()
            .filter(slot -> slot.inventory instanceof PlayerInventory)
            .filter(slot2 -> itemMatcher.matches(slot2.getStack()))
            .findFirst()
            .orElse(null);
    }

    private boolean check(ItemStack stack2) {
        if (!stack2.isOf(Items.POTION)) {
            return false;
        } else {
            PotionContentsComponent potionContentsComponent = stack2.get(DataComponentTypes.POTION_CONTENTS);
            return potionContentsComponent != null && potionContentsComponent.potion().isPresent() && ((RegistryEntry)potionContentsComponent.potion().get()).equals(Potions.WATER);
        }
    }

    private boolean isValidStack(ItemStack stack2) {
        if (!stack2.isOf(Items.POTION)) {
            return false;
        } else {
            PotionContentsComponent potionContentsComponent = stack2.get(DataComponentTypes.POTION_CONTENTS);
            return potionContentsComponent != null && potionContentsComponent.potion().isPresent() && !((RegistryEntry)potionContentsComponent.potion().get()).equals(Potions.WATER);
        }
    }

    private int getStack() {
        int value6 = 0;

        for (int i = 0; i < 36; i++) {
            ItemStack stack2 = mc.player.getInventory().getStack(i);
            if (this.check(stack2)) {
                value6 += stack2.getCount();
            }
        }

        return value6;
    }

    private int computeValue(Item item) {
        int value6 = 0;

        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                value6 += mc.player.getInventory().getStack(i).getCount();
            }
        }

        return value6;
    }

    private boolean isValidPos(BlockPos removeFirst2) {
        RotationAngle rotation = new RotationAngle(mc.player.getYaw(), mc.player.getPitch());
        BlockHitResult vector = ZRaycast.raycastFiltered(
            mc.player.getCameraPosVec(1.0F), rotation, mc.player.getBlockInteractionRange(), hitResult -> hitResult != null && hitResult.getBlockPos().equals(removeFirst2)
        );
        return vector != null && vector.getType() != Type.MISS && vector.getBlockPos().equals(removeFirst2);
    }

    private BlockHitResult getBlockState(BlockPos immutable) {
        BlockState blockState = mc.world.getBlockState(immutable);
        if (!blockState.isOf(Blocks.BREWING_STAND) && !this.isOf(blockState)) {
            return null;
        } else {
            Vec3d centerPos = immutable.toCenterPos();
            java.util.ArrayList<net.minecraft.util.math.Vec3d> list = new ArrayList();
            list.add(centerPos);

            for (Direction direction : Direction.values()) {
                list.add(centerPos.add(Vec3d.of(direction.getVector()).multiply(0.5)));
            }

            Vec3d cameraPosVec = mc.player.getCameraPosVec(1.0F);
            double blockInteractionRange = mc.player.getBlockInteractionRange();

            for (Vec3d vec : list) {
                RotationAngle eyePos = RotationAngle.lookAt(vec, mc.player.getEyePos());
                BlockHitResult vector = ZRaycast.raycastFiltered(cameraPosVec, eyePos, blockInteractionRange, hitResult -> hitResult != null && hitResult.getBlockPos().equals(immutable));
                if (vector != null && vector.getType() != Type.MISS && vector.getBlockPos().equals(immutable)) {
                    return vector;
                }
            }

            return null;
        }
    }

    private boolean isOf(BlockState blockState) {
        return blockState.isOf(Blocks.CHEST) || blockState.isOf(Blocks.TRAPPED_CHEST) || blockState.isOf(Blocks.BARREL);
    }

    private static enum StandPhase {
        SETUP,
        INGREDIENT_LOAD,
        INGREDIENT_WAIT,
        COLLECT;
    }

    @FunctionalInterface
    private interface ItemMatcher {
        boolean matches(ItemStack stack2);
    }

    private static enum Phase {
        IDLE,
        SCAN_CHESTS,
        OPEN_CHEST,
        LOOT_CHEST,
        SCAN_OUTPUT_CHESTS,
        OPEN_OUTPUT_CHEST,
        STORE_RESULTS,
        SCAN_STANDS,
        OPEN_STAND,
        LOAD_BOTTLES,
        LOAD_FUEL,
        LOAD_INGREDIENT,
        WAIT_PHASE_DELAY,
        TAKE_RESULT;
    }

    private static enum TransferPhase {
        IDLE,
        PICK_SOURCE,
        PLACE_ONE,
        RETURN_REMAINDER;
    }
}
