package realclient.utils.render.ttf;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import ru.fruzz.xtzprotect.sdk.annotations.Native;

import java.awt.Font;
import java.io.InputStream;
import java.util.Optional;

@Environment(EnvType.CLIENT)
@Native
public final class TtfFontUtil {

   public static Font load(Identifier resource, float size) {
      try {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc == null || mc.getResourceManager() == null) return null;
         return load(mc.getResourceManager(), resource, size);
      } catch (Exception e) {
         e.printStackTrace();
         return null;
      }
   }

   public static Font load(ResourceManager resourceManager, Identifier resource, float size) {
      try {
         if (resourceManager == null) return null;
         Optional<Resource> r = resourceManager.getResource(resource);
         if (r.isEmpty()) return null;
         try (InputStream in = r.get().getInputStream()) {
            Font base = Font.createFont(Font.TRUETYPE_FONT, in);
            return base.deriveFont(size);
         }
      } catch (Exception e) {
         e.printStackTrace();
         return null;
      }
   }
}
