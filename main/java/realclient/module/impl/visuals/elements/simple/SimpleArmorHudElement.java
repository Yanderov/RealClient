package realclient.module.impl.visuals.elements.simple;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.impl.visuals.HudElement;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.render.ColorUtil;
import realclient.utils.render.text.FontObject;
import realclient.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public final class SimpleArmorHudElement extends HudElement {
    private static final EquipmentSlot[] ARMOR_ORDER = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] SLOT_NAMES = {
            "Шлем", "Нагрудник",
            "Поножи", "Ботинки"
    };

    private static final float HEADER_W = 135;
    private static final float HEADER_H = 44f;
    private static final float ROW_H = 37f;
    private static final float ROW_STEP = 50f;
    private static final float ROW_TOP = 54f;
    private static final float TEXT_SIZE = 33.5f;

    private final ModeSetting backgroundEffect = new ModeSetting("Фон", "Размытие",
            "Размытие", "Жидкое стекло");
    private final SimpleHudSettingsPopup settingsPopup = new SimpleHudSettingsPopup();
    private float boundsW = HEADER_W;
    private float boundsH = ROW_TOP + ROW_H + ROW_STEP * 3f;

    public SimpleArmorHudElement() {
        super("Armor HUD", 10f, 520f);
        addSetting(blurSetting);
        addModeSetting(backgroundEffect);
        addSliderSetting(scaleSetting);
    }

    @Override
    public boolean usesLiquidGlass() {
        return backgroundEffect.get().equalsIgnoreCase("Жидкое стекло") || realclient.module.impl.misc.ClickGui.isGlassStyle();}

    @Override
    public void render(Renderer2D renderer, FontObject font, int screenWidth, int screenHeight, DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        boolean show = client.currentScreen instanceof ChatScreen || hasArmor(client);
        if (!show) return;

        float maxNameW = 0f;
        float maxPercentW = renderer.measureText(FontRegistry.SF_MEDIUM, "100%", TEXT_SIZE).width;
        for (String slotName : SLOT_NAMES) {
            maxNameW = Math.max(maxNameW,
                    renderer.measureText(FontRegistry.SF_MEDIUM, slotName, TEXT_SIZE, -0.1f).width);
        }
        float maxRowW = 104f + maxNameW + maxPercentW;
        float panelW = Math.max(HEADER_W, maxRowW);
        boolean alignRight = x + panelW * .5f >= screenWidth * .5f;
        float headerX = alignRight ? x + panelW - HEADER_W : x;

        drawHeader(renderer, headerX);
        float rowY = y + ROW_TOP;
        for (int i = 0; i < ARMOR_ORDER.length; i++) {
            ItemStack stack = client.player.getEquippedStack(ARMOR_ORDER[i]);
            String name = SLOT_NAMES[i];
            int percent = armorPercent(stack);
            String durability = percent + "%";
            float nameW = renderer.measureText(FontRegistry.SF_MEDIUM, name, TEXT_SIZE, -0.1f).width;
            float valueW = renderer.measureText(FontRegistry.SF_MEDIUM, durability, TEXT_SIZE).width;
            float rowW = 104f + nameW + valueW;
            float rowX = alignRight ? x + panelW - rowW : x;
            int durabilityColor = ColorUtil.interpolate(
                    ColorUtil.getColor(255, 82, 82, 255),
                    ColorUtil.getColor(105, 255, 120, 255), percent / 100f);

            drawRowSurfaces(renderer, rowX, rowY, nameW, valueW);
            drawItem(renderer, context, stack, rowX + 9, rowY + 9.5f, 20);
            if (stack.isEmpty()) {
                renderer.text(FontRegistry.NUC, rowX + 11, rowY + 26, 30, "m",
                        ColorUtil.replAlpha(-1, 75));
            }
            renderer.text(FontRegistry.SF_MEDIUM, rowX + 57.5f, rowY + 24.5f, TEXT_SIZE, name,
                    ColorUtil.replAlpha(-1, 255), -0.1f);
            renderer.text(FontRegistry.SF_MEDIUM, rowX + 92f + nameW, rowY + 26, TEXT_SIZE, durability,
                    durabilityColor, -0.1f);
            rowY += ROW_STEP;
        }
        boundsW = panelW;
        boundsH = ROW_TOP + ROW_H + ROW_STEP * 3f;
    }

    private void drawHeader(Renderer2D renderer, float px) {
        drawSimpleBackground(renderer, backgroundEffect, px, y, HEADER_W, HEADER_H, 15f,
                blurSetting.get(), 1f, 10f, 65f, 2f, 35f);
        renderer.hudShadow(px, y, HEADER_W, HEADER_H, 15f, 9f, 0f,
                ColorUtil.multDark(ColorUtil.theme(85), .15f));
        renderer.rect(px, y, HEADER_W, HEADER_H, 15f, ColorUtil.multDark(ColorUtil.theme(135), .15f));
        renderer.text(FontRegistry.NUC, px + 13f, y + 30.5f, 31f, "u", ColorUtil.theme(255));
        renderer.text(FontRegistry.SF_MEDIUM, px + 36f, y + 30f, 34f, "Armor HUD", -1, -0.1f);
    }

    private void drawRowSurfaces(Renderer2D renderer, float px, float py, float nameW, float valueW) {
        if (usesLiquidGlass()) {
            drawGlassRowPart(renderer, px, py, 37f);
            drawGlassRowPart(renderer, px + 47f, py, nameW + 20f);
            drawGlassRowPart(renderer, px + 78f + nameW, py, valueW + 26f);
        } else {
            drawBlurRowPart(renderer, px, py, 37f);
            drawBlurRowPart(renderer, px + 47f, py, nameW + 20f);
            drawBlurRowPart(renderer, px + 78f + nameW, py, valueW + 26f);
        }
    }

    private void drawBlurRowPart(Renderer2D renderer, float px, float py, float width) {
        if (blurSetting.get()) renderer.blur(px, py, width, ROW_H, 10f, 11f, 1f);
        renderer.rect(px, py, width, ROW_H, 11f, ColorUtil.multDark(ColorUtil.theme(85), .15f));
    }

    private void drawGlassRowPart(Renderer2D renderer, float px, float py, float width) {
        renderer.glass(px, py, width, ROW_H, 11f, new Color(255, 255, 255, 10), 1f,
                35f, 2f, 1f, blurSetting.get() ? .2f : 0f, blurSetting.get() ? 25f : 0f, true);
        renderer.rect(px, py, width, ROW_H, 11f, ColorUtil.multDark(ColorUtil.theme(75), .15f));
    }

    private static boolean hasArmor(MinecraftClient client) {
        for (EquipmentSlot slot : ARMOR_ORDER) {
            if (!client.player.getEquippedStack(slot).isEmpty()) return true;
        }
        return false;
    }

    private static int armorPercent(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageable() || stack.getMaxDamage() <= 0) return 0;
        return Math.max(0, Math.min(100, Math.round((stack.getMaxDamage() - stack.getDamage()) * 100f / stack.getMaxDamage())));
    }

    private void drawItem(Renderer2D renderer, DrawContext context, ItemStack stack, float px, float py, float size) {
        if (context == null || stack == null || stack.isEmpty()) return;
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
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    private static float transformX(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6 ? matrix[0] * px + matrix[1] * py + matrix[2] : px;
    }

    private static float transformY(float[] matrix, float px, float py) {
        return matrix != null && matrix.length >= 6 ? matrix[3] * px + matrix[4] * py + matrix[5] : py;
    }

    @Override
    public float getEffectiveWidth(Renderer2D renderer, FontObject font) {
        return boundsW;
    }

    @Override
    public float getWidth(Renderer2D renderer, FontObject font) {
        return boundsW;
    }

    @Override
    public float getHeight(Renderer2D renderer, FontObject font) {
        return boundsH;
    }

    @Override
    public boolean onEditorMousePress(double mouseX, double mouseY, int button,
                                      Renderer2D renderer, FontObject font, int screenWidth, int screenHeight) {
        return settingsPopup.onMousePress(this, mouseX, mouseY, button, renderer, font, screenWidth, screenHeight);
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
