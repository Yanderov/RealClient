package realclient.utils.swap;

public class SwapSettings {
   private int postSwapDelayMin;
   private boolean stopMovement = true;
   private int resumeDelayMax;
   private int resumeDelayMin;
   private int preStopDelayMin;
   private int preSwapDelayMin;
   public static final int REALLY_WORLD_DELAY_MS = 45;
   private int preStopDelayMax;
   private boolean stopSprint = true;
   private int preSwapDelayMax;
   private int waitStopDelayMin;
   private double velocityThreshold;
   private int postSwapDelayMax;
   private int minimumStopDelay;
   private int waitStopDelayMax;
   private boolean closeInventory = true;

   public static SwapSettings instant() {
      return new SwapSettings()
         .stopMovement(false)
         .stopSprint(false)
         .preStopDelay(0, 0)
         .waitStopDelay(0, 0)
         .preSwapDelay(0, 0)
         .postSwapDelay(0, 0)
         .resumeDelay(0, 0);
   }

   public SwapSettings stopSprint(boolean var1) {
      this.stopSprint = var1;
      return this;
   }

   public SwapSettings resumeDelay(int var1, int var2) {
      this.resumeDelayMin = var1;
      this.resumeDelayMax = var2;
      return this;
   }

   public SwapSettings postSwapDelay(int var1, int var2) {
      this.postSwapDelayMin = var1;
      this.postSwapDelayMax = var2;
      return this;
   }

   public SwapSettings minimumStopDelay(int var1) {
      this.minimumStopDelay = Math.max(0, var1);
      return this;
   }

   public SwapSettings preSwapDelay(int var1, int var2) {
      this.preSwapDelayMin = var1;
      this.preSwapDelayMax = var2;
      return this;
   }

   public int randomWaitStopDelay() {
      return this.random(this.waitStopDelayMin, this.waitStopDelayMax);
   }

   public int randomPreSwapDelay() {
      return this.random(this.preSwapDelayMin, this.preSwapDelayMax);
   }

   public SwapSettings closeInventory(boolean var1) {
      this.closeInventory = var1;
      return this;
   }

   public SwapSettings stopMovement(boolean var1) {
      this.stopMovement = var1;
      return this;
   }

   public static SwapSettings legit() {
      return new SwapSettings()
         .stopMovement(true)
         .stopSprint(false)
         .preStopDelay(0, 10)
         .waitStopDelay(40, 75)
         .preSwapDelay(15, 40)
         .postSwapDelay(15, 30)
         .resumeDelay(25, 50);
   }

   public boolean shouldStopSprint() {
      return this.stopSprint;
   }

   public SwapSettings preStopDelay(int var1, int var2) {
      this.preStopDelayMin = var1;
      this.preStopDelayMax = var2;
      return this;
   }

   public int getMinimumStopDelay() {
      return this.minimumStopDelay;
   }

   public boolean shouldCloseInventory() {
      return this.closeInventory;
   }

   public int randomPreStopDelay() {
      return this.random(this.preStopDelayMin, this.preStopDelayMax);
   }

   public boolean shouldStopMovement() {
      return this.stopMovement;
   }

   private int random(int var1, int var2) {
      return var1 >= var2 ? var1 : var1 + (int)(Math.random() * (var2 - var1 + 1));
   }

   public SwapSettings() {
      this.preStopDelayMin = 0;
      this.preStopDelayMax = 50;
      this.waitStopDelayMin = 50;
      this.waitStopDelayMax = 150;
      this.minimumStopDelay = 0;
      this.preSwapDelayMin = 20;
      this.preSwapDelayMax = 100;
      this.postSwapDelayMin = 20;
      this.postSwapDelayMax = 80;
      this.resumeDelayMin = 50;
      this.resumeDelayMax = 150;
      this.velocityThreshold = 0.001;
   }

   public double getVelocityThreshold() {
      return this.velocityThreshold;
   }

   public static SwapSettings defaults() {
      return new SwapSettings();
   }

   public SwapSettings waitStopDelay(int var1, int var2) {
      this.waitStopDelayMin = var1;
      this.waitStopDelayMax = var2;
      return this;
   }

   public int randomResumeDelay() {
      return this.random(this.resumeDelayMin, this.resumeDelayMax);
   }

   public SwapSettings velocityThreshold(double var1) {
      this.velocityThreshold = var1;
      return this;
   }

   public int randomPostSwapDelay() {
      return this.random(this.postSwapDelayMin, this.postSwapDelayMax);
   }
}
