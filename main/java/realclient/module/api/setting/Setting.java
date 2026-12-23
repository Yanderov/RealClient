package realclient.module.api.setting;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.RealClient;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;

@Environment(EnvType.CLIENT)
public class Setting<T> extends Config {
   public String name;
   public Supplier<Boolean> hidden = () -> false;
   public Animation2 visibilityAnim = new Animation2();
   private boolean visibilityInitialized;
   private long visibilityFrame = Long.MIN_VALUE;
   private float cachedVisibility = 1.0f;

   public Setting() {
      visibilityAnim.set(1.0);
   }

   public Setting(String name) {
      this.name = name;
      visibilityAnim.set(1.0);
   }

   public T get() {
      return null;
   }

   public float getVisibility() {
      long frame = RealClient.isModInitialized()
            ? RealClient.getRenderFrameId()
            : Long.MIN_VALUE;
      if (frame != Long.MIN_VALUE && this.visibilityFrame == frame) {
         return this.cachedVisibility;
      }

      boolean isHidden;
      try {
         isHidden = Boolean.TRUE.equals(this.hidden.get());
      } catch (RuntimeException ignored) {
         isHidden = false;
      }
      double target = isHidden ? 0.0 : 1.0;
      if (!this.visibilityInitialized) {
         this.visibilityAnim.set(target);
         this.visibilityInitialized = true;
      } else {
         this.visibilityAnim.update();
         if (Math.abs(this.visibilityAnim.getToValue() - target) > 1.0E-4) {
            this.visibilityAnim.run(target, isHidden ? 0.22 : 0.28, Easings.CUBIC_OUT);
         }
      }
      this.cachedVisibility =
            Math.max(0.0f, Math.min(1.0f, this.visibilityAnim.get()));
      this.visibilityFrame = frame;
      return this.cachedVisibility;
   }

   public float getLayoutGap(float gap) {
      return Math.max(0.0f, gap) * getVisibility();
   }
}
