package vesence.wui.client.ui.clickgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import vesence.wui.client.modules.settings.implement.ModeSetting;
import vesence.wui.client.modules.settings.implement.TextSetting;

class ClickGuiLayoutTest {
    @Test
    void textBoxFitsLabelPlusBox() {
        // Label line (12) + input box must fit the 12px font: no half-cut text.
        assertTrue(ClickGuiLayout.TEXT_BOX_HEIGHT >= 15f);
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
