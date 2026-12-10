package vesence.utils.phobia.navigation;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.event.events.RenderEvent;
import net.minecraft.client.MinecraftClient;
import vesence.event.render.EventRender3D;

/** Отрисовка путей и целей Baritone вручную (Phobia BaritoneOverlay): вызвать из обработчика EventRender3D. */
public final class BaritoneOverlay {

    private BaritoneOverlay() {
    }

    public static void render(EventRender3D event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.world != null) {
            RenderEvent baritoneEvent = new RenderEvent(event.getTickDelta(), event.getMatrixStack(), event.getProjectionMatrix());
            for (IBaritone baritone : BaritoneAPI.getProvider().getAllBaritones()) {
                baritone.getGameEventHandler().onRenderPass(baritoneEvent);
            }
        }
    }
}
