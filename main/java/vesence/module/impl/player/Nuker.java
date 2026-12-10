package vesence.module.impl.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidBlock;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.combat.CombatUtil;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.world.WorldRenderer;
import vesence.utils.rotation.impl.Rotation;
import vesence.utils.rotation.impl.URotations;

/** Breaks every block in a shape around the player (ported from Zenith's Nuker). */
@IModule(name = "Nuker", description = "Ломает блоки в выбранной области", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public class Nuker extends Module {
    private static final int MAX_QUEUE = 512;

    private final SliderSetting delay = new SliderSetting("Задержка", 0.0, 0.0, 20.0, 1.0, false);
    private final ModeSetting shape = new ModeSetting("Форма", "Куб", "Куб", "Цилиндр", "Сфера");
    private final ModeSetting anchorMode = new ModeSetting("Центр", "Игрок", "Игрок", "Фиксированная");
    private final SliderSetting radius = new SliderSetting("Радиус", 3.0, 0.0, 16.0, 1.0);
    private final SliderSetting up = new SliderSetting("Вверх", 3.0, 0.0, 16.0, 1.0);
    private final SliderSetting down = new SliderSetting("Вниз", 0.0, 0.0, 16.0, 1.0);
    private final SliderSetting offsetX = new SliderSetting("Смещение X", 0.0, -8.0, 8.0, 1.0);
    private final SliderSetting offsetY = new SliderSetting("Смещение Y", 0.0, -8.0, 8.0, 1.0);
    private final SliderSetting offsetZ = new SliderSetting("Смещение Z", 0.0, -8.0, 8.0, 1.0);
    private final SliderSetting reach = new SliderSetting("Дальность", 4.5, 1.0, 6.0, 0.1);
    private final BooleanSetting keepFloor = new BooleanSetting("Не ломать пол", true);
    private final ModeSetting priority = new ModeSetting("Приоритет", "Ближайший", "Ближайший", "Сверху вниз", "По прицелу");
    private final ModeSetting filter = new ModeSetting("Фильтр", "Все", "Все", "Белый список", "Чёрный список");
    private final MultiBooleanSetting blocks = (MultiBooleanSetting) new MultiBooleanSetting("Блоки",
            new BooleanSetting("Древние обломки", true),
            new BooleanSetting("Алмазная руда", true),
            new BooleanSetting("Глубинносланцевая алмазная руда", true),
            new BooleanSetting("Золотая руда", true),
            new BooleanSetting("Глубинносланцевая золотая руда", true),
            new BooleanSetting("Железная руда", true),
            new BooleanSetting("Глубинносланцевая железная руда", true),
            new BooleanSetting("Угольная руда", true),
            new BooleanSetting("Глубинносланцевая угольная руда", true),
            new BooleanSetting("Изумрудная руда", true),
            new BooleanSetting("Красная руда", true),
            new BooleanSetting("Лазуритовая руда", true),
            new BooleanSetting("Кварцевая руда", true),
            new BooleanSetting("Спавнер", true),
            new BooleanSetting("Сундук", false),
            new BooleanSetting("Эндер-сундук", false),
            new BooleanSetting("Шалкер", false),
            new BooleanSetting("Обсидиан", false),
            new BooleanSetting("Плачущий обсидиан", false),
            new BooleanSetting("Якорь возрождения", false),
            new BooleanSetting("Камень", false),
            new BooleanSetting("Глубинносланец", false),
            new BooleanSetting("Незерак", false)).hidden(() -> filter.is("Все"));
    private final ModeSetting rotation = new ModeSetting("Поворот", "Мгновенная", "Нет", "Мгновенная", "BC error");
    private final BooleanSetting raytrace = new BooleanSetting("Рейкаст", true);
    private final HueSetting areaColor = new HueSetting("Цвет области", 200.0F);
    private final BooleanSetting renderQueue = new BooleanSetting("Рисовать очередь", true);

    private static final Block[] FILTER_BLOCKS = {
            Blocks.ANCIENT_DEBRIS, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.EMERALD_ORE, Blocks.REDSTONE_ORE,
            Blocks.LAPIS_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.SPAWNER, Blocks.CHEST,
            Blocks.ENDER_CHEST, Blocks.SHULKER_BOX, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN,
            Blocks.RESPAWN_ANCHOR, Blocks.STONE, Blocks.DEEPSLATE, Blocks.NETHERRACK
    };

    private BlockPos anchor;
    private BlockPos target;
    private Direction targetSide;
    private Vec3d targetHit;
    private int cooldown;
    private List<BlockPos> queue = List.of();

    public Nuker() {
        addSettings(new Setting[]{delay, shape, anchorMode, radius, up, down,
                offsetX, offsetY, offsetZ, reach, keepFloor, priority, filter, blocks,
                rotation, raytrace, areaColor, renderQueue});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        anchor = mc.player == null ? null : mc.player.getBlockPos();
        resetTarget();
        queue = List.of();
    }

    @Override
    public void onDisable() {
        if (target != null && mc.interactionManager != null && mc.interactionManager.isBreakingBlock()) {
            mc.interactionManager.cancelBlockBreaking();
        }
        resetTarget();
        queue = List.of();
        super.onDisable();
    }

    private void resetTarget() {
        target = null;
        targetSide = null;
        targetHit = null;
        cooldown = 0;
    }

    private BlockPos anchorPos() {
        BlockPos base = anchorMode.is("Фиксированная") && anchor != null
                ? anchor : (mc.player == null ? BlockPos.ORIGIN : mc.player.getBlockPos());
        return base.add(offsetX.get().intValue(), offsetY.get().intValue(), offsetZ.get().intValue());
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (anchor == null) anchor = mc.player.getBlockPos();

        List<BlockPos> found = collect();
        queue = found.size() > MAX_QUEUE ? List.copyOf(found.subList(0, MAX_QUEUE)) : found;

        if (target != null) {
            BlockState state = mc.world.getBlockState(target);
            if (state.isAir()) {
                resetTarget();
                cooldown = delay.get().intValue();
            } else if (!inShape(target.getX() - anchorPos().getX(), target.getY() - anchorPos().getY(),
                    target.getZ() - anchorPos().getZ()) || !validBlock(target, state) || keepFloor(target)
                    || mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(target)) > reach.get() * reach.get()) {
                cancelBreaking();
                resetTarget();
            }
        }

        if (cooldown > 0) {
            cooldown--;
            targetHit = null;
            return;
        }

        BlockHitResult hit = target != null ? hitResult(target) : null;
        if (hit == null) {
            target = null;
            for (BlockPos pos : found) {
                hit = hitResult(pos);
                if (hit != null) {
                    target = pos;
                    break;
                }
            }
        }
        if (target == null || hit == null) {
            targetHit = null;
            return;
        }
        targetHit = hit.getPos();
        targetSide = hit.getSide();
        if (rotate()) {
            Vec2f angle = CombatUtil.getRotations(targetHit);
            URotations.update(new Rotation(angle.x, angle.y), 360, 360, 360, 360, 1, 2, false);
        }
        if (mc.interactionManager.updateBlockBreakingProgress(target, targetSide)) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    private boolean rotate() {
        if (rotation.is("Нет")) return false;
        if (rotation.is("BC error")) {
            // Small offset so the sent angle is not an exact geometric value.
            targetHit = targetHit.add((Math.random() - 0.5) * 0.01, (Math.random() - 0.5) * 0.01,
                    (Math.random() - 0.5) * 0.01);
        }
        return true;
    }

    private void cancelBreaking() {
        if (mc.interactionManager != null && mc.interactionManager.isBreakingBlock()) {
            mc.interactionManager.cancelBlockBreaking();
        }
    }

    private BlockHitResult hitResult(BlockPos pos) {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d center = Vec3d.ofCenter(pos);
        double range = reach.get();
        if (!raytrace.get()) {
            Direction facing = Direction.getFacing(eyes.subtract(center));
            Vec3d hit = center.add(facing.getOffsetX() * 0.5, facing.getOffsetY() * 0.5, facing.getOffsetZ() * 0.5);
            return new BlockHitResult(hit, facing, pos.toImmutable(), false);
        }
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            BlockPos neighbour = pos.offset(side);
            if (mc.world.getBlockState(neighbour).isOpaqueFullCube()) continue;
            Vec3d hit = center.add(side.getOffsetX() * 0.48, side.getOffsetY() * 0.48, side.getOffsetZ() * 0.48);
            double distance = eyes.squaredDistanceTo(hit);
            if (distance > (range + 0.5) * (range + 0.5) || distance >= bestDistance) continue;
            BlockHitResult result = mc.world.raycast(new RaycastContext(eyes, hit,
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            if (result.getType() == HitResult.Type.BLOCK && result.getBlockPos().equals(pos)) {
                bestDistance = distance;
                best = new BlockHitResult(hit, side, pos.toImmutable(), false);
            }
        }
        return best;
    }

    private List<BlockPos> collect() {
        ClientPlayerEntity player = mc.player;
        Vec3d eyes = player.getEyePos();
        double maxDistance = reach.get();
        double maxDistanceSq = maxDistance * maxDistance;
        BlockPos center = anchorPos();
        int r = radius.get().intValue();
        int minX = Math.max(center.getX() - r, MathHelper.floor(eyes.x - maxDistance));
        int maxX = Math.min(center.getX() + r, MathHelper.floor(eyes.x + maxDistance));
        int minY = Math.max(center.getY() - down.get().intValue(),
                Math.max(MathHelper.floor(eyes.y - maxDistance), mc.world.getBottomY()));
        int maxY = Math.min(center.getY() + up.get().intValue(),
                Math.min(MathHelper.floor(eyes.y + maxDistance), mc.world.getTopYInclusive()));
        int minZ = Math.max(center.getZ() - r, MathHelper.floor(eyes.z - maxDistance));
        int maxZ = Math.min(center.getZ() + r, MathHelper.floor(eyes.z + maxDistance));
        List<BlockPos> out = new ArrayList<>();
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!inShape(x - center.getX(), y - center.getY(), z - center.getZ())) continue;
                    if (eyes.squaredDistanceTo(x + 0.5, y + 0.5, z + 0.5) > maxDistanceSq) continue;
                    mutable.set(x, y, z);
                    BlockState state = mc.world.getBlockState(mutable);
                    if (!validBlock(mutable, state) || !matchesFilter(state) || keepFloor(mutable)) continue;
                    out.add(mutable.toImmutable());
                }
            }
        }
        out.sort(comparator(eyes));
        return out;
    }

    private Comparator<BlockPos> comparator(Vec3d eyes) {
        Comparator<BlockPos> byDistance = Comparator.comparingDouble(pos -> eyes.squaredDistanceTo(Vec3d.ofCenter(pos)));
        if (priority.is("Сверху вниз")) {
            return Comparator.<BlockPos>comparingInt(pos -> -pos.getY()).thenComparing(byDistance);
        }
        if (priority.is("По прицелу")) {
            Vec3d look = mc.player.getRotationVec(1.0F);
            return Comparator.<BlockPos>comparingDouble(pos ->
                    -look.dotProduct(Vec3d.ofCenter(pos).subtract(eyes).normalize())).thenComparing(byDistance);
        }
        return byDistance;
    }

    private boolean inShape(int dx, int dy, int dz) {
        int r = radius.get().intValue();
        int u = up.get().intValue();
        int d = down.get().intValue();
        if (dy > u || dy < -d || Math.abs(dx) > r || Math.abs(dz) > r) return false;
        if (shape.is("Куб")) return true;
        double horizontal = (double) (dx * dx + dz * dz) / ((r + 0.5) * (r + 0.5));
        if (shape.is("Цилиндр")) return horizontal <= 1.0;
        double vertical = dy >= 0 ? (double) (dy * dy) / ((u + 0.5) * (u + 0.5))
                : (double) (dy * dy) / ((d + 0.5) * (d + 0.5));
        return horizontal + vertical <= 1.0;
    }

    private boolean validBlock(BlockPos pos, BlockState state) {
        if (state.isAir() || state.getBlock() instanceof FluidBlock) return false;
        if (!mc.world.getWorldBorder().contains(pos)) return false;
        if (mc.player.isBlockBreakingRestricted(mc.world, pos, mc.interactionManager.getCurrentGameMode())) return false;
        return mc.player.isCreative() || state.getHardness(mc.world, pos) >= 0.0F;
    }

    private boolean matchesFilter(BlockState state) {
        if (filter.is("Все")) return true;
        boolean selected = selectedBlock(state.getBlock());
        return filter.is("Белый список") == selected;
    }

    private boolean selectedBlock(Block block) {
        for (int i = 0; i < FILTER_BLOCKS.length && i < blocks.settings.size(); i++) {
            if (FILTER_BLOCKS[i] == block) return blocks.settings.get(i).get();
        }
        return false;
    }

    private boolean keepFloor(BlockPos pos) {
        if (!keepFloor.get()) return false;
        Box box = mc.player.getBoundingBox();
        int floor = MathHelper.floor(box.minY - 0.001);
        if (pos.getY() != floor && pos.getY() != MathHelper.floor(box.minY) - 1) return false;
        return (double) (pos.getX() + 1) > box.minX && (double) pos.getX() < box.maxX
                && (double) (pos.getZ() + 1) > box.minZ && (double) pos.getZ() < box.maxZ;
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) return;
        WorldRenderer renderer = WorldRenderer.begin(mc, mc.getRenderTickCounter(), mc.gameRenderer.getCamera(),
                event.getMatrixStack().peek().getPositionMatrix(), event.renderProjectionMatrixView());
        try {
            BlockPos center = anchorPos();
            int color = this.areaColor.getRGB();
            Box area = new Box(
                    center.getX() - radius.get(), center.getY() - down.get(), center.getZ() - radius.get(),
                    center.getX() + radius.get() + 1, center.getY() + up.get() + 1, center.getZ() + radius.get() + 1);
            renderer.drawCube(new Vec3d(area.minX, area.minY, area.minZ), new Vec3d(area.maxX, area.maxY, area.maxZ),
                    ColorUtil.replAlpha(color, 22), false);
            if (renderQueue.get()) {
                for (BlockPos pos : queue) {
                    if (pos.equals(target)) continue;
                    renderer.drawCube(Vec3d.of(pos), Vec3d.of(pos).add(1, 1, 1),
                            ColorUtil.replAlpha(color, 35), false);
                }
            }
            if (target != null) {
                renderer.drawCube(Vec3d.of(target), Vec3d.of(target).add(1, 1, 1),
                        ColorUtil.getColor(255, 80, 60, 90), false);
                if (targetHit != null) {
                    renderer.drawLine(Vec3d.ofCenter(target), targetHit, 1.0,
                            ColorUtil.getColor(255, 255, 255, 180), false);
                }
            }
        } finally {
            renderer.flush();
            renderer.close();
        }
    }
}
