package realclient.module.impl.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.network.packet.s2c.play.BossBarS2CPacket;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.entity.effect.StatusEffect;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * Dimasik AutoPotion port: throws splash potions under itself when they are missing
 * (speed/strength/fire resistance/healing), only during PvP bossbar time if enabled.
 * Silent path: the potion is used via a direct use packet with explicit
 * down-pitch angles from the selected/inventory slot (silent slot swap, no
 * visible slot change, no physical rotation or key presses).
 */
@IModule(name = "AutoPotion", description = "Automatically uses potions by throwing them under yourself", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoPotion extends Module {
    private static AutoPotion instance;

    private final BooleanSetting onlyPriPvp = new BooleanSetting("Only In PvP", true);
    private final ListSetting chtoKidat = new ListSetting("What To Throw",
            "Strength", "Speed", "Fire Resistance", "Healing");
    /** Healing trigger: on bind, or automatically at/below the HP threshold. */
    public final ModeSetting healingMode = new ModeSetting("Healing Mode", "Auto", "Auto", "On Bind")
            .hidden(() -> !chtoKidat.isSelected("Healing"));
    public final BindSettings healingBind = new BindSettings("Healing Bind", -1)
            .hidden(() -> !chtoKidat.isSelected("Healing") || !healingMode.is("On Bind"));
    public final SliderSetting healingThreshold = new SliderSetting("Healing HP Threshold", 8.0, 1.0, 20.0, 0.5)
            .hidden(() -> !chtoKidat.isSelected("Healing") || !healingMode.is("Auto"));
    private boolean healBindWasDown;
    private int count = 20;
    private boolean enabled;
    private boolean running;
    private UUID uuid;
    private State state;
    private final ArrayDeque<Integer> queue = new ArrayDeque<>();
    private int pendingRestoreSlot = -1;
    private int pendingRestoreTo = -1;
    private int pendingRestoreSilent = -1;

    public AutoPotion() {
        instance = this;
        chtoKidat.selected = new ArrayList<>(List.of("Strength", "Speed", "Fire Resistance", "Healing"));
        this.addSettings(onlyPriPvp, chtoKidat, healingMode, healingBind, healingThreshold);
    }

    public static AutoPotion getInstance() {
        return instance;
    }

    public static boolean isBusy() {
        return instance != null && instance.enable && instance.state != null;
    }

    private void select(int index) {
        mc.player.getInventory().setSelectedSlot(index);
        sendCount(index);
    }

    private void sendCount(int index) {
        if (mc.player != null && mc.player.networkHandler != null) {
            mc.player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(index));
        }
    }

    private void swapSlot(int button, int slotId) {
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, slotId, button, SlotActionType.SWAP, mc.player);
    }

    private int selectHolder(boolean flag, RegistryEntry<StatusEffect> holder) {
        int index = flag ? 9 : 36;
        for (int i = 0; i < index; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (this.isStackValid(stack, holder)) {
                return i;
            }
        }
        return -1;
    }

    private boolean isReady() {
        if (mc.player.getY() < 0.0) {
            return false;
        }
        Box box = mc.player.getBoundingBox().offset(0.0, -0.5, 0.0);
        return !mc.world.getBlockCollisions(mc.player, box).iterator().hasNext();
    }

    @Override
    public void onDisable() {
        this.queue.clear();
        this.state = null;
        this.refresh();
        this.count = 20;
        super.onDisable();
    }

    @Override
    public void onEnable() {
        this.count = 20;
        this.enabled = false;
        super.onEnable();
    }

    private void refresh() {
        this.enabled = false;
    }

    private void clear() {
        State otherState = this.state;
        if (!otherState.isVisible() || !mc.player.isAlive()) {
            this.state = null;
            this.queue.clear();
            this.refresh();
            return;
        }
        if (!otherState.active) {
            this.state = null;
            if (this.enable && this.canRun() && (!this.onlyPriPvp.get() || this.running) && !this.isReady()) {
                while (!this.queue.isEmpty()) {
                    int index = this.queue.removeFirst();
                    if (this.resolveItems().contains(index)) {
                        this.send(index);
                        return;
                    }
                }
            }
            this.queue.clear();
        } else {
            if (this.enable
                && !otherState.ready
                && this.canRun()
                && (!this.onlyPriPvp.get() || this.running)
                && !this.isReady()
                && mc.player.getInventory().getSelectedSlot() == otherState.calculate()
                && ItemStack.areEqual(mc.player.getMainHandStack(), otherState.stack)
                && otherState.ticks++ < 20) {
                if (!this.isValid()) {
                    return;
                }
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                this.count = 0;
            }
            otherState.ready = true;
            this.refresh();
            if (this.canRun()) {
                if (otherState.isVisible()) {
                    if (otherState.total >= 9) {
                        ItemStack stack = mc.player.getInventory().getStack(otherState.calculate());
                        if ((stack.isEmpty() || ItemStack.areEqual(stack, otherState.stack))
                            && ItemStack.areEqual(mc.player.getInventory().getStack(otherState.total), otherState.itemStack)) {
                            swapSlot(otherState.limit, otherState.total);
                        }
                    }
                    if (mc.player.getInventory().getSelectedSlot() == otherState.calculate()) {
                        this.select(otherState.limit);
                    }
                    otherState.active = false;
                }
            }
        }
    }

    private boolean isStackValid(ItemStack stack, RegistryEntry<StatusEffect> holder) {
        if (stack != null && !stack.isEmpty() && stack.isOf(Items.SPLASH_POTION)) {
            PotionContentsComponent potionContents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potionContents == null) {
                return false;
            }
            for (StatusEffectInstance mobEffectInstance : potionContents.getEffects()) {
                if (mobEffectInstance.getEffectType().equals(holder)) {
                    return true;
                }
            }
            return false;
        } else {
            return false;
        }
    }

    private void handleList(List<Integer> countList, boolean flag) {
        // Auto: heal only at/below the HP threshold. On Bind: never here (bind path below).
        if (flag && this.healingMode.is("Auto")
                && mc.player.getHealth() <= this.healingThreshold.get().floatValue()
                && !(mc.player.getHealth() >= mc.player.getMaxHealth())) {
            this.processList(countList, StatusEffects.INSTANT_HEALTH);
        }
    }

    /** On-bind healing: throw a healing splash regardless of current HP (still not at full HP). */
    private List<Integer> resolveHealItemsOnBind() {
        ArrayList<Integer> list = new ArrayList<>();
        if (mc.player.getHealth() < mc.player.getMaxHealth()) {
            this.processList(list, StatusEffects.INSTANT_HEALTH);
        }
        return list;
    }

    private boolean isVisible() {
        return mc.player.currentScreenHandler == mc.player.playerScreenHandler && mc.player.currentScreenHandler.getCursorStack().isEmpty();
    }

    @EventInit
    public void onPacketReceiveEvent(EventPacket event) {
        if (event.getPacket() instanceof BossBarS2CPacket packet) {
            packet.accept(new BossBarS2CPacket.Consumer() {
                @Override
                public void add(UUID id, net.minecraft.text.Text name, float percent,
                        net.minecraft.entity.boss.BossBar.Color color, net.minecraft.entity.boss.BossBar.Style style,
                        boolean darkenSky, boolean dragonMusic, boolean thickenFog) {
                    String otherText = name.getString().toLowerCase(Locale.ROOT);
                    if (otherText.contains("pvp") || otherText.contains("у вас осталось")) {
                        AutoPotion.this.running = true;
                        AutoPotion.this.uuid = id;
                    }
                }

                @Override
                public void updateName(UUID id, net.minecraft.text.Text name) {
                    String otherText = name.getString().toLowerCase(Locale.ROOT);
                    if (otherText.contains("pvp") || otherText.contains("у вас осталось")) {
                        AutoPotion.this.running = true;
                        AutoPotion.this.uuid = id;
                    }
                }

                @Override
                public void remove(UUID id) {
                    if (AutoPotion.this.uuid != null && AutoPotion.this.uuid.equals(id)) {
                        AutoPotion.this.running = false;
                        AutoPotion.this.uuid = null;
                    }
                }
            });
        }
    }

    private void send(int index) {
        State otherState = new State(mc.player, mc.world, index);
        this.state = otherState;
        if (this.enable && otherState.isVisible() && this.canRun() && this.resolveItems().contains(index)) {
            otherState.limit = mc.player.getInventory().getSelectedSlot();
            otherState.stack = mc.player.getInventory().getStack(index).copy();
            otherState.itemStack = mc.player.getInventory().getStack(otherState.limit).copy();
            if (index >= 9) {
                swapSlot(otherState.limit, index);
            }
            this.select(otherState.calculate());
            otherState.active = true;
        }
    }

    private void handleCountList(List<Integer> countList) {
        int index = mc.player.getInventory().getSelectedSlot();
        boolean flag = false;
        for (int size : countList) {
            if (mc.player.getInventory().getStack(size).isOf(Items.SPLASH_POTION)) {
                if (size < 9) {
                    sendCount(size);
                    mc.player.getInventory().setSelectedSlot(size);
                    mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                } else {
                    if (!this.isVisible()) {
                        continue;
                    }
                    mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, size, index, SlotActionType.SWAP, mc.player);
                    sendCount(index);
                    mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, size, index, SlotActionType.SWAP, mc.player);
                }
                flag = true;
            }
        }
        sendCount(index);
        if (flag) {
            this.count = 0;
        }
        this.refresh();
    }

    @EventInit
    public void onPlayerTickEvent(EventUpdate event) {
        this.count++;
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        // Pending silent restore from a previous throw (inventory swap-back).
        if (this.pendingRestoreSlot >= 0) {
            realclient.utils.swap.InventoryUtils.swapHotbar(
                    this.pendingRestoreSlot, this.pendingRestoreTo);
            this.pendingRestoreSlot = -1;
            if (this.pendingRestoreSilent >= 0) {
                realclient.utils.swap.InventoryUtils.selectSlotSilent(this.pendingRestoreSilent);
                this.pendingRestoreSilent = -1;
            }
            this.count = 0;
            return;
        }
        if (this.onlyPriPvp.get() && !this.running) {
            return;
        }
        boolean healPressed = false;
        if (this.chtoKidat.isSelected("Healing") && this.healingMode.is("On Bind")) {
            boolean down = this.healingBind.isPressed();
            healPressed = down && !this.healBindWasDown && mc.currentScreen == null;
            this.healBindWasDown = down;
        } else {
            this.healBindWasDown = false;
        }
        if (this.count < 20 || this.isReady()) {
            return;
        }
        List<Integer> countList = this.resolveItems();
        if (healPressed) {
            countList = this.resolveHealItemsOnBind();
        }
        if (countList.isEmpty() || !this.canRun()) {
            return;
        }
        // Silent throw: direct use packet with explicit down-pitch from the found
        // slot (silent selection / swap), no visible rotation or slot change.
        float yaw = mc.player.getYaw();
        int selected = mc.player.getInventory().getSelectedSlot();
        for (int slot : countList) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isOf(Items.SPLASH_POTION)) {
                continue;
            }
            if (slot < 9) {
                realclient.utils.swap.InventoryUtils.selectSlotSilent(slot);
                this.sendUsePacket(Hand.MAIN_HAND, yaw, 90.0F);
                realclient.utils.swap.InventoryUtils.selectSlotSilent(selected);
            } else {
                realclient.utils.swap.InventoryUtils.swapHotbar(slot, selected);
                realclient.utils.swap.InventoryUtils.selectSlotSilent(selected);
                this.sendUsePacket(Hand.MAIN_HAND, yaw, 90.0F);
                this.pendingRestoreSlot = slot;
                this.pendingRestoreTo = selected;
                this.pendingRestoreSilent = selected;
            }
            this.count = 0;
            break;
        }
    }

    private void sendUsePacket(Hand hand, float yaw, float pitch) {
        try (net.minecraft.client.network.PendingUpdateManager pending =
                     mc.world.getPendingUpdateManager().incrementSequence()) {
            mc.player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket(
                    hand, pending.getSequence(), yaw, pitch));
        }
        mc.player.swingHand(hand);
    }

    private boolean isValid() {
        return true;
    }

    private List<Integer> resolveItems() {
        ArrayList<Integer> countList = new ArrayList<>();
        this.handleList(countList, this.chtoKidat.isSelected("Speed"), StatusEffects.SPEED);
        this.handleList(countList, this.chtoKidat.isSelected("Strength"), StatusEffects.STRENGTH);
        this.handleList(countList, this.chtoKidat.isSelected("Fire Resistance"), StatusEffects.FIRE_RESISTANCE);
        this.handleList(countList, this.chtoKidat.isSelected("Healing"));
        return countList;
    }

    private void handleList(List<Integer> countList, boolean flag, RegistryEntry<StatusEffect> holder) {
        if (flag && !mc.player.hasStatusEffect(holder)) {
            this.processList(countList, holder);
        }
    }

    private void processList(List<Integer> countList, RegistryEntry<StatusEffect> holder) {
        int index = this.selectHolder(true, holder);
        if (index != -1) {
            countList.add(index);
        } else {
            int size = this.selectHolder(false, holder);
            if (size != -1) {
                countList.add(size);
            }
        }
    }

    private boolean canRun() {
        return mc.player != null
            && mc.player.isAlive()
            && !mc.player.isSpectator()
            && mc.interactionManager != null
            && mc.currentScreen == null
            && this.isVisible();
    }

    private final class State {
        private final net.minecraft.client.network.ClientPlayerEntity player;
        private final ClientWorld level;
        private final int total;
        private int limit;
        private int ticks;
        private ItemStack stack;
        private ItemStack itemStack;
        private boolean active;
        private boolean ready;

        private State(net.minecraft.client.network.ClientPlayerEntity otherPlayer, ClientWorld otherLevel, int index) {
            this.player = otherPlayer;
            this.level = otherLevel;
            this.total = index;
        }

        private boolean isVisible() {
            return mc.player == this.player && mc.world == this.level && mc.interactionManager != null;
        }

        private int calculate() {
            return this.total < 9 ? this.total : this.limit;
        }
    }
}
