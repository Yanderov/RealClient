package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPosition;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.impl.EventPacketPostSend;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.combat.newreleon.NEWAttackAura;
import realclient.module.impl.combat.newreleon.aura.NEWAngle;
import realclient.module.impl.combat.newreleon.aura.NEWAngleConnection;
import realclient.module.impl.movement.MoveTracker;
import realclient.utils.chat.ClientChat;
import realclient.utils.network.NetworkUtils;

/**
 * Freezes the player in place on the server's side, ReallyWorld mode only (ported from zenith's AirStuck).
 * Movement / input packets are held back, the client keeps the player pinned to an anchor point, and only the
 * packets needed for attacks and item use are let through (with a matching tick-end packet and rotation).
 */
@IModule(name = "AirStuck", description = "Замораживает игрока на месте (ReallyWorld)", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public final class AirStuck extends Module {
   private static boolean tickHooked;
   private static AirStuck instance;

   private final BooleanSetting swapChestplate = new BooleanSetting("Свапать нагрудник", false)
         .description("Меняет элитры на нагрудник на время заморозки");
   private final BooleanSetting extraDistance = new BooleanSetting("Увеличивать дистанцию атаки", false)
         .description("Меняет дальность Aura во время заморозки и разрешает обычные удары");
   private final SliderSetting distance = new SliderSetting("Дистанция", 6.0, 1.0, 6.0, 0.1, false)
         .hidden(() -> !extraDistance.get());

   private ClientPlayerEntity player;
   private ClientWorld world;
   private Object networkHandler;
   private Vec3d anchor;
   private Vec3d position;
   private int rollbacks;
   private Vec3d velocity = Vec3d.ZERO;
   private boolean onGround;
   private boolean actionPending;
   private boolean tickEndSent;
   private boolean serverSprinting;
   private float yaw;
   private float pitch;
   private Packet<?> ownPacket;

   // chestplate swap
   private int armorSlot = -1;
   private ItemStack armorOther = ItemStack.EMPTY;
   private ItemStack armorElytra = ItemStack.EMPTY;
   private boolean armorRestoreRequested;

   public AirStuck() {
      instance = this;
      MoveTracker.ensureTracking();
      addSettings(new Setting[]{swapChestplate, extraDistance, distance});
      if (!tickHooked) {
         tickHooked = true;
         ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AirStuck self = instance;
            if (self != null) self.onEndTick();
         });
      }
   }

   public static AirStuck getInstance() {
      return instance;
   }

   /** Aura distance while frozen, or -1 when the module does not override it. */
   public static float auraDistance() {
      AirStuck self = instance;
      return self != null && self.enable && self.anchor != null && self.extraDistance.get() ? self.distance.get().floatValue() : -1.0F;
   }

   public boolean isFrozen() {
      return enable && anchor != null;
   }

   @Override
   public void onEnable() {
      super.onEnable();
      reset();
   }

   @Override
   public void onDisable() {
      if (valid()) {
         player.setPosition(position == null ? anchor : position);
         player.setVelocity(velocity);
         player.setOnGround(player.getVelocity().y <= 0.0
               && !world.isSpaceEmpty(player, player.getBoundingBox().offset(0.0, -0.05, 0.0)));
         send(new PlayerInputC2SPacket(player.input.playerInput));
         if (serverSprinting != player.isSprinting()) {
            send(new ClientCommandC2SPacket(player, player.isSprinting()
                  ? ClientCommandC2SPacket.Mode.START_SPRINTING : ClientCommandC2SPacket.Mode.STOP_SPRINTING));
         }
      }
      if (rollbacks > 0) ClientChat.info("AirStuck", "Server rollbacks: " + rollbacks);
      clear();
      restoreArmor();
      super.onDisable();
   }

   private void reset() {
      clear();
      if (mc.player != null && mc.world != null && mc.getNetworkHandler() != null) {
         player = mc.player;
         world = mc.world;
         networkHandler = mc.getNetworkHandler();
         anchor = player.getEntityPos();
         velocity = player.getVelocity();
         onGround = player.isOnGround();
         yaw = player.getYaw();
         pitch = player.getPitch();
         serverSprinting = player.isSprinting();
         // make sure the tracker knows the rotation the server currently has
         MoveTracker.snapshot(mc.getNetworkHandler().getConnection(), player.getX(), player.getY(), player.getZ(),
               player.getYaw(), player.getPitch(), player.isOnGround(), player.horizontalCollision);
         send(new PlayerInputC2SPacket(PlayerInput.DEFAULT));
         if (serverSprinting) {
            send(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
         }
      }
   }

   private boolean valid() {
      return anchor != null && player == mc.player && world == mc.world && networkHandler == mc.getNetworkHandler();
   }

   private void clear() {
      player = null;
      world = null;
      networkHandler = null;
      anchor = null;
      position = null;
      rollbacks = 0;
      ownPacket = null;
      actionPending = false;
      tickEndSent = false;
   }

   private void pin() {
      if (valid()) {
         player.setVelocity(Vec3d.ZERO);
         player.setPosition(anchor);
      }
   }

   /** Sends a packet that bypasses the event system (so it is not held back by this module). */
   private void send(Packet<?> packet) {
      ownPacket = packet;
      try {
         NetworkUtils.sendSilentPacket(packet);
         if (packet instanceof ClientTickEndC2SPacket) {
            actionPending = false;
            tickEndSent = true;
         }
         if (packet instanceof ClientCommandC2SPacket command) {
            if (command.getMode() == ClientCommandC2SPacket.Mode.START_SPRINTING) serverSprinting = true;
            else if (command.getMode() == ClientCommandC2SPacket.Mode.STOP_SPRINTING) serverSprinting = false;
         }
      } finally {
         ownPacket = null;
      }
   }

   private float[] actionRotation() {
      NEWAttackAura aura = NEWAttackAura.getInstance();
      NEWAngle angle = aura != null && aura.isEnabled() && aura.getTarget() != null
            ? NEWAngleConnection.INSTANCE.getRotation() : null;
      return angle != null ? new float[]{angle.getYaw(), angle.getPitch()} : new float[]{player.getYaw(), player.getPitch()};
   }

   /** Sends a look packet unless the server already has this rotation; true when one was sent. */
   private boolean sendLookIfNeeded(float lookYaw, float lookPitch) {
      MoveTracker.Observation o = MoveTracker.observe(MoveTracker.snapshot(player.networkHandler.getConnection(),
            player.getX(), player.getY(), player.getZ(), Float.NaN, Float.NaN, onGround, player.horizontalCollision));
      if (o.rotationKnown() && Math.abs(MathHelper.wrapDegrees(lookYaw - o.yaw())) <= 0.001F
            && Math.abs(lookPitch - o.pitch()) <= 0.001F) {
         return false;
      }
      send(new PlayerMoveC2SPacket.LookAndOnGround(lookYaw, lookPitch, onGround, player.horizontalCollision));
      yaw = lookYaw;
      pitch = lookPitch;
      return true;
   }

   /** Does the rotation the server knows point at this entity? */
   private boolean serverLooksAt(int id) {
      Entity entity = world.getEntityById(id);
      if (entity == null || !entity.isAlive()) return false;
      MoveTracker.Observation o = MoveTracker.observe(MoveTracker.snapshot(player.networkHandler.getConnection(),
            player.getX(), player.getY(), player.getZ(), Float.NaN, Float.NaN, player.isOnGround(), player.horizontalCollision));
      if (!o.rotationKnown()) return false;
      Vec3d eye = player.getEyePos();
      Vec3d end = eye.add(Vec3d.fromPolar(o.pitch(), o.yaw()).multiply(player.getEntityInteractionRange()));
      return entity.getBoundingBox().contract(0.03).raycast(eye, end).isPresent();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (!valid()) {
         restoreArmor();
         reset();
      }
      if (valid() && player.isAlive()) {
         pin();
         if (swapChestplate.get()) updateArmor();
         else restoreArmor();

         if (player.isUsingItem() && player.getItemUseTime() > 0 && player.getItemUseTime() % 20 == 0) {
            send(new PlayerMoveC2SPacket.OnGroundOnly(onGround, player.horizontalCollision));
         }
         if (actionPending && !tickEndSent) {
            send(ClientTickEndC2SPacket.INSTANCE);
         }
         tickEndSent = false;
      }
   }

   private void onEndTick() {
      if (armorSlot >= 0 && !valid() && !enable) armorRestoreRequested = true;
      if (armorRestoreRequested) restoreArmor();
   }

   @EventInit
   public void onPacketPost(EventPacketPostSend event) {
      if (event.getPacket() instanceof TeleportConfirmC2SPacket && valid()) {
         mc.execute(this::pin);
      }
   }

   @EventInit
   public void onReceive(EventPacket event) {
      if (!event.isReceive() || !valid() || event.isCancelled()) return;
      Packet<?> packet = event.getPacket();
      if (packet instanceof PlayerPositionLookS2CPacket look) {
         EntityPosition applied = EntityPosition.apply(
               new EntityPosition(position == null ? anchor : position, velocity, yaw, pitch), look.change(), look.relatives());
         position = applied.position();
         rollbacks++;
         anchor = position;
         velocity = applied.deltaMovement();
      } else if (packet instanceof EntityVelocityUpdateS2CPacket velocityPacket && velocityPacket.getEntityId() == player.getId()) {
         event.cancel();
      }
   }

   @EventInit
   public void onSend(EventPacket event) {
      if (!event.isSend() || event.isCancelled() || !valid() || event.getPacket() == ownPacket) return;
      Packet<?> packet = event.getPacket();
      if (packet instanceof PlayerInteractItemC2SPacket) {
         actionPending = true;
      } else {
         if (packet instanceof PlayerInteractEntityC2SPacket interact) {
            final boolean[] attack = {false};
            interact.handle(new PlayerInteractEntityC2SPacket.Handler() {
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
            int entityId = ((realclient.access.IPlayerInteractEntityC2SPacketAccess) interact).realclient$getEntityId();
            NEWAttackAura aura = NEWAttackAura.getInstance();
            if (attack[0] && aura != null && aura.isEnabled() && aura.getTarget() != null
                  && aura.getTarget().getId() == entityId && !serverLooksAt(entityId)) {
               float[] rotation = actionRotation();
               actionPending |= sendLookIfNeeded(rotation[0], rotation[1]);
            }
         } else if (packet instanceof PlayerInteractBlockC2SPacket
               || packet instanceof PlayerActionC2SPacket action
               && (action.getAction() == PlayerActionC2SPacket.Action.RELEASE_USE_ITEM
               || action.getAction() == PlayerActionC2SPacket.Action.DROP_ITEM
               || action.getAction() == PlayerActionC2SPacket.Action.DROP_ALL_ITEMS)) {
            float[] rotation = actionRotation();
            ItemStack held = player.getMainHandStack();
            boolean usableTool = held.getItem() instanceof BlockItem || held.isOf(Items.END_CRYSTAL)
                  || held.isIn(ItemTags.SWORDS) || held.isIn(ItemTags.PICKAXES) || held.isIn(ItemTags.AXES)
                  || held.isIn(ItemTags.SHOVELS) || held.isIn(ItemTags.HOES);
            yaw = rotation[0];
            pitch = rotation[1];
            if (!player.isUsingItem() && !held.isEmpty() && held.getMaxUseTime(player) == 0 && usableTool) {
               mc.interactionManager.sendSequencedPacket(world, sequence -> {
                  PlayerInteractItemC2SPacket rotationPacket =
                        new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, sequence, rotation[0], rotation[1]);
                  ownPacket = rotationPacket;
                  return rotationPacket;
               });
               ownPacket = null;
            } else {
               actionPending |= sendLookIfNeeded(rotation[0], rotation[1]);
            }
         }

         if (packet instanceof ClientTickEndC2SPacket && (actionPending || player.isUsingItem()) && !tickEndSent) {
            actionPending = false;
            tickEndSent = true;
         } else if (packet instanceof PlayerMoveC2SPacket || packet instanceof PlayerInputC2SPacket
               || packet instanceof ClientCommandC2SPacket || packet instanceof ClientTickEndC2SPacket) {
            event.cancel();
         }
      }
   }

   // ---- chestplate swap (simplified ArmorRestorer: plain slot clicks, only with no screen and an empty cursor) ----

   private boolean canClick() {
      return mc.player != null && mc.interactionManager != null && mc.currentScreen == null
            && mc.player.currentScreenHandler == mc.player.playerScreenHandler
            && mc.player.playerScreenHandler.getCursorStack().isEmpty();
   }

   private void swapChest(int slot) {
      mc.interactionManager.clickSlot(0, slot, 0, SlotActionType.PICKUP, mc.player);
      mc.interactionManager.clickSlot(0, 6, 0, SlotActionType.PICKUP, mc.player);
      mc.interactionManager.clickSlot(0, slot, 0, SlotActionType.PICKUP, mc.player);
   }

   private void updateArmor() {
      if (armorSlot >= 0 || !canClick() || !mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) return;
      for (int i = 9; i <= 44; i++) {
         ItemStack stack = mc.player.playerScreenHandler.getSlot(i).getStack();
         EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
         if (equippable != null && equippable.slot() == EquipmentSlot.CHEST && !stack.isOf(Items.ELYTRA)) {
            armorSlot = i;
            armorOther = stack.copy();
            armorElytra = mc.player.getEquippedStack(EquipmentSlot.CHEST).copy();
            swapChest(i);
            return;
         }
      }
   }

   private void restoreArmor() {
      if (armorSlot < 0) {
         armorRestoreRequested = false;
         return;
      }
      if (mc.player == null) {
         armorSlot = -1;
         armorRestoreRequested = false;
         return;
      }
      if (!canClick()) {
         armorRestoreRequested = true;
         return;
      }
      if (ItemStack.areItemsAndComponentsEqual(mc.player.playerScreenHandler.getSlot(armorSlot).getStack(), armorElytra)
            && mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(armorOther.getItem())) {
         swapChest(armorSlot);
      }
      armorSlot = -1;
      armorOther = ItemStack.EMPTY;
      armorElytra = ItemStack.EMPTY;
      armorRestoreRequested = false;
   }
}
