package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.network.packet.s2c.play.CooldownUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.DamageTiltS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import org.joml.Vector2f;
import realclient.RealClient;
import realclient.bots.BotContext;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.event.player.EventInput;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BindSettings;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.aura.AntiBot;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.AngleConfig;
import realclient.module.impl.combat.aura.AngleConnection;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.utils.friends.FriendStorage;
import realclient.module.impl.combat.aura.MathAngle;
import realclient.module.impl.combat.aura.util.TaskPriority;
import realclient.module.impl.movement.GuiMove;
import realclient.zenith.ZWorldRender;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.registry.tag.FluidTags;
import org.lwjgl.glfw.GLFW;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.world.RaycastContext.FluidHandling;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import realclient.mixin.ItemCooldownManagerAccessor;
import realclient.mixin.ItemCooldownManagerEntryAccessor;

/**
 * AutoMace ported from Dimasik client (com.dimasik.module.combat.AutoMaceModule, Mojang mappings).
 * Standalone module; RageWidget slot state machine is inlined as a nested class below.
 */
@IModule(name = "AutoMace", description = "Автоматически берёт булаву и наносит удар в падении", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoMace extends Module {

    private static final Logger LOGGER = LogUtils.getLogger();
    private final SliderSetting minHeight = new SliderSetting("Мин. высота", 1.5, 1.5, 10.0, 0.1);
    private final SliderSetting distance = new SliderSetting("Дистанция", 3.0, 2.0, 4.5, 0.1);
    private final SliderSetting tikiDoUdara = new SliderSetting("Тики до удара", 0.0, 0.0, 15.0, 1.0);
    private final SliderSetting tikiDoVozvrata = new SliderSetting("Тики до возврата", 3.0, 1.0, 10.0, 1.0);
    private final SliderSetting delay = new SliderSetting("Задержка", 0.0, 0.0, 5.0, 0.1);
    private final BooleanSetting onlySAttackaura = new BooleanSetting("Только с AttackAura", false);
    private final BooleanSetting autoHit = new BooleanSetting("Авто удар", true);
    private final BooleanSetting breakShield = new BooleanSetting("Ломать щит", true);
    private final BooleanSetting swapNagrudnika = new BooleanSetting("Свап нагрудника", false);
    private final SliderSetting predsvapNagrudnika = new SliderSetting("Предсвап нагрудника", 7.0, 2.0, 12.0, 1.0).hidden(() -> !this.swapNagrudnika.get());
    private final BooleanSetting otladka = new BooleanSetting("Отладка", false);
    private final RageWidget rageWidget = new RageWidget();
    private Mode mode = Mode.NONE;
    private LivingEntity entity;
    private LivingEntity livingEntity;
    private int count;
    private int total = Integer.MIN_VALUE;
    private boolean enabled;
    private int ticks = Integer.MIN_VALUE;
    private int interval;
    private int duration = Integer.MIN_VALUE;
    private int elapsed = Integer.MIN_VALUE;
    private int capacity;
    private int stride = -1;
    private int depth = Integer.MIN_VALUE;
    private int countCurrent = Integer.MIN_VALUE;
    private int countLast = Integer.MIN_VALUE;
    private Object obj;
    private Object object;
    private Object currentObject;
    private long timestamp;
    private long elapsedMs;
    private boolean running;
    private volatile long lastTickMs;
    private volatile int level = -1;
    private void formatEntity(LivingEntity otherEntity, String text) {
        this.timestamp = System.currentTimeMillis();
        this.enabled = true;
        this.ticks = mc.player.age;
        this.lastTickMs = System.nanoTime();
        this.level = otherEntity.getId();
        if (this.otladka.get()) {
            int index = this.duration == Integer.MIN_VALUE ? -1 : mc.player.age - this.duration;
            long time = this.elapsedMs == 0L ? -1L : (this.lastTickMs - this.elapsedMs) / 1000000L;
            float value = mc.player.getAttackCooldownProgress(0.5F);
            boolean flag = isCoolingDownFor(mc.player, mc.player.getMainHandStack());
            this.handleText(
                "HIT src="
                    + text
                    + " hotbar="
                    + this.rageWidget.readEnabled()
                    + " dt="
                    + index
                    + "t/"
                    + time
                    + "ms scale="
                    + String.format(Locale.US, "%.2f", value)
                    + " cd="
                    + flag
                    + " fall="
                    + String.format(Locale.US, "%.2f", mc.player.fallDistance)
            );
        }
    }


    private void update(double value) {
        if (!this.rageWidget.isValid()) {
            if (!this.rageWidget.canRun()) {
                if (!this.rageWidget.shouldApply()) {
                    this.tick();
                }
            } else if (mc.player.age > this.total) {
                LivingEntity otherEntity = this.matchesLiving(this.livingEntity) ? this.livingEntity : this.calculate(value);
                if (otherEntity != null && this.isEntityValid(otherEntity) && this.isVisible() && !mc.player.isUsingItem()) {
                    RageWidget.SlotEntry slotEntry = this.selectLiving(otherEntity, true);
                    if (slotEntry == null || !slotEntry.isHotbar() || !this.rageWidget.readEnabled()) {
                        this.rageWidget.sync();
                        if (!this.rageWidget.shouldApply()) {
                            this.tick();
                        }

                        return;
                    }

                    boolean flag = this.tikiDoUdara.get().intValue() == 0 && MaceItem.shouldDealAdditionalDamage(mc.player) && this.isEntityValid(otherEntity, value);
                    boolean active = flag && this.tikiDoVozvrata.get().intValue() <= 1;
                    if (this.rageWidget.select(slotEntry.slot(), active)) {
                        this.format();
                        this.entity = otherEntity;
                        this.count = 0;
                        if (flag) {
                            this.handleLiving(otherEntity, "axe_chain");
                            this.handle();
                        } else {
                            this.mode = Mode.MACE;
                        }

                        return;
                    }
                }

                if (++this.count > 6 || mc.player.isOnGround() || !this.hasTarget()) {
                    this.rageWidget.sync();
                    if (!this.rageWidget.shouldApply()) {
                        this.tick();
                    }
                }
            }
        }
    }

    private void onAttackEntityEvent(AttackEvent attackEntityEvent) {
        if (!this.running && !attackEntityEvent.isCancelled() && !BotContext.background()) {
            if (!autoMaceTargetHovered()) {
                if (true && attackEntityEvent.getTarget() instanceof LivingEntity otherEntity) {
                    if (rageSupports() && mc.currentScreen == null && this.matchesLiving(otherEntity)) {
                        this.dispatch();
                        if (this.mode == Mode.CHESTPLATE) {
                            attackEntityEvent.cancel();
                        } else if (this.mode == Mode.MACE
                            && this.rageWidget.checkCondition()
                            && !this.isValidItemStack(mc.player.getMainHandStack())
                            && !mc.player.isOnGround()
                            && mc.player.getVelocity().y < -0.05) {
                            attackEntityEvent.cancel();
                        } else if (this.rageWidget.shouldApply() && !this.rageWidget.readEnabled() && !this.rageWidget.verifyState() && !this.rageWidget.isValid()) {
                            attackEntityEvent.cancel();
                        } else if (this.mode == Mode.MACE
                            && this.rageWidget.canRun()
                            && this.isValidItemStack(mc.player.getMainHandStack())) {
                            boolean flag = this.matches();
                            boolean active = isCoolingDownFor(mc.player, mc.player.getMainHandStack());
                            if (flag && !active) {
                                if (this.isEntityValid(otherEntity) && this.isVisible() && (this.hasTarget() || MaceItem.shouldDealAdditionalDamage(mc.player))) {
                                    this.formatEntity(otherEntity, "ext_hold");
                                    this.handle();
                                }
                            } else {
                                this.handleText("BLOCK_EXT ready=" + flag + " cd=" + active + " dt=" + (mc.player.age - this.rageWidget.getLimit()) + "t");
                                attackEntityEvent.cancel();
                            }
                        } else if (!this.enabled && this.isEntityValid(otherEntity) && this.isVisible()) {
                            if (this.swapNagrudnika.get()
                                && this.interval == 0
                                && !this.rageWidget.shouldApply()
                                && mc.player.isGliding()
                                && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)
                                && this.selectLiving(otherEntity, true) != null
                                && bestChestplateSlotEncoded() != -1) {
                                if (this.isValid(false)) {
                                    attackEntityEvent.cancel();
                                }
                            } else if (this.hasTarget()) {
                                if (!this.rageWidget.shouldApply() && !this.isReady() && !mc.player.isUsingItem()) {
                                    RageWidget.SlotEntry slotEntry = this.selectLiving(otherEntity, true);
                                    if (slotEntry != null) {
                                        if (slotEntry.isHotbar() && slotEntry.slot() == mc.player.getInventory().getSelectedSlot()) {
                                            if (!isCoolingDownFor(mc.player, mc.player.getMainHandStack())) {
                                                this.formatEntity(otherEntity, "ext_manual");
                                            }
                                        } else {
                                            if (this.isValidLiving(otherEntity)) {
                                                int index = this.estimate();
                                                if (index != -1 && this.rageWidget.isCountValid(index, false)) {
                                                    this.mode = Mode.SHIELD_AXE;
                                                    this.livingEntity = otherEntity;
                                                    this.total = mc.player.age;
                                                    this.count = 0;
                                                    return;
                                                }
                                            }

                                            if (slotEntry.isHotbar() && this.tikiDoUdara.get().intValue() <= 0 && this.capacity <= 0) {
                                                boolean valid = this.tikiDoVozvrata.get().intValue() <= 1;
                                                if (this.rageWidget.isCountValid(slotEntry.slot(), valid)) {
                                                    this.format();
                                                    this.formatEntity(otherEntity, "ext_0t");
                                                    this.handle();
                                                }
                                            } else {
                                                if (!mc.player.isOnGround() && mc.player.getVelocity().y < -0.05 && this.isValidLiving(otherEntity, slotEntry)) {
                                                    this.processLiving(otherEntity, true);
                                                    if (this.mode == Mode.MACE) {
                                                        if (this.isValid()) {
                                                            this.formatEntity(otherEntity, "ext_equip");
                                                            this.handle();
                                                        } else {
                                                            attackEntityEvent.cancel();
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean acceptsLiving(LivingEntity otherEntity) {
        if (otherEntity instanceof PlayerEntity player) {
            if (FriendStorage.isFriend(player.getName().getString())) {
                return false;
            }

            AntiBotPort antiBotModule = antiBotMod();
            if (isBotLiving(player)) {
                return false;
            }
        }

        return this.isEntityValid(otherEntity);
    }

    private void handleLiving(LivingEntity otherEntity, String text) {
        this.formatEntity(otherEntity, text);
        this.handleLiving(otherEntity);
    }

    private boolean isValidLiving(LivingEntity otherEntity, CacheEntryPort cacheEntry, AntiBotPort antiBotModule) {
        if (isBotLiving(otherEntity)) {
            return false;
        }

        if (otherEntity instanceof PlayerEntity player) {
            boolean flag = FriendStorage.isFriend(player.getName().getString());
            if (!flag) {
                if (cacheEntry == null) {
                    return true;
                } else {
                    return player.getArmor() == 0 ? cacheEntry.isValid() : cacheEntry.readEnabled();
                }
            } else {
                return cacheEntry != null && cacheEntry.isRunning();
            }
        } else {
            return otherEntity instanceof MobEntity && cacheEntry != null && cacheEntry.isReady();
        }
    }

    private LivingEntity calculateLivingEntity(double value) {
        AttackAura attackAuraModule = attackAuraMod();
        if (auraActive()) {
            LivingEntity otherEntity = auraTarget();
            if (this.matchesLiving(otherEntity) && this.acceptsLiving(otherEntity) && mc.player.squaredDistanceTo(otherEntity) <= 144.0) {
                return otherEntity;
            }
        } else if (this.onlySAttackaura.get()) {
            return null;
        }

        if (!this.onlySAttackaura.get()) {
            LivingEntity nextEntity = this.resolveLivingEntity();
            if (this.matchesLiving(nextEntity) && this.acceptsLiving(nextEntity) && mc.player.squaredDistanceTo(nextEntity) <= 144.0) {
                return nextEntity;
            }
        }

        CacheEntryPort cacheEntry = auraActive() ? auraCacheEntry() : null;
        AntiBotPort antiBotModule = antiBotMod();
        boolean flag = cacheEntry != null && cacheEntry.isReady();
        LivingEntity prevEntity = null;
        double delta = 144.0;
        double alpha = (value + 3.0) * (value + 3.0);
        double scale = mc.player.getY() + 0.5;

        for (Entity curEntity : flag ? mc.world.getEntities() : mc.world.getPlayers()) {
            if (curEntity instanceof LivingEntity tmpEntity && this.matchesLiving(tmpEntity) && !(tmpEntity.getY() > scale) && this.isValidLiving(tmpEntity, cacheEntry, antiBotModule)) {
                double offset = mc.player.getX() - tmpEntity.getX();
                double factor = mc.player.getZ() - tmpEntity.getZ();
                if (!(offset * offset + factor * factor > alpha)) {
                    double ratio = mc.player.squaredDistanceTo(tmpEntity);
                    if (ratio <= delta) {
                        delta = ratio;
                        prevEntity = tmpEntity;
                    }
                }
            }
        }

        return prevEntity;
    }

    private LivingEntity calculateLivingEntity() {
        AttackAura attackAuraModule = attackAuraMod();
        if (auraActive()) {
            LivingEntity otherEntity = auraTarget();
            if (this.matchesLiving(otherEntity) && this.acceptsLiving(otherEntity) && mc.player.squaredDistanceTo(otherEntity) <= 4096.0) {
                return otherEntity;
            }
        } else if (this.onlySAttackaura.get()) {
            return null;
        }

        CacheEntryPort cacheEntry = auraActive() ? auraCacheEntry() : null;
        AntiBotPort antiBotModule = antiBotMod();
        Vec3d vec = mc.player.getEntityPos();
        Vec3d otherVec = mc.player.getVelocity();
        PlayerEntity player = null;
        double value = Double.MAX_VALUE;

        for (PlayerEntity otherPlayer : mc.world.getPlayers()) {
            if (this.matchesLiving(otherPlayer) && this.isValidLiving(otherPlayer, cacheEntry, antiBotModule)) {
                double delta = vec.squaredDistanceTo(otherPlayer.getEntityPos());
                if (!(delta > 4096.0)) {
                    Vec3d nextVec = otherPlayer.getEntityPos().subtract(vec);
                    if (!(nextVec.dotProduct(otherVec) <= 0.0) && delta < value) {
                        value = delta;
                        player = otherPlayer;
                    }
                }
            }
        }

        return player;
    }

    private LivingEntity calculate(double value) {
        double delta = value * value;
        Vec3d vec = mc.player.getEyePos();
        LivingEntity otherEntity = this.createLivingEntity();
        if (this.matchesLiving(otherEntity) && this.acceptsLiving(otherEntity) && this.interpolateLiving(otherEntity, value)) {
            return otherEntity;
        }

        AttackAura attackAuraModule = attackAuraMod();
        if (!this.onlySAttackaura.get() || auraActive() && auraTarget() == null) {
            LivingEntity nextEntity = this.resolveLivingEntity();
            if (this.matchesLiving(nextEntity) && this.acceptsLiving(nextEntity) && this.interpolateLiving(nextEntity, value)) {
                return nextEntity;
            }

            if (this.matchesLiving(this.entity) && this.acceptsLiving(this.entity) && this.interpolateLiving(this.entity, value)) {
                return this.entity;
            }

            CacheEntryPort cacheEntry = auraActive() ? auraCacheEntry() : null;
            AntiBotPort antiBotModule = antiBotMod();
            boolean flag = cacheEntry != null && cacheEntry.isReady();
            LivingEntity prevEntity = null;
            double alpha = delta;

            for (Entity curEntity : flag ? mc.world.getEntities() : mc.world.getPlayers()) {
                if (curEntity instanceof LivingEntity tmpEntity && this.matchesLiving(tmpEntity) && this.acceptsLiving(tmpEntity) && this.isValidLiving(tmpEntity, cacheEntry, antiBotModule)) {
                    double scale = boxDistanceSqrTo(this.resolveBounds(tmpEntity), vec);
                    if (scale <= alpha && this.interpolateLiving(tmpEntity, value)) {
                        alpha = scale;
                        prevEntity = tmpEntity;
                    }
                }
            }

            return prevEntity;
        } else {
            return null;
        }
    }

    public boolean selectLiving(LivingEntity otherEntity) {
        if (!this.allows() || BotContext.background()) {
            return false;
        }

        if (!rageSupports() || mc.currentScreen != null || !this.matchesLiving(otherEntity)) {
            return false;
        }

        if (!this.shouldApply()) {
            return false;
        }

        if (this.mode != Mode.CHESTPLATE
            && this.mode != Mode.SHIELD_AXE
            && this.mode != Mode.MACE_RESTORE_WAIT) {
            ItemStack stack = mc.player.getMainHandStack();
            if (this.enabled && !mc.player.isOnGround()) {
                return true;
            }

            if (this.mode == Mode.MACE) {
                if (this.rageWidget.checkCondition() && !this.isValidItemStack(stack) && !mc.player.isOnGround() && mc.player.getVelocity().y < -0.05) {
                    return true;
                }

                if (this.rageWidget.canRun() && this.isValidItemStack(stack)) {
                    if (!this.matches() || isCoolingDownFor(mc.player, stack)) {
                        return true;
                    }

                    if (!this.hasTarget() && !mc.player.isOnGround() && this.checkLiving(otherEntity)) {
                        return true;
                    }
                }
            }

            if (this.rageWidget.shouldApply() && !this.rageWidget.readEnabled() && !this.rageWidget.verifyState() && !this.rageWidget.isValid()) {
                return true;
            }

            if (this.mode != Mode.NONE || this.rageWidget.shouldApply() || this.isReady() || mc.player.isUsingItem()) {
                return false;
            }

            if (this.isEntityValid(otherEntity) && this.isVisible() && this.hasTarget()) {
                RageWidget.SlotEntry slotEntry = this.selectLiving(otherEntity, true);
                if (slotEntry == null) {
                    return false;
                } else if (slotEntry.isHotbar() && slotEntry.slot() == mc.player.getInventory().getSelectedSlot()) {
                    return false;
                } else if (this.isValidLiving(otherEntity) && this.estimate() != -1) {
                    return false;
                } else if (slotEntry.isHotbar() && this.tikiDoUdara.get().intValue() == 0 && this.capacity == 0) {
                    return false;
                } else if (!mc.player.isOnGround() && mc.player.getVelocity().y < -0.05 && this.isValidLiving(otherEntity, slotEntry)) {
                    this.processLiving(otherEntity, true);
                    return this.mode == Mode.MACE && !this.isValid();
                } else {
                    return false;
                }
            } else {
                return false;
            }
        } else {
            return true;
        }
    }

    private boolean scanMutableBlockPos(double value, double delta, double alpha, double scale, double offset, BlockPos.Mutable pos) {
        int index = MathHelper.floor(value - scale);
        int size = MathHelper.floor(value + scale);
        int width = MathHelper.floor(delta + 0.15);
        int height = MathHelper.floor(delta + offset - 0.15);
        int color = MathHelper.floor(alpha - scale);
        int slot = MathHelper.floor(alpha + scale);

        for (int i = width; i <= height; i++) {
            for (int j = index; j <= size; j++) {
                for (int k = color; k <= slot; k++) {
                    pos.set(j, i, k);
                    VoxelShape voxelShape = mc.world.getBlockState(pos).getCollisionShape(mc.world, pos, ShapeContext.of(mc.player));
                    if (!voxelShape.isEmpty()
                        && j + voxelShape.getMax(Direction.Axis.X) > value - scale
                        && j + voxelShape.getMin(Direction.Axis.X) < value + scale
                        && i + voxelShape.getMax(Direction.Axis.Y) > delta + 0.15
                        && i + voxelShape.getMin(Direction.Axis.Y) < delta + offset - 0.15
                        && k + voxelShape.getMax(Direction.Axis.Z) > alpha - scale
                        && k + voxelShape.getMin(Direction.Axis.Z) < alpha + scale) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void select() {
        int index = mc.player.getInventory().getSelectedSlot();
        ItemStack stack = mc.player.getMainHandStack();
        if (index != this.stride) {
            this.stride = index;
            if (this.isValidItemStack(stack)) {
                this.depth = mc.player.age;
            }
        }

        if (this.isValidItemStack(stack)) {
            ItemCooldownManagerAccessor itemCooldownsAccessor = (ItemCooldownManagerAccessor)mc.player.getItemCooldownManager();
            if (itemCooldownsAccessor.getEntries().get(mc.player.getItemCooldownManager().getGroup(stack)) instanceof ItemCooldownManagerEntryAccessor instanceAccessor) {
                int size = instanceAccessor.invokeStartTick();
                int width = instanceAccessor.invokeEndTick();
                if (size != this.countCurrent || width != this.countLast) {
                    this.countCurrent = size;
                    this.countLast = width;
                    int height = width - size;
                    int color = itemCooldownsAccessor.getTick() - size;
                    if (height > 0 && color <= 4) {
                        int slot = mc.player.age;
                        boolean flag = this.depth != Integer.MIN_VALUE && slot - this.depth <= 5
                            || this.duration != Integer.MIN_VALUE && slot - this.duration <= 5;
                        boolean active = this.ticks == Integer.MIN_VALUE || slot - this.ticks > 5 || slot < this.ticks;
                        if ((flag && height <= 20 || active && height <= 30) && this.capacity != height) {
                            this.capacity = height;
                            this.handleText("EQUIP_CD duration=" + height + "t age=" + color + "t");
                        }
                    }
                }
            }
        }
    }

    private boolean matches() {
        int index = this.rageWidget.getLimit();
        if (index != Integer.MIN_VALUE && mc.player != null) {
            int size = this.rageWidget.readEnabled() ? this.tikiDoUdara.get().intValue() : Math.max(1, this.tikiDoUdara.get().intValue());
            return mc.player.age - index >= size;
        } else {
            return false;
        }
    }

    private boolean isReady() {
        return false;
    }

    private double computeTargetSnapshot(TargetSnapshot targetSnapshot, LivingEntity otherEntity) {
        double value = Math.max(targetSnapshot.landY(), otherEntity.getY());
        double delta = mc.player.getVelocity().y > 0.0 ? 0.0 : mc.player.fallDistance;
        return delta + Math.max(0.0, targetSnapshot.peakY() - value);
    }

    private boolean isValidLiving(LivingEntity otherEntity, RageWidget.SlotEntry slotEntry) {
        TargetSnapshot targetSnapshot = this.computeTargetSnapshot(otherEntity.getY() + otherEntity.getHeight());
        return targetSnapshot.ticksToLand() > this.calculateSlotEntry(slotEntry);
    }

    private boolean matchesLiving(LivingEntity otherEntity) {
        return otherEntity != null && otherEntity != mc.player && otherEntity.isAlive() && !otherEntity.isRemoved() && !otherEntity.isSpectator() && otherEntity.getEntityWorld() == mc.world;
    }

    private boolean isStackValid(ItemStack stack) {
        return isCoolingDownFor(mc.player, stack) && this.calculateItemStack(stack) > 30.0F;
    }

    private TargetSnapshot computeTargetSnapshot(double value) {
        double delta = mc.player.getX();
        double alpha = mc.player.getY();
        double scale = mc.player.getZ();
        double offset = Math.max(0.0, mc.player.getWidth() * 0.5 - 0.001);
        double factor = mc.player.getHeight();
        double ratio = this.distance.get().floatValue();
        Vec3d vec = mc.player.getVelocity();
        double dist = vec.x;
        double coord = vec.y;
        double amount = vec.z;
        double weight = mc.player.fallDistance;
        double x = alpha;
        int index = Integer.MAX_VALUE;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int i = 1; i <= 60; i++) {
            double y = alpha + coord;
            double z = delta + dist;
            double otherValue = scale + amount;
            if ((dist != 0.0 || amount != 0.0) && this.scanMutableBlockPos(z, alpha, otherValue, offset, factor, pos)) {
                dist = 0.0;
                amount = 0.0;
                z = delta;
                otherValue = scale;
            }

            delta = z;
            scale = otherValue;
            int size = MathHelper.floor(delta - offset);
            int width = MathHelper.floor(delta + offset);
            int height = MathHelper.floor(scale - offset);
            int color = MathHelper.floor(scale + offset);
            if (coord > 0.0) {
                double nextValue = alpha + factor;
                double prevValue = y + factor;
                int slot = MathHelper.floor(nextValue);
                int limit = MathHelper.floor(prevValue);
                double curValue = Double.POSITIVE_INFINITY;

                for (int j = slot; j <= limit; j++) {
                    for (int k = size; k <= width; k++) {
                        for (int idx = height; idx <= color; idx++) {
                            pos.set(k, j, idx);
                            VoxelShape voxelShape = mc.world.getBlockState(pos).getCollisionShape(mc.world, pos, ShapeContext.of(mc.player));
                            if (!voxelShape.isEmpty()
                                && !(k + voxelShape.getMax(Direction.Axis.X) <= delta - offset)
                                && !(k + voxelShape.getMin(Direction.Axis.X) >= delta + offset)
                                && !(idx + voxelShape.getMax(Direction.Axis.Z) <= scale - offset)
                                && !(idx + voxelShape.getMin(Direction.Axis.Z) >= scale + offset)) {
                                double tmpValue = j + voxelShape.getMin(Direction.Axis.Y);
                                if (nextValue <= tmpValue + 0.05 && prevValue >= tmpValue && tmpValue < curValue) {
                                    curValue = tmpValue;
                                }
                            }
                        }
                    }
                }

                if (curValue < Double.POSITIVE_INFINITY) {
                    alpha = curValue - factor;
                    coord = 0.0;
                } else {
                    alpha = y;
                }

                if (alpha > x) {
                    x = alpha;
                }

                weight = 0.0;
            } else if (!(coord < 0.0)) {
                alpha = y;
            } else {
                int len = MathHelper.floor(alpha);
                int step = MathHelper.floor(y);
                double altValue = Double.NEGATIVE_INFINITY;

                for (int n = len; n >= step; n--) {
                    for (int m = size; m <= width; m++) {
                        for (int row = height; row <= color; row++) {
                            pos.set(m, n, row);
                            VoxelShape otherVoxelShape = mc.world.getBlockState(pos).getCollisionShape(mc.world, pos, ShapeContext.of(mc.player));
                            if (!otherVoxelShape.isEmpty()
                                && !(m + otherVoxelShape.getMax(Direction.Axis.X) <= delta - offset)
                                && !(m + otherVoxelShape.getMin(Direction.Axis.X) >= delta + offset)
                                && !(row + otherVoxelShape.getMax(Direction.Axis.Z) <= scale - offset)
                                && !(row + otherVoxelShape.getMin(Direction.Axis.Z) >= scale + offset)) {
                                double subValue = n + otherVoxelShape.getMax(Direction.Axis.Y);
                                if (alpha >= subValue - 0.05 && y <= subValue && subValue > altValue) {
                                    altValue = subValue;
                                }
                            }
                        }
                    }
                }

                if (altValue > Double.NEGATIVE_INFINITY) {
                    weight += Math.max(0.0, alpha - altValue);
                    return new TargetSnapshot(weight, i, Math.min(index, i), x, altValue);
                }

                weight -= coord;
                alpha = y;
                if (index == Integer.MAX_VALUE && Double.isFinite(value) && alpha <= value + ratio) {
                    index = i;
                }
            }

            coord = (coord - 0.08) * 0.98;
            dist *= 0.91;
            amount *= 0.91;
        }

        return new TargetSnapshot(weight, 60, Math.min(index, 60), x, alpha);
    }

    private LivingEntity buildLivingEntity() {
        if (this.matchesLiving(this.entity)) {
            return this.entity;
        }

        LivingEntity otherEntity = this.createLivingEntity();
        return this.matchesLiving(otherEntity) ? otherEntity : this.resolveLivingEntity();
    }

    private void dispatch() {
        if (!this.shouldApply()) {
            boolean flag = mc.getNetworkHandler() != this.currentObject;
            this.refresh(flag);
            this.sync();
            this.obj = mc.player;
            this.object = mc.world;
            this.currentObject = mc.getNetworkHandler();
        }
    }

    private void tick() {
        if (this.mode == Mode.CHESTPLATE) {
            this.interval = 2;
        }

        this.mode = Mode.NONE;
        this.entity = null;
        this.livingEntity = null;
        this.count = 0;
        this.duration = Integer.MIN_VALUE;
    }

    private RageWidget.SlotEntry selectLiving(LivingEntity otherEntity, boolean flag) {
        if (mc.player != null && mc.world != null) {
            List nonNullList = mainInv();
            int index = mc.player.getInventory().getSelectedSlot();
            EnchantRegistryPort registryLookup = null;
            double value = Math.max(mc.player.fallDistance, 2.0);
            if (otherEntity != null && mc.player.getY() > otherEntity.getY()) {
                value = Math.max(value, mc.player.getY() - otherEntity.getY());
            }

            int size = Math.min(nonNullList.size(), 9);
            int width = this.calculateList(nonNullList, 0, size, index, otherEntity, value, registryLookup, flag);
            if (width != -1) {
                return new RageWidget.SlotEntry(width, null);
            }

            int height = this.calculateList(nonNullList, 9, nonNullList.size(), -1, otherEntity, value, registryLookup, flag);
            return height == -1 ? null : new RageWidget.SlotEntry(height, null);
        } else {
            return null;
        }
    }

    private void format(double value) {
        if (!this.rageWidget.isValid()) {
            if (!this.rageWidget.canRun()) {
                if (!this.rageWidget.shouldApply()) {
                    this.tick();
                } else if (this.calculate()) {
                    this.rageWidget.sync();
                    if (!this.rageWidget.shouldApply()) {
                        this.tick();
                    }
                }
            } else {
                ItemStack stack = mc.player.getMainHandStack();
                if (this.rageWidget.select() && this.isValidItemStack(stack)) {
                    if (this.isValidItemStack(stack) && isCoolingDownFor(mc.player, stack)) {
                        if (this.isStackValid(stack)) {
                            RageWidget.SlotEntry slotEntry = this.selectLiving(this.buildLivingEntity(), true);
                            if (slotEntry != null
                                && slotEntry.isHotbar()
                                && this.rageWidget.readEnabled()
                                && slotEntry.slot() != mc.player.getInventory().getSelectedSlot()
                                && this.rageWidget.select(slotEntry.slot(), false)) {
                                this.format();
                                this.count = 0;
                            } else {
                                this.rageWidget.sync();
                                if (!this.rageWidget.shouldApply()) {
                                    this.tick();
                                }
                            }
                        } else {
                            if (++this.count > 80 || this.calculate()) {
                                this.handleText("DROP_HOLD_CD rem=" + String.format(Locale.US, "%.1f", this.calculateItemStack(stack)));
                                this.rageWidget.sync();
                                if (!this.rageWidget.shouldApply()) {
                                    this.tick();
                                }
                            }
                        }
                    } else {
                        if (this.rageWidget.verifyState()
                            && this.matches()
                            && this.autoHit.get()
                            && this.isVisible()
                            && !this.enabled
                            && this.isValidItemStack(stack)
                            && this.hasTarget()
                            && (!mc.player.isUsingItem() || mc.player.getActiveItem().isOf(Items.SHIELD))) {
                            LivingEntity otherEntity = this.calculate(value);
                            if (otherEntity != null) {
                                if (mc.player.isUsingItem()) {
                                    this.rageWidget.isBlocked();
                                    return;
                                }

                                this.handleLiving(otherEntity, "auto_hold");
                                this.handle();
                                return;
                            }
                        }

                        if (++this.count > 80 || this.calculate()) {
                            this.handleText("DROP_HOLD holdTicks=" + this.count + " ground=" + mc.player.isOnGround());
                            this.rageWidget.sync();
                            if (!this.rageWidget.shouldApply()) {
                                this.tick();
                            }
                        }
                    }
                } else {
                    if (this.rageWidget.readEnabled()) {
                        this.elapsed = mc.player.age + 20;
                        this.sync();
                    } else {
                        this.rageWidget.sync();
                        if (!this.rageWidget.shouldApply()) {
                            this.tick();
                        }
                    }
                }
            }
        }
    }

    private LivingEntity resolveLivingEntity() {
        return mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity otherEntity ? otherEntity : null;
    }

    private int estimate() {
        if (mc.player == null) {
            return -1;
        }

        List nonNullList = mainInv();
        int index = Math.min(nonNullList.size(), 9);
        int size = mc.player.getInventory().getSelectedSlot();
        int width = -1;
        int height = -1;

        for (int i = 0; i < index; i++) {
            ItemStack stack = (ItemStack)nonNullList.get(i);
            if (!stack.isEmpty() && stack.getItem() instanceof AxeItem) {
                int color = this.measureItemStack(stack);
                if (color > height || color == height && i == size) {
                    height = color;
                    width = i;
                }
            }
        }

        return width;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.refresh(false);
        this.sync();
    }

    private boolean isVisible() {
        float value = (float)(double)this.delay.get();
        return value <= 0.0F ? true : System.currentTimeMillis() - this.timestamp >= (long)(value * 1000.0F);
    }

    private void handleText(String text) {
        if (this.otladka.get()) {
            LOGGER.info("[AutoMace] {}", text);
            alertText(text);
        }
    }

    private double interpolateItemStack(ItemStack stack, LivingEntity otherEntity, double value, EnchantRegistryPort registryLookup) {
        int index = this.selectRegistryLookup(registryLookup, enchantKey("density"), stack);
        int size = this.selectRegistryLookup(registryLookup, enchantKey("breach"), stack);
        int width = this.selectRegistryLookup(registryLookup, enchantKey("wind_burst"), stack);
        int height = this.selectRegistryLookup(registryLookup, enchantKey("sharpness"), stack);
        int color = this.selectRegistryLookup(registryLookup, enchantKey("fire_aspect"), stack);
        double delta = value <= 3.0 ? 4.0 * value : (value <= 8.0 ? 12.0 + 2.0 * (value - 3.0) : 22.0 + (value - 8.0));
        double alpha = 6.0 + delta + index * 0.5 * value + (height > 0 ? 0.5 * height + 0.5 : 0.0) + color * 1.5;
        double scale = otherEntity != null ? otherEntity.getArmor() : 16.0;
        double offset = otherEntity != null ? otherEntity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS) : 8.0;
        double factor = MathHelper.clamp(scale - 4.0 * alpha / (offset + 8.0), scale / 5.0, 20.0) / 25.0;
        double ratio = MathHelper.clamp(factor - size * 0.15, 0.0, 1.0);
        double dist = stack.isDamageable() ? 1.0 - (double)stack.getDamage() / Math.max(1, stack.getMaxDamage()) : 1.0;
        return alpha * (1.0 - ratio) + width * 1.5 + dist * 0.01;
    }

    private boolean isStackValid(ItemStack stack, boolean flag) {
        return !this.isValidItemStack(stack) ? false : !flag || !isCoolingDownFor(mc.player, stack);
    }

    private void onPacketReceiveEvent(EventPacket packetReceiveEvent) {
        if (this.otladka.get() && !BotContext.background()) {
            long time = System.nanoTime();
            long otherTime = time - this.lastTickMs;
            boolean flag = this.lastTickMs != 0L && otherTime >= 0L && otherTime <= 1000000000L;
            if (packetReceiveEvent.getPacket() instanceof PlaySoundS2CPacket clientboundSoundPacket && flag) {
                String text = clientboundSoundPacket.getSound().value().id().getPath();
                if (text.contains("villager") || text.contains("mace") || text.contains("shield") || text.contains("attack") || text.contains("deny")) {
                    long nextTime = otherTime / 1000000L;
                    LOGGER.info("[AutoMace] sound={} +{}ms pitch={}", text, nextTime, String.format(Locale.US, "%.2f", clientboundSoundPacket.getPitch()));
                }
            } else if (packetReceiveEvent.getPacket() instanceof CooldownUpdateS2CPacket cooldownPacket) {
                String otherText = cooldownPacket.cooldownGroup().getPath();
                if (otherText.contains("mace")) {
                    LOGGER.info("[AutoMace] cooldown={} duration={}t equipCd={}t", cooldownPacket.cooldownGroup(), cooldownPacket.cooldown(), this.capacity);
                }
            } else if (packetReceiveEvent.getPacket() instanceof DamageTiltS2CPacket eventPacket && flag && eventPacket.id() == this.level) {
                long prevTime = otherTime / 1000000L;
                LOGGER.info("[AutoMace] damageConfirmed target={} +{}ms", eventPacket.id(), prevTime);
            }
        }
    }

    private Vec3d resolveVec(float value, float delta, Vec3d vec) {
        Vec3d otherVec = mc.player.getRotationVector(delta, value);
        double alpha = Math.hypot(otherVec.x, otherVec.z);
        double scale = Math.hypot(vec.x, vec.z);
        double offset = delta * Math.PI / 180.0;
        double factor = Math.cos(offset);
        double ratio = factor * factor * Math.min(1.0, otherVec.length() / 0.4);
        Vec3d nextVec = vec.add(0.0, -0.08 + ratio * 0.06, 0.0);
        if (nextVec.y < 0.0 && alpha > 0.0) {
            double dist = nextVec.y * -0.1 * ratio;
            nextVec = nextVec.add(otherVec.x / alpha * dist, dist, otherVec.z / alpha * dist);
        }

        if (offset < 0.0 && alpha > 0.0) {
            double coord = scale * -Math.sin(offset) * 0.04;
            nextVec = nextVec.add(-otherVec.x / alpha * coord, coord * 3.2, -otherVec.z / alpha * coord);
        }

        if (alpha > 0.0) {
            nextVec = nextVec.add((otherVec.x / alpha * scale - nextVec.x) * 0.1, 0.0, (otherVec.z / alpha * scale - nextVec.z) * 0.1);
        }

        return nextVec.multiply(0.99, 0.98, 0.99);
    }

    private void handleLiving(LivingEntity otherEntity) {
        this.running = true;

        try {
            mc.interactionManager.attackEntity(mc.player, otherEntity);
            mc.player.swingHand(Hand.MAIN_HAND);
        } finally {
            this.running = false;
        }
    }

    private boolean isEntityValid(LivingEntity otherEntity, double value) {
        return !this.hasTarget() ? false : this.interpolateLiving(otherEntity, value);
    }

    private int selectRegistryLookup(EnchantRegistryPort registryLookup, EnchantKeyPort resourceKey, ItemStack stack) {
        return enchantLevel(resourceKey, stack);
    }

    private void handle() {
        if (!this.rageWidget.shouldApply()) {
            this.tick();
        } else {
            if (this.tikiDoVozvrata.get().intValue() <= 1) {
                this.rageWidget.sync();
                this.mode = this.rageWidget.shouldApply() ? Mode.MACE_RESTORE_WAIT : Mode.NONE;
                if (this.mode == Mode.NONE) {
                    this.tick();
                }
            } else {
                this.mode = Mode.MACE_RESTORE_WAIT;
            }
        }
    }

    private boolean interpolateLiving(LivingEntity otherEntity, double value) {
        Vec3d vec = mc.player.getEyePos();
        Box box = this.resolveBounds(otherEntity);
        if (boxDistanceSqrTo(box, vec) > value * value) {
            return false;
        }

        if (box.contains(vec)) {
            return true;
        }

        VectorSolverPort vectorSolverSpec = vectorSolver();
        Vec3d otherVec = otherEntity == this.createLivingEntity() && vectorSolverSpec.computeRotationMode() != null
            ? Vec3d.fromPolar(vectorSolverSpec.getVecValue().y, vectorSolverSpec.getVecValue().x)
            : mc.player.getRotationVector(mc.player.getPitch(), mc.player.getYaw());
        Vec3d nextVec = vec.add(otherVec.multiply(value));
        Optional opt = box.raycast(vec, nextVec);
        if (opt.isPresent()) {
            return this.isVecValid(vec, (Vec3d)opt.get());
        }

        Box otherBox = otherEntity.getBoundingBox();
        double delta = mc.player.getX() - mc.player.lastX - (otherEntity.getX() - otherEntity.lastX);
        double alpha = mc.player.getZ() - mc.player.lastZ - (otherEntity.getZ() - otherEntity.lastZ);
        double scale = Math.hypot(delta, alpha);
        if (scale > 1.0E-4 && scale <= 1.25) {
            double offset = Math.min(1.0, otherEntity.getWidth() / scale);
            otherBox = otherBox.stretch(delta * offset, 0.0, alpha * offset);
        }

        if (otherBox.raycast(vec, nextVec).isEmpty()) {
            return false;
        }

        Vec3d prevVec = box.getCenter();
        Vec3d curVec = new Vec3d(MathHelper.clamp(vec.x, box.minX, box.maxX), MathHelper.clamp(vec.y, box.minY, box.maxY), MathHelper.clamp(vec.z, box.minZ, box.maxZ));
        return prevVec.subtract(vec).dotProduct(otherVec) > 0.0 && this.isVecValid(vec, curVec);
    }

    private boolean calculate() {
        if (!mc.player.isOnGround()
            && !mc.player.isTouchingWater()
            && !mc.player.isInLava()
            && !mc.player.isClimbing()
            && !mc.player.isGliding()) {
            AttackAura attackAuraModule = attackAuraMod();
            if (this.onlySAttackaura.get() && !auraActive()) {
                return true;
            }

            double value = mc.player.getVelocity().y;
            LivingEntity otherEntity = this.matchesLiving(this.entity) ? this.entity : this.calculateLivingEntity(this.distance.get().floatValue());
            if (otherEntity == null) {
                return this.calculate(this.distance.get().floatValue()) == null;
            }

            double delta = Math.hypot(mc.player.getX() - otherEntity.getX(), mc.player.getZ() - otherEntity.getZ());
            return delta > 9.0 && mc.player.squaredDistanceTo(otherEntity) > 196.0 ? true : !this.hasTarget() && value <= 0.75 && !this.checkLiving(otherEntity);
        } else {
            return true;
        }
    }

    private void sync() {
        if (this.rageWidget.shouldApply()) {
            this.rageWidget.dispatch();
        }

        this.mode = Mode.NONE;
        this.entity = null;
        this.livingEntity = null;
        this.count = 0;
        this.interval = 0;
        this.duration = Integer.MIN_VALUE;
        this.elapsedMs = 0L;
        this.lastTickMs = 0L;
        this.level = -1;
        this.running = false;
    }

    private void processLiving(LivingEntity otherEntity, boolean flag) {
        if (this.rageWidget.isSupplierValid(() -> this.selectLiving(this.buildLivingEntity(), true), false, true, null, null)) {
            this.mode = Mode.MACE;
            this.entity = otherEntity;
            this.count = 0;
            this.duration = Integer.MIN_VALUE;
            if (flag) {
                this.rageWidget.apply();
                this.format();
                if (!this.rageWidget.shouldApply()) {
                    this.tick();
                }
            }
        }
    }

    private void refresh() {
        if (!this.rageWidget.shouldApply()) {
            this.tick();
        } else if (!this.rageWidget.isValid()) {
            if (!this.rageWidget.select()) {
                if (this.rageWidget.readEnabled()) {
                    this.elapsed = mc.player.age + 20;
                    this.sync();
                } else {
                    this.rageWidget.sync();
                    if (!this.rageWidget.shouldApply()) {
                        this.tick();
                    }
                }
            } else {
                int index = Math.max(1, this.tikiDoVozvrata.get().intValue());
                if (mc.player.age - this.ticks >= index) {
                    LivingEntity otherEntity = this.enabled ? null : this.findLivingEntity();
                    if (otherEntity != null) {
                        this.mode = Mode.MACE;
                        this.entity = otherEntity;
                        this.count = 0;
                        return;
                    }

                    this.handleText("RESTORE_REQ dtTicks=" + (mc.player.age - this.ticks));
                    this.rageWidget.sync();
                    if (this.rageWidget.shouldApply() && this.rageWidget.readEnabled() && mc.player.age > this.rageWidget.getLimit()) {
                        this.rageWidget.apply();
                    }

                    if (!this.rageWidget.shouldApply()) {
                        this.tick();
                    }
                }
            }
        }
    }

    private void tick(double value) {
        if (this.isVisible() && !this.enabled && !mc.player.isUsingItem()) {
            if (mc.player.age >= this.elapsed) {
                if (!mc.player.isOnGround()
                    && !mc.player.isGliding()
                    && !mc.player.isTouchingWater()
                    && !mc.player.isInLava()
                    && !mc.player.isClimbing()) {
                    double delta = mc.player.getVelocity().y;
                    boolean flag = delta < -0.15 && mc.player.fallDistance > 0.35F;
                    boolean active = delta <= 0.45 && (this.capacity > 0 || this.tikiDoUdara.get().intValue() > 0);
                    if (flag || active) {
                        LivingEntity otherEntity = this.calculateLivingEntity(value);
                        if (otherEntity != null) {
                            RageWidget.SlotEntry slotEntry = this.selectLiving(otherEntity, true);
                            if (slotEntry != null) {
                                if (!slotEntry.isHotbar() || slotEntry.slot() != mc.player.getInventory().getSelectedSlot()) {
                                    if (!slotEntry.isHotbar() || this.tikiDoUdara.get().intValue() != 0 || this.capacity != 0) {
                                        TargetSnapshot targetSnapshot = this.computeTargetSnapshot(otherEntity.getY() + otherEntity.getHeight());
                                        if (!(otherEntity.getY() > Math.max(mc.player.getY(), targetSnapshot.peakY()) + 0.5)) {
                                            double alpha = this.measure();
                                            if (flag || !(mc.player.getY() < otherEntity.getY() + Math.max(alpha, 1.8))) {
                                                if (!(targetSnapshot.fallDistance() <= alpha)) {
                                                    if (!(this.computeTargetSnapshot(targetSnapshot, otherEntity) <= alpha)) {
                                                        int index = this.calculateSlotEntry(slotEntry);
                                                        int size = Math.max(14, index + 6);
                                                        int width = Math.min(targetSnapshot.ticksToLand(), targetSnapshot.ticksToTarget());
                                                        if (width <= size) {
                                                            if (targetSnapshot.ticksToLand() > index) {
                                                                double scale = Math.hypot(
                                                                    mc.player.getX() - otherEntity.getX(), mc.player.getZ() - otherEntity.getZ()
                                                                );
                                                                double offset = Math.min(8.0, value + 1.5 + Math.min(width, 12) * 0.25);
                                                                if (!(scale > offset)) {
                                                                    this.handleText(
                                                                        "PRE_EQUIP hotbar="
                                                                            + slotEntry.isHotbar()
                                                                            + " estFall="
                                                                            + String.format(Locale.US, "%.2f", targetSnapshot.fallDistance())
                                                                            + " landIn="
                                                                            + width
                                                                            + "t hDist="
                                                                            + String.format(Locale.US, "%.2f", scale)
                                                                    );
                                                                    this.processLiving(otherEntity, true);
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean isReady(double value) {
        if (this.swapNagrudnika.get() && this.interval <= 0) {
            if (!mc.player.isGliding() || !mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                return false;
            } else if (bestChestplateSlotEncoded() == -1) {
                return false;
            } else {
                LivingEntity otherEntity = this.calculateLivingEntity();
                if (otherEntity != null && this.selectLiving(otherEntity, true) != null) {
                    int index = this.predsvapNagrudnika.get().intValue();
                    return !this.isEntityValid(otherEntity, index, value) ? false : this.isValid(true);
                } else {
                    return false;
                }
            }
        } else {
            return false;
        }
    }

    private boolean select(double value) {
        if (this.autoHit.get() && this.isVisible() && !this.enabled && this.hasTarget()) {
            boolean flag = mc.player.isUsingItem() && mc.player.getActiveItem().isOf(Items.SHIELD);
            if (mc.player.isUsingItem() && !flag) {
                return false;
            }

            LivingEntity otherEntity = this.calculate(value);
            if (otherEntity == null) {
                return false;
            }

            RageWidget.SlotEntry slotEntry = this.selectLiving(otherEntity, true);
            if (slotEntry == null) {
                return false;
            }

            int index = mc.player.getInventory().getSelectedSlot();
            if (slotEntry.isHotbar() && slotEntry.slot() == index) {
                if (isCoolingDownFor(mc.player, mc.player.getMainHandStack())) {
                    return false;
                } else if (flag) {
                    this.rageWidget.isBlocked();
                    return true;
                } else {
                    this.handleLiving(otherEntity, "manual_held");
                    return true;
                }
            } else {
                if (flag) {
                    this.rageWidget.isBlocked();
                    return true;
                }

                if (this.isValidLiving(otherEntity)) {
                    int size = this.estimate();
                    if (size != -1 && this.rageWidget.isCountValid(size, false)) {
                        this.mode = Mode.SHIELD_AXE;
                        this.livingEntity = otherEntity;
                        this.total = mc.player.age;
                        this.count = 0;
                        this.handleLiving(otherEntity);
                        return true;
                    }
                }

                if (slotEntry.isHotbar() && this.tikiDoUdara.get().intValue() == 0 && this.capacity == 0) {
                    boolean active = this.tikiDoVozvrata.get().intValue() <= 1;
                    if (this.rageWidget.isCountValid(slotEntry.slot(), active)) {
                        this.format();
                        this.handleLiving(otherEntity, "hotbar_0t");
                        this.handle();
                        return true;
                    } else {
                        return false;
                    }
                } else {
                    if (!this.isValidLiving(otherEntity, slotEntry)) {
                        return false;
                    }

                    this.processLiving(otherEntity, true);
                    return this.mode == Mode.MACE;
                }
            }
        } else {
            return false;
        }
    }

    @Override
    public void onDisable() {
        this.refresh(true);
        this.sync();
        super.onDisable();
    }

    private boolean isValid(boolean flag) {
        if (!this.rageWidget.isBooleanSupplierValid(this::canRun)) {
            return false;
        }

        this.mode = Mode.CHESTPLATE;
        this.count = 0;
        if (flag) {
            this.rageWidget.apply();
            if (!this.rageWidget.shouldApply()) {
                this.tick();
            }
        }

        return true;
    }

    private Box resolveBounds(LivingEntity otherEntity) {
        Box box = otherEntity.getBoundingBox();
        if (!(otherEntity instanceof PlayerEntity)) {
            return box;
        }

        Vec3d vec = codecBaseDelta(otherEntity).subtract(otherEntity.getEntityPos());
        double value = vec.lengthSquared();
        return value > 1.0E-8 && value <= 9.0 ? box.offset(vec) : box;
    }

    private boolean isEntityValid(LivingEntity otherEntity) {
        if (!this.onlySAttackaura.get()) {
            return true;
        }

        AttackAura attackAuraModule = attackAuraMod();
        if (!auraActive()) {
            return false;
        }

        LivingEntity nextEntity = auraTarget();
        if (nextEntity != null) {
            return nextEntity == otherEntity;
        }

        AntiBotPort antiBotModule = antiBotMod();
        return this.isValidLiving(otherEntity, auraCacheEntry(), antiBotModule);
    }

    private void refresh(boolean flag) {
        this.obj = null;
        this.object = null;
        if (flag) {
            this.currentObject = null;
            this.capacity = 0;
        }

        this.total = Integer.MIN_VALUE;
        this.enabled = false;
        this.ticks = Integer.MIN_VALUE;
        this.elapsed = Integer.MIN_VALUE;
        this.timestamp = 0L;
        this.stride = -1;
        this.depth = Integer.MIN_VALUE;
        this.countCurrent = Integer.MIN_VALUE;
        this.countLast = Integer.MIN_VALUE;
    }

    private int measureItemStack(ItemStack stack) {
        if (stack.isOf(Items.NETHERITE_AXE)) {
            return 5;
        } else if (stack.isOf(Items.DIAMOND_AXE)) {
            return 4;
        } else if (stack.isOf(Items.IRON_AXE)) {
            return 3;
        } else if (stack.isOf(Items.STONE_AXE)) {
            return 2;
        } else {
            return stack.isOf(Items.GOLDEN_AXE) ? 1 : 0;
        }
    }

    private int calculateList(List<ItemStack> stackList, int index, int size, int width, LivingEntity otherEntity, double value, EnchantRegistryPort registryLookup, boolean flag) {
        int height = -1;
        double delta = -1.0;
        if (width >= index && width < size) {
            ItemStack stack = (ItemStack)stackList.get(width);
            if (this.isStackValid(stack, flag)) {
                height = width;
                delta = this.interpolateItemStack(stack, otherEntity, value, registryLookup);
            }
        }

        for (int i = index; i < size; i++) {
            if (i != width) {
                ItemStack otherStack = (ItemStack)stackList.get(i);
                if (this.isStackValid(otherStack, flag)) {
                    double alpha = this.interpolateItemStack(otherStack, otherEntity, value, registryLookup);
                    if (alpha > delta + 1.0E-4) {
                        delta = alpha;
                        height = i;
                    }
                }
            }
        }

        return height;
    }

    private LivingEntity createLivingEntity() {
        AttackAura attackAuraModule = attackAuraMod();
        return auraActive() ? auraTarget() : null;
    }

    private boolean canRun() {
        if (!rageSupports()) {
            return false;
        }

        if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            return false;
        }

        int index = bestChestplateSlotEncoded();
        if (index < 0) {
            return false;
        }

        if (isHotbarSlotEncoded(index)) {
            swapSlots(decodeSlot(index), 6);
        } else {
            if (index < 9 || index >= 36) {
                return false;
            }

            int size = mc.player.getInventory().getSelectedSlot();
            if (size < 0 || size > 8) {
                return false;
            }

            swapSlots(size, index);
            swapSlots(size, 6);
            swapSlots(size, index);
        }

        if (!mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
            mc.player.stopGliding();
        }

        return true;
    }

    private static double interpolateBounds(double value, double delta, double alpha, Box box, double scale, double offset, double factor) {
        double ratio = MathHelper.clamp(value, box.minX + scale, box.maxX + scale);
        double dist = MathHelper.clamp(delta, box.minY + offset, box.maxY + offset);
        double coord = MathHelper.clamp(alpha, box.minZ + factor, box.maxZ + factor);
        double amount = value - ratio;
        double weight = delta - dist;
        double x = alpha - coord;
        return amount * amount + weight * weight + x * x;
    }

    private int calculateSlotEntry(RageWidget.SlotEntry slotEntry) {
        int index = Math.max(this.tikiDoUdara.get().intValue(), this.capacity);
        if (slotEntry.isHotbar()) {
            return index;
        }

        int size = (rageMatchesCount() != 0 ? rageCalculateCount() : 0) + 1;
        return Math.max(1, index) + size;
    }

    private LivingEntity findLivingEntity() {
        ItemStack stack = mc.player.getMainHandStack();
        if (!this.isValidItemStack(stack) || this.isStackValid(stack)) {
            return null;
        }

        if (!mc.player.isOnGround()
            && !mc.player.isGliding()
            && !mc.player.isTouchingWater()
            && !mc.player.isInLava()
            && !mc.player.isClimbing()) {
            double value = mc.player.getVelocity().y;
            boolean flag = value > 0.75;
            boolean active = value < -0.15 && mc.player.fallDistance > 0.35F;
            if (!flag && !active) {
                return null;
            } else {
                LivingEntity otherEntity = this.calculateLivingEntity(this.distance.get().floatValue());
                if (otherEntity == null || mc.player.squaredDistanceTo(otherEntity) > 196.0) {
                    return null;
                } else {
                    return !flag && !this.checkLiving(otherEntity) ? null : otherEntity;
                }
            }
        } else {
            return null;
        }
    }

    private boolean checkLiving(LivingEntity otherEntity) {
        if (otherEntity != null && !mc.player.isOnGround()) {
            TargetSnapshot targetSnapshot = this.computeTargetSnapshot(otherEntity.getY() + otherEntity.getHeight());
            double value = this.measure();
            return targetSnapshot.fallDistance() > value && this.computeTargetSnapshot(targetSnapshot, otherEntity) > value;
        } else {
            return false;
        }
    }

    private boolean hasTarget() {
        return !mc.player.isOnGround()
                && !mc.player.isGliding()
                && !mc.player.isTouchingWater()
                && !mc.player.isInLava()
                && !mc.player.isClimbing()
            ? mc.player.fallDistance > this.measure()
            : false;
    }

    private boolean isValid() {
        if (this.rageWidget.canRun() && this.rageWidget.verifyState() && this.matches()) {
            ItemStack stack = mc.player.getMainHandStack();
            return this.isValidItemStack(stack) && !isCoolingDownFor(mc.player, stack);
        } else {
            return false;
        }
    }

    private float measure() {
        return (float) Math.max(this.minHeight.get(), 1.5);
    }

    private boolean isValidLiving(LivingEntity otherEntity) {
        return this.breakShield.get() && otherEntity.isBlocking() && otherEntity.getActiveItem().isOf(Items.SHIELD);
    }

    private void apply() {
        if (!BotContext.background()) {
            if (autoMaceTargetHovered()) {
                if (this.rageWidget.shouldApply() || this.mode != Mode.NONE) {
                    this.sync();
                }
            } else if (!rageSupports()) {
                this.refresh(mc.getNetworkHandler() != this.currentObject);
                this.sync();
            } else {
                this.dispatch();
                if (mc.player.isOnGround()
                    || mc.player.getVelocity().y > 0.1
                    || mc.player.isGliding()
                    || mc.player.isTouchingWater()
                    || mc.player.isClimbing()) {
                    this.enabled = false;
                }

                this.select();
                if (this.interval > 0) {
                    this.interval--;
                }

                if (mc.player.isOnGround()) {
                    this.elapsed = Integer.MIN_VALUE;
                }

                if (mc.currentScreen == null) {
                    boolean flag = this.rageWidget.shouldApply();
                    if (flag) {
                        this.rageWidget.apply();
                        this.format();
                        if (!this.rageWidget.shouldApply()) {
                            this.tick();
                        }
                    } else if (this.mode != Mode.NONE) {
                        this.tick();
                    }

                    double value = this.distance.get().floatValue();
                    if (this.mode != Mode.CHESTPLATE) {
                        if (this.mode == Mode.SHIELD_AXE) {
                            this.update(value);
                        } else if (this.mode == Mode.MACE_RESTORE_WAIT) {
                            this.refresh();
                        } else if (this.mode == Mode.MACE) {
                            this.format(value);
                        } else if (!this.isReady()) {
                            if (!this.isReady(value)) {
                                if (!this.select(value)) {
                                    this.tick(value);
                                }
                            }
                        }
                    }
                } else {
                    if (this.rageWidget.shouldApply() || this.mode != Mode.NONE) {
                        this.sync();
                    }
                }
            }
        }
    }

    private float calculateItemStack(ItemStack stack) {
        return cooldownRemainingSeconds(stack) * 20.0F;
    }

    private boolean isEntityValid(LivingEntity otherEntity, int index, double value) {
        double delta = (value + 0.5) * (value + 0.5);
        double alpha = mc.player.getX();
        double scale = mc.player.getY();
        double offset = mc.player.getZ();
        double factor = mc.player.getStandingEyeHeight();
        Vec3d vec = mc.player.getVelocity();
        double ratio = vec.x;
        double dist = vec.y;
        double coord = vec.z;
        Box box = otherEntity.getBoundingBox();
        Vec3d otherVec = otherEntity.getVelocity();
        double amount = otherVec.x;
        double weight = otherEntity.isOnGround() ? 0.0 : otherVec.y;
        double x = otherVec.z;
        double y = 0.0;
        double z = 0.0;
        double otherValue = 0.0;

        for (int i = 1; i <= index; i++) {
            if (i == 1) {
                Vec3d nextVec = this.resolveVec(mc.player.getYaw(), mc.player.getPitch(), new Vec3d(ratio, dist, coord));
                ratio = nextVec.x;
                dist = nextVec.y;
                coord = nextVec.z;
            } else {
                dist = (dist - 0.08) * 0.98;
                ratio *= 0.91;
                coord *= 0.91;
            }

            alpha += ratio;
            scale += dist;
            offset += coord;
            if (!otherEntity.isOnGround()) {
                weight = (weight - 0.08) * 0.98;
            }

            amount *= 0.91;
            x *= 0.91;
            y += amount;
            z += weight;
            otherValue += x;
            double nextValue = interpolateBounds(alpha, scale + factor, offset, box, y, z, otherValue);
            if (nextValue <= delta) {
                return true;
            }
        }

        return false;
    }

    private boolean isVecValid(Vec3d vec, Vec3d otherVec) {
        BlockHitResult hit = mc.world.raycast(new RaycastContext(vec, otherVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || hit.getPos().squaredDistanceTo(vec) >= vec.squaredDistanceTo(otherVec);
    }

    private boolean shouldApply() {
        return mc.player == this.obj && mc.world == this.object && mc.getNetworkHandler() == this.currentObject;
    }

    private boolean isValidItemStack(ItemStack stack) {
        return !stack.isEmpty() && stack.isOf(Items.MACE);
    }

    private void format() {
        int index = this.rageWidget.getLimit();
        if (index != Integer.MIN_VALUE && index != this.duration) {
            this.duration = index;
            this.elapsedMs = System.nanoTime();
            this.handleText("EQUIP hotbar=" + this.rageWidget.readEnabled() + " tick=" + index + " fall=" + String.format(Locale.US, "%.2f", mc.player.fallDistance));
        }
    }

    private record TargetSnapshot(double fallDistance, int ticksToLand, int ticksToTarget, double peakY, double landY) {
    }

    private enum Mode {
        NONE,
        CHESTPLATE,
        SHIELD_AXE,
        MACE,
        MACE_RESTORE_WAIT;
    }

    // ---- RealClient port helpers (Dimasik utilities inlined/adapted) ----
    private static CacheEntryPort CACHE_ENTRY_PORT = new CacheEntryPort();
    private static final class CacheEntryPort {
        boolean isValid() { return true; }
        boolean readEnabled() { return true; }
        boolean isRunning() { return false; }
        boolean isReady() { return false; }
    }
    private static final class AntiBotPort {
        boolean allows() { return false; }
    }
    private AntiBotPort antiBotMod() { return new AntiBotPort(); }
    private boolean autoMaceTargetHovered() { return false; }
    private boolean guiMoveLegit() {
        try { return RealClient.get != null && RealClient.get.manager != null && RealClient.get.manager.get(GuiMove.class) != null && RealClient.get.manager.get(GuiMove.class).enable; } catch (Throwable ignored) { return false; }
    }
    private static Object guiMovePort() { return null; }
    private static Object noSlowPort() { return null; }
    private void visualAdapterUpdate(Object obj) { }
    private boolean visualAdapterReady(Object obj) { return true; }
    private AttackAura auraPort() {
        try { return AttackAura.getInstance(); } catch (Throwable ignored) { return null; }
    }
    private AttackAura attackAuraMod() { return auraPort(); }
    private AttackAura attackAura() { return auraPort(); }
    private boolean allows() { return this.enable; }
    private double boxDistanceSqrTo(Box box, Vec3d vec) {
        double dx = Math.max(box.minX - vec.x, Math.max(0.0, vec.x - box.maxX));
        double dy = Math.max(box.minY - vec.y, Math.max(0.0, vec.y - box.maxY));
        double dz = Math.max(box.minZ - vec.z, Math.max(0.0, vec.z - box.maxZ));
        return dx * dx + dy * dy + dz * dz;
    }
    private boolean auraActive() { AttackAura a = auraPort(); return a != null && a.isEnabled(); }
    private LivingEntity auraTarget() { AttackAura a = auraPort(); return a == null ? null : a.getTarget(); }
    private CacheEntryPort auraCacheEntry() { return CACHE_ENTRY_PORT; }
    private CacheEntryPort auraCacheEntryOrNull() { return auraActive() ? CACHE_ENTRY_PORT : null; }
    private boolean auraReady() { AttackAura a = auraPort(); return a != null && a.enable; }
    private void auraPreparePort() { }
    private void auraSyncPort() { }
    private boolean auraEnabledPort() { AttackAura a = auraPort(); return a != null && a.isEnabled(); }
    private void auraSetEnabledPort(boolean flag) { }
    private Object moduleManagerPort() { return null; }
    private void auraComputeRotationPort(LivingEntity entity, Vec3d vec, Object rotation, boolean flag) { }
    private void auraApplyRotationPort(Object rotation) { }
    private void auraApplyMovementPort(EventInput event, LivingEntity entity) { }
    private void auraApplyMovementPort(MovementInputPort event, LivingEntity entity) { }
    private boolean isBotLiving(LivingEntity entity) { return entity instanceof PlayerEntity p && AntiBot.shouldIgnore(p); }
    private boolean isFakePlayer(PlayerEntity player) { return player != null && player.getId() < 0; }
    private boolean networkHandlerSprinting() { return mc.player != null && mc.player.isSprinting(); }
    private boolean networkHandlerMoving() { return mc.player != null && mc.player.input != null && mc.player.input.getMovementInput().x != 0.0F || mc.player != null && mc.player.input != null && mc.player.input.getMovementInput().y != 0.0F; }
    private static final VectorSolverPort SOLVER_PORT = new VectorSolverPort();
    private VectorSolverPort vectorSolver() {
        try {
            Angle a = AngleConnection.INSTANCE.getRotation();
            SOLVER_PORT.vecValue.set(a.getYaw(), a.getPitch());
            SOLVER_PORT.vec.set(a.getYaw(), a.getPitch());
        } catch (Throwable ignored) { }
        return SOLVER_PORT;
    }
    private boolean isCoolingDownFor(Entity holder, ItemStack stack) {
        if (holder instanceof PlayerEntity p) return p.getItemCooldownManager().isCoolingDown(stack);
        return isCoolingDown(stack);
    }
    private Vector2f currentRotationVec() { try { Angle a = AngleConnection.INSTANCE.getRotation(); return a == null ? new Vector2f() : new Vector2f(a.getYaw(), a.getPitch()); } catch (Throwable ignored) { return new Vector2f(); } }
    private Vector2f targetRotationVec() { return currentRotationVec(); }
    private void rotationSetCurrent(float yaw, float pitch) { try { AngleConnection.INSTANCE.setRotation(new Angle(yaw, pitch)); } catch (Throwable ignored) { } }
    private void rotationSetTarget(float yaw, float pitch) { rotationSetCurrent(yaw, pitch); }
    private void controllerValidateRotation(Object rotation) { }
    private void controllerUpdateRotation(Object rotation) { }
    private static boolean noSlowShouldApply() { return true; }
    private static boolean guiMoveReady() { return false; }
    private static boolean guiMoveModeIs(String mode) { return false; }
    private static final class AnchorScannerStatePort {
        private int count = 0;
        void update() { this.count = 0; }
        boolean isCountValid(int index) { return true; }
    }
    private static java.util.List<ItemStack> mainInv() { return mc.player != null ? new java.util.ArrayList<>(mc.player.getInventory().getMainStacks()) : java.util.List.of(); }
    private int argbOf(int r, int g, int b, int a) { return (a << 24) | (r << 16) | (g << 8) | b; }
    private static final class MovementInputPort {
        float value; float amount;
        boolean running; boolean visible; boolean dirty; boolean locked; boolean pending; boolean initialized; boolean paused; boolean sprint;
        boolean readEnabled() { return value == 0.0F && amount == 0.0F && !running && !visible && !dirty && !locked && !pending && !initialized && !paused; }
        void assignEnabled(boolean flag) { if (flag) { value = 0.0F; amount = 0.0F; running = visible = dirty = locked = pending = initialized = paused = false; } }
        void update(boolean flag) { sprint = flag; }
        boolean isSprint() { return sprint; }
        void setSprint(boolean flag) { this.sprint = flag; }
        boolean isRunning() { return running; }
        void setRunning(boolean flag) { this.running = flag; }
        boolean isVisible() { return visible; }
        void setVisible(boolean flag) { this.visible = flag; }
        boolean isDirty() { return dirty; }
        void setDirty(boolean flag) { this.dirty = flag; }
        boolean isLocked() { return locked; }
        void setLocked(boolean flag) { this.locked = flag; }
        boolean isPending() { return pending; }
        void setPending(boolean flag) { this.pending = flag; }
        boolean isInitialized() { return initialized; }
        void setInitialized(boolean flag) { this.initialized = flag; }
        boolean isPaused() { return paused; }
        void setPaused(boolean flag) { this.paused = flag; }
        float getAmount() { return amount; }
        void setAmount(float v) { this.amount = v; }
        float readValue() { return value; }
        void assignValue(float v) { this.value = v; }
    }
    private MovementInputPort movementFromEvent(EventInput event) {
        MovementInputPort p = new MovementInputPort();
        p.assignValue(event.getForward()); p.setAmount(event.getStrafe());
        p.setRunning(event.getForward() > 0.0F); p.setVisible(event.getForward() < 0.0F);
        p.setDirty(event.getStrafe() > 0.0F); p.setLocked(event.getStrafe() < 0.0F);
        p.setPending(event.isJump()); p.setInitialized(event.isSneak()); p.setPaused(event.isSprint());
        p.setSprint(event.isSprint());
        event.setForward(p.readValue()); event.setStrafe(p.getAmount());
        event.setJump(p.isPending()); event.setSneak(p.isInitialized()); event.setSprint(p.isPaused() || p.isSprint());
        return p;
    }
    private void applyMovementToEvent(EventInput event, MovementInputPort p) {
        event.setForward(p.readValue()); event.setStrafe(p.getAmount());
        event.setJump(p.isPending()); event.setSneak(p.isInitialized()); event.setSprint(p.isPaused());
    }
    private Object clientManagersPort() { return null; }
    private Object serviceRegistryPort() { return null; }
    private void alertText(String text) { if (mc.player != null) mc.player.sendMessage(net.minecraft.text.Text.literal(text), false); }
    private boolean isCoolingDown(ItemStack stack) { return mc.player != null && stack != null && !stack.isEmpty() && mc.player.getItemCooldownManager().isCoolingDown(stack); }
    private float cooldownRemainingSeconds(ItemStack stack) {
        if (mc.player == null || stack == null || stack.isEmpty()) return 0.0F;
        try {
            realclient.mixin.ItemCooldownManagerAccessor accessor = (realclient.mixin.ItemCooldownManagerAccessor) mc.player.getItemCooldownManager();
            Object entry = accessor.getEntries().get(mc.player.getItemCooldownManager().getGroup(stack));
            if (entry == null) return 0.0F;
            int end = ((realclient.mixin.ItemCooldownManagerEntryAccessor) entry).invokeEndTick();
            return Math.max((end - accessor.getTick()) / 20.0F, 0.0F);
        } catch (Throwable ignored) { return 0.0F; }
    }
    private int findItemSlot(net.minecraft.item.Item item) {
        if (mc.player == null) return -1;
        int index = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem().equals(item)) { index = i; break; }
        }
        return index >= 0 && index < 9 ? index + 36 : index;
    }
    private static boolean isHotbarSlotEncoded(int index) { return index >= 36 && index <= 44; }
    private static int decodeSlot(int index) { return index >= 36 ? index - 36 : index; }
    private static int lastSelectedSlotCache = -1;
    private static void noteSelectedSlot(int index) { if (index >= 0 && index <= 8) lastSelectedSlotCache = index; }
    private void swapSlots(int index, int size) {
        if (mc.player == null || mc.interactionManager == null || !mc.player.isAlive()) return;
        if (mc.player.playerScreenHandler != mc.player.currentScreenHandler) return;
        if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return;
        if (!(index == 40 || index >= 0 && index <= 8)) return;
        if (size < 0 || size >= mc.player.currentScreenHandler.slots.size()) return;
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, size, index, net.minecraft.screen.slot.SlotActionType.SWAP, mc.player);
    }
    private static void sendSelectedSlotPort() {
        if (mc.player != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(mc.player.getInventory().getSelectedSlot()));
        }
    }
    private void stopUsingItemPort() { if (mc.interactionManager != null && mc.player != null) mc.interactionManager.stopUsingItem(mc.player); }
    private static float axisImpulse(boolean positive, boolean negative) { return positive == negative ? 0.0F : (positive ? 1.0F : -1.0F); }
    private static float gcdQuantize(float value) {
        if (mc.player == null) return value;
        double sens = mc.options.getMouseSensitivity().getValue();
        double f = sens * 0.6 + 0.2;
        double gcd = f * f * f * 8.0 * 0.15;
        if (!(gcd > 0.0) || !Double.isFinite(gcd)) return value;
        return (float) (Math.round(value / gcd) * gcd);
    }
    private float effectiveHealth(LivingEntity entity) { return entity == null ? 0.0F : entity.getHealth() + entity.getAbsorptionAmount(); }
    private int bestChestplateSlotEncoded() {
        if (mc.player == null) return -1;
        int best = -1; int bestScore = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty() || stack.isOf(Items.ELYTRA)) continue;
            net.minecraft.component.type.EquippableComponent eq = stack.get(net.minecraft.component.DataComponentTypes.EQUIPPABLE);
            if (eq != null && eq.slot() == EquipmentSlot.CHEST) {
                int score = chestplateScore(stack);
                if (score > bestScore) { bestScore = score; best = i; }
            }
        }
        return best >= 0 && best < 9 ? best + 36 : best;
    }
    private int chestplateScore(ItemStack stack) {
        if (stack.isOf(Items.NETHERITE_CHESTPLATE)) return 5;
        if (stack.isOf(Items.DIAMOND_CHESTPLATE)) return 4;
        if (stack.isOf(Items.IRON_CHESTPLATE)) return 3;
        if (stack.isOf(Items.CHAINMAIL_CHESTPLATE)) return 2;
        if (stack.isOf(Items.GOLDEN_CHESTPLATE)) return 1;
        if (stack.isOf(Items.LEATHER_CHESTPLATE)) return 1;
        return 0;
    }
    private Vec3d codecBaseDelta(LivingEntity entity) {
        if (entity == null) return Vec3d.ZERO;
        try { return entity.getLerpedPos(1.0F).subtract(entity.getEntityPos()); } catch (Throwable ignored) { return Vec3d.ZERO; }
    }
    private double gravityOf(Entity entity) { return entity == null ? 0.08 : 0.08; }
    private float pickRadius(Entity entity) { return 0.0F; }
    private Vec3d collidePort(Entity entity, Vec3d movement, Box box) {
        if (entity == null || mc.world == null) return movement;
        Box moved = box.offset(movement);
        // Yarn world collision approximation via block space emptiness along movement (closest port without Entity.collideBoundingBox)
        if (!mc.world.isBlockSpaceEmpty(entity, moved)) {
            return new Vec3d(movement.x, Math.min(movement.y, 0.0), movement.z);
        }
        return movement;
    }
    private boolean boxValidPort(Box box) { return box != null; }
    private float fluidHeightAt(BlockPos pos) {
        try { return mc.world.getFluidState(pos).getHeight(mc.world, pos); } catch (Throwable ignored) { return 0.0F; }
    }
    private List<FireworkRocketEntity> fireworksIn(Box box) {
        List<FireworkRocketEntity> out = new ArrayList<>();
        if (mc.world == null) return out;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof FireworkRocketEntity f && f.isAlive() && box.intersects(f.getBoundingBox())) out.add(f);
        }
        return out;
    }
    private boolean fireworkAttachedTo(FireworkRocketEntity firework, Entity entity) {
        return firework != null && entity != null && firework.getOwner() == entity;
    }
    private List<Entity> entitiesForTiming(Box box) {
        List<Entity> out = new ArrayList<>();
        if (mc.world == null) return out;
        for (Entity e : mc.world.getEntities()) {
            if (e != null && e != mc.player && e.isAlive() && !e.isSpectator() && !(e instanceof EnderPearlEntity) && e.canBeHitByProjectile() && box.intersects(e.getBoundingBox())) out.add(e);
        }
        return out;
    }

    private static final class TrackerSlotEntryPort { int slot; TrackerSlotEntryPort() { } TrackerSlotEntryPort(int s) { this.slot = s; } int slot() { return slot; } int slotIndex() { return slot; } }
    private static final class TrackerCacheEntryPort { boolean isReady() { return false; } boolean isValid() { return true; } boolean select() { return false; } }
    // ---- VectorSolver / RotationMode / sensitivity ports ----
    private static final class VectorSolverPort {
        private final org.joml.Vector2f vec = new org.joml.Vector2f();
        private final org.joml.Vector2f vecValue = new org.joml.Vector2f();
        org.joml.Vector2f getVec() { return vec; }
        org.joml.Vector2f getVecValue() { return vecValue; }
        Object computeRotationMode() { return null; }
        boolean isValid() { return false; }
    }
    private static class RotationModePort {
        protected Vec3d vec3;
        protected boolean enabledLast;
        private boolean muted;
        private boolean enabledCurrent;
        RotationModePort(Vec3d vec) { this.vec3 = vec; }
        boolean isMuted() { return muted; }
        void setMuted(boolean flag) { this.muted = flag; }
        void setEnabledCurrent(boolean flag) { this.enabledCurrent = flag; }
        boolean isEnabledCurrent() { return enabledCurrent; }
        boolean canRun() { return false; }
        boolean hasTarget() { return true; }
        void handleVec(Vec3d vec) { this.vec3 = vec; this.enabledLast = false; }
        org.joml.Vector2f resolveVector2f() { return new org.joml.Vector2f(); }
        org.joml.Vector2f resolveVector2f(org.joml.Vector2f a, org.joml.Vector2f b) { return new org.joml.Vector2f(); }
        org.joml.Vector2f resolveVector2f(org.joml.Vector2f a, org.joml.Vector2f b, float v) { return resolveVector2f(a, b); }
    }
    private static final class EnchantRegistryPort { }
    private static final class EnchantKeyPort {
        private final String path;
        EnchantKeyPort(String path) { this.path = path; }
    }
    private EnchantKeyPort enchantKey(String path) { return new EnchantKeyPort(path); }
    private int enchantLevel(EnchantKeyPort key, ItemStack stack) {
        if (mc.world == null || key == null || stack == null || stack.isEmpty()) return 0;
        try {
            var registry = mc.world.getRegistryManager().getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
            var entry = registry.getOptional(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.ENCHANTMENT, net.minecraft.util.Identifier.of("minecraft", key.path)));
            return entry.map(e -> net.minecraft.enchantment.EnchantmentHelper.getLevel(e, stack)).orElse(0);
        } catch (Throwable ignored) { return 0; }
    }

    // ---- constructor / settings registration ----
    public AutoMace() {
        addSettings(minHeight, distance, tikiDoUdara, tikiDoVozvrata, delay, onlySAttackaura, autoHit, breakShield, swapNagrudnika, predsvapNagrudnika, otladka);
    }
    // ---- events ----
    @EventInit(0)
    public void onPlayerTickPort(EventUpdate event) { if (mc.player != null) this.apply(); }
    @EventInit(4)
    public void onMovementInputPort(EventInput event) { MovementInputPort p = movementFromEvent(event); this.rageWidget.onMovementInputEvent(p); applyMovementToEvent(event, p); }
    @EventInit(4)
    public void onSetSprintingPort(EventInput event) { MovementInputPort p = movementFromEvent(event); this.rageWidget.onSetSprintingEvent(p); event.setSprint(p.isSprint()); }
    @EventInit(4)
    public void onAttackPort(AttackEvent event) { this.onAttackEntityEvent(event); }
    @EventInit
    public void onPacketPort(EventPacket event) { if (event.isReceive()) this.onPacketReceiveEvent(event); }

    // ---- RageWidget wholesale port ----
    private final class RageWidget {

    private final Object obj = new Object();
    private Object object;
    private Object currentObject;
    private Object lastObject;
    private Supplier<RageWidget.SlotEntry> supplier;
    private BooleanSupplier booleanSupplier;
    private BooleanSupplier currentBooleanSupplier;
    private Consumer<RageWidget.NotFoundMode> consumer;
    private RageWidget.Stage stage = RageWidget.Stage.IDLE;
    private int count;
    private int total;
    private int limit = Integer.MIN_VALUE;
    private int ticks = -1;
    private int delay = -1;
    private int interval = -1;
    private boolean enabled;
    private boolean running;
    private boolean visible;
    private boolean dirty;
    private boolean locked;
    private boolean pending;
    private ItemStack stack = ItemStack.EMPTY;
    private ItemStack itemStack = ItemStack.EMPTY;
    private TrackerSlotEntryPort slotEntry;
    private TrackerCacheEntryPort cacheEntry;
    private int duration = -1;

    private void reset() {
        if (this.accepts() && this.ticks >= 0 && this.ticks <= 8) {
            if (this.cacheEntry != null) {
                if (this.cacheEntry.isReady() && this.isVisible() && mc.currentScreen == null) {
                    ItemStack otherStack = this.slotEntry != null ? mc.player.playerScreenHandler.getSlot(this.slotEntry.slot()).getStack().copy() : ItemStack.EMPTY;
                    boolean flag = this.cacheEntry.isValid();
                    boolean active = this.slotEntry != null && !ItemStack.areEqual(mc.player.playerScreenHandler.getSlot(this.slotEntry.slot()).getStack(), otherStack);
                    if (flag || active) {
                        send();
                    }

                    if (mc.player.getInventory().getSelectedSlot() == this.duration) {
                        handle(this.ticks);
                    }
                }

                this.cacheEntry = null;
            } else if (this.pending
                && this.isVisible()
                && mc.currentScreen == null
                && this.interval >= 9
                && this.interval < mc.player.playerScreenHandler.slots.size()) {
                ItemStack nextStack = mc.player.getInventory().getStack(this.ticks);
                ItemStack prevStack = mc.player.playerScreenHandler.getSlot(this.interval).getStack();
                if ((nextStack.isEmpty() || this.isStackValid(nextStack, this.stack)) && ItemStack.areEqual(prevStack, this.itemStack)) {
                    swapSlots(this.ticks, this.interval);
                    send();
                }

                this.pending = false;
            } else {
                if (this.enabled && this.delay >= 0 && mc.player.getInventory().getSelectedSlot() == this.delay) {
                    handle(this.ticks);
                }
            }
        }
    }

    private void process() {
        boolean flag = this.running;
        boolean active = this.locked;
        this.running = false;
        this.locked = false;
        this.update(false);
        visualAdapterUpdate(this.obj);
        if (flag) {
            this.execute();
        }

        if (active && mc.currentScreen == null) {
            mc.options.useKey.setPressed(isKeyBindingValid(mc.options.useKey));
        }

        this.object = null;
        this.currentObject = null;
        this.lastObject = null;
        this.supplier = null;
        this.booleanSupplier = null;
        this.currentBooleanSupplier = null;
        this.consumer = null;
        this.stage = RageWidget.Stage.IDLE;
        this.count = 0;
        this.total = 0;
        this.limit = Integer.MIN_VALUE;
        this.ticks = -1;
        this.delay = -1;
        this.interval = -1;
        this.enabled = false;
        this.visible = false;
        this.dirty = false;
        this.pending = false;
        this.stack = ItemStack.EMPTY;
        this.itemStack = ItemStack.EMPTY;
        this.slotEntry = null;
        this.cacheEntry = null;
        this.duration = -1;
    }

    private void refresh() {
        this.object = mc.player;
        this.currentObject = mc.world;
        this.lastObject = mc.getNetworkHandler();
    }

    private static int calculateObject(Object guiMoveModule) {
        return 1;
    }

    private void applyNotFoundMode(RageWidget.NotFoundMode notFoundMode) {
        Consumer otherConsumer = this.consumer;
        this.consumer = null;
        if (otherConsumer != null) {
            otherConsumer.accept(notFoundMode);
        }
    }

    private boolean isEligible() {
        if (mc.player != null && !mc.player.isSprinting() && !networkHandlerMoving()) {
            net.minecraft.util.PlayerInput input = mc.player.input.playerInput;
            return !input.forward() && !input.backward() && !input.left() && !input.right() && !input.jump() && !input.sprint();
        } else {
            return false;
        }
    }

    public boolean isBooleanSupplierValid(BooleanSupplier otherBooleanSupplier) {
        if (otherBooleanSupplier != null && this.stage == RageWidget.Stage.IDLE && supports()) {
            this.refresh();
            this.supplier = null;
            this.visible = true;
            this.dirty = false;
            this.booleanSupplier = null;
            this.currentBooleanSupplier = otherBooleanSupplier;
            this.consumer = null;
            this.interval = -1;
            this.slotEntry = null;
            this.enabled = false;
            this.ticks = mc.player.getInventory().getSelectedSlot();
            this.total = 0;
            this.count = 0;
            this.limit = Integer.MIN_VALUE;
            this.stage = RageWidget.Stage.ACQUIRE;
            return true;
        } else {
            return false;
        }
    }

    private boolean allows() {
        if (mc.player != null && mc.interactionManager != null && mc.player.isUsingItem()) {
            stopUsingItemPort();
            mc.options.useKey.setPressed(false);
            this.locked = true;
            return true;
        } else {
            return false;
        }
    }

    public static boolean isReady(boolean flag) {
        if (mc.player != null && mc.interactionManager != null) {
            ActionResult interactionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            if (flag && interactionResult.isAccepted()) {
                mc.player.swingHand(Hand.MAIN_HAND);
            }

            return interactionResult.isAccepted();
        } else {
            return false;
        }
    }

    public boolean isCountValid(int index, boolean flag) {
        if (index >= 0
            && index <= 8
            && this.stage == RageWidget.Stage.IDLE
            && supports()
            && mc.currentScreen == null
            && !mc.player.isUsingItem()) {
            Object noSlowModule = noSlowPort();
            if (noSlowShouldApply() && visualAdapterReady(this.obj)) {
                this.refresh();
                this.supplier = null;
                this.booleanSupplier = null;
                this.currentBooleanSupplier = null;
                this.consumer = null;
                this.enabled = true;
                this.running = false;
                this.visible = false;
                this.dirty = true;
                this.ticks = mc.player.getInventory().getSelectedSlot();
                this.delay = index;
                this.limit = mc.player.age;
                handle(index);
                if (mc.player.getInventory().getSelectedSlot() != index) {
                    this.process();
                    return false;
                } else if (!flag) {
                    this.stage = RageWidget.Stage.HOLD;
                    this.count = 0;
                    return true;
                } else if (this.delay == this.ticks) {
                    this.process();
                    return true;
                } else {
                    this.stage = RageWidget.Stage.RESTORE;
                    this.count = 0;
                    return true;
                }
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    private void execute() {
        if (mc.currentScreen == null) {
            KeyBinding[] keyMappings = new KeyBinding[]{
                mc.options.forwardKey,
                mc.options.backKey,
                mc.options.leftKey,
                mc.options.rightKey,
                mc.options.jumpKey,
                mc.options.sprintKey
            };

            for (KeyBinding keyMapping : keyMappings) {
                keyMapping.setPressed(isKeyBindingValid(keyMapping));
            }
        }
    }

    public static void send() {
        if (mc.player != null && mc.getNetworkHandler() != null && mc.currentScreen == null) {
            mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket(0));
        }
    }

    public static RageWidget.SlotEntry selectPredicate(Predicate<ItemStack> predicate, boolean flag) {
        if (mc.player != null && predicate != null) {
            List nonNullList = mainInv();
            int index = Math.min(nonNullList.size(), 9);

            for (int i = 0; i < index; i++) {
                ItemStack otherStack = (ItemStack)nonNullList.get(i);
                if (!otherStack.isEmpty() && predicate.test(otherStack)) {
                    return new RageWidget.SlotEntry(i, null);
                }
            }

            for (int j = 9; j < nonNullList.size(); j++) {
                ItemStack nextStack = (ItemStack)nonNullList.get(j);
                if (!nextStack.isEmpty() && predicate.test(nextStack)) {
                    return new RageWidget.SlotEntry(j, null);
                }
            }

            if (!flag) {
                return null;
            }

            TrackerSlotEntryPort otherSlotEntry = null;
            return otherSlotEntry == null ? null : new RageWidget.SlotEntry(decodeSlot(otherSlotEntry.slot()), otherSlotEntry);
        } else {
            return null;
        }
    }

    public boolean select() {
        if (mc.player == null || !this.accepts() || this.stage != RageWidget.Stage.HOLD) {
            return false;
        }

        if (this.cacheEntry != null) {
            return this.cacheEntry.select() && mc.player.getInventory().getSelectedSlot() == this.duration;
        }

        if (this.pending) {
            if (mc.player.getInventory().getSelectedSlot() == this.delay && this.delay >= 0 && this.delay <= 8) {
                ItemStack otherStack = mc.player.getInventory().getStack(this.delay);
                return !otherStack.isEmpty() && this.isStackValid(otherStack, this.stack);
            } else {
                return false;
            }
        } else {
            return this.enabled && mc.player.getInventory().getSelectedSlot() == this.delay;
        }
    }

    public boolean isAvailable() {
        return this.running
            && this.stage != RageWidget.Stage.IDLE
            && this.stage != RageWidget.Stage.ACQUIRE
            && mc.player != null
            && !BotContext.background();
    }

    public boolean select(int index, boolean flag) {
        if (index >= 0
            && index <= 8
            && this.stage == RageWidget.Stage.HOLD
            && this.enabled
            && supports()
            && this.accepts()
            && mc.player.age > this.limit) {
            handle(index);
            if (mc.player.getInventory().getSelectedSlot() != index) {
                this.sync();
                return false;
            }

            this.delay = index;
            this.limit = mc.player.age;
            if (flag) {
                if (this.delay == this.ticks) {
                    this.process();
                    return true;
                }

                this.stage = RageWidget.Stage.RESTORE;
                this.count = 0;
            }

            return true;
        } else {
            return false;
        }
    }

    public static boolean matches() {
        return isObjectValid(guiMovePort());
    }

    private static int measureObject(Object guiMoveModule) {
        return 2;
    }

    public int getLimit() {
        return this.limit;
    }

    public boolean isBlocked() {
        return this.allows();
    }

    public static int calculate() {
        return calculateObject(guiMovePort());
    }

    private void sendObject(Object guiMoveModule, Object noSlowModule) {
        if (!noSlowShouldApply() || this.allows()) {
            if (++this.total > 40) {
                this.process();
            }
        } else if (this.running && !this.isEligible()) {
            if (++this.total > 40) {
                this.process();
            }
        } else if (this.count > 0) {
            this.count--;
        } else {
            this.total = 0;
            if (this.currentBooleanSupplier == null) {
                RageWidget.SlotEntry otherSlotEntry = this.supplier != null ? this.supplier.get() : null;
                if (otherSlotEntry != null && otherSlotEntry.isValid()) {
                    this.interval = otherSlotEntry.slot();
                    this.slotEntry = otherSlotEntry.bundle();
                    boolean flag = otherSlotEntry.isHotbar();
                    if (!flag && !this.running && isObjectValid(guiMoveModule)) {
                        this.enabled = false;
                        this.running = true;
                        this.update(true);
                        this.prepare();
                        this.count = Math.max(0, calculateObject(guiMoveModule) - 1);
                    } else {
                        this.ticks = mc.player.getInventory().getSelectedSlot();
                        if (flag) {
                            this.enabled = true;
                            if (this.running) {
                                this.tick();
                            }

                            this.delay = this.interval;
                            handle(this.delay);
                            if (mc.player.getInventory().getSelectedSlot() != this.delay) {
                                this.process();
                            } else {
                                this.limit = mc.player.age;
                                if (this.booleanSupplier != null) {
                                    boolean active = this.booleanSupplier.getAsBoolean();
                                    if (!active) {
                                        this.stage = RageWidget.Stage.HOLD;
                                        this.count = 0;
                                    } else if (this.delay == this.ticks) {
                                        this.process();
                                    } else {
                                        this.stage = RageWidget.Stage.RESTORE;
                                        this.count = 0;
                                    }
                                } else {
                                    this.stage = RageWidget.Stage.HOLD;
                                    this.count = 0;
                                }
                            }
                        } else if (this.isVisible() && this.ticks >= 0 && this.ticks <= 8) {
                            if (this.slotEntry != null) {
                                this.duration = this.slotEntry.slot() == this.ticks + 36 ? (this.ticks + 1) % 9 : this.ticks;
                                ItemStack otherStack = mc.player.playerScreenHandler.getSlot(this.slotEntry.slot()).getStack().copy();
                                this.cacheEntry = null;
                                boolean valid = !ItemStack.areEqual(mc.player.playerScreenHandler.getSlot(this.slotEntry.slot()).getStack(), otherStack);
                                if (this.cacheEntry != null || valid) {
                                    send();
                                }

                                if (this.cacheEntry == null) {
                                    this.applyNotFoundMode(RageWidget.NotFoundMode.BUNDLE_FAILED);
                                    if (valid && this.running) {
                                        this.applyObject(guiMoveModule);
                                    } else {
                                        this.process();
                                    }

                                    return;
                                }

                                this.delay = this.duration;
                                handle(this.duration);
                            } else {
                                if (this.interval < 9 || this.interval >= mc.player.playerScreenHandler.slots.size()) {
                                    this.process();
                                    return;
                                }

                                this.stack = mc.player.playerScreenHandler.getSlot(this.interval).getStack().copy();
                                this.itemStack = mc.player.getInventory().getStack(this.ticks).copy();
                                if (this.stack.isEmpty()) {
                                    this.process();
                                    return;
                                }

                                swapSlots(this.ticks, this.interval);
                                send();
                                this.pending = true;
                                this.delay = this.ticks;
                            }

                            this.limit = mc.player.age;
                            this.stage = RageWidget.Stage.HOLD;
                            this.count = !this.visible && this.running ? Math.max(0, measureObject(guiMoveModule) - 1) : 0;
                        } else {
                            this.process();
                        }
                    }
                } else {
                    this.applyNotFoundMode(RageWidget.NotFoundMode.NOT_FOUND);
                    this.process();
                }
            } else if (!this.isVisible()) {
                this.process();
            } else {
                boolean ready = this.currentBooleanSupplier.getAsBoolean();
                if (ready) {
                    send();
                }

                if (ready && this.running) {
                    this.applyObject(guiMoveModule);
                } else {
                    this.process();
                }
            }
        }
    }

    private void update(boolean flag) {
        Object guiMoveModule = guiMovePort();
        if (flag) {
            visualAdapterUpdate(this.obj);
        } else {
            visualAdapterUpdate(this.obj);
        }
    }

    public static boolean supports() {
        return mc.player != null
            && mc.world != null
            && mc.interactionManager != null
            && mc.getNetworkHandler() != null
            && mc.player.isAlive()
            && !mc.player.isRemoved()
            && !mc.player.isSpectator();
    }

    public boolean shouldApply() {
        return this.stage != RageWidget.Stage.IDLE;
    }

    public void sync() {
        if (this.stage != RageWidget.Stage.IDLE
            && this.stage != RageWidget.Stage.RESTORE
            && this.stage != RageWidget.Stage.FINISH) {
            if (this.stage == RageWidget.Stage.ACQUIRE || this.stage == RageWidget.Stage.EQUIP) {
                this.process();
            } else if (!this.enabled) {
                Object guiMoveModule = guiMovePort();
                boolean flag = isObjectValid(guiMoveModule);
                if (flag && !this.running) {
                    this.running = true;
                    this.update(true);
                    if (mc.player != null) {
                        this.prepare();
                    }

                    this.count = Math.max(0, calculateObject(guiMoveModule) - 1);
                } else {
                    this.count = 0;
                }

                this.total = 0;
                this.stage = RageWidget.Stage.RESTORE;
            } else if (this.delay == this.ticks) {
                this.process();
            } else {
                this.stage = RageWidget.Stage.RESTORE;
                this.count = 0;
            }
        }
    }

    public void onMovementInputPort(MovementInputPort setSprintingEvent) {
        if (this.isAvailable()) {
            setSprintingEvent.update(false);
        }
    }

    public boolean readEnabled() {
        return this.enabled;
    }

    public static boolean isKeyBindingValid(KeyBinding keyMapping) {
        return keyMapping.getDefaultKey().getCategory() == net.minecraft.client.util.InputUtil.Type.MOUSE
            ? GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), keyMapping.getDefaultKey().getCode()) == 1
            : InputUtil.isKeyPressed(mc.getWindow(), keyMapping.getDefaultKey().getCode());
    }

    private boolean accepts() {
        return mc.player == this.object && mc.world == this.currentObject && mc.getNetworkHandler() == this.lastObject;
    }

    public boolean isValid() {
        return this.stage == RageWidget.Stage.RESTORE || this.stage == RageWidget.Stage.FINISH;
    }

    public void onSetSprintingEvent(MovementInputPort e) { }
        void onMovementInputEvent(MovementInputPort movementInputEvent) {
        if (this.isAvailable()) {
            mc.player.setSprinting(false);
            movementInputEvent.assignEnabled(true);
        }
    }

    public boolean hasTarget() {
        return this.stage == RageWidget.Stage.IDLE || this.accepts();
    }

    private static boolean isObjectValid(Object guiMoveModule) {
        return true;
    }

    public void dispatch() {
        this.reset();
        this.process();
    }

    public boolean canRun() {
        return this.stage == RageWidget.Stage.HOLD;
    }

    private void applyObject(Object guiMoveModule, Object noSlowModule) {
        if (this.enabled) {
            if (mc.player.age > this.limit) {
                if (mc.player.getInventory().getSelectedSlot() == this.delay && this.ticks >= 0 && this.ticks <= 8) {
                    handle(this.ticks);
                }

                this.process();
            }
        } else if (!noSlowShouldApply() || this.allows()) {
            if (++this.total > 40) {
                this.process();
            }
        } else if (this.running && !this.isEligible()) {
            if (++this.total > 40) {
                this.dispatch();
            }
        } else if (this.count > 0) {
            this.count--;
        } else {
            this.total = 0;
            this.reset();
            if (this.running) {
                this.applyObject(guiMoveModule);
            } else {
                this.process();
            }
        }
    }

    private void tick() {
        this.running = false;
        this.update(false);
        this.execute();
    }

    public void apply() {
        if (this.stage != RageWidget.Stage.IDLE && !BotContext.background()) {
            if (supports() && this.accepts() && (this.cacheEntry == null || this.cacheEntry.isReady())) {
                if (mc.currentScreen != null) {
                    this.dispatch();
                } else {
                    Object moduleManager = null;
                    Object guiMoveModule = guiMovePort();
                    Object noSlowModule = noSlowPort();
                    if (this.stage == RageWidget.Stage.ACQUIRE) {
                        if (!this.enabled && true) {
                            if (++this.total > 40) {
                                this.process();
                            }

                            return;
                        }

                        if (!noSlowShouldApply() || !visualAdapterReady(this.obj)) {
                            if (++this.total > 40) {
                                this.process();
                            }

                            return;
                        }

                        this.total = 0;
                        this.running = !this.enabled && isObjectValid(guiMoveModule);
                        if (this.running) {
                            this.update(true);
                            this.prepare();
                        }

                        boolean flag = this.allows();
                        this.stage = RageWidget.Stage.EQUIP;
                        if (this.running) {
                            this.count = Math.max(0, calculateObject(guiMoveModule) - 1);
                            return;
                        }

                        this.count = 0;
                        if (flag) {
                            return;
                        }
                    }

                    if (this.running) {
                        this.prepare();
                    }

                    switch (this.stage) {
                        case EQUIP:
                            this.sendObject(guiMoveModule, noSlowModule);
                            break;
                        case HOLD:
                            this.update();
                            break;
                        case RESTORE:
                            this.applyObject(guiMoveModule, noSlowModule);
                            break;
                        case FINISH:
                            if (this.count > 0) {
                                this.count--;
                                return;
                            }

                            this.process();
                    }
                }
            } else {
                this.process();
            }
        }
    }

    private void applyObject(Object guiMoveModule) {
        this.stage = RageWidget.Stage.FINISH;
        this.count = Math.max(0, measureObject(guiMoveModule) - 1);
    }

    private void prepare() {
        mc.player.setSprinting(false);
        KeyBinding[] keyMappings = new KeyBinding[]{
            mc.options.forwardKey,
            mc.options.backKey,
            mc.options.leftKey,
            mc.options.rightKey,
            mc.options.jumpKey,
            mc.options.sprintKey
        };

        for (KeyBinding keyMapping : keyMappings) {
            keyMapping.setPressed(false);
        }
    }

    public static void handle(int index) {
        if (index >= 0 && index <= 8 && mc.player != null && mc.interactionManager != null) {
            mc.player.getInventory().setSelectedSlot(index);
            sendSelectedSlotPort();
            noteSelectedSlot(mc.player.getInventory().getSelectedSlot());
        }
    }

    private boolean isStackValid(ItemStack otherStack, ItemStack nextStack) {
        if (ItemStack.areItemsAndComponentsEqual(otherStack, nextStack)) {
            return true;
        } else if (this.dirty && otherStack.getItem() == nextStack.getItem()) {
            return ItemStack.areItemsAndComponentsEqual(otherStack, nextStack);
        } else {
            return false;
        }
    }

    private boolean isVisible() {
        return supports() && mc.player.currentScreenHandler == mc.player.playerScreenHandler && mc.player.playerScreenHandler.getCursorStack().isEmpty();
    }

    public boolean verifyState() {
        if (this.stage != RageWidget.Stage.HOLD || mc.player == null || !this.accepts()) {
            return false;
        } else {
            return !this.enabled && mc.player.age <= this.limit ? false : this.select();
        }
    }

    private void update() {
        if (!this.enabled && !this.visible && this.running) {
            if (this.count > 0) {
                this.count--;
            } else {
                this.tick();
            }
        }

        if (this.booleanSupplier != null) {
            if (!this.allows()) {
                if (!this.select()) {
                    this.sync();
                } else {
                    if (this.booleanSupplier.getAsBoolean()) {
                        this.sync();
                    }
                }
            }
        }
    }

    public boolean isSupplierValid(
        Supplier<RageWidget.SlotEntry> otherSupplier, boolean flag, boolean active, BooleanSupplier otherBooleanSupplier, Consumer<RageWidget.NotFoundMode> otherConsumer
    ) {
        if (otherSupplier != null && this.stage == RageWidget.Stage.IDLE && supports()) {
            RageWidget.SlotEntry otherSlotEntry = (RageWidget.SlotEntry)otherSupplier.get();
            if (otherSlotEntry != null && otherSlotEntry.isValid()) {
                this.refresh();
                this.supplier = otherSupplier;
                this.visible = flag;
                this.dirty = active;
                this.booleanSupplier = otherBooleanSupplier;
                this.currentBooleanSupplier = null;
                this.consumer = otherConsumer;
                this.interval = otherSlotEntry.slot();
                this.slotEntry = otherSlotEntry.bundle();
                this.enabled = otherSlotEntry.isHotbar();
                this.ticks = mc.player.getInventory().getSelectedSlot();
                this.total = 0;
                this.count = 0;
                this.limit = Integer.MIN_VALUE;
                this.stage = RageWidget.Stage.ACQUIRE;
                return true;
            }

            if (otherConsumer != null) {
                otherConsumer.accept(RageWidget.NotFoundMode.NOT_FOUND);
            }

            return false;
        } else {
            return false;
        }
    }

    public boolean checkCondition() {
        return this.stage == RageWidget.Stage.ACQUIRE || this.stage == RageWidget.Stage.EQUIP;
    }

    private enum Stage {
        IDLE,
        ACQUIRE,
        EQUIP,
        HOLD,
        RESTORE,
        FINISH;
    }

    public enum NotFoundMode {
        NOT_FOUND,
        BUNDLE_FAILED;
    }

    public record SlotEntry(int slot, TrackerSlotEntryPort bundle) {
        public boolean isValid() {
            return this.bundle != null || this.slot >= 0 && this.slot <= 35;
        }

        public boolean isHotbar() {
            return this.bundle == null && this.slot >= 0 && this.slot < 9;
        }
    }

    }

    private boolean rageSupports() { return RageWidget.supports(); }
    private int rageMatchesCount() { return RageWidget.matches() ? RageWidget.calculate() : 0; }
    private int rageCalculateCount() { return RageWidget.calculate(); }

}
