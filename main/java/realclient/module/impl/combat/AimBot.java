package realclient.module.impl.combat;

import java.util.ArrayDeque;
import java.util.Deque;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.TridentItem;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.player.EventInput;
import realclient.event.render.EventScreen;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConfig;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.combat.newreleon.aura.NEWTargetFollow;
import realclient.module.impl.combat.newreleon.aura.rotations.NEWSmoothAngle;
import realclient.module.impl.combat.newreleon.aura.util.NEWTaskPriority;
import realclient.module.impl.visuals.custompet.CustomPetEntity;
import realclient.utils.friends.FriendStorage;
import realclient.utils.silentrot.combat.TargetHitRadius;
import realclient.utils.render.BorderRadius;
import realclient.zenith.event.ZClientTickEvent;

/**
 * Own projectile aim: the silent rotation is the aura's "Smooth" one (straight onto the point in mouse steps)
 * with movement correction, and the movement keys are re-picked relative to it, so walking keeps the camera
 * direction while the server sees movement that matches the sent rotation (no flags while strafing with a bow).
 */
@IModule(name = "AimBot", description = "Наводит лук, арбалет и трезубец с упреждением", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class AimBot extends Module {
    public static AimBot INSTANCE;

    private final SliderSetting fov = new SliderSetting("FOV", 90.0, 5.0, 180.0, 5.0);
    private final BooleanSetting showFov = new BooleanSetting("Отображать FOV", false);
    private final SliderSetting range = new SliderSetting("Дистанция", 64.0, 8.0, 128.0, 1.0);
    private final MultiBooleanSetting targets = new MultiBooleanSetting("Цели",
            new BooleanSetting("Игроки", true),
            new BooleanSetting("Друзья", false),
            new BooleanSetting("Голые", true),
            new BooleanSetting("Животные", false),
            new BooleanSetting("Мобы", false));
    private final BooleanSetting predict = new BooleanSetting("Предикт", true);
    private final ModeSetting predictionMode = (ModeSetting) new ModeSetting("Тип предикта", "Client", "Client", "Custom")
            .hidden(() -> !this.predict.get());
    private final SliderSetting customPrediction = (SliderSetting) new SliderSetting("Свой предикт (тики)", 2.0, 0.0, 10.0, 0.5)
            .hidden(() -> !this.predict.get() || !this.predictionMode.is("Custom"));
    private final BooleanSetting autoShoot = new BooleanSetting("Автовыстрел лука", true);
    private final SliderSetting shotCharge = (SliderSetting) new SliderSetting("Заряд выстрела", 20.0, 5.0, 20.0, 1.0)
            .hidden(() -> !this.autoShoot.get());
    private final BooleanSetting crossbowMode = new BooleanSetting("Crossbow Mode", true)
            .description("Арбалет заряжается и стреляет сам: зажимать ПКМ не нужно, прицеливание работает всегда");
    private final SliderSetting maxTurnSpeed = new SliderSetting("Макс. скорость поворота", 14.0, 3.0, 90.0, 1.0);

    private final NEWSmoothAngle smooth = new NEWSmoothAngle();
    private final Deque<Vec3d> targetPath = new ArrayDeque<>();
    private LivingEntity target;
    private NEWAngle aim;
    private boolean rotating;

    public AimBot() {
        INSTANCE = this;
        this.displayName = "AimBot";
        maxTurnSpeed.description = "Ограничивает угол поворота за тик: резкие снапы — главная причина флагов античита";
        addSettings(new Setting[]{fov, showFov, range, targets, predict, predictionMode, customPrediction, autoShoot, shotCharge, crossbowMode, maxTurnSpeed});
    }

    /** Projectile speed of what the player is about to shoot, or 0. */
    private float launchSpeed(ClientPlayerEntity player) {
        if (player.isUsingItem()) {
            ItemStack active = player.getActiveItem();
            if (active.getItem() instanceof BowItem) {
                // aim with the speed the shot will have: full charge (or the chosen one) when auto shooting
                int ticks = autoShoot.get() ? Math.max(player.getItemUseTime(), shotCharge.get().intValue())
                        : Math.max(3, player.getItemUseTime());
                return BowItem.getPullProgress(ticks) * 3.0F;
            }
            if (active.getItem() instanceof TridentItem) return 2.5F;
            // Crossbow Mode: aim while the crossbow is still charging.
            if (active.getItem() instanceof CrossbowItem && crossbowMode.get()) return 3.15F;
        }
        if (charged(player.getMainHandStack()) || charged(player.getOffHandStack())) return 3.15F;
        // Crossbow Mode: an unloaded crossbow in hand also engages (charging starts on target).
        if (crossbowMode.get() && crossbowHand(player) != null) return 3.15F;
        return 0.0F;
    }

    private static Hand crossbowHand(ClientPlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof CrossbowItem) return Hand.MAIN_HAND;
        if (player.getOffHandStack().getItem() instanceof CrossbowItem) return Hand.OFF_HAND;
        return null;
    }

    private static boolean charged(ItemStack stack) {
        return stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    @EventInit
    public void onTick(ZClientTickEvent event) {
        ClientPlayerEntity player = mc.player;
        float speed = player == null || mc.world == null || !player.isAlive() || mc.currentScreen != null
                ? 0.0F : launchSpeed(player);
        if (speed <= 0.1F) {
            stop();
            return;
        }
        LivingEntity next = pickTarget(player);
        if (next == null) {
            stop();
            return;
        }
        if (next != target) targetPath.clear();
        target = next;
        targetPath.addLast(target.getEntityPos());
        while (targetPath.size() > 5) targetPath.removeFirst();

        NEWAngle solution = solve(player, speed);
        if (solution == null) {
            stop();
            return;
        }
        aim = solution;

        // The release packet leaves before this tick's look packet, so the arrow uses the angle the server
        // already has: shoot only once that one is on the solution.
        if (autoShoot.get() && player.isUsingItem() && player.getActiveItem().getItem() instanceof BowItem
                && player.getItemUseTime() >= Math.max(shotCharge.get().intValue(), 3)) {
            if (serverOnAim(player) && mc.interactionManager != null) {
                mc.interactionManager.stopUsingItem(player);
            }
        }

        // Crossbow Mode: charge and fire by itself, no RMB holding needed. A loaded crossbow fires
        // on use; while charging, the release happens once loaded and the server angle is on the aim.
        if (crossbowMode.get() && mc.interactionManager != null) {
            Hand hand = crossbowHand(player);
            if (hand != null) {
                ItemStack held = hand == Hand.MAIN_HAND ? player.getMainHandStack() : player.getOffHandStack();
                if (!player.isUsingItem()) {
                    if (CrossbowItem.isCharged(held)) {
                        if (serverOnAim(player)) {
                            mc.interactionManager.interactItem(player, hand);
                            player.swingHand(hand);
                        }
                    } else {
                        mc.interactionManager.interactItem(player, hand);
                    }
                } else if (player.getActiveHand() == hand
                        && player.getActiveItem().getItem() instanceof CrossbowItem
                        && CrossbowItem.isCharged(player.getActiveItem()) && serverOnAim(player)) {
                    mc.interactionManager.stopUsingItem(player);
                }
            }
        }

        // Cap the per-tick turn toward the solution AND smooth the yaw: a hard clamp alone
        // still snaps on the tick it engages. Ease toward the solution over a few ticks.
        NEWAngle serverNow = NEWAngleConnection.INSTANCE.getRotation();
        if (serverNow != null) {
            float maxStep = maxTurnSpeed.get().floatValue();
            float dyaw = MathHelper.clamp(MathHelper.wrapDegrees(aim.getYaw() - serverNow.getYaw()), -maxStep, maxStep);
            float dpitch = MathHelper.clamp(aim.getPitch() - serverNow.getPitch(), -maxStep, maxStep);
            float smoothYaw = serverNow.getYaw() + dyaw * 0.55F;
            float smoothPitch = serverNow.getPitch() + dpitch * 0.7F;
            aim = new NEWAngle(smoothYaw, smoothPitch);
        }
        NEWAngleConnection.INSTANCE.rotateTo(aim, 1, new NEWAngleConfig(smooth, true, true),
                NEWTaskPriority.MODULE_OVERRIDE, this);
        rotating = true;
    }

    /** Whether the angle the server already has is on the computed solution (within tolerance). */
    private boolean serverOnAim(ClientPlayerEntity player) {
        NEWAngle server = NEWAngleConnection.INSTANCE.getServerAngle();
        if (server == null || aim == null || target == null) return false;
        double distance = Math.max(1.0, player.distanceTo(target));
        double tolerance = Math.toDegrees(Math.atan2(0.35, distance)) + 0.2;
        return Math.abs(MathHelper.wrapDegrees(server.getYaw() - aim.getYaw())) <= tolerance
                && Math.abs(server.getPitch() - aim.getPitch()) <= tolerance;
    }

    private NEWAngle solve(ClientPlayerEntity player, float speed) {
        Vec3d eyes = player.getEyePos().add(0.0, -0.1, 0.0);
        Vec3d velocity = Vec3d.ZERO;
        if (predict.get() && targetPath.size() > 1) {
            Vec3d delta = targetPath.getLast().subtract(targetPath.getFirst()).multiply(1.0 / (targetPath.size() - 1));
            velocity = new Vec3d(delta.x, target.isOnGround() ? 0.0 : delta.y, delta.z);
        }
        // Client keeps the ping-based lead; Custom lets the player pick the lead in ticks.
        double lead = 0.0;
        if (predict.get()) {
            if (predictionMode.is("Custom")) {
                double custom = customPrediction.get();
                lead = Double.isFinite(custom) ? MathHelper.clamp(custom, 0.0, 10.0) : 0.0;
            } else {
                lead = latencyTicks();
            }
        }
        Vec3d own = player.getVelocity();
        Vec3d inherited = new Vec3d(own.x, player.isOnGround() ? 0.0 : own.y, own.z);
        Vec3d base = target.getEntityPos().add(0.0, target.getHeight() * 0.65, 0.0);

        double ticks = base.distanceTo(eyes) / speed;
        ProjectileAim.Shot shot = null;
        float yaw = 0.0F;
        for (int i = 0; i < 4; i++) {
            // vertical prediction is limited: a jumping target does not keep rising for the whole flight
            double vertical = Math.max(-6.0, Math.min(6.0, velocity.y * Math.min(ticks + lead, 8.0)));
            Vec3d point = base.add(velocity.x * (ticks + lead), vertical, velocity.z * (ticks + lead))
                    .subtract(inherited.multiply(ProjectileAim.inheritedTravel(ticks)));
            double dx = point.x - eyes.x;
            double dz = point.z - eyes.z;
            shot = ProjectileAim.solve(speed, Math.hypot(dx, dz), point.y - eyes.y);
            if (shot == null) return null;
            yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
            ticks = shot.ticks();
        }
        NEWAngle current = NEWAngleConnection.INSTANCE.getRotation();
        float continuousYaw = current.getYaw() + MathHelper.wrapDegrees(yaw - current.getYaw());
        return new NEWAngle(continuousYaw, MathHelper.clamp(shot.pitch(), -90.0F, 90.0F));
    }

    private int latencyTicks() {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry == null ? 0 : Math.min(6, Math.max(0, entry.getLatency()) / 50);
    }

    /** Walking keeps the camera direction: the keys are chosen relative to the sent (silent) yaw. */
    @EventInit(6)
    public void onInput(EventInput event) {
        if (!rotating || mc.player == null) return;
        float forward = event.getForward();
        float strafe = event.getStrafe();
        if (forward == 0.0F && strafe == 0.0F) return;
        float heading = mc.player.getYaw() - (float) Math.toDegrees(Math.atan2(strafe, forward));
        boolean[] keys = NEWTargetFollow.keys(heading, NEWAngleConnection.INSTANCE.getRotation().getYaw());
        event.setForward((keys[0] ? 1.0F : 0.0F) - (keys[1] ? 1.0F : 0.0F));
        event.setStrafe((keys[2] ? 1.0F : 0.0F) - (keys[3] ? 1.0F : 0.0F));
    }

    private LivingEntity pickTarget(ClientPlayerEntity player) {
        if (target != null && isValid(player, target)) return target;
        LivingEntity best = null;
        double bestAngle = Double.MAX_VALUE;
        Vec3d look = Vec3d.fromPolar(player.getPitch(), player.getYaw());
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || !isValid(player, living)) continue;
            Vec3d to = living.getBoundingBox().getCenter().subtract(player.getEyePos()).normalize();
            double angle = Math.acos(MathHelper.clamp(look.dotProduct(to), -1.0, 1.0));
            if (angle < bestAngle) {
                bestAngle = angle;
                best = living;
            }
        }
        return best;
    }

    private boolean isValid(ClientPlayerEntity player, LivingEntity entity) {
        if (entity == player || entity.getEntityWorld() != mc.world || entity.isRemoved() || !entity.isAlive()
                || !entity.isAttackable() || entity.isSpectator() || entity instanceof ArmorStandEntity
                || entity instanceof CustomPetEntity) return false;
        if (entity instanceof PlayerEntity other) {
            if (!targets.get("Игроки")) return false;
            if (!targets.get("Друзья") && FriendStorage.isFriend(other.getGameProfile().name())) return false;
            if (!targets.get("Голые") && other.getArmor() == 0) return false;
        } else if (!targets.get(entity instanceof AnimalEntity ? "Животные" : "Мобы")) {
            return false;
        }
        return player.squaredDistanceTo(entity) <= range.get() * range.get() && player.canSee(entity)
                && TargetHitRadius.contains(Vec3d.fromPolar(player.getPitch(), player.getYaw()),
                entity.getBoundingBox().getCenter().subtract(player.getEyePos()), fov.get());
    }

    private void stop() {
        if (rotating) {
            NEWAngleConnection.INSTANCE.startReturning();
            rotating = false;
        }
        target = null;
        aim = null;
        targetPath.clear();
    }

    public static boolean controlsRotation() {
        AimBot module = INSTANCE;
        return module != null && module.enable && module.rotating;
    }

    public LivingEntity getTarget() {
        return enable && rotating ? target : null;
    }

    public LivingEntity getCurrentTarget() {
        return getTarget();
    }

    @EventInit
    public void onRender2D(EventScreen event) {
        if (!showFov.get() || mc.player == null || mc.currentScreen != null
                || mc.options.getPerspective() != Perspective.FIRST_PERSON) return;
        float width = event.viewportWidth();
        float height = event.viewportHeight();
        double radius = TargetHitRadius.radius(fov.get(), mc.options.getFov().getValue(), height);
        if (!Double.isFinite(radius) || radius > Math.hypot(width, height) * 0.5) return;
        float r = (float) radius;
        event.renderer().drawSquircleOutline(width * 0.5F - r, height * 0.5F - r, r * 2.0F, r * 2.0F, 1.0F,
                BorderRadius.all(r), 0x80FFFFFF, Math.max(1.0F, (float) mc.getWindow().getScaleFactor()));
    }

    @EventInit
    public void onWorldChange(EventChangeWorld event) {
        rotating = false;
        stop();
    }

    @Override
    public void onDisable() {
        // Do not leave a crossbow charge hanging after Crossbow Mode started it.
        if (mc.player != null && mc.player.isUsingItem()
                && mc.player.getActiveItem().getItem() instanceof CrossbowItem
                && mc.interactionManager != null) {
            mc.interactionManager.stopUsingItem(mc.player);
        }
        stop();
        super.onDisable();
    }
}
