package vesence.utils.notifications;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.MultiBooleanSetting;
import vesence.module.impl.misc.ClickGui;
import vesence.module.impl.visuals.Hud;
import vesence.module.impl.visuals.HudElement;
import vesence.renderengine.render.Renderer2D;
import vesence.utils.render.BorderRadius;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.math.animation.anim.util.Animation2;
import vesence.utils.render.math.animation.anim.util.Easings;
import vesence.utils.render.text.ColorFormat;
import vesence.utils.render.text.FontObject;
import vesence.utils.render.text.FontRegistry;
import vesence.utils.render.ttf.TtfFonts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Environment(EnvType.CLIENT)
public class Notifications {

    private static final CopyOnWriteArrayList<Notification> active = new CopyOnWriteArrayList<>();
    private static final float FONT_SIZE = 27;
    private static final float PADDING_H = 12;
    private static final float PADDING_V = 7;
    private static final float NOTIF_GAP = -2;
    private static final float FADE_DURATION = 0.2f;
    private static final float Y_DURATION = 0.4f;
    private static final float MODERN_Y_DURATION = 0.28f;
    private static final float MODERN_CASCADE_DELAY = 0.055f;
    private static final float MODERN_EXIT_DURATION = 0.28f;
    private static final float TOGGLE_W = 25;
    private static final float TOGGLE_H = 14;
    private static final float TOGGLE_KNOB = 10;
    private static final float TOGGLE_GAP = 8;
    private static final float ICON_SIZE = 26.5f;
    private static final float ICON_GAP = 3;

    public static final BooleanSetting blurSetting = new BooleanSetting("Размытие", true);

    public static final BooleanSetting mentionAlert = new BooleanSetting("Упоминание в чате", true);
    public static final BooleanSetting potionAlert = new BooleanSetting("Окончание зелий", true);
    public static final ModeSetting styleSetting = new ModeSetting(
            "Стиль уведомлений", "Новые", "Новые", "Старые");
    public static final MultiBooleanSetting notificationTypes =
            new MultiBooleanSetting("Типы уведомлений", notificationDefaults());

    private static boolean nextFromLeft = true;
    private static String lastPresetKey = "";
    private static long lastPresetAt;
    // Notification HUD variants are rendered serially on the client render
    // thread, so one snapshot avoids per-frame allocation and stale references.
    private static final List<Notification> renderSnapshot = new ArrayList<>();
    private static float[] classicHeights = new float[0];

    public static boolean isLegacyStyle() {
        return styleSetting.is("Старые");
    }

    public static void add(String text) {
        active.add(new Notification(text, (long) (1.5 * 1000)));
    }

    public static void add(String text, double lifetimeSeconds) {
        active.add(new Notification(text, (long) (lifetimeSeconds * 1000)));
    }

    public static void add(String text, boolean state) {
        active.add(new Notification(text, state, (long) (1.5 * 1000)));
    }

    public static void add(String text, boolean state, double lifetimeSeconds) {
        active.add(new Notification(text, state, (long) (lifetimeSeconds * 1000)));
    }

    public static void add(ItemStack stack, String text) {
        active.add(new Notification(text, stack, (long) (1.5 * 1000)));
    }

    public static void add(ItemStack stack, String text, double lifetimeSeconds) {
        active.add(new Notification(text, stack, (long) (lifetimeSeconds * 1000)));
    }

    public static void add(String iconText, String text) {
        active.add(new Notification(text, iconText, (long) (1.5 * 1000)));
    }

    public static void add(String iconText, String text, double lifetimeSeconds) {
        active.add(new Notification(text, iconText, (long) (lifetimeSeconds * 1000)));
    }

    public static void add(String text, String iconText, FontObject iconFont, FontObject textFont) {
        add(text, iconText, iconFont, textFont, 1.5);
    }

    public static void add(String text, String iconText, FontObject iconFont, FontObject textFont,
                           double lifetimeSeconds) {
        active.add(new Notification(text, null, iconText, false, false,
                iconFont, textFont, 0, (long) (lifetimeSeconds * 1000)));
    }

    public static void show(NotificationPreset preset, String details) {
        show(preset, details, 3.0);
    }

    public static void show(NotificationPreset preset, String details, double lifetimeSeconds) {
        if (preset == null || !notificationTypes.get(preset.toggleName())) {
            return;
        }
        String dedupeKey = preset.name() + '\u0000' + (details == null ? "" : details);
        long now = System.currentTimeMillis();
        synchronized (Notifications.class) {
            if (dedupeKey.equals(lastPresetKey) && now - lastPresetAt < 500L) {
                return;
            }
            lastPresetKey = dedupeKey;
            lastPresetAt = now;
        }
        int accent = preset.accentColor();
        String text = ColorFormat.color(accent >> 16 & 0xFF, accent >> 8 & 0xFF, accent & 0xFF)
                + preset.title();
        if (details != null && !details.isBlank()) {
            text += ColorFormat.color(165, 170, 181) + " · "
                    + ColorFormat.color(255, 255, 255) + details;
        }
        active.add(new Notification(text, preset.icon(), null, false, false,
                null, null, accent, (long) (lifetimeSeconds * 1000)));
        vesence.utils.render.utils.ClientSound.playNotification();
    }

    public static void addMention() {
        add("A", ColorFormat.color(255,255,255) + "Вас упомянули в чате!", 3.0);
    }

    public static void addPotionEnd(String potionName) {
        add("A", ColorFormat.color(255,255,255) + "У вас кончилась " + potionName + "!", 3.0);
    }

    private static Notification example = null;

    public static void showExample() {
        if (example == null) {
            example = new Notification(ColorFormat.color(255, 255, 255) + "Notification Example", "A", Long.MAX_VALUE / 2);
        }
    }

    public static void hideExample() {
        example = null;
    }

    private static float lastCenterX, lastTopY, lastWidth, lastHeight;
    private static float lastModernWidth, lastModernHeight;
    private static float lastSimpleWidth, lastSimpleHeight;
    private static float classicAnchorWidth = 220f;
    private static float modernAnchorWidth = 260f;
    private static float simpleAnchorWidth = 300f;

    public static float boundsWidth()  { return lastWidth; }
    public static float boundsHeight() { return lastHeight; }
    public static float boundsOffsetX() { return (classicAnchorWidth - lastWidth) / 2f; }
    public static float modernBoundsWidth()  { return lastModernWidth; }
    public static float modernBoundsHeight() { return lastModernHeight; }
    public static float simpleBoundsWidth()  { return lastSimpleWidth; }
    public static float simpleBoundsHeight() { return lastSimpleHeight; }
    public static float simpleBoundsOffsetX() { return (simpleAnchorWidth - lastSimpleWidth) / 2f; }

    public enum StackAlignment {
        LEFT,
        CENTER,
        RIGHT
    }

    public static StackAlignment alignmentFor(float visualCenterX, float screenWidth) {
        if (visualCenterX < screenWidth / 3f) return StackAlignment.LEFT;
        if (visualCenterX > screenWidth * 2f / 3f) return StackAlignment.RIGHT;
        return StackAlignment.CENTER;
    }

    private static float alignedX(float panelX, float panelWidth, float cardWidth, StackAlignment alignment) {
        return switch (alignment) {
            case LEFT -> panelX;
            case RIGHT -> panelX + panelWidth - cardWidth;
            case CENTER -> panelX + (panelWidth - cardWidth) / 2f;
        };
    }

    public static void render(Renderer2D renderer, DrawContext ctx, int screenWidth, int screenHeight) {
        render(renderer, ctx, screenWidth / 2f - 110f, screenHeight / 2f + 30f, 1f, StackAlignment.CENTER);
    }

    public static void render(Renderer2D renderer, DrawContext ctx, float panelX, float topY, float scale,
                              StackAlignment alignment) {
        long now = System.currentTimeMillis();

        active.removeIf(n -> {
            n.update(now);
            return n.isDead();
        });

        List<Notification> list = renderSnapshot;
        list.clear();
        list.addAll(active);
        if (example != null) {
            example.update(now);
            list.add(example);
        }

        if (list.isEmpty()) {
            lastWidth = 0;
            lastHeight = 0;
            lastCenterX = panelX;
            lastTopY = topY;
            return;
        }

        final float FS = FONT_SIZE * scale;
        final float padH = PADDING_H * scale;
        final float padV = PADDING_V * scale;
        final float gap = NOTIF_GAP * scale;
        final float togW = TOGGLE_W * scale, togH = TOGGLE_H * scale, togKnob = TOGGLE_KNOB * scale, togGap = TOGGLE_GAP * scale;
        final float icoSize = ICON_SIZE * scale, icoGap = ICON_GAP * scale;

        if (classicHeights.length < list.size()) classicHeights = new float[list.size()];
        float[] heights = classicHeights;

        for (int i = 0; i < list.size(); i++) {
            Notification n = list.get(i);
            float textW = renderer.measureText(textFont(n), n.text, FS).width;
            heights[i] = FS + padV * 2;

            if (n.isToggle && !hasTextIcon(n)) {
                n.width = textW + togW + togGap + padH * 1.5f;
            } else if (hasItemIcon(n)) {
                n.width = textW + icoSize + icoGap + padH * 1.5f - 7 * scale;
            } else if (hasTextIcon(n)) {
                float iconW = renderer.measureText(iconFont(n), n.iconText, FS).width;
                n.width = textW + iconW + icoGap + padH * 1.5f + 10 * scale;
            } else {
                n.width = textW + padH * 1.5f;
            }
        }

        float targetY = 0f;
        float maxW = 0;
        float layoutHeight = 0f;
        for (int i = 0; i < list.size(); i++) {
            Notification n = list.get(i);
            float h = heights[i];
            n.targetY = targetY;
            n.yAnim.update();

            if (!n.placed) {
                n.yAnim.set(targetY);
                n.placed = true;
            } else if (Math.abs(n.yAnim.get() - targetY) > 0.5f) {
                n.yAnim.run(targetY, Y_DURATION, Easings.BACK_OUT, true);
            }

            maxW = Math.max(maxW, n.width);
            targetY += h + gap;
            layoutHeight = Math.max(layoutHeight, targetY - gap);
        }
        float stackWidth = maxW;
        if (example != null) {
            classicAnchorWidth = example.width;
        }
        float anchorCenterX = panelX + classicAnchorWidth / 2f;
        float stackX = anchorCenterX - stackWidth / 2f;
        lastCenterX = anchorCenterX;
        lastTopY = topY;
        lastWidth = stackWidth;
        lastHeight = Math.max(heights[0], layoutHeight);

        for (Notification n : list) {
            float alpha = (float) n.anim.get();
            if (alpha < 0.005f) continue;

            float w = n.width;
            float h = 34 * scale;
            float animY = (float) n.yAnim.get();
            float drawY = topY + animY;

            float slideDir = n.fromLeft ? -1f : 1f;
            float slideDist = 45f * scale;
            float xOffset = isLegacyStyle()
                    ? 0f
                    : (1f - alpha) * slideDist * slideDir;
            float cardX = alignedX(stackX, stackWidth, w, StackAlignment.CENTER) + xOffset;
            float cx = cardX + w / 2f;

            renderer.pushAlpha(alpha);
            if (isLegacyStyle()) {
                if (HudElement.isBlurEnabled()) {
                    renderer.blurSquircle(cx - w / 2f, drawY, w, h,
                            25, 3, BorderRadius.all(15 * scale), alpha);
                }
                renderer.drawSquircle(cx - w / 2f, drawY, w, h,
                        3, BorderRadius.all(15 * scale),
                        ColorUtil.getColor(0,
                                (int) ((HudElement.isBlurEnabled() ? 155 : 255) * alpha)));
                if (Hud.contour.get()) {
                    renderer.drawSquircleOutline(cx - w / 2f, drawY, w, h,
                            3, BorderRadius.all(15 * scale),
                            HudElement.getGlobalContourColor(alpha), 1f);
                }
            } else {
                int theme = Renderer2D.ColorUtil.getClientColor();
                int panelColor = ColorUtil.multAlpha(
                        ColorUtil.multDark(theme, 0.12f), ClickGui.getHudAlpha());
                HudElement.drawHudShadow(renderer, cx - w / 2f, drawY, w, h, 9f, alpha);
                if (ClickGui.blur.get()) {
                    renderer.blur(cx - w / 2f, drawY, w, h,
                            ClickGui.blurStrengthHud.get().floatValue(), 9, 1f);
                }
                renderer.rect(cx - w / 2f, drawY, w, h, 9, panelColor);
            }
            renderer.popAlpha();

            float textY = drawY + (h + FS) / 2f - 8 * scale;
            int[] colors = {
                    ColorUtil.replAlpha(notificationAccent(n), (int) (255 * alpha))
            };

            float textW = renderer.measureText(textFont(n), n.text, FS).width;

            if (n.isToggle && !hasTextIcon(n)) {
                float toggleX = cx - w / 2f + padH - 4 * scale;
                float toggleY = drawY + (h - togH) / 2f;

                if (n.toggleStart == -1) {
                    n.toggleStart = System.currentTimeMillis();
                }
                long elapsed = System.currentTimeMillis() - n.toggleStart;
                float raw = Math.min(elapsed / 800f, 1.0f);
                float eased = 1.0f - (float) Math.pow(1.0f - raw, 3.0f);

                float t = n.toggleState ? eased : (1.0f - eased);

                renderer.drawSquircle(toggleX, toggleY, togW, togH, 1,
                        BorderRadius.all(togH / 2f), ColorUtil.overCol(
                                ColorUtil.replAlpha(-1, (int) (20 * alpha)),
                                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (185 * alpha)),
                                t));
                renderer.drawSquircleOutline(toggleX, toggleY, togW, togH, 1,
                        BorderRadius.all(togH / 2f), ColorUtil.overCol(
                                ColorUtil.replAlpha(-1, (int) (35 * alpha)),
                                ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (215 * alpha)),
                                t), 1);

                float maxTravel = togW - togKnob - 7 * scale;
                float knobX = toggleX + 2 * scale + maxTravel * t;
                float knobY = toggleY + (togH - togKnob) / 2f;

                renderer.drawSquircle(knobX, knobY, togKnob + 3 * scale, togKnob, 1,
                        BorderRadius.all(togKnob / 2f), ColorUtil.overCol(
                                ColorUtil.replAlpha(-1, (int) (125 * alpha)),
                                ColorUtil.replAlpha(-1, (int) (255 * alpha)),
                                t));

                float textX = toggleX + togW + togGap + textW / 2f;
                renderer.textCenter(textFont(n), textX, textY, FS, n.text, colors, 5);

            } else if (hasTextIcon(n)) {
                float iconW = renderer.measureText(iconFont(n), n.iconText, FS).width;
                float contentW = iconW + icoGap + textW;
                float startX = cx - contentW / 2f;

                float iconX = startX + iconW / 2f;
                float textX = startX + iconW + icoGap + textW / 2f;

                renderer.textCenter(iconFont(n), iconX,
                        centeredIconBaseline(n, drawY + h / 2f, FS), FS, n.iconText, colors, 5);
                renderer.textCenter(textFont(n), textX, textY, FS, n.text, colors, 5);

            } else if (hasItemIcon(n)) {
                float contentW = icoSize + icoGap + textW;
                float startX = cx - contentW / 2f;

                float textX = startX + icoSize + icoGap + textW / 2f - 3 * scale;
                renderer.textCenter(textFont(n), textX, textY, FS, n.text, colors, 5);

                if (alpha > 0.01f) {
                    float iconX = startX;
                    float iconY = drawY + (h - icoSize) / 2f;

                    drawModernItemIcon(ctx, n.stack, iconX + icoSize / 2f,
                            iconY + icoSize / 2f, icoSize, scale, alpha);
                }
            } else {
                renderer.textCenter(textFont(n), cx, textY, FS, n.text, colors, 5);
            }
        }
    }

    public static void renderModern(Renderer2D renderer, DrawContext ctx, float panelX, float topY, float scale,
                                    StackAlignment alignment) {
        long now = System.currentTimeMillis();

        active.removeIf(n -> {
            n.update(now);
            return n.isDead();
        });

        List<Notification> list = renderSnapshot;
        list.clear();
        list.addAll(active);
        if (example != null) {
            example.update(now);
            list.add(example);
        }

        if (list.isEmpty()) {
            lastModernWidth = 0;
            lastModernHeight = 0;
            return;
        }

        final float panelPad = 4f * scale;
        final float iconColumnW = 32f * scale;
        final float columnGap = 6f * scale;
        final float pillPad = 10f * scale;
        final float textColumnExtra = 4f * scale;
        final float cardH = 42f * scale;
        final float pillH = 34f * scale;
        final float fontSize = 30 * scale;
        final float rowGap = 4f * scale;
        final float itemSize = 22f * scale;

        float targetY = 0f;
        float maxWidth = 0f;
        float layoutHeight = 0f;
        for (int i = 0; i < list.size(); i++) {
            Notification n = list.get(i);
            float textWidth = renderer.measureText(textFont(n), n.text, fontSize, -0.15f).width;
            n.width = panelPad * 2f + iconColumnW + columnGap + textWidth + pillPad * 2f + textColumnExtra;
            n.targetY = targetY;
            n.yAnim.update();
            n.entryYAnim.update();

            long cascadeDelay = (long) (Math.min(i, 4) * MODERN_CASCADE_DELAY * 1000f);
            if (now - n.createdAt >= cascadeDelay) {
                n.entryYAnim.run(1.0, MODERN_Y_DURATION, Easings.CUBIC_OUT, true);
            }

            if (!n.placed) {
                n.yAnim.set(targetY);
                n.placed = true;
            } else if (Math.abs(n.yAnim.get() - targetY) > 0.5f) {
                n.yAnim.run(targetY, Y_DURATION, Easings.BACK_OUT, true);
            }

            maxWidth = Math.max(maxWidth, n.width);
            targetY += cardH + rowGap;
            layoutHeight = Math.max(layoutHeight, targetY - rowGap);
        }

        float stackWidth = maxWidth;
        if (example != null) {
            modernAnchorWidth = example.width;
        }
        float anchorCenterX = panelX + modernAnchorWidth / 2f;
        float stackX = anchorCenterX - stackWidth / 2f;
        lastModernWidth = stackWidth;
        lastModernHeight = Math.max(cardH, layoutHeight);

        for (Notification n : list) {
            float alpha = (float) n.anim.get() * (float) n.entryYAnim.get();
            if (alpha < 0.005f) continue;

            float cardX = alignedX(stackX, stackWidth, n.width, StackAlignment.CENTER)
                    + (1f - alpha) * 45f * scale * (n.fromLeft ? -1f : 1f);
            float entryOffsetY = (1f - (float) n.entryYAnim.get()) * 14f * scale;
            float exitOffsetY = (float) n.exitYAnim.get() * 12f * scale;
            float cardY = topY + (float) n.yAnim.get() + entryOffsetY + exitOffsetY;
            float innerX = cardX + panelPad + iconColumnW + columnGap;
            float innerW = n.width - (innerX - cardX) - panelPad;
            float innerY = cardY + panelPad;

            int cardColor = ColorUtil.replAlpha(ColorUtil.BLACK, (int) (155 * alpha));
            int pillColor = ColorUtil.replAlpha(-1, (int) (12 * alpha));
            int themeColor = ColorUtil.replAlpha(notificationAccent(n), (int) (240 * alpha));
            int textColor = ColorUtil.replAlpha(-1, (int) (255 * alpha));

            HudElement.drawHudShadow(renderer, cardX, cardY, n.width, cardH, 9f, alpha);
            renderer.blur(cardX, cardY, n.width, cardH, 12f, 9f, alpha);
            renderer.rect(cardX, cardY, n.width, cardH, 9f, cardColor);
            renderer.rect(innerX, innerY, innerW, pillH, 4f, pillColor);
            if (n.accentColor != 0) {
                renderer.rect(cardX + 1.5f * scale, cardY + 8f * scale,
                        2f * scale, cardH - 16f * scale, 1f, themeColor);
            }

            float iconCenterX = cardX + panelPad + iconColumnW / 2f + 1;
            float iconCenterY = cardY + cardH / 2f + 0.5f;
            if (hasItemIcon(n)) {
                drawModernItemIcon(ctx, n.stack, iconCenterX, iconCenterY, itemSize, scale, alpha);
            } else if (hasTextIcon(n)) {
                float iconSize = 34f * scale;
                renderer.textCenter(iconFont(n), iconCenterX,
                        centeredIconBaseline(n, iconCenterY, iconSize),
                        iconSize, n.iconText, themeColor, -0.1f);
            } else if (n.isToggle) {
                String glyph = n.toggleState ? "✓" : "×";
                renderer.textCenter(FontRegistry.SF_BOLD, iconCenterX,
                        centeredGlyphBaseline(FontRegistry.SF_BOLD, glyph, iconCenterY, fontSize),
                        fontSize, glyph, themeColor);
            } else {
                TtfFonts.LOGO.drawCenteredString(renderer, "A", iconCenterX, iconCenterY - 9f * scale,
                        23f * scale, themeColor);
            }

            float textHeight = renderer.measureText(textFont(n), n.text, fontSize, 0.1f).height;
            renderer.text(textFont(n), innerX + pillPad, innerY + pillH / 2f + textHeight / 2f - 2f * scale,
                    fontSize, n.text, textColor, 0.1f);
        }
    }

    public static void renderSimple(Renderer2D renderer, DrawContext ctx, float panelX, float panelY, float scale,
                                    StackAlignment alignment, boolean blurEnabled, boolean liquidGlass) {
        long now = System.currentTimeMillis();

        active.removeIf(n -> {
            n.update(now);
            return n.isDead();
        });

        List<Notification> list = renderSnapshot;
        list.clear();
        list.addAll(active);
        if (example != null) {
            example.update(now);
            list.add(example);
        }

        if (list.isEmpty()) {
            lastSimpleWidth = 0f;
            lastSimpleHeight = 0f;
            return;
        }

        // Same look as the HUD lists (Keybinds, Events): an icon pill and a text pill, 37 high, radius 11,
        // blurred and tinted with the theme.
        final float rowH = 37f * scale;
        final float rowGap = 8f * scale;
        final float iconW = 37f * scale;
        final float pillGap = 10f * scale;
        final float textPad = 10f * scale;
        final float textSize = 33.5f * scale;

        float targetY = 0f;
        float maxWidth = 0f;
        for (Notification n : list) {
            float textWidth = renderer.measureText(FontRegistry.OUT_MED, n.text, textSize).width;
            n.width = iconW + pillGap + textWidth + textPad * 2f;
            n.targetY = targetY;
            n.yAnim.update();
            n.simpleScaleAnim.update();
            n.simpleScaleAnim.run(1.0, 0.18, Easings.CUBIC_OUT, true);

            if (!n.placed) {
                n.yAnim.set(targetY);
                n.placed = true;
            } else if (Math.abs(n.yAnim.get() - targetY) > 0.5f) {
                n.yAnim.run(targetY, Y_DURATION, Easings.CUBIC_OUT, true);
            }

            maxWidth = Math.max(maxWidth, n.width);
            targetY += rowH + rowGap;
        }

        float panelW = Math.max(1f, maxWidth);
        lastSimpleWidth = panelW;
        lastSimpleHeight = Math.max(rowH, targetY - rowGap);

        for (Notification n : list) {
            float alpha = (float) n.anim.get() * (float) n.simpleScaleAnim.get();
            if (alpha < 0.005f) continue;

            float rowX = alignedX(panelX, panelW, n.width, alignment);
            float rowY = panelY + (float) n.yAnim.get() - (1f - alpha) * 8f * scale;
            float centerY = rowY + rowH * 0.5f;
            float textPillX = rowX + iconW + pillGap;
            float textPillW = n.width - iconW - pillGap;
            float radius = 11f * scale;
            int pill = ColorUtil.multDark(ColorUtil.theme((int) ((liquidGlass ? 75 : 110) * alpha)), 0.15f);
            float[][] pills = {{rowX, iconW}, {textPillX, textPillW}};
            for (float[] part : pills) {
                if (liquidGlass) {
                    renderer.glass(part[0], rowY, part[1], rowH, radius, new java.awt.Color(255, 255, 255, 10), alpha,
                            35f, 2f, 1f, blurEnabled ? 0.2f : 0f, blurEnabled ? 25f : 0f, true);
                } else if (blurEnabled) {
                    renderer.blur(part[0], rowY, part[1], rowH, 10f * scale, radius, alpha);
                }
                renderer.rect(part[0], rowY, part[1], rowH, radius, pill);
            }

            float iconCenterX = rowX + iconW * 0.5f;
            int accent = ColorUtil.replAlpha(notificationAccent(n), (int) (255f * alpha));
            boolean on = n.isToggle && n.toggleState
                    || n.text.contains(" активирован") || n.text.endsWith(" enabled");
            boolean off = n.isToggle && !n.toggleState
                    || n.text.contains(" деактивирован") || n.text.endsWith(" disabled");
            if (hasItemIcon(n)) {
                drawModernItemIcon(ctx, n.stack, iconCenterX, centerY, 24f * scale, scale, alpha);
            } else if (hasTextIcon(n)) {
                float iconSize = 38f * scale;
                int iconColor = on ? ColorUtil.getColor(125, 255, 125, alpha)
                        : off ? ColorUtil.getColor(255, 95, 95, alpha) : accent;
                renderer.textCenter(iconFont(n), iconCenterX,
                        centerY + FontRegistry.centeredBaselineOffset(iconFont(n), n.iconText.codePointAt(0), iconSize),
                        iconSize, n.iconText, iconColor, 0f);
            } else {
                String glyph = n.isToggle ? (n.toggleState ? "✓" : "×") : "A";
                FontObject font = n.isToggle ? FontRegistry.SF_BOLD : FontRegistry.NOTIFY;
                float glyphSize = 34f * scale;
                int glyphColor = on ? ColorUtil.getColor(126, 240, 139, (int) (255f * alpha))
                        : off ? ColorUtil.getColor(255, 91, 103, (int) (255f * alpha)) : accent;
                renderer.textCenter(font, iconCenterX,
                        centerY + FontRegistry.centeredBaselineOffset(font, glyph.codePointAt(0), glyphSize),
                        glyphSize, glyph, glyphColor, 0f);
            }

            renderer.text(FontRegistry.OUT_MED, textPillX + textPad,
                    centerY + FontRegistry.centeredBaselineOffset(FontRegistry.OUT_MED, 'H', textSize),
                    textSize, n.text, ColorUtil.replAlpha(-1, (int) (255f * alpha)));
        }
    }

    public static void renderSimple(Renderer2D renderer, DrawContext ctx, float panelX, float panelY, float scale,
                                    StackAlignment alignment) {
        renderSimple(renderer, ctx, panelX, panelY, scale, alignment,
                blurSetting.get(), false);
    }

    private static void drawModernItemIcon(DrawContext ctx, ItemStack stack, float centerX, float centerY,
                                           float iconSize, float scale, float alpha) {
        if (alpha <= 0.01f) return;

        float guiScale = (float) vesence.utils.other.Mathf.getScaleFactor();
        float drawScale = 0.92f * scale * alpha;
        org.joml.Matrix3x2fStack matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(centerX / guiScale, centerY / guiScale);
        matrices.scale(drawScale, drawScale);
        matrices.translate(-8f, -8f);
        ctx.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    public static void clear() {
        active.clear();
    }

    private static boolean hasItemIcon(Notification n) {
        return n.stack != null && !n.stack.isEmpty();
    }

    private static boolean hasTextIcon(Notification n) {
        return n.iconText != null && !n.iconText.isEmpty();
    }

    private static FontObject iconFont(Notification n) {
        return n.iconFont != null ? n.iconFont : FontRegistry.NOTIFY;
    }

    private static FontObject textFont(Notification n) {
        return n.textFont != null ? n.textFont : FontRegistry.SF_MEDIUM;
    }

    private static int notificationAccent(Notification notification) {
        return notification.accentColor != 0
                ? notification.accentColor
                : Renderer2D.ColorUtil.getClientColor();
    }

    private static Map<String, Boolean> notificationDefaults() {
        Map<String, Boolean> defaults = new LinkedHashMap<>();
        for (NotificationPreset preset : NotificationPreset.values()) {
            defaults.put(preset.toggleName(), true);
        }
        return defaults;
    }

    private static float centeredIconBaseline(Notification n, float centerY, float rendererSize) {
        if (n.iconText == null || n.iconText.isEmpty()) return centerY;

        return centeredGlyphBaseline(iconFont(n), n.iconText, centerY, rendererSize);
    }

    private static float centeredGlyphBaseline(FontObject font, String glyph, float centerY, float rendererSize) {
        if (glyph == null || glyph.isEmpty()) return centerY;
        // the lift that used to be here only hid the doubled offset of centeredBaselineOffset (fixed there)
        return centerY + FontRegistry.centeredBaselineOffset(font, glyph.codePointAt(0), rendererSize);
    }

    private static class Notification {
        final String text;
        final ItemStack stack;
        final String iconText;
        final FontObject iconFont;
        final FontObject textFont;
        final int accentColor;
        final long lifetimeMs;
        final long createdAt;
        final boolean isToggle;
        final boolean toggleState;
        final boolean fromLeft;
        final Animation2 anim = new Animation2();
        final Animation2 yAnim = new Animation2();
        final Animation2 entryYAnim = new Animation2();
        final Animation2 exitYAnim = new Animation2();
        final Animation2 simpleScaleAnim = new Animation2();
        long toggleStart;
        float targetY;
        float width;
        boolean placed;

        Notification(String text, long lifetimeMs) {
            this(text, null, null, false, false, null, null, 0, lifetimeMs);
        }

        Notification(String text, ItemStack stack, long lifetimeMs) {
            this(text, stack, null, false, false, null, null, 0, lifetimeMs);
        }

        Notification(String text, String iconText, long lifetimeMs) {
            this(text, null, iconText, false, false, null, null, 0, lifetimeMs);
        }

        Notification(String text, boolean toggleState, long lifetimeMs) {
            this(text, null, null, true, toggleState, null, null, 0, lifetimeMs);
        }

        private Notification(String text, ItemStack stack, String iconText, boolean isToggle, boolean toggleState,
                             FontObject iconFont, FontObject textFont, int accentColor, long lifetimeMs) {
            this.text = text;
            this.stack = stack;
            this.iconText = iconText;
            this.iconFont = iconFont;
            this.textFont = textFont;
            this.accentColor = accentColor;
            this.isToggle = isToggle;
            this.toggleState = toggleState;
            this.lifetimeMs = lifetimeMs;
            this.createdAt = System.currentTimeMillis();
            this.fromLeft = nextFromLeft;
            nextFromLeft = !nextFromLeft;
            this.toggleStart = -1;
            anim.set(0.0);
            yAnim.set(0.0);
            entryYAnim.set(0.0);
            exitYAnim.set(0.0);
            simpleScaleAnim.set(0.0);
            targetY = 0;
            placed = false;
        }

        void update(long now) {
            long elapsed = now - createdAt;
            anim.update();

            if (elapsed < FADE_DURATION * 1000) {
                anim.run(1.0, FADE_DURATION, Easings.SINE_OUT);
            } else if (elapsed > lifetimeMs) {
                anim.run(0.0, FADE_DURATION, Easings.SINE_OUT);
                exitYAnim.update();
                exitYAnim.run(1.0, MODERN_EXIT_DURATION, Easings.CUBIC_IN, true);
            }
        }

        boolean isExiting(long now) {
            return now - createdAt > lifetimeMs;
        }

        boolean isDead() {
            long elapsed = System.currentTimeMillis() - createdAt;
            return elapsed > lifetimeMs + Math.max(FADE_DURATION, MODERN_EXIT_DURATION) * 1000 && anim.get() < 0.005;
        }
    }
}
