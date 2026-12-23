package realclient.utils.render.text;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import realclient.renderengine.render.Renderer2D;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;

@Environment(EnvType.CLIENT)
public final class AnimatedText {

   public static final int ALIGN_LEFT = 0;
   public static final int ALIGN_CENTER = 1;
   public static final int ALIGN_RIGHT = 2;

   private static final long DURATION_MS = 165L;
   private static final long PRUNE_AFTER_MS = 15_000L;
   private static final float WIDTH_LERP_SPEED = 15.0f;

   private static final float DEFAULT_MIN_ALPHA = 0.55f;

   public static final float WAYPOINT_MIN_ALPHA = 0.9f;

   private static final Map<Object, State> STATES = new HashMap<>();
   private static long lastPrune = 0L;

   private AnimatedText() {
   }

   private static final class State {
      FormattedText current = FormattedText.EMPTY;
      FormattedText from = FormattedText.EMPTY;
      FormattedText to = FormattedText.EMPTY;
      FormattedText requested = FormattedText.EMPTY;
      long transitionStart = 0L;
      boolean initialized = false;
      boolean transitioning = false;
      float animatedWidth = 0.0f;
      float targetWidth = 0.0f;
      boolean widthInit = false;
      long lastWidthUpdate = 0L;
      long lastTouch = System.currentTimeMillis();
   }

   private static final class FormattedText {
      static final FormattedText EMPTY = new FormattedText("", new int[0], new boolean[0]);

      final String text;
      final int[] colors;
      final boolean[] hasColor;

      FormattedText(String text, int[] colors, boolean[] hasColor) {
         this.text = text;
         this.colors = colors;
         this.hasColor = hasColor;
      }
   }

   private static State state(Object key) {
      State s = STATES.get(key);
      if (s == null) {
         s = new State();
         STATES.put(key, s);
      }
      s.lastTouch = System.currentTimeMillis();
      maybePrune();
      return s;
   }

   private static void maybePrune() {
      long now = System.currentTimeMillis();
      if (now - lastPrune < 4000L) return;
      lastPrune = now;
      STATES.entrySet().removeIf(e -> now - e.getValue().lastTouch > PRUNE_AFTER_MS);
   }

   private static float clamp01(float value) {
      return Math.max(0f, Math.min(1f, value));
   }

   private static float smoothStep(float t) {
      t = clamp01(t);
      return t * t * (3f - 2f * t);
   }

   private static int withAlphaMul(int color, float mul) {
      int base = (color >>> 24) & 0xFF;
      int a = Math.round(base * clamp01(mul));
      return (a << 24) | (color & 0x00FFFFFF);
   }

   private static boolean isAnimatedSymbol(char c) {
      return Character.isDigit(c) || c == ',' || c == '.';
   }

   private static boolean needsAnimatedTransition(FormattedText from, FormattedText to) {
      int length = Math.max(from.text.length(), to.text.length());
      for (int i = 0; i < length; i++) {
         char oldChar = charAtOrZero(from.text, i);
         char newChar = charAtOrZero(to.text, i);
         if (oldChar != newChar && (isAnimatedSymbol(oldChar) || isAnimatedSymbol(newChar))) {
            return true;
         }
      }
      return false;
   }

   private static char charAtOrZero(String text, int index) {
      return index >= 0 && index < text.length() ? text.charAt(index) : '\0';
   }

   private static FormattedText parseFormattedText(String raw) {
      if (raw == null || raw.isEmpty()) return FormattedText.EMPTY;
      if (raw.indexOf("${") < 0 || !ColorFormat.PATTERN.matcher(raw).find()) {
         return new FormattedText(raw, new int[raw.length()], new boolean[raw.length()]);
      }

      StringBuilder visible = new StringBuilder(raw.length());
      java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
      java.util.ArrayList<Boolean> hasColors = new java.util.ArrayList<>();
      Matcher matcher = ColorFormat.PATTERN.matcher(raw);
      int cursor = 0;
      int activeColor = 0;
      boolean hasActiveColor = false;

      while (matcher.find()) {
         appendSegment(raw, cursor, matcher.start(), visible, colors, hasColors, activeColor, hasActiveColor);
         String type = matcher.group(1);
         if (type == null) {
            hasActiveColor = false;
         } else {
            int red = clampColorComponent(matcher.group(2));
            int green = clampColorComponent(matcher.group(3));
            int blue = clampColorComponent(matcher.group(4));
            int alpha = type.equalsIgnoreCase("rgba") && matcher.group(5) != null
                  ? clampColorComponent(matcher.group(5)) : 255;
            activeColor = (alpha << 24) | (red << 16) | (green << 8) | blue;
            hasActiveColor = true;
         }
         cursor = matcher.end();
      }
      appendSegment(raw, cursor, raw.length(), visible, colors, hasColors, activeColor, hasActiveColor);

      int length = visible.length();
      int[] colorArray = new int[length];
      boolean[] hasColorArray = new boolean[length];
      for (int i = 0; i < length; i++) {
         colorArray[i] = colors.get(i);
         hasColorArray[i] = hasColors.get(i);
      }
      return new FormattedText(visible.toString(), colorArray, hasColorArray);
   }

   private static void appendSegment(String raw, int start, int end, StringBuilder visible,
                                     java.util.ArrayList<Integer> colors, java.util.ArrayList<Boolean> hasColors,
                                     int activeColor, boolean hasActiveColor) {
      for (int i = start; i < end; i++) {
         visible.append(raw.charAt(i));
         colors.add(activeColor);
         hasColors.add(hasActiveColor);
      }
   }

   private static int clampColorComponent(String value) {
      return Math.max(0, Math.min(255, Integer.parseInt(value)));
   }

   public static float width(Object key) {
      State s = STATES.get(key);
      return s == null ? 0f : s.animatedWidth;
   }

   public static float measure(Renderer2D r, FontObject font, Object key, String text, float size) {
      long now = System.currentTimeMillis();
      State s = state(key);
      updateState(r, font, s, parseFormattedText(text == null ? "" : text), size, now);
      return s.animatedWidth;
   }

   private static void updateState(Renderer2D r, FontObject font, State s, FormattedText text, float size, long now) {
      if (!s.initialized) {
         s.current = text;
         s.requested = text;
         s.initialized = true;
      } else {
         s.requested = text;
      }

      if (s.transitioning && now - s.transitionStart >= DURATION_MS) {
         s.current = s.to;
         s.transitioning = false;
      }

      if (s.transitioning && !sameFormattedText(s.to, s.requested)) {
         s.from = s.to;
         s.to = s.requested;
         s.transitionStart = now;
      }

      if (!s.transitioning && !sameFormattedText(s.current, s.requested)) {
         if (needsAnimatedTransition(s.current, s.requested)) {
            s.from = s.current;
            s.to = s.requested;
            s.transitionStart = now;
            s.transitioning = true;
         } else {
            s.current = s.requested;
         }
      }

      FormattedText layoutText = s.transitioning ? s.to : s.current;
      float targetWidth = r.measureText(font, layoutText.text, size).width;
      if (!s.widthInit) {
         s.animatedWidth = targetWidth;
         s.targetWidth = targetWidth;
         s.widthInit = true;
         s.lastWidthUpdate = now;
      } else {
         float dt = Math.min(Math.max(0L, now - s.lastWidthUpdate) / 1000.0f, 0.1f);
         s.lastWidthUpdate = now;
         s.targetWidth = targetWidth;
         float factor = 1.0f - (float) Math.exp(-WIDTH_LERP_SPEED * dt);
         s.animatedWidth += (s.targetWidth - s.animatedWidth) * factor;
         if (Math.abs(s.targetWidth - s.animatedWidth) < 0.02f) {
            s.animatedWidth = s.targetWidth;
         }
      }
   }

   private static boolean sameFormattedText(FormattedText a, FormattedText b) {
      if (a == b) return true;
      if (a == null || b == null || !a.text.equals(b.text)) return false;
      return java.util.Arrays.equals(a.colors, b.colors)
            && java.util.Arrays.equals(a.hasColor, b.hasColor);
   }

   public static float draw(Renderer2D r, FontObject font, Object key, String text,
                            float x, float y, float size, int color, int align) {
      return drawInternal(r, font, key, text, x, y, size, color, null, align, DEFAULT_MIN_ALPHA);
   }

   public static float draw(Renderer2D r, FontObject font, Object key, String text,
                            float x, float y, float size, int color, int align, float minAlpha) {
      return drawInternal(r, font, key, text, x, y, size, color, null, align, minAlpha);
   }

   public static float draw(Renderer2D r, FontObject font, Object key, String text,
                            float x, float y, float size, int[] gradient, int align) {
      int single = (gradient != null && gradient.length > 0) ? gradient[0] : 0xFFFFFFFF;
      return drawInternal(r, font, key, text, x, y, size, single, gradient, align, DEFAULT_MIN_ALPHA);
   }

   private static float drawInternal(Renderer2D r, FontObject font, Object key, String text,
                                     float x, float y, float size, int color, int[] gradient, int align,
                                     float minAlpha) {
      if (text == null) text = "";
      long now = System.currentTimeMillis();
      State s = state(key);
      updateState(r, font, s, parseFormattedText(text), size, now);

      FormattedText layoutText = s.transitioning ? s.to : s.current;
      float animWidth = s.animatedWidth;
      float fullWidth = r.measureText(font, layoutText.text, size).width;

      float startX;
      switch (align) {
         case ALIGN_CENTER:
            startX = x - animWidth / 2f;
            break;
         case ALIGN_RIGHT:
            startX = x - animWidth;
            break;
         default:
            startX = x;
            break;
      }

      if (!s.transitioning) {
         drawStaticText(r, font, layoutText, startX, y, size, color, gradient, fullWidth);
         return animWidth;
      }

      float rawProgress = clamp01((now - s.transitionStart) / (float) DURATION_MS);
      float moveProgress = smoothStep(rawProgress);
      float textHeight = Math.max(1f, r.measureText(font, "0", size).height);
      float travel = textHeight * 0.22f;

      float clipTop = y - textHeight * 0.72f;
      float clipHeight = textHeight * 0.94f;
      float horizontalPadding = Math.max(0.5f, size * 0.035f);
      int prefixLength = commonPrefixLength(s.from.text, s.to.text);
      int suffixLength = commonSuffixLength(s.from.text, s.to.text, prefixLength);
      int oldMiddleEnd = s.from.text.length() - suffixLength;
      int newMiddleEnd = s.to.text.length() - suffixLength;
      int length = s.to.text.length();

      for (int i = 0; i < length; i++) {
         int oldIndex = mappedOldIndex(i, prefixLength, oldMiddleEnd, newMiddleEnd);
         char oldChar = charAtOrZero(s.from.text, oldIndex);
         char newChar = charAtOrZero(s.to.text, i);
         float newAdvance = prefixWidth(r, font, layoutText.text, i, size);
         float oldAdvance = oldIndex >= 0
               ? prefixWidth(r, font, s.from.text, oldIndex, size) : newAdvance;
         float advance = oldAdvance + (newAdvance - oldAdvance) * moveProgress;
         int fallbackColor = colorAt(gradient, color, fullWidth, newAdvance);
         boolean animated = oldChar != newChar && (isAnimatedSymbol(oldChar) || isAnimatedSymbol(newChar));

         if (!animated) {
            if (newChar != '\0') {
               drawGlyph(r, font, newChar, startX + advance, y, size,
                     resolveColor(s.to, i, fallbackColor), 1f);
            }
            continue;
         }

         float oldWidth = glyphWidth(r, font, oldChar, size);
         float newWidth = glyphWidth(r, font, newChar, size);
         float slotWidth = Math.max(oldWidth, newWidth);
         if (slotWidth <= 0f) slotWidth = Math.max(1f, size * 0.25f);

         r.pushClipRect(startX + advance - horizontalPadding, clipTop,
               slotWidth + horizontalPadding * 2f, clipHeight);
         try {
            if (oldChar != '\0') {
               float oldAlpha = Math.max(minAlpha * (1f - rawProgress), 1f - moveProgress);
               drawGlyph(r, font, oldChar, startX + advance, y - travel * moveProgress,
                     size, resolveColor(s.from, oldIndex, fallbackColor), oldAlpha);
            }
            if (newChar != '\0') {
               float newAlpha = minAlpha + (1f - minAlpha) * moveProgress;
               newAlpha *= smoothStep(rawProgress / 0.82f);
               drawGlyph(r, font, newChar, startX + advance, y + travel * (1f - moveProgress),
                     size, resolveColor(s.to, i, fallbackColor), newAlpha);
            }
         } finally {
            r.popClipRect();
         }
      }

      int removedMiddleChars = (oldMiddleEnd - prefixLength) - (newMiddleEnd - prefixLength);
      for (int i = 0; i < removedMiddleChars; i++) {
         int oldIndex = prefixLength + i;
         char oldChar = charAtOrZero(s.from.text, oldIndex);
         if (oldChar == '\0') continue;
         float oldAdvance = prefixWidth(r, font, s.from.text, oldIndex, size);
         float collapseAdvance = prefixWidth(r, font, s.to.text, prefixLength, size);
         float advance = oldAdvance + (collapseAdvance - oldAdvance) * moveProgress;
         float slotWidth = Math.max(1f, glyphWidth(r, font, oldChar, size));
         int fallbackColor = colorAt(gradient, color, fullWidth, collapseAdvance);
         r.pushClipRect(startX + advance - horizontalPadding, clipTop,
               slotWidth + horizontalPadding * 2f, clipHeight);
         try {
            float oldAlpha = Math.max(minAlpha * (1f - rawProgress), 1f - moveProgress);
            drawGlyph(r, font, oldChar, startX + advance, y - travel * moveProgress,
                  size, resolveColor(s.from, oldIndex, fallbackColor), oldAlpha);
         } finally {
            r.popClipRect();
         }
      }

      return animWidth;
   }

   private static int commonPrefixLength(String oldText, String newText) {
      int limit = Math.min(oldText.length(), newText.length());
      int i = 0;
      while (i < limit && oldText.charAt(i) == newText.charAt(i)) i++;
      return i;
   }

   private static int commonSuffixLength(String oldText, String newText, int prefixLength) {
      int oldAvailable = oldText.length() - prefixLength;
      int newAvailable = newText.length() - prefixLength;
      int limit = Math.min(oldAvailable, newAvailable);
      int count = 0;
      while (count < limit
            && oldText.charAt(oldText.length() - 1 - count)
            == newText.charAt(newText.length() - 1 - count)) {
         count++;
      }
      return count;
   }

   private static int mappedOldIndex(int newIndex, int prefixLength,
                                     int oldMiddleEnd, int newMiddleEnd) {
      if (newIndex < prefixLength) return newIndex;
      if (newIndex >= newMiddleEnd) {
         return oldMiddleEnd + (newIndex - newMiddleEnd);
      }

      int distanceFromMiddleEnd = newMiddleEnd - newIndex;
      int oldIndex = oldMiddleEnd - distanceFromMiddleEnd;
      return oldIndex >= prefixLength ? oldIndex : -1;
   }

   private static void drawStaticText(Renderer2D r, FontObject font, FormattedText text, float x, float y,
                                      float size, int color, int[] gradient, float fullWidth) {
      for (int i = 0; i < text.text.length(); i++) {
         float advance = prefixWidth(r, font, text.text, i, size);
         int fallbackColor = colorAt(gradient, color, fullWidth, advance);
         drawGlyph(r, font, text.text.charAt(i), x + advance, y, size,
               resolveColor(text, i, fallbackColor), 1f);
      }
   }

   private static int resolveColor(FormattedText text, int index, int fallbackColor) {
      if (index < 0 || index >= text.hasColor.length || !text.hasColor[index]) return fallbackColor;
      int inlineColor = text.colors[index];
      int alpha = ((fallbackColor >>> 24) & 0xFF) * ((inlineColor >>> 24) & 0xFF) / 255;
      return (alpha << 24) | (inlineColor & 0x00FFFFFF);
   }

   private static void drawGlyph(Renderer2D r, FontObject font, char glyph, float x, float y,
                                 float size, int color, float alpha) {
      int faded = withAlphaMul(color, alpha);
      if (((faded >>> 24) & 0xFF) > 0) {
         r.text(font, x, y, size, String.valueOf(glyph), faded);
      }
   }

   private static float prefixWidth(Renderer2D r, FontObject font, String text, int end, float size) {
      int safeEnd = Math.max(0, Math.min(end, text.length()));
      return r.measureText(font, text.substring(0, safeEnd), size).width;
   }

   private static float glyphWidth(Renderer2D r, FontObject font, char glyph, float size) {
      return glyph == '\0' ? 0f : r.measureText(font, String.valueOf(glyph), size).width;
   }

   private static int colorAt(int[] gradient, int color, float fullWidth, float advance) {
      if (gradient != null && gradient.length >= 2) {
         float t = fullWidth <= 0f ? 0f : (advance + 0.5f) / fullWidth;
         return sampleGradient(gradient, t);
      }
      return color;
   }

   private static int sampleGradient(int[] colors, float t) {
      if (colors == null || colors.length == 0) return 0xFFFFFFFF;
      if (colors.length == 1) return colors[0];
      t = clamp01(t);
      float scaled = t * (colors.length - 1);
      int idx = (int) Math.floor(scaled);
      if (idx >= colors.length - 1) return colors[colors.length - 1];
      float f = scaled - idx;
      int c0 = colors[idx], c1 = colors[idx + 1];
      int a = Math.round(((c0 >>> 24) & 0xFF) + (((c1 >>> 24) & 0xFF) - ((c0 >>> 24) & 0xFF)) * f);
      int rr = Math.round(((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * f);
      int g = Math.round(((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * f);
      int b = Math.round((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * f);
      return (a << 24) | (rr << 16) | (g << 8) | b;
   }
}
