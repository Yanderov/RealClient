package realclient.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;

import java.util.concurrent.TimeUnit;

/**
 * Skycore Web Ignore port: while enabled, cobweb collision/outline/raycast
 * shapes are emptied (see WebIgnoreBlockStateMixin), so blocks behind a cobweb
 * can be aimed at, broken and interacted with. A temporary ignore window can be
 * requested with {@link #requestTemp(int)}; the module refreshes it every tick
 * while enabled (50 ms), mirroring Skycore's aura-side refresh.
 */
@IModule(name = "WebIgnore", description = "Allows breaking and interacting through cobwebs", category = Category.MOVEMENT, bind = -1)
@Environment(EnvType.CLIENT)
public class WebIgnore extends Module {

    public static WebIgnore INSTANCE;

    private volatile long tempUntilNanos;

    public WebIgnore() {
        INSTANCE = this;
    }

    public static WebIgnore getInstance() {
        return INSTANCE;
    }

    public boolean isTempActive() {
        return System.nanoTime() < tempUntilNanos;
    }

    public void requestTemp(int millis) {
        if (!enable) return;
        long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
        synchronized (this) {
            if (until > tempUntilNanos) {
                tempUntilNanos = until;
            }
        }
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (enable) {
            requestTemp(50);
        }
    }

    public static boolean shouldIgnore(AbstractBlock.AbstractBlockState state) {
        WebIgnore web = INSTANCE;
        return web != null && web.enable && state != null
                && state.isOf(Blocks.COBWEB) && web.isTempActive();
    }
}
