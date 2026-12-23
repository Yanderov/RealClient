package realclient.module.impl.movement.guimove;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import realclient.event.player.EventInput;
import realclient.utils.network.NetworkUtils;

/**
 * ReallyWorld GuiWalk core (port of zenith's InventoryPacketHolder): while the player is walking with the inventory
 * open the inventory clicks are held back; when the screen is closed the player is stopped first, the clicks are
 * replayed and only then the screen-close packet goes out.
 */
public final class InventoryPacketHolder {
   private static final int CLOSE_DELAY_TICKS = 2;
   private final MinecraftClient mc = MinecraftClient.getInstance();
   private final List<ClickSlotC2SPacket> held = new ArrayList<>();
   private Phase phase = Phase.READY;
   private Object player;
   private Object world;
   private Object networkHandler;
   private Object screenHandler;
   private int syncId;
   private int closeAtAge;
   private boolean blocking;
   private boolean replaying;

   private enum Phase {
      READY, STOPPING, WAIT_STOP, RESUME
   }

   public boolean pending() {
      return phase != Phase.READY || !held.isEmpty();
   }

   public boolean isBlocking() {
      return blocking;
   }

   public boolean holdsSlot(int slot) {
      return held.stream().anyMatch(p -> p.slot() == slot || p.modifiedStacks().containsKey(slot));
   }

   private boolean sessionValid() {
      return player == mc.player && world == mc.world && networkHandler == mc.getNetworkHandler()
            && mc.getNetworkHandler() != null && mc.getNetworkHandler().getConnection().isOpen();
   }

   private boolean isMoving() {
      return mc.player != null && (mc.player.input.getMovementInput().y != 0.0F || mc.player.input.getMovementInput().x != 0.0F);
   }

   private void begin() {
      if (!pending()) {
         player = mc.player;
         world = mc.world;
         networkHandler = mc.getNetworkHandler();
         screenHandler = mc.player.currentScreenHandler;
         syncId = mc.player.currentScreenHandler.syncId;
      }
   }

   /** Right clicks / double clicks are not allowed while walking; true means "cancel this click". */
   public boolean shouldCancelClick(int button, SlotActionType action) {
      return !replaying && GuiKeys.screenOpenForHolding() && (!held.isEmpty() || isMoving())
            && (button == 1 && action != SlotActionType.SWAP && action != SlotActionType.THROW
            || action == SlotActionType.PICKUP_ALL);
   }

   /** Takes the click packet into the queue; true means "cancel sending it now". */
   public boolean hold(ClickSlotC2SPacket packet) {
      if (!replaying && GuiKeys.screenOpenForHolding() && (!held.isEmpty() || isMoving())) {
         begin();
         if (sessionValid() && screenHandler == mc.player.currentScreenHandler) {
            held.add(packet);
            return true;
         }
         reset();
      }
      return false;
   }

   /** The screen is being closed: true means "cancel the close packet, it will be sent later". */
   public boolean interceptClose() {
      if (!replaying && GuiKeys.screenOpenForHolding() && mc.player != null) {
         if (phase == Phase.READY) {
            if (!isMoving() && held.isEmpty()) return false;
            begin();
            phase = Phase.STOPPING;
         }
         mc.setScreen(null);
         return true;
      }
      return false;
   }

   public void tick() {
      if (mc.player != null && sessionValid() && (!pending() || screenHandler == mc.player.currentScreenHandler)) {
         switch (phase) {
            case STOPPING -> {
               block();
               phase = Phase.WAIT_STOP;
            }
            case WAIT_STOP -> {
               block();
               if (!isMoving()) {
                  if (!held.isEmpty()) flush();
                  closeAtAge = mc.player.age + CLOSE_DELAY_TICKS;
                  phase = Phase.RESUME;
                  if (mc.player.age >= closeAtAge) closeScreen();
               }
            }
            case RESUME -> {
               block();
               if (!isMoving() && mc.player.age >= closeAtAge) closeScreen();
            }
            default -> {
            }
         }
      } else {
         reset();
      }
   }

   /** While blocking the input is zeroed; jump and sneak are always off. */
   public void applyBlock(EventInput event) {
      if (blocking) {
         event.setForward(0.0F);
         event.setStrafe(0.0F);
         event.setJump(false);
         event.setSneak(false);
      }
   }

   private void block() {
      blocking = true;
      GuiKeys.releaseMovement();
      mc.options.sprintKey.setPressed(false);
      mc.player.setSprinting(false);
   }

   private void flush() {
      replaying = true;
      try {
         for (ClickSlotC2SPacket packet : List.copyOf(held)) {
            NetworkUtils.sendSilentPacket(packet);
         }
         held.clear();
         if (mc.interactionManager != null) {
            mc.interactionManager.clickSlot(syncId, 0, 0, SlotActionType.PICKUP_ALL, mc.player);
         }
      } finally {
         replaying = false;
      }
   }

   private void closeScreen() {
      replaying = true;
      try {
         mc.player.closeHandledScreen();
      } finally {
         replaying = false;
         reset();
      }
   }

   public void disable() {
      if (sessionValid() && mc.player != null && screenHandler == mc.player.currentScreenHandler && !held.isEmpty()) {
         block();
         flush();
      }
      reset();
   }

   private void reset() {
      if (blocking && sessionValid() && mc.player != null) {
         GuiKeys.restoreMovement();
      }
      held.clear();
      phase = Phase.READY;
      blocking = false;
      replaying = false;
      player = null;
      world = null;
      networkHandler = null;
      screenHandler = null;
   }
}
