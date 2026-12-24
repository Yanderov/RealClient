package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.client.gui.DrawContext;
import realclient.module.impl.combat.aura.event.AuraEvent;

public record DrawEvent(DrawContext graphics, float partialTicks, NEWLayer layer) implements AuraEvent {
    public DrawEvent(DrawContext graphics, float partialTicks) {
        this(graphics, partialTicks, NEWLayer.GAME);
    }

    public DrawContext getGraphics() {
        return graphics;
    }

    public float getPartialTicks() {
        return partialTicks;
    }

    public NEWLayer getLayer() {
        return layer;
    }

    public boolean isScreenBackgroundLayer() {
        return layer == NEWLayer.SCREEN_BACKGROUND;
    }

    public enum NEWLayer {
        GAME,
        SCREEN_BACKGROUND,
        CHAT_OVERLAY
    }
}
