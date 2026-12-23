package realclient.module.impl.delta;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class DeltaUseTrackerNametagIntegrationTest {
    private static final Path TRACKER = Path.of(
            "main/java/realclient/module/impl/delta/DeltaUseTracker.java");
    private static final Path NAMETAGS = Path.of(
            "main/java/realclient/module/impl/visuals/Nametags.java");

    @Test
    void trackerOnlyProvidesEffectDataAndDoesNotRenderItsOwnTags() throws Exception {
        String source = Files.readString(TRACKER);

        assertTrue(source.contains("getTrackedPotionEffects(int entityId)"));
        assertFalse(source.contains("EventScreenPre"));
        assertFalse(source.contains("private void onRender("));
        assertFalse(source.contains("worldSpaceToScreenSpace"));
    }

    @Test
    void nametagOwnsTogglePlacementAndStyleSpecificRendering() throws Exception {
        String source = Files.readString(NAMETAGS);

        assertTrue(source.contains("new BooleanSetting(\"Эффекты зелий\", true)"));
        assertTrue(source.contains("tag.potionEffects.addAll(DeltaUseTracker.getTrackedPotionEffects"));

        String normal = methodBody(source, "private void drawZxPotionEffects");
        assertTrue(normal.contains("tag.boxMaxY + ZX_TAG_VERTICAL_GAP"));
        assertTrue(normal.contains("drawZxText("));
        assertFalse(normal.contains("renderer.rect("));

        String classic = methodBody(source, "private float drawClassicReferencePotionEffects");
        assertTrue(classic.contains("CLASSIC_REF_NAME_FONT_SIZE"));
        assertTrue(classic.contains("CLASSIC_REF_NAME_PAD_H"));
        assertTrue(classic.contains("drawClassicReferencePill("));
        assertTrue(source.contains("tag, tag.footY + CLASSIC_REF_LAYER_GAP"));
    }

    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "Missing method: " + signature);
        int open = source.indexOf('{', start);
        int depth = 0;
        for (int index = open; index < source.length(); index++) {
            char current = source.charAt(index);
            if (current == '{') depth++;
            if (current == '}' && --depth == 0) return source.substring(open, index + 1);
        }
        throw new AssertionError("Unbalanced method: " + signature);
    }
}
