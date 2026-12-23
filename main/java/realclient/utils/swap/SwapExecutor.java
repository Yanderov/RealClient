package realclient.utils.swap;

import net.minecraft.client.MinecraftClient;

public class SwapExecutor {
   private long phaseStartTime;
   private static final MinecraftClient minecraftClient = MinecraftClient.getInstance();
   private int currentDelay;
   private final MovementBlocker movement;
   private Runnable onComplete;
   private Runnable swapAction;
   private SwapExecutor.Phase phase = SwapExecutor.Phase.IDLE;
   private SwapSettings settings;

   public void tick() {
      if (this.phase != SwapExecutor.Phase.IDLE && this.phase != SwapExecutor.Phase.FINISHED) {
         if (minecraftClient.player == null) {
            this.reset();
         } else {
            boolean var1 = true;

            for (int var3 = 0; var1 && var3 < 10; var1 = this.processPhase()) {
               var3++;
            }
         }
      }
   }

   public void execute(Runnable var1, SwapSettings var2) {
      this.execute(var1, var2, null);
   }

   public void reset() {
      this.phase = SwapExecutor.Phase.IDLE;
      this.swapAction = null;
      this.onComplete = null;
      this.movement.reset();
   }

   public SwapExecutor.Phase getPhase() {
      return this.phase;
   }

   public boolean isRunning() {
      return this.phase != SwapExecutor.Phase.IDLE && this.phase != SwapExecutor.Phase.FINISHED;
   }

   private void startPhase(SwapExecutor.Phase var1, int var2) {
      this.phase = var1;
      this.phaseStartTime = System.currentTimeMillis();
      this.currentDelay = var2;
   }

   private boolean processPhase() {
      long var1 = System.currentTimeMillis() - this.phaseStartTime;
      switch (this.phase) {
         case PRE_STOP:
            if (var1 >= this.currentDelay) {
               this.movement.saveState();
               this.movement.block();
               if (this.settings.shouldStopSprint()) {
                  this.movement.stopSprint();
               }

               this.startPhase(SwapExecutor.Phase.STOPPING, 0);
               return true;
            }
            break;
         case STOPPING:
            this.movement.block();
            if (this.settings.shouldStopSprint()) {
               this.movement.stopSprint();
            }

            this.startPhase(SwapExecutor.Phase.WAIT_STOP, this.settings.randomWaitStopDelay());
            return this.currentDelay == 0;
         case WAIT_STOP:
            this.movement.block();
            boolean var3 = this.movement.isPlayerStopped(this.settings.getVelocityThreshold());
            boolean var4 = var1 >= this.currentDelay;
            boolean var5 = var1 >= this.settings.getMinimumStopDelay();
            if (!var5 || !var3 && !var4) {
               break;
            }

            this.startPhase(SwapExecutor.Phase.PRE_SWAP, this.settings.randomPreSwapDelay());
            return this.currentDelay == 0;
         case PRE_SWAP:
            if (this.settings.shouldStopMovement()) {
               this.movement.block();
            }

            if (var1 >= this.currentDelay) {
               this.startPhase(SwapExecutor.Phase.SWAPPING, 0);
               return true;
            }
            break;
         case SWAPPING:
            if (InventoryUtils.hasCursorStack()) {
               InventoryUtils.dropCursorStack();
            }

            if (this.swapAction != null) {
               this.swapAction.run();
            }

            if (InventoryUtils.hasCursorStack()) {
               InventoryUtils.dropCursorStack();
            }

            this.startPhase(SwapExecutor.Phase.POST_SWAP, this.settings.randomPostSwapDelay());
            return this.currentDelay == 0;
         case POST_SWAP:
            if (var1 >= this.currentDelay) {
               if (this.settings.shouldCloseInventory()) {
                  InventoryUtils.closeScreen();
               }

               this.startPhase(SwapExecutor.Phase.RESUMING, this.settings.randomResumeDelay());
               return this.currentDelay == 0;
            }
            break;
         case RESUMING:
            if (var1 >= this.currentDelay) {
               if (this.settings.shouldStopMovement()) {
                  this.movement.restoreFromCurrent();
               }

               this.phase = SwapExecutor.Phase.FINISHED;
               if (this.onComplete != null) {
                  this.onComplete.run();
               }

               this.reset();
               return false;
            }
            break;
         default:
            return false;
      }

      return false;
   }

   public SwapExecutor() {
      this.movement = new MovementBlocker();
      this.settings = SwapSettings.defaults();
   }

   public boolean isBlocking() {
      return this.movement.isBlocked();
   }

   public void cancel() {
      if (this.movement.isBlocked()) {
         this.movement.restoreFromCurrent();
      }

      this.reset();
   }

   public void execute(Runnable var1, SwapSettings var2, Runnable var3) {
      if (this.phase == SwapExecutor.Phase.IDLE) {
         this.swapAction = var1;
         this.settings = var2 != null ? var2 : SwapSettings.defaults();
         this.onComplete = var3;
         if (this.settings.shouldStopMovement()) {
            this.startPhase(SwapExecutor.Phase.PRE_STOP, this.settings.randomPreStopDelay());
         } else {
            this.startPhase(SwapExecutor.Phase.PRE_SWAP, this.settings.randomPreSwapDelay());
         }
      }
   }

   public enum Phase {
      IDLE,
      PRE_STOP,
      STOPPING,
      WAIT_STOP,
      PRE_SWAP,
      SWAPPING,
      POST_SWAP,
      RESUMING,
      FINISHED;
   }
}
