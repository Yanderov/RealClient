package realclient.module.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GuiManagerStateTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void restoresCompleteClickGuiStateAfterReopening() {
        File stateFile = temporaryDirectory.resolve("gui.cfg").toFile();
        GuiManager saved = new GuiManager(stateFile);
        saved.init();

        Map<Category, Float> scrolls = new EnumMap<>(Category.class);
        scrolls.put(Category.COMBAT, -12.5f);
        scrolls.put(Category.VISUALS, -84.25f);
        saved.saveGuiState(
                Category.DISPLAY,
                Category.VISUALS,
                "Custom World",
                scrolls,
                "category",
                -31.0f,
                -42.0f,
                -53.0f);

        GuiManager restored = new GuiManager(stateFile);
        restored.init();

        assertEquals(Category.DISPLAY, restored.getCurrentCategory());
        assertEquals(Category.VISUALS, restored.getLastModuleCategory());
        assertEquals("Custom World", restored.getCurrentModule());
        assertEquals("category", restored.getCurrentView());
        assertEquals(-12.5f, restored.getCategoryScroll(Category.COMBAT));
        assertEquals(-84.25f, restored.getCategoryScroll(Category.VISUALS));
        assertEquals(-31.0f, restored.getThemeScroll());
        assertEquals(-42.0f, restored.getClientScroll());
        assertEquals(-53.0f, restored.getSettingsScroll());
    }
}
