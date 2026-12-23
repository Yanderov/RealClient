package vesence.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PlayerHeadItem;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.player.InventoryActionUtil;

/**
 * AutoTotem ported from ExoWare: takes a totem into the offhand on low HP or threat
 * conditions (crystal, mace player, creeper, anchor, obsidian, minecart, fall,
 * elytra HP), optionally saving enchanted totems and returning the displaced item.
 * Swaps go through InventoryActionUtil (packet swap from hotbar, SWAP click otherwise).
 */
@IModule(name = "AutoTotem", description = "Берёт в руки тотем при определённом здоровье", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoTotem extends Module {
    public static AutoTotem INSTANCE;

    private final MultiBooleanSetting mode = new MultiBooleanSetting("Брать если",
            new BooleanSetting("Кристалл", true),
            new BooleanSetting("Игрок с булавой", true),
            new BooleanSetting("Рядом крипер", false),
            new BooleanSetting("Обсидиан", false),
            new BooleanSetting("Якорь", false),
            new BooleanSetting("Падение", false),
            new BooleanSetting("Вагонетка", false));

    private final SliderSetting hpElytra = new SliderSetting("Брать раньше на элитрах", 5.0, 2.0, 6.0, 1.0);
    private final BooleanSetting back = new BooleanSetting("Возвращать предмет", true);
    private final BooleanSetting noBallSwitch = new BooleanSetting("Не брать если шар", false);
    private final BooleanSetting saveEnchantedTotem = new BooleanSetting("Сохранять чаренные тотемы", true);
    private final BooleanSetting absorptionCheck = new BooleanSetting("+ Золотые сердца", false);
    public final SliderSetting hp = new SliderSetting("Здоровье", 4.5, 2.0, 20.0, 0.1);

    private final SliderSetting crystalDistance = new SliderSetting("До кристалла", 4.0, 2.0, 6.0, 1.0)
            .hidden(() -> !mode.get("Кристалл"));
    private final SliderSetting anchorDistance = new SliderSetting("До якоря", 4.0, 2.0, 6.0, 1.0)
            .hidden(() -> !mode.get("Якорь"));
    private final SliderSetting minecartDistance = new SliderSetting("До Вагонетки", 4.0, 2.0, 8.0, 1.0)
            .hidden(() -> !mode.get("Вагонетка"));
    private final SliderSetting obsidianDistance = new SliderSetting("До Обсидиана", 4.0, 2.0, 8.0, 1.0)
            .hidden(() -> !mode.get("Обсидиан"));

    private int item = -1;
    private long lastSwapAt;

    public AutoTotem() {
        INSTANCE = this;
        addSettings(mode, hp, hpElytra, back, noBallSwitch, saveEnchantedTotem, absorptionCheck,
                crystalDistance, anchorDistance, minecartDistance, obsidianDistance);
    }

    @Override
    public void onEnable() {
        reload();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        reload();
        super.onDisable();
    }

    private void reload() {
        this.item = -1;
    }

    /** Spawn reaction (ExoWare's EventEntitySpawn): a fresh crystal/minecart near us forces the totem. */
    @EventInit
    public void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.player == null || mc.world == null) return;
        if (!(event.getPacket() instanceof EntitySpawnS2CPacket packet)) return;
        EntityType<?> type = packet.getEntityType();
        boolean crystal = mode.get("Кристалл") && type == EntityType.END_CRYSTAL;
        boolean minecart = mode.get("Вагонетка") && type == EntityType.TNT_MINECART;
        if (!crystal && !minecart) return;
        double dx = packet.getX() - mc.player.getX();
        double dy = packet.getY() - mc.player.getY();
        double dz = packet.getZ() - mc.player.getZ();
        double limit = crystal ? crystalDistance.get().floatValue() : minecartDistance.get().floatValue();
        if (Math.sqrt(dx * dx + dy * dy + dz * dz) <= limit) {
            forceTotem();
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null) return;

        int slot = getTotemSlot();
        ItemStack offhand = mc.player.getOffHandStack();
        boolean hasTotemInHand = offhand.getItem() == Items.TOTEM_OF_UNDYING;

        if (condition()) {
            if (slot == -1) return;
            if (saveEnchantedTotem.get() && offhand.getItem() == Items.TOTEM_OF_UNDYING && offhand.hasEnchantments()) {
                ItemStack candidate = mc.player.getInventory().getStack(slot);
                if (candidate.getItem() == Items.TOTEM_OF_UNDYING && !candidate.hasEnchantments()) {
                    swapToOffhand(slot);
                    item = slot;
                    return;
                }
            }
            if (!hasTotemInHand) {
                swapToOffhand(slot);
                if (item == -1) {
                    item = slot;
                }
            }
        } else {
            if (item != -1 && back.get()) {
                swapToOffhand(item);
                item = -1;
            }
        }
    }

    private void forceTotem() {
        int slot = getTotemSlot();
        if (slot == -1) return;
        ItemStack offhand = mc.player.getOffHandStack();
        if (offhand.getItem() != Items.TOTEM_OF_UNDYING) {
            swapToOffhand(slot);
            item = slot;
        }
    }

    private void swapToOffhand(int inventorySlot) {
        if (inventorySlot < 0 || inventorySlot > 35) return;
        // Real clickSlot SWAP for every slot (hotbar included): updates client
        // stacks immediately, so the per-tick condition check converges instead
        // of re-swapping every tick until the server syncs.
        InventoryActionUtil.swapWithOffhand(inventorySlot);
        this.lastSwapAt = System.currentTimeMillis();
    }

    private int getTotemSlot() {
        ItemStack offhand = mc.player.getOffHandStack();

        if (saveEnchantedTotem.get()) {
            if (offhand.getItem() == Items.TOTEM_OF_UNDYING && offhand.hasEnchantments()) {
                return findTotem(false);
            }
            int normalTotem = findTotem(false);
            if (normalTotem != -1) return normalTotem;
            return findTotem(true);
        }

        return findTotemAny();
    }

    private int findTotemAny() {
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).getItem() == Items.TOTEM_OF_UNDYING) return i;
        }
        return -1;
    }

    private int findTotem(boolean enchanted) {
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() == Items.TOTEM_OF_UNDYING && stack.hasEnchantments() == enchanted) return i;
        }
        return -1;
    }

    private boolean condition() {
        float absorption = absorptionCheck.get() && mc.player.hasStatusEffect(StatusEffects.ABSORPTION)
                ? mc.player.getAbsorptionAmount() : 0.0F;

        if (mc.player.getHealth() + absorption <= hp.get().floatValue()) return true;
        if (!isBall()) {
            if (crystal()) return true;
            if (anchor()) return true;
            if (macePlayer()) return true;
            if (creeper()) return true;
            if (obsidian()) return true;
        }

        return checkHpElytra() || checkFall();
    }

    private boolean checkFall() {
        if (!mode.get("Падение")) return false;
        if (mc.player.isGliding()) return false;
        return mc.player.fallDistance > 10.0F;
    }

    private boolean checkHpElytra() {
        return mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)
                && mc.player.getHealth() <= hp.get().floatValue() + hpElytra.get().floatValue();
    }

    private boolean isBall() {
        if (mode.get("Якорь") && mc.player.fallDistance > 5.0F) return false;
        return noBallSwitch.get() && mc.player.getOffHandStack().getItem() instanceof PlayerHeadItem;
    }

    private boolean anchor() {
        if (!mode.get("Якорь")) return false;
        return blockNearby(Blocks.RESPAWN_ANCHOR, anchorDistance.get().floatValue());
    }

    private boolean obsidian() {
        if (!mode.get("Обсидиан")) return false;
        return blockNearby(Blocks.OBSIDIAN, obsidianDistance.get().floatValue());
    }

    private boolean blockNearby(net.minecraft.block.Block block, float distance) {
        int r = (int) Math.ceil(distance);
        var playerPos = mc.player.getBlockPos();
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    var pos = playerPos.add(x, y, z);
                    if (mc.player.getEntityPos().squaredDistanceTo(net.minecraft.util.math.Vec3d.ofCenter(pos)) > (double) distance * distance) continue;
                    if (mc.world.getBlockState(pos).isOf(block)) return true;
                }
            }
        }
        return false;
    }

    private boolean creeper() {
        if (!mode.get("Рядом крипер")) return false;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof CreeperEntity creeper && mc.player.distanceTo(creeper) < 5.0F
                    && creeper.getLerpedFuseTime(0.0F) > 0.0F) {
                return true;
            }
        }
        return false;
    }

    private boolean macePlayer() {
        if (!mode.get("Игрок с булавой")) return false;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || !player.isAlive()) continue;

            boolean hasMace = player.getMainHandStack().getItem() == Items.MACE;
            double dy = player.getY() - mc.player.getY();
            double yVel = player.getVelocity().y;
            double distance = player.distanceTo(mc.player);
            boolean isAbove = dy > 1.5;
            boolean isInAir = !player.isOnGround() && !player.isTouchingWater() && !player.isClimbing();
            boolean fallingOrInAir = (yVel < -0.1 || yVel > 0.1) && isInAir;

            if (hasMace && isAbove && fallingOrInAir && distance < 24) {
                return true;
            }
        }
        return false;
    }

    private boolean crystal() {
        boolean checkCrystal = mode.get("Кристалл");
        boolean checkMinecart = mode.get("Вагонетка");
        if (!checkCrystal && !checkMinecart) return false;
        for (Entity entity : mc.world.getEntities()) {
            if (checkCrystal && entity instanceof EndCrystalEntity
                    && mc.player.distanceTo(entity) < crystalDistance.get().floatValue()) {
                return true;
            }
            if (checkMinecart && entity instanceof TntMinecartEntity
                    && mc.player.distanceTo(entity) < minecartDistance.get().floatValue()) {
                return true;
            }
        }
        return false;
    }

    // --- Compatibility with the rest of the client (previous public API) ---

    public boolean hasPendingTotemSwap() {
        return this.enable && System.currentTimeMillis() - this.lastSwapAt < 200L;
    }

    public boolean isInventorySwapPending() {
        return hasPendingTotemSwap();
    }

    public boolean isProtectingNow() {
        return this.enable && mc.player != null && (condition() || hasPendingTotemSwap());
    }

    /** Lets other automatic inventory features yield before they submit a click in the same tick. */
    public boolean shouldPrioritizeInventorySwap() {
        return this.enable && mc.player != null && mc.world != null
                && !mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                && condition() && getTotemSlot() != -1;
    }

    public boolean allowsCrystalAuraDamage(float selfDamage) {
        if (!this.enable || mc.player == null || selfDamage <= 0.0F
                || mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || hasPendingTotemSwap()) {
            return true;
        }
        float effective = mc.player.getHealth()
                + (absorptionCheck.get() ? mc.player.getAbsorptionAmount() : 0.0F);
        return effective - selfDamage > hp.get().floatValue() || getTotemSlot() == -1;
    }

    public boolean shouldForceCrystalAuraSilentSwap() {
        return false;
    }

    public boolean isEnabled() {
        return this.enable;
    }

    /** Блок-тип для BlockESP-подсказок: тотем не блокирует кристаллы по имени. */
    public static boolean isTotemBlockType(Object blockName) {
        return false;
    }
}
