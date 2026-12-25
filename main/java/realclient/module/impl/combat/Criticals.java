package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CommonPongC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.combat.aura.AttackAura;
import realclient.module.impl.combat.aura.crit.CritEngine;
import realclient.utils.TimerManager;
import realclient.utils.network.NetworkUtils;
import realclient.utils.silentrot.combat.MovementPacketBatch;
import realclient.utils.silentrot.combat.ServerTickClock;

/**
 * Criticals — порт CriticalsModule из Silent: криты в паутине и при эффекте «Плавное падение» (удары и pong-пакеты
 * задерживаются до конца клиентского тика, чтобы сервер увидел падение), опциональное «ускорение» таймера (Boost).
 */
@IModule(name = "Criticals", description = "Lands critical hits without needing to jump", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public class Criticals extends Module {
   private static final double ACCELERATION_MIN_Y = -0.15;
   private static final double ACCELERATION_MAX_Y = -0.085;
   private static final double POSITION_OFFSET = 1.0E-9;
   private static final float ACCELERATION_RANGE = 2.5F;
   private static final float ACCELERATION_TIMER = 0.6F;

   private int clientTick;
   private boolean movementSentThisTick;
   private boolean sendingSyntheticMovement;
   private double lastSentMovementY = Double.NaN;
   private int lastSentMovementTick = Integer.MIN_VALUE;
   private boolean timerActive;

   // Dimasik CriticalsModule settings (verbatim): MultiSelectSetting -> ListSetting,
   // hidden-when-disabled BooleanSetting kept visible only when its condition selects.
   public final ListSetting rabotatEsli = new ListSetting("Work If",
      "In Cobweb", "With Slow Falling", "With Levitation", "With Jump Boost", "In Water");
   public final BooleanSetting uskorenieUdarov = new BooleanSetting("Hit Acceleration", false)
      .hidden(() -> !this.rabotatEsli.isSelected("With Slow Falling"));
   /** Compat shims for pre-port callers (mode/boost names retained). */
   public final ModeSetting mode = new ModeSetting("Mode", "ReallyWorld", "ReallyWorld");
   private final BooleanSetting boost = this.uskorenieUdarov;

   private final MovementPacketBatch<Packet<?>> packetState = new MovementPacketBatch<>();

   public Criticals() {
      this.rabotatEsli.selected = new java.util.ArrayList<>(java.util.List.of(
         "In Cobweb", "With Slow Falling", "With Levitation", "With Jump Boost", "In Water"));
      this.mode.hidden(() -> true);
      this.addSettings(new Setting[]{this.rabotatEsli, this.uskorenieUdarov, this.mode});
   }

   public static Criticals getInstance() {
      return realclient.RealClient.get == null || realclient.RealClient.get.manager == null
         ? null : realclient.RealClient.get.manager.get(Criticals.class);
   }

   private static Criticals enabled() {
      Criticals module = getInstance();
      return module != null && module.enable ? module : null;
   }

   public static boolean isInWeb(ClientPlayerEntity player) {
      return player != null && player.getEntityWorld() != null && isInsideCobweb(player);
   }

   public static void onAttackPreStatic(Entity entity) {
      Criticals enabled = enabled();
      if (enabled != null) {
         enabled.onAttackPre(entity);
      }
   }

   private static void ensureCriticalFallDistance(ClientPlayerEntity player) {
      if (player.fallDistance <= 0.0) {
         player.fallDistance = 0.001F;
      }
   }

   /** Скорость таймера для «Ускорение ударов» (0.6 в окне падения около цели), либо NaN. */
   public float timerSpeedOverride() {
      if (this.enable
         && mc.player != null
         && !mc.player.isGliding()
         && !mc.player.isTouchingWater()
         && !mc.player.isInLava()
         && this.uskorenieUdarov.get()
         && this.rabotatEsli.isSelected("With Slow Falling")
         && this.usesSlowFallingMode(mc.player)
         && mc.player.hasStatusEffect(StatusEffects.SLOW_FALLING)
         && !mc.player.isOnGround()) {
         LivingEntity entity = AttackAura.target;
         if (entity != null && !(entity.distanceTo(mc.player) > ACCELERATION_RANGE)) {
            double y = mc.player.getVelocity().y;
            return y <= ACCELERATION_MAX_Y && y >= ACCELERATION_MIN_Y ? ACCELERATION_TIMER : Float.NaN;
         }
      }
      return Float.NaN;
   }

   public static boolean criticalWindow(ClientPlayerEntity player) {
      Criticals enabled = enabled();
      if (enabled == null || player == null || !validAttackEnvironment(player) || player.isOnGround() || player.isSprinting()) {
         return false;
      }
      boolean falling = player.getVelocity().y < -1.0E-4 || player.getY() < player.lastY - 1.0E-4;
      return enabled.usesSlowFallingMode(player) && player.hasStatusEffect(StatusEffects.SLOW_FALLING)
         ? player.fallDistance > 0.0 && falling
         : falling && player.fallDistance > 0.0;
   }

   @Override
   public void onDisable() {
      this.flushDeferredPackets();
      this.resetPacketState();
      this.sendingSyntheticMovement = false;
      this.movementSentThisTick = false;
      this.releaseTimer();
      super.onDisable();
   }

   @Override
   public void onEnable() {
      this.resetPacketState();
      this.sendingSyntheticMovement = false;
      this.movementSentThisTick = false;
      super.onEnable();
   }

   private void sendSilent(Packet<?> packet) {
      NetworkUtils.sendSilentPacket(packet);
   }

   private void sendSyntheticMovement(Packet<?> packet) {
      if (!this.sendingSyntheticMovement) {
         this.sendingSyntheticMovement = true;
         try {
            this.sendSilent(packet);
         } finally {
            this.sendingSyntheticMovement = false;
         }
      }
   }

   private void flushDeferredPackets() {
      this.packetState.flush(this::sendSilent);
   }

   public void onAttackPre(Entity entity) {
      if (!this.enable || !(entity instanceof LivingEntity)) {
         return;
      }
      ClientPlayerEntity player = mc.player;
      if (player == null || mc.world == null || player.networkHandler == null
         || !player.networkHandler.getConnection().isOpen() || player.isGliding()) {
         return;
      }
      // Packet crit: a synthetic tiny downward step makes the server register a
      // fall (fallDistance > 0, airborne) right before the attack packet, which
      // is exactly what vanilla requires for a critical hit. Works in cobweb,
      // under levitation and with jump boost (rising states with no fall).
      boolean fakeFall = (this.rabotatEsli.isSelected("In Cobweb") && isInsideCobweb(player))
         || (this.rabotatEsli.isSelected("With Levitation") && player.hasStatusEffect(StatusEffects.LEVITATION))
         || (this.rabotatEsli.isSelected("With Jump Boost") && player.hasStatusEffect(StatusEffects.JUMP_BOOST));
      if (fakeFall) {
         this.sendSyntheticMovement(new PlayerMoveC2SPacket.PositionAndOnGround(
            player.getX(), player.getY() - POSITION_OFFSET, player.getZ(), false, player.horizontalCollision));
         ensureCriticalFallDistance(player);
      } else if (this.rabotatEsli.isSelected("In Water") && player.isTouchingWater()) {
         // In water the server also requires !touchingWater: step the server-side
         // position just above the surface for the attack packet.
         this.sendSyntheticMovement(new PlayerMoveC2SPacket.PositionAndOnGround(
            player.getX(), this.waterExitY(player), player.getZ(), false, player.horizontalCollision));
         ensureCriticalFallDistance(player);
      }
   }

   /** First Y above the player (within 1.5 blocks) whose feet are out of water, else +0.5. */
   private double waterExitY(ClientPlayerEntity player) {
      double y = player.getY();
      for (double dy = 0.1; dy <= 1.5; dy += 0.1) {
         double ty = y + dy;
         BlockPos feet = BlockPos.ofFloored(player.getX(), ty + 0.1, player.getZ());
         if (!mc.world.getFluidState(feet).isIn(FluidTags.WATER)) {
            return ty;
         }
      }
      return y + 0.5;
   }

   public boolean usesSlowFallingMode(PlayerEntity player) {
      return this.enable && player != null && player.hasStatusEffect(StatusEffects.SLOW_FALLING) && !player.isGliding();
   }

   public static boolean validAttackEnvironment(ClientPlayerEntity player) {
      return player != null
         && !player.hasStatusEffect(StatusEffects.LEVITATION)
         && !player.hasStatusEffect(StatusEffects.BLINDNESS)
         && !player.isSubmergedIn(FluidTags.WATER)
         && !player.isSubmergedIn(FluidTags.LAVA)
         && !isInWeb(player)
         && !player.getAbilities().flying
         && !player.isGliding()
         && !player.isClimbing()
         && !player.hasVehicle();
   }

   private boolean isMovementKeyDown() {
      return mc.options.forwardKey.isPressed()
         || mc.options.backKey.isPressed()
         || mc.options.leftKey.isPressed()
         || mc.options.rightKey.isPressed()
         || mc.options.jumpKey.isPressed();
   }

   /** Пакет ушёл на сервер (после отправки): запоминаем позицию и сбрасываем накопленное в конце тика. */
   @EventInit
   public void onPacketSentPost(EventPacketPostSend event) {
      if (!this.enable) {
         return;
      }
      Packet<?> packet = event.getPacket();
      if (packet instanceof PlayerMoveC2SPacket move && move.changesPosition()) {
         double y = move.getY(Double.NaN);
         if (Double.isFinite(y)) {
            this.lastSentMovementY = y;
            this.lastSentMovementTick = this.clientTick;
         }
         this.movementSentThisTick = true;
      }
      if (packet instanceof ClientTickEndC2SPacket) {
         this.packetState.endTick(this::sendSilent);
      }
   }

   @EventInit
   public void onClientTick(ClientTickEvent event) {
      if (this.enable) {
         this.clientTick++;
         this.movementSentThisTick = false;
         this.packetState.flushPongs(this::sendSilent);
      }
      float override = this.timerSpeedOverride();
      if (!Float.isNaN(override)) {
         TimerManager.setTimer(override);
         this.timerActive = true;
      } else {
         this.releaseTimer();
      }
   }

   private void releaseTimer() {
      if (this.timerActive) {
         TimerManager.setTimer(1.0F);
         this.timerActive = false;
      }
   }

   public void onAttackPost(Entity entity) {
   }

   public static void onAttackPostStatic(Entity entity) {
      Criticals enabled = enabled();
      if (enabled != null) {
         enabled.onAttackPost(entity);
      }
   }

   @EventInit
   public void onWorldChange(EventChangeWorld event) {
      this.flushDeferredPackets();
      this.resetPacketState();
   }

   private void resetPacketState() {
      this.packetState.reset();
      this.lastSentMovementY = Double.NaN;
      this.lastSentMovementTick = Integer.MIN_VALUE;
      this.movementSentThisTick = false;
   }

   private static boolean isInsideCobweb(PlayerEntity player) {
      if (player != null && player.getEntityWorld() != null) {
         Box box = player.getBoundingBox();
         int minX = MathHelper.floor(box.minX);
         int minY = MathHelper.floor(box.minY);
         int minZ = MathHelper.floor(box.minZ);
         int maxX = MathHelper.floor(box.maxX);
         int maxY = MathHelper.floor(box.maxY);
         int maxZ = MathHelper.floor(box.maxZ);
         BlockPos.Mutable pos = new BlockPos.Mutable();
         for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
               for (int z = minZ; z <= maxZ; z++) {
                  if (player.getEntityWorld().getBlockState(pos.set(x, y, z)).isOf(Blocks.COBWEB)) {
                     return true;
                  }
               }
            }
         }
      }
      return false;
   }

   /** Ауре можно бить критом: в паутине либо при плавном падении в воздухе (Dimasik isValid). */
   public boolean allowsAuraCritical(PlayerEntity player) {
      if (!this.enable || player == null) {
         return false;
      }
      if (this.rabotatEsli.isSelected("In Cobweb") && isInsideCobweb(player)) {
         return true;
      }
      if (this.rabotatEsli.isSelected("With Levitation") && player.hasStatusEffect(StatusEffects.LEVITATION)
         && !player.isOnGround()) {
         return true;
      }
      if (this.rabotatEsli.isSelected("With Jump Boost") && player.hasStatusEffect(StatusEffects.JUMP_BOOST)
         && !player.isOnGround()) {
         return true;
      }
      if (this.rabotatEsli.isSelected("In Water") && player.isTouchingWater()) {
         return true;
      }
      if (!this.rabotatEsli.isSelected("With Slow Falling")) {
         return false;
      }
      return this.usesSlowFallingMode(player)
         && !player.isOnGround()
         && !player.isTouchingWater()
         && !player.isInLava()
         && player.fallDistance > 0.0;
   }

   private static boolean isAttackPacket(PlayerInteractEntityC2SPacket packet) {
      final boolean[] attack = {false};
      packet.handle(new PlayerInteractEntityC2SPacket.Handler() {
         @Override
         public void interact(Hand hand) {
         }

         @Override
         public void interactAt(Hand hand, Vec3d pos) {
         }

         @Override
         public void attack() {
            attack[0] = true;
         }
      });
      return attack[0];
   }

   @EventInit(3)
   public void onPacketSend(EventPacket event) {
      if (!this.enable || event.isReceive() || event.isCancelled()) {
         return;
      }
      if (CritEngine.isDispatchingAttack()) {
         return;
      }
      Packet<?> packet = event.getPacket();
      if (packet instanceof PlayerMoveC2SPacket move) {
         this.packetState.movement(
            move.changesPosition(), move.getX(Double.NaN), move.getY(Double.NaN), move.getZ(Double.NaN), this.clientTick);
      } else if (packet instanceof PlayerInteractEntityC2SPacket attack && isAttackPacket(attack)) {
         if (this.packetState.interaction(packet, false, this.shouldDeferSlowFallingPackets())) {
            event.cancel();
         }
      } else if (packet instanceof CommonPongC2SPacket
         && this.packetState.pong(packet, this.isMovementKeyDown() && this.shouldDeferSlowFallingPackets(), this::sendSilent)) {
         event.cancel();
      }
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (this.enable && !this.shouldDeferSlowFallingPackets()) {
         this.flushDeferredPackets();
      }
   }

   private boolean shouldDeferSlowFallingPackets() {
      ClientPlayerEntity player = mc.player;
      if (!this.usesSlowFallingMode(player)
         || player == null
         || player.networkHandler == null
         || player.isOnGround()
         || player.isTouchingWater()
         || player.isInLava()
         || AttackAura.target == null
         || !this.packetState.descending()
         || isInsideCobweb(player)) {
         return false;
      }
      return this.movementSentThisTick ? false : this.isMovementKeyDown() || this.packetState.recentSmallMovement(this.clientTick);
   }

   public static boolean active() {
      Criticals enabled = enabled();
      return enabled != null && enabled.mode.get().equalsIgnoreCase("ReallyWorld");
   }

   /** Минимум времени/кулдауна и окно критического падения (Silent CriticalsModule.ready) для проверок ауры. */
   public static boolean ready(ClientPlayerEntity player, long sinceAttackMs, boolean onlyCrit, boolean smart, boolean reallyWorld) {
      Criticals enabled = enabled();
      if (enabled == null || player == null) {
         return false;
      }
      float strength = player.getAttackCooldownProgress(reallyWorld ? ServerTickClock.INSTANCE.reallyWorldAttackAdjustTicks() : 0.5F);
      if (sinceAttackMs < 450L || strength <= 0.9F) {
         return false;
      }
      if (isJumpBlockedByCeiling(player) || isInWeb(player)) {
         return true;
      }
      if ((enabled.rabotatEsli.isSelected("With Levitation") && player.hasStatusEffect(StatusEffects.LEVITATION))
         || (enabled.rabotatEsli.isSelected("With Jump Boost") && player.hasStatusEffect(StatusEffects.JUMP_BOOST))
         || (enabled.rabotatEsli.isSelected("In Water") && player.isTouchingWater())) {
         return true;
      }
      boolean environment = validAttackEnvironment(player);
      boolean jumping = mc.options.jumpKey.isPressed() || !player.isOnGround();
      return !onlyCrit || !environment || smart && !jumping || criticalWindow(player);
   }

   private static boolean isJumpBlockedByCeiling(ClientPlayerEntity player) {
      if (player == null || mc.world == null) {
         return false;
      }
      if (player.isOnGround() && !player.isTouchingWater() && !player.isInLava() && !player.isClimbing()
         && !player.getAbilities().flying && !player.isGliding() && !player.hasVehicle()) {
         double x = player.getX();
         double y = player.getY();
         double z = player.getZ();
         double head = y + player.getHeight();
         Box above = new Box(x - 0.3, head, z - 0.3, x + 0.3, y + 2.5, z + 0.3);
         boolean blockedAbove = mc.world.getBlockCollisions(player, above).iterator().hasNext();
         Box lifted = player.getBoundingBox().offset(0.0, 0.05, 0.0);
         boolean blockedLifted = mc.world.getBlockCollisions(player, lifted).iterator().hasNext();
         return blockedAbove && blockedLifted;
      }
      return false;
   }
}
