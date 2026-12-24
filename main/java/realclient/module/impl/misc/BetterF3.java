package realclient.module.impl.misc;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.render.RenderEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.text.FontObject;

/** Dimasik BetterF3: compact F3 replacement panel (FPS, ping, XYZ, direction, speed) at 6,6 (150 wide). */
@IModule(name = "BetterF3", description = "Заменяет стандартный F3 компактной панелью: FPS, пинг, координаты, скорость", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public final class BetterF3 extends Module {
    private static BetterF3 instance;

    public BetterF3() {
        instance = this;
    }

    public static BetterF3 getInstance() {
        return instance;
    }

    public static boolean active() {
        return instance != null && instance.enable;
    }

    @EventInit
    public void onRender2D(RenderEvent event) {
        if (mc.player != null && mc.world != null && mc.getDebugHud().shouldShowDebugHud()) {
            String[][] textsArray = new String[][]{
                {"FPS", String.valueOf(mc.getCurrentFps())},
                {"Пинг", resolvePing()},
                {"XYZ", String.format(Locale.US, "%.1f  %.1f  %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ())},
                {"Направление", mc.player.getHorizontalFacing().name().toLowerCase(Locale.ROOT)},
                {"Скорость", String.format(Locale.US, "%.2f б/с", calculateSpeed())}
            };
            float value = 33.0F + 12.0F * textsArray.length;
            Renderer2D renderer = event.renderer();
            FontObject font = event.defaultFont();
            renderer.rect(6.0F, 6.0F, 150.0F, value, 8.0F, 0xB3141414);
            renderer.text(font, 14.0F, 13.0F, 11.0F, "Debug", 0xFFFFFFFF);
            float delta = 31.0F;
            for (String[] texts : textsArray) {
                renderer.text(font, 14.0F, delta, 10.0F, texts[0], 0xFFAAAAAA);
                float alpha = renderer.measureText(font, texts[1], 10).width;
                renderer.text(font, 148.0F - alpha, delta, 10.0F, texts[1], 0xFFFFFFFF);
                delta += 12.0F;
            }
        }
    }

    private String resolvePing() {
        if (mc.getNetworkHandler() == null) {
            return "—";
        }
        PlayerListEntry playerInfo = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return playerInfo == null ? "—" : playerInfo.getLatency() + " ms";
    }

    private double calculateSpeed() {
        Vec3d vec = mc.player.getVelocity();
        return Math.hypot(vec.x, vec.z) * 20.0;
    }
}
