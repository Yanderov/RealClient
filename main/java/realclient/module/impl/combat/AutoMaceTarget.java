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
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.Vec2f;

/**
 * AutoMaceTarget ported from Dimasik client (com.dimasik.module.combat.AutoMaceTargetModule, Mojang mappings).
 * Entry/State helpers are nested copies of AutoMaceTargetEntry / AutoMaceTargetState.
 */
@IModule(name = "AutoMaceTarget", description = "Взлетает на элитрах с фейерверком, пикирует в цель и бьёт булавой со свапом нагрудника", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoMaceTarget extends Module {

    private final ModeSetting mode = new ModeSetting("Режим", "ReallyWorld", "ReallyWorld", "Обычный", "HvH");
    private final BooleanSetting otkidyvatPerl = new BooleanSetting("Откидывать пёрл", true).hidden(() -> !this.mode.is("HvH"));
    private final BooleanSetting mansitOtPikirovaniya = new BooleanSetting("Мансить от пикирования", true);
    private final BindSettings buttonAtaki = new BindSettings("Кнопка атаки", -1);
    private final SliderSetting radiusPoiska = new SliderSetting("Радиус поиска", 64.0, 16.0, 128.0, 1.0);
    private final SliderSetting angleVzleta = new SliderSetting("Угол взлёта", 55.0, 45.0, 90.0, 1.0);
    private final SliderSetting heightPikirovaniya = new SliderSetting("Высота пикирования", 40.0, 5.0, 50.0, 1.0);
    private final SliderSetting distanceNagrudnika = new SliderSetting("Дистанция нагрудника", 10.0, 1.0, 18.0, 0.5);
    private final SliderSetting distanceUdara = new SliderSetting("Дистанция удара", 3.2, 2.5, 4.5, 0.1);
    private final BooleanSetting predictBystryh = new BooleanSetting("Предикт быстрых", true);
    private final BooleanSetting breakShield = new BooleanSetting("Ломать щит", true);
    private final BooleanSetting otobrazhatTarget = new BooleanSetting("Отображать цель", true);
    private final UiWidget uiWidget = new UiWidget();
    private final RotationModeImplHelper rotationModeImpl = new RotationModeImplHelper();
    private final Map<Integer, TargetCandidate> map = new HashMap<>();
    private Object obj;
    private Stage stage = Stage.IDLE;
    private LivingEntity livingEntity;
    private LivingEntity currentLivingEntity;
    private Vec3d vec;
    private Vec3d vec3;
    private double amount;
    private float value;
    private int count;
    private int total;
    private int limit;
    private int delay;
    private int interval;
    private int duration;
    private int elapsed = Integer.MIN_VALUE;
    private double progress = Double.POSITIVE_INFINITY;
    private int capacity = Integer.MIN_VALUE;
    private int stride = Integer.MIN_VALUE;
    private boolean enabled;
    private boolean running;
    private boolean visible;
    private boolean dirty;
    private boolean locked;
    private final ConcurrentLinkedQueue<Placement> queue = new ConcurrentLinkedQueue<>();
    private int countCurrent;
    private int countLast;
    private int depth;
    private int level;
    private int priority = -1;
    private int mask = -1;
    private int flags = -1;
    private int argb = -1;
    private int cursor = -1;
    private int countInner = Integer.MIN_VALUE;
    private int countOuter = Integer.MIN_VALUE;
    private int retries = Integer.MIN_VALUE;
    private int attempts = Integer.MIN_VALUE;
    private int age = -1;
    private int cooldown = -1;
    private int countTarget = Integer.MIN_VALUE;
    private int countSource = -1;
    private int countResult = -1;
    private int seed = -1;
    private boolean pending;
    private boolean initialized;
    private Object object;
    private Object currentObject;
    private Object lastObject;
    private Object nextObject;
    private boolean paused;
    private boolean muted;
    private boolean enabledCurrent;
    private boolean enabledLast;
    private boolean hovered;
    private boolean focused;
    private boolean dragging;
    private boolean pressed;
    private boolean expanded;
    private boolean selected;
    private boolean loaded;
    private boolean enabledInner;
    private boolean enabledOuter;
    private boolean closed;
    private boolean completed;
    private boolean triggered;
    private int hash = Integer.MIN_VALUE;
    private int version;
    private Vector2f vector2f;
    private Vec3d currentVec3;
    private Vec3d lastVec3;
    private int port = Integer.MIN_VALUE;
    private int countConfig = Integer.MIN_VALUE;
    private int countBounds = Integer.MIN_VALUE;
    private boolean synced;
    private PositionEntry positionEntry;
    private float smooth;
    private int countOffset = 1;
    private int countScale = -1;
    private int countFactor;
    private boolean enabledTarget;



    private double calculateVec(Vec3d otherVec) {
        return Math.hypot(otherVec.x - mc.player.getX(), otherVec.z - mc.player.getZ());
    }

    private boolean isEntityValid(LivingEntity entity) {
        if (entity == null || mc.player == null) {
            return false;
        }

        if (!entity.isGliding() && entity.isOnGround()) {
            return false;
        }

        Vec3d otherVec = this.buildVec(entity);
        return otherVec.y > 0.26 && mc.player.getY() - entity.getY() <= 28.0;
    }

    private static double measureVec(Vec3d otherVec, Box box) {
        return otherVec.squaredDistanceTo(interpolateVec(otherVec, box));
    }

    private static Vec3d interpolateVec(Vec3d otherVec, Box box) {
        return new Vec3d(MathHelper.clamp(otherVec.x, box.minX, box.maxX), MathHelper.clamp(otherVec.y, box.minY, box.maxY), MathHelper.clamp(otherVec.z, box.minZ, box.maxZ));
    }

    private void rebuild() {
        this.livingEntity = this.calculateLivingEntity();
        if (this.livingEntity == null) {
            this.refresh();
        } else if (!mc.player.isOnGround() && this.count <= 160) {
            if (!this.isSynced()) {
                this.applyStage(Stage.STRIKE);
            } else {
                if (mc.player.horizontalCollision && mc.player.getVelocity().horizontalLength() < 0.08) {
                    this.countCurrent++;
                } else {
                    this.countCurrent = 0;
                }

                Vec3d otherVec = mc.player.getEntityPos().add(0.0, this.count(), 0.0);
                double delta = estimateVec(otherVec, this.livingEntity.getBoundingBox());
                if (this.countCurrent >= 10 && delta > (float)(double)this.distanceUdara.get().floatValue() + 3.0) {
                    if (this.supports()) {
                        this.tick(0);
                        this.reconcile();
                    } else {
                        this.process(true);
                    }
                } else {
                    double alpha = mc.player.getY() - this.livingEntity.getY();
                    double scale = this.estimate(10.0);
                    double offset = this.measure(14.0);
                    float factor = this.measure();
                    if (!mc.player.isGliding()
                        || this.positionEntry == null
                        || this.positionEntry.impactTicks > 15
                        || !(alpha < -1.5) && this.positionEntry.entity == this.livingEntity) {
                        if (mc.player.isGliding()
                            && alpha <= 2.0
                            && this.verifyState()
                            && this.delay < 2
                            && scale >= 6.5
                            && this.countCurrent == 0
                            && this.isDirty()
                            && factor <= 0.45F
                            && uiStates().isEmpty()
                            && !this.pending) {
                            this.delay++;
                            this.hovered = false;
                            this.focused = false;
                            this.applyStage(Stage.BOOST);
                            this.prune();
                        } else {
                            Vec3d nextVec = this.findVec(this.livingEntity);
                            this.vec = nextVec;
                            double ratio = Math.hypot(nextVec.x - mc.player.getX(), nextVec.z - mc.player.getZ());
                            boolean flag = this.breakShield.get() && this.isEligible() && this.checkLiving(this.livingEntity);
                            int index = this.indexOf();
                            double dist = Math.max(
                                Math.abs(mc.player.getVelocity().y), this.pressed ? mc.player.getVelocity().length() * 0.85 : 0.0
                            );
                            double coord = this.measureLiving(this.livingEntity, otherVec);
                            double weight = Math.max(dist, coord);
                            double x = this.checkCondition() ? 3.5 : (this.pressed ? 2.2 : 1.5);
                            double y = MathHelper.clamp(Math.max(x, weight * (index + 0.65)), x, 24.0);
                            double z = this.compute();
                            double otherValue = flag ? Math.min(z, 8.5) : z;
                            double nextValue = Math.max(otherValue + (this.checkCondition() ? 3.0 : 1.5), (float)(double)this.distanceUdara.get().floatValue() + y);
                            if (this.verifyState() && !this.dragging) {
                                double prevValue = Math.max(z + 3.0, (float)(double)this.distanceUdara.get().floatValue() + 7.5);
                                int size = this.livingEntity.isGliding() ? 65 : 42;
                                boolean active = offset < 8.5 || this.livingEntity.isOnGround() && alpha < 8.5 || alpha < 1.2;
                                boolean valid = this.isVisible() && !this.livingEntity.isGliding() && ratio <= 15.5 && delta <= 23.0 && alpha >= 3.5 && weight >= 0.45;
                                if (!this.isDirty()
                                    || factor > 1.65F
                                    || this.count > size
                                    || delta <= prevValue
                                    || active
                                    || valid
                                    || mc.player.horizontalCollision) {
                                    this.dragging = true;
                                }
                            }

                            boolean ready = this.verifyState()
                                && !this.dragging
                                && factor <= 0.0F
                                && mc.player.isGliding()
                                && !mc.player.horizontalCollision
                                && this.isFocused();
                            if (ready
                                || !(alpha >= -0.75)
                                || !(delta <= nextValue + 4.0)
                                || !(ratio <= 5.5)
                                || flag && !(mc.player.getVelocity().y >= -1.35)) {
                                if (ready) {
                                    Vector2f prevVec = this.interpolate(nextVec);
                                    boolean found = (this.livingEntity.isGliding() || !this.livingEntity.isOnGround()) && offset >= 11.0;
                                    float curValue = found && alpha < 9.0 && ratio > 11.0 ? 10.0F : 26.0F;
                                    float tmpValue = Math.max(prevVec.y, curValue);
                                    this.update(prevVec.x, tmpValue, true);
                                    float altValue = Math.abs(mc.player.getPitch() - tmpValue);
                                    float subValue = Math.abs(MathHelper.wrapDegrees(mc.player.getYaw() - prevVec.x));
                                    if (!this.pending
                                        && uiStates().isEmpty()
                                        && !this.isLocked()
                                        && mc.player.getPitch() >= Math.max(8.0F, curValue - 2.0F)
                                        && altValue <= 10.0F
                                        && subValue <= 14.0F) {
                                        Vec3d curVec = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
                                        if (!this.isVecValid(curVec, 5.0)) {
                                            this.dragging = true;
                                        } else if (this.isAvailable()) {
                                            this.dragging = true;
                                            this.pressed = true;
                                            this.limit = mc.player.age;
                                        }
                                    }
                                } else {
                                    Vector2f tmpVec = this.interpolateVector2f(nextVec, this.livingEntity);
                                    this.update(tmpVec.x, tmpVec.y, true);
                                }
                            } else {
                                Vec3d altVec = this.resolveVec(this.livingEntity);
                                this.vec = altVec;
                                this.vec3 = null;
                                this.handleLiving(this.livingEntity, altVec, delta <= (float)(double)this.distanceUdara.get().floatValue() + 2.2);
                            }

                            if (!ready && !this.pending && mc.player.getVelocity().y < -0.05 && uiStates().isEmpty()) {
                                if (!this.expanded) {
                                    this.handleLiving(this.livingEntity);
                                } else if (this.breakShield.get() && !this.selected) {
                                    this.dispatch();
                                } else if (!this.loaded && this.matchesLiving(this.livingEntity)) {
                                    int width = this.sample();
                                    if (width != -1) {
                                        this.isReady(width);
                                    }
                                } else if (this.mask >= 0 && this.mask <= 8 && mc.player.getInventory().getSelectedSlot() != this.mask) {
                                    this.isReady(this.mask);
                                }
                            }

                            double srcValue = this.calculateEntity(this.livingEntity, 5.0);
                            boolean matched = (this.hasTarget() || scale < 2.8 || srcValue < 2.4) && alpha >= -1.8;
                            boolean allowed = this.isFinished()
                                && !this.livingEntity.isOnGround()
                                && delta <= Math.max(this.checkCondition() ? 9.5 : 6.5, weight * (index + 1.8))
                                && ratio <= (float)(double)this.distanceUdara.get().floatValue() + 3.2;
                            boolean done = alpha > 2.0 && mc.player.getVelocity().y <= -0.12 || matched || allowed;
                            if (done) {
                                double dstValue = this.calculateLiving(this.livingEntity, index, 11);
                                double minValue = Math.max(2.75, (float)(double)this.distanceUdara.get().floatValue() - 0.1);
                                boolean ok = flag && this.matchesLiving(this.livingEntity) && mc.player.getVelocity().y < -1.5 && alpha > 9.5;
                                Vec3d subVec = this.buildVec(this.livingEntity);
                                boolean otherFlag = this.livingEntity.isGliding()
                                    || !this.livingEntity.isOnGround() && subVec.horizontalLength() >= 0.22
                                    || subVec.horizontalLength() >= 0.3;
                                boolean nextFlag = this.livingEntity.isGliding() && (this.isValidLiving(this.livingEntity) || subVec.y > 0.42) && subVec.y > 0.25;
                                if (matched || allowed || !(offset >= 12.0) || !nextFlag || !(alpha < 3.5) && !(ratio > (float)(double)this.distanceUdara.get().floatValue() + 1.35)) {
                                    boolean prevFlag = !ok && delta <= nextValue && dstValue <= minValue;
                                    boolean curFlag = matched
                                        && offset >= 1.6
                                        && dstValue <= (float)(double)this.distanceUdara.get().floatValue()
                                        && delta <= nextValue
                                        && ratio <= (float)(double)this.distanceUdara.get().floatValue() + 2.4;
                                    boolean tmpFlag = otherFlag
                                        ? dstValue <= minValue + 0.3 && delta <= nextValue + 1.0
                                        : (mc.player.fallDistance > 1.5 || alpha >= 2.2)
                                            && (
                                                delta <= (float)(double)this.distanceUdara.get().floatValue() + 1.2 + y * 0.75
                                                        && ratio <= (float)(double)this.distanceUdara.get().floatValue() + 1.35
                                                    || alpha >= 0.5 && alpha <= 4.5 + y * 0.55 && ratio <= (float)(double)this.distanceUdara.get().floatValue() + 0.95
                                            );
                                    boolean altFlag = !matched && (prevFlag || tmpFlag && dstValue <= (float)(double)this.distanceUdara.get().floatValue());
                                    if (altFlag || curFlag || allowed) {
                                        if (!this.expanded && uiStates().isEmpty()) {
                                            this.handleLiving(this.livingEntity);
                                        }

                                        this.enabledLast = false;
                                        this.applyStage(Stage.STRIKE);
                                        this.trigger();
                                        if (this.stage == Stage.STRIKE) {
                                            this.compact();
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        float maxValue = scale >= 7.5 ? (this.verifyState() && factor <= 0.0F ? -28.0F : (offset >= 11.0 ? 20.0F : -10.0F)) : (offset >= 9.0 ? 22.0F : 4.0F);
                        this.value = this.smooth;
                        this.update(this.smooth, maxValue, true);
                        if (this.verifyState()
                            && this.positionEntry.dist3D <= 13.0
                            && factor <= 0.0F
                            && this.isFocused()
                            && !this.isLocked()
                            && uiStates().isEmpty()
                            && !this.pending
                            && !mc.player.horizontalCollision) {
                            Vec3d srcVec = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
                            if (this.isVecValid(srcVec, 5.0) && this.isAvailable()) {
                                this.total = mc.player.age;
                            }
                        }
                    }
                }
            }
        } else {
            if (this.supports()) {
                this.tick(0);
                this.reconcile();
            } else {
                this.process(true);
            }
        }
    }

    private double estimate(double delta) {
        return this.calculateEntity(mc.player, delta);
    }

    private boolean isValidVec(Vec3d otherVec, int index) {
        BlockPos pos = BlockPos.ofFloored(otherVec);
        if (mc.world.getFluidState(pos).isIn(FluidTags.LAVA)) {
            return false;
        }

        Vec3d nextVec = otherVec.add(0.0, 0.35, 0.0);
        if (!mc.world.isSpaceEmpty(mc.player, mc.player.getDimensions(EntityPose.STANDING).getBoxAt(otherVec.add(0.0, 0.08, 0.0)))) {
            return false;
        }

        Vec3d prevVec = new Vec3d(otherVec.x, Math.max(index, otherVec.y - 8.0), otherVec.z);
        BlockHitResult hit = mc.world.raycast(new RaycastContext(nextVec, prevVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        if (hit.getPos().y <= index) {
            return false;
        }

        BlockPos otherPos = BlockPos.ofFloored(hit.getPos().add(0.0, 0.25, 0.0));
        return !mc.world.getFluidState(otherPos).isIn(FluidTags.LAVA) && !mc.world.getFluidState(otherPos.down()).isIn(FluidTags.LAVA);
    }

    public float derive() {
        return (float)(double)(float)(double)this.distanceUdara.get();
    }

    private double calculateLiving(LivingEntity entity, int index, int size) {
        int width = this.checkCondition() ? (networkHandlerMoving() ? 2 : 1) : 1;
        return this.interpolateLiving(entity, index, size, width);
    }

    private void align() {
        if (this.isReady()) {
            int index = this.pending ? this.countResult : -1;
            int size = this.pending ? this.seed : -1;
            this.pending = false;
            this.countSource = -1;
            this.countResult = -1;
            this.seed = -1;
            int width = this.argb;
            int height = this.cursor;
            this.cursor = -1;
            int color = this.mask;
            int slot = this.flags;
            this.flags = -1;
            boolean flag = size >= 9 && size < 36 && index >= 0 && index <= 8;
            boolean active = height >= 9 && height < 36 && width >= 0 && width <= 8 && mc.player.getInventory().getStack(width).getItem() instanceof AxeItem;
            boolean valid = slot >= 9 && slot < 36 && color >= 0 && color <= 8 && mc.player.getInventory().getStack(color).isOf(Items.MACE);
            if ((flag || active || valid) && true) {
                Runnable task = () -> {
                    if (mc.player != null) {
                        if (flag) {
                            uiSwap(index, size);
                        }

                        if (active && mc.player.getInventory().getStack(width).getItem() instanceof AxeItem) {
                            uiSwap(width, height);
                        }

                        if (valid && mc.player.getInventory().getStack(color).isOf(Items.MACE)) {
                            uiSwap(color, slot);
                        }
                    }
                };
                if (this.checkCondition()) {
                    uiQueue("amt_hand_restore", task, this::uiSend);
                } else {
                    task.run();
                }
            }

            if (this.priority >= 0 && this.priority <= 8 && mc.player.getInventory().getSelectedSlot() != this.priority) {
                this.isReady(this.priority);
            }
        }
    }

    private boolean isValidLiving(LivingEntity entity) {
        if (mc.world != null && entity != null) {
            Box box = entity.getBoundingBox().expand(3.0);

            for (FireworkRocketEntity fireworkRocketEntity : fireworksIn(box)) {
                if (fireworkAttachedTo(fireworkRocketEntity, entity)) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private float average() {
        return MathHelper.clamp((float)(double)this.angleVzleta.get(), 45.0F, 70.0F);
    }

    private void prepare() {
        this.positionEntry = null;
        this.countScale = -1;
        this.countFactor = 0;
        this.enabledTarget = false;
    }

    private boolean isPending() {
        if (mc.player == null) {
            return false;
        }

        if (this.matchesItemStack(mc.player.getOffHandStack())) {
            return true;
        }

        List nonNullList = mainInv();

        for (int i = 0; i < Math.min(9, nonNullList.size()); i++) {
            if (this.matchesItemStack((ItemStack)nonNullList.get(i))) {
                return true;
            }
        }

        return false;
    }

    private double count() {
        return mc.player != null ? mc.player.getStandingEyeHeight() : 1.62;
    }

    private int indexOf() {
        int index = this.rank();
        if (this.checkCondition()) {
            int size = networkHandlerMoving() ? 1 : 0;
            int width = Math.max(0, 0);
            return size + 1 + Math.max(width, index);
        } else {
            return 1 + index;
        }
    }

    private void refresh() {
        if (this.isVisible() && this.currentLivingEntity != null && (!this.currentLivingEntity.isAlive() || effectiveHealth(this.currentLivingEntity) <= 0.0F)) {
            this.handleText("Цель убита");
        }

        if (this.isSynced()) {
            this.process(true);
        } else {
            this.apply(1);
        }
    }

    private boolean isEmpty() {
        return mc.player != null && (mc.player.getOffHandStack().isOf(Items.ENDER_PEARL) || findItemSlot(Items.ENDER_PEARL) >= 0);
    }

    private boolean isValid() {
        return this.isSynced() || findItemSlot(Items.ELYTRA) >= 0;
    }

    private TimingEntry computeTimingEntry(LivingEntity entity) {
        if (mc.player != null && mc.world != null) {
            Vec3d otherVec = new Vec3d(mc.player.getX(), mc.player.getEyeY() - 0.1, mc.player.getZ());
            Vec3d nextVec = mc.player.getVelocity();
            Vec3d prevVec = mc.player.isOnGround() ? new Vec3d(nextVec.x, 0.0, nextVec.z) : nextVec;
            Vec3d curVec = entity != null ? entity.getEntityPos() : otherVec;
            float delta = entity != null ? MathHelper.wrapDegrees(this.calculate(entity.getBoundingBox().getCenter()) + 180.0F) : mc.player.getYaw();
            Box box = mc.player.getBoundingBox().expand(12.0);
            List list = entitiesForTiming(box);
            float[] floats = new float[]{0.0F, -25.0F, 25.0F, -50.0F, 50.0F, -75.0F, 75.0F, -105.0F, 105.0F, -135.0F, 135.0F, -160.0F, 160.0F};
            boolean flag = this.measure(16.0) >= 10.0;
            float[] otherFloats = flag ? new float[]{28.0F, 40.0F, 16.0F, 4.0F, -8.0F} : new float[]{-4.0F, -8.0F, -13.0F, -19.0F, -26.0F};
            TimingEntry timingEntry = this.computeTimingEntry(otherVec, prevVec, curVec, delta, list, floats, otherFloats, 11.5, 12.5);
            return timingEntry != null ? timingEntry : this.computeTimingEntry(otherVec, prevVec, curVec, delta, list, floats, otherFloats, 6.0, 7.0);
        } else {
            return null;
        }
    }

    private LivingEntity interpolateVector2f(Vector2f otherVec) {
        if (mc.player != null && mc.world != null) {
            double delta = (float)(double)this.radiusPoiska.get().floatValue();
            double alpha = resolve(delta);
            if (false) {
                for (PlayerEntity player : mc.world.getPlayers()) {
                    if (false && this.canHandleLiving(player) && mc.player.squaredDistanceTo(player) <= alpha) {
                        return player;
                    }
                }
            }

            AttackAura attackAuraModule = attackAuraMod();
            if (attackAuraModule != null && auraActive()) {
                LivingEntity entity = auraTarget();
                if (this.canHandleLiving(entity) && mc.player.squaredDistanceTo(entity) <= alpha) {
                    return entity;
                }
            }

            Vec3d nextVec = mc.player.getEyePos();
            Vec3d prevVec = Vec3d.fromPolar(otherVec.y, otherVec.x).normalize();
            PlayerEntity otherPlayer = null;
            double scale = Double.MAX_VALUE;
            double offset = Double.POSITIVE_INFINITY;
            double factor = Double.POSITIVE_INFINITY;
            PlayerEntity nextPlayer = null;
            double ratio = Double.POSITIVE_INFINITY;
            Vec3d curVec = mc.player.getVelocity();
            PlayerEntity prevPlayer = null;
            double dist = Double.MAX_VALUE;

            for (PlayerEntity curPlayer : mc.world.getPlayers()) {
                if (this.canHandleLiving(curPlayer)) {
                    double coord = mc.player.squaredDistanceTo(curPlayer);
                    if (!(coord > alpha)) {
                        double weight = Math.sqrt(coord);
                        Vec3d tmpVec = curPlayer.getBoundingBox().getCenter().subtract(nextVec);
                        double x = tmpVec.length();
                        double y = x > 1.0E-4 ? MathHelper.clamp(prevVec.dotProduct(tmpVec.multiply(1.0 / x)), -1.0, 1.0) : 1.0;
                        double z = Math.toDegrees(Math.acos(y));
                        if (curPlayer.isGliding() && weight < ratio) {
                            Vec3d altVec = this.buildVec(curPlayer);
                            if (AutoMaceTargetEntry.canRun(
                                curPlayer.getX() - mc.player.getX(),
                                curPlayer.getY() - mc.player.getY(),
                                curPlayer.getZ() - mc.player.getZ(),
                                curVec.x,
                                curVec.z,
                                altVec.x,
                                altVec.z,
                                otherVec.x
                            )) {
                                nextPlayer = curPlayer;
                                ratio = weight;
                            }
                        }

                        if (z <= 75.0) {
                            double otherValue = z * 0.65 + weight * 0.35;
                            if (otherValue < scale) {
                                scale = otherValue;
                                factor = weight;
                                offset = z;
                                otherPlayer = curPlayer;
                            }
                        } else {
                            double nextValue = z * 0.45 + weight * 0.55;
                            if (nextValue < dist) {
                                dist = nextValue;
                                prevPlayer = curPlayer;
                            }
                        }
                    }
                }
            }

            if (nextPlayer != null && AutoMaceTargetEntry.isValid(ratio, factor, offset)) {
                return nextPlayer;
            } else {
                return otherPlayer != null ? otherPlayer : prevPlayer;
            }
        } else {
            return null;
        }
    }

    private void calculateVec(PlayerPositionLookS2CPacket positionPacket, Vec3d otherVec, int index) {
        if (this.completed && !this.closed && this.lastVec3 != null && this.currentVec3 != null && index > this.hash && shouldApply(index, this.hash, 34)) {
            Vec3d nextVec = positionPacket.change().position();
            Set<PositionFlag> relativeSet = positionPacket.relatives();
            Vec3d prevVec = nextVec.add(relativeSet.contains(PositionFlag.X) ? otherVec.x : 0.0, relativeSet.contains(PositionFlag.Y) ? otherVec.y : 0.0, relativeSet.contains(PositionFlag.Z) ? otherVec.z : 0.0);
            boolean flag = prevVec.squaredDistanceTo(this.lastVec3) <= 49.0;
            boolean active = prevVec.subtract(otherVec).horizontalLengthSquared() >= 9.0 && prevVec.subtract(this.currentVec3).horizontalLengthSquared() >= 25.0;
            if (flag && active) {
                this.countBounds = index;
            }
        }
    }

    private boolean isSynced() {
        return mc.player != null && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private boolean isReady(int index) {
        if (index >= 0 && index <= 8 && this.isReady()) {
            if (mc.player.getInventory().getSelectedSlot() == index) {
                return true;
            } else if (mc.player.age == this.retries) {
                return false;
            } else if (mc.player.isUsingItem()) {
                this.advance();
                return false;
            } else {
                mc.player.getInventory().setSelectedSlot(index);
                sendSelectedSlotPort();
                this.attempts = mc.player.age;
                noteSelectedSlot(index);
                return mc.player.getInventory().getSelectedSlot() == index;
            }
        } else {
            return false;
        }
    }

    private void compose() {
        if (mc.world != null && mc.player != null) {
            if (this.obj != mc.world) {
                this.map.clear();
                this.obj = mc.world;
            }

            if (this.map.size() > 128) {
                this.map.clear();
            }

            int index = mc.player.age;
            double delta = resolve(Math.max((float)(double)this.radiusPoiska.get().floatValue() + 36.0, this.isVisible() ? 116.0 : 0.0));

            for (PlayerEntity player : mc.world.getPlayers()) {
                if (player != mc.player && player.isAlive() && !player.isSpectator() && mc.player.squaredDistanceTo(player) <= delta) {
                    trackTarget(player, index);
                    this.handleLiving(player, index);
                }
            }

            if (this.livingEntity != null && !(this.livingEntity instanceof PlayerEntity) && this.livingEntity.isAlive() && this.livingEntity.getEntityWorld() == mc.world) {
                this.handleLiving(this.livingEntity, index);
            }
        }
    }

    private float measure() {
        if (mc.player == null) {
            return 0.0F;
        }

        boolean flag = false;
        float delta = Float.MAX_VALUE;
        ItemStack stack = mc.player.getOffHandStack();
        if (stack.isOf(Items.FIREWORK_ROCKET)) {
            flag = true;
            float alpha = this.calculateItemStack(stack);
            if (alpha <= 0.0F) {
                return 0.0F;
            }

            delta = Math.min(delta, alpha);
        }

        for (ItemStack otherStack : mainInv()) {
            if (otherStack.isOf(Items.FIREWORK_ROCKET)) {
                flag = true;
                float scale = this.calculateItemStack(otherStack);
                if (scale <= 0.0F) {
                    return 0.0F;
                }

                delta = Math.min(delta, scale);
            }
        }

        if (!flag) {
            return this.calculateItemStack(Items.FIREWORK_ROCKET.getDefaultStack());
        } else {
            return delta == Float.MAX_VALUE ? 0.0F : delta;
        }
    }

    private boolean select(int index) {
        int size = mc.player.getInventory().getSelectedSlot();
        if (size == index) {
            return this.isBlocked();
        }

        if (this.isReady(index)) {
            if (this.age != size) {
                this.cooldown = size;
            }

            this.age = index;
        }

        return false;
    }

    private Vec3d findVec(LivingEntity entity) {
        Vec3d otherVec = entity.getEntityPos();
        Vec3d nextVec = otherVec.add(0.0, entity.getHeight() * 0.62, 0.0);
        Vec3d prevVec = this.buildVec(entity);
        double delta = prevVec.horizontalLength();
        this.vec3 = null;
        boolean flag = this.isValidLiving(entity, prevVec);
        if (this.predictBystryh.get() && flag) {
            double alpha = mc.player.getEyePos().distanceTo(nextVec);
            double scale = entity.isGliding() ? MathHelper.clamp((alpha - 2.2) / 3.0, 0.0, 1.0) : MathHelper.clamp((alpha - 3.2) / 8.5, 0.0, 1.0);
            double offset = mc.player.getVelocity().length();
            double factor = this.measureLiving(entity, mc.player.getEyePos());
            double ratio = Math.max(0.95, Math.max(offset, factor));
            int index = MathHelper.clamp((int)Math.round(alpha / ratio * scale), 0, 16);
            if (index <= 0) {
                return nextVec;
            }

            Vec3d curVec = otherVec;
            if (entity.isGliding()) {
                if (this.isValidLiving(entity)) {
                    Vec3d tmpVec = otherVec;
                    Vec3d altVec = prevVec;
                    Vec3d subVec = entity.getRotationVector();

                    for (int i = 0; i < index; i++) {
                        if (i < 8) {
                            altVec = altVec.add(
                                subVec.x * 0.1 + (subVec.x * 1.5 - altVec.x) * 0.5,
                                subVec.y * 0.1 + (subVec.y * 1.5 - altVec.y) * 0.5,
                                subVec.z * 0.1 + (subVec.z * 1.5 - altVec.z) * 0.5
                            );
                        } else {
                            altVec = altVec.multiply(0.97);
                        }

                        tmpVec = tmpVec.add(altVec);
                    }

                    curVec = tmpVec;
                } else {
                    PredictedCandidate targetCandidate = predictedCandidate(entity, index);
                    if (targetCandidate != null && targetCandidate.vec() != null) {
                        curVec = targetCandidate.vec();
                    }
                }
            } else {
                int size = Math.min(index, 12);
                List list = AutoMaceTargetState.computeTimingEntryList(
                    entity.getBoundingBox(),
                    prevVec,
                    entity.isOnGround(),
                    entity.hasNoGravity() ? 0.0 : gravityOf(entity),
                    size,
                    (box, srcVec) -> collidePort(entity, srcVec, box),
                    this::boxValidPort
                );
                if (!list.isEmpty()) {
                    Box otherBox = ((AutoMaceTargetState.TimingEntry)list.getLast()).box();
                    curVec = new Vec3d((otherBox.minX + otherBox.maxX) * 0.5, otherBox.minY, (otherBox.minZ + otherBox.maxZ) * 0.5);
                }
            }

            Vec3d dstVec = curVec.subtract(otherVec);
            double dist = entity.isGliding() ? 16.0 : 6.0;
            double coord = Math.hypot(dstVec.x, dstVec.z);
            if (Double.isFinite(dstVec.lengthSquared()) && (!(coord < 0.18) || !(Math.abs(dstVec.y) < 0.28))) {
                double weight = coord > dist && coord > 1.0E-4 ? dist / coord : 1.0;
                double x = MathHelper.clamp(dstVec.y, -7.5, entity.isGliding() ? 6.5 : 3.5);
                Vec3d minVec = new Vec3d(dstVec.x * weight, x, dstVec.z * weight);
                Vec3d maxVec = otherVec.add(minVec).add(0.0, entity.getHeight() * 0.62, 0.0);
                if (mc.player.getY() >= entity.getY() - 0.5) {
                    double y = mc.player.getEyePos().y - 1.8;
                    if (maxVec.y > y) {
                        maxVec = new Vec3d(maxVec.x, y, maxVec.z);
                    }
                }

                this.vec3 = maxVec;
                return maxVec;
            } else {
                return nextVec;
            }
        } else {
            return nextVec;
        }
    }


    private void apply() {
        this.enabledLast = false;
        this.stride = Integer.MIN_VALUE;
        this.tick(0);
        this.enabled = true;
        this.synced = mc.player.getY() - this.livingEntity.getY() >= 5.5;
        if (uiStates().isEmpty()) {
            this.reconcile();
        }
    }

    private boolean isDirty() {
        return mc.player != null && (mc.player.getOffHandStack().isOf(Items.FIREWORK_ROCKET) || findItemSlot(Items.FIREWORK_ROCKET) >= 0);
    }

    private int selectLiving(LivingEntity entity) {
        if (mc.player != null && mc.world != null) {
            List nonNullList = mainInv();
            EnchantRegistryPort registryLookup = null;
            double delta = Math.max(this.score(), mc.player.fallDistance);
            int index = Math.min(9, nonNullList.size());
            int size = this.calculateList(nonNullList, 0, index, entity, delta, registryLookup);
            return size != -1 ? size : this.calculateList(nonNullList, 9, nonNullList.size(), entity, delta, registryLookup);
        } else {
            return -1;
        }
    }

    private boolean isInside() {
        return false;
    }

    private void handleVector2f(Vector2f otherVec) {
        this.refresh(true);
        this.flush();
        AttackAura attackAuraModule = attackAuraMod();
        boolean flag = attackAuraModule != null && auraReady();
        VectorSolverPort vectorSolverSpec = vectorSolver();
        if (!flag && vectorSolverSpec.computeRotationMode() == null) {
            rotationSetTarget(otherVec.x, otherVec.y);
            rotationSetCurrent(mc.player.getYaw(), mc.player.getPitch());
        }

        if (attackAuraModule != null) {
            auraPreparePort();
        }
    }

    private void updateView() {
        this.enabledOuter = false;
        this.closed = false;
        this.completed = false;
        this.triggered = false;
        this.hash = Integer.MIN_VALUE;
        this.version = 0;
        this.vector2f = null;
        this.currentVec3 = null;
        this.lastVec3 = null;
        this.countBounds = Integer.MIN_VALUE;
    }

    private void process(boolean flag) {
        if (!this.isReady()) {
            this.update(false, false);
        } else if (mc.player.age == this.retries) {
            this.muted = true;
            this.paused = flag;
        } else if (mc.player.isUsingItem()) {
            this.advance();
            this.muted = true;
            this.paused = flag;
        } else {
            this.update(true, flag);
        }
    }

    private Vec3d resolveVec(LivingEntity entity) {
        Vec3d otherVec = mc.player.getEyePos();
        Box box = entity.getBoundingBox();
        double delta = estimateVec(otherVec, box);
        if (this.predictBystryh.get() && delta > (float)(double)this.distanceUdara.get().floatValue()) {
            Vec3d nextVec = this.buildVec(entity);
            if (this.isValidLiving(entity, nextVec)) {
                double alpha = Math.max(0.85, Math.max(mc.player.getVelocity().length(), this.measureLiving(entity, otherVec)));
                double scale = MathHelper.clamp((delta - (float)(double)this.distanceUdara.get().floatValue() * 0.8) / alpha, 0.0, 3.0);
                box = box.offset(nextVec.multiply(scale));
            }
        }

        Vec3d prevVec = interpolateVec(otherVec, box);
        Vec3d curVec = box.getCenter();
        return prevVec.lerp(curVec, 0.45);
    }

    private double interpolateItemStack(ItemStack stack, LivingEntity entity, double delta, EnchantRegistryPort registryLookup) {
        int index = this.selectRegistryLookup(registryLookup, enchantKey("density"), stack);
        int size = this.selectRegistryLookup(registryLookup, enchantKey("breach"), stack);
        int width = this.selectRegistryLookup(registryLookup, enchantKey("wind_burst"), stack);
        int height = this.selectRegistryLookup(registryLookup, enchantKey("sharpness"), stack);
        int color = this.selectRegistryLookup(registryLookup, enchantKey("fire_aspect"), stack);
        double alpha = delta <= 3.0 ? 4.0 * delta : (delta <= 8.0 ? 12.0 + 2.0 * (delta - 3.0) : 22.0 + (delta - 8.0));
        double scale = 6.0 + alpha + index * 0.5 * delta + (height > 0 ? 0.5 * height + 0.5 : 0.0) + color * 1.5;
        double offset = entity != null ? entity.getArmor() : 16.0;
        double factor = entity != null ? entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS) : 8.0;
        double ratio = MathHelper.clamp(offset - 4.0 * scale / (factor + 8.0), offset / 5.0, 20.0) / 25.0;
        double dist = MathHelper.clamp(ratio - size * 0.15, 0.0, 1.0);
        return scale * (1.0 - dist) + width * 1.5;
    }

    private TimingEntry computeTimingEntry(
        Vec3d otherVec, Vec3d nextVec, Vec3d prevVec, float delta, List<Entity> entityList, float[] floats, float[] otherFloats, double alpha, double scale
    ) {
        TimingEntry timingEntry = null;
        double offset = -Double.MAX_VALUE;
        int index = World.MIN_Y + 2;

        for (float factor : floats) {
            float ratio = MathHelper.wrapDegrees(delta + factor);

            for (float dist : otherFloats) {
                BlockTarget blockTarget = this.resolveBlockTarget(otherVec, nextVec, ratio, dist, entityList);
                if (blockTarget != null && !(blockTarget.pos.y <= index)) {
                    double coord = Math.hypot(blockTarget.pos.x - otherVec.x, blockTarget.pos.z - otherVec.z);
                    double weight = Math.hypot(blockTarget.pos.x - prevVec.x, blockTarget.pos.z - prevVec.z);
                    if (!(coord < alpha) && !(weight < scale) && this.isValidVec(blockTarget.pos, index)) {
                        double x = Math.min(weight, 28.0) * 1.65 + Math.min(coord, 26.0) * 0.75;
                        double y = Math.max(0, blockTarget.ticks - 11) * 2.4;
                        double z = Math.cos(Math.toRadians(factor)) * 6.5;
                        double otherValue = Math.abs(MathHelper.wrapDegrees(ratio - mc.player.getYaw())) * 0.025;
                        double nextValue = x + z - y - otherValue;
                        if (nextValue > offset) {
                            offset = nextValue;
                            timingEntry = new TimingEntry(new Vector2f(ratio, dist), blockTarget.ticks, blockTarget.pos);
                        }
                    }
                }
            }
        }

        return timingEntry;
    }

    private boolean isVisible() {
        return this.mode.is("HvH");
    }

    private boolean isValidState(UiWidget.State state) {
        return "amt_chestplate".equals(state.readText()) || "amt_chest_unequip".equals(state.readText());
    }

    private boolean isValid(double delta) {
        if (this.livingEntity == null || this.isSynced() || mc.player.isGliding() || !uiStates().isEmpty()) {
            return false;
        }

        if (!this.isBlocked()) {
            return false;
        }

        if (mc.player.isUsingItem()) {
            this.advance();
            return false;
        }

        if (!mc.player.isOnGround() && mc.player.age <= this.countOuter) {
            return false;
        }

        double alpha = measureVec(mc.player.getEyePos(), this.livingEntity.getBoundingBox());
        if (!(alpha > delta * delta) && this.isEntityValid(this.livingEntity, delta)) {
            if (!this.loaded && this.acceptsLiving(this.livingEntity)) {
                int index = this.sample();
                if (index != -1) {
                    if (this.isReady(index) && this.isBlocked()) {
                        this.countInner = mc.player.age;
                        this.loaded = true;
                        this.processLiving(this.livingEntity, false);
                        return true;
                    }

                    return false;
                }
            }

            if (mc.player.age > this.countInner) {
                int size = this.calculateLiving(this.livingEntity);
                if (size >= 0 && mc.player.getInventory().getSelectedSlot() != size && (!this.isReady(size) || !this.isBlocked())) {
                    return false;
                }

                ItemStack stack = mc.player.getMainHandStack();
                if (stack.isOf(Items.MACE) && !isCoolingDownFor(mc.player, stack)) {
                    if (!MaceItem.shouldDealAdditionalDamage(mc.player)) {
                        return false;
                    }

                    boolean flag = this.isStackValid(stack) && !this.isInside();
                    this.port = mc.player.age;
                    this.processLiving(this.livingEntity, true);
                    this.interval = 0;
                    if (this.isVisible()) {
                        this.update(flag);
                        this.reconcile();
                    } else {
                        this.apply(0);
                    }

                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private float score() {
        return MathHelper.clamp((float)(double)this.heightPikirovaniya.get(), 7.0F, 50.0F);
    }

    private PositionEntry interpolatePositionEntry(boolean flag) {
        Vec3d otherVec = mc.player.getEntityPos();
        Vec3d nextVec = mc.player.getVelocity();
        PositionEntry otherPositionEntry = null;

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (this.canHandleLiving(player)) {
                double delta = player.getY() - otherVec.y;
                if (!(delta < 3.0) && !(delta > 48.0)) {
                    double alpha = Math.hypot(player.getX() - otherVec.x, player.getZ() - otherVec.z);
                    if (!(alpha > 20.0)) {
                        Vec3d prevVec = this.buildVec(player);
                        Vec3d curVec = new Vec3d(otherVec.x - player.getX(), 0.0, otherVec.z - player.getZ());
                        double scale = alpha > 1.0E-4 ? prevVec.dotProduct(curVec.multiply(1.0 / alpha)) : 0.0;
                        boolean active = prevVec.y <= -0.22;
                        boolean valid = player.isGliding() && (prevVec.y <= -0.08 || player.getPitch() >= 10.0F) && (scale >= (flag ? 0.12 : 0.25) || alpha <= 6.5);
                        if (active || valid) {
                            Vec3d tmpVec = player.getEntityPos();
                            Vec3d altVec = prevVec;
                            Vec3d subVec = otherVec;
                            Vec3d srcVec = mc.player.isGliding() ? nextVec : new Vec3d(nextVec.x * 0.5, 0.0, nextVec.z * 0.5);
                            boolean ready = player.isGliding() && this.isValidLiving(player);
                            Vec3d dstVec = player.getRotationVector();
                            int index = -1;
                            double offset = Double.MAX_VALUE;
                            Vec3d minVec = tmpVec;

                            for (int i = 1; i <= 20; i++) {
                                if (ready && i <= 8) {
                                    altVec = altVec.add(
                                        dstVec.x * 0.1 + (dstVec.x * 1.5 - altVec.x) * 0.5,
                                        dstVec.y * 0.1 + (dstVec.y * 1.5 - altVec.y) * 0.5,
                                        dstVec.z * 0.1 + (dstVec.z * 1.5 - altVec.z) * 0.5
                                    );
                                } else if (player.isGliding()) {
                                    altVec = this.resolveVec(player.getYaw(), player.getPitch(), altVec);
                                } else {
                                    altVec = new Vec3d(altVec.x * 0.91, (altVec.y - 0.08) * 0.98, altVec.z * 0.91);
                                }

                                tmpVec = tmpVec.add(altVec);
                                subVec = subVec.add(srcVec);
                                if (!mc.player.isGliding()) {
                                    srcVec = srcVec.multiply(0.82);
                                }

                                double factor = tmpVec.y - subVec.y;
                                if (factor <= 3.8 && factor >= -2.5) {
                                    double ratio = Math.hypot(tmpVec.x - subVec.x, tmpVec.z - subVec.z);
                                    if (ratio < offset) {
                                        offset = ratio;
                                        index = i;
                                        minVec = tmpVec;
                                    }
                                }

                                if (factor < -2.6 && altVec.y < 0.0) {
                                    break;
                                }
                            }

                            if (index == -1) {
                                if (!(alpha <= 5.8) || !(delta <= 14.0) || !(prevVec.y <= -0.3)) {
                                    continue;
                                }

                                index = MathHelper.clamp((int)Math.round(delta / Math.max(0.35, -prevVec.y)), 1, 18);
                                offset = alpha;
                                minVec = player.getEntityPos().add(prevVec.multiply(index));
                            }

                            double dist = player.isGliding() ? (flag ? 8.8 : 6.8) : (flag ? 6.6 : 5.2);
                            if (!(offset > dist)) {
                                double coord = mc.player.distanceTo(player);
                                if (otherPositionEntry == null || index < otherPositionEntry.impactTicks || index == otherPositionEntry.impactTicks && coord < otherPositionEntry.dist3D) {
                                    otherPositionEntry = new PositionEntry(player, prevVec, minVec, delta, alpha, coord, offset, index);
                                }
                            }
                        }
                    }
                }
            }
        }

        return otherPositionEntry;
    }

    private void calculate() {
        if (!this.isSynced() && this.weigh() < 0) {
            this.process(false);
        } else if (this.isSynced() && uiStates().isEmpty()) {
            this.enabledCurrent = false;
            if (mc.player.isGliding()) {
                if (this.isLoaded()) {
                    return;
                }

                this.applyStage(Stage.BOOST);
                this.prune();
            } else {
                this.applyStage(Stage.TAKEOFF);
                this.interpolate();
            }
        } else {
            if (!this.isSynced() && uiStates().isEmpty()) {
                boolean flag = this.livingEntity != null && this.estimate(5.0) < 3.8 && mc.player.distanceTo(this.livingEntity) <= 6.2F;
                boolean active = this.positionEntry != null && this.positionEntry.impactTicks <= 7 && this.positionEntry.predictedHorizMiss <= 5.5;
                if (active || flag) {
                    if (!mc.player.isOnGround()
                        && this.livingEntity != null
                        && MaceItem.shouldDealAdditionalDamage(mc.player)
                        && estimateVec(mc.player.getEyePos(), this.livingEntity.getBoundingBox()) <= (float)(double)this.distanceUdara.get().floatValue() + 0.35) {
                        this.applyStage(Stage.STRIKE);
                        this.compact();
                        return;
                    } else {
                        float delta = active
                            ? this.smooth
                            : (
                                this.livingEntity != null
                                    ? MathHelper.wrapDegrees(this.calculate(this.livingEntity.getBoundingBox().getCenter()) + this.countOffset * 115.0F)
                                    : mc.player.getYaw()
                            );
                        this.update(delta, 0.0F, true);
                        return;
                    }
                }
            }

            if (this.count > 30) {
                this.handleText("Не удалось надеть элитры");
                this.process(false);
            } else if (!this.enabledCurrent || uiStates().isEmpty()) {
                int index = this.weigh();
                if (index < 0) {
                    this.handleText("Нет элитр в инвентаре");
                    this.process(false);
                } else {
                    if (this.isCountValid(index, "amt_elytra", null)) {
                        this.enabledCurrent = true;
                        if (this.isSynced() && uiStates().isEmpty()) {
                            this.enabledCurrent = false;
                            if (mc.player.isGliding()) {
                                if (this.isLoaded()) {
                                    return;
                                }

                                this.applyStage(Stage.BOOST);
                                this.prune();
                            } else {
                                this.applyStage(Stage.TAKEOFF);
                                this.interpolate();
                            }
                        }
                    }
                }
            }
        }
    }

    private void format() {
        if (!this.isValid()) {
            this.handleText("Нет элитр в инвентаре");
        } else {
            Vector2f otherVec = this.resolveVector2f();
            LivingEntity entity = this.interpolateVector2f(otherVec);
            boolean flag = this.isSynced() && mc.player.isGliding();
            boolean active = entity != null
                && AutoMaceTargetEntry.isReady(flag, mc.player.getY() - entity.getY(), this.calculateVec(entity.getBoundingBox().getCenter()));
            if (!active) {
                if (!this.isDirty()) {
                    this.handleText("Нет фейерверков в инвентаре");
                    return;
                }

                float delta = this.measure();
                if (delta > AutoMaceTargetEntry.measure(flag, this.isVisible())) {
                    this.handleText(String.format(Locale.US, "Фейерверк в КД (%.1f сек)", delta));
                    return;
                }
            }

            if (this.selectLiving(entity) == -1) {
                this.handleText("Нет булавы в инвентаре");
            } else {
                uiRefresh();
                this.lastObject = mc.world;
                this.nextObject = mc.player;
                this.livingEntity = entity;
                this.currentLivingEntity = this.isVisible() ? entity : null;
                this.priority = mc.player.getInventory().getSelectedSlot();
                this.mask = -1;
                this.flags = -1;
                this.argb = -1;
                this.cursor = -1;
                this.amount = mc.player.getY();
                this.value = this.livingEntity != null ? this.calculate(this.livingEntity.getBoundingBox().getCenter()) : otherVec.x;
                this.hovered = false;
                this.focused = false;
                this.dragging = false;
                this.pressed = false;
                this.limit = 0;
                this.delay = 0;
                this.interval = 0;
                this.countCurrent = 0;
                this.expanded = false;
                this.selected = false;
                this.loaded = false;
                this.enabledCurrent = false;
                this.enabledLast = false;
                this.countInner = Integer.MIN_VALUE;
                this.countOuter = Integer.MIN_VALUE;
                this.retries = Integer.MIN_VALUE;
                this.attempts = Integer.MIN_VALUE;
                this.age = -1;
                this.cooldown = -1;
                this.countTarget = Integer.MIN_VALUE;
                this.countSource = -1;
                this.countResult = -1;
                this.seed = -1;
                this.pending = false;
                this.muted = false;
                this.paused = false;
                this.countLast = 0;
                this.depth = 0;
                this.level = 0;
                this.port = Integer.MIN_VALUE;
                this.countConfig = Integer.MIN_VALUE;
                this.countBounds = Integer.MIN_VALUE;
                this.synced = false;
                this.enabled = false;
                this.running = false;
                this.visible = false;
                this.locked = false;
                this.dirty = false;
                this.updateView();
                this.vec = this.livingEntity != null ? this.livingEntity.getBoundingBox().getCenter() : null;
                this.vec3 = null;
                this.handleVector2f(otherVec);
                this.track();
                if (active) {
                    this.hovered = true;
                    this.dragging = true;
                    this.applyStage(Stage.DIVE);
                    this.rebuild();
                } else if (this.isSynced()) {
                    if (mc.player.isGliding()) {
                        this.applyStage(Stage.BOOST);
                        this.prune();
                    } else {
                        this.applyStage(Stage.TAKEOFF);
                        this.interpolate();
                    }
                } else {
                    this.applyStage(Stage.EQUIP_ELYTRA);
                    this.calculate();
                }
            }
        }
    }

    private int weigh() {
        List nonNullList = mainInv();

        for (int i = 0; i < Math.min(36, nonNullList.size()); i++) {
            if (this.acceptsItemStack((ItemStack)nonNullList.get(i))) {
                return i;
            }
        }

        return -1;
    }

    private float clamp() {
        if (mc.player == null) {
            return 0.0F;
        }

        boolean flag = false;
        float delta = Float.MAX_VALUE;
        ItemStack stack = mc.player.getOffHandStack();
        if (stack.isOf(Items.ENDER_PEARL)) {
            flag = true;
            float alpha = this.calculateItemStack(stack);
            if (alpha <= 0.0F) {
                return 0.0F;
            }

            delta = Math.min(delta, alpha);
        }

        for (ItemStack otherStack : mainInv()) {
            if (otherStack.isOf(Items.ENDER_PEARL)) {
                flag = true;
                float scale = this.calculateItemStack(otherStack);
                if (scale <= 0.0F) {
                    return 0.0F;
                }

                delta = Math.min(delta, scale);
            }
        }

        if (!flag) {
            return this.calculateItemStack(Items.ENDER_PEARL.getDefaultStack());
        } else {
            return delta == Float.MAX_VALUE ? 0.0F : delta;
        }
    }

    private void register() {
        this.amount = mc.player.getY();
        if (this.livingEntity != null) {
            this.value = this.calculate(this.livingEntity.getBoundingBox().getCenter());
            this.vec = this.livingEntity.getBoundingBox().getCenter();
        }

        this.vec3 = null;
        this.hovered = false;
        this.focused = false;
        this.dragging = false;
        this.pressed = false;
        this.limit = 0;
        this.delay = 0;
        this.countCurrent = 0;
        this.loaded = false;
        this.enabledCurrent = false;
        this.enabledLast = false;
        this.countInner = Integer.MIN_VALUE;
        this.countOuter = Integer.MIN_VALUE;
        this.countLast = 0;
        this.level = 0;
        this.updateView();
        this.expanded = this.mask >= 0 && this.mask <= 8 && mc.player.getInventory().getStack(this.mask).isOf(Items.MACE);
        this.selected = this.argb >= 0 && this.argb <= 8 && mc.player.getInventory().getStack(this.argb).getItem() instanceof AxeItem;
        if (this.isSynced()) {
            if (mc.player.isGliding()) {
                if (this.isLoaded()) {
                    return;
                }

                this.applyStage(Stage.BOOST);
                this.prune();
            } else {
                this.applyStage(Stage.TAKEOFF);
                this.interpolate();
            }
        } else {
            this.applyStage(Stage.EQUIP_ELYTRA);
            this.calculate();
        }
    }

    private void interpolate(Vec3d otherVec, boolean flag) {
        Vector2f nextVec = this.interpolate(otherVec);
        VectorSolverPort vectorSolverSpec = vectorSolver();
        Vector2f prevVec = currentRotationVec();
        float delta = MathHelper.wrapDegrees(nextVec.x - prevVec.x);
        float alpha = nextVec.y - prevVec.y;
        float scale = gcdQuantize(delta);
        float offset = gcdQuantize(alpha);
        float factor = prevVec.x + scale;
        float ratio = MathHelper.clamp(prevVec.y + offset, -90.0F, 90.0F);
        prevVec.set(factor, ratio);
        if (flag) {
            rotationSetTarget(factor, ratio);
        }

        mc.player.setYaw(factor);
        mc.player.setPitch(ratio);
        mc.player.setHeadYaw(factor);
    }

    private void submit() {
        uiSend();
    }

    private boolean canHandleLiving(LivingEntity entity) {
        if (entity == null || entity == mc.player || !entity.isAlive() || entity.isRemoved() || entity.isSpectator() || entity.getEntityWorld() != mc.world) {
            return false;
        }

        if (effectiveHealth(entity) <= 0.0F) {
            return false;
        }

        if (entity instanceof PlayerEntity player) {
            if (player.isCreative()) {
                return false;
            }

            if (FriendStorage.isFriend(player.getName().getString())) {
                return false;
            }

            Object moduleManager = moduleManagerPort();
            Object fakePlayerTestModule = null;
            Object fakePlayerModule = null;
            boolean flag = false
                || isFakePlayer(player)
                || player.getId() < 0;
            AntiBotPort antiBotModule = antiBotMod();
            if (antiBotModule != null && isBotLiving(player) && !flag) {
                return false;
            }

            if (!flag && mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerListEntry(player.getUuid()) == null) {
                return false;
            }
        }

        return true;
    }

    private void update(float delta, float alpha, boolean flag) {
        AttackAura attackAuraModule = attackAuraMod();
        boolean active = attackAuraModule != null && auraReady();
        this.rotationModeImpl.refresh(active, flag);
        this.rotationModeImpl.interpolate(delta, alpha);
        if (attackAuraModule != null) {
            auraComputeRotationPort(this.livingEntity, Vec3d.ZERO, this.rotationModeImpl, false);
        }

        VectorSolverPort vectorSolverSpec = vectorSolver();
        if (vectorSolverSpec != null && mc.player != null) {
            Vector2f otherVec = currentRotationVec();
            mc.player.setYaw(otherVec.x);
            mc.player.setPitch(otherVec.y);
            mc.player.setHeadYaw(otherVec.x);
        }
    }

    private static float evaluate(float delta, float alpha, float scale) {
        float offset = delta;
        if (alpha < 0.0F) {
            offset += 180.0F;
        }

        float factor = alpha < 0.0F ? -0.5F : (alpha > 0.0F ? 0.5F : 1.0F);
        if (scale > 0.0F) {
            offset -= 90.0F * factor;
        }

        if (scale < 0.0F) {
            offset += 90.0F * factor;
        }

        return MathHelper.wrapDegrees(offset);
    }

    private float calculateItemStack(ItemStack stack) {
        if (mc.player != null && stack != null && !stack.isEmpty()) {
            float delta = cooldownRemainingSeconds(stack);
            if (delta > 0.0F) {
                return delta;
            } else {
                return isCoolingDownFor(mc.player, stack) ? 0.05F : 0.0F;
            }
        } else {
            return 0.0F;
        }
    }

    private boolean matchesLiving(LivingEntity entity, double delta) {
        return entity != null && mc.player != null ? Math.hypot(entity.getX() - mc.player.getX(), entity.getZ() - mc.player.getZ()) <= delta : false;
    }

    private boolean isLocked() {
        if (mc.world != null && mc.player != null) {
            Box box = mc.player.getBoundingBox().expand(4.0);
            List list = fireworksIn(box);
            int index = Math.max(this.total, this.limit);

            for (FireworkRocketEntity fireworkRocketEntity : (Iterable<FireworkRocketEntity>)(Object)(list)) {
                if (fireworkAttachedTo(fireworkRocketEntity, mc.player)) {
                    return true;
                }

                if (fireworkRocketEntity.squaredDistanceTo(mc.player) <= 2.25 && mc.player.age - index <= 28) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private boolean isSelected() {
        return this.acceptsItemStack(mc.player.getEquippedStack(EquipmentSlot.CHEST));
    }

    private boolean isCountValid(int index) {
        if (this.isReady() && true) {
            Runnable task = () -> {
                if (this.accepts()) {
                    if (index >= 0 && index < 9) {
                        uiSwap(index, 6);
                    } else if (index >= 9) {
                        int size = uiSelectSlot();
                        uiSwap(size, 6);
                        uiSwap(size, index);
                        uiSwap(size, 6);
                    }

                    if (mc.player != null) {
                        this.countOuter = mc.player.age;
                    }
                }
            };
            if (this.checkCondition()) {
                uiQueue("amt_chest_unequip", task, this::uiSend);
            } else {
                task.run();
            }

            return true;
        } else {
            return false;
        }
    }

    private boolean canRun() {
        return !mc.player.isTouchingWater()
            && !mc.player.isInLava()
            && this.isVecValid(Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw()), 5.0);
    }

    private boolean isValidLiving(LivingEntity entity, Vec3d otherVec) {
        if (entity != null && otherVec != null) {
            TargetCandidate targetCandidate = this.map.get(entity.getId());
            if (targetCandidate != null && targetCandidate.countDelta >= 2) {
                return false;
            }

            double delta = otherVec.horizontalLength();
            return !entity.isGliding() ? delta >= 0.22 : delta >= 0.1 || Math.abs(otherVec.y) >= 0.25;
        } else {
            return false;
        }
    }

    private void update(boolean flag, boolean active) {
        uiRefresh();
        if (this.isReady()) {
            if (active && this.isSynced()) {
                int index = bestChestplateSlotEncoded();
                if (index != -1) {
                    this.isCountValid(index, "amt_abort_chest", null);
                }
            }

            if (flag) {
                this.align();
            }
        }

        this.layout();
        this.refresh(false);
        this.clear();
    }

    private int estimatePositionEntry(PositionEntry otherPositionEntry) {
        float delta = this.calculatePositionEntry(otherPositionEntry);
        double alpha = this.calculatePositionEntry(otherPositionEntry, delta + 105.0F, 1);
        double scale = this.calculatePositionEntry(otherPositionEntry, delta - 105.0F, -1);
        return alpha >= scale ? 1 : -1;
    }

    private void handleLiving(LivingEntity entity) {
        if (!this.pending && mc.player.age != this.retries && uiStates().isEmpty()) {
            if (true) {
                if (mc.player.isUsingItem()) {
                    this.advance();
                } else {
                    int index = this.selectLiving(entity);
                    if (index >= 0) {
                        if (index >= 9) {
                            int size = this.sample();
                            int width = this.select(-1, size, true, false);
                            if (width >= 0) {
                                if (mc.player.getInventory().getSelectedSlot() == width || this.isReady(width)) {
                                    this.handleText("amt_mace_equip", width, index, () -> {
                                        if (mc.player != null && mc.player.getInventory().getStack(width).isOf(Items.MACE)) {
                                            this.mask = width;
                                            this.flags = index;
                                            this.expanded = true;
                                        }
                                    });
                                }
                            }
                        } else {
                            this.mask = index;
                            this.flags = -1;
                            int height = this.sample();
                            boolean flag = !this.loaded && this.matchesLiving(entity) && height != -1;
                            if (flag || mc.player.getInventory().getSelectedSlot() == index || this.isReady(index)) {
                                this.expanded = mc.player.getInventory().getStack(index).isOf(Items.MACE);
                            }
                        }
                    }
                }
            }
        }
    }

    public LivingEntity resolveLivingEntity() {
        return this.isHovered() ? this.livingEntity : null;
    }

    private double measure(double delta) {
        if (mc.player != null && mc.world != null && !(delta <= 0.0)) {
            Vec3d otherVec = collidePort(mc.player, new Vec3d(0.0, -delta, 0.0), mc.player.getBoundingBox());
            return Math.max(0.0, -otherVec.y);
        } else {
            return delta;
        }
    }

    private void clear() {
        this.stage = Stage.IDLE;
        this.lastObject = null;
        this.nextObject = null;
        this.configure();
        this.livingEntity = null;
        this.currentLivingEntity = null;
        this.vec = null;
        this.vec3 = null;
        this.count = 0;
        this.total = 0;
        this.limit = 0;
        this.delay = 0;
        this.interval = 0;
        this.countCurrent = 0;
        this.countLast = 0;
        this.depth = 0;
        this.level = 0;
        this.port = Integer.MIN_VALUE;
        this.countConfig = Integer.MIN_VALUE;
        this.countBounds = Integer.MIN_VALUE;
        this.synced = false;
        this.enabled = false;
        this.running = false;
        this.visible = false;
        this.locked = false;
        this.dirty = false;
        this.queue.clear();
        this.updateView();
        this.priority = -1;
        this.mask = -1;
        this.flags = -1;
        this.argb = -1;
        this.cursor = -1;
        this.countInner = Integer.MIN_VALUE;
        this.countOuter = Integer.MIN_VALUE;
        this.retries = Integer.MIN_VALUE;
        this.attempts = Integer.MIN_VALUE;
        this.age = -1;
        this.cooldown = -1;
        this.countTarget = Integer.MIN_VALUE;
        this.countSource = -1;
        this.countResult = -1;
        this.seed = -1;
        this.pending = false;
        this.muted = false;
        this.paused = false;
        this.enabledCurrent = false;
        this.enabledLast = false;
        this.hovered = false;
        this.focused = false;
        this.dragging = false;
        this.pressed = false;
        this.expanded = false;
        this.selected = false;
        this.loaded = false;
        this.enabledInner = false;
        this.updateView();
    }

    private int select() {
        List nonNullList = mainInv();

        for (int i = 9; i < nonNullList.size(); i++) {
            if (((ItemStack)nonNullList.get(i)).isEmpty()) {
                return i;
            }
        }

        for (int j = 0; j < Math.min(9, nonNullList.size()); j++) {
            if (((ItemStack)nonNullList.get(j)).isEmpty()) {
                return j;
            }
        }

        return -1;
    }

    private boolean shouldProcessLiving(LivingEntity entity) {
        if (entity instanceof PlayerEntity && entity.isGliding() && mc.player != null) {
            double delta = entity.getY() - mc.player.getY();
            if (!(delta < -14.0) && !(delta > 9.0)) {
                Vec3d otherVec = mc.player.getVelocity();
                return AutoMaceTargetEntry.isVisible(
                    entity.getX() - mc.player.getX(), entity.getZ() - mc.player.getZ(), otherVec.x, otherVec.z, mc.player.getYaw()
                );
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    private int calculateLiving(LivingEntity entity) {
        if (this.mask >= 0 && this.mask <= 8 && mc.player.getInventory().getStack(this.mask).isOf(Items.MACE)) {
            return this.mask;
        } else {
            int index = this.selectLiving(entity);
            if (index >= 0 && index <= 8) {
                this.mask = index;
                return index;
            } else {
                return -1;
            }
        }
    }

    private void dispatch() {
        if (this.breakShield.get() && !this.selected && !this.pending && mc.player.age != this.retries && uiStates().isEmpty()) {
            int index = this.sample();
            if (index != -1) {
                this.argb = index;
                this.cursor = -1;
                this.selected = true;
            } else {
                int size = this.sum();
                if (size < 9 || size >= 36) {
                    this.selected = true;
                } else if (true) {
                    if (mc.player.isUsingItem()) {
                        this.advance();
                    } else {
                        int width = this.select(this.mask, -1, false, true);
                        if (width >= 0) {
                            this.handleText("amt_axe_equip", width, size, () -> {
                                if (mc.player != null && mc.player.getInventory().getStack(width).getItem() instanceof AxeItem) {
                                    this.argb = width;
                                    this.cursor = size;
                                    this.selected = true;
                                }
                            });
                        }
                    }
                }
            }
        }
    }

    private void apply(int index) {
        this.stage = Stage.FINISH;
        this.count = 0;
        this.depth = Math.max(0, index);
    }

    private void applyMovementInputEvent(MovementInputPort movementInputEvent, float delta, boolean flag, double alpha) {
        float scale = mc.player.getYaw();
        float offset = 0.0F;
        float factor = 0.0F;
        float ratio = Float.MAX_VALUE;

        for (float dist = -1.0F; dist <= 1.0F; dist++) {
            for (float coord = -1.0F; coord <= 1.0F; coord++) {
                if (dist != 0.0F || coord != 0.0F) {
                    float weight = evaluate(scale, dist, coord);
                    float x = Math.abs(MathHelper.wrapDegrees(delta - weight));
                    if (x < ratio) {
                        ratio = x;
                        offset = dist;
                        factor = coord;
                    }
                }
            }
        }

        movementInputEvent.setRunning(offset > 0.0F);
        movementInputEvent.setVisible(offset < 0.0F);
        movementInputEvent.setDirty(factor > 0.0F);
        movementInputEvent.setLocked(factor < 0.0F);
        movementInputEvent.setInitialized(false);
        movementInputEvent.assignValue(offset);
        movementInputEvent.setAmount(factor);
        boolean active = offset > 0.0F && !mc.player.isUsingItem() && !mc.player.isSneaking() && mc.player.getHungerManager().getFoodLevel() > 6;
        movementInputEvent.setPaused(active);
        if (alpha <= 6.8) {
            movementInputEvent.setPending(false);
        } else if (flag && active && mc.player.isOnGround()) {
            movementInputEvent.setPending(!mc.player.input.playerInput.jump());
        }
    }

    private double calculateEntity(Entity entity, double delta) {
        if (entity != null && mc.world != null && !(delta <= 0.0)) {
            Vec3d otherVec = collidePort(entity, new Vec3d(0.0, delta, 0.0), entity.getBoundingBox());
            return Math.max(0.0, otherVec.y);
        } else {
            return delta;
        }
    }

    private boolean matchesLiving(LivingEntity entity) {
        return this.breakShield.get() && entity != null && (entity.isBlocking() || entity.isUsingItem() && entity.getActiveItem().isOf(Items.SHIELD));
    }

    private boolean send() {
        if (this.isBlocked() && uiStates().isEmpty()) {
            if (this.clamp() > 0.0F) {
                return false;
            }

            if (!true) {
                return false;
            }

            if (mc.player.isUsingItem()) {
                this.advance();
                return false;
            }

            if (this.isValidItemStack(mc.player.getOffHandStack())) {
                ActionResult interactionResult = mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
                this.retries = mc.player.age;
                this.restore();
                if (interactionResult.isAccepted()) {
                    mc.player.swingHand(Hand.OFF_HAND);
                    return true;
                } else {
                    return false;
                }
            } else {
                for (int i = 0; i < 9; i++) {
                    if (this.isValidItemStack(mc.player.getInventory().getStack(i))) {
                        if (!this.select(i)) {
                            return false;
                        }

                        ActionResult otherInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                        this.retries = mc.player.age;
                        this.restore();
                        if (otherInteractionResult.isAccepted()) {
                            mc.player.swingHand(Hand.MAIN_HAND);
                        }

                        return otherInteractionResult.isAccepted();
                    }
                }

                int index = this.estimate();
                if (index >= 9 && index < 36) {
                    int size = mc.player.getInventory().getSelectedSlot();
                    if (size < 0 || size > 8) {
                        return false;
                    }

                    if (this.checkCondition()) {
                        Runnable task = () -> {
                            this.closed = false;
                            if (this.isReady() && this.isBlocked() && this.isValidItemStack(mc.player.getInventory().getStack(index))) {
                                uiSwap(size, index);
                                this.refresh(size, index);
                                uiSend();
                                ActionResult nextInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                                this.retries = mc.player.age;
                                this.hash = mc.player.age;
                                this.currentVec3 = mc.player.getEntityPos();
                                if (nextInteractionResult.isAccepted()) {
                                    mc.player.swingHand(Hand.MAIN_HAND);
                                }
                            } else {
                                this.updateView();
                            }
                        };
                        this.closed = true;
                        uiQueue("amt_pearl", task);
                        return true;
                    }

                    uiSwap(size, index);
                    ActionResult prevInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    this.retries = mc.player.age;
                    if (prevInteractionResult.isAccepted()) {
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }

                    this.pending = true;
                    this.countTarget = mc.player.age;
                    this.countSource = size;
                    this.countResult = size;
                    this.seed = index;
                    return prevInteractionResult.isAccepted();
                } else {
                    return false;
                }
            }
        } else {
            return false;
        }
    }

    private static double resolve(double delta) {
        return delta * delta;
    }

    private void invoke() {
        ItemStack stack = mc.player.getOffHandStack();
        if (!stack.isOf(Items.FIREWORK_ROCKET) || !(this.calculateItemStack(stack) <= 0.1F)) {
            for (int i = 0; i < 9; i++) {
                ItemStack otherStack = mc.player.getInventory().getStack(i);
                if (otherStack.isOf(Items.FIREWORK_ROCKET) && this.calculateItemStack(otherStack) <= 0.1F) {
                    this.select(i);
                    return;
                }
            }
        }
    }

    private int offsetOf() {
        if (mc.player == null) {
            return -1;
        }

        List nonNullList = mainInv();

        for (int i = 9; i < Math.min(36, nonNullList.size()); i++) {
            if (this.matchesItemStack((ItemStack)nonNullList.get(i))) {
                return i;
            }
        }

        return -1;
    }

    private boolean isCountValid(int index, String text, Runnable task) {
        if (index < 0 || !this.isReady()) {
            return false;
        }

        if (!true) {
            return false;
        }

        if (this.checkCondition()) {
            if (isHotbarSlotEncoded(index) || index >= 0 && index < 9) {
                int size = isHotbarSlotEncoded(index) ? decodeSlot(index) : index;
                uiQueue(text, () -> {
                    if (!"amt_chestplate".equals(text) || this.accepts()) {
                        uiSwap(size, 6);
                        if (task != null) {
                            task.run();
                        }
                    }
                }, this::uiSend);
            } else {
                uiQueue(text, () -> {
                    if (!"amt_chestplate".equals(text) || this.accepts()) {
                        int width = uiSelectSlot();
                        uiSwap(width, index);
                        uiSwap(width, 6);
                        uiSwap(width, index);
                        if (task != null) {
                            task.run();
                        }
                    }
                }, this::uiSend);
            }

            return true;
        } else {
            if ("amt_chestplate".equals(text) && !this.accepts()) {
                return false;
            }

            if (isHotbarSlotEncoded(index) || index >= 0 && index < 9) {
                int height = isHotbarSlotEncoded(index) ? decodeSlot(index) : index;
                uiSwap(height, 6);
            } else {
                int color = uiSelectSlot();
                uiSwap(color, index);
                uiSwap(color, 6);
                uiSwap(color, index);
            }

            if (task != null) {
                task.run();
            }

            return true;
        }
    }

    private void onKeyPressEventPort() {
        if (!BotContext.background() && mc.currentScreen == null) {
            if (true) {
                int index = this.buttonAtaki.get();
                if (index >= 0 && index != -1 && true) {
                    this.enqueue();
                }
            }
        }
    }

    private boolean interpolateLiving(LivingEntity entity, double delta) {
        if (entity != null && mc.player != null && mc.world != null) {
            Box box = entity.getBoundingBox();
            if (MaceItem.shouldDealAdditionalDamage(mc.player) && estimateVec(mc.player.getEyePos(), box) <= delta) {
                return true;
            }

            Vec3d otherVec = mc.player.getEntityPos();
            Box otherBox = mc.player.getBoundingBox();
            Vec3d nextVec = mc.player.getVelocity();
            double alpha = mc.player.fallDistance;
            double scale = this.count();
            Vec3d prevVec = this.buildVec(entity);
            boolean flag = this.isValidLiving(entity, prevVec) || !entity.isOnGround();
            Vec3d curVec = flag ? new Vec3d(prevVec.x, entity.isOnGround() ? 0.0 : MathHelper.clamp(prevVec.y, -2.0, 1.95), prevVec.z) : Vec3d.ZERO;
            if (otherVec.y + scale < box.minY - delta && nextVec.y <= curVec.y) {
                return false;
            }

            for (int i = 1; i <= 14; i++) {
                Vec3d tmpVec = new Vec3d(box.getCenter().x - otherVec.x, 0.0, box.getCenter().z - otherVec.z);
                double offset = tmpVec.length();
                Vec3d altVec = offset > 1.0E-4 ? tmpVec.multiply(0.024 / offset) : Vec3d.ZERO;
                Vec3d subVec = nextVec.add(altVec);
                Vec3d srcVec = collidePort(mc.player, subVec, otherBox);
                boolean active = subVec.y < 0.0 && Math.abs(srcVec.y - subVec.y) > 1.0E-4;
                if (srcVec.y < 0.0) {
                    alpha -= srcVec.y;
                } else if (srcVec.y > 0.0) {
                    alpha = 0.0;
                }

                if (active) {
                    break;
                }

                otherVec = otherVec.add(srcVec);
                otherBox = otherBox.offset(srcVec);
                box = box.offset(curVec);
                if (alpha > 1.5 && estimateVec(otherVec.add(0.0, scale, 0.0), box) <= delta) {
                    return true;
                }

                if (otherVec.y + scale < box.minY - delta && nextVec.y <= curVec.y) {
                    break;
                }

                nextVec = new Vec3d(subVec.x * 0.91, (subVec.y - 0.08) * 0.98F, subVec.z * 0.91);
                if (entity.isGliding()) {
                    curVec = curVec.multiply(0.97);
                } else if (!entity.isOnGround()) {
                    curVec = new Vec3d(curVec.x * 0.91, (curVec.y - 0.08) * 0.98, curVec.z * 0.91);
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private int estimate() {
        if (mc.player == null) {
            return -1;
        }

        List nonNullList = mainInv();

        for (int i = 9; i < Math.min(36, nonNullList.size()); i++) {
            if (this.isValidItemStack((ItemStack)nonNullList.get(i))) {
                return i;
            }
        }

        return -1;
    }

    private boolean hasTarget() {
        return mc.player != null && mc.world != null
            ? mc.player.verticalCollision && !mc.player.isOnGround() && mc.player.getVelocity().y >= -0.05 || this.estimate(0.6) < 0.45
            : false;
    }

    private void handleText(String text, int index, int size, Runnable task) {
        if (this.isReady() && index >= 0 && index <= 8 && size >= 9 && size < 36) {
            if (true) {
                if (this.checkCondition()) {
                    uiQueue(text, () -> {
                        uiSwap(index, size);
                        if (task != null) {
                            task.run();
                        }
                    }, this::uiSend);
                } else {
                    uiSwap(index, size);
                    if (task != null) {
                        task.run();
                    }
                }
            }
        }
    }

    private void onAttackEntityEvent(AttackEvent attackEntityEvent) {
        if (!this.enabledInner && !attackEntityEvent.isCancelled() && this.isHovered() && !BotContext.background()) {
            if (true) {
                if (this.stage == Stage.EQUIP_ELYTRA
                    || this.stage == Stage.TAKEOFF
                    || this.stage == Stage.BOOST
                    || this.stage == Stage.CLIMB
                    || this.stage == Stage.DIVE
                    || this.stage == Stage.GLIDE_SAVE
                    || this.stage == Stage.RELAUNCH) {
                    attackEntityEvent.cancel();
                } else if (this.stage == Stage.STRIKE
                    && (this.isSynced() || mc.player.isGliding() || !uiStates().isEmpty() || !mc.player.getMainHandStack().isOf(Items.MACE))
                    )
                 {
                    attackEntityEvent.cancel();
                }
            }
        }
    }

    public boolean isHovered() {
        return this.allows() && this.stage != Stage.IDLE;
    }

    private static boolean shouldApply(int index, int size, int width) {
        return size != Integer.MIN_VALUE && index >= size && (long)index - size <= width;
    }

    private boolean isVecValid(Vec3d otherVec, double delta) {
        if (mc.player != null && mc.world != null && !(delta <= 0.0)) {
            double alpha = otherVec.length();
            if (alpha < 1.0E-4) {
                return true;
            }

            Vec3d nextVec = otherVec.multiply(delta / alpha);
            Vec3d prevVec = mc.player.getEyePos();
            BlockHitResult hit = mc.world.raycast(new RaycastContext(prevVec, prevVec.add(nextVec), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, mc.player));
            if (hit.getType() != HitResult.Type.MISS) {
                return false;
            }

            Vec3d curVec = nextVec.multiply(0.55);
            Vec3d tmpVec = collidePort(mc.player, curVec, mc.player.getBoundingBox());
            return tmpVec.dotProduct(curVec) >= curVec.lengthSquared() * 0.85;
        } else {
            return false;
        }
    }

    private boolean isStackValid(ItemStack stack) {
        if (mc.world != null && stack != null && !stack.isEmpty()) {
            EnchantRegistryPort registryLookup = null;
            return this.selectRegistryLookup(registryLookup, enchantKey("wind_burst"), stack) > 0;
        } else {
            return false;
        }
    }

    private boolean isFocused() {
        if (mc.player == null) {
            return false;
        }

        if (this.matchesItemStack(mc.player.getOffHandStack())) {
            return true;
        }

        for (ItemStack stack : mainInv()) {
            if (this.matchesItemStack(stack)) {
                return true;
            }
        }

        return false;
    }

    private boolean acceptsLiving(LivingEntity entity) {
        return this.breakShield.get() && entity != null && entity.isBlocking();
    }

    private float measurePositionEntry(PositionEntry otherPositionEntry) {
        float delta = this.calculatePositionEntry(otherPositionEntry);
        float[] floats = new float[]{
            this.countOffset * 105.0F, this.countOffset * 85.0F, this.countOffset * 130.0F, -this.countOffset * 105.0F, -this.countOffset * 85.0F, -this.countOffset * 130.0F, 180.0F, 0.0F
        };
        float alpha = MathHelper.wrapDegrees(delta + this.countOffset * 105.0F);
        double scale = -Double.MAX_VALUE;

        for (float offset : floats) {
            float factor = MathHelper.wrapDegrees(delta + offset);
            int index = offset > 0.0F && offset < 180.0F ? 1 : (offset < 0.0F ? -1 : this.countOffset);
            double ratio = this.calculatePositionEntry(otherPositionEntry, factor, index);
            if (ratio > scale) {
                scale = ratio;
                alpha = factor;
            }
        }

        return alpha;
    }

    private void handleLiving(LivingEntity entity, Vec3d otherVec, boolean flag) {
        AttackAura attackAuraModule = attackAuraMod();
        if (attackAuraModule != null) {
            auraComputeRotationPort(entity, otherVec, this.rotationModeImpl, true);
        }

        if (flag && entity != null && otherVec != null && mc.player != null) {
            double delta = estimateVec(mc.player.getEyePos(), entity.getBoundingBox());
            double alpha = Math.max((float)(double)this.distanceUdara.get().floatValue(), delta + 0.75);
            if (!this.isEntityValid(entity, alpha)) {
                this.interpolate(otherVec, attackAuraModule != null && auraReady());
            }
        }
    }

    private float interpolateLiving(LivingEntity entity) {
        float delta = -this.average();
        if (entity != null && mc.player != null) {
            double alpha = this.calculateVec(entity.getBoundingBox().getCenter());
            if ((this.isEntityValid(entity) || this.shouldProcessLiving(entity)) && alpha < 14.0) {
                return MathHelper.clamp(delta, -66.0F, -56.0F);
            }

            if (alpha >= 16.0) {
                return delta;
            }

            float scale = (float)MathHelper.clamp((16.0 - alpha) / 13.5, 0.0, 1.0);
            return MathHelper.lerp(scale, delta, -86.0F);
        } else {
            return delta;
        }
    }

    private boolean accepts() {
        if (!this.isReady() || this.stage != Stage.STRIKE || !this.isSynced()) {
            return false;
        }

        if (this.isFinished()) {
            return true;
        }

        LivingEntity entity = this.calculateLivingEntity();
        int index = this.checkCondition() ? Math.max(2, this.indexOf() - (networkHandlerMoving() ? 2 : 1)) : 2;
        if (entity != null
            && !mc.player.isOnGround()
            && !mc.player.isTouchingWater()
            && !mc.player.isInLava()
            && this.interpolateLiving(entity, index, 11, 0) <= (float)(double)this.distanceUdara.get().floatValue()) {
            return true;
        }

        this.stride = mc.player.age;
        return false;
    }

    private void tick(int index) {
        this.enabled = false;
        this.running = false;
        this.visible = false;
        this.locked = false;
        this.dirty = false;
        this.stage = Stage.RELAUNCH;
        this.count = 0;
        this.countCurrent = 0;
        this.synced = false;
        this.updateView();
        this.level = Math.max(0, index);
    }

    private boolean isLoaded() {
        if ((this.synced || this.enabled) && mc.player.isGliding()) {
            this.livingEntity = this.calculateLivingEntity();
            if (this.livingEntity != null && !(mc.player.getY() - this.livingEntity.getY() < 5.5)) {
                this.synced = false;
                this.enabled = false;
                this.hovered = true;
                this.dragging = true;
                this.interval = 0;
                this.applyStage(Stage.DIVE);
                return true;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    private void drain() {
        if (this.duration < 2 && (!this.isSynced() || mc.player.isGliding() || this.isSelected()) && (this.isSynced() || this.weigh() >= 0)) {
            if (!mc.player.isOnGround() && !mc.player.isTouchingWater() && !mc.player.isInLava() && this.count <= 35) {
                this.update(mc.player.getYaw(), 6.0F, false);
                if (!this.isSynced()) {
                    if (!this.enabledCurrent || uiStates().isEmpty()) {
                        int index = this.weigh();
                        if (index < 0) {
                            this.process(false);
                            return;
                        }

                        if (this.isCountValid(index, "amt_glide_save", null)) {
                            this.enabledCurrent = true;
                        }
                    }
                } else {
                    if (mc.player.isGliding() && (this.measure(6.0) < 2.2 || mc.player.fallDistance <= 1.5 && this.count >= 6)) {
                        this.process(true);
                    }
                }
            } else {
                this.process(true);
            }
        } else {
            this.process(true);
        }
    }

    private boolean isStackValid(ItemStack stack, boolean flag, boolean active) {
        if (stack.isEmpty()) {
            return true;
        } else if (stack.isOf(Items.FIREWORK_ROCKET) || stack.isOf(Items.ENDER_PEARL)) {
            return false;
        } else {
            return flag && stack.getItem() instanceof AxeItem ? false : !active || !stack.isOf(Items.MACE);
        }
    }

    private void prune() {
        if (!this.isSynced()) {
            this.applyStage(Stage.EQUIP_ELYTRA);
        } else if (!mc.player.isGliding()) {
            if (!this.isSelected()) {
                this.process(true);
            } else if (!this.hovered && this.count >= 2 && this.interval < 2) {
                this.interval++;
                this.applyStage(Stage.TAKEOFF);
            } else {
                if (this.count > 20) {
                    this.handleText("Потерян полёт на элитрах");
                    this.process(true);
                }
            }
        } else if (!this.isLoaded()) {
            this.livingEntity = this.calculateLivingEntity();
            double delta = this.estimate(14.0);
            if ((this.hasTarget() || delta < 3.8) && this.livingEntity != null) {
                this.hovered = true;
                this.total = mc.player.age;
                this.applyStage(Stage.DIVE);
                this.rebuild();
            } else {
                float alpha = !this.hovered ? this.measure() : 0.0F;
                float scale = !this.hovered && alpha > 0.1F ? 4.0F : this.interpolateLiving(this.livingEntity);
                if (this.positionEntry != null && this.positionEntry.impactTicks <= 16) {
                    this.value = this.smooth;
                    scale = !this.hovered && alpha > 0.1F ? 4.0F : MathHelper.clamp(scale, -44.0F, -26.0F);
                } else if (this.livingEntity != null) {
                    double offset = this.calculateVec(this.livingEntity.getBoundingBox().getCenter());
                    if (offset > 0.35) {
                        this.value = this.calculateLiving(this.livingEntity, this.value);
                    }
                }

                if (delta < 9.5 && scale < 0.0F) {
                    float factor = (float)MathHelper.clamp((9.5 - delta) / 6.0, 0.0, 1.0);
                    scale = Math.max(scale, MathHelper.lerp(factor, scale, -20.0F));
                }

                if (!this.hovered) {
                    this.value = this.calculate(this.value, scale);
                }

                this.update(this.value, scale, true);
                if (!this.running || !(mc.player.getVelocity().y >= 0.3) && !this.isLocked()) {
                    if (!this.hovered) {
                        float ratio = !this.isVisible() && !this.enabled ? 0.65F : 2.85F;
                        int index = !this.isVisible() && !this.enabled ? 18 : 64;
                        if (alpha > 0.0F) {
                            if (alpha <= 0.1F) {
                                this.invoke();
                            }

                            if (alpha > ratio || this.count > index) {
                                this.handleText(String.format(Locale.US, "Фейерверк в КД (%.1f сек)", alpha));
                                this.process(true);
                            }

                            return;
                        }

                        float dist = Math.abs(mc.player.getPitch() - scale);
                        float coord = Math.abs(MathHelper.wrapDegrees(mc.player.getYaw() - this.value));
                        if ((dist > 8.0F || coord > 12.0F) && this.count <= 4) {
                            return;
                        }

                        if (!this.isAvailable()) {
                            if (this.count > index) {
                                this.handleText("Не удалось запустить фейерверк");
                                this.process(true);
                            }

                            return;
                        }

                        this.hovered = true;
                        this.enabled = false;
                        this.synced = false;
                        this.running = false;
                        this.visible = false;
                        this.total = mc.player.age;
                    }

                    this.applyStage(Stage.CLIMB);
                } else {
                    this.running = false;
                    this.visible = true;
                    this.applyStage(Stage.CLIMB);
                }
            }
        }
    }

    private boolean isStateValid(UiWidget.State state) {
        return state.getStartMode() == UiWidget.StartMode.START && this.isValidState(state);
    }

    private boolean supports() {
        if (this.isVisible() && this.isReady()) {
            LivingEntity entity = this.calculateLivingEntity();
            return entity != null
                && !mc.player.isTouchingWater()
                && !mc.player.isInLava()
                && this.isValid()
                && this.isDirty()
                && this.measure() <= 3.5F
                && this.selectLiving(entity) != -1;
        } else {
            return false;
        }
    }

    private void configure() {
        this.initialized = false;
        this.object = null;
        this.currentObject = null;
    }

    private int sum() {
        List nonNullList = mainInv();
        return this.selectList(nonNullList, 9, nonNullList.size());
    }

    private boolean isBlocked() {
        int index = mc.player.age;
        return index != this.retries && index != this.attempts;
    }

    private BlockTarget resolveBlockTarget(Vec3d otherVec, Vec3d nextVec, float delta, float alpha, List<Entity> entityList) {
        Vec3d prevVec = Vec3d.fromPolar(alpha, delta);
        Vec3d curVec = otherVec;
        Vec3d tmpVec = prevVec.multiply(1.5).add(nextVec);

        for (int i = 1; i <= 88; i++) {
            Vec3d altVec = curVec;
            curVec = curVec.add(tmpVec);
            if (i <= 10 && !entityList.isEmpty()) {
                for (Entity entity : entityList) {
                    if (entity.getBoundingBox().expand(0.35).raycast(altVec, curVec).isPresent()) {
                        return null;
                    }
                }
            }

            BlockHitResult hit = mc.world.raycast(new RaycastContext(altVec, curVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Vec3d subVec = hit.getPos().subtract(prevVec.multiply(0.25));
                return new BlockTarget(subVec, i);
            }

            BlockPos pos = BlockPos.ofFloored(curVec);
            FluidState fluidState = mc.world.getFluidState(pos);
            if (fluidState.isIn(FluidTags.LAVA)) {
                return null;
            }

            boolean flag = fluidState.isIn(FluidTags.WATER) && fluidState.getHeight(mc.world, pos) > 0.0F;
            tmpVec = tmpVec.multiply(flag ? 0.8 : 0.99).add(0.0, -0.03, 0.0);
        }

        return null;
    }

    private double calculatePositionEntry(PositionEntry otherPositionEntry, float delta, int index) {
        Vec3d otherVec = Vec3d.fromPolar(0.0F, delta);
        double alpha = mc.player.isGliding() ? 4.5 : 2.8;
        Vec3d nextVec = otherVec.multiply(alpha);
        Vec3d prevVec = collidePort(mc.player, nextVec, mc.player.getBoundingBox());
        double scale = nextVec.horizontalLengthSquared() > 1.0E-4 ? Math.sqrt(prevVec.horizontalLengthSquared() / nextVec.horizontalLengthSquared()) : 1.0;
        if (scale < 0.45) {
            return -1.0E7 + scale;
        }

        Vec3d curVec = mc.player.getEntityPos().add(prevVec);
        if (!mc.player.isGliding()) {
            BlockPos pos = BlockPos.ofFloored(curVec);
            if (mc.world.getFluidState(pos).isIn(FluidTags.LAVA) || mc.world.getFluidState(pos.down()).isIn(FluidTags.LAVA)) {
                return -1.0E7;
            }
        }

        double offset = Math.hypot(curVec.x - otherPositionEntry.predictedImpactPos.x, curVec.z - otherPositionEntry.predictedImpactPos.z);
        double factor = Math.hypot(curVec.x - otherPositionEntry.entity.getX(), curVec.z - otherPositionEntry.entity.getZ());
        double ratio = index == this.countOffset ? 1.35 : 0.0;
        return offset * 1.6 + factor * 0.45 + scale * 2.5 + ratio;
    }

    private void processLiving(LivingEntity entity, boolean flag) {
        this.enabledInner = true;

        try {
            mc.interactionManager.attackEntity(mc.player, entity);
            this.retries = mc.player.age;
            mc.player.swingHand(Hand.MAIN_HAND);
            if (flag) {
                AttackAura attackAuraModule = attackAuraMod();
                if (attackAuraModule != null) {
                    auraSyncPort();
                }
            }
        } finally {
            this.enabledInner = false;
        }
    }

    private float calculateLiving(LivingEntity entity, float delta) {
        if (this.shouldProcessLiving(entity) && mc.player.getY() - entity.getY() < 6.0) {
            Vec3d otherVec = mc.player.getVelocity();
            return AutoMaceTargetEntry.calculate(delta, otherVec.x, otherVec.z, entity.getX() - mc.player.getX(), entity.getZ() - mc.player.getZ(), this.countOffset);
        } else {
            return this.calculate(entity.getBoundingBox().getCenter());
        }
    }

    private LivingEntity calculateLivingEntity() {
        if (this.isVisible() && this.currentLivingEntity != null) {
            double delta = resolve(Math.max((float)(double)this.radiusPoiska.get().floatValue() + 48.0, 112.0));
            if (this.canHandleLiving(this.currentLivingEntity) && mc.player.squaredDistanceTo(this.currentLivingEntity) <= delta) {
                return this.currentLivingEntity;
            }

            if (this.matches() && this.currentLivingEntity instanceof PlayerEntity player && player.getHealth() > 0.0F && player.getEntityWorld() == mc.world) {
                for (PlayerEntity otherPlayer : mc.world.getPlayers()) {
                    if (otherPlayer != player && otherPlayer.getUuid().equals(player.getUuid()) && this.canHandleLiving(otherPlayer) && mc.player.squaredDistanceTo(otherPlayer) <= delta) {
                        this.currentLivingEntity = otherPlayer;
                        return otherPlayer;
                    }
                }
            }

            return null;
        } else {
            if (this.canHandleLiving(this.livingEntity) && mc.player.squaredDistanceTo(this.livingEntity) <= resolve((float)(double)this.radiusPoiska.get().floatValue() + 32.0)) {
                return this.livingEntity;
            }

            LivingEntity entity = this.interpolateVector2f(this.resolveVector2f());
            if (this.isVisible() && this.currentLivingEntity == null && entity != null) {
                this.currentLivingEntity = entity;
            }

            return entity;
        }
    }

    private void onMovementInputEvent(MovementInputPort movementInputEvent) {
        if (this.allows() && this.isReady()) {
            if (!this.isHovered()) {
                if (this.mansitOtPikirovaniya.get()
                    && mc.currentScreen == null
                    && !mc.player.isGliding()
                    && this.positionEntry != null
                    && this.positionEntry.impactTicks <= 14
                    && this.positionEntry.predictedHorizMiss <= 5.5) {
                    this.applyMovementInputEvent(movementInputEvent, this.smooth, true, this.positionEntry.enemyAbove);
                }
            } else if (!uiStates().isEmpty()) {
                if (this.checkCondition()) {
                    movementInputEvent.setRunning(false);
                    movementInputEvent.setVisible(false);
                    movementInputEvent.setDirty(false);
                    movementInputEvent.setLocked(false);
                    movementInputEvent.setPending(false);
                    movementInputEvent.setInitialized(false);
                    movementInputEvent.setPaused(false);
                    movementInputEvent.assignValue(0.0F);
                    movementInputEvent.setAmount(0.0F);
                }
            } else {
                AttackAura attackAuraModule = attackAuraMod();
                if (attackAuraModule != null) {
                    auraApplyMovementPort(movementInputEvent, this.livingEntity);
                }

                boolean flag = this.stage == Stage.RELAUNCH
                    && this.checkCondition()
                    && this.positionEntry == null
                    && (
                        this.enabledOuter && !this.completed && !this.isPressed()
                            || !this.enabledOuter && !this.completed && !this.isSynced() && mc.player.isOnGround() && this.measure() <= (this.isPending() ? 0.54F : 0.6F)
                    );
                if (flag) {
                    movementInputEvent.setRunning(false);
                    movementInputEvent.setVisible(false);
                    movementInputEvent.setDirty(false);
                    movementInputEvent.setLocked(false);
                    movementInputEvent.setInitialized(false);
                    movementInputEvent.setPaused(false);
                    movementInputEvent.assignValue(0.0F);
                    movementInputEvent.setAmount(0.0F);
                } else {
                    boolean active = (
                            this.stage == Stage.TAKEOFF
                                || this.stage == Stage.BOOST
                                || this.stage == Stage.CLIMB
                                || this.stage == Stage.DIVE
                                || this.stage == Stage.GLIDE_SAVE
                        )
                        && this.isSynced()
                        && !mc.player.isGliding()
                        && this.isSelected()
                        && !this.muted
                        && this.duration < 2;
                    if (active) {
                        boolean valid = (this.stage == Stage.TAKEOFF || this.stage == Stage.BOOST)
                            && !mc.player.isOnGround()
                            && !this.hovered
                            && this.checkCondition()
                            && !this.isPending();
                        if (valid) {
                            movementInputEvent.setRunning(false);
                            movementInputEvent.setVisible(false);
                            movementInputEvent.setDirty(false);
                            movementInputEvent.setLocked(false);
                            movementInputEvent.setInitialized(false);
                            movementInputEvent.setPaused(false);
                            movementInputEvent.assignValue(0.0F);
                            movementInputEvent.setAmount(0.0F);
                        } else if (this.positionEntry != null && this.positionEntry.impactTicks <= 15) {
                            this.applyMovementInputEvent(movementInputEvent, this.smooth, false, this.positionEntry.enemyAbove);
                        }

                        boolean ready = networkHandlerSprinting();
                        if (mc.player.isOnGround()) {
                            movementInputEvent.setPending(!mc.player.input.playerInput.jump());
                        } else if (ready) {
                            movementInputEvent.setPending(false);
                        } else {
                            boolean found = !mc.player.input.playerInput.jump();
                            movementInputEvent.setPending(found);
                            if (found) {
                                this.elapsed = mc.player.age;
                            }
                        }
                    } else if (!mc.player.isGliding()
                        && this.positionEntry != null
                        && this.stage != Stage.STRIKE
                        && this.stage != Stage.FINISH
                        && this.positionEntry.impactTicks <= 16) {
                        this.applyMovementInputEvent(movementInputEvent, this.smooth, true, this.positionEntry.enemyAbove);
                    } else if ((
                            this.stage == Stage.STRIKE
                                || this.stage == Stage.RELAUNCH && !this.enabledOuter && !this.completed
                        )
                        && !mc.player.isGliding()
                        && !mc.player.isOnGround()
                        && this.livingEntity != null) {
                        double delta = Math.hypot(this.livingEntity.getX() - mc.player.getX(), this.livingEntity.getZ() - mc.player.getZ());
                        if (delta > 0.45) {
                            this.applyMovementInputEvent(movementInputEvent, this.calculate(this.livingEntity.getBoundingBox().getCenter()), false, 10.0);
                        }
                    }
                }
            }
        }
    }

    private boolean acceptsItemStack(ItemStack stack) {
        return stack.isOf(Items.ELYTRA)
            && !stack.isDamageable()
            && !mc.player.hasStatusEffect(StatusEffects.LEVITATION)
            && !mc.player.isTouchingWater()
            && !mc.player.isInLava()
            && !isCoolingDownFor(mc.player, stack)
            && cooldownRemainingSeconds(stack) <= 0.0F;
    }

    private double measureLiving(LivingEntity entity, Vec3d otherVec) {
        if (entity != null && mc.player != null) {
            Vec3d nextVec = entity.getBoundingBox().getCenter().subtract(otherVec);
            double delta = nextVec.lengthSquared();
            if (delta < 1.0E-4) {
                return 0.0;
            }

            Vec3d prevVec = nextVec.multiply(1.0 / Math.sqrt(delta));
            Vec3d curVec = mc.player.getVelocity().subtract(this.buildVec(entity));
            return Math.max(0.0, curVec.dotProduct(prevVec));
        } else {
            return 0.0;
        }
    }

    private void onPacketReceiveEvent(EventPacket packetReceiveEvent) {
        ClientPlayerEntity player = mc.player;
        if (!packetReceiveEvent.isCancelled() && !BotContext.background() && player != null) {
            int index = player.age;
            if (packetReceiveEvent.getPacket() instanceof PlayerPositionLookS2CPacket positionPacket) {
                this.queue.add(new Placement(player, index, false, positionPacket, player.getEntityPos()));
            } else if (packetReceiveEvent.getPacket() instanceof ExplosionS2CPacket explodePacket
                && explodePacket.playerKnockback().filter(otherVec -> otherVec.y > 0.35).isPresent()
                && explodePacket.center().squaredDistanceTo(player.getEntityPos()) <= 16.0) {
                this.queue.add(new Placement(player, index, true, null, null));
            } else if (packetReceiveEvent.getPacket() instanceof EntityVelocityUpdateS2CPacket motionPacket && motionPacket.getEntityId() == player.getId() && motionPacket.getVelocity().y >= 0.55) {
                this.queue.add(new Placement(player, index, true, null, null));
            }
        }
    }

    private float calculate(Vec3d otherVec) {
        Vec3d nextVec = mc.player.getEyePos();
        return (float)(Math.toDegrees(Math.atan2(otherVec.z - nextVec.z, otherVec.x - nextVec.x)) - 90.0);
    }

    private static double estimateVec(Vec3d otherVec, Box box) {
        return Math.sqrt(measureVec(otherVec, box));
    }

    private int selectRegistryLookup(EnchantRegistryPort registryLookup, EnchantKeyPort resourceKey, ItemStack stack) {
        return enchantLevel(resourceKey, stack);
    }

    private void flush() {
        Object clientManagers = clientManagersPort();
        Object serviceRegistry = serviceRegistryPort();
        if (clientManagers != null && serviceRegistry != null) {
            Object rotationMode = vectorSolver().computeRotationMode();
            if (rotationMode != null) {
                controllerValidateRotation(rotationMode);
                controllerUpdateRotation(rotationMode);
            }
        }
    }

    private void advance() {
        if (mc.player != null && mc.interactionManager != null && mc.player.isUsingItem() && this.isBlocked()) {
            stopUsingItemPort();
            this.retries = mc.player.age;
        }
    }

    private void handleLiving(LivingEntity entity, int index) {
        Vec3d otherVec = entity.getEntityPos();
        Vec3d nextVec = codecBaseDelta(entity);
        TargetCandidate targetCandidate = this.map.get(entity.getId());
        if (targetCandidate == null) {
            targetCandidate = new TargetCandidate();
            targetCandidate.countLimit = index;
            targetCandidate.nextVec3 = otherVec;
            targetCandidate.prevVec3 = nextVec;
            targetCandidate.activeVec3 = Vec3d.ZERO;
            targetCandidate.countDelta = 3;
            this.map.put(entity.getId(), targetCandidate);
        } else if (targetCandidate.countLimit != index) {
            int size = index - targetCandidate.countLimit;
            if (size > 0 && size <= 6) {
                Vec3d prevVec = otherVec.subtract(targetCandidate.nextVec3);
                Vec3d curVec = nextVec.subtract(targetCandidate.prevVec3);
                boolean flag = prevVec.horizontalLengthSquared() > 4.0E-4
                    || Math.abs(prevVec.y) > 9.0E-4
                    || curVec.horizontalLengthSquared() > 4.0E-4
                    || Math.abs(curVec.y) > 9.0E-4;
                if (!flag) {
                    targetCandidate.countDelta++;
                    if (targetCandidate.countDelta >= 2) {
                        targetCandidate.activeVec3 = Vec3d.ZERO;
                    } else {
                        targetCandidate.activeVec3 = targetCandidate.activeVec3.multiply(0.5);
                    }
                } else {
                    Vec3d tmpVec = curVec.lengthSquared() > 4.0E-4 ? curVec : prevVec;
                    Vec3d altVec = tmpVec.multiply(1.0 / size);
                    if (Double.isFinite(altVec.lengthSquared()) && !(altVec.lengthSquared() > 16.0)) {
                        boolean active = altVec.subtract(targetCandidate.activeVec3).lengthSquared() > 0.12;
                        targetCandidate.activeVec3 = targetCandidate.countDelta < 2 && !active ? targetCandidate.activeVec3.multiply(0.15).add(altVec.multiply(0.85)) : altVec;
                        targetCandidate.countDelta = 0;
                    } else {
                        targetCandidate.activeVec3 = Vec3d.ZERO;
                        targetCandidate.countDelta = 2;
                    }
                }

                targetCandidate.countLimit = index;
                targetCandidate.nextVec3 = otherVec;
                targetCandidate.prevVec3 = nextVec;
            } else {
                targetCandidate.countLimit = index;
                targetCandidate.nextVec3 = otherVec;
                targetCandidate.prevVec3 = nextVec;
                targetCandidate.activeVec3 = Vec3d.ZERO;
                targetCandidate.countDelta = 3;
            }
        }
    }

    private float calculate(float delta, float alpha) {
        for (int index : new int[]{0, 32, -32, 65, -65, 95, -95}) {
            float scale = MathHelper.wrapDegrees(delta + index * this.countOffset);
            if (this.isVecValid(Vec3d.fromPolar(alpha, scale), 5.0)) {
                return scale;
            }
        }

        return delta;
    }

    private void update(boolean flag) {
        this.tick(0);
        this.running = true;
        this.locked = flag;
        this.countConfig = Integer.MIN_VALUE;
    }

    private boolean checkCondition() {
        return guiMoveLegit();
    }

    private void sync() {
        if (uiStates().isEmpty()) {
            if (this.depth <= 0 && mc.player.age != this.retries) {
                if (mc.player.isUsingItem()) {
                    this.advance();
                } else {
                    this.align();
                    if (uiStates().isEmpty()) {
                        this.layout();
                        this.refresh(false);
                        this.clear();
                    }
                }
            } else {
                if (this.depth > 0) {
                    this.depth--;
                }
            }
        }
    }

    @Override
    public void onDisable() {
        this.configure();
        if (this.isReady() && this.matches() && mc.player.age != this.retries && !mc.player.isUsingItem()) {
            this.update(true, false);
        } else {
            this.update(false, false);
        }

        super.onDisable();
    }

    private float calculatePositionEntry(PositionEntry otherPositionEntry) {
        if (otherPositionEntry.enemyVel.horizontalLengthSquared() >= 0.04) {
            return (float)(Math.toDegrees(Math.atan2(otherPositionEntry.enemyVel.z, otherPositionEntry.enemyVel.x)) - 90.0);
        }

        double delta = mc.player.getX() - otherPositionEntry.entity.getX();
        double alpha = mc.player.getZ() - otherPositionEntry.entity.getZ();
        return delta * delta + alpha * alpha > 1.0E-4 ? (float)(Math.toDegrees(Math.atan2(alpha, delta)) - 90.0) : mc.player.getYaw();
    }

    private boolean checkLiving(LivingEntity entity) {
        return this.breakShield.get() && entity != null && (this.matchesLiving(entity) || entity.getMainHandStack().isOf(Items.SHIELD) || entity.getOffHandStack().isOf(Items.SHIELD));
    }

    private boolean isValidItemStack(ItemStack stack) {
        return mc.player != null && stack != null && !stack.isEmpty() && stack.isOf(Items.ENDER_PEARL)
            ? !isCoolingDownFor(mc.player, stack) && cooldownRemainingSeconds(stack) <= 0.0F
            : false;
    }

    private int selectList(List<ItemStack> stackList, int index, int size) {
        int width = -1;
        int height = -1;

        for (int i = index; i < size; i++) {
            ItemStack stack = (ItemStack)stackList.get(i);
            if (!stack.isEmpty() && stack.getItem() instanceof AxeItem && !isCoolingDownFor(mc.player, stack)) {
                int color = stack.isOf(Items.NETHERITE_AXE)
                    ? 5
                    : (stack.isOf(Items.DIAMOND_AXE) ? 4 : (stack.isOf(Items.IRON_AXE) ? 3 : (stack.isOf(Items.STONE_AXE) ? 2 : 1)));
                if (color > height) {
                    height = color;
                    width = i;
                }
            }
        }

        return width;
    }

    private boolean matches() {
        return this.lastObject == mc.world && this.nextObject == mc.player;
    }

    private boolean isFinished() {
        return this.positionEntry != null && this.positionEntry.impactTicks <= 7 && this.positionEntry.predictedHorizMiss <= 5.5;
    }

    private int rank() {
        int index = 2;
        if (mc.getNetworkHandler() != null && mc.player != null) {
            PlayerListEntry playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (playerInfo != null && playerInfo.getLatency() > 0) {
                index = MathHelper.clamp((int)Math.ceil(playerInfo.getLatency() / 50.0) + 1, 1, 4);
            }
        }

        return index;
    }

    private Vector2f interpolate(Vec3d otherVec) {
        Vec3d nextVec = otherVec.subtract(mc.player.getEyePos());
        float delta = (float)(Math.toDegrees(Math.atan2(nextVec.z, nextVec.x)) - 90.0);
        float alpha = (float)(-Math.toDegrees(Math.atan2(nextVec.y, Math.hypot(nextVec.x, nextVec.z))));
        return new Vector2f(MathHelper.wrapDegrees(delta), MathHelper.clamp(alpha, -90.0F, 90.0F));
    }

    private void layout() {
        Object clientManagers = clientManagersPort();
        if (clientManagers != null) {
            AttackAura attackAuraModule = attackAuraMod();
            if (attackAuraModule != null) {
                auraApplyRotationPort(this.rotationModeImpl);
            }
        }

        this.flush();
    }

    private int select(int index, int size, boolean flag, boolean active) {
        List nonNullList = mainInv();
        int width = Math.min(9, nonNullList.size());
        if (this.priority >= 0 && this.priority < width && this.priority != index && this.priority != size && this.isStackValid((ItemStack)nonNullList.get(this.priority), flag, active)) {
            return this.priority;
        }

        for (int i = 0; i < width; i++) {
            if (i != index && i != size && ((ItemStack)nonNullList.get(i)).isEmpty()) {
                return i;
            }
        }

        for (int j = 0; j < width; j++) {
            if (j != index && j != size) {
                ItemStack stack = (ItemStack)nonNullList.get(j);
                if (this.isStackValid(stack, flag, active) && !stack.isOf(Items.TOTEM_OF_UNDYING) && !stack.isOf(Items.SHIELD)) {
                    return j;
                }
            }
        }

        for (int k = 0; k < width; k++) {
            if (k != index && k != size) {
                return k;
            }
        }

        return mc.player.getInventory().getSelectedSlot();
    }

    private boolean isRunning() {
        if (mc.world != null && mc.player != null) {
            for (Entity entity : mc.world.getEntities()) {
                if (entity instanceof EnderPearlEntity thrownEnderpearl && thrownEnderpearl.isAlive() && thrownEnderpearl.getOwner() == mc.player) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private void tick() {
        Placement placement;
        while ((placement = this.queue.poll()) != null) {
            if (placement.player() == mc.player && this.stage != Stage.IDLE) {
                if (placement.position() == null) {
                    if (placement.windBurst() && this.locked && shouldApply(placement.tick(), this.port, 10)) {
                        this.countConfig = placement.tick();
                        this.dirty = true;
                    }
                } else {
                    if ((this.stage == Stage.TAKEOFF || this.stage == Stage.GLIDE_SAVE)
                        && shouldApply(placement.tick(), this.elapsed, 4)) {
                        this.duration++;
                    }

                    this.calculateVec(placement.position(), placement.beforePosition(), placement.tick());
                }
            }
        }
    }

    private void compact() {
        this.livingEntity = this.calculateLivingEntity();
        if (this.livingEntity == null) {
            this.refresh();
        } else if (this.count > 60) {
            if (this.supports()) {
                this.tick(0);
                this.reconcile();
            } else {
                this.apply(0);
            }
        } else if (this.stride != Integer.MIN_VALUE && this.isSynced()) {
            uiStates().removeIf(this::isValidState);
            this.apply();
        } else {
            double delta = (float)(double)this.distanceUdara.get().floatValue();
            double alpha = estimateVec(mc.player.getEntityPos().add(0.0, this.count(), 0.0), this.livingEntity.getBoundingBox());
            if (this.capacity != this.livingEntity.getId()) {
                this.progress = Double.POSITIVE_INFINITY;
                this.capacity = this.livingEntity.getId();
            }

            this.progress = Math.min(this.progress, alpha);
            boolean flag = this.progress <= delta + 0.55 && alpha > this.progress + 0.12;
            boolean active = !mc.player.isOnGround() && !mc.player.isTouchingWater() && !mc.player.isInLava();
            if (active && this.isSynced() && !this.isFinished()) {
                boolean valid = uiStates().stream().anyMatch(this::isStateValid);
                int index = valid ? Math.max(1, this.indexOf() - this.count) : this.indexOf();
                if (flag || this.count > 0 && this.calculateLiving(this.livingEntity, index, 11) > delta) {
                    if (valid) {
                        if (uiStates().stream().allMatch(this::isStateValid)) {
                            uiRefresh();
                        } else {
                            uiStates().removeIf(this::isStateValid);
                        }
                    }

                    this.apply();
                    return;
                }
            }

            if (this.isSynced() && uiStates().isEmpty()) {
                this.enabledLast = false;
                this.trigger();
            }

            Vec3d otherVec = this.resolveVec(this.livingEntity);
            this.vec = otherVec;
            this.vec3 = null;
            this.handleLiving(this.livingEntity, otherVec, true);
            if (uiStates().isEmpty()) {
                if (!this.expanded) {
                    this.handleLiving(this.livingEntity);
                } else {
                    int size = this.sample();
                    boolean ready = !this.loaded && this.matchesLiving(this.livingEntity) && size != -1;
                    if (ready) {
                        if (mc.player.getInventory().getSelectedSlot() != size) {
                            this.isReady(size);
                        }
                    } else if (mc.player.age > this.countInner) {
                        int width = this.calculateLiving(this.livingEntity);
                        if (width >= 0 && mc.player.getInventory().getSelectedSlot() != width) {
                            this.isReady(width);
                        }
                    }
                }
            }

            if (!this.isValid((float)(double)this.distanceUdara.get().floatValue())) {
                if (active && !this.isSynced() && !shouldApply(mc.player.age, this.countInner, 2)) {
                    boolean found = !this.interpolateLiving(this.livingEntity, delta);
                    if ((flag || found) && !this.isFinished()) {
                        this.apply();
                        return;
                    }
                }

                if (!mc.player.isOnGround() && !mc.player.isTouchingWater() && !mc.player.isInLava()) {
                    this.countLast = 0;
                } else if (++this.countLast >= 1) {
                    if (this.supports()) {
                        this.tick(0);
                        this.reconcile();
                    } else {
                        this.apply(0);
                    }
                }
            }
        }
    }

    private void restore() {
        if (this.age == mc.player.getInventory().getSelectedSlot() && this.cooldown >= 0) {
            this.pending = true;
            this.countTarget = mc.player.age;
            this.countSource = this.cooldown;
            this.countResult = -1;
            this.seed = -1;
        }

        this.age = -1;
        this.cooldown = -1;
    }

    private void refresh(boolean flag) {
        AttackAura attackAuraModule = attackAuraMod();
        if (attackAuraModule != null && auraEnabledPort() != flag) {
            auraSetEnabledPort(flag);
        }
    }

    private void applyStage(Stage otherStage) {
        if (otherStage == Stage.TAKEOFF || otherStage == Stage.GLIDE_SAVE) {
            this.duration = 0;
            this.elapsed = Integer.MIN_VALUE;
        }

        if (otherStage == Stage.STRIKE) {
            this.stride = Integer.MIN_VALUE;
            this.progress = Double.POSITIVE_INFINITY;
            this.capacity = Integer.MIN_VALUE;
        }

        this.stage = otherStage;
        this.count = 0;
        this.countCurrent = 0;
    }

    private boolean verifyState() {
        return this.mode.is("Обычный") || this.mode.is("HvH");
    }

    private int sample() {
        List nonNullList = mainInv();
        return this.selectList(nonNullList, 0, Math.min(9, nonNullList.size()));
    }

    private boolean matchesItemStack(ItemStack stack) {
        return mc.player != null && stack != null && !stack.isEmpty() && stack.isOf(Items.FIREWORK_ROCKET)
            ? !isCoolingDownFor(mc.player, stack) && cooldownRemainingSeconds(stack) <= 0.0F
            : false;
    }

    private Vec3d resolveVec(float delta, float alpha, Vec3d otherVec) {
        Vec3d nextVec = Vec3d.fromPolar(alpha, delta);
        double scale = Math.hypot(nextVec.x, nextVec.z);
        double offset = Math.hypot(otherVec.x, otherVec.z);
        double factor = Math.toRadians(alpha);
        double ratio = Math.cos(factor);
        double dist = ratio * ratio * Math.min(1.0, nextVec.length() / 0.4);
        Vec3d prevVec = otherVec.add(0.0, -0.08 + dist * 0.06, 0.0);
        if (prevVec.y < 0.0 && scale > 0.0) {
            double coord = prevVec.y * -0.1 * dist;
            prevVec = prevVec.add(nextVec.x / scale * coord, coord, nextVec.z / scale * coord);
        }

        if (factor < 0.0 && scale > 0.0) {
            double weight = offset * -Math.sin(factor) * 0.04;
            prevVec = prevVec.add(-nextVec.x / scale * weight, weight * 3.2, -nextVec.z / scale * weight);
        }

        if (scale > 0.0) {
            prevVec = prevVec.add((nextVec.x / scale * offset - prevVec.x) * 0.1, 0.0, (nextVec.z / scale * offset - prevVec.z) * 0.1);
        }

        return prevVec.multiply(0.99, 0.98, 0.99);
    }

    private float compute() {
        float delta = this.checkCondition() ? 8.0F : 4.5F;
        return MathHelper.clamp(Math.max((float)(double)this.distanceNagrudnika.get(), delta), delta, 18.0F);
    }

    private void interpolate() {
        if (this.duration < 2 && (!this.isSynced() || mc.player.isGliding() || this.isSelected())) {
            if (!this.isSynced()) {
                if (uiStates().isEmpty()) {
                    this.enabledCurrent = false;
                    this.applyStage(Stage.EQUIP_ELYTRA);
                }
            } else if (uiStates().isEmpty()) {
                if (this.count <= 35) {
                    this.livingEntity = this.calculateLivingEntity();
                    float delta = this.synced ? 16.0F : this.interpolateLiving(this.livingEntity);
                    if (this.positionEntry != null && this.positionEntry.impactTicks <= 16) {
                        this.value = this.smooth;
                        delta = MathHelper.clamp(delta, -44.0F, -28.0F);
                    } else if (this.livingEntity != null) {
                        double alpha = this.calculateVec(this.livingEntity.getBoundingBox().getCenter());
                        if (alpha > 0.35) {
                            this.value = this.calculateLiving(this.livingEntity, this.value);
                        }
                    }

                    this.update(this.value, delta, true);
                    if (mc.player.isGliding()) {
                        if (this.isLoaded()) {
                            return;
                        }

                        this.applyStage(Stage.BOOST);
                        this.prune();
                    }
                } else if (this.isVisible() && ++this.interval < 2 && this.supports()) {
                    this.tick(0);
                    this.reconcile();
                } else {
                    this.handleText("Не удалось раскрыть элитры");
                    this.process(true);
                }
            }
        } else {
            this.process(true);
        }
    }

    private void broadcast() {
        if (!BotContext.background()) {
            if (!this.isReady()) {
                this.queue.clear();
                this.configure();
                this.prepare();
                if (this.stage != Stage.IDLE) {
                    this.update(false, false);
                }
            } else if (this.stage != Stage.IDLE && !this.matches()) {
                this.update(false, false);
                this.configure();
            } else {
                this.tick();
                this.compose();
                this.track();
                this.handle();
                if (this.stage != Stage.IDLE) {
                    if (mc.currentScreen != null) {
                        this.process(false);
                    }

                    if (this.muted) {
                        if (mc.player.age > this.retries) {
                            boolean flag = this.paused;
                            this.muted = false;
                            this.paused = false;
                            this.update(true, flag);
                        }
                    } else {
                        this.adjust();
                        this.flush();
                        this.refresh(true);
                        this.count++;
                        switch (this.stage) {
                            case IDLE:
                            default:
                                break;
                            case EQUIP_ELYTRA:
                                this.calculate();
                                break;
                            case TAKEOFF:
                                this.interpolate();
                                break;
                            case BOOST:
                                this.prune();
                                break;
                            case CLIMB:
                                this.publish();
                                break;
                            case DIVE:
                                this.rebuild();
                                break;
                            case STRIKE:
                                this.compact();
                                break;
                            case GLIDE_SAVE:
                                this.drain();
                                break;
                            case RELAUNCH:
                                this.reconcile();
                                break;
                            case FINISH:
                                this.sync();
                        }
                    }
                }
            }
        }
    }

    private boolean isReady() {
        return mc.player != null
            && mc.world != null
            && mc.interactionManager != null
            && mc.getNetworkHandler() != null
            && mc.player.isAlive()
            && !mc.player.isRemoved()
            && !mc.player.isSpectator();
    }

    private int calculateList(List<ItemStack> stackList, int index, int size, LivingEntity entity, double delta, EnchantRegistryPort registryLookup) {
        int width = -1;
        double alpha = -1.0;

        for (int i = index; i < size; i++) {
            ItemStack stack = (ItemStack)stackList.get(i);
            if (!stack.isEmpty() && stack.isOf(Items.MACE) && !isCoolingDownFor(mc.player, stack)) {
                double scale = this.interpolateItemStack(stack, entity, delta, registryLookup);
                if (scale > alpha) {
                    alpha = scale;
                    width = i;
                }
            }
        }

        return width;
    }

    private void reconcile() {
        if (!uiStates().isEmpty()) {
            if (this.closed && this.vector2f != null) {
                this.update(this.vector2f.x, this.vector2f.y, true);
            }
        } else {
            this.livingEntity = this.calculateLivingEntity();
            if (this.livingEntity == null) {
                this.refresh();
            } else {
                Vec3d otherVec = this.livingEntity.getBoundingBox().getCenter();
                this.vec = otherVec;
                this.vec3 = null;
                double delta = this.estimate(8.0);
                if (this.running && !this.completed) {
                    if (this.count > 80 || mc.player.isTouchingWater() || mc.player.isInLava() || !this.isValid()) {
                        this.process(true);
                        return;
                    }

                    if (!this.isBlocked() || this.pending) {
                        return;
                    }

                    if (mc.player.isUsingItem()) {
                        this.advance();
                        return;
                    }

                    if (this.isSynced() || this.weigh() >= 0) {
                        if (this.isSynced() || !this.isFinished()) {
                            this.register();
                        }

                        return;
                    }

                    if (!mc.player.isOnGround() || this.locked || !this.otkidyvatPerl.get() || !this.isEmpty() || this.clamp() > 0.6F) {
                        return;
                    }

                    this.enabledOuter = true;
                }

                if (this.enabledOuter && !this.completed) {
                    float alpha = this.clamp();
                    if (this.otkidyvatPerl.get() && this.isEmpty() && !(alpha > 0.65F) && this.count <= 18 && !mc.player.isSubmergedInWater()) {
                        if (this.vector2f == null || this.count % 5 == 0) {
                            TimingEntry timingEntry = this.computeTimingEntry(this.livingEntity);
                            if (timingEntry != null) {
                                this.vector2f = timingEntry.aim();
                                this.version = timingEntry.impactTicks();
                                this.lastVec3 = timingEntry.impact();
                            } else {
                                this.vector2f = null;
                            }
                        }

                        if (this.vector2f != null) {
                            this.update(this.vector2f.x, this.vector2f.y, true);
                            if (this.isBlocked() && !this.pending) {
                                if (mc.player.isUsingItem()) {
                                    this.advance();
                                    return;
                                }

                                float scale = Math.abs(mc.player.getPitch() - this.vector2f.y);
                                float offset = Math.abs(MathHelper.wrapDegrees(mc.player.getYaw() - this.vector2f.x));
                                if ((scale > 8.0F || offset > 12.0F) && this.count <= 5) {
                                    return;
                                }

                                if (alpha > 0.0F) {
                                    return;
                                }

                                if (this.send()) {
                                    this.completed = true;
                                    if (this.hash == Integer.MIN_VALUE) {
                                        this.hash = mc.player.age;
                                    }

                                    if (this.currentVec3 == null) {
                                        this.currentVec3 = mc.player.getEntityPos();
                                    }
                                }

                                return;
                            }

                            return;
                        }

                        this.updateView();
                    } else {
                        this.updateView();
                    }
                }

                if (this.completed) {
                    if (this.positionEntry != null && this.positionEntry.impactTicks <= 12) {
                        this.update(this.smooth, 0.0F, true);
                    } else {
                        this.update(this.calculate(otherVec), this.interpolateLiving(this.livingEntity), true);
                    }

                    if (this.closed) {
                        return;
                    }

                    if (this.isRunning()) {
                        this.triggered = true;
                    }

                    int index = mc.player.age - this.hash;
                    boolean flag = this.countBounds > this.hash;
                    boolean active = index >= (this.triggered ? 34 : Math.max(12, this.version + 4));
                    if (!flag && !active) {
                        boolean valid = this.version > 0
                            && index >= Math.max(3, this.version - 3)
                            && this.positionEntry == null
                            && mc.player.distanceTo(this.livingEntity) >= 6.0F
                            && this.measure() <= (this.checkCondition() ? 0.48F : 0.24F);
                        if (valid && !this.isSynced() && !this.enabledCurrent) {
                            int size = this.weigh();
                            if (size >= 0) {
                                this.enabledCurrent = this.isCountValid(size, "amt_pearl_equip", null);
                            }
                        }

                        return;
                    }

                    this.updateView();
                }

                if (!this.isSynced()
                    && !mc.player.isOnGround()
                    && MaceItem.shouldDealAdditionalDamage(mc.player)
                    && estimateVec(mc.player.getEyePos(), this.livingEntity.getBoundingBox()) <= (float)(double)this.distanceUdara.get().floatValue() + 0.35) {
                    this.loaded = false;
                    this.countInner = Integer.MIN_VALUE;
                    this.applyStage(Stage.STRIKE);
                    this.compact();
                } else {
                    if (!this.isSynced()) {
                        boolean ready = this.isFinished();
                        boolean found = delta < 3.8 && mc.player.distanceTo(this.livingEntity) <= 6.5F;
                        boolean matched = mc.player.hurtTime >= 5 && mc.player.distanceTo(this.livingEntity) <= 4.6F;
                        if (ready || found || matched) {
                            float factor = ready ? this.smooth : MathHelper.wrapDegrees(this.calculate(otherVec) + this.countOffset * 115.0F);
                            this.update(factor, 0.0F, true);
                            return;
                        }
                    }

                    this.update(this.positionEntry != null && this.positionEntry.impactTicks <= 14 ? this.smooth : this.calculate(otherVec), this.interpolateLiving(this.livingEntity), true);
                    if (this.level <= 0 && mc.player.age != this.retries && !this.pending) {
                        if (mc.player.isUsingItem()) {
                            this.advance();
                        } else if (!this.isValid()) {
                            this.handleText("Нет элитр в инвентаре");
                            this.apply(0);
                        } else if (!this.isDirty() && !this.enabled) {
                            this.handleText("Закончились фейерверки");
                            this.apply(0);
                        } else if (this.selectLiving(this.livingEntity) == -1) {
                            this.handleText("Нет булавы в инвентаре");
                            this.apply(0);
                        } else {
                            float ratio = this.measure();
                            if (!(ratio > 3.5F) && this.count <= 115) {
                                if (!this.enabled || mc.player.isOnGround()) {
                                    float dist = this.isSynced() ? (mc.player.isGliding() ? 0.08F : 0.22F) : (this.checkCondition() ? 0.5F : 0.24F);
                                    if (!(ratio > dist)) {
                                        this.register();
                                    }
                                } else if (!this.isFinished()) {
                                    this.register();
                                }
                            } else {
                                if (ratio > 0.05F) {
                                    this.handleText(String.format(Locale.US, "Фейерверк в КД (%.1f сек)", ratio));
                                }

                                this.apply(0);
                            }
                        }
                    } else {
                        if (this.level > 0) {
                            this.level--;
                        }
                    }
                }
            }
        }
    }

    private Vec3d buildVec(LivingEntity entity) {
        if (entity == null || mc.player == null) {
            return Vec3d.ZERO;
        }

        if (entity == mc.player) {
            return entity.getVelocity();
        }

        TargetCandidate targetCandidate = this.map.get(entity.getId());
        if (targetCandidate != null && mc.player.age - targetCandidate.countLimit <= 3) {
            return targetCandidate.countDelta >= 2 ? Vec3d.ZERO : targetCandidate.activeVec3;
        }

        Vec3d otherVec = new Vec3d(entity.getX() - entity.lastX, entity.getY() - entity.lastY, entity.getZ() - entity.lastZ);
        return Double.isFinite(otherVec.lengthSquared()) && !(otherVec.lengthSquared() > 16.0) && !(otherVec.horizontalLengthSquared() < 0.0025) ? otherVec : Vec3d.ZERO;
    }

    private void handle() {
        if (this.initialized) {
            boolean flag = this.object == mc.world && this.currentObject == mc.player;
            this.configure();
            if (flag && this.allows() && this.isReady() && mc.currentScreen == null) {
                if (this.stage != Stage.IDLE) {
                    this.handleText("Заход отменён");
                    this.process(true);
                } else {
                    this.format();
                }
            }
        }
    }

    private boolean isPressed() {
        if (mc.player == null) {
            return false;
        }

        if (this.isValidItemStack(mc.player.getOffHandStack())) {
            return true;
        }

        List nonNullList = mainInv();

        for (int i = 0; i < Math.min(9, nonNullList.size()); i++) {
            if (this.isValidItemStack((ItemStack)nonNullList.get(i))) {
                return true;
            }
        }

        return false;
    }

    public void enqueue() {
        if (this.allows() && this.isReady() && mc.currentScreen == null) {
            this.object = mc.world;
            this.currentObject = mc.player;
            this.initialized = true;
        }
    }

    private void refresh(int index, int size) {
        this.pending = true;
        this.countTarget = mc.player.age;
        this.countSource = index;
        this.countResult = index;
        this.seed = size;
    }

    private boolean isAvailable() {
        if (this.isBlocked() && uiStates().isEmpty() && this.canRun()) {
            if (this.measure() > 0.0F) {
                return false;
            }

            if (!true) {
                return false;
            }

            if (mc.player.isUsingItem()) {
                this.advance();
                return false;
            }

            if (this.matchesItemStack(mc.player.getOffHandStack())) {
                ActionResult interactionResult = mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
                this.retries = mc.player.age;
                this.restore();
                if (interactionResult.isAccepted()) {
                    mc.player.swingHand(Hand.OFF_HAND);
                    return true;
                } else {
                    return false;
                }
            } else {
                for (int i = 0; i < 9; i++) {
                    if (this.matchesItemStack(mc.player.getInventory().getStack(i))) {
                        if (!this.select(i)) {
                            return false;
                        }

                        ActionResult otherInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                        this.retries = mc.player.age;
                        this.restore();
                        if (otherInteractionResult.isAccepted()) {
                            mc.player.swingHand(Hand.MAIN_HAND);
                        }

                        return otherInteractionResult.isAccepted();
                    }
                }

                int index = this.offsetOf();
                if (index >= 9 && index < 36) {
                    int size = mc.player.getInventory().getSelectedSlot();
                    if (size < 0 || size > 8) {
                        return false;
                    }

                    if (this.checkCondition()) {
                        boolean flag = this.stage == Stage.DIVE;
                        Runnable task = () -> {
                            this.focused = false;
                            if (this.isReady() && this.isBlocked() && this.canRun() && this.matchesItemStack(mc.player.getInventory().getStack(index))) {
                                uiSwap(size, index);
                                this.refresh(size, index);
                                uiSend();
                                ActionResult nextInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                                this.retries = mc.player.age;
                                if (flag) {
                                    this.limit = mc.player.age;
                                } else {
                                    this.total = mc.player.age;
                                }

                                if (nextInteractionResult.isAccepted()) {
                                    mc.player.swingHand(Hand.MAIN_HAND);
                                }
                            } else {
                                if (this.isReady()) {
                                    if (flag) {
                                        this.dragging = false;
                                        this.pressed = false;
                                    } else if (this.stage == Stage.CLIMB) {
                                        this.hovered = false;
                                        this.applyStage(Stage.BOOST);
                                    }
                                }
                            }
                        };
                        this.focused = true;
                        uiQueue("amt_firework", task);
                        return true;
                    }

                    uiSwap(size, index);
                    ActionResult prevInteractionResult = mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    this.retries = mc.player.age;
                    if (prevInteractionResult.isAccepted()) {
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }

                    this.pending = true;
                    this.countTarget = mc.player.age;
                    this.countSource = size;
                    this.countResult = size;
                    this.seed = index;
                    return prevInteractionResult.isAccepted();
                } else {
                    return false;
                }
            }
        } else {
            return false;
        }
    }

    private Vector2f interpolateVector2f(Vec3d otherVec, LivingEntity entity) {
        Vector2f nextVec = this.interpolate(otherVec);
        Vec3d prevVec = new Vec3d(otherVec.x - mc.player.getX(), 0.0, otherVec.z - mc.player.getZ());
        double delta = prevVec.length();
        double alpha = mc.player.getEyePos().y - otherVec.y;
        float scale = mc.player.fallDistance > 1.5 ? 14.0F : 8.0F;
        if (this.hasTarget() || this.estimate(2.2) < 1.4) {
            scale = Math.max(scale, 26.0F);
        }

        boolean flag = this.isLocked();
        if (!flag && delta <= 13.0 && alpha >= 3.8 && (mc.player.getVelocity().y > -0.54 || mc.player.fallDistance <= 1.65F)) {
            scale = Math.max(scale, alpha >= 5.5 ? 36.0F : 28.0F);
        }

        if (alpha < 0.0) {
            return new Vector2f(nextVec.x, scale);
        }

        if (alpha <= 4.5) {
            return new Vector2f(nextVec.x, Math.max(nextVec.y, scale));
        }

        boolean active = this.breakShield.get() && this.isEligible() && this.checkLiving(entity) && alpha <= 22.0 && mc.player.getVelocity().y < -1.05;
        if (flag && !active) {
            float offset = entity != null && entity.isGliding() && delta > 12.0 ? 14.0F : 24.0F;
            return new Vector2f(nextVec.x, Math.max(nextVec.y, offset));
        }

        if (!active && delta <= 0.95) {
            return new Vector2f(nextVec.x, Math.max(nextVec.y, scale));
        }

        double factor = delta > 1.0E-4 ? mc.player.getVelocity().dotProduct(prevVec.multiply(1.0 / delta)) : 0.0;
        if (!active && factor > 0.0 && factor * 5.0 >= delta) {
            return new Vector2f(nextVec.x, Math.max(nextVec.y, scale));
        }

        float ratio;
        if (delta >= 4.0) {
            ratio = 52.0F;
        } else {
            float dist = (float)MathHelper.clamp((4.0 - delta) / 3.05, 0.0, 1.0);
            ratio = MathHelper.lerp(dist, 52.0F, 88.0F);
        }

        if (active) {
            ratio = Math.min(ratio, 48.0F);
        }

        return new Vector2f(nextVec.x, MathHelper.clamp(nextVec.y, scale, Math.max(scale, ratio)));
    }

    private void onRender3DEventFromRender(EventRender3D event) {
        if (this.isHovered() && this.otobrazhatTarget.get() && mc.player != null && mc.world != null) {
            if (this.livingEntity != null && this.livingEntity.isAlive()) {
                Box box = this.livingEntity.getBoundingBox();
                int index = this.stage == Stage.STRIKE
                    ? argbOf(255, 70, 70, 170)
                    : argbOf(90, 180, 255, 140);
                renderBoxCall(
                    event.getMatrixStack(),
                    null,
                    event.getCameraPos(),
                    box.minX,
                    box.minY,
                    box.minZ,
                    box.maxX,
                    box.maxY,
                    box.maxZ,
                    index,
                    false
                );
            }

            if (this.vec3 != null && this.predictBystryh.get()) {
                double delta = 0.2;
                renderBoxCall(
                    event.getMatrixStack(),
                    null,
                    event.getCameraPos(),
                    this.vec3.x - delta,
                    this.vec3.y - delta,
                    this.vec3.z - delta,
                    this.vec3.x + delta,
                    this.vec3.y + delta,
                    this.vec3.z + delta,
                    argbOf(255, 210, 60, 120),
                    true
                );
            }
        }
    }

    private double interpolateLiving(LivingEntity entity, int index, int size, int width) {
        Vec3d otherVec = mc.player.getEntityPos();
        Box box = mc.player.getBoundingBox();
        Vec3d nextVec = mc.player.getVelocity();
        double delta = mc.player.fallDistance;
        double alpha = this.count();
        Box otherBox = entity.getBoundingBox();
        Vec3d prevVec = this.buildVec(entity);
        boolean flag = this.isValidLiving(entity, prevVec) || !entity.isOnGround();
        boolean active = entity.isGliding() && this.isValidLiving(entity);
        Vec3d curVec = entity.getRotationVector();
        Vec3d tmpVec = flag ? new Vec3d(prevVec.x, entity.isOnGround() ? 0.0 : MathHelper.clamp(prevVec.y, -2.0, 1.95), prevVec.z) : Vec3d.ZERO;
        int height = Math.max(1, index);
        int color = Math.max(height + 2, index + size);
        double scale = Double.MAX_VALUE;

        for (int i = 1; i <= color; i++) {
            if (i <= width && mc.player.isGliding()) {
                nextVec = this.resolveVec(mc.player.getYaw(), mc.player.getPitch(), nextVec);
                if (nextVec.y > -0.5) {
                    delta = 1.0;
                }
            } else {
                nextVec = new Vec3d(nextVec.x * 0.91, (nextVec.y - 0.08) * 0.98F, nextVec.z * 0.91);
            }

            Vec3d altVec = collidePort(mc.player, nextVec, box);
            if (nextVec.y < 0.0 && altVec.y > nextVec.y + 1.0E-4) {
                break;
            }

            if (altVec.y < 0.0) {
                delta -= altVec.y;
            } else if (altVec.y > 0.0) {
                delta = 0.0;
            }

            otherVec = otherVec.add(altVec);
            box = box.offset(altVec);
            nextVec = new Vec3d(
                Math.abs(altVec.x - nextVec.x) > 1.0E-4 ? 0.0 : nextVec.x,
                Math.abs(altVec.y - nextVec.y) > 1.0E-4 ? 0.0 : nextVec.y,
                Math.abs(altVec.z - nextVec.z) > 1.0E-4 ? 0.0 : nextVec.z
            );
            otherBox = otherBox.offset(tmpVec);
            if (active && i <= 8) {
                tmpVec = tmpVec.add(
                    curVec.x * 0.1 + (curVec.x * 1.5 - tmpVec.x) * 0.5,
                    curVec.y * 0.1 + (curVec.y * 1.5 - tmpVec.y) * 0.5,
                    curVec.z * 0.1 + (curVec.z * 1.5 - tmpVec.z) * 0.5
                );
            } else if (entity.isGliding()) {
                tmpVec = tmpVec.multiply(0.96);
            } else if (!entity.isOnGround()) {
                tmpVec = new Vec3d(tmpVec.x * 0.91, (tmpVec.y - 0.08) * 0.98, tmpVec.z * 0.91);
            }

            if (i >= height && delta > 1.58) {
                double offset = estimateVec(otherVec.add(0.0, alpha, 0.0), otherBox);
                if (offset < scale) {
                    scale = offset;
                }
            }

            if (otherVec.y + alpha < otherBox.minY - 3.6 && nextVec.y < 0.0) {
                break;
            }
        }

        return scale;
    }

    private void publish() {
        if (!mc.player.isOnGround() || (this.focused || !uiStates().isEmpty() || this.count <= 4) && this.count <= 12) {
            if (!mc.player.isGliding()) {
                if (!this.isSynced() || mc.player.isOnGround() || this.count > 15) {
                    if (this.isVisible() && ++this.interval < 2 && this.supports()) {
                        this.tick(3);
                    } else {
                        this.process(true);
                    }
                }
            } else {
                if (mc.player.horizontalCollision && mc.player.getVelocity().horizontalLength() < 0.08) {
                    this.countCurrent++;
                } else {
                    this.countCurrent = 0;
                }

                this.livingEntity = this.calculateLivingEntity();
                boolean flag = this.isLocked();
                boolean active = this.isEntityValid(this.livingEntity);
                boolean valid = this.shouldProcessLiving(this.livingEntity);
                double delta = this.estimate(12.0);
                float alpha = this.value;
                float scale = this.interpolateLiving(this.livingEntity);
                if (this.positionEntry != null && this.positionEntry.impactTicks <= 15) {
                    if (flag && this.livingEntity != null) {
                        float offset = this.calculate(this.livingEntity.getBoundingBox().getCenter());
                        float factor = MathHelper.wrapDegrees(this.smooth - offset);
                        float ratio = (factor >= 0.0F ? 1.0F : -1.0F) * MathHelper.clamp(Math.abs(factor), 58.0F, 82.0F);
                        alpha = MathHelper.wrapDegrees(offset + ratio);
                        scale = MathHelper.clamp(scale, -54.0F, -38.0F);
                    } else {
                        alpha = this.smooth;
                        scale = MathHelper.clamp(scale, -42.0F, -24.0F);
                    }

                    this.value = alpha;
                } else if (this.livingEntity != null) {
                    Vec3d otherVec = this.livingEntity.getBoundingBox().getCenter();
                    this.vec = otherVec;
                    double dist = this.calculateVec(otherVec);
                    if (flag && dist <= 2.5) {
                        scale = active ? Math.max(scale, -54.0F) : -75.0F;
                    } else if (dist > 0.8) {
                        alpha = this.calculateLiving(this.livingEntity, this.value);
                        this.value = alpha;
                    }
                }

                if (delta < 7.5) {
                    float coord = (float)MathHelper.clamp((7.5 - delta) / 5.5, 0.0, 1.0);
                    scale = Math.max(scale, MathHelper.lerp(coord, scale, -16.0F));
                }

                this.update(alpha, scale, true);
                if (!this.focused && uiStates().isEmpty()) {
                    double weight = this.livingEntity != null ? this.livingEntity.getY() : this.amount;
                    double x = mc.player.getY() - weight;
                    double y = mc.player.getY() - this.amount;
                    int index = this.visible ? this.count : mc.player.age - this.total;
                    double z = mc.player.getVelocity().y;
                    if (this.visible && this.count >= 2 && z <= 0.08 && !flag && x < Math.min(this.score(), 7.0) && delta >= 6.0 && this.countCurrent == 0) {
                        this.visible = false;
                        this.hovered = false;
                        this.applyStage(Stage.BOOST);
                        this.prune();
                    } else {
                        int size = this.isVisible() ? 6 : 5;
                        double otherValue = this.score();
                        boolean ready = this.hasTarget() || delta < 2.2 || index >= 4 && this.count >= 5 && Math.abs(z) < 0.035 && delta < 3.8;
                        boolean found = this.countCurrent >= 8 && (x >= 5.0 || y >= 8.0);
                        boolean matched = (active || valid) && index >= 5 && x >= Math.min(otherValue, 7.0);
                        boolean allowed = index >= 13 && x >= Math.max(7.0, otherValue * 0.8);
                        boolean done = (index >= size || x >= otherValue + 10.0) && (x >= otherValue || this.livingEntity == null && y >= otherValue);
                        boolean ok = index >= 12 && !flag && (z <= 0.05 || z <= 0.12 && Math.max(x, y) >= 7.0);
                        if (ready || found || matched || allowed || done || ok || this.count >= 65) {
                            if (this.livingEntity == null) {
                                this.livingEntity = this.calculateLivingEntity();
                            }

                            if (this.livingEntity == null) {
                                this.handleText("Таргет не найден");
                                this.process(true);
                                return;
                            }

                            this.interval = 0;
                            this.visible = false;
                            this.applyStage(Stage.DIVE);
                            this.rebuild();
                        }
                    }
                }
            }
        } else {
            if (this.isVisible() && ++this.interval < 2 && this.supports()) {
                this.tick(3);
            } else {
                this.process(true);
            }
        }
    }

    private void handleText(String text) {
        alertText("AutoMaceTarget: " + text);
    }

    private void track() {
        if (this.mansitOtPikirovaniya.get() && this.isReady()) {
            PositionEntry otherPositionEntry = this.interpolatePositionEntry(this.positionEntry != null);
            if (otherPositionEntry == null) {
                if (this.positionEntry != null && this.countFactor > 0 && this.canHandleLiving(this.positionEntry.entity) && this.positionEntry.entity.getY() > mc.player.getY() + 2.0) {
                    this.countFactor--;
                } else {
                    this.prepare();
                }
            } else {
                if (otherPositionEntry.entity.getId() != this.countScale) {
                    this.countScale = otherPositionEntry.entity.getId();
                    this.enabledTarget = false;
                    this.countOffset = this.estimatePositionEntry(otherPositionEntry);
                } else if (!this.enabledTarget && (!otherPositionEntry.entity.isGliding() || otherPositionEntry.impactTicks <= 5) && otherPositionEntry.predictedHorizMiss <= 2.8) {
                    int index = -this.countOffset;
                    if (this.calculatePositionEntry(otherPositionEntry, this.calculatePositionEntry(otherPositionEntry) + index * 105.0F, index) > -1000000.0) {
                        this.countOffset = index;
                        this.enabledTarget = true;
                    }
                }

                this.positionEntry = otherPositionEntry;
                this.countFactor = 5;
                this.smooth = this.measurePositionEntry(otherPositionEntry);
            }
        } else {
            this.prepare();
        }
    }

    private void adjust() {
        if (this.pending && this.isReady() && uiStates().isEmpty()) {
            if (mc.player.age > this.countTarget && mc.player.age != this.retries) {
                if (true) {
                    if (mc.player.isUsingItem()) {
                        this.advance();
                    } else {
                        if (this.seed >= 9 && this.seed < 36 && this.countResult >= 0 && this.countResult <= 8) {
                            int index = this.countResult;
                            int size = this.seed;
                            this.handleText("amt_fw_restore", index, size, null);
                        }

                        if (this.countSource < 0 || this.countSource > 8 || mc.player.getInventory().getSelectedSlot() == this.countSource || this.isReady(this.countSource)) {
                            this.pending = false;
                            this.countSource = -1;
                            this.countResult = -1;
                            this.seed = -1;
                        }
                    }
                }
            }
        }
    }

    private void trigger() {
        if (this.isSynced() && !this.enabledLast && uiStates().isEmpty()) {
            int index = bestChestplateSlotEncoded();
            if (index != -1) {
                if (this.isCountValid(index, "amt_chestplate", () -> {
                    if (mc.player != null) {
                        this.countOuter = mc.player.age;
                    }
                })) {
                    this.enabledLast = true;
                }
            } else {
                int size = this.select();
                if (size != -1 && this.isCountValid(size)) {
                    this.enabledLast = true;
                }
            }
        }
    }

    private Vector2f resolveVector2f() {
        Object serviceRegistry = serviceRegistryPort();
        if (serviceRegistry != null) {
            if (vectorSolver().computeRotationMode() != null && !false) {
                return new Vector2f(vectorSolver().getVec());
            }

            if (vectorSolver().computeRotationMode() != null && !false) {
                return new Vector2f(targetRotationVec());
            }
        }

        return new Vector2f(mc.player.getYaw(), mc.player.getPitch());
    }

    private boolean isEntityValid(LivingEntity entity, double delta) {
        if (entity != null && mc.player != null && mc.world != null) {
            Vec3d otherVec = mc.player.getEyePos();
            Vec3d nextVec = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
            Vec3d prevVec = otherVec.add(nextVec.multiply(delta));
            Box box = entity.getBoundingBox().expand(pickRadius(entity));
            Vec3d curVec;
            if (box.contains(otherVec)) {
                curVec = otherVec;
            } else {
                Optional<Vec3d> tmpVec = box.raycast(otherVec, prevVec);
                if (tmpVec.isEmpty()) {
                    return false;
                }

                curVec = (Vec3d)tmpVec.get();
                if (otherVec.squaredDistanceTo(curVec) > delta * delta) {
                    return false;
                }
            }

            BlockHitResult hit = mc.world.raycast(new RaycastContext(otherVec, curVec, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            return hit.getType() == HitResult.Type.MISS || otherVec.squaredDistanceTo(hit.getPos()) >= otherVec.squaredDistanceTo(curVec) - 1.0E-4;
        } else {
            return false;
        }
    }

    private boolean isEligible() {
        return this.sample() != -1 || this.sum() != -1;
    }

    private enum Stage {
        IDLE,
        EQUIP_ELYTRA,
        TAKEOFF,
        BOOST,
        CLIMB,
        DIVE,
        STRIKE,
        GLIDE_SAVE,
        RELAUNCH,
        FINISH;
    }

    private record TimingEntry(Vector2f aim, int impactTicks, Vec3d impact) {
    }

    private record BlockTarget(Vec3d pos, int ticks) {
    }

    private record PositionEntry(
        PlayerEntity entity, Vec3d enemyVel, Vec3d predictedImpactPos, double enemyAbove, double horizDist, double dist3D, double predictedHorizMiss, int impactTicks
    ) {
    }

    private static final class TargetCandidate {
        private int countLimit;
        private Vec3d nextVec3 = Vec3d.ZERO;
        private Vec3d prevVec3 = Vec3d.ZERO;
        private Vec3d activeVec3 = Vec3d.ZERO;
        private int countDelta = 3;
    }

    private record Placement(PlayerEntity player, int tick, boolean windBurst, PlayerPositionLookS2CPacket position, Vec3d beforePosition) {
    }

    private static final class RotationModeImplHelper extends RotationModePort {
        private final Vector2f currentVector2f = new Vector2f();
        private boolean enabledSource = true;

        private RotationModeImplHelper() {
            super(Vec3d.ZERO);
            this.setMuted(false);
            this.setEnabledCurrent(true);
        }

        @Override
        public Vector2f resolveVector2f(Vector2f otherVec, Vector2f nextVec) {
            float delta = MathHelper.wrapDegrees(nextVec.x - otherVec.x);
            float alpha = nextVec.y - otherVec.y;
            float scale = this.enabledSource ? 180.0F : 120.0F;
            float offset = this.enabledSource ? 180.0F : 90.0F;
            float factor = otherVec.x + gcdQuantize(MathHelper.clamp(delta, -scale, scale));
            float ratio = MathHelper.clamp(otherVec.y + gcdQuantize(MathHelper.clamp(alpha, -offset, offset)), -90.0F, 90.0F);
            return new Vector2f(factor, ratio);
        }

        @Override
        public Vector2f resolveVector2f() {
            return new Vector2f(this.currentVector2f);
        }

        private void refresh(boolean flag, boolean active) {
            this.setMuted(flag);
            this.setEnabledCurrent(!flag);
            this.enabledSource = active;
        }

        private void interpolate(float delta, float alpha) {
            this.currentVector2f.set(MathHelper.wrapDegrees(delta), MathHelper.clamp(alpha, -90.0F, 90.0F));
            this.vec3 = Vec3d.ZERO;
            this.enabledLast = false;
        }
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
    private Object guiMovePort() { return null; }
    private Object noSlowPort() { return null; }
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
    private boolean noSlowShouldApply() { return true; }
    private boolean guiMoveReady() { return false; }
    private boolean guiMoveModeIs(String mode) { return false; }
    private static final class AnchorScannerStatePort {
        private int count = 0;
        void update() { this.count = 0; }
        boolean isCountValid(int index) { return true; }
    }
    private java.util.List<ItemStack> mainInv() { return mc.player != null ? new java.util.ArrayList<>(mc.player.getInventory().getMainStacks()) : java.util.List.of(); }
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
    private boolean isHotbarSlotEncoded(int index) { return index >= 36 && index <= 44; }
    private int decodeSlot(int index) { return index >= 36 ? index - 36 : index; }
    private static int lastSelectedSlotCache = -1;
    private void noteSelectedSlot(int index) { if (index >= 0 && index <= 8) lastSelectedSlotCache = index; }
    private void swapSlots(int index, int size) {
        if (mc.player == null || mc.interactionManager == null || !mc.player.isAlive()) return;
        if (mc.player.playerScreenHandler != mc.player.currentScreenHandler) return;
        if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return;
        if (!(index == 40 || index >= 0 && index <= 8)) return;
        if (size < 0 || size >= mc.player.currentScreenHandler.slots.size()) return;
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, size, index, net.minecraft.screen.slot.SlotActionType.SWAP, mc.player);
    }
    private void sendSelectedSlotPort() {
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

    private static final class TrackerSlotEntryPort { }
    private static final class TrackerCacheEntryPort {
        boolean isReady() { return false; }
        boolean isValid() { return false; }
    }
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
    public AutoMaceTarget() {
        addSettings(mode, otkidyvatPerl, mansitOtPikirovaniya, buttonAtaki, radiusPoiska, angleVzleta, heightPikirovaniya, distanceNagrudnika, distanceUdara, predictBystryh, breakShield, otobrazhatTarget);
    }
    @Override
    public void onEnable() {
        super.onEnable();
        this.configure();
    }
    // ---- events ----
    @EventInit
    public void onClientTickPort(EventUpdate event) {
        this.uiWidget.onPlayerTickEventPort();
        if (mc.player != null && mc.world != null && this.buttonAtaki.isPressed()) this.enqueue();
        this.broadcast();
    }
    @EventInit(4)
    public void onMovementInputPort(EventInput event) { MovementInputPort p = movementFromEvent(event); this.onMovementInputEvent(p); applyMovementToEvent(event, p); }
    @EventInit(4)
    public void onSetSprintingPort(EventInput event) { if (!this.uiWidget.getStateList().isEmpty()) event.setSprint(false); }
    @EventInit(-90)
    public void onAttackPort(AttackEvent event) { this.onAttackEntityEvent(event); }
    @EventInit
    public void onPacketPort(EventPacket event) { if (event.isReceive()) this.onPacketReceiveEvent(event); }
    @EventInit
    public void onRenderPort(EventRender3D event) { this.onRender3DEventFromRender(event); }
    private void renderBoxCall(Object pose, Object consumer, Vec3d cam, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, int argb, boolean filled) {
        try {
            Box b = new Box(minX, minY, minZ, maxX, maxY, maxZ);
            ZWorldRender.queue(b, argb);
        } catch (Throwable ignored) { }
    }
    // predicted candidate cache (PredictionTicksMustTracker port)
    private PredictedCandidate predictedCandidate(LivingEntity entity, int ticks) { return null; }
    private void trackTarget(PlayerEntity player, int tick) { this.handleLiving(player, tick); }

    // ---- UiWidget wholesale port ----
    private final class UiWidget {

    private final CopyOnWriteArrayList<UiWidget.State> states = new CopyOnWriteArrayList<>();
    private UiWidget.State state;
    private static final CopyOnWriteArrayList<UiWidget.Entry> ENTRY_LIST = new CopyOnWriteArrayList<>();
    
    

    public boolean isTextValid(String text, boolean flag, int count, Runnable task, Runnable... tasks) {
        if (this.isValid() && tasks.length != 0) {
            for (UiWidget.State otherState : this.states) {
                if (otherState.readText().equals(text)) {
                    return false;
                }
            }

            UiWidget.State nextState = new UiWidget.State(text, tasks, task, UiWidget.LegitMode.FUNTIME);
            nextState.assignEnabled(flag);
            nextState.assignCount(Math.max(0, count));
            nextState.getAnchorScannerStatePortValue().update();
            this.states.add(nextState);
            return true;
        } else {
            return false;
        }
    }

    
    

    public void handleCount(int count, int index) {
        boolean flag = false;
        int size = count;
        if (size < 9) {
            size += 36;
        } else if (size == 40) {
            size = 45;
        }

        for (UiWidget.Entry entry : getENTRY_LIST()) {
            if (entry.readCount() == size && entry.getTotal() == index) {
                flag = true;
                break;
            }
        }

        if (!flag) {
            UiWidget.Entry otherEntry = new UiWidget.Entry(size, index);
            otherEntry.getAnchorScannerStatePort().update();
            getENTRY_LIST().add(otherEntry);
        }

        mc.interactionManager.clickSlot(0, index, count, SlotActionType.SWAP, mc.player);
    }

    public void processText(String text, int count, Runnable task, Runnable... tasks) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        UiWidget.State nextState = new UiWidget.State(text, tasks, task, UiWidget.LegitMode.LEGIT);
        nextState.assignCount(count);
        this.states.add(nextState);
    }

    private boolean isValid() {
        return !BotContext.background()
            && this.isReady()
            && mc.world != null
            && mc.interactionManager != null
            && mc.getNetworkHandler() != null
            && !mc.player.isSpectator()
            && mc.currentScreen == null
            && mc.player.currentScreenHandler == mc.player.playerScreenHandler
            && mc.player.playerScreenHandler.getCursorStack().isEmpty();
    }

    
    public CopyOnWriteArrayList<UiWidget.State> getStateList() {
        return this.states;
    }

    public void updateText(String text, Runnable task, Runnable otherTask) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        this.states.add(new UiWidget.State(text, task, otherTask, UiWidget.LegitMode.LEGIT));
    }

    public UiWidget() {
        
    }

    private boolean isReady() {
        return mc.player != null && mc.world != null && mc.player.isAlive();
    }

    public int select() {
        return mc.player.getInventory().getSelectedSlot() + 1 > 8 ? mc.player.getInventory().getSelectedSlot() - 1 : mc.player.getInventory().getSelectedSlot() + 1;
    }

    public void update(int count, int index) {
        mc.interactionManager.clickSlot(0, index, count, SlotActionType.SWAP, mc.player);
    }

    private void updateState(UiWidget.State otherState) {
        this.states.remove(otherState);
        this.handleState(otherState);
        if (otherState.getTask() != null) {
            otherState.getTask().run();
        }
    }

    private void processState(UiWidget.State otherState) {
        if (otherState.getTasks().length > 1) {
            if (otherState.getAnchorScannerStatePortValue().isCountValid(otherState.readCount())) {
                otherState.getTasks()[otherState.getTotal()].run();
                otherState.setTotal(otherState.getTotal() + 1);
                otherState.getAnchorScannerStatePortValue().update();
            }
        } else {
            otherState.getTasks()[otherState.getTotal()].run();
            this.states.remove(otherState);
        }

        if (otherState.getTotal() >= otherState.getTasks().length) {
            this.states.remove(otherState);
        }
    }

    
    public UiWidget.State readState() {
        return this.state;
    }

    public void syncText(String text, int count, Runnable... tasks) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        UiWidget.State nextState = new UiWidget.State(text, tasks, null, UiWidget.LegitMode.MATRIX);
        nextState.assignCount(count);
        this.states.add(nextState);
    }

    public void onMovementInputEvent(MovementInputPort movementInputEvent) {
        boolean flag = true;
        boolean active = true;

        for (UiWidget.State otherState : this.states) {
            if (otherState.getLegitMode() == UiWidget.LegitMode.FUNTIME) {
                if (otherState.readEnabled() && !BotContext.background() && this.isStateValid(otherState) && this.isValid() && visualAdapterReady(otherState)) {
                    this.state = otherState;
                    mc.player.setSprinting(false);
                    movementInputEvent.assignEnabled(true);
                    flag = false;
                    active = false;
                    break;
                }
            } else {
                if (otherState.getLegitMode().equals(UiWidget.LegitMode.LEGIT)) {
                    flag = false;
                    active = false;
                    break;
                }

                if (otherState.getLegitMode().equals(UiWidget.LegitMode.MATRIX)) {
                    active = false;
                }
            }
        }

        if (!flag) {
            movementInputEvent.setRunning(false);
            movementInputEvent.setVisible(false);
            movementInputEvent.setDirty(false);
            movementInputEvent.setLocked(false);
            movementInputEvent.setPending(false);
            movementInputEvent.setInitialized(false);
            movementInputEvent.assignValue(axisImpulse(movementInputEvent.isRunning(), movementInputEvent.isVisible()));
            movementInputEvent.setAmount(axisImpulse(movementInputEvent.isDirty(), movementInputEvent.isLocked()));
        }

        if (!active) {
            movementInputEvent.setPaused(false);
        }
    }

    public void send() {
        if (mc.currentScreen == null) {
            mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket(0));
        }
    }

    public void renderText(String text, Runnable task) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        this.states.add(new UiWidget.State(text, task, null, UiWidget.LegitMode.MATRIX));
    }

    public void updateText(String text, Runnable task) {
        this.updateText(text, task, null);
    }

    public void update() {
        if (mc.getNetworkHandler() != null) mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket(net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND, new BlockPos(0, 0, 0), Direction.DOWN));
    }

    private boolean isStateValid(UiWidget.State otherState) {
        return otherState.getObj() == mc.player && otherState.getObjValue() == mc.world && otherState.getObjState() == mc.getNetworkHandler();
    }

    public void refresh() {
        for (UiWidget.State otherState : this.states) {
            if (otherState.getLegitMode() == UiWidget.LegitMode.FUNTIME) {
                this.updateState(otherState);
            } else {
                this.states.remove(otherState);
            }
        }

        if (this.state != null) {
            this.handleState(this.state);
        }
    }

    private void syncState(UiWidget.State otherState) {
        if (otherState.getLegitMode() == UiWidget.LegitMode.FUNTIME && !otherState.readEnabled() || !networkHandlerMoving()) {
            if (otherState.getTasks().length > 1) {
                if (otherState.getStartMode() == UiWidget.StartMode.START && otherState.getAnchorScannerStatePortValue().isCountValid(otherState.readCount())) {
                    otherState.getTasks()[otherState.getTotal()].run();
                    otherState.getAnchorScannerStatePortValue().update();
                    otherState.getAnchorScannerStatePort().update();
                    otherState.setTotal(otherState.getTotal() + 1);
                    if (otherState.getTotal() >= otherState.getTasks().length) {
                        otherState.setStartMode(UiWidget.StartMode.END);
                    }
                }
            } else if (otherState.getStartMode() == UiWidget.StartMode.START) {
                otherState.getTasks()[otherState.getTotal()].run();
                otherState.setStartMode(UiWidget.StartMode.END);
                otherState.getAnchorScannerStatePort().update();
            }

            int count = otherState.getLegitMode() == UiWidget.LegitMode.FUNTIME
                ? (otherState.readEnabled() ? 2 : 0)
                : 0;
            if (otherState.getStartMode() == UiWidget.StartMode.END && otherState.getAnchorScannerStatePort().isCountValid(count)) {
                if (otherState.getLegitMode() == UiWidget.LegitMode.FUNTIME) {
                    this.updateState(otherState);
                    return;
                }

                if (otherState.getTask() != null) {
                    otherState.getTask().run();
                }

                this.states.remove(otherState);
            }
        }
    }

    public void dispatchText(String text, int count, Runnable... tasks) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        UiWidget.State nextState = new UiWidget.State(text, tasks, null, UiWidget.LegitMode.LEGIT);
        nextState.assignCount(count);
        this.states.add(nextState);
    }

    public void onPlayerTickEventPort() {
        if (this.state != null && !this.states.contains(this.state)) {
            this.handleState(this.state);
        }

        if (!this.isReady()) {
            if (BotContext.background()) {
                this.states.removeIf(otherState -> otherState.getLegitMode() != UiWidget.LegitMode.FUNTIME);
            } else {
                this.refresh();
            }
        } else {
            for (UiWidget.State nextState : this.states) {
                if (nextState.getLegitMode() == UiWidget.LegitMode.FUNTIME) {
                    if (!BotContext.background()) {
                        if (!this.isStateValid(nextState)) {
                            this.updateState(nextState);
                        } else if (this.isValid() && visualAdapterReady(nextState)) {
                            this.state = nextState;

                            try {
                                this.syncState(nextState);
                            } catch (RuntimeException | Error ex) {
                                if (this.states.contains(nextState)) {
                                    try {
                                        this.updateState(nextState);
                                    } catch (RuntimeException | Error err) {
                                        ex.addSuppressed(err);
                                    }
                                }

                                throw ex;
                            }
                        }
                    }
                } else if (nextState.getLegitMode().equals(UiWidget.LegitMode.LEGIT)) {
                    this.syncState(nextState);
                } else if (nextState.getLegitMode().equals(UiWidget.LegitMode.MATRIX)) {
                    this.renderState(nextState);
                } else if (nextState.getLegitMode().equals(UiWidget.LegitMode.RAGE)) {
                    this.processState(nextState);
                }
            }
        }
    }

    private void renderState(UiWidget.State otherState) {
        if (!networkHandlerSprinting()) {
            if (otherState.getTasks().length > 1) {
                if (otherState.getAnchorScannerStatePortValue().isCountValid(otherState.readCount())) {
                    otherState.getTasks()[otherState.getTotal()].run();
                    otherState.setTotal(otherState.getTotal() + 1);
                    otherState.getAnchorScannerStatePortValue().update();
                }
            } else {
                otherState.getTasks()[otherState.getTotal()].run();
                this.states.remove(otherState);
            }

            if (otherState.getTotal() >= otherState.getTasks().length) {
                this.states.remove(otherState);
            }
        }
    }

    
    public static CopyOnWriteArrayList<UiWidget.Entry> getENTRY_LIST() {
        return ENTRY_LIST;
    }

    
    

    private void handleState(UiWidget.State otherState) {
        visualAdapterUpdate(otherState);
        if (this.state == otherState) {
            this.state = null;
        }
    }

    public void handleText(String text, int count, Runnable... tasks) {
        for (UiWidget.State otherState : this.states) {
            if (otherState.readText().equals(text)) {
                return;
            }
        }

        UiWidget.State nextState = new UiWidget.State(text, tasks, null, UiWidget.LegitMode.RAGE);
        nextState.assignCount(count);
        this.states.add(nextState);
    }

    public enum LegitMode {
        LEGIT,
        MATRIX,
        RAGE,
        FUNTIME;
    }

    public enum StartMode {
        START,
        END;
    }

    public static class State {
        private final String text;
        private final Runnable[] tasks;
        private final Runnable task;
        private final UiWidget.LegitMode legitMode;
        private UiWidget.StartMode startMode = UiWidget.StartMode.START;
        private int count;
        private int total = 0;
        private boolean enabled = true;
        private final Object obj = mc.player;
        private final Object object = mc.world;
        private final Object currentObject = mc.getNetworkHandler();
        private final AnchorScannerStatePort anchorScannerState = new AnchorScannerStatePort();
        private final AnchorScannerStatePort anchorScannerStateValue = new AnchorScannerStatePort();

        
        public int readCount() {
            return this.count;
        }

        
        public Runnable[] getTasks() {
            return this.tasks;
        }

        
        public AnchorScannerStatePort getAnchorScannerStatePort() {
            return this.anchorScannerState;
        }

        
        public void assignCount(int index) {
            this.count = index;
        }

        
        public UiWidget.LegitMode getLegitMode() {
            return this.legitMode;
        }

        
        public void setStartMode(UiWidget.StartMode otherStartMode) {
            this.startMode = otherStartMode;
        }

        
        public Runnable getTask() {
            return this.task;
        }

        
        public boolean readEnabled() {
            return this.enabled;
        }

        public State(String otherText, Runnable otherTask, Runnable nextTask, UiWidget.LegitMode otherLegitMode) {
            this.text = otherText;
            this.tasks = new Runnable[]{otherTask};
            this.task = nextTask;
            this.legitMode = otherLegitMode;
        }

        
        public Object getObjValue() {
            return this.object;
        }

        
        public AnchorScannerStatePort getAnchorScannerStatePortValue() {
            return this.anchorScannerStateValue;
        }

        
        public Object getObj() {
            return this.obj;
        }

        
        public String readText() {
            return this.text;
        }

        public State(String otherText, Runnable[] otherTasks, Runnable otherTask, UiWidget.LegitMode otherLegitMode) {
            this.text = otherText;
            this.tasks = otherTasks;
            this.task = otherTask;
            this.legitMode = otherLegitMode;
        }

        
        public int getTotal() {
            return this.total;
        }

        
        public UiWidget.StartMode getStartMode() {
            return this.startMode;
        }

        
        public Object getObjState() {
            return this.currentObject;
        }

        
        public void assignEnabled(boolean flag) {
            this.enabled = flag;
        }

        
        public void setTotal(int index) {
            this.total = index;
        }
    }

    public static class Entry {
        private final int count;
        private final int total;
        private final AnchorScannerStatePort anchorScannerState = new AnchorScannerStatePort();

        
        public int readCount() {
            return this.count;
        }

        
        public int getTotal() {
            return this.total;
        }

        
        public Entry(int index, int size) {
            this.count = index;
            this.total = size;
        }

        
        public AnchorScannerStatePort getAnchorScannerStatePort() {
            return this.anchorScannerState;
        }
    }

    }


    private java.util.List<UiWidget.State> uiStates() { return this.uiWidget.getStateList(); }
    private void uiSwap(int a, int b) { this.uiWidget.handleCount(a, b); }
    private void uiSend() { this.uiWidget.send(); }
    private void uiRefresh() { this.uiWidget.refresh(); }
    private int uiSelectSlot() { return this.uiWidget.select(); }
    private void uiQueue(String text, Runnable task) { this.uiWidget.updateText(text, task); }
    private void uiQueue(String text, Runnable task, Runnable other) { this.uiWidget.updateText(text, task, other); }



    private static final class AutoMaceTargetEntry {
        static boolean isReady(boolean flag, double value, double delta) { return flag && value >= 6.0 && delta <= Math.min(20.0, 6.0 + value); }
        private static double estimate(double value) {
            double delta = value % 360.0;
            if (delta >= 180.0) delta -= 360.0;
            if (delta < -180.0) delta += 360.0;
            return delta;
        }
        static boolean isVisible(double value, double delta, double alpha, double scale, float offset) {
            double factor = Math.hypot(value, delta);
            if (!(factor < 1.0) && !(factor > 18.0)) {
                double ratio = Math.hypot(alpha, scale);
                double dist = Math.toRadians(offset);
                double coord = ratio >= 0.18 ? alpha / ratio : -Math.sin(dist);
                double amount = ratio >= 0.18 ? scale / ratio : Math.cos(dist);
                return (value * coord + delta * amount) / factor <= -0.25;
            } else { return false; }
        }
        static float measure(boolean flag, boolean active) { return flag ? (active ? 2.85F : 0.65F) : 0.15F; }
        static float calculate(float value, double delta, double alpha, double scale, double offset, int count) {
            double factor = Math.hypot(delta, alpha) >= 0.18 ? Math.toDegrees(Math.atan2(alpha, delta)) - 90.0 : value;
            double ratio = Math.toDegrees(Math.atan2(offset, scale)) - 90.0;
            double dist = estimate(ratio - factor);
            int index = Math.abs(dist) > 172.0 ? (count < 0 ? -1 : 1) : (dist < 0.0 ? -1 : 1);
            return (float) estimate(factor + index * Math.min(Math.abs(dist), 42.0));
        }
        static boolean canRun(double value, double delta, double alpha, double scale, double offset, double factor, double ratio, float dist) {
            if (!(delta < -14.0) && !(delta > 9.0) && isVisible(value, alpha, scale, offset, dist)) {
                if (Math.hypot(factor, ratio) < 0.14) return false;
                double coord = -(value * (factor - scale) + alpha * (ratio - offset)) / Math.hypot(value, alpha);
                return coord >= 0.075;
            } else { return false; }
        }
        static boolean isValid(double value, double delta, double alpha) { return !Double.isFinite(delta) || alpha > 35.0 && value + 3.0 < delta; }
        private AutoMaceTargetEntry() { }
    }
    private static final class AutoMaceTargetState {
        @FunctionalInterface private interface Callback { Vec3d resolveVec(Box box, Vec3d vec); }
        private record TimingEntry(int tick, Box box, boolean grounded) { }
        static java.util.List<TimingEntry> computeTimingEntryList(Box box, Vec3d vec, boolean grounded0, double gravity, int ticks, Callback cb, java.util.function.Predicate<Box> collides) {
            java.util.ArrayList<TimingEntry> list = new java.util.ArrayList<>();
            boolean flag = grounded0;
            list.add(new TimingEntry(0, box, flag));
            for (int i = 1; i <= Math.clamp(ticks, 0, 12); i++) {
                boolean active = collides.test(box);
                Vec3d otherVec = vec;
                if (flag && otherVec.y <= 0.0) otherVec = new Vec3d(otherVec.x, -0.08, otherVec.z);
                if (active) otherVec = otherVec.multiply(0.25, 0.05, 0.25);
                Vec3d nextVec = cb.resolveVec(box, otherVec);
                flag = otherVec.y < 0.0 && Math.abs(nextVec.y - otherVec.y) > 1.0E-7;
                box = box.offset(nextVec);
                list.add(new TimingEntry(i, box, flag));
                double dx = Math.abs(nextVec.x - otherVec.x) > 1.0E-7 ? 0.0 : otherVec.x;
                double dz = Math.abs(nextVec.z - otherVec.z) > 1.0E-7 ? 0.0 : otherVec.z;
                double dy = Math.abs(nextVec.y - otherVec.y) > 1.0E-7 ? 0.0 : otherVec.y;
                vec = new Vec3d(dx * (flag ? 1.0 : 0.98), flag ? 0.0 : (dy - gravity) * 0.98, dz * (flag ? 1.0 : 0.98));
            }
            return list;
        }
        private AutoMaceTargetState() { }
    }


    private record PredictedCandidate(Vec3d vec) { }
}
