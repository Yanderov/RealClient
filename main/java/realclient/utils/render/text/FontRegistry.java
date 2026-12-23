package realclient.utils.render.text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.providers.GlBackend;
import realclient.renderengine.render.Renderer2D;

@Environment(EnvType.CLIENT)
public final class FontRegistry {
   private static final Map<String, MsdfFont> REGISTERED_FONTS = new HashMap<>();
   private static final Map<String, FontObject> FONT_OBJECTS = new HashMap<>();
   private static GlBackend backend;
   private static boolean backendConfigured = false;
   private static boolean rendererFontsInitialized = false;
   private static Renderer2D registeredRenderer;
   private static CompletableFuture<Map<FontDefinition, MsdfFont.Decoded>> preloadFuture;

   public static final FontObject SF_MEDIUM = handle("SF_MEDIUM");
   public static final FontObject SF_SEMI = handle("SF_SEMI");
   public static final FontObject INTER_MEDIUM = SF_MEDIUM;
   public static final FontObject INTER_SEMI = SF_SEMI;
   public static final FontObject SF_BOLD = handle("SF_BOLD");
   public static final FontObject OUT_MED = handle("OUT_MED");
   public static final FontObject OUT_SEMI = handle("OUT_SEMI");
   public static final FontObject SU_MEDIUM = handle("SU");
   public static final FontObject MONTSERRAT = handle("MONTSERRAT");
   public static final FontObject ICONS = handle("icons");
   public static final FontObject NOTIFY = handle("notify");
   public static final FontObject SETTINGS = handle("settings");
   public static final FontObject TEST = handle("test");
   public static final FontObject KIMIKO_1 = handle("KIMIKO_1");
   public static final FontObject KIMIKO_2 = handle("KIMIKO_2");
   public static final FontObject REALCLIENT = handle("realclient");
   public static final FontObject LOGO = handle("logo");
   public static final FontObject MON = handle("mon");
   public static final FontObject NUC = handle("nuc");
   public static final FontObject DELUXE = handle("deluxe");
   public static final FontObject ICON = handle("icon");
   public static final FontObject ICON1 = handle("icon1");
   public static final FontObject NEWCODE = ICON1;
   public static final FontObject RELAKE = handle("relake");
   public static final FontObject UNBOUNDED = handle("unbounded");

   public static final FontObject W_ENERGY = handle("w_energy");
   public static final FontObject W_ICON = handle("w_icon");
   public static final FontObject W_ICON1 = handle("w_icon1");
   public static final FontObject W_ICONNEW = handle("w_iconnew");
   public static final FontObject W_LOGO = handle("w_logo");
   public static final FontObject W_SF_REGULAR = handle("w_sf_regular");
   public static final FontObject W_SUISSE = handle("w_suisse");
   public static final FontObject W_WAVE = handle("w_wave");

   public static final FontObject FONT = SF_MEDIUM;
   public static final FontObject FONT2 = SF_SEMI;

   private static final List<FontDefinition> BUILTIN_FONTS = List.of(
         font(SF_MEDIUM, "out_med"),
         font(SF_SEMI, "out_semi"),
         font(SF_BOLD, "sf_bold"),
          font(SU_MEDIUM, "out_med"),
          font(MONTSERRAT, "montserrat_semibold"),
          font(ICONS, "icons"),
          font(SETTINGS, "settings"),
          font(NOTIFY, "notify"),
           font(OUT_MED, "out_med"),
           font(OUT_SEMI, "out_semi"),
           font(TEST, "productsans_medium"),
         font(REALCLIENT, "realclient"),
         font(LOGO, "logo"),
         font(MON, "mon_icons"),
         font(NUC, "nuc_icons"),
         font(DELUXE, "test"),
           font(KIMIKO_1, "i2"),
           font(KIMIKO_2, "kimiko"),
           font(ICON, "icon_2"),
         font(ICON1, "icon1"),
         font(RELAKE, "relake"),
           font(UNBOUNDED, "unbounded"),
         font(W_ENERGY, "w_energy"),
         font(W_ICON, "w_icon"),
         font(W_ICON1, "w_icon1"),
         font(W_ICONNEW, "w_iconnew"),
         font(W_LOGO, "w_logo"),
         font(W_SF_REGULAR, "w_sf_regular"),
         font(W_SUISSE, "w_suisse"),
         font(W_WAVE, "w_wave")

   );

   private FontRegistry() {
   }

   public static synchronized void preload() {
      if (backendConfigured || preloadFuture != null) return;
      preloadFuture = CompletableFuture.supplyAsync(FontRegistry::decodeBuiltinFonts);
   }

   public static synchronized void initialize(GlBackend glBackend, Renderer2D renderer) {
      configureBackend(glBackend);
      Objects.requireNonNull(renderer, "renderer");
      if (!rendererFontsInitialized) {
         for (FontDefinition definition : BUILTIN_FONTS) {
            renderer.registerTextRenderer(definition.handle, createTextRenderer(definition.handle));
         }
         registeredRenderer = renderer;
         rendererFontsInitialized = true;
      }
   }

   public static synchronized FontObject register(String id, String jsonResourcePath, String textureResourcePath) {
      ensureBackendConfigured();
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(jsonResourcePath, "jsonResourcePath");
      Objects.requireNonNull(textureResourcePath, "textureResourcePath");
      if (REGISTERED_FONTS.containsKey(id)) {
         throw new IllegalStateException("Font already registered: " + id);
      } else {
      MsdfFont font = MsdfFont.load(backend, jsonResourcePath, textureResourcePath);
      REGISTERED_FONTS.put(id, font);
      FontObject fontObject = new FontObject(id);
      FONT_OBJECTS.put(id, fontObject);
      if (rendererFontsInitialized && registeredRenderer != null) {
         registeredRenderer.registerTextRenderer(fontObject, createTextRenderer(fontObject));
      }
      return fontObject;
      }
   }

   public static synchronized FontObject register(String id, String resourceName) {
      String basePath = fontBasePath(resourceName);
      return register(id, basePath + ".json", basePath + ".png");
   }

   public static synchronized TextRenderer createTextRenderer(FontObject fontObject) {
      ensureBackendConfigured();
      MsdfFont msdfFont = resolve(fontObject);
      return new TextRenderer(backend, msdfFont);
   }

   /**
    * Offset from a vertical center to the baseline that centers {@code codepoint}, for text drawn by
    * Renderer2D with this {@code size}. Renderer2D hands size / 2 to the MSDF text renderer; the offset used
    * the full size, so it was twice too large and every "centered" text sat visibly below the middle.
    */
   public static synchronized float centeredBaselineOffset(FontObject fontObject, int codepoint, float size) {
      ensureBackendConfigured();
      if (fontObject != null && !(size <= 0.0F)) {
         MsdfFont font = resolve(fontObject);
         MsdfFont.Glyph glyph = font.glyph(codepoint);
         if (glyph != null && glyph.renderable) {
            float emSize = Math.max(1.0E-6F, font.emSize());
            float scale = size * 0.5F / emSize;
            return (glyph.planeTop + glyph.planeBottom) * 0.5F * scale;
         } else {
            return 0.0F;
         }
      } else {
         return 0.0F;
      }
   }

   public static synchronized FontObject get(String id) {
      ensureBackendConfigured();
      FontObject fontObject = FONT_OBJECTS.get(id);
      if (fontObject == null) {
         throw new IllegalArgumentException("Font not registered: " + id);
      } else {
         return fontObject;
      }
   }

   static synchronized MsdfFont resolve(FontObject fontObject) {
      ensureBackendConfigured();
      MsdfFont font = REGISTERED_FONTS.get(fontObject.id);
      if (font == null) {
         throw new IllegalStateException("Font not registered: " + fontObject.id);
      } else {
         return font;
      }
   }

   public static synchronized boolean hasGlyph(FontObject fontObject, int codepoint) {
      if (fontObject == null) {
         return false;
      }
      try {
         MsdfFont font = REGISTERED_FONTS.get(fontObject.id);
         return font != null && font.glyph(codepoint) != null;
      } catch (Throwable ignored) {
         return false;
      }
   }

   private static void configureBackend(GlBackend glBackend) {
      Objects.requireNonNull(glBackend, "backend");
      if (backendConfigured) {
         if (backend != glBackend) {
            throw new IllegalStateException("FontRegistry already initialized with a different backend instance");
         }
      } else {
         backend = glBackend;
         backendConfigured = true;
         registerBuiltinFonts();
      }
   }

   private static void registerBuiltinFonts() {
      preload();
      CompletableFuture<Map<FontDefinition, MsdfFont.Decoded>> future = preloadFuture;
      Map<FontDefinition, MsdfFont.Decoded> decoded = future != null
              ? future.join() : decodeBuiltinFonts();
      preloadFuture = null;
      for (FontDefinition definition : BUILTIN_FONTS) {
         registerDecoded(definition, decoded.get(definition));
      }
   }

   private static Map<FontDefinition, MsdfFont.Decoded> decodeBuiltinFonts() {
      Map<FontDefinition, MsdfFont.Decoded> decoded = new java.util.concurrent.ConcurrentHashMap<>();
      BUILTIN_FONTS.parallelStream().forEach(definition -> {
         try {
            decoded.put(definition,
                  MsdfFont.decode(definition.jsonPath, definition.texturePath));
         } catch (RuntimeException primaryFailure) {
            if (definition.fallbackJsonPath == null
                  || definition.fallbackTexturePath == null) {
               throw primaryFailure;
            }
            System.err.println("[RealClient] Optional font '" + definition.handle.id
                  + "' is unavailable; using its fallback: "
                  + primaryFailure.getMessage());
            decoded.put(definition, MsdfFont.decode(
                  definition.fallbackJsonPath, definition.fallbackTexturePath));
         }
      });
      return decoded;
   }

   private static void registerDecoded(FontDefinition definition, MsdfFont.Decoded decoded) {
      if (decoded == null) {
         throw new IllegalStateException("Font decode failed / missing: " + definition.handle.id);
      }
      MsdfFont font = MsdfFont.finishUpload(backend, decoded);
      REGISTERED_FONTS.put(definition.handle.id, font);
      FONT_OBJECTS.put(definition.handle.id, definition.handle);
   }

   private static FontObject handle(String id) {
      return new FontObject(id);
   }

   private static FontDefinition font(FontObject handle, String resourceName) {
      String basePath = fontBasePath(resourceName);
      return new FontDefinition(
            handle, basePath + ".json", basePath + ".png", null, null);
   }

   private static FontDefinition optionalFont(
         FontObject handle, String resourceName, String fallbackResourceName) {
      String basePath = fontBasePath(resourceName);
      String fallbackBasePath = fontBasePath(fallbackResourceName);
      return new FontDefinition(
            handle, basePath + ".json", basePath + ".png",
            fallbackBasePath + ".json", fallbackBasePath + ".png");
   }

   public static synchronized FontObject find(String id) {
      if (id == null) return null;
      return FONT_OBJECTS.get(id);
   }

   private static String fontBasePath(String resourceName) {
      return "assets/realclient/fonts/" + resourceName + "/" + resourceName;
   }

   private static final class FontDefinition {
      private final FontObject handle;
      private final String jsonPath;
      private final String texturePath;
      private final String fallbackJsonPath;
      private final String fallbackTexturePath;

      private FontDefinition(
            FontObject handle,
            String jsonPath,
            String texturePath,
            String fallbackJsonPath,
            String fallbackTexturePath) {
         this.handle = handle;
         this.jsonPath = jsonPath;
         this.texturePath = texturePath;
         this.fallbackJsonPath = fallbackJsonPath;
         this.fallbackTexturePath = fallbackTexturePath;
      }
   }

    public static synchronized void reset() {
      REGISTERED_FONTS.clear();
      FONT_OBJECTS.clear();
      backend = null;
      backendConfigured = false;
      rendererFontsInitialized = false;
      registeredRenderer = null;
      preloadFuture = null;
   }

    private static void ensureBackendConfigured() {
      if (!backendConfigured || backend == null) {
         throw new IllegalStateException("FontRegistry.initialize(backend, renderer) must be called before use");
      }
   }
}
