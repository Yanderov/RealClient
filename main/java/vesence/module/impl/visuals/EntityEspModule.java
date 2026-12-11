package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import vesence.event.EventInit;
import vesence.event.render.EventScreenPre;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.friends.FriendStorage;
import vesence.utils.other.Mathf;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;

/**
 * Entity ESP by category (ported from Dimasik's EntityEspModule): 2D boxes with name and
 * distance for self/friends/players/mobs/villagers/items, colored per category.
 */
@IModule(name = "EntityEsp", description = "Подсвечивает выбранные сущности", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class EntityEspModule extends Module {
    private final MultiBooleanSetting categories = new MultiBooleanSetting("Categories",
            new BooleanSetting("Себя", false),
            new BooleanSetting("Друзей", true),
            new BooleanSetting("Игроков", true),
            new BooleanSetting("Мобы", false),
            new BooleanSetting("Жители", false),
            new BooleanSetting("Предметы", true));

    public EntityEspModule() {
        addSettings(new Setting[]{categories});
    }

    @EventInit
    public void onRender(EventScreenPre event) {
        if (mc.player == null || mc.world == null) return;
        var renderer = event.renderer();
        FontObject font = FontRegistry.SF_MEDIUM;
        if (font == null) return;
        float scale = (float) Mathf.getScaleFactor();
        float tickDelta = mc.getRenderTickCounter().getTickProgress(false);
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        int theme = Renderer2D.ColorUtil.getClientColor();

        for (Entity entity : mc.world.getEntities()) {
            Integer color = categoryColor(entity, theme);
            if (color == null) continue;
            Vec3d pos = entity.getLerpedPos(tickDelta);
            double halfW = entity.getWidth() / 2.0;
            double height = entity.getHeight();
            Box box = new Box(pos.x - halfW, pos.y, pos.z - halfW, pos.x + halfW, pos.y + height, pos.z + halfW);
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            boolean behind = false;
            for (double cx : new double[]{box.minX, box.maxX}) {
                for (double cy : new double[]{box.minY, box.maxY}) {
                    for (double cz : new double[]{box.minZ, box.maxZ}) {
                        Vec3d screen = Mathf.worldSpaceToScreenSpace(new Vec3d(cx, cy, cz));
                        if (screen == null || !Float.isFinite((float) screen.x) || !Float.isFinite((float) screen.y)) {
                            behind = true;
                            break;
                        }
                        float sx = (float) screen.x * scale;
                        float sy = (float) screen.y * scale;
                        minX = Math.min(minX, sx);
                        maxX = Math.max(maxX, sx);
                        minY = Math.min(minY, sy);
                        maxY = Math.max(maxY, sy);
                    }
                    if (behind) break;
                }
                if (behind) break;
            }
            if (behind || maxX <= minX || maxY <= minY) continue;

            float w = maxX - minX;
            float h = maxY - minY;
            renderer.rect(minX, minY, w, h, 2.0F * scale, ColorUtil.replAlpha(color, 26));
            renderer.rectOutline(minX, minY, w, h, 2.0F * scale, color, Math.max(1.0F, scale));

            String label = entity.getName().getString();
            int dist = (int) Math.round(camera.distanceTo(pos));
            String text = label + "  " + dist + "m";
            float textSize = 20.0F * Math.max(1.0F, event.viewportHeight() / 1080.0F);
            float textW = renderer.measureText(font, text, textSize).width;
            renderer.text(font, minX + w / 2.0F - textW / 2.0F, minY - textSize - 2.0F, textSize, text, color);
        }
    }

    private Integer categoryColor(Entity entity, int theme) {
        if (entity == mc.player) {
            return categories.get("Себя") ? 0xFFFFFFFF : null;
        }
        if (entity instanceof PlayerEntity player) {
            if (FriendStorage.isFriend(player.getName().getString())) {
                return categories.get("Друзей") ? 0xFF64FF64 : null;
            }
            return categories.get("Игроков") ? theme : null;
        }
        if (entity instanceof VillagerEntity) {
            return categories.get("Жители") ? 0xFFFFD200 : null;
        }
        if (entity instanceof ItemEntity) {
            return categories.get("Предметы") ? 0xFF00DCFF : null;
        }
        if (entity instanceof LivingEntity) {
            return categories.get("Мобы") ? 0xFFB450FF : null;
        }
        return null;
    }
}
