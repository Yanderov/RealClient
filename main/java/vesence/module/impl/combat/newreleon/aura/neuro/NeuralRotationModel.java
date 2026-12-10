package vesence.module.impl.combat.newreleon.aura.neuro;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public final class NeuralRotationModel {
   public final float[][] outputWeights;
   public final float[] outputScratch;
   public final float[][] hiddenWeights;
   public final float[] inputGate;
   public final float[] hiddenBias;
   public final float pitchLimit;
   public final float[] hiddenGate;
   public final float[] inputBias;
   public final float[] errorCurve;
   public static final int FEATURES = 17;
   public final float[] outputBias;
   public final int freezeCut;
   public final int hiddenSize;
   public final int mixtures;
   public final float[][] inputWeights;
   public static final float RHO_LIMIT = 0.95F;
   public final float yawLimit;

   public static float sigmoid(float var0) {
      return 1.0F / (1.0F + (float)Math.exp(-var0));
   }

   public static float correlation(float var0) {
      double var3 = var0;

      return (float)Math.tanh(var3) * 0.95F;
   }

   public static float[] vector(JsonArray jsonArray) {
      float[] floatValues = new float[jsonArray.size()];

      for (int var2 = 0; var2 < jsonArray.size(); var2++) {
         floatValues[var2] = jsonArray.get(var2).getAsFloat();
         if (!Float.isFinite(floatValues[var2])) {
            throw new IllegalArgumentException("Non-finite neuro weight");
         }
      }

      return floatValues;
   }

   public float sampleStep(float var1, float var2, boolean var3, float var4, float var5) {
      float var6 = (float)Math.exp(Math.clamp(var2, -4.0F, 1.5F));
      float var7 = Math.clamp(var1 + var5 * var6 * var4, -8.0F, 8.0F);
      float var11;
      if (var3) {
         var11 = this.yawLimit;
      } else {
         var11 = this.pitchLimit;
      }

      float var8 = var11;
      float var12 = (float)Math.sinh(var7);
      float var14 = -var8;

      return Math.clamp(var12, var14, var8);
   }

   public static float[][] matrix(JsonArray jsonArray2) {
      float[][] floatValues2 = new float[jsonArray2.size()][];

      for (int var2 = 0; var2 < jsonArray2.size(); var2++) {
         JsonElement jsonElement = jsonArray2.get(var2);

         floatValues2[var2] = vector(jsonElement.getAsJsonArray());
      }

      return floatValues2;
   }

   public static float freezeProbability(float var0) {
      return sigmoid(var0);
   }

   public NeuralRotationModel(JsonObject jsonObject) {
      if (jsonObject == null || !jsonObject.has("features") || jsonObject.get("features").getAsInt() != 17) {
         throw new IllegalArgumentException("Unsupported neuro feature layout");
      }

      if (jsonObject.has("units") && "deg".equals(jsonObject.get("units").getAsString())) {
         this.hiddenSize = jsonObject.get("hidden").getAsInt();
         this.mixtures = jsonObject.get("mix").getAsInt();
         this.freezeCut = Math.max(1, jsonObject.has("freezeCut") ? jsonObject.get("freezeCut").getAsInt() : 12);
         JsonArray asJsonArray = jsonObject.getAsJsonArray("limits");
         this.yawLimit = asJsonArray.get(0).getAsFloat();
         this.pitchLimit = asJsonArray.get(1).getAsFloat();
         if (Float.isFinite(this.yawLimit)
            && !(this.yawLimit <= 0.0F)
            && !(this.yawLimit > 180.0F)
            && Float.isFinite(this.pitchLimit)
            && !(this.pitchLimit <= 0.0F)
            && !(this.pitchLimit > 180.0F)) {
            this.errorCurve = jsonObject.has("error") ? vector(jsonObject.getAsJsonArray("error")) : new float[0];

            for (int var3 = 0; var3 < this.errorCurve.length; var3++) {
               if (this.errorCurve[var3] < 0.0F || var3 > 0 && this.errorCurve[var3] < this.errorCurve[var3 - 1]) {
                  throw new IllegalArgumentException("Invalid neuro error quantiles");
               }
            }

            JsonObject asJsonObject = jsonObject.getAsJsonObject("gru");
            this.inputWeights = matrix(asJsonObject.getAsJsonArray("wi"));
            this.hiddenWeights = matrix(asJsonObject.getAsJsonArray("wh"));
            this.inputBias = vector(asJsonObject.getAsJsonArray("bi"));
            this.hiddenBias = vector(asJsonObject.getAsJsonArray("bh"));
            JsonObject asJsonObject2 = jsonObject.getAsJsonObject("out");
            this.outputWeights = matrix(asJsonObject2.getAsJsonArray("w"));
            this.outputBias = vector(asJsonObject2.getAsJsonArray("b"));
            this.validateShape();
            this.inputGate = new float[this.hiddenSize * 3];
            this.hiddenGate = new float[this.hiddenSize * 3];
            this.outputScratch = new float[this.outputWeights.length];
         } else {
            throw new IllegalArgumentException("Invalid neuro rotation limits");
         }
      } else {
         throw new IllegalArgumentException("Neuro model must use degree units");
      }
   }

   public float[] newState() {
      return new float[this.hiddenSize];
   }

   public int pickMixture(float[] floatValues3, float var2) {
      float var3 = floatValues3[1];

      for (int var4 = 1; var4 < this.mixtures; var4++) {
         var3 = Math.max(var3, floatValues3[1 + 6 * var4]);
      }

      float var7 = 0.0F;

      for (int var5 = 0; var5 < this.mixtures; var5++) {
         var7 += (float)Math.exp(floatValues3[1 + 6 * var5] - var3);
      }

      float var8 = var2 * var7;

      for (int var6 = 0; var6 < this.mixtures; var6++) {
         var8 -= (float)Math.exp(floatValues3[1 + 6 * var6] - var3);
         if (var8 <= 0.0F) {
            return var6;
         }
      }

      return this.mixtures - 1;
   }

   public float[] forward(float[] floatValues4, float[] floatValues5) {
      if (floatValues4.length == 17 && floatValues5.length == this.hiddenSize) {
         for (int var3 = 0; var3 < this.hiddenSize * 3; var3++) {
            float var4 = this.inputBias[var3];

            for (int var5 = 0; var5 < floatValues4.length; var5++) {
               var4 += this.inputWeights[var3][var5] * floatValues4[var5];
            }

            this.inputGate[var3] = var4;
            float var12 = this.hiddenBias[var3];

            for (int var6 = 0; var6 < floatValues5.length; var6++) {
               var12 += this.hiddenWeights[var3][var6] * floatValues5[var6];
            }

            this.hiddenGate[var3] = var12;
         }

         for (int var8 = 0; var8 < this.hiddenSize; var8++) {
            float var10 = sigmoid(this.inputGate[var8] + this.hiddenGate[var8]);
            float var13 = sigmoid(this.inputGate[this.hiddenSize + var8] + this.hiddenGate[this.hiddenSize + var8]);
            float var15 = (float)Math.tanh(this.inputGate[this.hiddenSize * 2 + var8] + var10 * this.hiddenGate[this.hiddenSize * 2 + var8]);
            float var7 = (1.0F - var13) * var15 + var13 * floatValues5[var8];
            floatValues5[var8] = Float.isFinite(var7) ? var7 : 0.0F;
         }

         for (int var9 = 0; var9 < this.outputScratch.length; var9++) {
            float var11 = this.outputBias[var9];

            for (int var14 = 0; var14 < floatValues5.length; var14++) {
               var11 += this.outputWeights[var9][var14] * floatValues5[var14];
            }

            this.outputScratch[var9] = var11;
         }

         return this.outputScratch;
      } else {
         throw new IllegalArgumentException("Invalid neuro tensor shape");
      }
   }

   public void validateShape() {
      if (this.hiddenSize > 0
         && this.mixtures > 0
         && this.inputWeights.length == this.hiddenSize * 3
         && this.hiddenWeights.length == this.hiddenSize * 3
         && this.inputBias.length == this.hiddenSize * 3
         && this.hiddenBias.length == this.hiddenSize * 3
         && this.outputWeights.length == 1 + this.mixtures * 6
         && this.outputBias.length == this.outputWeights.length) {
         for (float[] floatValues6 : this.inputWeights) {
            if (floatValues6.length != 17) {
               throw new IllegalArgumentException("Broken input weights");
            }
         }

         for (float[] floatValues7 : this.hiddenWeights) {
            if (floatValues7.length != this.hiddenSize) {
               throw new IllegalArgumentException("Broken hidden weights");
            }
         }

         for (float[] floatValues8 : this.outputWeights) {
            if (floatValues8.length != this.hiddenSize) {
               throw new IllegalArgumentException("Broken output weights");
            }
         }
      } else {
         throw new IllegalArgumentException("Broken neuro model dimensions");
      }
   }

   public float sampleError(float var1) {
      if (this.errorCurve.length == 0) {
         return 0.0F;
      } else {
         float var6 = Math.clamp(var1, 0.0F, 1.0F);

         float var2 = var6 * (this.errorCurve.length - 1);
         int var3 = (int)var2;

         if (var3 >= this.errorCurve.length - 1) {
            return this.errorCurve[this.errorCurve.length - 1];
         } else {
            float var7 = this.errorCurve[var3];
            float var8 = this.errorCurve[var3 + 1];

            return var7 + (var8 - this.errorCurve[var3]) * (var2 - var3);
         }
      }
   }

   public int freezeCut() {
      return this.freezeCut;
   }
}
