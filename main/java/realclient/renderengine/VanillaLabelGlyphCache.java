package realclient.renderengine;

import java.util.LinkedHashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.entity.decoration.DisplayEntity;
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public final class VanillaLabelGlyphCache {
    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_WIDTH_ENTRIES = 4096;
    private static final int MAX_DISPLAY_ENTRIES = 4096;
    private static final int MAX_TRACKED_DISPLAY_LINES = 16384;
    private static final LinkedHashMap<Key, TextRenderer.GlyphDrawable> CACHE =
            new LinkedHashMap<>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Key, TextRenderer.GlyphDrawable> eldest) {
                    return size() > MAX_ENTRIES;
                }
            };
    private static final LinkedHashMap<WidthKey, Integer> WIDTH_CACHE =
            new LinkedHashMap<>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<WidthKey, Integer> eldest) {
                    return size() > MAX_WIDTH_ENTRIES;
                }
            };
    private static final LinkedHashMap<OrderedKey, TextRenderer.GlyphDrawable> DISPLAY_CACHE =
            new LinkedHashMap<>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<OrderedKey, TextRenderer.GlyphDrawable> eldest) {
                    return size() > MAX_DISPLAY_ENTRIES;
                }
            };
    private static final IdentityHashMap<OrderedText, Boolean> DISPLAY_LINES = new IdentityHashMap<>();
    private static final Key KEY_LOOKUP = new Key();
    private static final WidthKey WIDTH_LOOKUP = new WidthKey();
    private static final OrderedKey ORDERED_LOOKUP = new OrderedKey();

    private static boolean renderingLabels;
    private static Language language = Language.getInstance();

    private VanillaLabelGlyphCache() {
    }

    public static void beginLabelBatch() {
        validateLanguage();
        renderingLabels = true;
    }

    public static void endLabelBatch() {
        renderingLabels = false;
    }

    public static boolean drawLabel(TextRenderer renderer, Text text, float x, float y,
                                    int color, boolean shadow, Matrix4f matrix,
                                    VertexConsumerProvider consumers,
                                    TextRenderer.TextLayerType layerType,
                                    int backgroundColor, int light) {
        if (!renderingLabels || text == null) return false;
        TextRenderer.GlyphDrawable cached = CACHE.get(KEY_LOOKUP.set(renderer, text,
                Float.floatToIntBits(x), Float.floatToIntBits(y), color, shadow, false, backgroundColor));
        if (cached != null) {
            cached.draw(TextRenderer.GlyphDrawer.drawing(consumers, matrix, layerType, light));
            return true;
        }

        if (containsObfuscatedText(text)) return false;

        TextRenderer.GlyphDrawable prepared =
                renderer.prepare(text.asOrderedText(), x, y, color, shadow, false, backgroundColor);

        CACHE.put(new Key(renderer, text.copy(), Float.floatToIntBits(x), Float.floatToIntBits(y),
                color, shadow, false, backgroundColor), prepared);
        prepared.draw(TextRenderer.GlyphDrawer.drawing(consumers, matrix, layerType, light));
        return true;
    }

    public static int getWidth(TextRenderer renderer, StringVisitable visitable) {
        if (!(visitable instanceof Text text)) {
            return renderer.getWidth(visitable);
        }
        validateLanguage();
        Integer cached = WIDTH_CACHE.get(WIDTH_LOOKUP.set(renderer, text));
        if (cached != null) return cached;
        int width = renderer.getWidth(visitable);
        WIDTH_CACHE.put(new WidthKey(renderer, text.copy()), width);
        return width;
    }

    public static void registerTextDisplayLines(DisplayEntity.TextDisplayEntity.TextLines textLines) {
        if (textLines == null) return;
        if (DISPLAY_LINES.size() > MAX_TRACKED_DISPLAY_LINES) {
            DISPLAY_LINES.clear();
            DISPLAY_CACHE.clear();
        }
        List<DisplayEntity.TextDisplayEntity.TextLine> lines = textLines.lines();
        for (int i = 0; i < lines.size(); i++) {
            OrderedText contents = lines.get(i).contents();
            if (contents != null) DISPLAY_LINES.put(contents, Boolean.TRUE);
        }
    }

    public static TextRenderer.GlyphDrawable prepareTextDisplay(TextRenderer renderer, OrderedText orderedText,
                                                                 float x, float y, int color, boolean shadow,
                                                                 boolean inverse, int backgroundColor) {
        if (orderedText == null || !DISPLAY_LINES.containsKey(orderedText)) {
            return renderer.prepare(orderedText, x, y, color, shadow, inverse, backgroundColor);
        }
        validateLanguage();
        TextRenderer.GlyphDrawable cached = DISPLAY_CACHE.get(ORDERED_LOOKUP.set(renderer, orderedText,
                Float.floatToIntBits(x), Float.floatToIntBits(y), color, shadow, inverse, backgroundColor));
        if (cached != null) return cached;
        if (containsObfuscatedText(orderedText)) {
            return renderer.prepare(orderedText, x, y, color, shadow, inverse, backgroundColor);
        }
        TextRenderer.GlyphDrawable prepared =
                renderer.prepare(orderedText, x, y, color, shadow, inverse, backgroundColor);
        DISPLAY_CACHE.put(new OrderedKey(renderer, orderedText, Float.floatToIntBits(x),
                Float.floatToIntBits(y), color, shadow, inverse, backgroundColor), prepared);
        return prepared;
    }

    private static void validateLanguage() {
        Language currentLanguage = Language.getInstance();
        if (language != currentLanguage) {
            clear();
            language = currentLanguage;
        }
    }

    private static boolean containsObfuscatedText(Text text) {
        Optional<Boolean> result = text.visit((style, value) ->
                style.isObfuscated() ? Optional.of(Boolean.TRUE) : Optional.empty(), Style.EMPTY);
        return result.orElse(Boolean.FALSE);
    }

    private static boolean containsObfuscatedText(OrderedText text) {
        return !text.accept((index, style, codePoint) -> !style.isObfuscated());
    }

    public static void clear() {
        CACHE.clear();
        WIDTH_CACHE.clear();
        DISPLAY_CACHE.clear();
        DISPLAY_LINES.clear();
        renderingLabels = false;
    }

    private static final class Key {
        private TextRenderer renderer;
        private Text text;
        private int x;
        private int y;
        private int color;
        private boolean shadow;
        private boolean inverse;
        private int backgroundColor;
        private int hash;

        Key() {
        }

        Key(TextRenderer renderer, Text text, int x, int y, int color,
            boolean shadow, boolean inverse, int backgroundColor) {
            set(renderer, text, x, y, color, shadow, inverse, backgroundColor);
        }

        Key set(TextRenderer renderer, Text text, int x, int y, int color,
                boolean shadow, boolean inverse, int backgroundColor) {
            this.renderer = renderer;
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
            this.shadow = shadow;
            this.inverse = inverse;
            this.backgroundColor = backgroundColor;
            int result = System.identityHashCode(renderer);
            result = 31 * result + text.hashCode();
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + color;
            result = 31 * result + Boolean.hashCode(shadow);
            result = 31 * result + Boolean.hashCode(inverse);
            this.hash = 31 * result + backgroundColor;
            return this;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Key key)) return false;
            return renderer == key.renderer && x == key.x && y == key.y && color == key.color
                    && shadow == key.shadow && inverse == key.inverse
                    && backgroundColor == key.backgroundColor && text.equals(key.text);
        }
    }

    private static final class WidthKey {
        private TextRenderer renderer;
        private Text text;
        private int hash;

        WidthKey() {
        }

        WidthKey(TextRenderer renderer, Text text) {
            set(renderer, text);
        }

        WidthKey set(TextRenderer renderer, Text text) {
            this.renderer = renderer;
            this.text = text;
            this.hash = 31 * System.identityHashCode(renderer) + text.hashCode();
            return this;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof WidthKey key)) return false;
            return renderer == key.renderer && text.equals(key.text);
        }
    }

    private static final class OrderedKey {
        private TextRenderer renderer;
        private OrderedText text;
        private int x;
        private int y;
        private int color;
        private boolean shadow;
        private boolean inverse;
        private int backgroundColor;
        private int hash;

        OrderedKey() {
        }

        OrderedKey(TextRenderer renderer, OrderedText text, int x, int y, int color,
                   boolean shadow, boolean inverse, int backgroundColor) {
            set(renderer, text, x, y, color, shadow, inverse, backgroundColor);
        }

        OrderedKey set(TextRenderer renderer, OrderedText text, int x, int y, int color,
                       boolean shadow, boolean inverse, int backgroundColor) {
            this.renderer = renderer;
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
            this.shadow = shadow;
            this.inverse = inverse;
            this.backgroundColor = backgroundColor;
            int result = 31 * System.identityHashCode(renderer) + System.identityHashCode(text);
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + color;
            result = 31 * result + Boolean.hashCode(shadow);
            result = 31 * result + Boolean.hashCode(inverse);
            this.hash = 31 * result + backgroundColor;
            return this;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof OrderedKey key)) return false;
            return renderer == key.renderer && text == key.text && x == key.x && y == key.y
                    && color == key.color && shadow == key.shadow && inverse == key.inverse
                    && backgroundColor == key.backgroundColor;
        }
    }

}
