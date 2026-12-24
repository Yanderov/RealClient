package realclient.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.inventory.Inventory;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

@IModule(name = "GuiFixRW", description = "Исправляет выброс предметов из открытых контейнеров", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class GuiFixRW extends Module {
    private static GuiFixRW instance;
    private BlockHitResult hit;
    private BlockHitResult blockHitResult;
    private Hand interactionHand = Hand.MAIN_HAND;
    private Hand currentInteractionHand;
    private ScreenHandler containerMenu;
    private ScreenHandler abstractContainerMenu;
    private Object obj;
    private Object object;
    private int count;
    private int total = -1000;
    private int limit;
    private int ticks;
    private int delay = -1;
    private int interval = -1;
    private boolean enabled;
    private boolean active;

    @EventInit
    public void onPacketSend(EventPacket packetSendEvent) {
        if (!packetSendEvent.isCancelled() && this.ticks == 0 && packetSendEvent.getPacket() instanceof PlayerInteractBlockC2SPacket onPacket) {
            this.hit = onPacket.getBlockHitResult();
            this.interactionHand = onPacket.getHand();
            this.total = this.count;
        }
    }

    @EventInit
    public void onPlayerTick(EventUpdate playerTickEvent) {
        this.count++;
        if (mc.player != null && mc.world != null && mc.interactionManager != null && (this.obj == null || this.obj == mc.world)) {
            ScreenHandler otherContainerMenu = mc.player.currentScreenHandler;
            if (this.ticks == 1) {
                if (otherContainerMenu == mc.player.playerScreenHandler && mc.currentScreen == null) {
                    if (this.count >= this.limit) {
                        this.ticks = 2;
                        this.limit = this.count + 40;
                        mc.interactionManager.interactBlock(mc.player, this.currentInteractionHand, this.blockHitResult);
                    }
                } else {
                    this.refresh();
                }
            } else if (this.ticks == 2) {
                if (otherContainerMenu != mc.player.playerScreenHandler) {
                    if (otherContainerMenu.getType() != this.object) {
                        this.refresh();
                        return;
                    }

                    this.abstractContainerMenu = this.containerMenu = otherContainerMenu;
                    this.ticks = 3;
                    this.limit = this.count + 2;
                } else if (this.count >= this.limit) {
                    this.refresh();
                }
            } else if (this.ticks == 3) {
                if (otherContainerMenu != this.abstractContainerMenu) {
                    this.refresh();
                } else if (this.count >= this.limit) {
                    this.enabled = true;

                    try {
                        if (this.active) {
                            for (int i = 0; i < otherContainerMenu.slots.size(); i++) {
                                Slot slot = otherContainerMenu.getSlot(i);
                                if (slot.inventory == mc.player.getInventory() && slot.getIndex() == this.interval && slot.hasStack()) {
                                    this.handleCount(otherContainerMenu.syncId, i, 0, SlotActionType.PICKUP);
                                    break;
                                }
                            }
                        } else if (this.delay >= 0
                            && this.delay < otherContainerMenu.slots.size()
                            && (otherContainerMenu.getSlot(this.delay).hasStack() || !mc.player.getInventory().getStack(this.interval).isEmpty())) {
                            this.handleCount(otherContainerMenu.syncId, this.delay, this.interval, SlotActionType.SWAP);
                        }
                    } finally {
                        this.enabled = false;
                        this.ticks = 0;
                        this.delay = this.interval = -1;
                        this.active = false;
                    }
                }
            } else {
                if (otherContainerMenu != this.containerMenu) {
                    this.containerMenu = otherContainerMenu;
                    this.abstractContainerMenu = null;
                    this.blockHitResult = null;
                    if (otherContainerMenu != mc.player.playerScreenHandler
                        && this.hit != null
                        && this.count - this.total <= 40
                        && mc.world.getBlockState(this.hit.getBlockPos()).createScreenHandlerFactory(mc.world, this.hit.getBlockPos()) != null) {
                        this.abstractContainerMenu = otherContainerMenu;
                        this.blockHitResult = this.hit;
                        this.currentInteractionHand = this.interactionHand;
                        this.obj = mc.world;
                        this.object = otherContainerMenu.getType();
                    }
                }
            }
        } else {
            this.refresh();
        }
    }

    private void refresh() {
        this.ticks = 0;
        this.abstractContainerMenu = this.containerMenu = null;
        this.hit = this.blockHitResult = null;
        this.obj = this.object = null;
        this.delay = this.interval = -1;
        this.enabled = this.active = false;
    }

    @Override
    public void onDisable() {
        this.refresh();
        super.onDisable();
    }

    public static boolean isValidContainerInput(int index, int size, int width, SlotActionType containerInput) {
        return instance != null && instance.enable && instance.isCountValid(index, size, width, containerInput);
    }

    private void handleCount(int index, int size, int width, SlotActionType containerInput) {
        boolean flag = this.enabled;
        this.enabled = true;

        try {
            mc.interactionManager.clickSlot(index, size, width, containerInput, mc.player);
        } finally {
            this.enabled = flag;
        }
    }

    private boolean isCountValid(int index, int size, int width, SlotActionType containerInput) {
        if (this.enabled
            || mc.player == null
            || mc.interactionManager == null
            || this.abstractContainerMenu == null
            || mc.player.currentScreenHandler != this.abstractContainerMenu
            || this.blockHitResult == null
            || index != this.abstractContainerMenu.syncId) {
            return false;
        }

        if (this.ticks != 0) {
            return true;
        }

        boolean flag;
        if (containerInput == SlotActionType.THROW && size >= 0 && size < this.abstractContainerMenu.slots.size() && this.abstractContainerMenu.getCursorStack().isEmpty()) {
            Slot slot = this.abstractContainerMenu.getSlot(size);
            if (!slot.hasStack() || !slot.canTakeItems(mc.player)) {
                return false;
            }

            flag = width == 1;
            if (slot.inventory == mc.player.getInventory()) {
                this.interval = slot.getIndex();
                if (this.interval < 0 || this.interval >= 36) {
                    return false;
                }
            } else {
                this.interval = -1;

                for (int i = 0; i < 9; i++) {
                    if (mc.player.getInventory().getStack(i).isEmpty()) {
                        this.interval = i;
                        break;
                    }
                }

                if (this.interval < 0) {
                    int height = mc.player.getInventory().getSelectedSlot();
                    if (!slot.canInsert(mc.player.getInventory().getStack(height))) {
                        return false;
                    }

                    this.interval = height;
                }

                this.delay = size;
                this.handleCount(index, size, this.interval, SlotActionType.SWAP);
                if (mc.player.getInventory().getStack(this.interval).isEmpty()) {
                    return true;
                }
            }
        } else {
            if (containerInput != SlotActionType.PICKUP || size != -999 || this.abstractContainerMenu.getCursorStack().isEmpty()) {
                return false;
            }

            this.interval = -1;

            for (int j = 0; j < this.abstractContainerMenu.slots.size(); j++) {
                Slot otherSlot = this.abstractContainerMenu.getSlot(j);
                if (otherSlot.inventory == mc.player.getInventory() && !otherSlot.hasStack() && otherSlot.getIndex() < 36) {
                    this.interval = otherSlot.getIndex();
                    this.handleCount(index, j, 0, SlotActionType.PICKUP);
                    break;
                }
            }

            if (this.interval < 0) {
                return false;
            }

            this.active = true;
            flag = width == 0;
        }

        mc.player.closeHandledScreen();
        this.handleCount(mc.player.playerScreenHandler.syncId, this.interval < 9 ? 36 + this.interval : this.interval, flag ? 1 : 0, SlotActionType.THROW);
        this.ticks = 1;
        this.limit = this.count + 2;
        return true;
    }

    public GuiFixRW() {
        instance = this;
    }
}
