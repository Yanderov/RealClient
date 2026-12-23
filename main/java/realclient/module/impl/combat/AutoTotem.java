package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.player.InventoryActionUtil;

/**
 * AutoTotem ported from RealClient (decompiled): holds a totem in hand when the
 * predicted explosion damage would drop health (+absorption) to the HP
 * threshold, on low HP itself, or on anchor/mace/obsidian threats; saves
 * enchanted totems, returns the displaced item after the configured delay,
 * and force-takes a totem when a crystal/minecart spawns close enough to kill.
 * Swaps are immediate clickSlot SWAPs here (RealClient routes them through its
 * slowdown scheduler, which this client does not have).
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
    public final SliderSetting hp = new SliderSetting("Здоровье", 4.5, 2.0, 20.0, 0.1);
    private final SliderSetting hpElytra = new SliderSetting("Брать раньше на элитрах", 5.0, 2.0, 10.0, 1.0);
    private final BooleanSetting back = new BooleanSetting("Возвращать предмет", true);
    private final BooleanSetting noBallSwitch = new BooleanSetting("Не брать если шар", false);
    private final BooleanSetting saveEnchantedTotem = new BooleanSetting("Сохранять чаренные тотемы", true);
    private final BooleanSetting absorptionCheck = new BooleanSetting("+ Золотые сердца", false);
    private final SliderSetting returnDelay = new SliderSetting("Задержка возврата", 0.0, 0.0, 1000.0, 1.0)
            .hidden(() -> !back.get());
    private final SliderSetting crystalDistance = new SliderSetting("До кристалла", 4.0, 2.0, 10.0, 1.0)
            .hidden(() -> !mode.get("Кристалл"));
    private final SliderSetting anchorDistance = new SliderSetting("До якоря", 4.0, 2.0, 10.0, 1.0)
            .hidden(() -> !mode.get("Якорь"));
    private final SliderSetting minecartDistance = new SliderSetting("До вагонетки", 4.0, 2.0, 10.0, 1.0)
            .hidden(() -> !mode.get("Вагонетка"));
    private final SliderSetting obsidianDistance = new SliderSetting("До обсидиана", 4.0, 2.0, 10.0, 1.0)
            .hidden(() -> !mode.get("Обсидиан"));

    private int savedItemSlot = -1;
    public boolean locked;
    private long returnTimerAt;
    private boolean returnTimerRunning;
    private boolean spawnForcedFlag;
    private long lastSwapAt;

    public AutoTotem() {
        INSTANCE = this;
        addSettings(mode, hp, hpElytra, back, noBallSwitch, saveEnchantedTotem, absorptionCheck,
                returnDelay, crystalDistance, anchorDistance, minecartDistance, obsidianDistance);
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
        savedItemSlot = -1;
        returnTimerRunning = false;
        spawnForcedFlag = false;
        locked = false;
    }

    private boolean ready() {
        return mc.player != null && mc.world != null && mc.interactionManager != null;
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!ready() || !event.isReceive()) return;
        var packet = event.getPacket();
        if (packet instanceof EntityStatusS2CPacket status) {
            // Totem pop (status 35): cancel the pending return timer/flag.
            if (status.getStatus() == 35 && status.getEntity(mc.world) == mc.player) {
                returnTimerRunning = false;
                spawnForcedFlag = false;
                returnTimerAt = System.currentTimeMillis();
            }
            return;
        }
        if (packet instanceof EntitySpawnS2CPacket spawn) {
            handleSpawn(spawn);
        }
    }

    private void handleSpawn(EntitySpawnS2CPacket spawn) {
        var type = spawn.getEntityType();
        Vec3d pos = new Vec3d(spawn.getX(), spawn.getY(), spawn.getZ());
        if (mode.get("Кристалл") && type == net.minecraft.entity.EntityType.END_CRYSTAL) {
            if (mc.player.getEntityPos().distanceTo(pos) < crystalDistance.get().floatValue()
                    && crystalYOk(pos.y) && wouldKill(pos, 6.0)) {
                forceTotem();
            }
        } else if (mode.get("Вагонетка")
                && (type == net.minecraft.entity.EntityType.TNT_MINECART
                || type == net.minecraft.entity.EntityType.MINECART)) {
            if (mc.player.getEntityPos().distanceTo(pos) < minecartDistance.get().floatValue()
                    && wouldKill(pos, 6.0)) {
                forceTotem();
            }
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (!ready()) return;
        int slot = findTotemSlot();
        boolean has = hasTotemInHand();
        locked = shouldHold();
        if (locked) {
            returnTimerRunning = false;
            if (slot == -1 || has) return;
            swapToOffhand(slot, false);
        } else if (spawnForcedFlag) {
            spawnForcedFlag = false;
        } else if (savedItemSlot != -1 && back.get()) {
            if (!returnTimerRunning) {
                returnTimerAt = System.currentTimeMillis();
                returnTimerRunning = true;
            }
            if (System.currentTimeMillis() - returnTimerAt > returnDelay.get().longValue()) {
                swapToOffhand(savedItemSlot, true);
                savedItemSlot = -1;
                returnTimerRunning = false;
            }
        }
    }

    private void forceTotem() {
        int slot = findTotemSlot();
        if (slot != -1 && !hasTotemInHand()) {
            swapToOffhand(slot, false);
            if (savedItemSlot == -1) savedItemSlot = slot;
            spawnForcedFlag = true;
        }
    }

    private void swapToOffhand(int slot, boolean isReturn) {
        if (slot < 0) return;
        InventoryActionUtil.swapWithOffhand(slot);
        lastSwapAt = System.currentTimeMillis();
        if (!isReturn && savedItemSlot == -1) {
            savedItemSlot = slot;
        }
    }

    private boolean hasTotemInHand() {
        return mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                || mc.player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
    }

    private boolean shouldHold() {
        float health = mc.player.getHealth() + goldenHeartsAbsorption();
        if (health <= hp.get().floatValue()) return true;
        double damage = maxExplosionDamage();
        if (damage > 0.0 && health - damage <= hp.get().floatValue()) return true;
        if (!shieldBlocks()) {
            if (anchorNearby()) return true;
            if (maceThreat()) return true;
            if (obsidianNearby()) return true;
        }
        return elytraLowHp();
    }

    private float goldenHeartsAbsorption() {
        return absorptionCheck.get() && mc.player.hasStatusEffect(StatusEffects.ABSORPTION)
                ? mc.player.getAbsorptionAmount() : 0.0F;
    }

    private boolean elytraLowHp() {
        return mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)
                && mc.player.getHealth() <= hp.get().floatValue() + hpElytra.get().floatValue();
    }

    private boolean shieldBlocks() {
        return noBallSwitch.get() && mc.player.getOffHandStack().getItem() instanceof ShieldItem;
    }

    private boolean anchorNearby() {
        return mode.get("Якорь") && blockNearby(Blocks.RESPAWN_ANCHOR, anchorDistance.get().floatValue());
    }

    private boolean obsidianNearby() {
        return mode.get("Обсидиан") && blockNearby(Blocks.OBSIDIAN, obsidianDistance.get().floatValue());
    }

    private boolean maceThreat() {
        if (!mode.get("Игрок с булавой")) return false;
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            if (player.getMainHandStack().isOf(Items.MACE)
                    && player.distanceTo(mc.player) < 24.0F
                    && player.getVelocity().y < -0.1) {
                return true;
            }
        }
        return false;
    }

    private double maxExplosionDamage() {
        double damage = 0.0;
        if (!shieldBlocks()) {
            if (mode.get("Кристалл")) damage = Math.max(damage, crystalDamage());
            if (mode.get("Вагонетка")) damage = Math.max(damage, minecartDamage());
            if (mode.get("Рядом крипер")) damage = Math.max(damage, creeperDamage());
        }
        if (mode.get("Падение")) damage = Math.max(damage, fallDamage());
        return damage;
    }

    private double crystalDamage() {
        double damage = 0.0;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity
                    && mc.player.distanceTo(entity) < crystalDistance.get().floatValue()
                    && crystalYOk(entity.getY())) {
                damage = Math.max(damage, explosionDamage(entity.getEntityPos(), 6.0));
            }
        }
        return damage;
    }

    private double minecartDamage() {
        double damage = 0.0;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof AbstractMinecartEntity
                    && mc.player.distanceTo(entity) < minecartDistance.get().floatValue()) {
                damage = Math.max(damage, explosionDamage(entity.getEntityPos(), 6.0));
            }
        }
        return damage;
    }

    private double creeperDamage() {
        double damage = 0.0;
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof CreeperEntity creeper
                    && mc.player.distanceTo(creeper) < 5.0F
                    && creeper.getLerpedFuseTime(0.0F) > 0.0F) {
                damage = Math.max(damage, explosionDamage(creeper.getEntityPos(), 3.0));
            }
        }
        return damage;
    }

    private double fallDamage() {
        if (mc.player.getAbilities().flying) return 0.0;
        float base = 3.0F;
        var jumpBoost = mc.player.getStatusEffect(StatusEffects.JUMP_BOOST);
        if (jumpBoost != null) base += jumpBoost.getAmplifier() + 1;
        return Math.max(0.0, mc.player.fallDistance - base);
    }

    private boolean crystalYOk(double crystalY) {
        double dy = crystalY - mc.player.getY();
        if (dy > 0.5 && dy < 3.0) return true;
        return Math.abs(crystalY) - Math.abs(mc.player.getY()) < 0.5;
    }

    private boolean wouldKill(Vec3d pos, double power) {
        float health = mc.player.getHealth() + goldenHeartsAbsorption();
        return health - explosionDamage(pos, power) <= hp.get().floatValue();
    }

    private double explosionDamage(Vec3d pos, double power) {
        if (pos == null) return 0.0;
        double e = power * 2.0;
        double f = Math.sqrt(mc.player.squaredDistanceTo(pos)) / e;
        if (f > 1.0) return 0.0;
        double exposure = exposure(pos, mc.player.getBoundingBox());
        double h = (1.0 - f) * exposure;
        return (h * h + h) / 2.0 * 7.0 * e + 1.0;
    }

    private double exposure(Vec3d src, Box box) {
        int visible = 0;
        int total = 0;
        double[] fractions = {0.1, 0.55};
        for (double fx : fractions) {
            for (double fy : fractions) {
                for (double fz : fractions) {
                    Vec3d sample = new Vec3d(
                            MathHelper.clamp(MathHelper.lerp(fx, box.minX, box.maxX), box.minX, box.maxX),
                            MathHelper.clamp(MathHelper.lerp(fy, box.minY, box.maxY), box.minY, box.maxY),
                            MathHelper.clamp(MathHelper.lerp(fz, box.minZ, box.maxZ), box.minZ, box.maxZ));
                    total++;
                    if (rayVisible(src, sample)) visible++;
                }
            }
        }
        return total == 0 ? 0.0 : (double) visible / total;
    }

    private boolean rayVisible(Vec3d src, Vec3d dst) {
        var hit = mc.world.raycast(new RaycastContext(src, dst,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit == null || hit.getType() == HitResult.Type.MISS
                || src.squaredDistanceTo(hit.getPos()) + 0.0001 >= src.squaredDistanceTo(dst);
    }

    private int findTotemSlot() {
        if (saveEnchantedTotem.get()) {
            int normal = findByEnchanted(false);
            return normal != -1 ? normal : findByEnchanted(true);
        }
        return getItemSlot();
    }

    /** InventoryUtil.getItemSlot quirk: -2 when a totem item lies on the ground. */
    private int getItemSlot() {
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof ItemEntity item && item.getStack().isOf(Items.TOTEM_OF_UNDYING)) {
                return -2;
            }
        }
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                return i < 9 ? i + 36 : i;
            }
        }
        return -1;
    }

    private int findByEnchanted(boolean enchanted) {
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isOf(Items.TOTEM_OF_UNDYING) && stack.hasEnchantments() == enchanted) {
                return i;
            }
        }
        return -1;
    }

    /** Sphere scan like RealClient's TotemUtil.getBlock (y range asymmetric: [y0-r, y0+r)). */
    private boolean blockNearby(Block block, float radius) {
        int r = (int) radius;
        BlockPos center = mc.player.getBlockPos();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                for (int y = center.getY() - r; y < center.getY() + r; y++) {
                    int dx = x - center.getX();
                    int dy = y - center.getY();
                    int dz = z - center.getZ();
                    if (dx * dx + dy * dy + dz * dz >= radius * radius) continue;
                    if (mc.world.getBlockState(new BlockPos(x, y, z)).isOf(block)) return true;
                }
            }
        }
        return false;
    }

    // --- Compatibility with the rest of the client ---

    public boolean hasPendingTotemSwap() {
        return this.enable && System.currentTimeMillis() - lastSwapAt < 200L;
    }

    public boolean isInventorySwapPending() {
        return hasPendingTotemSwap();
    }

    public boolean isProtectingNow() {
        return this.enable && mc.player != null && (locked || hasPendingTotemSwap());
    }

    /** Lets other automatic inventory features yield before they submit a click in the same tick. */
    public boolean shouldPrioritizeInventorySwap() {
        return this.enable && mc.player != null && mc.world != null
                && !hasTotemInHand() && locked && findTotemSlot() != -1;
    }

    public boolean allowsCrystalAuraDamage(float selfDamage) {
        if (!this.enable || mc.player == null || selfDamage <= 0.0F
                || hasTotemInHand() || hasPendingTotemSwap()) {
            return true;
        }
        float effective = mc.player.getHealth()
                + (absorptionCheck.get() ? mc.player.getAbsorptionAmount() : 0.0F);
        return effective - selfDamage > hp.get().floatValue() || findTotemSlot() == -1;
    }

    public boolean isEnabled() {
        return this.enable;
    }
}
