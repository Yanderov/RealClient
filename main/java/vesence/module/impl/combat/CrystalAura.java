package vesence.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import vesence.event.EventInit;
import vesence.event.player.EventInput;
import vesence.event.render.EventRender3D;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.module.impl.combat.newreleon.aura.NEWAngle;
import vesence.module.impl.combat.newreleon.aura.NEWAngleConfig;
import vesence.module.impl.combat.newreleon.aura.NEWAngleConnection;
import vesence.module.impl.combat.newreleon.aura.NEWTargetFollow;
import vesence.module.impl.combat.newreleon.aura.rotations.NEWSmoothAngle;
import vesence.module.impl.combat.newreleon.aura.util.NEWTaskPriority;
import vesence.utils.friends.FriendStorage;
import vesence.zenith.ZWorldRender;
import vesence.zenith.event.ZClientTickEvent;

/**
 * SantaClient CrystalAura. Every tick one action is chosen by score: explode a crystal (+30), place a crystal
 * (+19), place obsidian under the enemy (+13) or mine a block open (+7, "Делать подкоп"); the action is done
 * right before the movement packet. "Donut" mode never mines.
 */
@IModule(name = "CrystalAura", description = "Автоматически ставит и взрывает кристаллы", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class CrystalAura extends Module {
    public static CrystalAura INSTANCE;

    private enum Kind {AWAITING, EXPLOSION, PLACE_CRYSTAL, PLACE_OBSIDIAN, BREAK}

    private enum Blocker {NONE, ITEM, PLAYER}

    private record Plan(BlockPos pos, Direction side, double score, Kind kind, Entity entity) {
        static Plan none(Kind kind) {
            return new Plan(null, null, 0.0, kind, null);
        }
    }

    private record Flash(BlockPos pos, float r, float g, float b, long time) {
    }

    private record DamageKey(Vec3d pos, int player, BlockPos block, int kind) {
    }

    private record Candidate(PlayerEntity player, double angle) {
    }

    private final ModeSetting mode = new ModeSetting("Режим", "Default", "Default", "Donut");
    private final ModeSetting rotation = new ModeSetting("Ротация", "ReallyWorld",
            "ReallyWorld", "Плавная", "Vanilla", "Без ротации");
    private final SliderSetting rotationSpeed = (SliderSetting) new SliderSetting("Скорость ротации", 0.5, 0.1, 1.0, 0.05)
            .hidden(() -> !this.rotation.is("Плавная"));
    private final BooleanSetting tunnel = (BooleanSetting) new BooleanSetting("Делать подкоп", true)
            .hidden(() -> !this.mode.is("Default"));
    private final SliderSetting delay = new SliderSetting("Задержка (ms)", 0.0, 0.0, 500.0, 10.0);
    private final BooleanSetting antiSuicide = new BooleanSetting("Анти-самоубийство", true);
    private final SliderSetting maxSelfDamage = new SliderSetting("Макс. самоурон", 12.0, 0.0, 36.0, 0.5);
    private final SliderSetting minBreakDamage = new SliderSetting("Мин. урон взрыва", 1.0, 0.0, 36.0, 0.5);
    private final BooleanSetting antiPhantom = new BooleanSetting("Анти-фантом", true);
    private final BooleanSetting render = new BooleanSetting("Рендер", true);

    private final NEWSmoothAngle smooth = new NEWSmoothAngle();
    private final ConcurrentLinkedQueue<Flash> flashes = new ConcurrentLinkedQueue<>();
    private final Map<DamageKey, Float> damageCache = new HashMap<>();
    private final Map<BlockPos, Long> recentPlaced = new ConcurrentHashMap<>();
    private final Map<Integer, Long> attacked = new ConcurrentHashMap<>();
    private final Map<BlockPos, Long> attackedPos = new ConcurrentHashMap<>();

    private int holdTicks;
    private int previousSlot = -1;
    private long lastAttack;
    private Plan plan;
    private int planTicks;
    private boolean acting;
    private boolean rotating;
    private boolean smoothStarted;
    private float smoothYaw;
    private float smoothPitch;
    private float noiseYaw;
    private float noisePitch;
    private boolean hasSilent;
    private float silentYaw;
    private float silentPitch;

    public CrystalAura() {
        INSTANCE = this;
        vesence.module.impl.misc.CrystalOptimizer.crystalAuraActive = () -> enable;
        addSettings(new Setting[]{mode, rotation, rotationSpeed, tunnel, delay, antiSuicide, maxSelfDamage, minBreakDamage, antiPhantom, render});
    }

    @Override
    public void onDisable() {
        holdTicks = 0;
        drop();
        flashes.clear();
        recentPlaced.clear();
        attacked.clear();
        attackedPos.clear();
        damageCache.clear();
        if (previousSlot != -1 && mc.player != null) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
            syncSlot();
        }
        previousSlot = -1;
        super.onDisable();
    }

    private void drop() {
        plan = null;
        planTicks = 0;
        smoothStarted = false;
        hasSilent = false;
        noiseYaw = noisePitch = 0.0F;
        acting = false;
        if (rotating) {
            rotating = false;
            NEWAngleConnection.INSTANCE.startReturning();
        }
    }

    private void syncSlot() {
        if (mc.player != null && mc.interactionManager != null) mc.interactionManager.syncSelectedSlot();
    }

    // ------------------------------------------------------------------ planning

    @EventInit
    public void onTick(ZClientTickEvent event) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null) {
            drop();
            return;
        }
        acting = false;
        damageCache.clear();
        if (player.isUsingItem()) return;
        long now = System.currentTimeMillis();
        attacked.entrySet().removeIf(entry -> now - entry.getValue() > 1500L);
        attackedPos.entrySet().removeIf(entry -> now - entry.getValue() > 700L);
        recentPlaced.entrySet().removeIf(entry -> now - entry.getValue() > 400L);
        if (holdTicks > 0) holdTicks--;
        if (holdTicks == 0 && previousSlot != -1) {
            player.getInventory().setSelectedSlot(previousSlot);
            syncSlot();
            previousSlot = -1;
        }

        PlayerEntity target = pickTarget(player);
        if (target == null || !hasItem(player, Items.END_CRYSTAL)) {
            drop();
            return;
        }
        List<Entity> entities = mc.world.getEntitiesByClass(Entity.class, player.getBoundingBox().expand(16.0),
                entity -> entity.isAlive() && !entity.isSpectator());
        for (Entity entity : entities) {
            if (entity instanceof EndCrystalEntity crystal && !crystal.isRemoved()) {
                recentPlaced.remove(crystal.getBlockPos().down());
                recentPlaced.remove(crystal.getBlockPos());
            }
        }

        Plan explode = planExplosion(target, player, entities);
        Plan obsidian = !hasItem(player, Items.OBSIDIAN) ? Plan.none(Kind.PLACE_OBSIDIAN) : planObsidian(target, player, entities);
        Plan crystal = planCrystal(target, player, entities);
        Plan best = explode;
        if (crystal.score() > best.score()) best = crystal;
        if (obsidian.score() > best.score()) best = obsidian;
        if (mode.is("Default") && tunnel.get()) {
            Plan mine = planMine(target, player, entities);
            if (mine.score() > best.score()) best = mine;
        }
        if (obsidian.kind() == Kind.AWAITING) best = obsidian;

        boolean keep = false;
        if (plan != null && planTicks < 8) {
            if (plan.kind() == Kind.EXPLOSION) {
                keep = plan.entity() instanceof EndCrystalEntity current && current.isAlive() && !current.isRemoved()
                        && !attacked.containsKey(current.getId())
                        && !(antiPhantom.get() && recentlyAttackedPos(current.getBlockPos()))
                        && player.getEyePos().squaredDistanceTo(closestPoint(current)) <= 9.0;
            } else if (plan.kind() == Kind.PLACE_CRYSTAL) {
                BlockPos pos = plan.pos();
                keep = pos != null && isBase(pos) && mc.world.getBlockState(pos.up()).isAir() && !occupied(entities, pos.up());
            }
        }
        if (keep) {
            planTicks++;
        } else {
            planTicks = 0;
            plan = best;
        }

        if (plan == null || plan.kind() == Kind.AWAITING || plan.score() == 0.0) {
            drop();
            return;
        }
        acting = true;
        Vec3d aim = null;
        if (plan.kind() == Kind.EXPLOSION) {
            Entity entity = plan.entity();
            if (entity != null && entity.isAlive() && !entity.isRemoved()) {
                aim = plan.pos() != null && plan.side() != null ? facePoint(plan.pos(), plan.side()) : closestPoint(entity);
            }
        } else if (plan.pos() != null && plan.side() != null) {
            aim = facePoint(plan.pos(), plan.side());
        }
        if (aim != null) rotate(anglesTo(aim, player));
    }

    private PlayerEntity pickTarget(ClientPlayerEntity self) {
        List<Candidate> candidates = new ArrayList<>();
        Vec3d eyes = self.getEyePos();
        Vec3d look = direction(self.getYaw(), self.getPitch());
        for (PlayerEntity other : mc.world.getPlayers()) {
            if (other == self || !other.isAlive() || other.isSpectator() || other.isCreative()
                    || FriendStorage.isFriend(other.getName().getString())) continue;
            Vec3d closest = clamp(other.getBoundingBox(), eyes);
            if (eyes.distanceTo(closest) > 8.0) continue;
            float[] angles = anglesTo(closest, self);
            double dot = MathHelper.clamp(look.dotProduct(direction(angles[0], angles[1])), -1.0, 1.0);
            candidates.add(new Candidate(other, Math.toDegrees(Math.acos(dot))));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::angle));
        return candidates.isEmpty() ? null : candidates.get(0).player();
    }

    private Plan planExplosion(PlayerEntity target, ClientPlayerEntity self, List<Entity> entities) {
        EndCrystalEntity best = null;
        BlockPos bestPos = null;
        Direction bestSide = null;
        double bestScore = 0.0;
        for (Entity entity : entities) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive() || crystal.isRemoved()
                    || attacked.containsKey(crystal.getId())) continue;
            if (self.getEyePos().squaredDistanceTo(closestPoint(crystal)) > 9.0) continue;
            if (antiPhantom.get() && (recentlyAttackedPos(crystal.getBlockPos()) || crystal.age < 2)) continue;
            Vec3d center = Vec3d.ofCenter(crystal.getBlockPos());
            double damage = damage(center, target);
            double score = damage + 30.0;
            if (score <= bestScore || damage < minBreakDamage.get().doubleValue()) continue;
            if (selfTooDangerous(damage(center, self), self)) continue;
            BlockPos below = crystal.getBlockPos().down();
            float[] angles = anglesTo(facePoint(below, Direction.UP), self);
            BlockHitResult hit = blockHit(angles, below, 4.5);
            boolean throughBlock = hit != null && hit.getSide() == Direction.UP
                    && rayHits(angles, 3.0, crystal.getBoundingBox());
            bestScore = score;
            best = crystal;
            bestPos = throughBlock ? below : null;
            bestSide = throughBlock ? Direction.UP : null;
        }
        return best != null ? new Plan(bestPos, bestSide, bestScore, Kind.EXPLOSION, best) : Plan.none(Kind.EXPLOSION);
    }

    private Plan planObsidian(PlayerEntity target, ClientPlayerEntity self, List<Entity> entities) {
        BlockPos bestPos = null;
        Direction bestSide = null;
        double bestScore = 0.0;
        BlockPos origin = self.getBlockPos();
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!solid(cursor)) continue;
                    boolean usable = false;
                    for (Direction side : Direction.values()) {
                        BlockPos next = cursor.offset(side);
                        if (next.getY() < (int) target.getY() && mc.world.getBlockState(next).isAir()
                                && blocker(entities, next) != Blocker.PLAYER && blocker(entities, next.up()) != Blocker.PLAYER
                                && within(self, reachBox(next), 3.8)) {
                            usable = true;
                            break;
                        }
                    }
                    if (!usable) continue;
                    Direction side = bestSide(cursor.toImmutable(), self, true);
                    if (side == null) continue;
                    BlockPos place = cursor.offset(side);
                    if (place.getY() >= (int) target.getY() || !mc.world.getBlockState(place).isAir()) continue;
                    BlockPos crystalPos = place.up();
                    if (blocker(entities, place) == Blocker.PLAYER || blocker(entities, crystalPos) == Blocker.PLAYER
                            || !within(self, reachBox(place), 3.8)) continue;
                    double damage = damageObsidian(Vec3d.ofCenter(crystalPos), target, place);
                    double score = damage + 13.0;
                    if (score <= bestScore || damage < 1.5) continue;
                    if (selfTooDangerous(damageObsidian(Vec3d.ofCenter(crystalPos), self, place), self)) continue;
                    if (blocker(entities, crystalPos) == Blocker.ITEM) return Plan.none(Kind.AWAITING);
                    bestScore = score;
                    bestPos = cursor.toImmutable();
                    bestSide = side;
                }
            }
        }
        return new Plan(bestPos, bestSide, bestScore, Kind.PLACE_OBSIDIAN, null);
    }

    private Plan planCrystal(PlayerEntity target, ClientPlayerEntity self, List<Entity> entities) {
        BlockPos bestPos = null;
        Direction bestSide = null;
        double bestScore = 0.0;
        BlockPos origin = self.getBlockPos();
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (cursor.getY() >= (int) target.getY() || !isBase(cursor)) continue;
                    BlockPos above = cursor.up();
                    if (antiPhantom.get() && recentlyAttackedPos(above)) continue;
                    if (occupied(entities, above)) continue;
                    Long placed = recentPlaced.get(cursor);
                    if (placed == null) placed = recentPlaced.get(above);
                    if (placed != null) {
                        if (System.currentTimeMillis() - placed < 250L) continue;
                        recentPlaced.remove(cursor);
                        recentPlaced.remove(above);
                    }
                    if (!within(self, reachBox(above), 3.8)) continue;
                    Direction side = bestSide(cursor.toImmutable(), self, false);
                    if (side == null) continue;
                    float[] angles = anglesTo(facePoint(cursor, Direction.UP), self);
                    BlockHitResult hit = blockHit(angles, cursor, 4.5);
                    if (hit != null && hit.getSide() == Direction.UP) side = Direction.UP;
                    double damage = damage(Vec3d.ofCenter(above), target);
                    double score = damage + 19.0;
                    if (score <= bestScore || damage < 1.5) continue;
                    if (selfTooDangerous(damage(Vec3d.ofCenter(above), self), self)) continue;
                    bestScore = score;
                    bestPos = cursor.toImmutable();
                    bestSide = side;
                }
            }
        }
        return new Plan(bestPos, bestSide, bestScore, Kind.PLACE_CRYSTAL, null);
    }

    private Plan planMine(PlayerEntity target, ClientPlayerEntity self, List<Entity> entities) {
        BlockPos openPos = null;
        Direction openSide = null;
        double openScore = 0.0;
        BlockPos minePos = null;
        Direction mineSide = null;
        double mineScore = 0.0;
        BlockPos origin = self.getBlockPos();
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (cursor.getY() >= (int) target.getY() || !solid(cursor)) continue;
                    BlockPos above = cursor.up();
                    if (occupiedByNonItem(entities, above) || !within(self, reachBox(above), 3.8)) continue;
                    BlockPos base = cursor.toImmutable();
                    Direction side = bestSide(base, self, false);
                    if (side == null) continue;
                    BlockHitResult hit = blockHit(anglesTo(facePoint(base, side), self), base, 4.5);
                    if (hit == null || hit.getSide() != side) continue;
                    BlockState cover = mc.world.getBlockState(above);
                    if (!cover.isAir()) {
                        if (toolSlot(self, cover) == -1) continue;
                        BlockState under = mc.world.getBlockState(base);
                        if (!under.isOf(Blocks.OBSIDIAN) && toolSlot(self, under) == -1) continue;
                        double damage = damageRemoved(Vec3d.ofCenter(above), target, above);
                        double score = damage + 7.0;
                        if (score <= mineScore || damage < 1.5) continue;
                        if (selfTooDangerous(damageRemoved(Vec3d.ofCenter(above), self, above), self)) continue;
                        mineScore = score;
                        minePos = above.toImmutable();
                        mineSide = side;
                    } else if (toolSlot(self, mc.world.getBlockState(base)) != -1) {
                        double damage = damage(Vec3d.ofCenter(above), target);
                        double score = damage + 7.0;
                        if (score <= openScore || damage < 1.5) continue;
                        if (selfTooDangerous(damage(Vec3d.ofCenter(above), self), self)) continue;
                        openScore = score;
                        openPos = base;
                        openSide = side;
                    }
                }
            }
        }
        return mineScore > openScore ? new Plan(minePos, mineSide, mineScore, Kind.BREAK, null)
                : new Plan(openPos, openSide, openScore, Kind.BREAK, null);
    }

    // ------------------------------------------------------------------ actions (right before the movement packet)

    /** Called by ClientPlayerEntityMixin at the head of sendMovementPackets. */
    public static void onPreMotion() {
        CrystalAura module = INSTANCE;
        if (module != null && module.enable) module.act();
    }

    private void act() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || plan == null || !acting) return;
        if (plan.kind() == Kind.EXPLOSION) explode();
        else interact();
    }

    private void explode() {
        Entity entity = plan.entity();
        if (!(entity instanceof EndCrystalEntity) || !entity.isAlive() || entity.isRemoved()
                || attacked.containsKey(entity.getId())
                || (antiPhantom.get() && (recentlyAttackedPos(entity.getBlockPos()) || entity.age < 2))) {
            plan = null;
            planTicks = 0;
            return;
        }
        boolean aimed = rayHits(serverAngles(), 3.0, entity.getBoundingBox());
        if (antiPhantom.get() ? !aimed : !(freeRotation() || aimed)) return;
        long now = System.currentTimeMillis();
        if (now - lastAttack < delay.get().longValue()) return;
        attacked.put(entity.getId(), now);
        attackedPos.put(entity.getBlockPos().toImmutable(), now);
        recentPlaced.remove(entity.getBlockPos().down());
        recentPlaced.remove(entity.getBlockPos());
        mc.interactionManager.attackEntity(mc.player, entity);
        mc.player.swingHand(Hand.MAIN_HAND);
        lastAttack = now;
        // Anti-phantom: don't discard the crystal locally — if the server rejected the
        // hit, a client-side discard desyncs and the next place/attack flags as phantom.
        // The server removal packet cleans the entity up a tick later instead.
        if (!antiPhantom.get()) entity.discard();
        plan = null;
        planTicks = 0;
    }

    private void interact() {
        BlockPos pos = plan.pos();
        Direction side = plan.side();
        if (pos == null || side == null) {
            drop();
            return;
        }
        BlockHitResult hit = blockHit(serverAngles(), pos, 4.5);
        boolean ready = hit != null;
        // Anti-phantom: never fabricate a hit the crosshair isn't actually on — the server
        // rejects those placements and repeated tries flag.
        if (freeRotation() && hit == null && !antiPhantom.get()) {
            ready = true;
            hit = new BlockHitResult(facePoint(pos, side), side, pos, false);
        }
        if (!ready) return;
        if (plan.kind() == Kind.BREAK) mine(pos, side);
        else place(pos, hit);
        plan = null;
        planTicks = 0;
    }

    private void mine(BlockPos pos, Direction side) {
        BlockState state = mc.world.getBlockState(pos);
        if (state.isAir()) {
            mc.interactionManager.cancelBlockBreaking();
            drop();
            return;
        }
        int slot = toolSlot(mc.player, state);
        if (slot == -1) {
            drop();
            return;
        }
        hold(slot);
        mc.interactionManager.attackBlock(pos, side);
        mc.player.swingHand(Hand.MAIN_HAND);
        if (!mc.world.getBlockState(pos).isAir() && mc.interactionManager.updateBlockBreakingProgress(pos, side)) {
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        flash(pos, 0.8F, 0.1F, 0.1F);
    }

    private void place(BlockPos pos, BlockHitResult hit) {
        boolean crystal = plan.kind() == Kind.PLACE_CRYSTAL;
        Item item = crystal ? Items.END_CRYSTAL : Items.OBSIDIAN;
        Hand hand = Hand.MAIN_HAND;
        if (mc.player.getOffHandStack().isOf(item)) {
            hand = Hand.OFF_HAND;
        } else if (!mc.player.getMainHandStack().isOf(item)) {
            int slot = hotbarSlot(mc.player, item);
            if (slot == -1) return;
            hold(slot);
        }
        mc.interactionManager.interactBlock(mc.player, hand, hit);
        mc.player.swingHand(hand);
        if (crystal) {
            long now = System.currentTimeMillis();
            recentPlaced.put(pos.toImmutable(), now);
            recentPlaced.put(pos.up().toImmutable(), now);
        }
        flash(crystal ? pos.up() : pos.offset(hit.getSide()), 0.2F, 0.8F, 1.0F);
    }

    private void hold(int slot) {
        if (previousSlot == -1) previousSlot = mc.player.getInventory().getSelectedSlot();
        holdTicks = 3;
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            mc.player.getInventory().setSelectedSlot(slot);
            syncSlot();
        }
    }

    // ------------------------------------------------------------------ rotation

    private boolean freeRotation() {
        return rotation.is("Vanilla") || rotation.is("Без ротации");
    }

    private float[] serverAngles() {
        return hasSilent ? new float[]{silentYaw, silentPitch} : new float[]{mc.player.getYaw(), mc.player.getPitch()};
    }

    private void rotate(float[] angles) {
        if (rotation.is("ReallyWorld")) smoothRotate(angles[0], angles[1], 0.65F, true);
        else if (rotation.is("Плавная")) smoothRotate(angles[0], angles[1], rotationSpeed.get().floatValue(), false);
        else if (rotation.is("Vanilla")) send(angles[0], angles[1]);
    }

    private void smoothRotate(float yaw, float pitch, float speed, boolean noise) {
        if (!smoothStarted) {
            smoothYaw = mc.player.getYaw();
            smoothPitch = mc.player.getPitch();
            smoothStarted = true;
        }
        float yawDelta = MathHelper.wrapDegrees(yaw - smoothYaw);
        float pitchDelta = pitch - smoothPitch;
        float length = (float) Math.hypot(yawDelta, pitchDelta);
        if (length > 0.001F) {
            // Matrix/Grim aim-safe cap: at most ~32 degrees per tick in ReallyWorld mode
            // (speed 0.65) instead of ~48, no snap turns.
            float step = MathHelper.clamp(length * speed * 0.8F + 2.5F, 2.5F, 18.0F + 22.0F * speed);
            step = Math.min(step, length);
            smoothYaw = MathHelper.wrapDegrees(smoothYaw + yawDelta / length * step);
            smoothPitch = MathHelper.clamp(smoothPitch + pitchDelta / length * step, -90.0F, 90.0F);
        }
        if (noise) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            noiseYaw += ((float) random.nextDouble(-0.35, 0.35) - noiseYaw) * 0.15F;
            noisePitch += ((float) random.nextDouble(-0.25, 0.25) - noisePitch) * 0.15F;
        } else {
            noiseYaw = noisePitch = 0.0F;
        }
        send(smoothYaw + noiseYaw, MathHelper.clamp(smoothPitch + noisePitch, -90.0F, 90.0F));
    }

    private void send(float yaw, float pitch) {
        hasSilent = true;
        silentYaw = MathHelper.wrapDegrees(yaw);
        silentPitch = pitch;
        NEWAngle current = NEWAngleConnection.INSTANCE.getRotation();
        float continuous = current.getYaw() + MathHelper.wrapDegrees(silentYaw - current.getYaw());
        NEWAngleConnection.INSTANCE.rotateTo(new NEWAngle(continuous, silentPitch), 5,
                new NEWAngleConfig(smooth, true, true), NEWTaskPriority.MODULE_OVERRIDE, this);
        rotating = true;
    }

    /** Walking keeps the camera direction while the server sees movement matching the silent yaw. */
    @EventInit(6)
    public void onInput(EventInput event) {
        if (!rotating || !hasSilent || mc.player == null) return;
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) return;
        float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
        boolean[] keys = NEWTargetFollow.keys(heading, NEWAngleConnection.INSTANCE.getRotation().getYaw());
        event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
        event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
    }

    // ------------------------------------------------------------------ geometry

    private Direction bestSide(BlockPos pos, ClientPlayerEntity self, boolean needAir) {
        Direction best = null;
        double value = needAir ? 0.0 : Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.offset(side);
            if (needAir && !mc.world.getBlockState(next).isAir()) continue;
            Vec3d point = facePoint(pos, side);
            if (blockHit(anglesTo(point, self), pos, 4.5) == null) continue;
            if (needAir) {
                double damage = damageObsidian(Vec3d.ofCenter(next.up()), self, next);
                if (damage > value) {
                    value = damage;
                    best = side;
                }
            } else {
                double distance = self.getEyePos().squaredDistanceTo(point);
                if (distance < value) {
                    value = distance;
                    best = side;
                }
            }
        }
        return best;
    }

    private static Box reachBox(BlockPos pos) {
        return new Box(pos.getX() - 0.5, pos.getY(), pos.getZ() - 0.5, pos.getX() + 2.0, pos.getY() + 1.5, pos.getZ() + 1.5);
    }

    private boolean solid(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(mc.world, pos).isEmpty();
    }

    private boolean isBase(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    private Blocker blocker(List<Entity> entities, BlockPos pos) {
        Box box = new Box(pos.getX(), pos.getY() - 0.2, pos.getZ(), pos.getX() + 1.0, pos.getY() + 2.2, pos.getZ() + 1.0);
        for (Entity entity : entities) {
            if (entity instanceof ItemEntity && !entity.isOnGround() && entity.getBoundingBox().intersects(box)) return Blocker.ITEM;
            if ((entity instanceof PlayerEntity || entity instanceof EndCrystalEntity) && intersects(pos, entity)) return Blocker.PLAYER;
        }
        return Blocker.NONE;
    }

    private static boolean occupied(List<Entity> entities, BlockPos pos) {
        for (Entity entity : entities) {
            if (intersects(pos, entity)) return true;
        }
        return false;
    }

    private static boolean occupiedByNonItem(List<Entity> entities, BlockPos pos) {
        for (Entity entity : entities) {
            if (!(entity instanceof ItemEntity) && intersects(pos, entity)) return true;
        }
        return false;
    }

    private static boolean intersects(BlockPos pos, Entity entity) {
        return entity.getBoundingBox().intersects(new Box(pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1.0, pos.getY() + 2.0, pos.getZ() + 1.0));
    }

    private static boolean hasItem(PlayerEntity player, Item item) {
        return player.getOffHandStack().isOf(item) || player.getMainHandStack().isOf(item) || hotbarSlot(player, item) != -1;
    }

    private static int hotbarSlot(PlayerEntity player, Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }

    private static int toolSlot(PlayerEntity player, BlockState state) {
        int best = -1;
        float speed = 1.0F;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            float candidate = stack.getMiningSpeedMultiplier(state);
            if (candidate > speed) {
                speed = candidate;
                best = slot;
            }
        }
        return best;
    }

    /** Anti-suicide gate: predicted self damage above the cap, or lethal even under it. */
    private boolean selfTooDangerous(float damage, PlayerEntity self) {
        if (!antiSuicide.get()) return damage > 36.0F;
        if (damage > maxSelfDamage.get().floatValue()) return true;
        return damage >= self.getHealth() + self.getAbsorptionAmount();
    }

    private boolean recentlyAttackedPos(BlockPos pos) {
        Long at = attackedPos.get(pos);
        return at != null && System.currentTimeMillis() - at < 700L;
    }

    private float damage(Vec3d pos, PlayerEntity player) {
        return damageCache.computeIfAbsent(new DamageKey(pos, player.getId(), null, 0), key -> CrystalDamage.damage(pos, player));
    }

    private float damageObsidian(Vec3d pos, PlayerEntity player, BlockPos block) {
        BlockPos fixed = block.toImmutable();
        return damageCache.computeIfAbsent(new DamageKey(pos, player.getId(), fixed, 2),
                key -> CrystalDamage.withObsidian(pos, player, fixed));
    }

    private float damageRemoved(Vec3d pos, PlayerEntity player, BlockPos block) {
        BlockPos fixed = block.toImmutable();
        return damageCache.computeIfAbsent(new DamageKey(pos, player.getId(), fixed, 3),
                key -> CrystalDamage.withoutBlock(pos, player, fixed));
    }

    private static boolean within(PlayerEntity player, Box box, double distance) {
        return player.getEyePos().squaredDistanceTo(clamp(box, player.getEyePos())) <= distance * distance;
    }

    private static Vec3d clamp(Box box, Vec3d point) {
        return new Vec3d(MathHelper.clamp(point.x, box.minX, box.maxX), MathHelper.clamp(point.y, box.minY, box.maxY),
                MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    private static Vec3d facePoint(BlockPos pos, Direction side) {
        return new Vec3d(pos.getX() + 0.5 + side.getOffsetX() * 0.5, pos.getY() + 0.5 + side.getOffsetY() * 0.5,
                pos.getZ() + 0.5 + side.getOffsetZ() * 0.5);
    }

    private static float[] anglesTo(Vec3d point, PlayerEntity player) {
        double x = point.x - player.getX();
        double y = point.y - player.getEyeY();
        double z = point.z - player.getZ();
        return new float[]{(float) Math.toDegrees(Math.atan2(z, x)) - 90.0F,
                (float) -Math.toDegrees(Math.atan2(y, Math.sqrt(x * x + z * z)))};
    }

    private static Vec3d direction(float yaw, float pitch) {
        return Vec3d.fromPolar(pitch, yaw);
    }

    private Vec3d closestPoint(Entity entity) {
        Box box = entity.getBoundingBox();
        return clamp(new Box(box.minX, box.minY + 0.05, box.minZ, box.maxX, box.maxY - 0.05, box.maxZ), mc.player.getEyePos());
    }

    private BlockHitResult blockHit(float[] angles, BlockPos pos, double range) {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d end = eyes.add(direction(angles[0], angles[1]).multiply(range));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eyes, end, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        return hit != null && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }

    private boolean rayHits(float[] angles, double range, Box box) {
        Vec3d eyes = mc.player.getEyePos();
        return box.raycast(eyes, eyes.add(direction(angles[0], angles[1]).multiply(range))).isPresent();
    }

    // ------------------------------------------------------------------ render

    private void flash(BlockPos pos, float r, float g, float b) {
        for (Flash flash : flashes) {
            if (flash.pos().equals(pos)) return;
        }
        flashes.add(new Flash(pos.toImmutable(), r, g, b, System.currentTimeMillis()));
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!render.get() || mc.player == null || flashes.isEmpty()) return;
        long now = System.currentTimeMillis();
        flashes.removeIf(flash -> now - flash.time() > 300L);
        for (Flash flash : flashes) {
            float fade = MathHelper.clamp(1.0F - (now - flash.time()) / 300.0F, 0.0F, 1.0F);
            float strength = fade * fade * fade;
            if (strength <= 0.01F) continue;
            int argb = (int) (strength * 0.35F * 255.0F) << 24 | (int) (flash.r() * 255.0F) << 16
                    | (int) (flash.g() * 255.0F) << 8 | (int) (flash.b() * 255.0F);
            ZWorldRender.queue(new Box(flash.pos()), argb);
        }
        ZWorldRender.flush(event);
    }
}
