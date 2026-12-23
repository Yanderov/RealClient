package realclient.renderengine.utils.animation.impl;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.utils.animation.Animation;
import realclient.renderengine.utils.animation.Direction;

@Environment(EnvType.CLIENT)
public class EaseInOutQuad extends Animation {
   public EaseInOutQuad(int ms, double endPoint) {
      super(ms, endPoint);
   }

   public EaseInOutQuad(int ms, double endPoint, Direction direction) {
      super(ms, endPoint, direction);
   }

   @Override
   protected double getEquation(double x1) {
      double x = x1 / this.duration;
      return x < 0.5 ? 2.0 * Math.pow(x, 2.0) : 1.0 - Math.pow(-2.0 * x + 2.0, 2.0) / 2.0;
   }
}
