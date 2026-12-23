package realclient.wui.api.utils.render.fonts.msdf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/**
 * Metrics of a wonderful msdf font (same json as wonderful) plus the handle of the same atlas registered
 * in the client's FontRegistry, which does the actual drawing.
 */
public final class MsdfFont {
    private final String name;
    private final float lineHeight;
    private final float descender;
    private final Int2ObjectMap<Glyph> glyphs;
    private FontObject handle;
    private boolean registerFailed;

    static final class Glyph {
        final float advance;
        final float width;
        final float planeLeft;
        final boolean space;

        Glyph(int code, float advance, float planeLeft, float width) {
            this.advance = advance;
            this.planeLeft = planeLeft;
            this.width = width;
            this.space = Character.isSpaceChar(code);
        }

        float step(float size) {
            return width * (size - 1) + (space ? advance * size : 0);
        }
    }

    private MsdfFont(String name, float lineHeight, float descender, Int2ObjectMap<Glyph> glyphs) {
        this.name = name;
        this.lineHeight = lineHeight;
        this.descender = descender;
        this.glyphs = glyphs;
    }

    public static MsdfFont load(String name) throws Exception {
        String resource = "/assets/realclient/fonts/w_" + name + "/w_" + name + ".json";
        String json;
        try (InputStream in = MsdfFont.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("missing " + resource);
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject metrics = root.getAsJsonObject("metrics");
        float lineHeight = metrics.get("lineHeight").getAsFloat();
        float descender = metrics.get("descender").getAsFloat();
        Int2ObjectMap<Glyph> glyphs = new Int2ObjectOpenHashMap<>();
        JsonArray array = root.getAsJsonArray("glyphs");
        for (JsonElement element : array) {
            JsonObject g = element.getAsJsonObject();
            int code = g.get("unicode").getAsInt();
            float advance = g.has("advance") ? g.get("advance").getAsFloat() : 0f;
            float left = 0f;
            float width = 0f;
            if (g.has("planeBounds")) {
                JsonObject p = g.getAsJsonObject("planeBounds");
                left = p.get("left").getAsFloat();
                width = p.get("right").getAsFloat() - left;
            }
            glyphs.put(code, new Glyph(code, advance, left, width));
        }
        return new MsdfFont(name, lineHeight, descender, glyphs);
    }

    public String getName() {
        return name;
    }

    public float getLineHeight() {
        return lineHeight;
    }

    public float getBaselineHeight() {
        return lineHeight + descender;
    }

    Glyph glyph(int code) {
        return glyphs.get(code);
    }

    /** The atlas is registered with the client's fonts at startup; loading a texture mid-frame crashes the driver. */
    public FontObject handle() {
        if (handle == null && !registerFailed) {
            try {
                handle = FontRegistry.get("w_" + name);
            } catch (Throwable t) {
                registerFailed = true;
                System.err.println("[wui] font " + name + " missing: " + t.getMessage());
            }
        }
        return handle;
    }

    public float getWidth(String text, float size) {
        text = replaceSymbols(text);
        float width = 0.0f;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                i++;
                continue;
            }
            Glyph glyph = glyphs.get(c);
            if (glyph != null) {
                width += glyph.step(size);
            }
        }
        return width;
    }

    static String replaceSymbols(String text) {
        if (text == null) return "";
        int length = text.length();
        boolean needsMapping = false;
        for (int i = 0; i < length; i++) {
            if (text.charAt(i) > 127) {
                needsMapping = true;
                break;
            }
        }
        // Pure ASCII is the common case; the 27 chained replaces scanned it 27 times.
        if (!needsMapping) return text;
        StringBuilder out = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            out.append(switch (c) {
                case 'ᴀ' -> 'A'; case 'ʙ' -> 'B'; case 'ᴄ' -> 'C';
                case 'ᴅ' -> 'D'; case 'ᴇ' -> 'E'; case 'ғ', 'ꜰ' -> 'F';
                case 'ɢ' -> 'G'; case 'ʜ' -> 'H'; case 'ɪ' -> 'I';
                case 'ᴊ' -> 'J'; case 'ᴋ' -> 'K'; case 'ʟ' -> 'L';
                case 'ᴍ' -> 'M'; case 'ɴ' -> 'N'; case 'ᴏ' -> 'O';
                case 'ᴘ' -> 'P'; case 'ǫ' -> 'Q'; case 'ʀ' -> 'R';
                case 'ꜱ' -> 'S'; case 'ᴛ' -> 'T'; case 'ᴜ' -> 'U';
                case 'ᴠ' -> 'V'; case 'ᴡ' -> 'W'; case 'ʏ' -> 'Y';
                case 'ᴢ' -> 'Z';
                default -> c;
            });
        }
        return out.toString();
    }
}
