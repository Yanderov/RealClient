package realclient.module.impl.visuals.elements;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import realclient.access.ICustomModelRenderState;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.utils.combat.CombatTargetResolver;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.math.animation.anim.util.Animation2;
import realclient.utils.render.math.animation.anim.util.Easings;
import realclient.utils.render.text.AnimatedText;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class TargetInfoElement extends HudElement {
    private static final float WIDTH = 255f;
    private static final float HEIGHT = 158f;
    private static final float HEAD_YAW = 175f;
    private static final float MODEL_SCALE_DIVISOR = 1.00f;
    private static final float MODEL_CENTER_Y = 1.53f;
    private final ModeSetting backgroundEffect = new ModeSetting("Background", "Blur",
            "Blur", "Liquid Glass");
    private static final float DIVIDER_X = 112f;
    private static final float MODEL_LEFT = 10f;
    private static final float MODEL_TOP = 26f;
    private static final float MODEL_RIGHT = 103f;
    private static final float MODEL_BOTTOM = 123f;
    private static final float ARMOR_SLOT = 25f;
    private static final float ARMOR_GAP = 5f;
    private static final EquipmentSlot[] ARMOR_ORDER = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private static final ThreadLocal<Boolean> TARGET_PREVIEW =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final Animation2 visibility = new Animation2();
    private final Animation2 modelAnimation = new Animation2();
    private final Animation2 equipmentAnimation = new Animation2();
    private final Animation2 healthAnimation = new Animation2();
    private final Animation2 absorptionAnimation = new Animation2();
    private LivingEntity lastTarget;

    public TargetInfoElement() {
        super("RealClient Target Info", 20f, 310f);
        addModeSetting(backgroundEffect);
        visibility.set(0f);
        modelAnimation.set(0f);
        equipmentAnimation.set(0f);
        healthAnimation.set(0f);
        absorptionAnimation.set(0f);
    }

    public static boolean isTargetPreviewRender() {
        return TARGET_PREVIEW.get();
    }

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight,
                       DrawContext context) {
        LivingEntity resolved = CombatTargetResolver.current();
        LivingEntity current = validTarget(resolved) ? resolved : null;
        // HUD editor preview (chat open): show yourself so the card can be placed/sized.
        boolean chatPreview = MinecraftClient.getInstance().currentScreen
                instanceof net.minecraft.client.gui.screen.ChatScreen
                && MinecraftClient.getInstance().player != null;
        if (current == null && chatPreview) {
            current = MinecraftClient.getInstance().player;
        }
        if (current != null) {
            lastTarget = current;
        }

        boolean showing = current != null;
        visibility.update();
        visibility.run(showing ? 1f : 0f, .3f, Easings.EXPO_OUT, true);
        modelAnimation.update();
        modelAnimation.run(showing ? 1f : 0f, .3f, Easings.EXPO_OUT, true);
        equipmentAnimation.update();
        equipmentAnimation.run(showing && lastTarget != null ? 1f : 0f, .3f, Easings.EXPO_OUT, true);

        float alpha = clamp01((float) visibility.get());
        float modelProgress = clamp01((float) modelAnimation.get());
        if (alpha <= .005f || lastTarget == null) {
            if (!showing) lastTarget = null;
            return;
        }

        LivingEntity target = lastTarget;
        float cardScale = .86f + .14f * modelProgress;
        float centerX = x + WIDTH * .5f;
        float centerY = y + HEIGHT * .5f;

        renderer.pushAlpha(alpha);
        renderer.pushScale(cardScale, centerX, centerY);
        drawSimpleBackground(renderer, backgroundEffect, x, y, WIDTH, HEIGHT, 15f, true, alpha, 10f, 65f, 2f, 35f);
        if (backgroundEffect.is("Blur")) renderer.blur(x, y, WIDTH, HEIGHT, 10, 15, alpha);
        renderer.hudShadow(x, y, WIDTH, HEIGHT, 15, 9, 0, ColorUtil.multDark(ColorUtil.theme((int) (85 * alpha)), 0.15f));
        renderer.rect(x, y, WIDTH, HEIGHT, 15, ColorUtil.multDark(ColorUtil.theme((int) (135 * alpha)), 0.15f));

        int theme = Renderer2D.ColorUtil.getClientColor();
        int white = ColorUtil.replAlpha(-1, 245);
        int muted = ColorUtil.replAlpha(-1, 105);
        int separator = ColorUtil.replAlpha(-1, 16);

        renderer.rect(x + DIVIDER_X, y + 13f, 1f, HEIGHT - 26f, .5f, separator);
        drawNameTag(renderer, target, white);
        drawHealth(renderer, target, theme, white);
        drawArmor(renderer, context, target, muted);
        drawHands(renderer, context, target, muted);

        if (modelProgress > .03f) {
            drawFullEntity(renderer, context, target, modelProgress);
        }

        renderer.popScale();
        renderer.popAlpha();

        if (!showing && alpha <= .01f) {
            lastTarget = null;
        }
    }

    private void drawNameTag(Renderer2D renderer, LivingEntity target, int textColor) {
        String name = target.getName().getString();
        float center = x + (MODEL_LEFT + MODEL_RIGHT) * .5f;
        float maxWidth = MODEL_RIGHT - MODEL_LEFT - 6f;
        float fontSize = 25f;
        float measured = renderer.measureText(FontRegistry.SF_SEMI, name, fontSize, -.12f).width;
        float badgeWidth = Math.min(maxWidth, measured + 14f);
        float badgeX = center - badgeWidth * .5f;
        float badgeY = y + 7f;

        renderer.rect(badgeX, badgeY, badgeWidth, 19f, 7f, ColorUtil.getColor(0, 72));
        renderer.pushClipRect(badgeX + 5f, badgeY, badgeWidth - 10f, 19f);
        renderer.textCenter(FontRegistry.SF_SEMI, center, badgeY + 15.5f,
                fontSize, name, textColor, -.12f);
        renderer.popClipRect();
    }

    private void drawHealth(Renderer2D renderer, LivingEntity target, int theme, int textColor) {
        float health = Math.max(0f, target.getHealth());
        float maxHealth = Math.max(1f, target.getMaxHealth());
        float absorption = target.getAbsorptionAmount();
        float healthPercent = Math.min(1f, health / maxHealth);
        float absorptionPercent = Math.min(1f, absorption / maxHealth);

        healthAnimation.update();
        healthAnimation.run(healthPercent, .3f, Easings.EXPO_OUT, true);
        absorptionAnimation.update();
        absorptionAnimation.run(absorptionPercent, .3f, Easings.EXPO_OUT, true);

        float infoX = x + DIVIDER_X + 12f;
        float infoW = WIDTH - DIVIDER_X - 24f;
        float hpY = y + 32f;
        int gold = ColorUtil.getColor(255, 200, 0, 255);

        renderer.text(FontRegistry.MON, infoX, hpY + 1f, 31f, "e",
                ColorUtil.replAlpha(theme, 255));

        String hpText = formatHealth(health) + " HP";
        float hpX = infoX + 21f;
        AnimatedText.draw(renderer, FontRegistry.SF_BOLD,
                "target_info_hp_" + target.getId(), hpText,
                hpX, hpY, 29f, textColor, AnimatedText.ALIGN_LEFT, -.08f);

        if (absorption > .01f) {
            float hpWidth = AnimatedText.measure(renderer, FontRegistry.SF_BOLD,
                    "target_info_hp_" + target.getId(), hpText, 29f);
            renderer.text(FontRegistry.SF_BOLD, hpX + hpWidth + 5f, hpY,
                    27f, "+" + formatHealth(absorption), gold, -.08f);
        }

        float barY = y + 44f;
        renderer.rect(infoX, barY, infoW, 6f, 3f, ColorUtil.replAlpha(-1, 24));
        float hpWidth = infoW * clamp01((float) healthAnimation.get());
        if (hpWidth > .2f) {
            renderer.gradient(infoX, barY, hpWidth, 6f, 3f,
                    ColorUtil.multDark(theme, .5f), theme, theme, ColorUtil.multDark(theme, .5f));
        }
        float absorptionWidth = infoW * clamp01((float) absorptionAnimation.get());
        if (absorptionWidth > .2f) {
            renderer.gradient(infoX + infoW - absorptionWidth, barY, absorptionWidth, 6f, 3f,
                    ColorUtil.multDark(gold, .55f), gold, gold, ColorUtil.multDark(gold, .55f));
        }
    }

    private void drawArmor(Renderer2D renderer, DrawContext context, LivingEntity target, int muted) {
        float progress = clamp01((float) equipmentAnimation.get());
        float startX = x + DIVIDER_X + 10f;
        float rowY = y + 77f;
        float totalWidth = ARMOR_ORDER.length * ARMOR_SLOT + (ARMOR_ORDER.length - 1) * ARMOR_GAP;

        renderer.text(FontRegistry.SF_SEMI, startX, y + 65f, 20f,
                "DURABILITY", muted, -.1f);

        for (int i = 0; i < ARMOR_ORDER.length; i++) {
            ItemStack stack = target.getEquippedStack(ARMOR_ORDER[i]);
            float slotX = startX + i * (ARMOR_SLOT + ARMOR_GAP);
            float delay = i * .08f;
            float slotProgress = clamp01((progress - delay) / Math.max(.01f, 1f - delay));
            float size = ARMOR_SLOT * (.72f + .28f * slotProgress);
            float iconX = slotX + (ARMOR_SLOT - size) * .5f;
            float iconY = rowY + (ARMOR_SLOT - size) * .5f;

            renderer.rect(slotX, rowY, ARMOR_SLOT, ARMOR_SLOT, 6f,
                    ColorUtil.replAlpha(-1, Math.round(12f * progress)));
            if (!stack.isEmpty()) {
                drawItem(renderer, context, stack, iconX, iconY, size);
            }

            String durability = durabilityText(stack);
            int durabilityColor = durabilityColor(stack);
            renderer.textCenter(FontRegistry.SF_SEMI, slotX + ARMOR_SLOT * .5f,
                    rowY + ARMOR_SLOT + 13f, 18f, durability,
                    ColorUtil.replAlpha(durabilityColor, Math.round(255f * progress)), -.1f);
        }

        float lineY = rowY + ARMOR_SLOT + 18f;
        renderer.rect(startX, lineY, totalWidth, 1f, .5f,
                ColorUtil.replAlpha(-1, Math.round(13f * progress)));
    }

    private void drawHands(Renderer2D renderer, DrawContext context, LivingEntity target, int muted) {
        float progress = clamp01((float) equipmentAnimation.get());
        float center = x + (MODEL_LEFT + MODEL_RIGHT) * .5f;
        float slotY = y + 128f;
        float slotSize = 24f;
        float gap = 8f;
        ItemStack mainHand = target.getMainHandStack();
        ItemStack offHand = target.getOffHandStack();
        ItemStack[] hands = {mainHand, offHand};

        renderer.textCenter(FontRegistry.SF_SEMI, center, y + 124f,
                18f, "HANDS", muted, -.1f);

        for (int i = 0; i < hands.length; i++) {
            float slotX = center - slotSize - gap * .5f + i * (slotSize + gap);
            renderer.rect(slotX, slotY, slotSize, slotSize, 6f,
                    ColorUtil.replAlpha(-1, Math.round(12f * progress)));
            ItemStack stack = hands[i];
            if (!stack.isEmpty()) {
                float itemScale = .72f + .28f * progress;
                float size = slotSize * itemScale;
                drawItem(renderer, context, stack,
                        slotX + (slotSize - size) * .5f,
                        slotY + (slotSize - size) * .5f, size);
            }
        }
    }

    private void drawFullEntity(Renderer2D renderer, DrawContext context,
                                LivingEntity target, float progress) {
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(true);
        EntityRenderState state = client.getEntityRenderDispatcher()
                .getAndUpdateRenderState(target, tickDelta);
        state.light = 0x00F000F0;
        state.outlineColor = EntityRenderState.NO_OUTLINE;
        state.shadowPieces.clear();

        if (state instanceof LivingEntityRenderState livingState) {
            livingState.bodyYaw = HEAD_YAW;
            livingState.relativeHeadYaw = 0f;
            livingState.pitch = 0f;
            livingState.width /= livingState.baseScale;
            livingState.height /= livingState.baseScale;
            livingState.baseScale = 1f;
        }
        if (state instanceof PlayerEntityRenderState playerState) {
            ((ICustomModelRenderState) (Object) playerState).realclient$setTargetHudHeadOnly(false);
            playerState.pose = EntityPose.STANDING;
            playerState.isInSneakingPose = false;
            playerState.isGliding = false;
            playerState.isSwimming = false;
            playerState.leaningPitch = 0f;
            playerState.applyFlyingRotation = false;
        }

        float[] matrix = renderer.getCurrentTransformMatrix();
        float guiScale = (float) client.getWindow().getScaleFactor();
        float centerX = transformX(matrix, x + (MODEL_LEFT + MODEL_RIGHT) * .5f,
                y + (MODEL_TOP + MODEL_BOTTOM) * .5f);
        float centerY = transformY(matrix, x + (MODEL_LEFT + MODEL_RIGHT) * .5f,
                y + (MODEL_TOP + MODEL_BOTTOM) * .5f);
        float scaleX = (float) Math.hypot(matrix[0], matrix[3]);
        float scaleY = (float) Math.hypot(matrix[1], matrix[4]);
        float guiWidth = (MODEL_RIGHT - MODEL_LEFT) * scaleX / guiScale;
        float guiHeight = (MODEL_BOTTOM - MODEL_TOP) * scaleY / guiScale;
        int left = Math.round(centerX / guiScale - guiWidth * .5f);
        int top = Math.round(centerY / guiScale - guiHeight * .5f);
        int right = Math.round(centerX / guiScale + guiWidth * .5f);
        int bottom = Math.round(centerY / guiScale + guiHeight * .5f);

        float entityScale = Math.min(guiWidth, guiHeight) / MODEL_SCALE_DIVISOR * progress;
        if (entityScale <= .1f) return;
        Vector3f translation = new Vector3f(0f, MODEL_CENTER_Y, 0f);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);

        renderer.flush();
        context.addEntity(state, entityScale, translation, rotation, null,
                left, top, right, bottom);
    }

    private void drawItem(Renderer2D renderer, DrawContext context, ItemStack stack,
                          float px, float py, float size) {
        if (stack == null || stack.isEmpty() || size <= .01f) return;

        float[] matrix = renderer.getCurrentTransformMatrix();
        float centerX = transformX(matrix, px + size * .5f, py + size * .5f);
        float centerY = transformY(matrix, px + size * .5f, py + size * .5f);
        float scaleX = (float) Math.hypot(matrix[0], matrix[3]);
        float scaleY = (float) Math.hypot(matrix[1], matrix[4]);
        float guiScale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();

        renderer.flush();
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(centerX / guiScale, centerY / guiScale);
        matrices.scale(size * scaleX / 16f / guiScale, size * scaleY / 16f / guiScale);
        matrices.translate(-8f, -8f);
        // Linear filtering: smooth icons instead of nearest-neighbour pixels.
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    private static boolean validTarget(LivingEntity target) {
        return target != null && target.isAlive() && target.deathTime <= 0 && target.getHealth() > 0f;
    }

    private static String formatHealth(float value) {
        float rounded = Math.round(value * 10f) / 10f;
        if (Math.abs(rounded - Math.round(rounded)) < .01f) {
            return Integer.toString(Math.round(rounded));
        }
        return String.format(Locale.US, "%.1f", rounded);
    }

    private static String durabilityText(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "—";
        if (!stack.isDamageable()) return "∞";
        return Integer.toString(Math.max(0, stack.getMaxDamage() - stack.getDamage()));
    }

    private static int durabilityColor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ColorUtil.getColor(255, 80);
        if (!stack.isDamageable() || stack.getMaxDamage() <= 0) {
            return ColorUtil.getColor(205, 205, 205, 255);
        }
        float percent = (stack.getMaxDamage() - stack.getDamage()) / (float) stack.getMaxDamage();
        if (percent <= .25f) return ColorUtil.getColor(255, 82, 82, 255);
        if (percent <= .55f) return ColorUtil.getColor(255, 205, 70, 255);
        return ColorUtil.getColor(120, 255, 105, 255);
    }

    private static float transformX(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6
                ? matrix[0] * px + matrix[1] * py + matrix[2] : px;
    }

    private static float transformY(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6
                ? matrix[3] * px + matrix[4] * py + matrix[5] : py;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return WIDTH;
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return HEIGHT;
    }
}
