package realclient.utils.swap;

public class SwapRequest implements Comparable<SwapRequest> {
   private boolean cancelled = false;
   private final String id;
   private final long queueTime;
   private boolean started = false;
   private final SwapSettings settings;
   private final Runnable onComplete;
   private final Runnable swapAction;
   private final int priority;
   private final SwapExecutor executor;

   private void complete() {
      if (this.onComplete != null && !this.cancelled) {
         this.onComplete.run();
      }
   }

   public String getId() {
      return this.id;
   }

   @Override
   public String toString() {
      return "SwapRequest{id='" + this.id + "', priority=" + this.priority + ", started=" + this.started + ", cancelled=" + this.cancelled + "}";
   }

   public long getQueueTime() {
      return this.queueTime;
   }

   public void tick() {
      if (!this.cancelled && this.started) {
         this.executor.tick();
      }
   }

   public SwapRequest(String var1, int var2, Runnable var3, SwapSettings var4, Runnable var5) {
      this.id = var1;
      this.priority = var2;
      this.swapAction = var3;
      this.settings = var4 != null ? var4 : SwapSettings.instant();
      this.onComplete = var5;
      this.queueTime = System.currentTimeMillis();
      this.executor = new SwapExecutor();
   }

   public void cancel() {
      this.cancelled = true;
      if (this.started) {
         this.executor.cancel();
      }

      if (this.onComplete != null) {
         try {
            this.onComplete.run();
         } catch (Exception var5) {
         }
      }
   }

   public void start() {
      if (!this.cancelled) {
         if (InventoryUtils.hasCursorStack()) {
            InventoryUtils.dropCursorStack();
         }

         this.started = true;
         this.executor.execute(this.swapAction, this.settings, this::complete);
      }
   }

   public int getPriority() {
      return this.priority;
   }

   public long getAge() {
      return System.currentTimeMillis() - this.queueTime;
   }

   public boolean isFinished() {
      return this.cancelled || this.started && !this.executor.isRunning();
   }

   public boolean isCancelled() {
      return this.cancelled;
   }

   public int compareTo(SwapRequest var1) {
      int var2 = Integer.compare(this.priority, var1.priority);
      return var2 != 0 ? var2 : Long.compare(this.queueTime, var1.queueTime);
   }

   public boolean isStarted() {
      return this.started;
   }
}
