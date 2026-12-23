package vesence.module.impl.combat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.impl.EventPacket;
import vesence.event.player.EventInput;
import vesence.event.player.EventPreMotion;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.aura.NEWTargetFollow;
import vesence.utils.friends.FriendStorage;
import vesence.utils.player.InventoryActionUtil;
import vesence.utils.swap.InventoryUtils;
import vesence.zenith.ZWorldRender;

/**
 * CrystalAura ported from ExoWare: smart crystal place/break around nearby players —
 * best-damage obsidian spot (never suiciding when the option is on), up to three
 * placement targets, optional crystal in the offhand, region-block detection from
 * server messages, and block highlight rendering.
 */
@IModule(name = "CrystalAura", description = "Умное автоустановление и взрыв кристаллов", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class CrystalAura extends Module {

    private final MultiBooleanSetting options = new MultiBooleanSetting("Настройки",
            new BooleanSetting("Не взрывать себя", true),
            new BooleanSetting("Коррекция движения", true),
            new BooleanSetting("Игрок в падении", true),
            new BooleanSetting("Подсветка блока", true));

    private final ModeSetting distanceMode = new ModeSetting("Тип радиуса", "Свой", "Свой", "Grim");
    private final SliderSetting customDistance = new SliderSetting("Радиус", 5.0, 2.5, 6.0, 0.05)
            .hidden(() -> !distanceMode.is("Свой"));
    private final SliderSetting breakDelay = new SliderSetting("Задержка", 100.0, 0.0, 500.0, 1.0);
    public final BooleanSetting offHandCrystal = new BooleanSetting("Брать крист. в левую руку", true);
    private final BooleanSetting renderBlock = new BooleanSetting("Подсветка блока", true);
    private final BooleanSetting rgCheck = new BooleanSetting("Проверка региона", true);
    private final BooleanSetting twoPlace = new BooleanSetting("Ставить в несколько мест", true);

    private BlockPos closestObsidian;
    public EndCrystalEntity closestCrystal;
    private Vec3d obsidianVec;

    private long lastAttackAt;
    private long lastPlaceAt;
    private float rotateYaw;
    private float rotatePitch;
    private boolean hasRotate;
    private int originalSlot = -1;

    private boolean regionBlocked;
    private Vec3d regionBlockPos;
    private static final double REGION_BLOCK_RADIUS = 12.0;
    private static final double MIN_DISTANCE_BETWEEN_CRYSTALS = 2.5;

    private final List<BlockPos> multiPlaceTargets = new ArrayList<>();

    /** Legacy hook from ClientPlayerEntityMixin (pre-motion action point of the old port). */
    public static void onPreMotion() {
    }

    public CrystalAura() {
        vesence.module.impl.misc.CrystalOptimizer.crystalAuraActive = () -> enable;
        addSettings(new Setting[]{distanceMode, options, customDistance, breakDelay,
                offHandCrystal, renderBlock, rgCheck, twoPlace});
    }

    private double getEffectiveDistance() {
        // ExoWare reads the slider through intValue() — kept faithful.
        return distanceMode.is("Grim") ? 3.6 : customDistance.get().intValue();
    }

    public boolean check() {
        return (closestObsidian != null || closestCrystal != null) && hasRotate && options.get("Коррекция движения");
    }

    @Override
    public void onDisable() {
        reset();
        super.onDisable();
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (!rgCheck.get() || mc.player == null) return;
        if (event.isReceive() && event.getPacket() instanceof GameMessageS2CPacket packet) {
            String message = packet.content().getString();
            if (message.contains("can't place that block here")) {
                regionBlocked = true;
                regionBlockPos = mc.player.getEntityPos();
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!renderBlock.get() || obsidianVec == null) return;
        int theme = vesence.renderengine.render.Renderer2D.ColorUtil.getClientColor();
        BlockPos pos = BlockPos.ofFloored(obsidianVec);
        ZWorldRender.queue(new Box(pos), theme | 0xFF000000);
        for (BlockPos p : multiPlaceTargets) {
            ZWorldRender.queue(new Box(p), (theme & 0x00FFFFFF) | (180 << 24));
        }
        ZWorldRender.flush(event);
    }

    @EventInit
    public void onInput(EventInput event) {
        if (check()) {
            float forward = event.getForward();
            float strafe = event.getStrafe();
            if (forward == 0.0F && strafe == 0.0F) return;
            float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
            boolean[] keys = NEWTargetFollow.keys(heading, this.rotateYaw);
            event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
            event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
        }
    }

    @EventInit
    public void onPreMotion(EventPreMotion event) {
        // ExoWare runs the whole logic (offhand move + place/break) on EventMotion,
        // i.e. at sendMovementPackets HEAD where aimAt also sets this packet's yaw/pitch.
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (offHandCrystal.get()) {
            float currentHp = mc.player.getHealth();
            float minHp = AutoTotem.INSTANCE != null ? AutoTotem.INSTANCE.hp.get().floatValue() : 4.5F;
            // Never steal the offhand while AutoTotem is protecting: the two modules
            // would swap crystal<->totem every tick against each other.
            boolean totemProtecting = AutoTotem.INSTANCE != null && AutoTotem.INSTANCE.isProtectingNow();
            if (currentHp > minHp && !totemProtecting) {
                moveCrystalToOffhand();
            }
        }
        handleCrystalLogic();
    }

    private void moveCrystalToOffhand() {
        if (mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) return;
        for (int i = 0; i < 36; i++) {
            if (!mc.player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) continue;
            InventoryActionUtil.swapWithOffhand(i);
            return;
        }
    }

    private void handleCrystalLogic() {
        if (regionBlocked && regionBlockPos != null) {
            if (mc.player.getEntityPos().distanceTo(regionBlockPos) < REGION_BLOCK_RADIUS) return;
            regionBlocked = false;
            regionBlockPos = null;
        }
        double maxDist = getEffectiveDistance();
        closestCrystal = findNearestCrystal(maxDist);
        if (closestCrystal != null) {
            breakCrystal(closestCrystal);
            return;
        }
        if (originalSlot == -1) originalSlot = mc.player.getInventory().getSelectedSlot();
        int crystalSlot = findCrystalSlot();
        if (crystalSlot == -1 && !offHandCrystal.get()) {
            restoreOriginalSlot();
            return;
        }
        closestObsidian = null;
        double bestDamage = 0.0;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity target) || e == mc.player || !e.isAlive()) continue;
            if (target instanceof PlayerEntity player
                    && FriendStorage.isFriend(player.getGameProfile().name())) continue;
            BlockPos pos = findBestCrystalPosition(target, maxDist);
            if (pos == null) continue;
            double damage = calculateCrystalDamage(pos, e);
            if (options.get("Не взрывать себя") && calculateCrystalDamage(pos, mc.player) > 6.0) continue;
            if (damage > bestDamage) {
                bestDamage = damage;
                closestObsidian = pos;
            }
        }
        multiPlaceTargets.clear();
        if (closestObsidian != null) {
            obsidianVec = Vec3d.ofCenter(closestObsidian);
            aimAt(obsidianVec);
            multiPlaceTargets.add(closestObsidian);
            if (twoPlace.get()) {
                List<BlockPos> candidates = new ArrayList<>();
                BlockPos[] nearby = new BlockPos[]{closestObsidian.north(), closestObsidian.south(), closestObsidian.east(), closestObsidian.west(), closestObsidian.north().east(), closestObsidian.north().west(), closestObsidian.south().east(), closestObsidian.south().west()};
                for (BlockPos pos : nearby) {
                    if (!canPlaceCrystal(pos, maxDist)) continue;
                    boolean tooClose = false;
                    for (BlockPos existing : multiPlaceTargets) {
                        if (existing.getSquaredDistance(pos) < MIN_DISTANCE_BETWEEN_CRYSTALS * MIN_DISTANCE_BETWEEN_CRYSTALS) {
                            tooClose = true;
                            break;
                        }
                    }
                    if (!tooClose) candidates.add(pos);
                }
                Collections.shuffle(candidates);
                for (BlockPos pos : candidates) {
                    if (multiPlaceTargets.size() >= 3) break;
                    multiPlaceTargets.add(pos.toImmutable());
                }
            }
        }
        if (!multiPlaceTargets.isEmpty() && Util.getMeasuringTimeMs() - lastPlaceAt >= breakDelay.get().longValue()) {
            if (!offHandCrystal.get()) InventoryUtils.selectSlot(crystalSlot);
            for (BlockPos pos : multiPlaceTargets) {
                tryPlaceCrystal(pos);
            }
            if (!offHandCrystal.get()) restoreOriginalSlot();
            multiPlaceTargets.clear();
            lastPlaceAt = Util.getMeasuringTimeMs();
        }
    }

    private void breakCrystal(Entity crystal) {
        if (crystal == null) return;
        aimAt(crystal.getEntityPos().add(0, 0.5, 0));
        if (Util.getMeasuringTimeMs() - lastAttackAt >= breakDelay.get().longValue()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(crystal, mc.player.isSneaking()));
            lastAttackAt = Util.getMeasuringTimeMs();
        }
    }

    private BlockPos findBestCrystalPosition(LivingEntity target, double maxDist) {
        BlockPos base = target.getBlockPos();
        BlockPos[] positions = new BlockPos[]{
                base.north(), base.south(), base.east(), base.west(),
                base.north().east(), base.north().west(), base.south().east(), base.south().west(),
                base.up(), base.up().north(), base.up().south(), base.up().east(), base.up().west(),
                base.up().north().east(), base.up().north().west(), base.up().south().east(), base.up().south().west()
        };

        BlockPos bestPos = null;
        double bestDamage = 0.0;

        for (BlockPos airPos : positions) {
            BlockPos baseBlock = airPos.down();
            if (baseBlock.equals(mc.player.getBlockPos().down())) continue;
            if (!canPlaceCrystal(baseBlock, maxDist)) continue;

            double damage = calculateCrystalDamage(baseBlock, target);
            double selfDamage = calculateCrystalDamage(baseBlock, mc.player);
            if (options.get("Не взрывать себя") && selfDamage > 6.0) continue;

            if (damage > bestDamage) {
                bestDamage = damage;
                bestPos = baseBlock;
            }
        }
        return bestPos;
    }

    private boolean canPlaceCrystal(BlockPos baseBlock, double maxDist) {
        if (mc.world == null || mc.player == null) return false;
        if (!(mc.world.getBlockState(baseBlock).isOf(Blocks.OBSIDIAN) || mc.world.getBlockState(baseBlock).isOf(Blocks.BEDROCK)))
            return false;

        BlockPos air1 = baseBlock.up();
        BlockPos air2 = baseBlock.up(2);
        if (!mc.world.getBlockState(air1).isAir() || !mc.world.getBlockState(air2).isAir()) return false;
        if (mc.player.getEntityPos().distanceTo(Vec3d.ofCenter(baseBlock)) > maxDist) return false;
        Box placeBox = new Box(air1.getX(), air1.getY(), air1.getZ(), air1.getX() + 1, air1.getY() + 1, air1.getZ() + 1);
        for (Entity e : mc.world.getOtherEntities(null, placeBox)) {
            if (e instanceof EndCrystalEntity) return false;
        }

        return true;
    }

    private void tryPlaceCrystal(BlockPos pos) {
        if (pos == null || mc.player == null || mc.interactionManager == null) return;

        BlockHitResult hitResult = new BlockHitResult(Vec3d.of(pos).add(0.5, 1, 0.5), Direction.UP, pos, false);
        mc.interactionManager.interactBlock(mc.player, offHandCrystal.get() ? Hand.OFF_HAND : Hand.MAIN_HAND, hitResult);
        mc.player.swingHand(offHandCrystal.get() ? Hand.OFF_HAND : Hand.MAIN_HAND);

        EndCrystalEntity newCrystal = null;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof EndCrystalEntity && e.squaredDistanceTo(Vec3d.ofCenter(pos.up())) < 3.2) {
                newCrystal = (EndCrystalEntity) e;
                break;
            }
        }
        if (newCrystal != null) breakCrystal(newCrystal);
    }

    private EndCrystalEntity findNearestCrystal(double maxDist) {
        EndCrystalEntity closest = null;
        double minDist = Double.MAX_VALUE;

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal)) continue;
            if (!crystal.isAlive()) continue;

            double dist = mc.player.squaredDistanceTo(crystal);
            if (dist <= maxDist * maxDist && dist < minDist) {
                closest = crystal;
                minDist = dist;
            }
        }
        return closest;
    }

    private double calculateCrystalDamage(BlockPos pos, Entity target) {
        if (target == null || mc.world == null) return 0.0;
        double distance = target.squaredDistanceTo(Vec3d.ofCenter(pos));
        if (distance > 12.0) return 0.0;
        double exposure = 1.0 - (distance / 12.0);
        double damage = exposure * 12.0;
        return Math.max(0, damage);
    }

    private void aimAt(Vec3d vec) {
        float[] rot = rotations(vec);
        vesence.utils.phobia.PhobiaRotation.use(this);
        vesence.utils.phobia.PhobiaRotation.setRotation(rot[0], rot[1]);
        rotateYaw = rot[0];
        rotatePitch = rot[1];
        hasRotate = true;
    }

    private void restoreOriginalSlot() {
        if (originalSlot >= 0 && originalSlot <= 8) {
            InventoryUtils.selectSlot(originalSlot);
            originalSlot = -1;
        }
    }

    public void reset() {
        restoreOriginalSlot();
        closestObsidian = null;
        closestCrystal = null;
        obsidianVec = null;
        multiPlaceTargets.clear();
        lastAttackAt = 0L;
        lastPlaceAt = 0L;
        regionBlocked = false;
        regionBlockPos = null;
    }

    public float[] rotations(Vec3d vec) {
        double dx = vec.x - mc.player.getX();
        double dy = vec.y - (mc.player.getY() + mc.player.getEyeHeight(mc.player.getPose()));
        double dz = vec.z - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        return new float[]{yaw, pitch};
    }

    private int findCrystalSlot() {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) return i;
        }
        return -1;
    }
}
