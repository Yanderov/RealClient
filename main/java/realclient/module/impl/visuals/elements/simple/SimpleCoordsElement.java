package realclient.module.impl.visuals.elements.simple;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;
import realclient.utils.render.ttf.TtfFonts;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public class SimpleCoordsElement extends HudElement {

    private static final float PANEL_PAD = 6f;
    private static final float ICON_COL_W = 35f;
    private static final float COL_GAP = 8f;
    private static final float HEADER_H = 38f;
    private static final float TITLE_SIZE = 33f;
    private static final int PILL_ALPHA = 12;

    private static final float PILL_ICON_X = 11f;
    private static final float PILL_TEXT_X = 34f;
    private static final float PILL_RIGHT_PAD = 15f;
    private static final float PILL_GAP = 9f;
    private static final float PILL_START_OFFSET = 7f;

    private static final String INFO_GLYPH = "n";
    private static final String BPS_GLYPH = "j";
    private static final String COORDS_GLYPH = "y";

    private final Animation2 widthAnim = new Animation2();
    private float boundsW = 255f;

    public SimpleCoordsElement() {
        super("Informations", 10f, 40f);
        widthAnim.set(255f);
    }

    @Override
    public void render(Renderer2D r, FontObject font, int screenWidth, int screenHeight, DrawContext ctx) {

    }

    private float getBps(MinecraftClient mc) {
        if (mc.player == null) return 0f;
        double dx = mc.player.getVelocity().x;
        double dz = mc.player.getVelocity().z;
        return Math.round((float) (Math.sqrt(dx * dx + dz * dz) * 20f) * 10f) / 10f;
    }

    @Override
    public float getWidth(Renderer2D r, FontObject font) {
        return boundsW;
    }

    @Override
    public float getHeight(Renderer2D r, FontObject font) {
        return PANEL_PAD * 2f + HEADER_H;
    }

    @Override
    public float getEffectiveWidth(Renderer2D r, FontObject font) {
        return (float) widthAnim.get();
    }
}
