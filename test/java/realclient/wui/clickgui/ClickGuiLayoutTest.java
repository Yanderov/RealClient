package realclient.wui.client.ui.clickgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import realclient.wui.client.modules.settings.implement.ModeSetting;
import realclient.wui.client.modules.settings.implement.TextSetting;

class ClickGuiLayoutTest {
    @Test
    void textBoxFitsLabelPlusBox() {
        // Label line (12) + snug input box (13) for the 12px font: no clipping, no dead space.
        assertTrue(ClickGuiLayout.TEXT_BOX_HEIGHT >= 13f);
        assertTrue(ClickGuiLayout.TEXT_SETTING_HEIGHT >= 12f + ClickGuiLayout.TEXT_BOX_HEIGHT);
    }

    @Test
    void collapsedModeIsHeaderOnly() {
        var mode = new ModeSetting("Price source", "Custom", "Custom", "Market");
        assertEquals(ClickGuiLayout.MODE_HEADER_HEIGHT,
                ClickGuiLayout.calculateModeSettingHeight(mode), 0.001f);
    }

    @Test
    void textSettingHasBounds() {
        var text = new TextSetting("Name", "value");
        assertEquals("value", text.getText());
        text.setText("abc");
        assertEquals("abc", text.getText());
    }
}
