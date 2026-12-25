package realclient.module.api;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.utils.render.math.animation.anim.util.Animation2;

@Environment(EnvType.CLIENT)
public enum Category {
   COMBAT("Combat", "Combat", "Combat, dominance, level.", "b"),
   PVE("PvE", "PvE", "Farm, mining and world automation.", "g"),
   MOVEMENT("Movement", "Movement", "Movement, speed, confidence.", "c"),
   VISUALS("Visuals", "Visuals", "Beauty, style, level.", "f"),
   PLAYER("Player", "Player", "Help, automation, convenience.", "e"),
   MISC("Misc", "Misc", "Utility, convenience, capability.", "w"),
   DISPLAY("Display", "Display", "Info, style, customization.", "p");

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
