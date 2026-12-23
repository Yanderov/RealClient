package realclient.renderengine.render;

import java.util.ArrayDeque;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class TransformStack {
   private final ArrayDeque<float[]> stack = new ArrayDeque<>();
   private final ArrayDeque<float[]> freeMatrices = new ArrayDeque<>();

   public TransformStack() {
      this.pushIdentity();
   }

   public void clear() {
      while (!this.stack.isEmpty()) {
         this.freeMatrices.offerFirst(this.stack.pop());
      }
      this.pushIdentity();
   }

   public void pushIdentity() {
      float[] identity = obtainMatrix();
      identity[0] = 1.0F; identity[1] = 0.0F; identity[2] = 0.0F;
      identity[3] = 0.0F; identity[4] = 1.0F; identity[5] = 0.0F;
      identity[6] = 0.0F; identity[7] = 0.0F; identity[8] = 1.0F;
      this.stack.push(identity);
   }

   public void pushRotation(float degrees) {
      float rad = (float)Math.toRadians(degrees);
      float c = (float)Math.cos(rad);
      float s = (float)Math.sin(rad);
      pushMultiplied(c, -s, 0.0F, s, c, 0.0F, 0.0F, 0.0F, 1.0F);
   }

   public void pushRotation(float degrees, float originX, float originY) {
      float rad = (float)Math.toRadians(degrees);
      float c = (float)Math.cos(rad);
      float s = (float)Math.sin(rad);

      float tx = originX - (c * originX - s * originY);
      float ty = originY - (s * originX + c * originY);
      pushMultiplied(c, -s, tx, s, c, ty, 0.0F, 0.0F, 1.0F);
   }

   public void pushTranslation(float tx, float ty) {
      pushMultiplied(1.0F, 0.0F, tx, 0.0F, 1.0F, ty, 0.0F, 0.0F, 1.0F);
   }

   public void pushTranslationInv(float tx, float ty) {
      this.pushTranslation(-tx, -ty);
   }

   public void pushScale(float sx, float sy, float originX, float originY) {
      float translateX = originX - originX * sx;
      float translateY = originY - originY * sy;
      pushMultiplied(sx, 0.0F, translateX, 0.0F, sy, translateY, 0.0F, 0.0F, 1.0F);
   }

   public void pushScale(float scale, float originX, float originY) {
      this.pushScale(scale, scale, originX, originY);
   }

   public void replaceTop(float[] matrix) {
      if (matrix == null) {
         throw new IllegalArgumentException("matrix must not be null");
      } else if (matrix.length != 9) {
         throw new IllegalArgumentException("matrix must have length 9");
      } else {
         for (float value : matrix) {
            if (!Float.isFinite(value)) {
               throw new IllegalArgumentException("matrix entries must be finite");
            }
         }

         if (this.stack.isEmpty()) {
            throw new IllegalStateException("cannot replace top matrix on an empty stack");
         } else {
            float[] copy = obtainMatrix();
            System.arraycopy(matrix, 0, copy, 0, 9);
            this.freeMatrices.offerFirst(this.stack.pop());
            this.stack.push(copy);
         }
      }
   }

   public void pop() {
      if (this.stack.size() > 1) {
         this.freeMatrices.offerFirst(this.stack.pop());
      }
   }

   public void popN(int count) {
      for (int i = 0; i < count; i++) {
         if (this.stack.size() > 1) {
            this.freeMatrices.offerFirst(this.stack.pop());
         }
      }
   }

   public float[] current() {
      return this.stack.peek();
   }

   private float[] obtainMatrix() {
      float[] matrix = this.freeMatrices.pollFirst();
      return matrix != null ? matrix : new float[9];
   }

   private void pushMultiplied(float b0, float b1, float b2,
                               float b3, float b4, float b5,
                               float b6, float b7, float b8) {
      float[] a = this.stack.peek();
      float[] out = obtainMatrix();
      out[0] = a[0] * b0 + a[1] * b3 + a[2] * b6;
      out[1] = a[0] * b1 + a[1] * b4 + a[2] * b7;
      out[2] = a[0] * b2 + a[1] * b5 + a[2] * b8;
      out[3] = a[3] * b0 + a[4] * b3 + a[5] * b6;
      out[4] = a[3] * b1 + a[4] * b4 + a[5] * b7;
      out[5] = a[3] * b2 + a[4] * b5 + a[5] * b8;
      out[6] = a[6] * b0 + a[7] * b3 + a[8] * b6;
      out[7] = a[6] * b1 + a[7] * b4 + a[8] * b7;
      out[8] = a[6] * b2 + a[7] * b5 + a[8] * b8;
      this.stack.push(out);
   }
}
