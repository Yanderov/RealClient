package realclient.module.impl.visuals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.render.EventScreenPre;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.other.Mathf;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

/** Death markers (ported from Dimasik's DeathManager): a fading "DEAD" plate at each death spot. */
@IModule(name = "DeathManager", description = "Метка на месте смерти", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class DeathManager extends Module {
    private static final int MAX_MARKERS = 35;

    private final SliderSetting timeHealth = new SliderSetting("Время жизни", 15000.0, 2000.0, 20000.0, 100.0);
    private final BooleanSetting players = new BooleanSetting("Players", true);
    private final BooleanSetting mobs = new BooleanSetting("Mobs", false);

    private final List<DeathWaypoint> deathWaypoints = new ArrayList<>();
    private final Set<Integer> deadIds = new HashSet<>();

    public DeathManager() {
        addSettings(new Setting[]{timeHealth, players, mobs});
    }

    @Override
    public void onDisable() {
        deathWaypoints.clear();
        deadIds.clear();
        super.onDisable();
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (mc.world == null || mc.player == null) {
            deathWaypoints.clear();
            deadIds.clear();
            return;
        }
        if (players.get() || mobs.get()) {
            Set<Integer> aliveIds = new HashSet<>();
            for (Entity entity : mc.world.getEntities()) {
                if (!(entity instanceof LivingEntity living)) continue;
                aliveIds.add(living.getId());
                boolean isPlayer = living instanceof PlayerEntity;
                if ((!isPlayer || players.get()) && (isPlayer || mobs.get())
                        && !(living.getHealth() > 0.0F && living.isAlive())
                        && deadIds.add(living.getId())
                        && deathWaypoints.size() < MAX_MARKERS) {
                    Vec3d pos = living.getEntityPos().add(0.0, living.getHeight() + 0.15, 0.0);
                    String coords = String.format(Locale.ROOT, "%.1f, %.1f, %.1f", pos.x, pos.y, pos.z);
                    deathWaypoints.add(new DeathWaypoint(living.getId(), pos,
                            living.getName().getString(), coords,
                            Math.round(timeHealth.get().doubleValue()), System.currentTimeMillis()));
                }
            }
            for (DeathWaypoint waypoint : deathWaypoints) {
                aliveIds.add(waypoint.id);
            }
            deadIds.retainAll(aliveIds);
            long now = System.currentTimeMillis();
            deathWaypoints.removeIf(waypoint -> now - waypoint.createdAt >= waypoint.lifetimeMs);
        }
    }

    @EventInit
    public void onRender(EventScreenPre event) {
        if (deathWaypoints.isEmpty() || mc.world == null || mc.player == null) return;
        var renderer = event.renderer();
        FontObject font = FontRegistry.SF_MEDIUM;
        if (font == null) return;
        float scale = Math.max(1.0F, event.viewportHeight() / 1080.0F);
        long now = System.currentTimeMillis();

        for (DeathWaypoint waypoint : deathWaypoints) {
            float fade = waypoint.fade(now);
            fade *= fade;
            if (fade <= 0.12F) continue;
            Vec3d screen = Mathf.worldSpaceToScreenSpace(waypoint.position);
            if (screen == null || !Float.isFinite((float) screen.x) || !Float.isFinite((float) screen.y)) continue;
            float cx = (float) screen.x * (float) Mathf.getScaleFactor();
            float cy = (float) screen.y * (float) Mathf.getScaleFactor();

            float titleSize = 24.0F * scale;
            float smallSize = 20.0F * scale;
            String dead = "DEAD";
            String name = waypoint.name;
            String coordsLabel = "XYZ";
            String coords = waypoint.coords;
            float deadW = renderer.measureText(font, dead, titleSize).width;
            float nameW = renderer.measureText(font, name, titleSize).width;
            float labelW = renderer.measureText(font, coordsLabel, smallSize).width;
            float coordsW = renderer.measureText(font, coords, smallSize).width;
            float w = Math.max(116.0F * scale, Math.max(deadW + 10.0F * scale + nameW,
                    labelW + 8.0F * scale + coordsW) + 20.0F * scale);
            float h = 51.4F * scale;
            float x = cx - w / 2.0F;
            float y = cy - h - 4.0F * scale;
            int alpha = Math.round(255.0F * fade);
            int theme = Renderer2D.ColorUtil.getClientColor();

            renderer.shadow(x, y, w, h, 12.0F * scale, 10.0F * scale, 0.0F,
                    ColorUtil.getColor(0, 0, 0, Math.round(120.0F * fade)));
            renderer.rect(x, y, w, h, 12.0F * scale, ColorUtil.getColor(22, 22, 26, Math.round(205.0F * fade)));

            float textX = x + 10.0F * scale;
            float textY = y + 5.0F * scale;
            renderer.text(font, textX, textY, titleSize, dead,
                    ColorUtil.getColor(255, 72, 88, alpha));
            textX += deadW + 10.0F * scale;
            renderer.text(font, textX, textY, titleSize, name,
                    ColorUtil.getColor(240, 240, 245, alpha));

            float dividerY = y + 22.0F * scale;
            int gradAlpha = Math.round(140.0F * fade);
            renderer.gradient(x + 10.0F * scale, dividerY, w - 20.0F * scale, 1.4F * scale, 0.0F,
                    ColorUtil.replAlpha(theme, 0), ColorUtil.replAlpha(theme, gradAlpha),
                    ColorUtil.replAlpha(theme, gradAlpha), ColorUtil.replAlpha(theme, 0));
            float bottomY = dividerY + 6.4F * scale;
            renderer.text(font, x + 10.0F * scale, bottomY, smallSize, coordsLabel,
                    ColorUtil.replAlpha(theme, alpha));
            renderer.text(font, x + w - 10.0F * scale - coordsW, bottomY, smallSize, coords,
                    ColorUtil.getColor(220, 220, 228, alpha));
        }
    }

    private record DeathWaypoint(int id, Vec3d position, String name, String coords, long lifetimeMs, long createdAt) {

        private float fade(long now) {
            float progress = MathHelper.clamp((float) (now - createdAt) / (float) lifetimeMs, 0.0F, 1.0F);
            float fadeIn = MathHelper.clamp(progress / 0.08F, 0.0F, 1.0F);
            float fadeOut = MathHelper.clamp((1.0F - progress) / 0.2F, 0.0F, 1.0F);
            return fadeIn * fadeOut;
        }
    }
}
