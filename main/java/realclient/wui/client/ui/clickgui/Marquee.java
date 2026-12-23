package realclient.wui.client.ui.clickgui;

import net.minecraft.client.util.math.MatrixStack;
import realclient.wui.api.utils.render.fonts.msdf.Font;
import realclient.wui.api.utils.scissor.ScissorUtils;

/**
 * Text that does not fit is never cut with "...": it is clipped to its box and slowly slides to the left to show
 * the end, waits, and slides back (ping-pong with pauses at both ends).
 */
public final class Marquee {
    private static final float SPEED = 14f;      // px per second
    private static final float PAUSE = 1.1f;     // seconds at each end
    private static final float THRESHOLD = 0.75f;

    private Marquee() {
    }

    /** @return true when the text overflows {@code maxWidth} and is being scrolled. */
    public static boolean draw(Font font, MatrixStack matrix, String text, float x, float y, float maxWidth, int color) {
        if (text == null || text.isEmpty() || maxWidth <= 0f) {
            return false;
        }
        float overflow = font.getWidth(text) - maxWidth;
        if (overflow <= THRESHOLD) {
            font.draw(matrix, text, x, y, color);
            return false;
        }
        float offset = offset(text, overflow);
        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(x, y - 2.0f, maxWidth, font.getHeight() + 4.0f);
        font.draw(matrix, text, x - offset, y, color);
        ScissorUtils.pop();
        return true;
    }

    /** Current scroll offset in pixels for a text overflowing by {@code overflow}. */
    public static float offset(String key, float overflow) {
        float travel = overflow / SPEED;
        float cycle = (travel + PAUSE) * 2f;
        // desync different labels a bit so a column of long names doesn't move in lockstep
        float shift = (Math.abs(key.hashCode()) % 1000) / 1000f * 0.6f;
        float t = (float) ((System.nanoTime() / 1_000_000_000.0 + shift) % cycle);
        float p;
        if (t < PAUSE) {
            p = 0f;
        } else if (t < PAUSE + travel) {
            p = (t - PAUSE) / travel;
        } else if (t < PAUSE * 2f + travel) {
            p = 1f;
        } else {
            p = 1f - (t - PAUSE * 2f - travel) / travel;
        }
        float eased = p * p * (3f - 2f * p);
        return overflow * eased;
    }
}
