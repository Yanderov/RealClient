package realclient.module.impl.combat.aura.event.impl;

import net.minecraft.client.gui.DrawContext;
import realclient.module.impl.combat.aura.event.AuraEvent;

public record DrawEvent(DrawContext graphics, float partialTicks, Layer layer) implements AuraEvent {
    public DrawEvent(DrawContext graphics, float partialTicks) {
        this(graphics, partialTicks, Layer.GAME);
    }

    public DrawContext getGraphics() {
        return graphics;
    }

    public float getPartialTicks() {
        return partialTicks;
    }

    public Layer getLayer() {
        return layer;
    }

    public boolean isScreenBackgroundLayer() {
        return layer == Layer.SCREEN_BACKGROUND;
    }

    public enum Layer {
        GAME,
        SCREEN_BACKGROUND,
        CHAT_OVERLAY
    }
}
