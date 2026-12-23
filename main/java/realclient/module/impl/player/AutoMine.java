package realclient.module.impl.player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.registry.tag.ItemTags;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.player.EventInput;
import realclient.mixin.MinecraftClientAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.utils.chat.ClientChat;
import realclient.utils.rotation.RotationAngle;
import realclient.utils.rotation.Vec2;
import realclient.utils.rotation.impl.Rotation;
import realclient.utils.rotation.impl.URotations;
import realclient.utils.world.ZRaycast;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket.Action;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.util.math.Direction.Axis;
import net.minecraft.util.math.Direction.AxisDirection;

@IModule(
        name = "AutoMine",
        description = "Локально ищет и добывает выбранные руды вокруг игрока",
        category = Category.PVE,
        bind = -1
)
@Environment(EnvType.CLIENT)
public final class AutoMine extends Module {
    private static final int VALUE_40 = 40;
    private static final Set<Item> ITEMS = Set.of(
        Items.REDSTONE,
        Items.QUARTZ,
        Items.DIAMOND,
        Items.ENDER_PEARL,
        Items.END_STONE,
        Items.LAPIS_LAZULI,
        Items.IRON_INGOT,
        Items.GOLD_INGOT,
        Items.GOLD_NUGGET,
        Items.OBSIDIAN,
        Items.NETHER_BRICK,
        Items.NETHER_BRICKS,
        Items.COAL
    );
    private static final int VALUE_30 = 30;
    private static final int VALUE_150 = 150;
    private static final double VALUE_0_3 = 0.3;
    private static final double VALUE_0_2 = 0.2;
    private static final int VALUE_48 = 48;
    private static final double VALUE_6_0 = 6.0;
    private static final double[][] VALUES = new double[][]{{0.5, 0.5}, {0.3, 0.3}, {0.7, 0.3}, {0.3, 0.7}, {0.7, 0.7}};
    private final BooleanSetting diamond = new BooleanSetting("Алмазы", true);
    private final BooleanSetting netherite = new BooleanSetting("Незерит", true);
    private final BooleanSetting gold = new BooleanSetting("Золото", false);
    private final BooleanSetting iron = new BooleanSetting("Железо", false);
    private final BooleanSetting redstone = new BooleanSetting("Редстоун", false);
    private final BooleanSetting emerald = new BooleanSetting("Изумруды", false);
    private final BooleanSetting lapis = new BooleanSetting("Лазурит", false);
    private final BooleanSetting coal = new BooleanSetting("Уголь", false);
    private final BooleanSetting copper = new BooleanSetting("Медь", false);
    private final MultiBooleanSetting ores = new MultiBooleanSetting("Руды",
            diamond, netherite, gold, iron, redstone, emerald, lapis, coal, copper);
    private final SliderSetting searchRadius = new SliderSetting("Радиус поиска", 24.0, 6.0, 96.0, 2.0);

    // Incremental ore scan state: a full box scan at the maximum radius is millions of
    // block lookups, so hasNearbyOre() advances a cursor by a fixed budget each tick
    // instead of scanning the whole volume in one frame.
    private static final int SCAN_BUDGET_PER_TICK = 30000;
    private static final long SCAN_FOUND_TTL_MS = 600L;
    private BlockPos scanCenter;
    private int scanRadius = -1;
    private int scanX;
    private int scanY;
    private int scanZ;
    private boolean scanActive;
    private boolean scanFound;
    private long scanFoundAt;
    private long scanFinishedAt;
    public static final int VALUE_600 = 600;
    private int ticks;
    private AutoMine.MineTarget point;
    private BlockPos immutable;
    private boolean flag;
    private int value4;
    private final List<AutoMine.VeinState> veinStates = new ArrayList<>();
    private int value5 = 2;
    private int selectedSlot = -1;
    private boolean flag2;
    private boolean flag3;
    private boolean flag4;
    private boolean attackHeld;
    private boolean rotating;
    private int value6;
    private float value7;
    private float value;
    private float value2;
    private float value3;
    private static final String[] GLASS = new String[]{
        "glass",
        "wool",
        "carpet",
        "concrete",
        "terracotta",
        "planks",
        "_log",
        "_wood",
        "stem",
        "hyphae",
        "sign",
        "banner",
        "lantern",
        "shroomlight",
        "torch",
        "_slab",
        "_stairs",
        "fence",
        "_wall",
        "_bars",
        "chain",
        "leaves",
        "ladder",
        "beacon",
        "barrier",
        "bed",
        "button",
        "pressure_plate",
        "door",
        "candle",
        "head",
        "skull",
        "rod"
    };
    private static final Map<Block, Boolean> IDENTITY_HASH_MAP = new IdentityHashMap<>();

    public AutoMine() {
        addSettings(new Setting[]{ores, searchRadius});
    }

    @Override
    public void onEnable() {
        this.veinStates.clear();
        this.value5 = 2;
        this.selectedSlot = -1;
        this.flag3 = false;
        this.value6 = 0;
        this.reset();
        this.flag2 = false;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.flag = false;
        this.releaseUse();
        this.releaseAttack();
        if (mc.player != null) {
            this.updateCurrentRotation();
        }

        this.flag2 = false;
        super.onDisable();
    }

    public boolean check() {
        return this.flag && this.enable;
    }

    @EventInit
    public void onClientTick(ClientTickEvent clientTickEvent) {
        if (mc.player == null || mc.world == null) {
            return;
        }

        this.ticks++;
        if (this.hasNearbyOre()) {
            this.updateBlockState();
            if (this.isValidHotbarIndex() || !this.check2()) {
                this.updateRotation(null);
            } else if (this.value4 > 0) {
                this.value4--;
                this.updateRotation(null);
            } else {
                Vec3d eyePos = mc.player.getEyePos();
                double blockInteractionRange = mc.player.getBlockInteractionRange();
                RotationAngle rotation = this.currentRotation();
                if (this.point != null) {
                    this.point = this.point(this.point, eyePos, blockInteractionRange, rotation);
                }

                if (this.point == null) {
                    this.point = this.getType(eyePos, blockInteractionRange, rotation);
                }

                if (this.point == null) {
                    this.point = this.minX(eyePos, blockInteractionRange, rotation);
                }

                this.updateRotation(this.point == null ? null : this.lookAt(this.point, eyePos, blockInteractionRange, rotation));
            }
        } else {
                this.reset();
            this.updateCurrentRotation();
        }

        this.updateAttack();
    }

    /** Решает, удерживать ли ЛКМ на следующем тике (аналог PreTick-хука zenith). */
    private void updateAttack() {
        this.flag = false;
        this.immutable = null;
        if (mc.player != null && !this.flag3 && this.value4 <= 0 && mc.currentScreen == null) {
            ItemStack mainHandStack = mc.player.getMainHandStack();
            if (mainHandStack.isIn(ItemTags.PICKAXES) && getMaxDamage(mainHandStack) >= 30
                    && ((MinecraftClientAccessor) mc).getAttackCooldown() <= 0) {
                this.flag = true;
                BlockHitResult hit = computeHitResult(mc.player.getEyePos(), mc.player.getBlockInteractionRange(), this.currentRotation());
                if (hit != null && hit.getType() == Type.BLOCK) {
                    this.immutable = hit.getBlockPos().toImmutable();
                }
            }
        }

        if (this.flag) {
            mc.options.attackKey.setPressed(true);
            this.attackHeld = true;
        } else {
            this.releaseAttack();
        }
    }

    private void releaseAttack() {
        if (this.attackHeld) {
            mc.options.attackKey.setPressed(false);
            this.attackHeld = false;
        }
    }

    @EventInit
    public void onInput(EventInput inputEvent) {
        if (mc.player != null) {
            inputEvent.setForward(1.0F);
        }
    }

    private RotationAngle currentRotation() {
        return new RotationAngle(mc.player.getYaw(), mc.player.getPitch());
    }

    private void updateRotation(RotationAngle rotationAngle) {
        RotationAngle target = rotationAngle != null ? rotationAngle : this.currentRotation();
        RotationAngle next = this.getRotation(target);
        URotations.updateExact(new Rotation(next.getYaw(), next.getPitch()), 2, 1);
        this.rotating = true;
    }

    private RotationAngle getRotation(RotationAngle rotationAngle) {
        RotationAngle rotation = this.currentRotation();
        Vec2 deltaTo = rotation.deltaTo(rotationAngle);
        ThreadLocalRandom current = ThreadLocalRandom.current();
        float hypot = (float)Math.hypot(deltaTo.getX(), deltaTo.getY());
        float value9 = 0.0F;
        float value10 = 0.0F;
        if (hypot > 0.2F) {
            float min = Math.min(hypot * (0.5F + current.nextFloat() * 0.18F), 45.0F);
            value9 = deltaTo.getX() / hypot * min;
            value10 = deltaTo.getY() / hypot * min * 0.92F;
        }

        float max = 7.0F + hypot * 0.2F;
        this.value7 = this.value7 + MathHelper.clamp(value9 - this.value7, -max, max);
        this.value = this.value + MathHelper.clamp(value10 - this.value, -max, max);
        if (hypot <= 0.2F && Math.abs(this.value7) + Math.abs(this.value) < 0.3F) {
            this.value7 = this.value = 0.0F;
            return rotation;
        } else {
            float value11 = 0.05F + (Math.abs(this.value7) + Math.abs(this.value)) * 0.012F;
            float value12 = this.value7 + (float)current.nextGaussian() * value11 + this.value2;
            float value13 = this.value + (float)current.nextGaussian() * value11 * 0.7F + this.value3;
            float sensitivityGcd = RotationAngle.getSensitivityGcd();
            if (!(sensitivityGcd > 0.0F) || Float.isInfinite(sensitivityGcd)) {
                sensitivityGcd = 0.15F;
            }

            float value14 = Math.round(value12 / sensitivityGcd) * sensitivityGcd;
            float value15 = Math.round(value13 / sensitivityGcd) * sensitivityGcd;
            this.value2 = value12 - value14;
            this.value3 = value13 - value15;
            return new RotationAngle(rotation.getYaw() + value14, rotation.getPitch() + value15, true);
        }
    }

    private void updateCurrentRotation() {
        if (this.rotating) {
            URotations.beginReset(180.0F, 180.0F);
            this.rotating = false;
        }

        this.value7 = this.value = this.value2 = this.value3 = 0.0F;
    }

    private RotationAngle lookAt(AutoMine.MineTarget mineTarget, Vec3d start, double blockInteractionRange, RotationAngle rotation) {
        if (isValidHitResult(computeHitResult(start, blockInteractionRange, rotation), mineTarget.pos())) {
            return null;
        } else {
            RotationAngle lookAt = RotationAngle.lookAt(mineTarget.point(), start);
            return rotation.addDelta(rotation.deltaTo(lookAt));
        }
    }

    private AutoMine.MineTarget getType(Vec3d start, double blockInteractionRange, RotationAngle rotation) {
        BlockHitResult hitResult = computeHitResult(start, blockInteractionRange, rotation);
        if (hitResult != null && hitResult.getType() == Type.BLOCK) {
            BlockPos blockPos = hitResult.getBlockPos();
            return this.isValidPos(blockPos) && this.isOnGround(blockPos) ? new AutoMine.MineTarget(blockPos.toImmutable(), hitResult.getPos()) : null;
        } else {
            return null;
        }
    }

    private AutoMine.MineTarget point(AutoMine.MineTarget mineTarget, Vec3d start, double blockInteractionRange, RotationAngle rotation) {
        BlockPos pos = mineTarget.pos();
        if (this.isValidPos(pos) && isValidPos3(pos, start, blockInteractionRange)) {
            if (isValidHitResult(computeHitResult(start, blockInteractionRange, rotation), pos)) {
                return mineTarget;
            } else if (this.isValidPos2(pos, mineTarget.point(), start, blockInteractionRange)) {
                return mineTarget;
            } else {
                Vec3d vector = rotation.toVector();
                AutoMine.MineTarget mineTarget2 = null;
                double maxValue = Double.MAX_VALUE;

                for (Direction direction : Direction.values()) {
                    if (this.isOpaqueFullCube(pos, direction, start)) {
                        AutoMine.MineTarget mineTarget3 = this.computeMineTarget(pos, direction, getAxis(pos, direction, start, vector), start, blockInteractionRange, rotation);
                        if (mineTarget3 != null) {
                            double deltaTo = deltaTo(rotation, RotationAngle.lookAt(mineTarget3.point(), start));
                            if (deltaTo < maxValue) {
                                maxValue = deltaTo;
                                mineTarget2 = mineTarget3;
                            }
                        }
                    }
                }

                return mineTarget2;
            }
        } else {
            return null;
        }
    }

    private AutoMine.MineTarget minX(Vec3d pos, double blockInteractionRange, RotationAngle rotation) {
        int value9 = (int)Math.ceil(blockInteractionRange) + 1;
        BlockPos pos2 = BlockPos.ofFloored(pos);
        int max = pos2.getX() - value9;
        int min = pos2.getX() + value9;
        int max2 = Math.max(mc.world.getBottomY(), pos2.getY() - value9);
        int min2 = Math.min(mc.world.getTopYInclusive(), pos2.getY() + value9);
        int max3 = pos2.getZ() - value9;
        int min3 = pos2.getZ() + value9;
        if (max <= min && max2 <= min2 && max3 <= min3) {
            Vec3d vector = rotation.toVector();
            java.util.ArrayList<AutoMine.MinePoint> list = new ArrayList();
            Mutable mutable = new Mutable();

            for (int i = max; i <= min; i++) {
                for (int y = max2; y <= min2; y++) {
                    for (int z = max3; z <= min3; z++) {
                        mutable.set(i, y, z);
                        if (this.isValidPos(mutable) && isValidPos3(mutable, pos, blockInteractionRange)) {
                            BlockPos immutable2 = mutable.toImmutable();
                            if (this.isOnGround(immutable2)) {
                                double value10 = Math.sqrt(pos.squaredDistanceTo(immutable2.getX() + 0.5, immutable2.getY() + 0.5, immutable2.getZ() + 0.5)) * 6.0;

                                for (Direction direction : Direction.values()) {
                                    if (this.isOpaqueFullCube(immutable2, direction, pos)) {
                                        Vec3d vec = getAxis(immutable2, direction, pos, vector);
                                        list.add(new AutoMine.MinePoint(immutable2, direction, vec, value10 + deltaTo(rotation, RotationAngle.lookAt(vec, pos))));
                                    }
                                }
                            }
                        }
                    }
                }
            }

            list.sort(Comparator.comparingDouble(AutoMine.MinePoint::cost));
            int value11 = 0;

            for (AutoMine.MinePoint minePoint : list) {
                if (value11++ >= 48) {
                    break;
                }

                AutoMine.MineTarget mineTarget = this.computeMineTarget(minePoint.pos(), minePoint.face(), minePoint.point(), pos, blockInteractionRange, rotation);
                if (mineTarget != null) {
                    return mineTarget;
                }
            }

            return null;
        } else {
            return null;
        }
    }

    private AutoMine.MineTarget computeMineTarget(BlockPos pos, Direction direction, Vec3d vec, Vec3d start, double value9, RotationAngle rotationAngle) {
        java.util.ArrayList<net.minecraft.util.math.Vec3d> list = new ArrayList(VALUES.length + 1);
        list.add(vec);

        for (double[] values : VALUES) {
            list.add(getDirection(pos, direction, values[0], values[1]));
        }

        list.subList(1, list.size()).sort(Comparator.comparingDouble(vec2 -> deltaTo(rotationAngle, RotationAngle.lookAt(vec2, start))));

        for (Vec3d vec3 : list) {
            if (this.isValidPos2(pos, vec3, start, value9)) {
                return new AutoMine.MineTarget(pos, vec3);
            }
        }

        return null;
    }

    private boolean isValidPos2(BlockPos pos, Vec3d vec, Vec3d start, double value9) {
        BlockHitResult hitResult = computeHitResult(start, value9, RotationAngle.lookAt(vec, start));
        return isValidHitResult(hitResult, pos) && !this.isSpectator(start, hitResult.getPos());
    }

    private static double deltaTo(RotationAngle rotationAngle, RotationAngle lookAt) {
        Vec2 deltaTo = rotationAngle.deltaTo(lookAt);
        return Math.abs(deltaTo.getX()) + Math.abs(deltaTo.getY()) * 1.5;
    }

    private boolean isOpaqueFullCube(BlockPos pos, Direction direction, Vec3d start) {
        Vec3i vector = direction.getVector();
        Vec3d vec = pos.toCenterPos().add(vector.getX() * 0.5, vector.getY() * 0.5, vector.getZ() * 0.5);
        double value9 = (start.x - vec.x) * vector.getX() + (start.y - vec.y) * vector.getY() + (start.z - vec.z) * vector.getZ();
        return value9 <= 0.02 ? false : !mc.world.getBlockState(pos.offset(direction)).isOpaqueFullCube();
    }

    private static Vec3d getAxis(BlockPos pos, Direction direction, Vec3d start, Vec3d vector) {
        Axis axis = direction.getAxis();
        double value9 = choose(pos, direction);
        double value10 = axis.choose(vector.x, vector.y, vector.z);
        Vec3d centerPos = pos.toCenterPos();
        if (Math.abs(value10) > 1.0E-4) {
            double value11 = (value9 - axis.choose(start.x, start.y, start.z)) / value10;
            if (value11 > 0.0) {
                centerPos = start.add(vector.multiply(value11));
            }
        }

        double value12;
        double value13;
        switch (axis) {
            case X:
                value13 = centerPos.y - pos.getY();
                value12 = centerPos.z - pos.getZ();
                break;
            case Y:
                value13 = centerPos.x - pos.getX();
                value12 = centerPos.z - pos.getZ();
                break;
            default:
                value13 = centerPos.x - pos.getX();
                value12 = centerPos.y - pos.getY();
        }

        return getDirection(pos, direction, MathHelper.clamp(value13, 0.2, 0.8), MathHelper.clamp(value12, 0.2, 0.8));
    }

    private static Vec3d getDirection(BlockPos pos, Direction direction, double value9, double value10) {
        double x = choose(pos, direction) - direction.getDirection().offset() * 0.01;

        return switch (direction.getAxis()) {
            case X -> new Vec3d(x, pos.getY() + value9, pos.getZ() + value10);
            case Y -> new Vec3d(pos.getX() + value9, x, pos.getZ() + value10);
            case Z -> new Vec3d(pos.getX() + value9, pos.getY() + value10, x);
        };
    }

    private static double choose(BlockPos pos, Direction direction) {
        int value9 = direction.getAxis().choose(pos.getX(), pos.getY(), pos.getZ());
        return direction.getDirection() == AxisDirection.POSITIVE ? value9 + 1 : value9;
    }

    private Collection<BlockPos> computePoses(BlockPos pos) {
        return this.value5 > 0 ? iterate(pos) : List.of(pos);
    }

    private static List<BlockPos> iterate(BlockPos pos) {
        java.util.ArrayList<net.minecraft.util.math.BlockPos> list = new ArrayList(27);

        for (BlockPos pos2 : BlockPos.iterate(pos.add(-1, -1, -1), pos.add(1, 1, 1))) {
            list.add(pos2.toImmutable());
        }

        return list;
    }

    private boolean isOnGround(BlockPos blockPos) {
        if (!mc.player.isOnGround()) {
            return true;
        } else {
            java.util.Collection<net.minecraft.util.math.BlockPos> poses2 = this.computePoses(blockPos);
            BlockPos pos = mc.player.getBlockPos();
            if (!poses2.contains(pos.down())) {
                return true;
            } else {
                Mutable mutableCopy = pos.down().mutableCopy();
                int value9 = 0;

                while (value9 <= 3) {
                    if (!poses2.contains(mutableCopy) && this.isValidPos4(mutableCopy)) {
                        return true;
                    }

                    value9++;
                    mutableCopy.move(Direction.DOWN);
                }

                return false;
            }
        }
    }

    private void updateBlockState() {
        if (this.immutable != null && mc.world.getBlockState(this.immutable).isAir()) {
            this.current(this.immutable);
        }

        this.immutable = null;
        java.util.Iterator<AutoMine.VeinState> veinStates2 = this.veinStates.iterator();

        while (veinStates2.hasNext()) {
            AutoMine.VeinState veinState = (AutoMine.VeinState)veinStates2.next();
            veinState.getPoses().removeIf(pos -> {
                if (!mc.world.getBlockState(pos).isAir()) {
                    return false;
                } else {
                    veinState.flag5 = true;
                    return true;
                }
            });
            if (veinState.getPoses().isEmpty() || this.ticks >= veinState.getValue8()) {
                this.value5 = veinState.flag5 ? Math.min(3, this.value5 + 1) : Math.max(-2, this.value5 - 1);
                veinStates2.remove();
            }
        }
    }

    private void current(BlockPos pos) {
        if (this.point != null && this.point.pos().equals(pos)) {
            this.point = null;
        }

        ThreadLocalRandom current = ThreadLocalRandom.current();
        if (current.nextFloat() < 0.005F) {
            this.value4 = 6 + current.nextInt(10);
        }

        {
            java.util.HashSet<net.minecraft.util.math.BlockPos> set = new HashSet();

            for (BlockPos pos2 : iterate(pos)) {
                if (!pos2.equals(pos) && isOre(mc.world.getBlockState(pos2))) {
                    set.add(pos2);
                }
            }

            if (!set.isEmpty()) {
                this.veinStates.add(new AutoMine.VeinState(set, this.ticks + this.getPlayerListEntry(), this.value5 > 0));
            }
        }
    }

    private int getPlayerListEntry() {
        PlayerListEntry playerListEntry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int value9 = playerListEntry == null ? 100 : playerListEntry.getLatency();
        return MathHelper.clamp(value9 * 2 / 50 + 4, 4, 30);
    }

    private boolean isValidPos5(BlockPos pos) {
        for (AutoMine.VeinState veinState : this.veinStates) {
            if (veinState.isFlag6() && veinState.getPoses().contains(pos)) {
                return true;
            }
        }

        return false;
    }

    private boolean isValidHotbarIndex() {
        PlayerInventory inventory = mc.player.getInventory();
        if (!this.flag3) {
            ItemStack mainHandStack = mc.player.getMainHandStack();
            if (mainHandStack.isIn(ItemTags.PICKAXES) && getMaxDamage(mainHandStack) < 30) {
                this.flag3 = true;
                this.selectedSlot = inventory.getSelectedSlot();
                this.value6 = 2 + ThreadLocalRandom.current().nextInt(3);
                this.point = null;
                return true;
            } else {
                return false;
            }
        } else if (this.value6 > 0) {
            this.value6--;
            return true;
        } else {
            ItemStack stack = PlayerInventory.isValidHotbarIndex(this.selectedSlot) ? inventory.getStack(this.selectedSlot) : ItemStack.EMPTY;
            if (stack.isIn(ItemTags.PICKAXES) && getMaxDamage(stack) < 150 && stack.getDamage() != 0) {
                if (mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE)) {
                    if (inventory.getSelectedSlot() != this.selectedSlot) {
                        inventory.setSelectedSlot(this.selectedSlot);
                        this.value6 = 2 + ThreadLocalRandom.current().nextInt(3);
                        return true;
                    } else {
                        mc.options.useKey.setPressed(true);
                        this.flag4 = true;
                        return true;
                    }
                } else {
                    this.releaseUse();

                    for (int i = 0; i < 9; i++) {
                        if (inventory.getStack(i).isOf(Items.EXPERIENCE_BOTTLE)) {
                            if (inventory.getSelectedSlot() != i) {
                                inventory.setSelectedSlot(i);
                                this.value6 = 2 + ThreadLocalRandom.current().nextInt(3);
                                return true;
                            }

                            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ORIGIN, Direction.DOWN));
                            this.value6 = 6 + ThreadLocalRandom.current().nextInt(4);
                            return true;
                        }
                    }

                    Slot slot = this.findInventoryXpBottle();
                    if (slot == null) {
                        ClientChat.info("AutoMine", "AutoMine: out of experience bottles");
                        this.run();
                        this.toggle();
                        return true;
                    } else {
                        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot.id, 40, SlotActionType.SWAP, mc.player);
                        this.value6 = 6 + ThreadLocalRandom.current().nextInt(4);
                        return true;
                    }
                }
            } else {
                this.run();
                return false;
            }
        }
    }

    private Slot findInventoryXpBottle() {
        for (Slot slot : mc.player.playerScreenHandler.slots) {
            if (slot.inventory == mc.player.getInventory() && slot.id >= 9 && slot.id <= 44 && slot.getStack().isOf(Items.EXPERIENCE_BOTTLE)) {
                return slot;
            }
        }

        return null;
    }

    private void run() {
        this.releaseUse();
        this.flag3 = false;
        if (PlayerInventory.isValidHotbarIndex(this.selectedSlot) && mc.player.getInventory().getSelectedSlot() != this.selectedSlot) {
            mc.player.getInventory().setSelectedSlot(this.selectedSlot);
        }
    }

    private void releaseUse() {
        if (this.flag4) {
            mc.options.useKey.setPressed(false);
            this.flag4 = false;
        }
    }

    private boolean check2() {
        PlayerInventory inventory = mc.player.getInventory();
        ItemStack mainHandStack = mc.player.getMainHandStack();
        if (mainHandStack.isIn(ItemTags.PICKAXES) && getMaxDamage(mainHandStack) >= 30) {
            this.selectedSlot = inventory.getSelectedSlot();
            return true;
        } else {
            int slot = -1;

            for (int i = 0; i < 9; i++) {
                ItemStack stack = inventory.getStack(i);
                if (stack.isIn(ItemTags.PICKAXES) && getMaxDamage(stack) >= 30 && (slot == -1 || i == this.selectedSlot)) {
                    slot = i;
                }
            }

            if (slot >= 0) {
                inventory.setSelectedSlot(slot);
            }

            return false;
        }
    }

    private static int getMaxDamage(ItemStack mainHandStack) {
        return mainHandStack.isDamageable() ? mainHandStack.getMaxDamage() - mainHandStack.getDamage() : Integer.MAX_VALUE;
    }

    private boolean isAir(BlockPos pos, BlockState state) {
        return isOre(state);
    }

    private boolean isOre(BlockState state) {
        Block block = state.getBlock();
        if (diamond.get() && (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE)) return true;
        if (netherite.get() && block == Blocks.ANCIENT_DEBRIS) return true;
        if (gold.get() && (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE
                || block == Blocks.NETHER_GOLD_ORE)) return true;
        if (iron.get() && (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE)) return true;
        if (redstone.get() && (block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE)) return true;
        if (emerald.get() && (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE)) return true;
        if (lapis.get() && (block == Blocks.LAPIS_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE)) return true;
        if (coal.get() && (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE)) return true;
        if (copper.get() && (block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE)) return true;
        return false;
    }

    private boolean hasNearbyOre() {
        if (mc.player == null || mc.world == null) {
            this.scanActive = false;
            this.scanFound = false;
            return false;
        }
        BlockPos center = mc.player.getBlockPos();
        int radius = (int) Math.ceil(searchRadius.get().doubleValue());
        long now = System.currentTimeMillis();

        boolean restart = this.scanRadius != radius
                || this.scanCenter == null
                || Math.abs(center.getX() - this.scanCenter.getX()) > 2
                || Math.abs(center.getY() - this.scanCenter.getY()) > 2
                || Math.abs(center.getZ() - this.scanCenter.getZ()) > 2
                || (this.scanFound && now - this.scanFoundAt > SCAN_FOUND_TTL_MS)
                || (!this.scanActive && !this.scanFound
                        && (this.scanFinishedAt == 0L || now - this.scanFinishedAt > 1000L));
        if (restart) {
            this.scanCenter = center.toImmutable();
            this.scanRadius = radius;
            this.scanX = -radius;
            this.scanY = -radius / 2;
            this.scanZ = -radius;
            this.scanActive = true;
            this.scanFound = false;
            this.scanFinishedAt = 0L;
        }
        if (this.scanFound) {
            return true;
        }

        int budget = SCAN_BUDGET_PER_TICK;
        int r = this.scanRadius;
        int ry = r / 2;
        BlockPos origin = this.scanCenter;
        while (budget-- > 0) {
            BlockPos pos = new BlockPos(origin.getX() + this.scanX, origin.getY() + this.scanY, origin.getZ() + this.scanZ);
            if (isOre(mc.world.getBlockState(pos))) {
                this.scanFound = true;
                this.scanFoundAt = now;
                this.scanActive = false;
                return true;
            }
            if (++this.scanX > r) {
                this.scanX = -r;
                if (++this.scanZ > r) {
                    this.scanZ = -r;
                    if (++this.scanY > ry) {
                        // Whole box scanned, nothing found: keep the negative result for
                        // a second before rescanning (see the restart condition above).
                        this.scanActive = false;
                        this.scanFinishedAt = now;
                        this.scanCenter = center.toImmutable();
                        return false;
                    }
                }
            }
        }
        // Scan still in progress this tick: report the last known state (ore may be
        // announced on a later tick once the cursor reaches it).
        return this.scanFound;
    }

    private static boolean isValidBlock(Block block) {
        Boolean value9 = IDENTITY_HASH_MAP.get(block);
        if (value9 != null) {
            return value9;
        } else {
            String path = Registries.BLOCK.getId(block).getPath();
            boolean flag7 = false;

            for (String text : GLASS) {
                if (path.contains(text)) {
                    flag7 = true;
                    break;
                }
            }

            IDENTITY_HASH_MAP.put(block, flag7);
            return flag7;
        }
    }

    private boolean isValidPos(BlockPos pos) {
        return this.isAir(pos, mc.world.getBlockState(pos))
            && !this.isValidPos5(pos);
    }

    private boolean isValidPos4(BlockPos pos) {
        return !mc.world.getBlockState(pos).getCollisionShape(mc.world, pos).isEmpty();
    }

    private static boolean isValidPos3(BlockPos pos, Vec3d start, double value9) {
        double value10 = value9 - 0.3;
        return start.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= value10 * value10;
    }

    private static BlockHitResult computeHitResult(Vec3d start, double value9, RotationAngle lookAt) {
        return ZRaycast.raycastBlocks(start, value9, lookAt, false);
    }

    private static boolean isValidHitResult(BlockHitResult hitResult, BlockPos pos) {
        return hitResult != null && hitResult.getType() == Type.BLOCK && pos.equals(hitResult.getBlockPos());
    }

    private boolean isSpectator(Vec3d pos1, Vec3d pos2) {
        Box expand = new Box(pos1, pos2).expand(1.0);

        for (Entity otherEntity : mc.world.getOtherEntities(mc.player, expand, entity -> !entity.isSpectator() && entity.canHit())) {
            if (otherEntity.getBoundingBox().expand(otherEntity.getTargetingMargin()).raycast(pos1, pos2).isPresent()) {
                return true;
            }
        }

        return false;
    }

    private void reset() {
        this.point = null;
        this.immutable = null;
        this.flag = false;
        this.value4 = 0;
        this.value7 = this.value = this.value2 = this.value3 = 0.0F;
        if (this.flag3 && mc.player != null) {
            this.run();
        }

        this.releaseUse();
    }

    

    

    

    

    

    

    

    

    

    

    

    

    

    

    

    

    



    private static final class VeinState {
        private final Set<BlockPos> poses;
        private final int value8;
        private final boolean flag6;
        private boolean flag5;

        private VeinState(Set<BlockPos> poses2, int value9, boolean flag7) {
            this.poses = poses2;
            this.value8 = value9;
            this.flag6 = flag7;
        }

        Set<BlockPos> getPoses() {
            return this.poses;
        }

        int getValue8() {
            return this.value8;
        }

        boolean isFlag6() {
            return this.flag6;
        }
    }

    private record MinePoint(BlockPos pos, Direction face, Vec3d point, double cost) {
    }

    private record MineTarget(BlockPos pos, Vec3d point) {
    }
}
