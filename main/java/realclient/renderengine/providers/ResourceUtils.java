package realclient.renderengine.providers;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.BufferUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

@Environment(EnvType.CLIENT)
public final class ResourceUtils {
   private ResourceUtils() {
   }

   /**
    * Opens a client resource with fallbacks: classpath first, then the game's resource manager
    * (survives a pack reload), then the source tree (dev runs whose build output was replaced
    * mid-session). Returns null when the resource is genuinely absent everywhere.
    */
   private static InputStream openStream(String path) {
      ClassLoader cl = ResourceUtils.class.getClassLoader();
      InputStream in = cl == null ? null : cl.getResourceAsStream(path);
      if (in != null) return in;
      try {
         MinecraftClient client = MinecraftClient.getInstance();
         if (client != null && client.getResourceManager() != null && path.startsWith("assets/")) {
            String rest = path.substring("assets/".length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
               Identifier id = Identifier.of(rest.substring(0, slash), rest.substring(slash + 1));
               var resource = client.getResourceManager().getResource(id);
               if (resource.isPresent()) return resource.get().getInputStream();
            }
         }
      } catch (Throwable ignored) {
      }
      for (String prefix : new String[]{"src/main/resources/", "../src/main/resources/"}) {
         try {
            java.nio.file.Path candidate = java.nio.file.Path.of(prefix + path);
            if (java.nio.file.Files.isRegularFile(candidate)) {
               return java.nio.file.Files.newInputStream(candidate);
            }
         } catch (Throwable ignored) {
         }
      }
      return null;
   }

   public static String readText(String path) {
      ClassLoader cl = ResourceUtils.class.getClassLoader();

      try {
         String var6;
         try (InputStream in = openStream(path)) {
            if (in == null) {
               throw new IllegalStateException("Resource not found: " + path);
            }

            try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
               StringBuilder sb = new StringBuilder();

               String line;
               while ((line = br.readLine()) != null) {
                  sb.append(line).append('\n');
               }

               var6 = sb.toString();
            }
         }

         return var6;
      } catch (IOException var11) {
         throw new RuntimeException("Failed to read resource: " + path, var11);
      }
   }

   public static ByteBuffer readBinary(String path) {
      ClassLoader cl = ResourceUtils.class.getClassLoader();

      try {
         ByteBuffer var5;
         try (InputStream in = openStream(path)) {
            if (in == null) {
               throw new IllegalStateException("Resource not found: " + path);
            }

            byte[] bytes = in.readAllBytes();
            ByteBuffer buffer = BufferUtils.createByteBuffer(bytes.length);
            buffer.put(bytes).flip();
            var5 = buffer;
         }

         return var5;
      } catch (IOException var8) {
         throw new RuntimeException("Failed to read resource: " + path, var8);
      }
   }
}
