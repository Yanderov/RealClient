package realclient.module.impl.combat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Box;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.utils.swap.InventorySlotResult;
import realclient.utils.swap.InventoryUtils;
import realclient.utils.swap.SwapManager;
import realclient.utils.swap.SwapSettings;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * AutoTotem — exact logic port of Silent's AutoTotemModule (same checks, modes,
 * confirmation windows and revert flow), adapted only to this client's APIs:
 * Silent SwapManager -> realclient.utils.swap, silentrot settings -> zenith settings.
 */
@IModule(name = "AutoTotem", description = "Automatically puts a totem in offhand when in danger", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTotem extends Module {
    public static AutoTotem INSTANCE;

    private static final String SWAP_ID = "AutoTotem";
    private static final String CHECK_ELYTRA = "Elytra Health";
    private static final String CHECK_CRYSTAL = "Crystal";
    private static final String CHECK_GOLDEN_HEARTS = "Absorption Hearts";
    private static final String CHECK_TNT = "Dynamite";
    private static final String CHECK_TNT_MINECART = "TNT Minecart";
    private static final String CHECK_ARMOR = "Incomplete Armor";

    private final BooleanSetting excludeDragon;
    private final SliderSetting tntDistance;
    private final BooleanSetting fallCheck;
    private final SliderSetting crystalHealth;
    private boolean hasReplacedEnchanted;
    private final SliderSetting armorBonusHealth;
    private final ModeSetting mode = new ModeSetting(
            "Mode", "Fast", "Fast", "ReallyWorld", "New");
    private int rememberedItemSlot;
    private long lastSwapTime;
    private Deque<ItemStack> itemHistory;
    private final MultiBooleanSetting checks;
    private final BooleanSetting saveTalismans;
    private final BooleanSetting revertItem;
    private boolean awaitingInitialDisplacement;
    private boolean revertAwaitingConfirmation;
    private final SliderSetting healthThreshold = new SliderSetting("HP Threshold", 6.0F, 1.0F, 20.0F, 0.5F);
    private volatile boolean placementServerRejected;
    private final SliderSetting crystalDistance;
    private volatile boolean placementAwaitingConfirmation;
    private final BooleanSetting lowHpOverride;
    private final SliderSetting tntMinecartDistance;
    private volatile boolean placementServerConfirmed;
    private long revertConfirmationAt;
    private ItemStack pendingRevertItem;
    private int pendingRevertSourceSlot;
    private boolean revertSucceeded;
    private final BooleanSetting noSwapIfBall;
    private volatile long placementConfirmationDeadline;
    private int totemSlot;
    private final SliderSetting fallHeight;
    private final SliderSetting elytraHealth;

    public AutoTotem() {
        INSTANCE = this;
        this.checks = new MultiBooleanSetting("Checks",
                new BooleanSetting("Elytra Health", true),
                new BooleanSetting("Crystal", true),
                new BooleanSetting("Absorption Hearts", false),
                new BooleanSetting("Dynamite", false),
                new BooleanSetting("TNT Minecart", false),
                new BooleanSetting("Incomplete Armor", false));
        this.elytraHealth = new SliderSetting("Elytra HP", 10.0F, 1.0F, 20.0F, 0.5F)
                .hidden(() -> !(this.check("Elytra Health")));
        this.crystalDistance = new SliderSetting("Crystal Distance", 6.0F, 1.0F, 12.0F, 0.5F)
                .hidden(() -> !(this.check("Crystal")));
        this.noSwapIfBall = new BooleanSetting("Don't Take If Orb", true)
                .hidden(() -> !this.check("Crystal"));
        this.lowHpOverride = new BooleanSetting("Take If Low HP", false);
        this.lowHpOverride.hidden(() -> !(this.check("Crystal") && this.noSwapIfBall.get()));
        this.crystalHealth = new SliderSetting("Crystal HP", 4.0F, 1.0F, 20.0F, 0.5F)
                .hidden(() -> !(this.check("Crystal") && this.noSwapIfBall.get() && this.lowHpOverride.get()));
        this.fallCheck = new BooleanSetting("Fall", true);
        this.fallHeight = new SliderSetting("Fall Height", 15.0F, 3.0F, 50.0F, 1.0F)
                .hidden(() -> !this.fallCheck.get());
        this.armorBonusHealth = new SliderSetting("Armor HP Bonus", 2.0F, 0.5F, 10.0F, 0.5F)
                .hidden(() -> !(this.check("Incomplete Armor")));
        this.revertItem = new BooleanSetting("Item Return", true);
        this.saveTalismans = new BooleanSetting("Keep Talismans", true);
        this.excludeDragon = new BooleanSetting("Exclude Dragon", true);
        this.tntDistance = new SliderSetting("Dynamite Distance", 5.0F, 1.0F, 10.0F, 0.5F)
                .hidden(() -> !(this.check("Dynamite")));
        this.tntMinecartDistance = new SliderSetting("Minecart Distance", 5.0F, 1.0F, 10.0F, 0.5F)
                .hidden(() -> !(this.check("TNT Minecart")));
        this.itemHistory = new ArrayDeque<>();
        this.totemSlot = -1;
        this.rememberedItemSlot = -1;
        this.lastSwapTime = 0L;
        this.hasReplacedEnchanted = false;
        this.pendingRevertSourceSlot = -1;
        this.pendingRevertItem = ItemStack.EMPTY;
        addSettings(mode, healthThreshold, checks, elytraHealth, crystalDistance, noSwapIfBall,
                lowHpOverride, crystalHealth, fallCheck, fallHeight, armorBonusHealth, revertItem,
                saveTalismans, excludeDragon, tntDistance, tntMinecartDistance);
    }

    private SwapSettings createSwapSettings() {
        if (this.mode.is("Fast")) {
            return SwapSettings.instant().closeInventory(true);
        } else {
            return this.mode.is("ReallyWorld")
                    ? new SwapSettings()
                    .stopMovement(true)
                    .stopSprint(false)
                    .closeInventory(true)
                    .preStopDelay(0, 0)
                    .waitStopDelay(0, 0)
                    .minimumStopDelay(0)
                    .preSwapDelay(45, 45)
                    .postSwapDelay(0, 0)
                    .resumeDelay(0, 0)
                    : new SwapSettings()
                    .stopMovement(true)
                    .stopSprint(true)
                    .closeInventory(true)
                    .preStopDelay(0, 0)
                    .waitStopDelay(100, 100)
                    .minimumStopDelay(100)
                    .preSwapDelay(0, 0)
                    .postSwapDelay(0, 0)
                    .resumeDelay(0, 0)
                    .velocityThreshold(0.003);
        }
    }

    private InventorySlotResult findTotem(boolean var1) {
        if (mc.player == null) {
            return InventorySlotResult.notFound();
        }

        if (this.saveTalismans.get() && !var1) {
            for (int var2 = 9; var2 < 36; var2++) {
                ItemStack var3 = mc.player.getInventory().getStack(var2);
                if (this.isValidTotem(var3, false)) {
                    return InventorySlotResult.of(var2, var3);
                }
            }

            for (int var7 = 0; var7 < 9; var7++) {
                ItemStack var10 = mc.player.getInventory().getStack(var7);
                if (this.isValidTotem(var10, false)) {
                    return InventorySlotResult.of(var7 + 36, var10);
                }
            }
        }

        for (int var8 = 9; var8 < 36; var8++) {
            ItemStack var11 = mc.player.getInventory().getStack(var8);
            if (this.isValidTotem(var11, true)) {
                return InventorySlotResult.of(var8, var11);
            }
        }

        for (int var9 = 0; var9 < 9; var9++) {
            ItemStack var12 = mc.player.getInventory().getStack(var9);
            if (this.isValidTotem(var12, true)) {
                return InventorySlotResult.of(var9 + 36, var12);
            }
        }

        return InventorySlotResult.notFound();
    }

    private boolean shouldReplaceEnchantedTotem() {
        if (!this.saveTalismans.get()) {
            return false;
        } else if (this.hasReplacedEnchanted) {
            return false;
        } else {
            ItemStack var1 = mc.player.getOffHandStack();
            if (var1.getItem() != Items.TOTEM_OF_UNDYING) {
                return false;
            } else if (!this.hasSpecialProperties(var1)) {
                return false;
            } else {
                InventorySlotResult var2 = this.findTotem(false);
                if (var2.found()) {
                    this.hasReplacedEnchanted = true;
                    return true;
                } else {
                    return false;
                }
            }
        }
    }

    private long getServerConfirmationDelay() {
        if (mc.getNetworkHandler() != null && mc.player != null) {
            PlayerListEntry var1 = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int var2 = var1 != null ? Math.max(0, var1.getLatency()) : 75;
            return Math.max(180L, Math.min(650L, var2 * 2L + 100L));
        } else {
            return 250L;
        }
    }

    private boolean check(String var1) {
        return this.checks.get(var1);
    }

    private boolean hasCrystalNearby() {
        return this.hasEntityNearby(var0 -> var0 instanceof EndCrystalEntity, this.crystalDistance.get().floatValue());
    }

    private void clearPendingRevertConfirmation() {
        this.revertAwaitingConfirmation = false;
        this.revertConfirmationAt = 0L;
        this.pendingRevertSourceSlot = -1;
        this.pendingRevertItem = ItemStack.EMPTY;
        this.revertSucceeded = false;
    }

    private int getArmorPoints() {
        if (mc.player == null) {
            return 0;
        }

        int var1 = 0;
        ItemStack var2 = mc.player.getEquippedStack(EquipmentSlot.HEAD);
        ItemStack var3 = mc.player.getEquippedStack(EquipmentSlot.CHEST);
        ItemStack var4 = mc.player.getEquippedStack(EquipmentSlot.LEGS);
        ItemStack var5 = mc.player.getEquippedStack(EquipmentSlot.FEET);
        var1 = 0 + this.getArmorValue(var2);
        var1 += this.getArmorValue(var3);
        var1 += this.getArmorValue(var4);
        return var1 + this.getArmorValue(var5);
    }

    private boolean isValidTotem(ItemStack var1, boolean var2) {
        if (var1.isEmpty() || var1.getItem() != Items.TOTEM_OF_UNDYING) {
            return false;
        } else {
            return this.excludeDragon.get() && this.isDragonTotem(var1) ? false : var2 || !this.hasSpecialProperties(var1);
        }
    }

    private int getArmorValue(ItemStack var1) {
        if (var1.isEmpty()) {
            return 0;
        } else if (var1.getItem() == Items.NETHERITE_HELMET) {
            return 3;
        } else if (var1.getItem() == Items.NETHERITE_CHESTPLATE) {
            return 8;
        } else if (var1.getItem() == Items.NETHERITE_LEGGINGS) {
            return 6;
        } else if (var1.getItem() == Items.NETHERITE_BOOTS) {
            return 3;
        } else if (var1.getItem() == Items.DIAMOND_HELMET) {
            return 3;
        } else if (var1.getItem() == Items.DIAMOND_CHESTPLATE) {
            return 8;
        } else if (var1.getItem() == Items.DIAMOND_LEGGINGS) {
            return 6;
        } else if (var1.getItem() == Items.DIAMOND_BOOTS) {
            return 3;
        } else if (var1.getItem() == Items.IRON_HELMET) {
            return 2;
        } else if (var1.getItem() == Items.IRON_CHESTPLATE) {
            return 6;
        } else if (var1.getItem() == Items.IRON_LEGGINGS) {
            return 5;
        } else if (var1.getItem() == Items.IRON_BOOTS) {
            return 2;
        } else {
            return var1.getItem() == Items.GOLDEN_HELMET ? 3 : 1;
        }
    }

    private void finishRevertConfirmation() {
        if (System.currentTimeMillis() >= this.revertConfirmationAt) {
            this.revertSucceeded = !this.pendingRevertItem.isEmpty()
                    && ItemStack.areItemsAndComponentsEqual(mc.player.getOffHandStack(), this.pendingRevertItem);
            if (this.revertSucceeded && !this.itemHistory.isEmpty()) {
                this.itemHistory.pop();
                this.rememberedItemSlot = -1;
                this.awaitingInitialDisplacement = false;
            }

            this.lastSwapTime = System.currentTimeMillis();
            this.clearPendingRevertConfirmation();
        }
    }


    /** True when the offhand holds a non-totem item (manually swapped by the user). */
    private boolean holdingManualOffhandItem() {
        var stack = mc.player.getOffHandStack();
        return stack != null && !stack.isEmpty() && stack.getItem() != Items.TOTEM_OF_UNDYING;
    }

    private boolean hasTotemInOffhand() {
        return mc.player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING;
    }

    private boolean hasImmediateThreat() {
        if (this.check("Crystal") && this.hasCrystalNearby()) {
            return true;
        } else if (this.check("Dynamite") && this.hasTntNearby()) {
            return true;
        } else {
            return this.check("TNT Minecart") && this.hasTntMinecartNearby()
                    ? true
                    : this.fallCheck.get() && mc.player != null && mc.player.fallDistance >= this.fallHeight.get().floatValue();
        }
    }

    private boolean needsTotem() {
        float var1 = this.getEffectiveHealth();
        float var2 = this.getEffectiveThreshold();
        if (var1 <= var2) {
            return true;
        }

        if (this.check("Elytra Health") && mc.player.isGliding() && var1 <= this.elytraHealth.get().floatValue()) {
            return true;
        }

        if (this.check("Crystal") && this.hasCrystalNearby()) {
            boolean var3 = this.hasPlayerHeadInOffhand();
            if (!this.noSwapIfBall.get() || !var3) {
                return true;
            } else {
                return this.lowHpOverride.get() ? var1 <= this.crystalHealth.get().floatValue() : false;
            }
        } else if (this.fallCheck.get() && mc.player.fallDistance >= this.fallHeight.get().floatValue()) {
            return true;
        } else {
            return this.check("Dynamite") && this.hasTntNearby() ? true : this.check("TNT Minecart") && this.hasTntMinecartNearby();
        }
    }

    private void observeServerOffhand(ItemStack var1, boolean var2) {
        if (var1 != null && var1.isOf(Items.TOTEM_OF_UNDYING)) {
            this.placementServerConfirmed = true;
            this.placementServerRejected = false;
        } else if (var2 && !this.placementServerConfirmed) {
            this.placementServerRejected = true;
        }
    }

    private boolean hasPlayerHeadInOffhand() {
        return mc.player.getOffHandStack().getItem() == Items.PLAYER_HEAD;
    }

    private boolean isDragonTotem(ItemStack var1) {
        return var1.getName().getString().toLowerCase().contains("драконида");
    }

    private void startRevert() {
        InventorySlotResult var1 = this.findPreviousItem();
        if (var1.found()) {
            this.totemSlot = var1.slot();
            this.revertSucceeded = false;
            this.pendingRevertItem = ItemStack.EMPTY;
            this.pendingRevertSourceSlot = -1;
            SwapManager.queueSwap(SWAP_ID, 30, this::executeRevertSwap, this.createSwapSettings(), this::cleanupAfterRevert);
            this.flushFastSwap();
        }
    }

    private void executeRevertSwap() {
        if (this.totemSlot != -1 && this.ensurePlayerInventoryHandler()) {
            ItemStack var1 = this.itemHistory.peek();
            ItemStack var2 = this.getStackAtScreenSlot(this.totemSlot);
            boolean var3 = this.totemSlot == this.rememberedItemSlot && this.isRememberedSlotItem(var2, var1);
            if (var3 || this.isExactRememberedItem(var2, var1)) {
                this.pendingRevertItem = var2.copy();
                this.pendingRevertSourceSlot = this.totemSlot;
                InventoryUtils.click(this.totemSlot, 40, SlotActionType.SWAP);
            }
        }
    }

    private boolean hasTntMinecartNearby() {
        return this.hasEntityNearby(var0 -> var0 instanceof TntMinecartEntity, this.tntMinecartDistance.get().floatValue());
    }

    @Override
    public void onDisable() {
        SwapManager.cancelSwap(SWAP_ID);
        this.totemSlot = -1;
        this.rememberedItemSlot = -1;
        this.revertSucceeded = false;
        this.awaitingInitialDisplacement = false;
        this.clearPlacementConfirmation();
        this.clearPendingRevertConfirmation();
        this.itemHistory.clear();
        super.onDisable();
    }

    @EventInit
    public void onTick(ClientTickEvent var1) {
        if (mc.player != null && mc.world != null) {
            SwapManager.tick();
            if (!SwapManager.isSwapQueued(SWAP_ID)) {
                if (!this.placementAwaitingConfirmation || this.finishPlacementConfirmation()) {
                    if (this.revertAwaitingConfirmation) {
                        if (!this.needsTotem() || this.hasTotemInOffhand()) {
                            this.finishRevertConfirmation();
                            return;
                        }

                        this.clearPendingRevertConfirmation();
                    }

                    if (System.currentTimeMillis() - this.lastSwapTime >= 150L) {
                        if (this.needsTotem()) {
                            boolean var2 = this.getEffectiveHealth() <= this.getEffectiveThreshold();
                            if (!this.hasTotemInOffhand()) {
                                this.hasReplacedEnchanted = false;
                                this.startTotemPlacement(var2 || !this.saveTalismans.get());
                            } else if (this.shouldReplaceEnchantedTotem()) {
                                this.startTotemPlacement(false);
                            }
                        } else if (this.holdingManualOffhandItem() && this.getEffectiveHealth() <= this.getEffectiveThreshold()) {
                            // User swapped something into the offhand manually: at critical
                            // health the totem still takes priority over the manual item.
                            this.startTotemPlacement(true);
                        } else {
                            this.hasReplacedEnchanted = false;
                            if (this.canRevert()) {
                                this.startRevert();
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean finishPlacementConfirmation() {
        if (this.placementServerConfirmed) {
            this.clearPlacementConfirmation();
            return true;
        }

        if (this.placementServerRejected) {
            this.clearPlacementConfirmation();
            this.lastSwapTime = System.currentTimeMillis();
            return false;
        }

        if (System.currentTimeMillis() < this.placementConfirmationDeadline) {
            return false;
        }

        boolean var1 = this.hasTotemInOffhand();
        this.clearPlacementConfirmation();
        if (!var1) {
            this.lastSwapTime = System.currentTimeMillis();
        }

        return true;
    }

    private InventorySlotResult findPreviousItem() {
        if (mc.player != null && !this.itemHistory.isEmpty()) {
            ItemStack var1 = this.itemHistory.peek();
            ItemStack var2 = this.getStackAtScreenSlot(this.rememberedItemSlot);
            if (this.isRememberedSlotItem(var2, var1)) {
                return InventorySlotResult.of(this.rememberedItemSlot, var2);
            }

            for (int var3 = 9; var3 < 36; var3++) {
                ItemStack var4 = mc.player.getInventory().getStack(var3);
                if (this.isExactRememberedItem(var4, var1)) {
                    return InventorySlotResult.of(var3, var4);
                }
            }

            for (int var8 = 0; var8 < 9; var8++) {
                ItemStack var9 = mc.player.getInventory().getStack(var8);
                if (this.isExactRememberedItem(var9, var1)) {
                    return InventorySlotResult.of(var8 + 36, var9);
                }
            }

            return InventorySlotResult.notFound();
        } else {
            return InventorySlotResult.notFound();
        }
    }

    private float getEffectiveHealth() {
        float var1 = mc.player.getHealth();
        if (this.check("Absorption Hearts")) {
            var1 += mc.player.getAbsorptionAmount();
        }

        return var1;
    }

    private void cleanupAfterSwap() {
        this.totemSlot = -1;
        this.lastSwapTime = System.currentTimeMillis();
    }

    @EventInit
    public void onPacket(EventPacket var1) {
        if (var1.isReceive() && this.placementAwaitingConfirmation && mc.player != null) {
            Packet<?> var3 = var1.getPacket();
            if (var3 instanceof ScreenHandlerSlotUpdateS2CPacket) {
                ScreenHandlerSlotUpdateS2CPacket var2 = (ScreenHandlerSlotUpdateS2CPacket) var3;
                if (var2.getSyncId() == mc.player.playerScreenHandler.syncId && var2.getSlot() == 45) {
                    this.observeServerOffhand(var2.getStack(), true);
                    return;
                }
            }

            var3 = var1.getPacket();
            if (var3 instanceof InventoryS2CPacket) {
                InventoryS2CPacket var7 = (InventoryS2CPacket) var3;
                if (var7.syncId() == mc.player.playerScreenHandler.syncId && var7.contents().size() > 45) {
                    this.observeServerOffhand(var7.contents().get(45), true);
                    return;
                }
            }

            var3 = var1.getPacket();
            if (var3 instanceof EntityEquipmentUpdateS2CPacket) {
                EntityEquipmentUpdateS2CPacket var8 = (EntityEquipmentUpdateS2CPacket) var3;
                if (var8.getEntityId() == mc.player.getId()) {
                    var8.getEquipmentList().forEach(var1x -> {
                        if (var1x.getFirst() == EquipmentSlot.OFFHAND) {
                            this.observeServerOffhand((ItemStack) var1x.getSecond(), false);
                        }
                    });
                }
            }
        }
    }

    private float getEffectiveThreshold() {
        float var1 = this.healthThreshold.get().floatValue();
        if (this.check("Incomplete Armor")) {
            int var2 = this.getArmorPoints();
            if (var2 < 20) {
                var1 += this.armorBonusHealth.get().floatValue();
            }
        }

        return var1;
    }

    private void flushFastSwap() {
        if (this.mode.is("Fast")) {
            SwapManager.tick();
            SwapManager.tick();
        }
    }

    private boolean hasEntityNearby(Predicate<Entity> var1, double var2) {
        if (mc.world != null && mc.player != null) {
            Box var4 = mc.player.getBoundingBox().expand(var2);

            for (Entity var6 : mc.world.getOtherEntities(mc.player, var4)) {
                if (var1.test(var6) && mc.player.distanceTo(var6) <= var2) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private void executeTotemSwap() {
        if (this.totemSlot != -1 && this.ensurePlayerInventoryHandler()) {
            int var1 = this.totemSlot;
            if (!this.isValidTotem(this.getStackAtScreenSlot(var1), true)) {
                InventorySlotResult var2 = this.findTotem(true);
                if (!var2.found()) {
                    return;
                }

                var1 = var2.slot();
                this.totemSlot = var1;
            }

            if (this.awaitingInitialDisplacement) {
                this.rememberedItemSlot = var1;
            }

            // Via InventoryUtils.click: standStill first — ReallyWorld cancels
            // inventory clicks made while moving, which made every swap get
            // rejected and retriggered the swap flag endlessly.
            InventoryUtils.click(var1, 40, SlotActionType.SWAP);
            this.placementAwaitingConfirmation = true;
            this.placementServerConfirmed = false;
            this.placementServerRejected = false;
            this.placementConfirmationDeadline = System.currentTimeMillis() + this.getServerConfirmationDelay() + 250L;
            if (this.awaitingInitialDisplacement
                    && !this.itemHistory.isEmpty()
                    && this.isRememberedSlotItem(this.getStackAtScreenSlot(var1), this.itemHistory.peek())) {
                this.awaitingInitialDisplacement = false;
            }
        }
    }

    private boolean hasSpecialProperties(ItemStack var1) {
        if (var1.hasEnchantments()) {
            return true;
        } else if (var1.contains(DataComponentTypes.CUSTOM_NAME)) {
            return true;
        } else {
            return var1.contains(DataComponentTypes.LORE) ? true : var1.contains(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        }
    }

    private boolean canRevert() {
        if (!this.revertItem.get()) {
            return false;
        }

        if (this.itemHistory.isEmpty()) {
            return false;
        }

        ItemStack var1 = mc.player.getOffHandStack();
        boolean var2 = var1.isEmpty() || var1.getItem() == Items.TOTEM_OF_UNDYING;
        if (!var2) {
            return false;
        }

        float var3 = this.getEffectiveHealth();
        float var4 = this.healthThreshold.get().floatValue();
        float var5 = 1.0F;
        return var3 <= var4 + var5 ? false : !this.hasImmediateThreat();
    }

    private boolean hasTntNearby() {
        return this.hasEntityNearby(var0 -> var0 instanceof TntEntity, this.tntDistance.get().floatValue());
    }

    private boolean ensurePlayerInventoryHandler() {
        if (mc.player != null && mc.interactionManager != null) {
            if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) {
                mc.player.closeHandledScreen();
            }

            return mc.player.currentScreenHandler == mc.player.playerScreenHandler;
        } else {
            return false;
        }
    }

    private void cleanupAfterRevert() {
        this.totemSlot = -1;
        if (!this.pendingRevertItem.isEmpty() && this.pendingRevertSourceSlot != -1) {
            this.revertAwaitingConfirmation = true;
            this.revertConfirmationAt = System.currentTimeMillis() + this.getServerConfirmationDelay();
        }

        this.revertSucceeded = false;
    }

    private void startTotemPlacement(boolean var1) {
        InventorySlotResult var2 = this.findTotem(false);
        if (!var2.found() && var1) {
            var2 = this.findTotem(true);
        }

        if (var2.found()) {
            if (this.revertItem.get() && this.itemHistory.isEmpty()) {
                ItemStack var3 = mc.player.getOffHandStack();
                if (!var3.isEmpty() && (var3.getItem() != Items.TOTEM_OF_UNDYING || this.hasSpecialProperties(var3))) {
                    this.itemHistory.push(var3.copy());
                    this.rememberedItemSlot = var2.slot();
                    this.awaitingInitialDisplacement = true;
                }
            }

            this.totemSlot = var2.slot();
            SwapManager.queueSwap(SWAP_ID, 0, this::executeTotemSwap, this.createSwapSettings(), this::cleanupAfterSwap);
            this.flushFastSwap();
        }
    }

    private void clearPlacementConfirmation() {
        this.placementAwaitingConfirmation = false;
        this.placementServerConfirmed = false;
        this.placementServerRejected = false;
        this.placementConfirmationDeadline = 0L;
    }

    private boolean isExactRememberedItem(ItemStack var1, ItemStack var2) {
        return var1 != null && var2 != null && !var1.isEmpty() && !var2.isEmpty() && ItemStack.areItemsAndComponentsEqual(var1, var2);
    }

    private ItemStack getStackAtScreenSlot(int var1) {
        if (mc.player == null) {
            return ItemStack.EMPTY;
        } else if (var1 >= 9 && var1 < 36) {
            return mc.player.getInventory().getStack(var1);
        } else {
            return var1 >= 36 && var1 < 45 ? mc.player.getInventory().getStack(var1 - 36) : ItemStack.EMPTY;
        }
    }

    private boolean isRememberedSlotItem(ItemStack var1, ItemStack var2) {
        return var1 != null && var2 != null && !var1.isEmpty() && !var2.isEmpty() && ItemStack.areItemsEqual(var1, var2);
    }

    // --- Compatibility with the rest of the client (previous public API) ---

    public boolean hasPendingTotemSwap() {
        return this.enable && (this.placementAwaitingConfirmation || SwapManager.isSwapQueued(SWAP_ID));
    }

    public boolean isInventorySwapPending() {
        return hasPendingTotemSwap();
    }

    public boolean isProtectingNow() {
        return this.enable && mc.player != null && (this.needsTotem() || hasPendingTotemSwap());
    }

    /** Lets other automatic inventory features yield before they submit a click in the same tick. */
    public boolean shouldPrioritizeInventorySwap() {
        ClientPlayerEntity player = mc.player;
        return this.enable && player != null && mc.world != null
                && !player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                && this.needsTotem() && this.findTotem(true).found();
    }

    public boolean allowsCrystalAuraDamage(float selfDamage) {
        ClientPlayerEntity player = mc.player;
        if (!this.enable || player == null || selfDamage <= 0.0F
                || player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || hasPendingTotemSwap()) {
            return true;
        }
        return this.getEffectiveHealth() - selfDamage > this.healthThreshold.get().floatValue() || !this.findTotem(true).found();
    }

    public boolean shouldForceCrystalAuraSilentSwap() {
        return false;
    }

    public boolean isEnabled() {
        return this.enable;
    }

    /** Effective HP threshold incl. armor bonus (used by CrystalAura's offhand gate). */
    public float effectiveThreshold() {
        return this.getEffectiveThreshold();
    }

    /** Блок-тип для BlockESP-подсказок: в Silent тотем не блокирует кристаллы по имени. */
    public static boolean isTotemBlockType(Object blockName) {
        return false;
    }
}
