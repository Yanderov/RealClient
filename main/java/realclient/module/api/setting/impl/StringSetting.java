package realclient.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.module.api.setting.Setting;
import realclient.utils.render.math.animation.anim.util.Animation2;

@Environment(EnvType.CLIENT)
public class StringSetting extends Setting {
   public String input;
   public final int maxLength;
   public String description;
   public boolean active;

   public final Animation2 activeAnim = new Animation2();

   public StringSetting(String name, String input) {
      this(name, input, 16);
   }

   public StringSetting(String name, String input, int maxLength) {
      this.name = name;
      this.maxLength = Math.max(1, maxLength);
      set(input);
   }

   public String get() {
      return this.input;
   }

   public void set(String input) {
      String value = input == null ? "" : input;
      this.input = value.length() <= this.maxLength
            ? value : value.substring(0, this.maxLength);
   }

   public StringSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden;
      return this;
   }
}
