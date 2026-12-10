package vesence.module.impl.combat.newreleon.aura.neuro;

import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

public final class NeuralRotationSampler {
   public float frozenTicks;
   public float angularWidth;
   public float lastSinceFeature;
   public boolean hasPrediction;
   public float ticksSinceAttack;
   public boolean onTarget;
   public float stepPitch;
   public float angularHeight;
   public float errorPitch;
   public float previousStepPitch;
   public float[] state;
   public float predictedPitch;
   public float previousErrorYaw;
   public float errorYaw;
   public static final float DESYNC_DEGREES = 0.5F;
   public float previousStepYaw;
   public boolean pendingAttack;
   public final float[] featureBuf = new float[17];
   public float targetYaw;
   public float stepYaw;
   public NeuralRotationModel stateModel;
   public double distance;
   public float previousErrorPitch;
   public float targetPitch;
   public float predictedYaw;
   public static final float DEFAULT_GCD = 0.15F;

   public boolean next(
      NeuralRotationModel neuralRotationModel,
      float var2,
      float var3,
      float targetYaw2,
      float targetPitch2,
      float angularWidth2,
      float angularHeight2,
      double distance2,
      float var10,
      float var11,
      int var12,
      float var13,
      float[] floatValues
   ) {
      if (floatValues != null && floatValues.length >= 2) {
         floatValues[0] = floatValues[1] = 0.0F;
         if (neuralRotationModel != null
            && Float.isFinite(var2)
            && Float.isFinite(var3)
            && Float.isFinite(targetYaw2)
            && Float.isFinite(targetPitch2)
            && Float.isFinite(angularWidth2)
            && Float.isFinite(angularHeight2)
            && Double.isFinite(distance2)
            && Float.isFinite(var10)
            && Float.isFinite(var11)
            && Float.isFinite(var13)
            && !(Math.abs(var3) > 90.0F)
            && !(Math.abs(targetPitch2) > 90.0F)) {
            if (this.state == null || this.stateModel != neuralRotationModel || this.drifted(var2, var3)) {
               int var15 = this.stateModel == neuralRotationModel && this.pendingAttack ? 1 : 0;
               this.initialize(neuralRotationModel, var2, var3, targetYaw2, targetPitch2);
               this.pendingAttack = (var15 != 0);
            }

            this.angularWidth = Math.max(angularWidth2, 0.5F);
            this.angularHeight = Math.max(angularHeight2, 0.5F);
            this.distance = distance2;
            float var36 = MathHelper.wrapDegrees(targetYaw2 - this.targetYaw);
            float var16 = targetPitch2 - this.targetPitch;
            this.targetYaw = targetYaw2;
            this.targetPitch = targetPitch2;
            float var17 = MathHelper.wrapDegrees(targetYaw2 - var2);
            float var18 = targetPitch2 - var3;
            float[] floatValues2 = neuralRotationModel.forward(this.features(neuralRotationModel, var36, var16), this.state);

            for (float var23 : floatValues2) {
               if (!Float.isFinite(var23)) {
                  this.reset();
                  return false;
               }
            }

            float stepYaw2 = 0.0F;
            float stepPitch2 = 0.0F;
            int maximum = Math.max(1, neuralRotationModel.freezeCut());
            int var41 = this.frozenTicks >= maximum ? 1 : 0;
            ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();
            float var25 = mouseGcd();
            if (var41 != 0 || threadLocalRandom.nextFloat() >= NeuralRotationModel.freezeProbability(floatValues2[0])) {
               float var26 = Float.MAX_VALUE;

               for (int maximum2 = Math.max(1, var12); maximum2 > 0; maximum2--) {
                  int var28 = 1 + 6 * neuralRotationModel.pickMixture(floatValues2, threadLocalRandom.nextFloat());
                  float var29 = NeuralRotationModel.correlation(floatValues2[var28 + 5]);
                  float var30 = (float)Math.sqrt(Math.max(0.0F, 1.0F - var29 * var29));
                  float var31 = (float)threadLocalRandom.nextGaussian();
                  float var32 = var29 * var31 + var30 * (float)threadLocalRandom.nextGaussian();
                  float var33 = quantize(var13 * neuralRotationModel.sampleStep(floatValues2[var28 + 1], floatValues2[var28 + 3], true, var31, var11), var25);
                  float var34 = quantize(var13 * neuralRotationModel.sampleStep(floatValues2[var28 + 2], floatValues2[var28 + 4], false, var32, var11), var25);
                  float absoluteValue = Math.abs((float)Math.hypot(MathHelper.wrapDegrees(var17 - var33) / this.angularWidth, (var18 - var34) / this.angularHeight) - var10);
                  if (absoluteValue < var26) {
                     var26 = absoluteValue;
                     stepYaw2 = var33;
                     stepPitch2 = var34;
                  }
               }
            }

            if (var41 != 0 && stepYaw2 == 0.0F && stepPitch2 == 0.0F) {
               if (Math.abs(var17) >= Math.abs(var18)) {
                  stepYaw2 = Math.copySign(var25, var17);
               } else {
                  stepPitch2 = Math.copySign(var25, var18);
               }
            }

            float predictedPitch2 = MathHelper.clamp(var3 + stepPitch2, -90.0F, 90.0F);
            stepPitch2 = predictedPitch2 - var3;
            this.frozenTicks = stepYaw2 == 0.0F && stepPitch2 == 0.0F ? Math.min(maximum, this.frozenTicks + 1.0F) : 0.0F;
            this.previousStepYaw = this.stepYaw;
            this.previousStepPitch = this.stepPitch;
            this.stepYaw = stepYaw2;
            this.stepPitch = stepPitch2;
            this.previousErrorYaw = this.errorYaw;
            this.previousErrorPitch = this.errorPitch;
            this.errorYaw = MathHelper.wrapDegrees(targetYaw2 - (var2 + stepYaw2));
            this.errorPitch = targetPitch2 - predictedPitch2;
            this.onTarget = (Math.abs(this.errorYaw) <= this.angularWidth && Math.abs(this.errorPitch) <= this.angularHeight);
            floatValues[0] = stepYaw2;
            floatValues[1] = stepPitch2;
            this.predictedYaw = var2 + stepYaw2;
            this.predictedPitch = predictedPitch2;
            this.hasPrediction = true;
            this.ticksSinceAttack = this.pendingAttack ? 0.0F : Math.min(20.0F, this.ticksSinceAttack + 1.0F);
            this.pendingAttack = false;
            return true;
         } else {
            this.reset();
            return false;
         }
      } else {
         throw new IllegalArgumentException("Two output angles required");
      }
   }

   public boolean drifted(float var1, float var2) {
      if (this.state != null) {
         for (float var6 : this.state) {
            if (!Float.isFinite(var6)) {
               return true;
            }
         }
      }

      return !this.hasPrediction ? false : Math.abs(MathHelper.wrapDegrees(var1 - this.predictedYaw)) > 0.5F || Math.abs(var2 - this.predictedPitch) > 0.5F;
   }

   public void initialize(NeuralRotationModel stateModel2, float var2, float var3, float targetYaw3, float targetPitch3) {
      float[] state2 = stateModel2.newState();

      this.state = state2;

      this.stateModel = stateModel2;

      this.targetYaw = targetYaw3;
      this.targetPitch = targetPitch3;

      this.frozenTicks = 0.0F;
      this.ticksSinceAttack = 20.0F;

      this.pendingAttack = false;

      this.onTarget = false;
      this.hasPrediction = false;

      this.stepPitch = 0.0F;
      float previousStepYaw2 = this.previousStepPitch = this.stepYaw = 0.0F;

      this.previousStepYaw = previousStepYaw2;
      float errorPitch2 = MathHelper.wrapDegrees(targetYaw3 - var2);

      this.previousErrorYaw = errorPitch2;

      this.errorYaw = errorPitch2;
      errorPitch2 = targetPitch3 - var3;

      this.previousErrorPitch = errorPitch2;
      this.errorPitch = errorPitch2;
   }

   public float[] hiddenState() {
      return this.state;
   }

   public boolean awaitingAttack() {
      return this.pendingAttack;
   }

   public void onAttack() {
      this.pendingAttack = true;
   }

   public float lastSinceFeature() {
      return this.lastSinceFeature;
   }

   public NeuralRotationSampler() {
      this.ticksSinceAttack = 20.0F;
      this.angularWidth = 5.0F;
      this.angularHeight = 15.0F;
      this.distance = 3.0;
   }

   public float[] features(NeuralRotationModel neuralRotationModel2, float var2, float var3) {
      int maximum3 = Math.max(1, neuralRotationModel2.freezeCut());
      this.featureBuf[0] = compress(this.errorYaw);
      this.featureBuf[1] = compress(this.errorPitch);
      this.featureBuf[2] = compress(MathHelper.wrapDegrees(this.errorYaw - this.previousErrorYaw));
      this.featureBuf[3] = compress(this.errorPitch - this.previousErrorPitch);
      this.featureBuf[4] = compress(var2);
      this.featureBuf[5] = compress(var3);
      this.featureBuf[6] = compress(this.stepYaw);
      this.featureBuf[7] = compress(this.stepPitch);
      this.featureBuf[8] = compress(this.previousStepYaw);
      this.featureBuf[9] = compress(this.previousStepPitch);
      this.featureBuf[10] = compress(this.errorYaw / this.angularWidth);
      this.featureBuf[11] = compress(this.errorPitch / this.angularHeight);
      this.featureBuf[12] = (float)Math.log(Math.max(this.distance, 0.05) + 0.5) / 2.0F;
      this.featureBuf[13] = (float)Math.log(this.angularWidth) / 3.0F;
      this.featureBuf[14] = this.onTarget ? 1.0F : 0.0F;
      this.featureBuf[15] = this.ticksSinceAttack / 20.0F;
      this.featureBuf[16] = this.frozenTicks / maximum3;
      this.lastSinceFeature = this.featureBuf[15];
      return this.featureBuf;
   }

   public void reset() {
      this.state = null;

      this.stateModel = null;

      this.frozenTicks = 0.0F;
      this.ticksSinceAttack = 20.0F;
      this.pendingAttack = false;

      this.hasPrediction = false;

      this.onTarget = false;
      this.targetYaw = this.targetPitch = 0.0F;

      this.previousErrorPitch = 0.0F;

      this.previousErrorYaw = 0.0F;

      this.errorPitch = 0.0F;
      this.errorYaw = 0.0F;

      this.previousStepPitch = 0.0F;
      float stepYaw3 = this.previousStepYaw = 0.0F;

      this.stepPitch = stepYaw3;

      this.stepYaw = stepYaw3;

      this.predictedPitch = 0.0F;
      this.predictedYaw = 0.0F;
   }

   public static float compress(float var0) {
      if (!Float.isFinite(var0)) {
         return 0.0F;
      }

      double absoluteValue2 = Math.abs((double)var0);

      double var5 = absoluteValue2 + Math.hypot(absoluteValue2, 1.0);

      return (float)Math.copySign(Math.log(var5) / 3.0, var0);
   }

   public float attackAge() {
      return this.ticksSinceAttack;
   }

   public static float quantize(float var0, float var1) {
      float var4;
      if (var1 <= 0.0F) {
         var4 = var0;
      } else {
         float var5 = var0 / var1;

         var4 = Math.round(var5) * var1;
      }

      return var4;
   }

   public static float mouseGcd() {
      try {
         MinecraftClient instance = MinecraftClient.getInstance();
         if (instance != null && instance.options != null) {
            var optionInstance = instance.options.getMouseSensitivity();

            double var1 = optionInstance.getValue();
            double var3 = var1 * 0.6 + 0.2;
            float var5 = (float)(var3 * var3 * var3 * 1.2);
            return Float.isFinite(var5) && var5 > 0.0F ? var5 : 0.15F;
         } else {
            return 0.15F;
         }
      } catch (Throwable error) {
         return 0.15F;
      }
   }
}
