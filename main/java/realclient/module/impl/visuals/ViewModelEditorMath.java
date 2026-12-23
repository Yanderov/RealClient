package realclient.module.impl.visuals;

public final class ViewModelEditorMath {
   private static final double MIN_DETERMINANT = 1.0E-5;

   private ViewModelEditorMath() {
   }

   public static OffsetDelta solveDrag(double screenDeltaX, double screenDeltaY,
                                       ProjectionBasis basis, int screenHeight,
                                       double maximumStep) {
      double max = Math.max(0.001, Math.abs(maximumStep));
      if (basis != null && basis.isFinite()) {
         double determinant = basis.screenXPerOffsetX * basis.screenYPerOffsetY
                 - basis.screenXPerOffsetY * basis.screenYPerOffsetX;
         if (Double.isFinite(determinant) && Math.abs(determinant) >= MIN_DETERMINANT) {
            double offsetX = (screenDeltaX * basis.screenYPerOffsetY
                    - screenDeltaY * basis.screenXPerOffsetY) / determinant;
            double offsetY = (basis.screenXPerOffsetX * screenDeltaY
                    - basis.screenYPerOffsetX * screenDeltaX) / determinant;
            return limited(offsetX, offsetY, max);
         }
      }

      double pixels = Math.max(1.0, screenHeight);
      return limited(screenDeltaX * 2.0 / pixels, -screenDeltaY * 2.0 / pixels, max);
   }

   public static double wrapDegrees(double value) {
      if (!Double.isFinite(value)) return 0.0;
      double wrapped = value % 360.0;
      if (wrapped >= 180.0) wrapped -= 360.0;
      if (wrapped < -180.0) wrapped += 360.0;
      return wrapped;
   }

   public static ArcballDelta solveArcball(double previousX, double previousY,
                                           double currentX, double currentY,
                                           double centerX, double centerY,
                                           double radius, double maximumDegrees) {
      double safeRadius = Math.max(24.0, Math.abs(radius));
      double[] from = arcballPoint(previousX, previousY, centerX, centerY, safeRadius);
      double[] to = arcballPoint(currentX, currentY, centerX, centerY, safeRadius);

      double axisX = from[1] * to[2] - from[2] * to[1];
      double axisY = from[2] * to[0] - from[0] * to[2];
      double axisZ = from[0] * to[1] - from[1] * to[0];
      double axisLength = Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
      double dot = Math.max(-1.0, Math.min(1.0,
              from[0] * to[0] + from[1] * to[1] + from[2] * to[2]));
      if (!Double.isFinite(axisLength) || axisLength < 1.0E-7) return ArcballDelta.ZERO;

      double angle = Math.toDegrees(Math.atan2(axisLength, dot));
      double limit = Math.max(0.1, Math.abs(maximumDegrees));
      angle = Math.min(angle, limit);
      double multiplier = angle / axisLength;
      return new ArcballDelta(axisX * multiplier, axisY * multiplier, axisZ * multiplier);
   }

   private static double[] arcballPoint(double screenX, double screenY,
                                        double centerX, double centerY, double radius) {
      double x = (screenX - centerX) / radius;
      double y = (centerY - screenY) / radius;
      double lengthSquared = x * x + y * y;
      if (lengthSquared <= 1.0) {
         return new double[]{x, y, Math.sqrt(Math.max(0.0, 1.0 - lengthSquared))};
      }

      double inverseLength = 1.0 / Math.sqrt(lengthSquared);
      return new double[]{x * inverseLength, y * inverseLength, 0.0};
   }

   public static int chooseProjectedBounds(double screenX, double screenY, ScreenBounds[] bounds,
                                           int preferredIndex, double margin) {
      if (bounds == null) return -1;
      int bestIndex = -1;
      double bestScore = Double.POSITIVE_INFINITY;
      for (int index = 0; index < bounds.length; index++) {
         ScreenBounds candidate = bounds[index];
         if (candidate == null || !candidate.contains(screenX, screenY, margin)) continue;
         double score = candidate.normalizedDistanceSquared(screenX, screenY);
         if (index == preferredIndex) score -= 0.06;
         if (score < bestScore) {
            bestScore = score;
            bestIndex = index;
         }
      }
      return bestIndex;
   }

   private static OffsetDelta limited(double x, double y, double maximumStep) {
      if (!Double.isFinite(x) || !Double.isFinite(y)) return new OffsetDelta(0.0, 0.0);
      double length = Math.hypot(x, y);
      if (length > maximumStep) {
         double multiplier = maximumStep / length;
         x *= multiplier;
         y *= multiplier;
      }
      return new OffsetDelta(x, y);
   }

   public record ProjectionBasis(double screenXPerOffsetX, double screenYPerOffsetX,
                                 double screenXPerOffsetY, double screenYPerOffsetY) {
      private boolean isFinite() {
         return Double.isFinite(screenXPerOffsetX) && Double.isFinite(screenYPerOffsetX)
                 && Double.isFinite(screenXPerOffsetY) && Double.isFinite(screenYPerOffsetY);
      }
   }

   public record OffsetDelta(double x, double y) {
   }

   public record ArcballDelta(double xDegrees, double yDegrees, double zDegrees) {
      public static final ArcballDelta ZERO = new ArcballDelta(0.0, 0.0, 0.0);

      public double angleDegrees() {
         return Math.sqrt(xDegrees * xDegrees + yDegrees * yDegrees + zDegrees * zDegrees);
      }
   }

   public record ScreenBounds(double minX, double minY, double maxX, double maxY) {
      public double centerX() {
         return (minX + maxX) * 0.5;
      }

      public double centerY() {
         return (minY + maxY) * 0.5;
      }

      public double trackballRadius() {
         return Math.max(32.0, Math.max(maxX - minX, maxY - minY) * 0.55);
      }

      public boolean contains(double x, double y, double margin) {
         return x >= minX - margin && x <= maxX + margin
                 && y >= minY - margin && y <= maxY + margin;
      }

      public double normalizedDistanceSquared(double x, double y) {
         double halfWidth = Math.max(1.0, (maxX - minX) * 0.5);
         double halfHeight = Math.max(1.0, (maxY - minY) * 0.5);
         double dx = (x - (minX + maxX) * 0.5) / halfWidth;
         double dy = (y - (minY + maxY) * 0.5) / halfHeight;
         return dx * dx + dy * dy;
      }
   }
}
