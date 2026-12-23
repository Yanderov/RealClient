package realclient.module.impl.combat.newreleon;

import net.minecraft.client.gui.DrawContext;

public final class NEWRender2D {
    private static final ThreadLocal<DrawContext> CONTEXT = new ThreadLocal<>();

    private NEWRender2D() {
    }

    static void begin(DrawContext context) {
        CONTEXT.set(context);
    }

    static void end() {
        CONTEXT.remove();
    }

    public static NEWOutline360Range outline360Range(float start, float end, int color) {
        return new NEWOutline360Range(start, end, color);
    }

    public static void outline360(float x, float y, float width, float height,
                                  float radius, float lineWidth, int color,
                                  NEWOutline360Range range) {
        DrawContext context = CONTEXT.get();
        if (context == null || radius <= 0.0F || range == null) return;
        double centerX = x + width * 0.5;
        double centerY = y + height * 0.5;
        int samples = Math.max(90, (int) Math.ceil(Math.abs(range.end - range.start) * radius / 45.0F));
        int size = Math.max(1, Math.round(lineWidth));
        for (int i = 0; i <= samples; i++) {
            double angle = Math.toRadians(range.start + (range.end - range.start) * i / samples);
            int px = (int) Math.round(centerX + Math.cos(angle) * radius);
            int py = (int) Math.round(centerY + Math.sin(angle) * radius);
            context.fill(px - size / 2, py - size / 2, px - size / 2 + size, py - size / 2 + size, color);
        }
    }

    public record NEWOutline360Range(float start, float end, int color) { }
}
