package vesence.utils.lang;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import vesence.ui.SettingsWindow;

/**
 * Display-only translation layer: client names, descriptions, settings and modes are written in Russian in code
 * (and used as config keys), so they are translated here only when they are drawn and the English language is selected.
 */
@Environment(EnvType.CLIENT)
public final class Lang {
   private static final Map<String, String> EN = new HashMap<>();
   private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
   private static final Pattern TYPE_N = Pattern.compile("^Тип (\\d+)$");
   private static final Pattern SLOT_N = Pattern.compile("^Слот (\\d+)$");
   private static final Pattern HAS_CYRILLIC = Pattern.compile("[\\u0400-\\u04FF]");
   private static boolean loaded;

   private Lang() {
   }

   public static boolean isEnglish() {
      // The whole GUI is English-only now; Russian strings stay in code as config keys
      // and are translated at draw time from en.tsv.
      return true;
   }

   /** Translates a Russian UI string when English is selected; otherwise (or when unknown) returns it unchanged. */
   /** Быстрая проверка без регулярки и аллокаций: tr() вызывается на каждый нарисованный и измеренный текст. */
   private static boolean hasCyrillic(String text) {
      for (int i = 0, n = text.length(); i < n; i++) {
         char c = text.charAt(i);
         if (c >= 'Ѐ' && c <= 'ӿ') {
            return true;
         }
      }
      return false;
   }

   public static String tr(String text) {
      if (text == null || text.isEmpty() || !isEnglish()) {
         return text;
      }
      if (!hasCyrillic(text)) {
         return text;
      }
      String cached = CACHE.get(text);
      if (cached != null) {
         return cached;
      }
      String result = translate(text);
      CACHE.put(text, result);
      return result;
   }

   /** Picks the Russian or English variant. */
   public static String t(String ru, String en) {
      return isEnglish() ? en : ru;
   }

   private static String translate(String text) {
      load();
      String direct = EN.get(text);
      if (direct != null) {
         return direct;
      }
      String trimmed = text.trim();
      if (!trimmed.equals(text)) {
         String t = EN.get(trimmed);
         if (t != null) {
            return text.substring(0, text.indexOf(trimmed.charAt(0))) + t
                  + text.substring(text.lastIndexOf(trimmed.charAt(trimmed.length() - 1)) + 1);
         }
      }
      Matcher m = TYPE_N.matcher(text);
      if (m.matches()) {
         return "Type " + m.group(1);
      }
      m = SLOT_N.matcher(text);
      if (m.matches()) {
         return "Slot " + m.group(1);
      }
      // "Name#2" style duplicates
      int hash = text.lastIndexOf('#');
      if (hash > 0) {
         String base = EN.get(text.substring(0, hash));
         if (base != null) {
            return base + text.substring(hash);
         }
      }
      // No dictionary entry: transliterate instead of leaking Cyrillic into the GUI.
      // The GUI is English-only, so a label must never be drawn in Russian glyphs.
      return transliterate(text);
   }

   private static String transliterate(String text) {
      StringBuilder out = new StringBuilder(text.length() + 4);
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         String latin = switch (c) {
            case 'а' -> "a"; case 'б' -> "b"; case 'в' -> "v"; case 'г' -> "g";
            case 'д' -> "d"; case 'е' -> "e"; case 'ё' -> "yo"; case 'ж' -> "zh";
            case 'з' -> "z"; case 'и' -> "i"; case 'й' -> "y"; case 'к' -> "k";
            case 'л' -> "l"; case 'м' -> "m"; case 'н' -> "n"; case 'о' -> "o";
            case 'п' -> "p"; case 'р' -> "r"; case 'с' -> "s"; case 'т' -> "t";
            case 'у' -> "u"; case 'ф' -> "f"; case 'х' -> "h"; case 'ц' -> "ts";
            case 'ч' -> "ch"; case 'ш' -> "sh"; case 'щ' -> "sch"; case 'ъ' -> "";
            case 'ы' -> "y"; case 'ь' -> ""; case 'э' -> "e"; case 'ю' -> "yu";
            case 'я' -> "ya";
            case 'А' -> "A"; case 'Б' -> "B"; case 'В' -> "V"; case 'Г' -> "G";
            case 'Д' -> "D"; case 'Е' -> "E"; case 'Ё' -> "Yo"; case 'Ж' -> "Zh";
            case 'З' -> "Z"; case 'И' -> "I"; case 'Й' -> "Y"; case 'К' -> "K";
            case 'Л' -> "L"; case 'М' -> "M"; case 'Н' -> "N"; case 'О' -> "O";
            case 'П' -> "P"; case 'Р' -> "R"; case 'С' -> "S"; case 'Т' -> "T";
            case 'У' -> "U"; case 'Ф' -> "F"; case 'Х' -> "H"; case 'Ц' -> "Ts";
            case 'Ч' -> "Ch"; case 'Ш' -> "Sh"; case 'Щ' -> "Sch"; case 'Ъ' -> "";
            case 'Ы' -> "Y"; case 'Ь' -> ""; case 'Э' -> "E"; case 'Ю' -> "Yu";
            case 'Я' -> "Ya";
            default -> null;
         };
         if (latin == null) {
            out.append(c);
         } else {
            out.append(latin);
         }
      }
      return out.toString();
   }

   private static synchronized void load() {
      if (loaded) {
         return;
      }
      loaded = true;
      try (InputStream in = Lang.class.getResourceAsStream("/assets/vesence/lang/en.tsv")) {
         if (in == null) {
            return;
         }
         BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
         String line;
         while ((line = reader.readLine()) != null) {
            int tab = line.indexOf('\t');
            if (tab <= 0) {
               continue;
            }
            String ru = unescape(line.substring(0, tab));
            String en = unescape(line.substring(tab + 1));
            EN.put(ru, en);
         }
      } catch (Exception ignored) {
      }
   }

   private static String unescape(String s) {
      if (s.indexOf('\\') < 0) {
         return s;
      }
      StringBuilder sb = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c == '\\' && i + 1 < s.length()) {
            char n = s.charAt(++i);
            sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
         } else {
            sb.append(c);
         }
      }
      return sb.toString();
   }
}
