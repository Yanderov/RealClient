package vesence.module.impl.visuals;

import com.google.gson.JsonObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
@IModule(name = "AFK Screen", description = "Автоматический экран бездействия",
        category = Category.DISPLAY, bind = 0)
public final class AfkScreen extends Module {
    private static final String DEFAULT_HINT = "Подвигайте мышкой, чтобы выйти";
    private static final float CAMERA_SPEED_DEGREES_PER_SECOND = 24.0f;

    private static AfkScreen instance;

    public final SliderSetting timeoutSeconds = new SliderSetting(
            "Время до AFK", 40.0, 10.0, 300.0, 5.0);
    public final SliderSetting afkFps = new SliderSetting(
            "FPS в AFK", 60.0, 60.0, 240.0, 10.0);

    private final MinecraftClient client = MinecraftClient.getInstance();
    private long lastInputTime = System.currentTimeMillis();
    private boolean afkMode;
    private float cameraYaw;
    private long cameraYawUpdatedAt;
    private int previousMaxFps = 60;

    public AfkScreen() {
        instance = this;
        addSettings(timeoutSeconds, afkFps);
        // Not auto-enabled: silently forcing third person + a dark overlay after 40s of no
        // input looked exactly like a random black screen to players who never asked for it.
    }

    public static void handleInput() {
        AfkScreen current = instance;
        if (current != null) current.resetActivity();
    }

    public static boolean isAfkActive() {
        AfkScreen current = instance;
        return current != null && current.enable && current.afkMode;
    }

    public static float getCameraYaw() {
        AfkScreen current = instance;
        return current == null ? 0f : current.updateCameraYaw();
    }

    public static void clientTick(MinecraftClient client) {
        AfkScreen current = instance;
        if (current != null && current.enable) current.update(client);
    }

    private void update(MinecraftClient tickClient) {
        if (tickClient.player == null || tickClient.world == null) {
            stopAfk();
            return;
        }
        if (tickClient.currentScreen != null) {
            // Browsing menus/inventory is activity, not AFK.
            lastInputTime = System.currentTimeMillis();
            return;
        }

        long now = System.currentTimeMillis();
        long timeoutMillis = Math.round(timeoutSeconds.get().doubleValue() * 1000.0);
        if (!afkMode && now - lastInputTime >= timeoutMillis) {
            startAfk();
        }
    }

    private float updateCameraYaw() {
        if (!afkMode) return cameraYaw;
        long now = System.nanoTime();
        if (cameraYawUpdatedAt == 0L) {
            cameraYawUpdatedAt = now;
            return cameraYaw;
        }
        float elapsedSeconds = (now - cameraYawUpdatedAt) / 1_000_000_000.0f;
        cameraYawUpdatedAt = now;
        cameraYaw = (cameraYaw + CAMERA_SPEED_DEGREES_PER_SECOND * elapsedSeconds) % 360.0f;
        return cameraYaw;
    }

    public static void renderOverlay(Renderer2D renderer, int width, int height) {
        AfkScreen current = instance;
        if (current == null || !current.enable || !current.afkMode) return;
        if (current.client.player == null || current.client.world == null) {
            current.stopAfk();
            return;
        }

        int top = ColorUtil.getColor(0, 0, 0, 105);
        int bottom = ColorUtil.getColor(0, 0, 0, 145);
        renderer.gradient(0f, 0f, width, height, top, top, bottom, bottom);

        renderer.textCenter(FontRegistry.SF_MEDIUM, width / 2f, height / 2f - 20f,
                88f, "YOU ARE AFK", ColorUtil.getColor(255, 255, 255, 255), 0.3f);

        float pulse = (float) Math.abs(Math.sin(System.currentTimeMillis() / 1000.0));
        renderer.textCenter(FontRegistry.SF_MEDIUM, width / 2f, height / 2f + 30f,
                36f, DEFAULT_HINT, ColorUtil.getColor(255, 255, 255, pulse), 0.1f);
    }

    private void resetActivity() {
        lastInputTime = System.currentTimeMillis();
        if (afkMode) stopAfk();
    }

    private void startAfk() {
        if (afkMode || client.options == null) return;
        previousMaxFps = client.options.getMaxFps().getValue();
        cameraYawUpdatedAt = System.nanoTime();
        afkMode = true;
        client.options.getMaxFps().setValue(Math.max(60, afkFps.get().intValue()));
        client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
    }

    private void stopAfk() {
        if (!afkMode) return;
        afkMode = false;
        cameraYawUpdatedAt = 0L;
        if (client.options != null) {
            client.options.getMaxFps().setValue(previousMaxFps);
            client.options.setPerspective(Perspective.FIRST_PERSON);
        }
    }

    @Override
    public void onEnable() {
        lastInputTime = System.currentTimeMillis();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        stopAfk();
        super.onDisable();
    }

    @Override
    public void load(JsonObject object) {
        super.load(object);
        if (afkFps.current < 60.0) afkFps.current = 60.0;
        if (afkFps.current > 240.0) afkFps.current = 240.0;
    }
}
