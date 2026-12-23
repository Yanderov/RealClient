package realclient.module.api;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.render.math.animation.anim.util.Animation2;

@Environment(EnvType.CLIENT)
public enum Category {
   COMBAT("Combat", "Битва", "Комбат, доминирование, уровень.", "b"),
   PVE("PvE", "PvE", "Фарм, добыча и автоматика против мира.", "g"),
   MOVEMENT("Movement", "Движение", "Движение, скорость, уверенность.", "c"),
   VISUALS("Visuals", "Визуал", "Красота, стиль, уровень.", "f"),
   PLAYER("Player", "Игрок", "Помощь, автоматность, удобство.", "e"),
   MISC("Misc", "Утилиты", "Полезность, удобность, способность.", "w"),
   DISPLAY("Display", "Дисплей", "Информация, стиль, кастомизация.", "p");

   private final String name;
   private final String russian_name;
   private final String desc;
   private final String icon;
   public Animation2 anim33 = new Animation2();
   public Animation2 anim44 = new Animation2();

   private Category(String name, String russian_name, String desc, String icon) {
      this.name = name;
      this.russian_name = russian_name;
      this.desc = desc;
      this.icon = icon;
   }

   public boolean isMain() {
      return this != DISPLAY;
   }

   public String getIcon() {
      return this.icon;
   }
   public String getDesc() {
      return this.desc;
   }

   public String getName() {
      return this.name;
   }
   public String getRussianName() {
      return this.russian_name;
   }
}
