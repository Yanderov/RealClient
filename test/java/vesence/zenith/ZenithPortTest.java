package vesence.zenith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import vesence.zenith.setting.FloatSetting;
import vesence.zenith.setting.ModeSetting;
import vesence.zenith.setting.MultiSelectSetting;

class ZenithPortTest {
    @Test
    void crystalAuraKeepsOnlyGrimAndReallyWorldPresets() {
        assertEquals(2, CrystalConfig.CRYSTAL_CONFIGS.length);
        assertFalse(CrystalConfig.CRYSTAL_CONFIG.reallyWorld());
        assertTrue(CrystalConfig.CRYSTAL_CONFIG2.reallyWorld());
    }

    @Test
    void presetModeSettingIsIndexBased() {
        ModeSetting preset = new ModeSetting("Пресет", "Grim", "Grim", "ReallyWorld");
        assertEquals(0, preset.getIndex());
        preset.set("ReallyWorld");
        assertEquals(1, preset.getIndex());
        assertTrue(preset.isSelected("ReallyWorld"));
        preset.set("DonutSMP");
        assertEquals(1, preset.getIndex());
    }

    @Test
    void multiSelectAnswersByIndexAndName() {
        MultiSelectSetting select = new MultiSelectSetting("Триггеры",
                new MultiSelectSetting.Option("Кристалл", true),
                new MultiSelectSetting.Option("TNT", false));
        assertTrue(select.isValidValue(0));
        assertFalse(select.isValidValue(1));
        assertFalse(select.isValidValue(5));
        assertTrue(select.isValidText("Кристалл"));
    }

    @Test
    void floatSettingExposesFloatValue() {
        FloatSetting setting = new FloatSetting("Здоровье", 4.0F, 2.0F, 20.0F, 0.5F);
        assertEquals(4.0F, setting.getValue());
    }

    @Test
    void rotationAngleDeltaWrapsAroundHalfTurn() {
        RotationAngle a = new RotationAngle(170.0F, 0.0F);
        RotationAngle b = new RotationAngle(-170.0F, 10.0F);
        Vec2 delta = a.deltaTo(b);
        assertEquals(20.0F, delta.getX(), 1.0E-4F);
        assertEquals(10.0F, delta.getY(), 1.0E-4F);
    }

    @Test
    void worldRenderAlphaMultiplierKeepsColor() {
        int argb = 0xFF336699;
        int half = ZWorldRender.multiplyAlpha(argb, 0.5F);
        assertEquals(0x336699, half & 0xFFFFFF);
        assertEquals(128, (half >>> 24) & 0xFF);
    }
}
