package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import vesence.event.EventInit;
import vesence.event.render.EventScreen;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.HueSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.friends.FriendStorage;
import vesence.utils.party.PartyManager;
import vesence.utils.party.PartyMember;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.text.FontObject;

@IModule(name = "Arrows", description = "Рисует указатели на позиции разных существ", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Arrows extends Module {

   private static final Identifier TRIANGLE = Identifier.of("vesence", "textures/arrows/triangle.png");

   private static final float FADE_NEAR = 4.0F;
   private static final float FADE_FAR = 48.0F;
   private static final int MIN_ALPHA = 70;
   private static final float ITEM_SIZE_SCALE = 0.6F;
   private static final float EDGE_PADDING = 4.0F;
   private static final double MIN_DIRECTION_SQUARED = 1.0E-8D;

   private final MultiBooleanSetting rendering = new MultiBooleanSetting(
         "Отображать",
         new BooleanSetting("Игроков", true),
         new BooleanSetting("Друзей", true),
         new BooleanSetting("Голых", false),
         new BooleanSetting("Предметы", false));
   /** "Свой": the colour pickers below; "Тема": the client colour for every arrow (follows the GUI theme). */
   private final vesence.module.api.setting.impl.ModeSetting colorMode =
         new vesence.module.api.setting.impl.ModeSetting("Режим цвета", "Свой", "Свой", "Тема");
   private final HueSetting playerColor = new HueSetting("Цвет игроков", 0.0F, 0.0F, 1.0F)
         .hidden(() -> colorMode.is("Тема") || !(rendering.get("Игроков") || rendering.get("Голых")));
   private final HueSetting friendColor = new HueSetting("Цвет друзей", 35.333F, 1.0F, 1.0F)
         .hidden(() -> colorMode.is("Тема") || !rendering.get("Друзей"));
   private final HueSetting itemColor = new HueSetting("Цвет предметов", 0.0F, 1.0F, 1.0F)
         .hidden(() -> colorMode.is("Тема") || !rendering.get("Предметы"));
   private final BooleanSetting onlyIfNotVisible = new BooleanSetting("Показывать только если не видишь", false).description("Не будет показывать стрелку, если в зоне камеры есть игрок");
   private final SliderSetting radius = new SliderSetting("Радиус", 40.0, 30.0, 80.0, 5.0);
   private final SliderSetting size = new SliderSetting("Размер", 16.0, 8.0, 34.0, 1.0);
   private final BooleanSetting glow = new BooleanSetting("Свечение", true);
   private final BooleanSetting distanceFade = new BooleanSetting("Прозрачность по дистанции", true);
   private final BooleanSetting showDistance = new BooleanSetting("Показывать дистанцию", false);

   private final BooleanSetting partyFriends = new BooleanSetting("Друзья пати", true);
   private final HueSetting partyColor = new HueSetting("Цвет пати", 82.0F, 0.85F, 1.0F)
         .hidden(() -> !partyFriends.get());
   private final BooleanSetting partyNameDistance = new BooleanSetting("Ник и дистанция", true)
         .hidden(() -> !partyFriends.get());

   public Arrows() {
      this.addSettings(new Setting[] { rendering, colorMode, playerColor, friendColor, itemColor,
            onlyIfNotVisible, radius, size, glow, distanceFade, showDistance,
            partyFriends, partyColor, partyNameDistance });
   }

   @EventInit
   public void onRender(EventScreen event) {
      if (mc.player == null || mc.world == null) {
         return;
      }

      if (mc.getDebugHud().shouldShowDebugHud()) {
         return;
      }

      Renderer2D render = event.renderer();
      FontObject font = event.defaultFont();
      float scale = (float) mc.getWindow().getScaleFactor();
      float centerX = event.viewportWidth() / 2.0F;
      float centerY = event.viewportHeight() / 2.0F;

      double yawRad = Math.toRadians(mc.gameRenderer.getCamera().getYaw());
      double cos = Math.cos(yawRad);
      double sin = Math.sin(yawRad);
      double partialTicks = mc.gameRenderer.getCamera().getLastTickProgress();
      Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();

      double baseRadius = radius.get();

      for (Entity entity : vesence.renderengine.FrameEntityIndex.entities(mc.world)) {
         if (!isValidEntity(entity)) {
            continue;
         }

         double entityX = entity.lastX + (entity.getX() - entity.lastX) * partialTicks;
         double entityZ = entity.lastZ + (entity.getZ() - entity.lastZ) * partialTicks;
         double angle = screenAngle(entityX - camPos.x, entityZ - camPos.z, cos, sin);
         if (!Double.isFinite(angle)) {
            continue;
         }
         double angleRadians = Math.toRadians(angle);

         boolean item = entity instanceof ItemEntity;
         float sizePx = (float) (double) size.get() * scale * (item ? ITEM_SIZE_SCALE : 1.0F);
         float ringRadius = fitRadius((float) baseRadius * scale, sizePx, centerX, centerY, scale);
         float x = centerX + ringRadius * (float) Math.cos(angleRadians);
         float y = centerY + ringRadius * (float) Math.sin(angleRadians);

         HueSetting colorSetting = determineEntityColor(entity);
         int baseColor = colorMode.is("Тема")
               ? vesence.renderengine.render.Renderer2D.ColorUtil.getClientColor() : colorSetting.getRGB();
         float distance = mc.player.distanceTo(entity);
         int alpha = applySelectedAlpha(computeAlpha(distance), colorSetting);
         int arrowColor = ColorUtil.replAlpha(baseColor, alpha);

         render.pushTranslation(x, y);

         render.pushRotation((float) angle + 90.0F);

         if (glow.get()) {
            int glowOuter = ColorUtil.replAlpha(baseColor, Math.round(alpha * 0.28F));
            render.drawImage(TRIANGLE, -sizePx * 0.85F, -sizePx * 0.85F, sizePx * 1.7F, sizePx * 1.7F, glowOuter);
            int glowInner = ColorUtil.replAlpha(baseColor, Math.round(alpha * 0.42F));
            render.drawImage(TRIANGLE, -sizePx * 0.68F, -sizePx * 0.68F, sizePx * 1.36F, sizePx * 1.36F, glowInner);
         }

         render.drawImage(TRIANGLE, -sizePx / 2.0F, -sizePx / 2.0F, sizePx, sizePx, arrowColor);

         render.popTransform();
         render.popTransform();

         if (showDistance.get()) {
            String label = Math.round(distance) + "m";
            float textSize = 11.0F * scale;
            float labelRadius = Math.max(0.0F, ringRadius - sizePx * 0.75F - 3.0F * scale);
            float textX = centerX + labelRadius * (float) Math.cos(angleRadians);
            float textY = centerY + labelRadius * (float) Math.sin(angleRadians);
            int textColor = ColorUtil.replAlpha(0xFFFFFFFF, Math.max(alpha, 130));
            render.textCenter(font, textX, textY, textSize, label, textColor);
         }
      }

      renderPartyArrows(render, font, scale, centerX, centerY, cos, sin, camPos, baseRadius);
   }

   private void renderPartyArrows(Renderer2D render, FontObject font, float scale,
                                  float centerX, float centerY, double cos, double sin,
                                  Vec3d camPos, double baseRadius) {
      if (!partyFriends.get()) {
         return;
      }
      PartyManager party = PartyManager.getInstance();
      if (!party.isInParty()) {
         return;
      }
      String localDim = mc.world.getRegistryKey().getValue().toString();
      Vec3d playerPos = mc.player.getEntityPos();
      int baseColor = partyColor.getRGB();
      float sizePx = (float) (double) size.get() * scale;
      float ringRadius = fitRadius((float) baseRadius * scale, sizePx, centerX, centerY, scale);

      for (PartyMember m : party.getOtherMembers()) {
         if (!m.isPositionFresh(5000L)) {
            continue;
         }
         if (!m.dimension.isEmpty() && !m.dimension.equals(localDim)) {
            continue;
         }

         double angle = screenAngle(m.x - camPos.x, m.z - camPos.z, cos, sin);
         if (!Double.isFinite(angle)) {
            continue;
         }
         double angleRadians = Math.toRadians(angle);

         float angleCos = (float) Math.cos(angleRadians);
         float angleSin = (float) Math.sin(angleRadians);
         float x = centerX + ringRadius * angleCos;
         float y = centerY + ringRadius * angleSin;

         double distanceX = playerPos.x - m.x;
         double distanceY = playerPos.y - m.y;
         double distanceZ = playerPos.z - m.z;
         float distance = (float) Math.sqrt(
               distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ);
         int alpha = applySelectedAlpha(computeAlpha(distance), partyColor);
         int arrowColor = ColorUtil.replAlpha(baseColor, alpha);

         render.pushTranslation(x, y);
         render.pushRotation((float) angle + 90.0F);
         if (glow.get()) {
            render.drawImage(TRIANGLE, -sizePx * 0.85F, -sizePx * 0.85F, sizePx * 1.7F, sizePx * 1.7F,
                  ColorUtil.replAlpha(baseColor, Math.round(alpha * 0.28F)));
            render.drawImage(TRIANGLE, -sizePx * 0.68F, -sizePx * 0.68F, sizePx * 1.36F, sizePx * 1.36F,
                  ColorUtil.replAlpha(baseColor, Math.round(alpha * 0.42F)));
         }
         render.drawImage(TRIANGLE, -sizePx / 2.0F, -sizePx / 2.0F, sizePx, sizePx, arrowColor);
         render.popTransform();
         render.popTransform();

         if (partyNameDistance.get()) {
            String label = m.name + "  " + Math.round(distance) + "m";
            float textSize = 12.0F * scale;
            float inset = sizePx + 6.0F * scale;
            float labelRadius = Math.max(0.0F, ringRadius - inset);
            float tx = centerX + labelRadius * angleCos;
            float ty = centerY + labelRadius * angleSin;
            render.textCenter(font, tx, ty, textSize, label, ColorUtil.replAlpha(0xFFFFFFFF, Math.max(alpha, 160)));
         }
      }
   }

   private int computeAlpha(float distance) {
      if (!distanceFade.get()) {
         return 255;
      }
      float t = (distance - FADE_NEAR) / (FADE_FAR - FADE_NEAR);
      if (t < 0.0F) t = 0.0F;
      if (t > 1.0F) t = 1.0F;
      return Math.round(255 - t * (255 - MIN_ALPHA));
   }

   private int applySelectedAlpha(int alpha, HueSetting colorSetting) {
      return Math.round(alpha * colorSetting.getAlpha255() / 255.0F);
   }

   private boolean isValidEntity(Entity entity) {
      boolean isPlayerOrItem = isPlayerTarget(entity) || isItemTarget(entity);
      if (isPlayerOrItem && entity.isAlive() && entity != mc.player) {
         return !onlyIfNotVisible.get() || !isEntityVisible(entity);
      }
      return false;
   }

   private boolean isPlayerTarget(Entity entity) {
      if (!(entity instanceof PlayerEntity player) || entity == mc.player) {
         return false;
      }

      if (partyFriends.get() && PartyManager.getInstance().isInParty()
            && PartyManager.getInstance().isMember(player.getNameForScoreboard())) {
         return false;
      }
      boolean isFriend = FriendStorage.isFriend(player.getNameForScoreboard());
      boolean isNaked = player.getArmor() == 0;
      if (isFriend) {
         return rendering.get("Друзей");
      }
      if (isNaked) {
         return rendering.get("Голых");
      }
      return rendering.get("Игроков");
   }

   private boolean isItemTarget(Entity entity) {
      return entity instanceof ItemEntity && rendering.get("Предметы");
   }

   private boolean isEntityVisible(Entity entity) {
      Vec3d start = mc.player.getEyePos();
      Vec3d end = entity.getBoundingBox().getCenter();
      RaycastContext context = new RaycastContext(
            start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player);
      return mc.world.raycast(context).getType() == HitResult.Type.MISS;
   }

   private HueSetting determineEntityColor(Entity entity) {
      if (entity instanceof PlayerEntity player) {
         if (FriendStorage.isFriend(player.getNameForScoreboard())) {
            return friendColor;
         }
         return playerColor;
      } else if (entity instanceof ItemEntity) {
         return itemColor;
      }
      return playerColor;
   }

   private static double screenAngle(double deltaX, double deltaZ, double cosYaw, double sinYaw) {
      double screenX = -(deltaX * cosYaw + deltaZ * sinYaw);
      double screenY = -(deltaZ * cosYaw - deltaX * sinYaw);
      if (screenX * screenX + screenY * screenY < MIN_DIRECTION_SQUARED) {
         return Double.NaN;
      }
      return Math.toDegrees(Math.atan2(screenY, screenX));
   }

   private static float fitRadius(float requestedRadius, float arrowSize,
                                  float centerX, float centerY, float scale) {
      float maxRadius = Math.min(centerX, centerY) - arrowSize * 0.5F - EDGE_PADDING * scale;
      return Math.max(0.0F, Math.min(requestedRadius, maxRadius));
   }
}
