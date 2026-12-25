package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;

@IModule(
   name = "Removals",
   description = "Убирает различные элементы отрисовки",
   category = Category.VISUALS,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoRender extends Module {

   public static final MultiBooleanSetting elements = new MultiBooleanSetting("Elements",
           new BooleanSetting("Огонь на экране", true),
           new BooleanSetting("Лава на экране", false),
           new BooleanSetting("Вода на экране", false),
           new BooleanSetting("Оверлей в блоке", false),
           new BooleanSetting("Портал на экране", false),
           new BooleanSetting("Виньетка", false),
           new BooleanSetting("Иконки эффектов", false),
           new BooleanSetting("Тошнота", false),
           new BooleanSetting("Линия босса", true),
           new BooleanSetting("Анимация тотема", true),
           new BooleanSetting("Партиклы тотема", true),
           new BooleanSetting("Тайтлы", true),
           new BooleanSetting("Таблица", true),
           new BooleanSetting("Тряску камеры", true),
           new BooleanSetting("Плохие эффекты", true),
           new BooleanSetting("Блеск зачарования", false),
           new BooleanSetting("Сердца визера", false),
           new BooleanSetting("Плохие сердца", false),
           new BooleanSetting("Дождь", true),
           new BooleanSetting("Clouds", false),
           new BooleanSetting("Блок-сущности", false),
           new BooleanSetting("Тени", false),
           new BooleanSetting("Частицы", false),
           new BooleanSetting("Частицы удара", false),
           new BooleanSetting("Серверные неймтеги", false),
           new BooleanSetting("Серверные декорации", false)
   );

   public NoRender() {
      this.addSettings(elements);
   }

   public static boolean isElementActive(String element) {
      try {
         NoRender inst = realclient.RealClient.get.manager.get(NoRender.class);
         return inst != null && inst.enable && elements.get(element);
      } catch (Throwable ignored) {
         return false;
      }
   }

   public static boolean shouldHideBadEffectVisuals() {
      return isElementActive("Плохие эффекты");
   }
}
