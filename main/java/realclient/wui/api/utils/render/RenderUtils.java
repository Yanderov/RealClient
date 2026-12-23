package realclient.wui.api.utils.render;

import com.mojang.blaze3d.textures.GpuTextureView;
import lombok.experimental.UtilityClass;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import realclient.renderengine.render.Renderer2D;
import realclient.wui.api.QClient;
import realclient.wui.api.utils.color.ColorUtils;
import realclient.wui.api.utils.scissor.ScissorUtils;

import java.util.UUID;

/**
 * The wonderful RenderUtils API. The primitives are re-implemented on the client's Renderer2D
 * (1.21.11 has no RenderSystem shader path); the composite HUD shapes are kept as in wonderful.
 */
@UtilityClass
@SuppressWarnings("all")
public class RenderUtils implements QClient {

    private static final UUID DEFAULT_SKIN_UUID = new UUID(0L, 0L);

    public void drawHudItem(WContext context, ItemStack stack, float x, float y, float scale, float z) {
        if (context == null || stack == null || stack.isEmpty()) {
            return;
        }
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, z);
        matrices.scale(scale, scale, 1.0f);
        context.drawItem(stack, 0, 0);
        matrices.pop();
    }

    private static int avg(int a, int b) {
        return Font_interpolate(a, b, 0.5f);
    }

    private static int Font_interpolate(int c1, int c2, float t) {
        return realclient.wui.api.utils.render.fonts.msdf.Font.interpolateColor(c1, c2, t);
    }

    public void drawGradient6Rect(MatrixStack matrices, float x, float y, float width, float height,
                                  float radius,
                                  int leftTopColor, int leftBottomColor,
                                  int centerTopColor, int centerBottomColor,
                                  int rightTopColor, int rightBottomColor) {
        Renderer2D r = WRender.apply(matrices);
        if (r == null || width <= 0 || height <= 0) return;
        float half = width / 2f;
        r.gradient(x, y, half, height, radius, 0, 0, radius,
                WRender.mono(leftTopColor), WRender.mono(centerTopColor), WRender.mono(centerBottomColor), WRender.mono(leftBottomColor));
        r.gradient(x + half, y, width - half, height, 0, radius, radius, 0,
                WRender.mono(centerTopColor), WRender.mono(rightTopColor), WRender.mono(rightBottomColor), WRender.mono(centerBottomColor));
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height,
                           float radius, float softness,
                           int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        int color = avg(avg(topLeftColor, topRightColor), avg(bottomLeftColor, bottomRightColor));
        if (WRender.invisible(color)) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null || width <= 0 || height <= 0) return;
        r.shadow(x, y, width, height, radius, Math.max(0.5f, softness) * WRender.scale(), 0, WRender.mono(color));
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height, float radius,
                           int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        drawShadow(matrices, x, y, width, height, radius, 10.0f, topLeftColor, topRightColor, bottomLeftColor, bottomRightColor);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height,
                           float radius, float softness, int color) {
        drawShadow(matrices, x, y, width, height, radius, softness, color, color, color, color);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height, float radius, int color) {
        drawShadow(matrices, x, y, width, height, radius, 10.0f, color, color, color, color);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height, int color) {
        drawShadow(matrices, x, y, width, height, 0.0f, 10.0f, color, color, color, color);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height,
                           float radius, float softness, int topColor, int bottomColor) {
        drawShadow(matrices, x, y, width, height, radius, softness, topColor, topColor, bottomColor, bottomColor);
    }

    public void drawShadowHorizontal(MatrixStack matrices, float x, float y, float width, float height,
                                     float radius, float softness, int leftColor, int rightColor) {
        drawShadow(matrices, x, y, width, height, radius, softness, leftColor, rightColor, leftColor, rightColor);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height,
                           float radius, float softness, float offsetX, float offsetY, int color) {
        drawShadow(matrices, x + offsetX, y + offsetY, width, height, radius, softness, color, color, color, color);
    }

    public void drawShadow(MatrixStack matrices, float x, float y, float width, float height,
                           float radius, float softness, float offsetX, float offsetY,
                           int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        drawShadow(matrices, x + offsetX, y + offsetY, width, height, radius, softness,
                topLeftColor, topRightColor, bottomLeftColor, bottomRightColor);
    }

    public void drawShadow6(MatrixStack matrices, float x, float y, float width, float height,
                            float radius, float softness,
                            int leftTopColor, int leftBottomColor,
                            int centerTopColor, int centerBottomColor,
                            int rightTopColor, int rightBottomColor) {
        int left = avg(leftTopColor, leftBottomColor);
        int right = avg(rightTopColor, rightBottomColor);
        int center = avg(centerTopColor, centerBottomColor);
        drawShadow(matrices, x, y, width, height, radius, softness, avg(left, center), avg(center, right), avg(left, center), avg(center, right));
    }

    public void drawTexture(MatrixStack matrices, Identifier texture, float x, float y, float width, float height, float u1, float v1, float u2, float v2, int color) {
        if (texture == null || WRender.invisible(color)) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        r.drawImageRegion(texture, x, y, width, height, u1, v1, u2, v2, WRender.mono(color), false);
    }

    public void drawImage(MatrixStack matrices, Identifier texture, float x, float y, float width, float height, int color) {
        drawTexture(matrices, texture, x, y, width, height, 0.0f, 0.0f, 1.0f, 1.0f, color);
    }

    public void drawImage(MatrixStack matrices, String namespace, String path, float x, float y, float width, float height, int color) {
        drawImage(matrices, Identifier.of(namespace, path), x, y, width, height, color);
    }

    public void drawSprite(MatrixStack matrices, Sprite sprite, float x, float y, float size, int color) {
        if (sprite == null) return;
        drawTexture(matrices, sprite.getAtlasId(), x, y, size, size,
                sprite.getMinU(), sprite.getMinV(), sprite.getMaxU(), sprite.getMaxV(), color);
    }

    public void drawPlayerHead(MatrixStack matrices, PlayerEntity player, float x, float y, float size, float radius, float hurtPercent) {
        if (player == null) return;
        drawHeadInternal(matrices, skinOf(player.getUuid(), player.getName().getString()), x, y, size, radius, 1.0f, hurtPercent);
    }

    public void drawPlayerHead(MatrixStack matrices, String username, float x, float y, float size, float radius) {
        drawPlayerHead(matrices, username, x, y, size, radius, 1.0f, 0.0f);
    }

    public void drawPlayerHead(MatrixStack matrices, String username, float x, float y, float size, float radius, float alpha, float hurtPercent) {
        if (username == null || username.isEmpty()) return;
        drawHeadInternal(matrices, skinOf(null, username), x, y, size, radius, alpha, hurtPercent);
    }

    public void drawPlayerHead(MatrixStack matrices, UUID uuid, float x, float y, float size, float radius) {
        drawPlayerHead(matrices, uuid, x, y, size, radius, 1.0f, 0.0f);
    }

    public void drawPlayerHead(MatrixStack matrices, UUID uuid, float x, float y, float size, float radius, float alpha, float hurtPercent) {
        if (uuid == null) return;
        drawHeadInternal(matrices, skinOf(uuid, null), x, y, size, radius, alpha, hurtPercent);
    }

    public void drawPlayerHead(MatrixStack matrices, PlayerListEntry entry, float x, float y, float size, float radius) {
        drawPlayerHead(matrices, entry, x, y, size, radius, 1.0f, 0.0f);
    }

    public void drawPlayerHead(MatrixStack matrices, PlayerListEntry entry, float x, float y, float size, float radius, float alpha, float hurtPercent) {
        if (entry == null) return;
        drawHeadInternal(matrices, entry.getSkinTextures().body().texturePath(), x, y, size, radius, alpha, hurtPercent);
    }

    public void drawPlayerHead(MatrixStack matrices, Identifier skinTexture, float x, float y, float size, float radius) {
        drawHeadInternal(matrices, skinTexture, x, y, size, radius, 1.0f, 0.0f);
    }

    private Identifier skinOf(UUID uuid, String name) {
        if (mc.getNetworkHandler() != null) {
            if (uuid != null) {
                PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(uuid);
                if (entry != null) return entry.getSkinTextures().body().texturePath();
            }
            if (name != null) {
                for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                    if (entry.getProfile().name().equalsIgnoreCase(name)) {
                        return entry.getSkinTextures().body().texturePath();
                    }
                }
            }
        }
        UUID id = uuid != null ? uuid : (name != null ? UUID.nameUUIDFromBytes(name.getBytes()) : DEFAULT_SKIN_UUID);
        return DefaultSkinHelper.getSkinTextures(id).body().texturePath();
    }

    private int glId(Identifier id) {
        try {
            AbstractTexture texture = mc.getTextureManager().getTexture(id);
            if (texture == null) return 0;
            GpuTextureView view = texture.getGlTextureView();
            if (view != null && view.texture() instanceof GlTexture glTexture) return glTexture.getGlId();
        } catch (Exception ignored) {
        }
        return 0;
    }

    private void drawHeadInternal(MatrixStack matrices, Identifier skinTexture, float x, float y, float size, float radius, float alpha, float hurtPercent) {
        Renderer2D r = WRender.apply(matrices);
        if (r == null || skinTexture == null || alpha <= 0.01f) return;
        int tex = glId(skinTexture);
        r.pushAlpha(Math.max(0f, Math.min(1f, alpha)));
        try {
            if (tex > 0) {
                r.drawRgbaTextureWithUVRoundedNearest(tex, x, y, size, size, 8f / 64f, 8f / 64f, 16f / 64f, 16f / 64f, radius);
                r.drawRgbaTextureWithUVRoundedNearest(tex, x, y, size, size, 40f / 64f, 8f / 64f, 48f / 64f, 16f / 64f, radius);
            } else {
                r.rect(x, y, size, size, radius, ColorUtils.rgba(60, 60, 60, 255));
            }
            if (hurtPercent > 0.01f) {
                r.rect(x, y, size, size, radius, ColorUtils.rgba(0, 0, 0, (int) (140 * Math.min(1f, hurtPercent))));
            }
        } finally {
            r.popAlpha();
        }
    }

    public void clearSkinCache() {
    }

    public void removeSkinFromCache(String username) {
    }

    public void drawRoundedRect(MatrixStack matrices, float x, float y, float width, float height, float radius, int color) {
        drawRoundedRect(matrices, x, y, width, height, radius, radius, radius, radius, color);
    }

    public void drawDefaultHudElementRects(MatrixStack matrices, float x, float y, float width, float height, int themeColor) {
        drawDefaultHudElementRects(matrices, x, y, width, height, themeColor, true);
    }

    public void drawDefaultHudElementRects(MatrixStack matrices, float x, float y, float width, float height, int themeColor, boolean drawPattern) {
        drawDefaultHudThemedPanel(matrices, x, y, width, height, 3.0f, 3.5f, themeColor);
        if (drawPattern) {
            drawHudSquarePattern(matrices, x, y, width, height, themeColor);
        }
        drawRoundedRect(matrices, x + width - 14.5f, y + 3.0f, 10.0f, 10.0f, 2.0f, ColorUtils.darken(themeColor, 0.4f));
    }

    public void drawHudSquarePattern(MatrixStack matrices, float x, float y, float width, float height, int themeColor) {
        if (width <= 6.0f || height <= 6.0f) return;

        float clipX = x - 1;
        float clipY = y + 1.0f;
        float clipW = Math.max(1.0f, width - 2.0f);
        float clipH = Math.max(1.0f, height - 2.0f);
        float themeAlphaMul = ((themeColor >>> 24) & 0xFF) / 255.0f;
        if (themeAlphaMul <= 0.001f) {
            return;
        }

        if (clipH <= 20.0f) {
            final float[][] compactSlots = {
                    {0.05f, 0.08f, 8.6f},
                    {0.92f, 0.10f, 8.8f},
                    {0.16f, 0.78f, 6.3f},
                    {0.77f, 0.80f, 6.5f},
                    {0.31f, 0.18f, 6.0f},
                    {0.58f, 0.74f, 5.8f},
                    {0.45f, 0.45f, 5.1f},
                    {0.86f, 0.46f, 5.3f},
                    {0.23f, 0.52f, 4.9f},
                    {0.67f, 0.30f, 5.0f},
                    {0.11f, 0.34f, 5.5f},
                    {0.38f, 0.70f, 5.2f},
                    {0.72f, 0.16f, 5.7f},
                    {0.95f, 0.68f, 5.1f}
            };

            float desiredCount = Math.min(
                    compactSlots.length,
                    3.7f + Math.max(0.0f, (clipW - 84.0f) / 32.0f)
            );
            int outlineColorBase = ColorUtils.setAlphaColor(
                    ColorUtils.darken(themeColor, 0.62f),
                    Math.max(0, Math.min(255, (int) (82.0f * themeAlphaMul)))
            );

            ScissorUtils.push();
            ScissorUtils.setFromComponentCoordinates(clipX, clipY, clipW, clipH);
            try {
                for (int i = 0; i < compactSlots.length; i++) {
                    float reveal = desiredCount - i;
                    if (reveal <= 0.0f) {
                        continue;
                    }

                    float alphaMul = Math.max(0.0f, Math.min(1.0f, reveal));
                    alphaMul = alphaMul * alphaMul * (3.0f - 2.0f * alphaMul);
                    if (alphaMul <= 0.02f) {
                        continue;
                    }

                    float size = compactSlots[i][2];
                    float px = clipX + 0.8f + compactSlots[i][0] * Math.max(1.0f, clipW - size + 1.6f);
                    float py = clipY - 1.2f + compactSlots[i][1] * Math.max(1.0f, clipH - size + 2.4f);

                    int outlineAlpha = Math.max(0, Math.min(255, (int) (86.0f * alphaMul * themeAlphaMul)));
                    if (outlineAlpha <= 0) {
                        continue;
                    }
                    int outlineColor = ColorUtils.setAlphaColor(outlineColorBase, outlineAlpha);
                    drawRoundedRectOutline(matrices, px, py, size, size, 0.0f, 0.5f, outlineColor, outlineColor, outlineColor, outlineColor);
                }
            } finally {
                ScissorUtils.unset();
                ScissorUtils.pop();
            }
            return;
        }

        final float[][] slots = {
                {0.05f, 4.0f, 9.6f},
                {0.87f, 4.0f, 9.2f},
                {0.50f, 8.0f, 7.4f},
                {0.18f, 13.0f, 6.2f},
                {0.72f, 13.0f, 6.0f},
                {0.07f, 21.0f, 5.6f},
                {0.91f, 21.0f, 5.8f},
                {0.24f, 30.0f, 5.4f},
                {0.66f, 30.0f, 5.5f},
                {0.04f, 38.0f, 6.8f},
                {0.90f, 38.0f, 7.0f},
                {0.15f, 47.0f, 5.4f},
                {0.78f, 47.0f, 5.5f},
                {0.08f, 56.0f, 5.1f},
                {0.92f, 56.0f, 5.2f},
                {0.23f, 65.0f, 5.8f},
                {0.69f, 65.0f, 5.9f},
                {0.52f, 71.0f, 7.2f},
                {0.06f, 74.0f, 7.6f},
                {0.88f, 74.0f, 7.4f},
                {0.14f, 85.0f, 5.7f},
                {0.82f, 85.0f, 5.8f},
                {0.09f, 97.0f, 6.5f},
                {0.90f, 98.0f, 6.6f}
        };

        int baseCount = 10;
        float extraHeight = Math.max(0.0f, clipH - 24.0f);
        float desiredCount = Math.min(slots.length, baseCount + (extraHeight / 10.0f));
        float panelAlpha = Math.max(0.0f, Math.min(1.0f, (clipH - 10.0f) / 16.0f));
        panelAlpha = panelAlpha * panelAlpha * (3.0f - 2.0f * panelAlpha);
        int outlineColorBase = ColorUtils.setAlphaColor(ColorUtils.darken(themeColor, 0.72f), Math.max(0, Math.min(255, (int) (40.0f * themeAlphaMul))));

        ScissorUtils.push();
        ScissorUtils.setFromComponentCoordinates(clipX, clipY, clipW, clipH);
        try {
            for (int i = 0; i < slots.length; i++) {
                float reveal = desiredCount - i;
                if (reveal <= 0.0f) {
                    continue;
                }

                float alphaMul = Math.max(0.0f, Math.min(1.0f, reveal));
                alphaMul = alphaMul * alphaMul * (3.0f - 2.0f * alphaMul);
                alphaMul *= panelAlpha;
                if (alphaMul <= 0.015f) {
                    continue;
                }

                float size = slots[i][2];
                float px = clipX + 2.0f + slots[i][0] * Math.max(1.0f, clipW - size - 4.0f);
                float py = clipY + slots[i][1];
                float bottomLimit = clipY + clipH - 1.0f;
                if (py >= bottomLimit) {
                    continue;
                }
                if (py + size > bottomLimit) {
                    float visible = Math.max(0.0f, Math.min(1.0f, (bottomLimit - py) / Math.max(1.0f, size)));
                    visible = visible * visible * (3.0f - 2.0f * visible);
                    alphaMul *= visible;
                    if (alphaMul <= 0.015f) {
                        continue;
                    }
                }

                int outlineAlpha = Math.max(0, Math.min(255, (int) (58.0f * alphaMul * themeAlphaMul)));
                if (outlineAlpha <= 0) {
                    continue;
                }
                int outlineColor = ColorUtils.setAlphaColor(outlineColorBase, outlineAlpha);
                drawRoundedRectOutline(matrices, px, py, size, size, 0.0f, 0.55f, outlineColor, outlineColor, outlineColor, outlineColor);
            }
        } finally {
            ScissorUtils.unset();
            ScissorUtils.pop();
        }
    }

    public void drawDefaultHudInfoBox(MatrixStack matrices, float x, float y, float width, int outerColor, int innerColor) {
        drawRoundedRect(matrices, x - 0.25f, y - 1.25f, width + 0.5f, 9.0f, 1.3f, outerColor);
        drawRoundedRect(matrices, x, y - 1.0f, width, 8.5f, 1.0f, innerColor);
    }

    public void drawDefaultHudPanel(MatrixStack matrices, float x, float y, float width, float height,
                                    float gradientRadius, float borderRadius,
                                    int borderColor, int topColor, int bottomColor) {
        drawRoundedRect(matrices, x - 0.5f, y - 0.5f, width + 1.0f, height + 1.0f, borderRadius, borderColor);
        drawGradientRect(matrices, x, y, width, height, gradientRadius, topColor, bottomColor);
    }

    public void drawDefaultHudThemedPanel(MatrixStack matrices, float x, float y, float width, float height,
                                          float gradientRadius, float borderRadius, int themeColor) {
        drawDefaultHudPanel(
                matrices, x, y, width, height, gradientRadius, borderRadius,
                ColorUtils.rgba(50, 50, 50, 255),
                ColorUtils.darken(themeColor, 0.15f),
                ColorUtils.darken(themeColor, 0.05f)
        );
    }

    public void drawWaveHudHeader(MatrixStack matrices, float x, float y, float width, float height, float radius,
                                  float shadowRadius, float shadowSoftness,
                                  int leftTop, int leftBottom, int centerTop, int centerBottom, int rightTop, int rightBottom) {
        drawShadow6(matrices, x, y, width, height, shadowRadius, shadowSoftness,
                leftTop, leftBottom, centerTop, centerBottom, rightTop, rightBottom);
        drawGradient6Rect(matrices, x, y, width, height, radius,
                leftTop, leftBottom, centerTop, centerBottom, rightTop, rightBottom);
    }

    public void drawWaveHudPanel(MatrixStack matrices, float x, float y, float width, float height, int bgColor,
                                 float headerHeight, float headerRadius, float shadowRadius, float shadowSoftness,
                                 int leftTop, int leftBottom, int centerTop, int centerBottom, int rightTop, int rightBottom) {
        drawRoundedRect(matrices, x, y, width, height, 0, bgColor);
        drawWaveHudHeader(matrices, x, y, width, headerHeight, headerRadius, shadowRadius, shadowSoftness,
                leftTop, leftBottom, centerTop, centerBottom, rightTop, rightBottom);
    }

    public void drawTargetHudWaveFrame(MatrixStack matrices, float x, float y, float width, float height,
                                       float padding, float entityBoxSize, float alpha) {
        drawRoundedRect(matrices, x, y, width, height, 0, ColorUtils.applyAlpha(ColorUtils.rgba(40, 40, 40, 255), alpha));
        drawRoundedRect(matrices, x + padding, y + padding, width - padding * 2, height - padding * 2, 0, ColorUtils.applyAlpha(ColorUtils.rgba(20, 20, 20, 255), alpha));
        drawRoundedRect(matrices, x + padding + 2f, y + padding + 2f, entityBoxSize, entityBoxSize, 0, ColorUtils.applyAlpha(ColorUtils.rgba(40, 40, 40, 255), alpha));
        drawRoundedRect(matrices, x + padding + 3f, y + padding + 3f, entityBoxSize - 2, entityBoxSize - 2, 0, ColorUtils.applyAlpha(ColorUtils.rgba(25, 25, 25, 255), alpha));
    }

    public void drawTargetHudDefaultPlaceholder(MatrixStack matrices, float x, float y, float alpha) {
        drawRoundedRect(matrices, x - 1, y - 1, 22.0f, 22.0f, 1f, ColorUtils.applyAlpha(ColorUtils.rgba(21, 21, 21, 255), alpha));
    }

    public void drawTargetHudHealthBars(MatrixStack matrices, float x, float y, float width, float trailProgress, float progress, int themeColor, int themecolor2, float alpha) {
        drawRoundedRect(matrices, x, y, width, 5.5f, 1.25f, ColorUtils.applyAlpha(ColorUtils.darken(themeColor, 0.5f), alpha * 0.8f));
        drawRoundedRect(matrices, x, y, width * trailProgress, 5.5f, 1.25f, ColorUtils.applyAlpha(ColorUtils.darken(themeColor, 0.8f), alpha * 0.8f));
        drawGradientRect(matrices, x, y, width * progress, 5.5f, 1.25f, ColorUtils.applyAlpha(themeColor, alpha), ColorUtils.applyAlpha(themecolor2, alpha), true);
    }

    public void drawTargetHudGoldenBars(MatrixStack matrices, float x, float y, float width, float height, float trailProgress, float progress, float alpha, float goldenAlpha) {
        int goldenColor = ColorUtils.rgba(255, 215, 0, 255);
        drawRoundedRect(matrices, x, y, width * trailProgress, height, 1.25f, ColorUtils.applyAlpha(ColorUtils.darken(goldenColor, 0.65f), alpha * goldenAlpha * 0.8f));
        drawGradientRect(matrices, x, y, width * progress, height, 1.25f,  ColorUtils.applyAlpha(ColorUtils.darken(goldenColor, 0.55f), alpha * goldenAlpha), ColorUtils.applyAlpha(goldenColor, alpha * goldenAlpha), true);
    }

    public void drawTargetHudHeartBase(MatrixStack matrices, float x, float y, float alpha) {
        drawRoundedRect(matrices, x, y, 6.2f, 4.5f, 0, ColorUtils.applyAlpha(ColorUtils.rgba(0, 0, 0, 255), alpha));
    }

    public void drawTargetHudHeartFill(MatrixStack matrices, float x, float y, float width, int heartColor, int shadowColor) {
        drawShadow(matrices, x + 1, y + 1, width, 2f, 0, 8, shadowColor);
        drawRoundedRect(matrices, x, y, width + 1.2f, 4.5f, 0, heartColor);
    }

    public void drawKeyStrokeRect(MatrixStack matrices, float x, float y, float width, float height, float radius, int color) {
        drawRoundedRect(matrices, x, y, width, height, radius, color);
    }


    public void drawRoundedRect(MatrixStack matrices, float x, float y, float width, float height, float topLeft, float topRight, float bottomRight, float bottomLeft, int color) {
        if (WRender.invisible(color) || width <= 0 || height <= 0) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        r.rect(x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, WRender.mono(color));
    }

    public void drawRoundCircle(MatrixStack matrices, float x, float y, float radius, int color) {
        drawRoundedRect(matrices, x - (radius / 2), y - (radius / 2), radius, radius, (radius / 2) - 0.5f, color);
    }

    public void drawRingArc(MatrixStack matrices, float x, float y, float size, float thickness, float startDeg, float endDeg, int color) {
        if (size <= 0f || thickness <= 0f || WRender.invisible(color)) return;
        float sweep = endDeg - startDeg;
        while (sweep < 0f) sweep += 360f;
        if (sweep <= 0.01f) sweep = 360f;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        float radius = size / 2f;
        r.circleOutline(x + radius, y + radius, radius - thickness / 2f, startDeg + 90f, Math.min(1f, sweep / 360f), WRender.mono(color), thickness);
    }

    public void drawGradientRect(MatrixStack matrices, float x, float y, float width, float height, float topLeft, float topRight, float bottomRight, float bottomLeft, int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        if (width <= 0 || height <= 0) return;
        if (WRender.invisible(topLeftColor) && WRender.invisible(topRightColor)
                && WRender.invisible(bottomLeftColor) && WRender.invisible(bottomRightColor)) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        r.gradient(x, y, width, height, topLeft, topRight, bottomRight, bottomLeft,
                WRender.mono(topLeftColor), WRender.mono(topRightColor), WRender.mono(bottomRightColor), WRender.mono(bottomLeftColor));
    }

    public void drawGradientRect(MatrixStack matrices, float x, float y, float width, float height, float radius, int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        drawGradientRect(matrices, x, y, width, height, radius, radius, radius, radius, topLeftColor, topRightColor, bottomLeftColor, bottomRightColor);
    }

    public void drawGradientRect(MatrixStack matrices, float x, float y, float width, float height, float radius, int topColor, int bottomColor) {
        drawGradientRect(matrices, x, y, width, height, radius, radius, radius, radius, topColor, topColor, bottomColor, bottomColor);
    }

    public void drawGradientRect(MatrixStack matrices, float x, float y, float width, float height, int topColor, int bottomColor) {
        drawGradientRect(matrices, x, y, width, height, 0, 0, 0, 0, topColor, topColor, bottomColor, bottomColor);
    }

    public void drawGradientRect(MatrixStack matrices, float x, float y, float width, float height, float radius, int leftColor, int rightColor, boolean horizontal) {
        if (horizontal) {
            drawGradientRect(matrices, x, y, width, height, radius, radius, radius, radius, leftColor, rightColor, leftColor, rightColor);
        } else {
            drawGradientRect(matrices, x, y, width, height, radius, radius, radius, radius, leftColor, leftColor, rightColor, rightColor);
        }
    }

    public void drawRoundedRectOutline(MatrixStack matrices, float x, float y, float width, float height,
                                       float topLeft, float topRight, float bottomRight, float bottomLeft,
                                       float outline, int outlineColor) {
        drawRoundedRectOutline(matrices, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, outline,
                outlineColor, outlineColor, outlineColor, outlineColor);
    }

    public void drawRoundedRectOutline(MatrixStack matrices, float x, float y, float width, float height,
                                       float radius, float outline, int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        drawRoundedRectOutline(matrices, x, y, width, height, radius, radius, radius, radius, outline,
                topLeftColor, topRightColor, bottomLeftColor, bottomRightColor);
    }

    public void drawRoundedRectOutline(MatrixStack matrices, float x, float y, float width, float height,
                                       float topLeft, float topRight, float bottomRight, float bottomLeft,
                                       float outline, int topLeftColor, int topRightColor, int bottomLeftColor, int bottomRightColor) {
        if (outline <= 0 || width <= 0 || height <= 0) return;
        int color = avg(avg(topLeftColor, topRightColor), avg(bottomLeftColor, bottomRightColor));
        if (WRender.invisible(color)) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        float half = outline / 2f;
        r.rectOutline(x + half, y + half, width - outline, height - outline, topLeft, topRight, bottomRight, bottomLeft, WRender.mono(color), outline);
    }

    public void drawBlur(MatrixStack matrices, float x, float y, float width, float height,
                         float topLeft, float topRight, float bottomRight, float bottomLeft, int color) {
        drawBlur(matrices, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, 10f, color);
    }

    public void drawBlur(MatrixStack matrices, float x, float y, float width, float height, float radius, int color) {
        drawBlur(matrices, x, y, width, height, radius, radius, radius, radius, color);
    }

    public void drawBlur(MatrixStack matrices, float x, float y, float width, float height, float topLeft, float topRight, float bottomRight, float bottomLeft, float blurStrength, int color) {
        if (width <= 0 || height <= 0) return;
        Renderer2D r = WRender.apply(matrices);
        if (r == null) return;
        float alpha = ((color >>> 24) & 0xFF) / 255f;
        r.blur(x, y, width, height, Math.max(4f, blurStrength), topLeft, topRight, bottomRight, bottomLeft, alpha);
    }

    public void drawBlur(MatrixStack matrices, float x, float y, float width, float height, float radius, float blurStrength, int color) {
        drawBlur(matrices, x, y, width, height, radius, radius, radius, radius, blurStrength, color);
    }
}
