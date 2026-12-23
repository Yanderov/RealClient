package realclient.zenith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

class ZenithPortTest {
    @Test
    void crystalAuraKeepsOnlyGrimAndReallyWorldPresets() {
        assertEquals(2, CrystalConfig.CRYSTAL_CONFIGS.length);
        assertFalse(CrystalConfig.CRYSTAL_CONFIG.reallyWorld());
        assertTrue(CrystalConfig.CRYSTAL_CONFIG2.reallyWorld());
    }

    @Test
    void presetModeSettingIsIndexBased() {
        // Main ModeSetting (zenith adapter removed): index/currentMode stay in sync.
        ModeSetting preset = new ModeSetting("Пресет", "Grim", "Grim", "ReallyWorld");
        assertEquals(0, preset.index);
        preset.currentMode = "ReallyWorld";
        preset.index = preset.modes.indexOf("ReallyWorld");
        assertEquals(1, preset.index);
        assertTrue(preset.is("ReallyWorld"));
    }

    @Test
    void multiSelectAnswersByIndexAndName() {
        MultiBooleanSetting select = new MultiBooleanSetting("Триггеры",
                new BooleanSetting("Кристалл", true),
                new BooleanSetting("TNT", false));
        assertTrue(select.settings.get(0).get());
        assertFalse(select.settings.get(1).get());
        assertTrue(select.get("Кристалл"));
        assertFalse(select.get("TNT"));
    }

    @Test
    void floatSettingExposesFloatValue() {
        SliderSetting setting = new SliderSetting("Здоровье", 4.0, 2.0, 20.0, 0.5);
        assertEquals(4.0F, setting.get().floatValue());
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
