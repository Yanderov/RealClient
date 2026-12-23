package realclient.module.impl.visuals;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewModelEditorMathTest {
   @Test
   void solvesRotatedProjectionBasis() {
      var basis = new ViewModelEditorMath.ProjectionBasis(0.0, 100.0, -200.0, 0.0);
      var delta = ViewModelEditorMath.solveDrag(-40.0, 30.0, basis, 1080, 1.0);
      assertEquals(0.3, delta.x(), 1.0E-9);
      assertEquals(0.2, delta.y(), 1.0E-9);
   }

   @Test
   void singularBasisFallsBackToStableScreenAxes() {
      var basis = new ViewModelEditorMath.ProjectionBasis(10.0, 10.0, 20.0, 20.0);
      var delta = ViewModelEditorMath.solveDrag(54.0, -27.0, basis, 1080, 1.0);
      assertEquals(0.1, delta.x(), 1.0E-9);
      assertEquals(0.05, delta.y(), 1.0E-9);
   }

   @Test
   void limitsLargeFrameJumpsWithoutChangingDirection() {
      var delta = ViewModelEditorMath.solveDrag(10000.0, 0.0, null, 1080, 0.15);
      assertEquals(0.15, delta.x(), 1.0E-9);
      assertEquals(0.0, delta.y(), 1.0E-9);
      assertTrue(Math.hypot(delta.x(), delta.y()) <= 0.1500001);
   }

   @Test
   void wrapsRotationInsteadOfStickingAtSliderLimit() {
      assertEquals(-179.0, ViewModelEditorMath.wrapDegrees(181.0), 1.0E-9);
      assertEquals(179.0, ViewModelEditorMath.wrapDegrees(-181.0), 1.0E-9);
      assertEquals(0.0, ViewModelEditorMath.wrapDegrees(Double.NaN), 1.0E-9);
   }

   @Test
   void arcballReadsPitchYawAndRollFromCursorGeometry() {
      var yaw = ViewModelEditorMath.solveArcball(0.0, 0.0, 20.0, 0.0,
              0.0, 0.0, 100.0, 30.0);
      assertEquals(0.0, yaw.xDegrees(), 1.0E-9);
      assertTrue(yaw.yDegrees() > 0.0);
      assertEquals(0.0, yaw.zDegrees(), 1.0E-9);

      var pitch = ViewModelEditorMath.solveArcball(0.0, 0.0, 0.0, 20.0,
              0.0, 0.0, 100.0, 30.0);
      assertTrue(pitch.xDegrees() > 0.0);
      assertEquals(0.0, pitch.yDegrees(), 1.0E-9);

      var roll = ViewModelEditorMath.solveArcball(100.0, 0.0, 0.0, -100.0,
              0.0, 0.0, 100.0, 25.0);
      assertEquals(0.0, roll.xDegrees(), 1.0E-9);
      assertEquals(0.0, roll.yDegrees(), 1.0E-9);
      assertTrue(roll.zDegrees() > 0.0);
      assertEquals(25.0, roll.angleDegrees(), 1.0E-9);

      var unchanged = ViewModelEditorMath.solveArcball(40.0, 20.0, 40.0, 20.0,
              0.0, 0.0, 100.0, 30.0);
      assertEquals(0.0, unchanged.angleDegrees(), 1.0E-9);
   }

   @Test
   void projectedSelectionCanSwitchAwayFromOverlappingPreferredHand() {
      var offHand = new ViewModelEditorMath.ScreenBounds(0.0, 0.0, 100.0, 100.0);
      var mainHand = new ViewModelEditorMath.ScreenBounds(40.0, 0.0, 140.0, 100.0);
      int chosen = ViewModelEditorMath.chooseProjectedBounds(
              20.0, 50.0, new ViewModelEditorMath.ScreenBounds[]{offHand, mainHand}, 1, 0.0);
      assertEquals(0, chosen);
   }

   @Test
   void projectedSelectionUsesPreferenceOnlyAsOverlapTieBreaker() {
      var sameArea = new ViewModelEditorMath.ScreenBounds(0.0, 0.0, 100.0, 100.0);
      int chosen = ViewModelEditorMath.chooseProjectedBounds(
              50.0, 50.0, new ViewModelEditorMath.ScreenBounds[]{sameArea, sameArea}, 1, 0.0);
      assertEquals(1, chosen);
      assertEquals(-1, ViewModelEditorMath.chooseProjectedBounds(
              200.0, 200.0, new ViewModelEditorMath.ScreenBounds[]{sameArea}, -1, 2.0));
   }
}
