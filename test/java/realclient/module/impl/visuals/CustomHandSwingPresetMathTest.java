package realclient.module.impl.visuals;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomHandSwingPresetMathTest {
   @Test
   void bonkReturnsToItsInitialPose() {
      assertEquals(0.0F, CustomHandSwingPresetMath.bonkProgress(0.0F), 1.0E-6F);
      assertEquals(0.0F, CustomHandSwingPresetMath.bonkProgress(1.0F), 1.0E-6F);
      assertTrue(Math.abs(CustomHandSwingPresetMath.bonkProgress(0.5F)) > 1.0E-4F);
   }

   @Test
   void rotate360CompletesOneFullTurnWithoutReturn() {
      assertEquals(0.0F, CustomHandSwingPresetMath.rotate360Progress(0.0F), 1.0E-6F);
      assertEquals(1.0F, CustomHandSwingPresetMath.rotate360Progress(1.0F), 1.0E-4F);
      assertTrue(CustomHandSwingPresetMath.rotate360Progress(0.5F) > 0.0F);
   }

   @Test
   void identifiesOnlyTheImportedPresets() {
      assertTrue(CustomHandSwingPresetMath.isSourcePreset("Боньк"));
      assertTrue(CustomHandSwingPresetMath.isSourcePreset("Вращение 360°"));
   }
}
