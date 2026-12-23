package realclient.utils.swap;

import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import realclient.event.EventInit;
import realclient.event.lifecycle.ClientTickEvent;

/** Priority queue of inventory swaps with human-like timing (ported from Silent's SwapManager). */
public final class SwapManager {
   private static final MinecraftClient minecraftClient = MinecraftClient.getInstance();
   public static final int PRIORITY_CRITICAL = 0;
   public static final int PRIORITY_HIGH = 10;
   public static final int PRIORITY_NORMAL = 20;
   public static final int PRIORITY_LOW = 30;
   private static final PriorityQueue<SwapRequest> swapQueue = new PriorityQueue<>();
   private static final Map<String, SwapRequest> swapRegistry = new ConcurrentHashMap<>();
   private static SwapRequest currentSwap = null;
   private static long currentSwapStartTime = 0L;

   /** Registered once on the event bus so queued swaps advance every client tick. */
   public static final class Ticker {
      @EventInit
      public void onTick(ClientTickEvent event) {
         SwapManager.tick();
      }
   }

   private SwapManager() {
   }

   public static boolean queueSwapInstant(String id, int priority, Runnable action, Runnable onComplete) {
      return queueSwap(id, priority, action, SwapSettings.instant().closeInventory(false), onComplete);
   }

   public static boolean queueSwap(String id, int priority, Runnable action, SwapSettings settings, Runnable onComplete) {
      if (swapRegistry.containsKey(id)) return false;
      SwapRequest request = new SwapRequest(id, priority, action, settings, onComplete);
      swapRegistry.put(id, request);
      swapQueue.add(request);
      return true;
   }

   public static void tick() {
      if (minecraftClient.player == null) {
         cancelAll();
         return;
      }
      if (currentSwap != null && System.currentTimeMillis() - currentSwapStartTime > 3000L) {
         currentSwap.cancel();
         swapRegistry.remove(currentSwap.getId());
         currentSwap = null;
      }
      if (currentSwap != null) {
         currentSwap.tick();
         if (currentSwap.isFinished()) {
            swapRegistry.remove(currentSwap.getId());
            currentSwap = null;
         }
      }
      if (currentSwap == null) {
         while (!swapQueue.isEmpty()) {
            SwapRequest next = swapQueue.poll();
            if (next != null && !next.isCancelled()) {
               currentSwap = next;
               currentSwapStartTime = System.currentTimeMillis();
               currentSwap.start();
               break;
            }
            if (next != null) swapRegistry.remove(next.getId());
         }
      }
   }

   public static boolean isSwapQueued(String id) {
      return swapRegistry.containsKey(id);
   }

   public static boolean isSwapRunning(String id) {
      return currentSwap != null && id.equals(currentSwap.getId()) && !currentSwap.isFinished();
   }

   public static boolean anySwapRunning() {
      return currentSwap != null && !currentSwap.isFinished();
   }

   public static void cancelSwap(String id) {
      SwapRequest request = swapRegistry.remove(id);
      if (request != null) {
         request.cancel();
         swapQueue.remove(request);
         if (currentSwap == request) currentSwap = null;
      }
   }

   public static void cancelAll() {
      if (currentSwap != null) {
         currentSwap.cancel();
         currentSwap = null;
      }
      for (SwapRequest request : swapQueue) request.cancel();
      swapQueue.clear();
      swapRegistry.clear();
   }
}