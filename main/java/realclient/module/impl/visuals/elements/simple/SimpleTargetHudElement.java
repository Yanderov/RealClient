package realclient.module.impl.visuals.elements.simple;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import realclient.access.ICustomModelRenderState;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.utils.combat.CombatTargetResolver;
import realclient.module.impl.misc.ClickGui;
import realclient.module.impl.visuals.HudElement;
import realclient.module.impl.visuals.elements.TargetHudBarParticles;
import realclient.module.impl.visuals.elements.TargetHudHitParticles;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.BorderRadius;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.*;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Environment(EnvType.CLIENT)
public final class SimpleTargetHudElement extends HudElement {
    private static final float WIDTH = 255;
    private static final float CARD_H = 83;
    private static final float HEAD = 60;
    private static final float HEAD_ONLY_YAW = 175f;
    private static final float DOLL_YAW = 147f;
    private static final float HEAD_ONLY_SCALE_DIVISOR = .62f;
    private static final float DOLL_SCALE_DIVISOR = 1.00f;
    private static final float HEAD_MODEL_CENTER_Y = 1.65f;
    private static final float DOLL_CROP_CENTER_Y = 1.53f;
    private static final float FACE_U0 = 8f / 64f;
    private static final float FACE_V0 = 8f / 64f;
    private static final float FACE_U1 = 16f / 64f;
    private static final float FACE_V1 = 16f / 64f;
    private static final float HAT_U0 = 40f / 64f;
    private static final float HAT_V0 = 8f / 64f;
    private static final float HAT_U1 = 48f / 64f;
    private static final float HAT_V1 = 16f / 64f;
    private final ModeSetting backgroundEffect = new ModeSetting("Background", "Blur",
            "Blur", "Liquid Glass");
    private final ModeSetting headStyle = new ModeSetting("Head", "Normal",
            "Normal", "3D", "Doll");
    private final ModeSetting barParticleStyle = new ModeSetting(
            "Bar Particles", TargetHudBarParticles.SPARKS,
            TargetHudBarParticles.OFF, TargetHudBarParticles.SPARKS, TargetHudBarParticles.RUNES);
    private final ModeSetting headParticleStyle = new ModeSetting(
            "Head Particles", TargetHudHitParticles.HALO,
            TargetHudHitParticles.OFF, TargetHudHitParticles.HALO, TargetHudHitParticles.SHARDS);
    /** HUD style: the client's own card or the Silent-style compact card. */
    private final ModeSetting style = new ModeSetting("Style", "RealClient", "RealClient", "Silent", "Quick 1", "Nursultan", "Compact", "Pills", "Minimal", "RealClient Info");
    /** Rendered when the "RealClient Info" style is picked (formerly a separate element). */
    private final realclient.module.impl.visuals.elements.TargetInfoElement realClientInfo = new realclient.module.impl.visuals.elements.TargetInfoElement();
    private final Animation2 visibility = new Animation2();
    private final Animation2 health = new Animation2();
    private final Animation2 absorption = new Animation2();
    private final Animation2 itemsRowVisibility = new Animation2();
    private final TargetHudHitParticles hitParticles = new TargetHudHitParticles();
    private final TargetHudBarParticles barParticles = new TargetHudBarParticles();
    private final Map<String, Animation2> itemAnimations = new HashMap<>();
    private final List<ItemStack> armorCache = new ArrayList<>();
    private final List<ItemStack> handsCache = new ArrayList<>();
    private LivingEntity lastTarget;
    private String scrollingName = "";
    private float nameScroll;
    private long nameScrollUpdated;
    private long nameScrollStarted;
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();

    public SimpleTargetHudElement() {
        super("Target Hud", 10f, 210f);
        addModeSetting(style);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addModeSetting(headStyle);
        addModeSetting(barParticleStyle);
        addModeSetting(headParticleStyle);
        addSliderSetting(scaleSetting);
        visibility.set(0f);
        itemsRowVisibility.set(0f);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Liquid Glass") || isHudGlassShader();}

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext context) {
        if (style.is("RealClient Info")) {
            realClientInfo.x = this.x;
            realClientInfo.y = this.y;
            realClientInfo.render(renderer, font, screenWidth, screenHeight, context);
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        LivingEntity current = target();
        boolean preview = client.currentScreen instanceof ChatScreen;
        long now = System.currentTimeMillis();
        boolean visible = current != null || preview;
        if (current != null) lastTarget = current;
        LivingEntity shown = current != null ? current : (preview ? client.player : lastTarget);

        visibility.update();
        visibility.run(visible ? 1f : 0f, .18f, Easings.SINE_OUT, true);
        float alpha = (float) visibility.get();
        if (alpha < .005f || shown == null) return;

        LivingEntity itemTarget = current != null && isAlive(current)
                ? current : (preview ? client.player : null);
        List<ItemStack> armor = armor(itemTarget);
        List<ItemStack> hands = hands(itemTarget);
        boolean showArmor = updateItemAnimations("armor", armor, armorCache);
        boolean showHands = updateItemAnimations("hands", hands, handsCache);
        itemsRowVisibility.update();
        itemsRowVisibility.run(showArmor || showHands ? 1f : 0f, .2f, Easings.CUBIC_OUT, true);
        float itemsProgress = Math.max(0f, Math.min(1f, itemsRowVisibility.get()));

        drawTargetCard(renderer, context, shown, armorCache, itemsProgress, y, alpha);
    }

    private void drawTargetCard(Renderer2D renderer, DrawContext context, LivingEntity target,
                                List<ItemStack> armor, float itemsProgress, float cardY, float alpha) {
        if (style.is("Silent")) {
            drawSilentCard(renderer, target, cardY, alpha);
            return;
        }
        if (style.is("Quick 1")) {
            drawQuickCard(renderer, target, cardY, alpha, true);
            return;
        }
        if (style.is("Nursultan")) {
            drawNursultanCard(renderer, target, cardY, alpha);
            return;
        }
        if (style.is("Compact") || style.is("Pills") || style.is("Minimal")) {
            drawNewCard(renderer, target, cardY, alpha);
            return;
        }
        drawSimpleBackground(renderer, backgroundEffect, x, cardY, WIDTH, CARD_H, 15f, blurSetting.get(), alpha, 10f, 65f, 2f, 35f);
        if(backgroundEffect.is("Blur") && blurSetting.get()) renderer.blur(x, cardY, WIDTH, CARD_H, 10, 15, alpha);
        renderer.hudShadow(x, cardY, WIDTH, CARD_H, 15, 9, 0, ColorUtil.multDark(ColorUtil.theme((int) (85 * alpha)), 0.15f));
        renderer.rect(x, cardY, WIDTH, CARD_H, 15, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
        renderer.rect(x, cardY, CARD_H, CARD_H, 15,0,0,15, ColorUtil.multDark(ColorUtil.theme((int) (35 * alpha)), 0.15f));
        int theme = Renderer2D.ColorUtil.getClientColor();
        float hp = target.getHealth();
        float maxHp = Math.max(1f, target.getMaxHealth());
        float absorptionHp = target.getAbsorptionAmount();
        float healthPercent = hp < 0f ? 1f : Math.min(1f, hp / maxHp);
        float absorptionPercent = Math.min(1f, absorptionHp / maxHp);

        health.update();
        health.run(healthPercent, .3f, Easings.CUBIC_OUT, true);
        absorption.update();
        absorption.run(absorptionPercent, .3f, Easings.CUBIC_OUT, true);

        float headX = x + 11.5f;
        float headY = cardY + 11f;

        hitParticles.render(renderer, target, hp, headX, headY, HEAD, alpha,
                headParticleStyle.get());

        if (headStyle.is("3D") && target instanceof PlayerEntity) {
            draw3dPortrait(renderer, context, headX, headY, target, alpha, true);
        } else if (headStyle.is("Doll") && target instanceof PlayerEntity) {
            draw3dPortrait(renderer, context, headX, headY, target, alpha, false);
        } else {
            drawFace(renderer, headX, headY, target, alpha);
        }

        String name = target.getName().getString();
        String hpText = (hp < 0f ? "?" : Math.round(hp))
                + ColorFormat.color(-1)
                + (absorptionHp > 0f
                ? ColorFormat.color(255, 255, 255) + " + " + ColorFormat.color(255, 200, 0) + Math.round(absorptionHp)
                : "");
        float textX = headX + HEAD + 24;
        float nameY = cardY + 31;
        float hpRight = x + WIDTH - 15;
        float hpWidth = AnimatedText.measure(renderer, FontRegistry.SF_MEDIUM, "heal_", hpText, 29);
        float nameWidth = Math.max(26f, hpRight - hpWidth - 15 - textX);
        drawScrollingName(renderer, name, textX, nameY, nameWidth, alpha);
        renderer.textRight(FontRegistry.SF_MEDIUM, hpRight, nameY, 35, hpText, ColorUtil.theme((int) (255 * alpha)));

        float barX = textX;
        float barY = cardY + 64;
        float barW = WIDTH - (barX - x) - 12f;

        barParticles.render(renderer, target, hp, maxHp, barX, barY, barW, 5f,
                alpha, barParticleStyle.get());

        // Keep armor in the strip between the nickname and the health bar.  The
        // slot size is calculated from that strip, so it remains contained at
        // every HUD scale.
        if (itemsProgress > .005f) {
            renderer.pushAlpha(itemsProgress);
            drawItemsRow(renderer, context, armor, "armor", barX - 42, nameY - 3, barY, barW, alpha);
            renderer.popAlpha();
        }

        renderer.rect(barX, barY, barW, 5, 1.75f, ColorUtil.getColor(0,0,0, (int) (26 * alpha)));
        float fill = barW * (float) health.get();
        if (fill > .25f) {
            renderer.gradient(barX, barY, fill, 5, 1.75f,
                    ColorUtil.multDark(ColorUtil.replAlpha(theme, (int) (255 * alpha)), .75f),
                    ColorUtil.replAlpha(theme, (int) (255 * alpha)),
                    ColorUtil.replAlpha(theme, (int) (255 * alpha)),
                    ColorUtil.multDark(ColorUtil.replAlpha(theme, (int) (255 * alpha)), .75f));
            renderer.hudShadow(barX, barY, fill, 5, 1.75f, 5, 0,
                    ColorUtil.replAlpha(theme, (int) (35 * alpha)));
        }

        float absorptionFill = barW * (float) absorption.get();
        if (absorptionFill > .25f) {
            int gold = ColorUtil.getColor(255, 200, 0, (int) (255 * alpha));
            renderer.gradient(barX + barW - absorptionFill, barY, absorptionFill, 5, 1.75f,
                    gold,
                    ColorUtil.multDark(gold, .55f),
                    ColorUtil.multDark(gold, .55f),
                    gold);
            renderer.hudShadow(barX + barW - absorptionFill, barY, absorptionFill, 5, 1.75f, 5, 0,
                    ColorUtil.getColor(255,200,0, (int) (35 * alpha)));
        }
    }

    /** Silent's TargetHUD layout: head tile, name + hp row, thin hp bar (scaled x2 to this HUD's units). */
    private void drawSilentCard(Renderer2D renderer, LivingEntity target, float cardY, float alpha) {
        final float w = 253.5f, h = 70.1f;
        int theme = Renderer2D.ColorUtil.getClientColor();
        float hp = target.getHealth();
        float maxHp = Math.max(1f, target.getMaxHealth());
        float absorptionHp = target.getAbsorptionAmount();
        health.update();
        health.run(hp < 0f ? 1f : Math.min(1f, hp / maxHp), .3f, Easings.CUBIC_OUT, true);
        absorption.update();
        absorption.run(Math.min(1f, absorptionHp / maxHp), .3f, Easings.CUBIC_OUT, true);

        drawSimpleBackground(renderer, backgroundEffect, x, cardY, w, h, 14.7f, blurSetting.get(), alpha, 10f, 65f, 2f, 35f);
        renderer.rect(x, cardY, w, h, 14.7f, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
        int tile = ColorUtil.getColor(255, 255, 255, (int) (13 * alpha));
        renderer.rect(x + 5.4f, cardY + 5.5f, 59f, 59f, 10.7f, tile);
        renderer.rect(x + 69.2f, cardY + 5.4f, 178.7f, 38.1f, 10.7f, tile);
        renderer.rect(x + 69.2f, cardY + 48.4f, 178.7f, 16.3f, 10.7f, tile);

        float face = 40.7f;
        float fx = x + 5.4f + (59f - face) * .5f;
        float fy = cardY + 5.5f + (59f - face) * .5f;
        int texture = target instanceof PlayerEntity player ? skinTexture(player) : 0;
        if (texture != 0) {
            renderer.pushAlpha(alpha);
            renderer.drawRgbaTextureWithUVRoundedNearest(texture, fx, fy, face, face, FACE_U0, FACE_V0, FACE_U1, FACE_V1, 5.3f);
            renderer.drawRgbaTextureWithUVRoundedNearest(texture, fx, fy, face, face, HAT_U0, HAT_V0, HAT_U1, HAT_V1, 5.3f);
            renderer.popAlpha();
        } else {
            renderer.textCenter(FontRegistry.ICON, fx + face * .5f, fy + 33f, 55f, "D", ColorUtil.replAlpha(-1, (int) (255 * alpha)));
        }

        String hpText = hp < 0f ? "?" : String.format(java.util.Locale.ROOT, "%.1f", Math.max(0f, hp));
        float hpW = renderer.measureText(FontRegistry.SF_SEMI, hpText, 31f).width;
        float hpUnitW = renderer.measureText(FontRegistry.SF_SEMI, "hp", 24f).width;
        float textLeft = x + 69.2f + 12f;
        float textRight = x + 69.2f + 178.7f - 12f;
        float baseY = cardY + 5.4f + 26f;
        renderer.text(FontRegistry.SF_SEMI, textLeft, baseY, 31f, fit(renderer, target.getName().getString(), textRight - textLeft - hpW - hpUnitW - 8f),
                ColorUtil.replAlpha(-1, (int) (255 * alpha)));
        renderer.textRight(FontRegistry.SF_SEMI, textRight - hpUnitW - 1.3f, baseY, 31f, hpText, ColorUtil.replAlpha(theme, (int) (255 * alpha)));
        renderer.textRight(FontRegistry.SF_SEMI, textRight, baseY, 24f, "hp", ColorUtil.replAlpha(theme, (int) (153 * alpha)));

        float barX = x + 69.2f + 12.3f, barY = cardY + 48.4f + 6.8f, barW = 154f;
        renderer.rect(barX, barY, barW, 2.65f, 1.3f, ColorUtil.replAlpha(theme, (int) (77 * alpha)));
        float fill = barW * (float) health.get();
        if (fill > .25f) {
            renderer.rect(barX, barY, fill, 2.65f, 1.3f, ColorUtil.replAlpha(theme, (int) (255 * alpha)));
        }
        float ab = barW * (float) absorption.get();
        if (ab > .25f) {
            renderer.rect(barX + barW - ab, barY, ab, 2.65f, 1.3f, ColorUtil.getColor(255, 190, 68, (int) (255 * alpha)));
        }
    }

    private float styleWidth() {
        if (style.is("Silent")) return 253.5f;
        if (style.is("Quick 1")) return QUICK_K * 105f;
        if (style.is("Nursultan")) return 270f;
        if (style.is("Compact")) return 270f;
        if (style.is("Pills")) return 280f;
        if (style.is("Minimal")) return 240f;
        if (style.is("RealClient Info")) return 245f;
        return WIDTH;
    }

    private float styleHeight() {
        if (style.is("Silent")) return 70.1f;
        if (style.is("Quick 1")) return QUICK_K * 35f;
        if (style.is("Nursultan")) return 72f;
        if (style.is("Compact")) return 74f;
        if (style.is("Pills")) return 84f;
        if (style.is("Minimal")) return 46f;
        if (style.is("RealClient Info")) return 158f;
        return CARD_H;
    }

    private static final float QUICK_K = 2.43f;

    /** quick's TargetHud: view 1 = head + name + circular hp gauge, view 2 = head + name + hp bar (x2.43). */
    private void drawQuickCard(Renderer2D renderer, LivingEntity target, float cardY, float alpha, boolean view1) {
        final float k = QUICK_K;
        final float w = k * 105f;
        final float h = view1 ? k * 35f : k * 40f;
        final float radius = k * (view1 ? 8f : 5f);
        int theme = Renderer2D.ColorUtil.getClientColor();
        float hp = target.getHealth();
        float maxHp = Math.max(1f, target.getMaxHealth());
        float absorptionHp = target.getAbsorptionAmount();
        health.update();
        health.run(hp < 0f ? 1f : Math.min(1f, hp / maxHp), .3f, Easings.CUBIC_OUT, true);
        absorption.update();
        absorption.run(Math.min(1f, absorptionHp / maxHp), .3f, Easings.CUBIC_OUT, true);
        float hpPct = (float) health.get();

        hudPanel(renderer, x, cardY, w, h, radius, alpha);

        float headSize = k * (view1 ? 29f : 32f);
        float headX = x + k * (view1 ? 3f : 4f);
        float headY = cardY + k * (view1 ? 3f : 4f);
        int texture = target instanceof PlayerEntity player ? skinTexture(player) : 0;
        if (texture != 0) {
            renderer.pushAlpha(alpha);
            renderer.drawRgbaTextureWithUVRoundedNearest(texture, headX, headY, headSize, headSize, FACE_U0, FACE_V0, FACE_U1, FACE_V1, k * 4f);
            renderer.drawRgbaTextureWithUVRoundedNearest(texture, headX, headY, headSize, headSize, HAT_U0, HAT_V0, HAT_U1, HAT_V1, k * 4f);
            renderer.popAlpha();
        } else {
            renderer.textCenter(FontRegistry.ICON, headX + headSize * .5f, headY + headSize * .8f, headSize * 1.2f, "D",
                    ColorUtil.replAlpha(-1, (int) (255 * alpha)));
        }

        float textX = headX + headSize + k * 3f;
        int white = ColorUtil.replAlpha(-1, (int) (255 * alpha));
        int accent = ColorUtil.replAlpha(theme, (int) (255 * alpha));
        String name = target.getName().getString();
        if (view1) {
            float cx = x + w - k * 17.5f;
            float cy = cardY + h / 2f;
            float ringR = k * 12f;
            renderer.circleOutline(cx, cy, ringR, -90f, 1f, ColorUtil.getColor(30, 30, 30, (int) (190 * alpha)), k * 3f);
            renderer.circleOutline(cx, cy, ringR, -90f, hpPct, accent, k * 3f);
            String hpText = hp < 0f ? "?" : String.valueOf(Math.round(hp));
            renderer.textCenter(FontRegistry.SF_SEMI, cx, cy + FontRegistry.centeredBaselineOffset(FontRegistry.SF_SEMI, '0', 26f), 26f, hpText, white);
            renderer.text(FontRegistry.SF_SEMI, textX, cy + FontRegistry.centeredBaselineOffset(FontRegistry.SF_SEMI, 'H', 31f), 31f,
                    fit(renderer, name, cx - ringR - k * 3f - textX), white);
        } else {
            float barX = textX;
            float barW = w - k * 45f;
            float barY = cardY + h - k * 10f;
            String hpText = hp < 0f ? "?" : String.valueOf(Math.round(hp));
            renderer.text(FontRegistry.SF_SEMI, textX, cardY + k * 4f + 28f, 31f,
                    fit(renderer, name, w - (textX - x) - k * 3f), white);
            renderer.textRight(FontRegistry.SF_SEMI, x + w - k * 6f, barY - 3f, 28f, hpText, accent);
            renderer.rect(barX, barY, barW, k * 4f, k * 2f, ColorUtil.getColor(30, 30, 30, (int) (190 * alpha)));
            if (hpPct > .005f) renderer.rect(barX, barY, barW * hpPct, k * 4f, k * 2f, accent);
            float ab = (float) absorption.get();
            if (ab > .005f) renderer.rect(barX, barY, barW * ab, k * 4f, k * 2f, ColorUtil.getColor(255, 255, 0, (int) (160 * alpha)));
        }
    }

    /** Nursultan TargetInfoHud gist: dark window, head with an HP progress ring, name + hp, segmented hp line. */
    private void drawNursultanCard(Renderer2D renderer, LivingEntity target, float cardY, float alpha) {
        final float w = 270f, h = 72f;
        int theme = Renderer2D.ColorUtil.getClientColor();
        float hp = target.getHealth();
        float maxHp = Math.max(1f, target.getMaxHealth());
        float absorptionHp = target.getAbsorptionAmount();
        health.update();
        health.run(hp < 0f ? 1f : Math.min(1f, hp / maxHp), .3f, Easings.CUBIC_OUT, true);
        absorption.update();
        absorption.run(Math.min(1f, absorptionHp / maxHp), .3f, Easings.CUBIC_OUT, true);
        float hpPct = Math.max(0f, Math.min(1f, (float) health.get()));
        float absPct = Math.max(0f, Math.min(1f, (float) absorption.get()));

        hudPanel(renderer, x, cardY, w, h, 14f, alpha);

        float headSize = 46f;
        float headX = x + 12f;
        float headY = cardY + (h - headSize) * .5f;
        float cx = headX + headSize * .5f;
        float cy = headY + headSize * .5f;
        headOrIcon(renderer, target, headX, headY, headSize, 10f, alpha);
        float ringR = headSize * .5f + 6f;
        renderer.circleOutline(cx, cy, ringR, -90f, 1f,
                ColorUtil.getColor(255, 255, 255, (int) (28 * alpha)), 5f);
        if (hpPct > .004f) {
            renderer.circleOutline(cx, cy, ringR, -90f, hpPct,
                    ColorUtil.replAlpha(theme, (int) (255 * alpha)), 5f);
        }
        if (absPct > .004f) {
            renderer.circleOutline(cx, cy, ringR, -90f - (1f - hpPct) * 360f, absPct,
                    ColorUtil.getColor(255, 196, 64, (int) (230 * alpha)), 5f);
        }

        int white = ColorUtil.replAlpha(-1, (int) (255 * alpha));
        int accent = ColorUtil.replAlpha(theme, (int) (255 * alpha));
        float textX = headX + headSize + 22f;
        float right = x + w - 12f;
        String hpText = hp < 0f ? "?" : String.format(java.util.Locale.ROOT, "%.1f", Math.max(0f, hp));
        float hpW = renderer.measureText(FontRegistry.SF_SEMI, hpText, 31f).width;
        float hpUnitW = renderer.measureText(FontRegistry.SF_SEMI, "hp", 24f).width;
        float nameLine = textBaseline(cardY + 24f, 31f);
        renderer.text(FontRegistry.SF_SEMI, textX, nameLine, 31f,
                fit(renderer, target.getName().getString(), right - textX - hpW - hpUnitW - 10f), white);
        renderer.textRight(FontRegistry.SF_SEMI, right - hpUnitW - 1.3f, nameLine, 31f, hpText, accent);
        renderer.textRight(FontRegistry.SF_SEMI, right, nameLine, 24f, "hp",
                ColorUtil.replAlpha(theme, (int) (153 * alpha)));

        // Segmented hp line (cells), gold absorption segment on top from the right.
        float barX = textX;
        float barY = cardY + 52f;
        float barW = right - barX;
        float barH = 7f;
        int cells = Math.max(1, Math.min(24, (int) Math.ceil(maxHp / 2f)));
        float cellGap = 2.5f;
        float cellW = (barW - cellGap * (cells - 1)) / cells;
        renderer.rect(barX, barY, barW, barH, 2f, ColorUtil.getColor(0, 0, 0, (int) (70 * alpha)));
        int filled = Math.round(hpPct * cells);
        for (int i = 0; i < filled; i++) {
            renderer.rect(barX + i * (cellW + cellGap), barY, cellW, barH, 2f, accent);
        }
        int absCells = Math.round(absPct * cells);
        for (int i = 0; i < absCells; i++) {
            float cellX = barX + barW - cellW - i * (cellW + cellGap);
            renderer.rect(cellX, barY, cellW, barH, 2f,
                    ColorUtil.getColor(255, 196, 64, (int) (230 * alpha)));
        }
    }

    private void hudPanel(Renderer2D renderer, float px, float py, float w, float h, float radius, float alpha) {
        drawSimpleBackground(renderer, backgroundEffect, px, py, w, h, radius, blurSetting.get(), alpha, 10f, 65f, 2f, 35f);
        if (backgroundEffect.is("Blur") && blurSetting.get()) renderer.blur(px, py, w, h, 10f, radius, alpha);
        renderer.rect(px, py, w, h, radius, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));
    }

    private void headOrIcon(Renderer2D renderer, LivingEntity target, float px, float py, float size, float radius, float alpha) {
        int texture = target instanceof PlayerEntity player ? skinTexture(player) : 0;
        if (texture == 0) {
            renderer.textCenter(FontRegistry.ICON, px + size * .5f, py + size * .8f, size * 1.2f, "D",
                    ColorUtil.replAlpha(-1, (int) (255 * alpha)));
            return;
        }
        renderer.pushAlpha(alpha);
        renderer.drawRgbaTextureWithUVRoundedNearest(texture, px, py, size, size, FACE_U0, FACE_V0, FACE_U1, FACE_V1, radius);
        renderer.drawRgbaTextureWithUVRoundedNearest(texture, px, py, size, size, HAT_U0, HAT_V0, HAT_U1, HAT_V1, radius);
        renderer.popAlpha();
    }

    private void bar(Renderer2D renderer, float px, float py, float w, float h, float alpha) {
        int theme = Renderer2D.ColorUtil.getClientColor();
        renderer.rect(px, py, w, h, h * .5f, ColorUtil.getColor(0, 0, 0, (int) (70 * alpha)));
        float fill = w * Math.max(0f, Math.min(1f, (float) health.get()));
        if (fill > .5f) renderer.rect(px, py, fill, h, h * .5f, ColorUtil.replAlpha(theme, (int) (255 * alpha)));
        float gold = w * Math.max(0f, Math.min(1f, (float) absorption.get()));
        if (gold > .5f) renderer.rect(px + w - gold, py, gold, h, h * .5f, ColorUtil.getColor(255, 196, 64, (int) (230 * alpha)));
    }

    private static float textBaseline(float centerY, float size) {
        return centerY + FontRegistry.centeredBaselineOffset(FontRegistry.SF_SEMI, 'H', size);
    }

    /** "Compact": one card. "Pills": head, name and hp as separate HUD pills. "Minimal": name, hp, thin bar. */
    private void drawNewCard(Renderer2D renderer, LivingEntity target, float cardY, float alpha) {
        float hp = target.getHealth();
        float maxHp = Math.max(1f, target.getMaxHealth());
        float extra = target.getAbsorptionAmount();
        health.update();
        health.run(hp < 0f ? 1f : Math.min(1f, hp / maxHp), .3f, Easings.CUBIC_OUT, true);
        absorption.update();
        absorption.run(Math.min(1f, extra / maxHp), .3f, Easings.CUBIC_OUT, true);

        int white = ColorUtil.replAlpha(-1, (int) (255 * alpha));
        int accent = ColorUtil.replAlpha(Renderer2D.ColorUtil.getClientColor(), (int) (255 * alpha));
        String name = target.getName().getString();
        String hpText = hp < 0f ? "?" : String.valueOf(Math.round(hp + extra));
        float w = styleWidth();
        float h = styleHeight();
        float hpW = renderer.measureText(FontRegistry.SF_SEMI, hpText, 31f).width;

        if (style.is("Compact")) {
            hudPanel(renderer, x, cardY, w, h, 14f, alpha);
            headOrIcon(renderer, target, x + 9f, cardY + 9f, 56f, 10f, alpha);
            float left = x + 75f;
            float right = x + w - 12f;
            float line = textBaseline(cardY + 25f, 31f);
            renderer.text(FontRegistry.SF_SEMI, left, line, 31f, fit(renderer, name, right - left - hpW - 10f), white);
            renderer.textRight(FontRegistry.SF_SEMI, right, line, 31f, hpText, accent);
            bar(renderer, left, cardY + 49f, right - left, 8f, alpha);
        } else if (style.is("Pills")) {
            hudPanel(renderer, x, cardY, 56f, 56f, 13f, alpha);
            headOrIcon(renderer, target, x + 6f, cardY + 6f, 44f, 9f, alpha);
            float nameX = x + 64f;
            float hpPill = hpW + 24f;
            float nameW = w - 64f - hpPill - 8f;
            hudPanel(renderer, nameX, cardY + 9f, nameW, 38f, 11f, alpha);
            hudPanel(renderer, x + w - hpPill, cardY + 9f, hpPill, 38f, 11f, alpha);
            renderer.text(FontRegistry.SF_SEMI, nameX + 11f, textBaseline(cardY + 28f, 31f), 31f,
                    fit(renderer, name, nameW - 20f), white);
            renderer.textCenter(FontRegistry.SF_SEMI, x + w - hpPill * .5f, textBaseline(cardY + 28f, 31f), 31f, hpText, accent);
            hudPanel(renderer, x, cardY + 64f, w, 20f, 9f, alpha);
            bar(renderer, x + 8f, cardY + 71f, w - 16f, 6f, alpha);
        } else {
            hudPanel(renderer, x, cardY, w, h, 11f, alpha);
            float line = textBaseline(cardY + 19f, 31f);
            renderer.text(FontRegistry.SF_SEMI, x + 12f, line, 31f, fit(renderer, name, w - hpW - 34f), white);
            renderer.textRight(FontRegistry.SF_SEMI, x + w - 12f, line, 31f, hpText, accent);
            bar(renderer, x + 12f, cardY + h - 10f, w - 24f, 4f, alpha);
        }
    }

    private static String fit(Renderer2D renderer, String text, float maxWidth) {
        if (maxWidth <= 0f) return "";
        if (renderer.measureText(FontRegistry.SF_SEMI, text, 31f).width <= maxWidth) return text;
        String cut = text;
        while (cut.length() > 1 && renderer.measureText(FontRegistry.SF_SEMI, cut + "..", 31f).width > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "..";
    }

    private boolean isAlive(LivingEntity entity) {
        return entity != null && entity.isAlive() && entity.deathTime <= 0 && entity.getHealth() > 0f;
    }

    private void drawItemsRow(Renderer2D renderer, DrawContext context, List<ItemStack> items,
                              String group, float areaX, float nameY, float barY, float areaW, float alpha) {
        if (items.isEmpty() || areaW <= .01f) return;

        float top = nameY + 8.5f;
        float bottom = barY - 3.5f;
        float availableHeight = Math.max(0f, bottom - top);
        float gap = 3f;
        float slotSize = Math.max(7f, Math.min(16f,
                Math.min(availableHeight, (areaW - gap * (items.size() - 1)) / items.size())));
        float rowWidth = slotSize * items.size() + gap * (items.size() - 1);
        float startX = areaX + Math.max(0f, (areaW - rowWidth) * .5f);
        float rowY = top + Math.max(0f, (availableHeight - slotSize) * .5f);

        for (int i = 0; i < items.size(); i++) {
            float slotX = startX + i * (slotSize + gap);
            Animation2 animation = itemAnimations.get(group + i);
            float animationScale = animation == null ? 0f : (float) animation.get();
            float iconSize = slotSize * animationScale;
            drawItem(renderer, context, items.get(i),
                    slotX + (slotSize - iconSize) * .5f,
                    rowY + (slotSize - iconSize) * .5f, iconSize, alpha);
        }
    }

    private void drawScrollingName(Renderer2D renderer, String name, float px, float py, float availableWidth, float alpha) {
        long now = System.currentTimeMillis();
        if (!name.equals(scrollingName)) {
            scrollingName = name;
            nameScroll = 0f;
            nameScrollStarted = now;
            nameScrollUpdated = now;
        }
        if (nameScrollUpdated == 0L) nameScrollUpdated = now;
        float textWidth = renderer.measureText(FontRegistry.SF_MEDIUM, name, 31f, -.12f).width;
        float overflow = Math.max(0f, textWidth - availableWidth);
        float cycle = textWidth + 18f;
        nameScroll = TextEdgeFade.pingPongOffset(overflow, now - nameScrollStarted, 650L);
        nameScrollUpdated = now;

        renderer.pushClipRect(px, py - 28f, availableWidth, 33f);
        int color = ColorUtil.replAlpha(-1, (int) (255 * alpha));
        if (overflow > 0f) {
            float first = px - nameScroll;
            TextEdgeFade.draw(renderer, FontRegistry.SF_MEDIUM, name, first, py, 34.5f, color, -.12f, availableWidth, 24f);
            TextEdgeFade.draw(renderer, FontRegistry.SF_MEDIUM, name, first + cycle, py, 34.5f, color, -.12f, availableWidth, 24f);
        } else {
            renderer.text(FontRegistry.SF_MEDIUM, px, py, 34.5f, name, color, -.12f);
        }
        renderer.popClipRect();
    }

    private void drawPanel(Renderer2D renderer, float px, float py, float width, float height, float alpha) {
        if (usesLiquidGlass()) {
            renderer.glass(px, py, width, height, 15f, ColorUtil.glassTint(), alpha,
                    65f, 2f, 1f, blurSetting.get() ? 0.2f : 0f, blurSetting.get() ? 35f : 0f, true);
        } else if (backgroundEffect.is("Blur") && blurSetting.get()) {
            renderer.blurSquircle(px, py, width, height, ClickGui.blurStrengthHud.get().floatValue(),
                    5f, BorderRadius.all(35f), alpha);
        }
        renderer.drawSquircle(px, py, width, height, 5f, BorderRadius.all(35f), ColorUtil.getColor(10, 10, 10, ClickGui.getHudAlpha() * alpha));
        drawSimpleHudShine(renderer, px, py, width, height, alpha);
    }

    private void drawFace(Renderer2D renderer, float px, float py, LivingEntity target, float alpha) {
        int texture = target instanceof PlayerEntity player ? skinTexture(player) : 0;
        if (texture == 0) {
            renderer.textCenter(FontRegistry.ICON, px + HEAD * .5f, py + 50, 79, "D", ColorUtil.replAlpha(-1, (int) (255 * alpha)));
            return;
        }
        renderer.pushAlpha(alpha);
        renderer.drawRgbaTextureWithUVRoundedNearest(texture, px, py, HEAD, HEAD, FACE_U0, FACE_V0, FACE_U1, FACE_V1, 8f);
        renderer.drawRgbaTextureWithUVRoundedNearest(texture, px, py, HEAD, HEAD, HAT_U0, HAT_V0, HAT_U1, HAT_V1, 8f);
        renderer.popAlpha();
    }

    private void draw3dPortrait(Renderer2D renderer, DrawContext context,
                                float px, float py, LivingEntity target, float alpha,
                                boolean headOnly) {
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(true);
        EntityRenderState state = client.getEntityRenderDispatcher()
                .getAndUpdateRenderState(target, tickDelta);
        state.light = 0x00F000F0;
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        state.shadowPieces.clear();

        if (state instanceof LivingEntityRenderState livingState) {
            livingState.bodyYaw = headOnly ? HEAD_ONLY_YAW : DOLL_YAW;
            livingState.relativeHeadYaw = 0f;
            livingState.pitch = 0f;
            livingState.width /= livingState.baseScale;
            livingState.height /= livingState.baseScale;
            livingState.baseScale = 1f;
        }

        if (headOnly && state instanceof PlayerEntityRenderState playerState) {
            ((ICustomModelRenderState) (Object) playerState).realclient$setTargetHudHeadOnly(true);
            playerState.pose = EntityPose.STANDING;
            playerState.isInSneakingPose = false;
            playerState.isGliding = false;
            playerState.isSwimming = false;
            playerState.leaningPitch = 0f;
            playerState.applyFlyingRotation = false;
            playerState.equippedHeadStack = ItemStack.EMPTY;
            playerState.equippedChestStack = ItemStack.EMPTY;
            playerState.equippedLegsStack = ItemStack.EMPTY;
            playerState.equippedFeetStack = ItemStack.EMPTY;
            playerState.rightHandItemState.clear();
            playerState.leftHandItemState.clear();
            playerState.stuckArrowCount = 0;
            playerState.stingerCount = 0;
            playerState.capeVisible = false;
            playerState.extraEars = false;
            playerState.leftShoulderParrotVariant = null;
            playerState.rightShoulderParrotVariant = null;
        }

        float[] matrix = renderer.getCurrentTransformMatrix();
        float centerX = transformX(matrix, px + HEAD * .5f, py + HEAD * .5f);
        float centerY = transformY(matrix, px + HEAD * .5f, py + HEAD * .5f);
        float scaleX = (float) Math.hypot(matrix[0], matrix[3]);
        float scaleY = (float) Math.hypot(matrix[1], matrix[4]);
        float guiScale = (float) client.getWindow().getScaleFactor();
        float guiWidth = HEAD * scaleX / guiScale;
        float guiHeight = HEAD * scaleY / guiScale;
        int left = Math.round(centerX / guiScale - guiWidth * .5f);
        int top = Math.round(centerY / guiScale - guiHeight * .5f);
        int right = Math.round(centerX / guiScale + guiWidth * .5f);
        int bottom = Math.round(centerY / guiScale + guiHeight * .5f);

        float entityScale = Math.min(guiWidth, guiHeight)
                / (headOnly ? HEAD_ONLY_SCALE_DIVISOR : DOLL_SCALE_DIVISOR) * alpha;
        if (entityScale <= .1f) return;
        Vector3f translation = new Vector3f(0f,
                headOnly ? HEAD_MODEL_CENTER_Y : DOLL_CROP_CENTER_Y, 0f);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);

        renderer.flush();
        context.addEntity(state, entityScale, translation, rotation, null,
                left, top, right, bottom);
    }

    private void drawItem(Renderer2D renderer, DrawContext context, ItemStack stack,
                          float px, float py, float size, float alpha) {
        if (stack == null || stack.isEmpty() || size < .05f || alpha < .005f) return;
        float[] matrix = renderer.getCurrentTransformMatrix();
        float centerX = transformX(matrix, px + size * .5f, py + size * .5f);
        float centerY = transformY(matrix, px + size * .5f, py + size * .5f);
        float scaleX = (float) Math.hypot(matrix[0], matrix[3]);
        float scaleY = (float) Math.hypot(matrix[1], matrix[4]);
        float guiScale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        Matrix3x2fStack matrices = context.getMatrices();
        renderer.flush();
        matrices.pushMatrix();
        matrices.translate(centerX / guiScale, centerY / guiScale);
        matrices.scale(size * scaleX / 16f / guiScale, size * scaleY / 16f / guiScale);
        matrices.translate(-8f, -8f);
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
        if (stack.isItemBarVisible()) {
            float progress = stack.getItemBarStep() / 13f;
            int color = stack.getItemBarColor();
            float barX = px + size * .125f;
            float barY = py + size * .875f;
            float barW = size * .75f;
            renderer.rect(barX, barY, barW, Math.max(.8f, size * .09f), .75f, ColorUtil.replAlpha(-1, (int) (115 * alpha)));
            renderer.rect(barX, barY, barW * progress, Math.max(.8f, size * .09f), .75f, ColorUtil.replAlpha(color, (int) (255 * alpha)));
        }
    }

    private LivingEntity target() {
        return CombatTargetResolver.current();
    }

    private static List<ItemStack> armor(LivingEntity target) {
        if (target == null) return List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        return List.of(target.getEquippedStack(EquipmentSlot.HEAD), target.getEquippedStack(EquipmentSlot.CHEST), target.getEquippedStack(EquipmentSlot.LEGS), target.getEquippedStack(EquipmentSlot.FEET));
    }

    private static List<ItemStack> hands(LivingEntity target) {
        if (target == null) return List.of(ItemStack.EMPTY, ItemStack.EMPTY);
        return List.of(target.getMainHandStack(), target.getOffHandStack());
    }

    private boolean updateItemAnimations(String group, List<ItemStack> source, List<ItemStack> cache) {
        while (cache.size() < source.size()) cache.add(ItemStack.EMPTY);
        boolean visible = false;
        for (int i = 0; i < source.size(); i++) {
            ItemStack current = source.get(i);
            boolean present = current != null && !current.isEmpty();
            if (present) cache.set(i, current.copy());
            Animation2 animation = itemAnimations.computeIfAbsent(group + i, key -> {
                Animation2 created = new Animation2();
                created.set(0f);
                return created;
            });
            animation.update();
            animation.run(present ? 1f : 0f, .2f, Easings.BACK_OUT, true);
            if (animation.get() > .005f) visible = true;
            if (!present && animation.get() < .005f) cache.set(i, ItemStack.EMPTY);
        }
        return visible;
    }

    private static int skinTexture(PlayerEntity player) {
        try {
            ClientPlayNetworkHandler network = MinecraftClient.getInstance().getNetworkHandler();
            if (network == null) return 0;
            PlayerListEntry entry = network.getPlayerListEntry(player.getUuid());
            if (entry == null) return 0;
            SkinTextures skin = entry.getSkinTextures();
            if (skin == null) return 0;
            Identifier id = skin.body().texturePath();
            AbstractTexture texture = MinecraftClient.getInstance().getTextureManager().getTexture(id);
            if (texture == null) return 0;
            GpuTextureView view = texture.getGlTextureView();
            if (view != null && view.texture() instanceof GlTexture glTexture) return glTexture.getGlId();
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static float transformX(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6
                ? matrix[0] * px + matrix[1] * py + matrix[2] : px;
    }

    private static float transformY(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6
                ? matrix[3] * px + matrix[4] * py + matrix[5] : py;
    }

    @Override
    public float getEffectiveWidth(Renderer2D renderer, FontObject font) {
        return styleWidth();
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return styleWidth();
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return styleHeight();
    }
    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button,
                renderer, font, screenWidth, screenHeight);
    }

    @Override
    public void updateEditorOverlay(double mouseX, double mouseY, boolean leftDown,
                                    int screenWidth, int screenHeight) {
        settingsPopup.update(mouseX, mouseY, leftDown, screenWidth, screenHeight, this);
    }

    @Override
    public void renderEditorOverlay(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight,
                                    DrawContext context, double mouseX, double mouseY) {
        settingsPopup.render(renderer, this);
    }

    @Override
    public boolean hasEditorOverlay() {
        return settingsPopup.hasOverlay();
    }

    @Override
    public void closeEditorOverlay() {
        settingsPopup.close();
    }
}
