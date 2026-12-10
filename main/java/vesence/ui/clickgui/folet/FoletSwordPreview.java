package vesence.ui.clickgui.folet;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.ItemGuiElementRenderState;
import net.minecraft.client.render.item.KeyedItemRenderState;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import vesence.mixin.DrawContextAccessor;
import vesence.module.impl.visuals.FoletSword;
import vesence.renderengine.render.Renderer2D;
import vesence.ui.clickgui.GuiClient;
import vesence.ui.clickgui.compact.CompactGuiScreen;
import vesence.utils.render.ColorUtil;
import vesence.utils.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public final class FoletSwordPreview {
    private static final long REQUEST_GRACE_NANOS = 220_000_000L;
    private static final int PANEL_WIDTH = 154;
    private static final int PANEL_HEIGHT = 180;
    private static final int SCREEN_MARGIN = 8;
    private static final int GUI_GAP = 9;
    private static final int MODEL_INSET_X = 11;
    private static final int MODEL_INSET_TOP = 12;
    private static final int FOOTER_HEIGHT = 34;

    private static HoverRequest request;
    private static int framePriority;
    private static PreviewLayout activeLayout;
    private static String activeWeaponName;

    private FoletSwordPreview() {
    }

    public static void beginFrame() {
        framePriority = Integer.MIN_VALUE;
    }

    public static void requestFromGui(String weaponName, float x, float y, float width, float height, int priority) {
        if (weaponName == null || weaponName.isBlank() || priority < framePriority) return;

        float userScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale);
        float centerX = CompactGuiScreen.x + CompactGuiScreen.GUI_W / 2f;
        float centerY = CompactGuiScreen.y + CompactGuiScreen.GUI_H / 2f;
        float sourceX = centerX + (x - centerX) * userScale;
        float sourceY = centerY + (y - centerY) * userScale;
        float screenX = CompactGuiScreen.applyWindowWarpX(sourceX, sourceY);
        float screenY = CompactGuiScreen.applyWindowWarpY(sourceY);
        float warpScaleX = CompactGuiScreen.isAppleWindowAnimationActive()
                ? CompactGuiScreen.getWindowWarpWidthScale(sourceY) : 1f;
        float warpScaleY = CompactGuiScreen.isAppleWindowAnimationActive()
                ? CompactGuiScreen.getWindowWarpVerticalScale() : 1f;

        framePriority = priority;
        request = new HoverRequest(
                weaponName,
                screenX,
                screenY,
                screenX + width * userScale * warpScaleX,
                screenY + height * userScale * warpScaleY,
                System.nanoTime()
        );
    }

    public static void requestFromScreen(String weaponName, float x, float y,
                                         float width, float height, int priority) {
        if (weaponName == null || weaponName.isBlank() || priority < framePriority) return;
        framePriority = priority;
        request = new HoverRequest(
                weaponName, x, y, x + width, y + height, System.nanoTime()
        );
    }

    public static void render(DrawContext context, int mouseX, int mouseY) {
        activeLayout = null;
        activeWeaponName = null;
        MinecraftClient client = MinecraftClient.getInstance();
        HoverRequest current = request;
        if (context == null || client == null || client.currentScreen == null
                || !(client.currentScreen instanceof GuiClient)
                || client.world == null || client.player == null
                || current == null || System.nanoTime() - current.requestedAtNanos > REQUEST_GRACE_NANOS
                || mouseX < current.left || mouseX > current.right
                || mouseY < current.top || mouseY > current.bottom) {
            return;
        }

        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        if (screenWidth <= SCREEN_MARGIN * 2 || screenHeight <= SCREEN_MARGIN * 2) return;

        int panelWidth = Math.min(PANEL_WIDTH, screenWidth - SCREEN_MARGIN * 2);
        int panelHeight = Math.min(PANEL_HEIGHT, screenHeight - SCREEN_MARGIN * 2);
        PreviewLayout layout = place(current, screenWidth, screenHeight, panelWidth, panelHeight);
        activeLayout = layout;
        activeWeaponName = current.weaponName;

        drawPanel(context, layout.x, layout.y, layout.width, layout.height);

        ItemStack stack = FoletSword.createPreviewStack(current.weaponName);
        PreviewItemRenderState itemState = new PreviewItemRenderState(
                rotationDegrees(System.nanoTime()), 15f
        );
        client.getItemModelManager().clearAndUpdate(
                itemState, stack, ItemDisplayContext.GUI, client.world, client.player, 0
        );

        itemState.setOversizedInGui(true);

        itemState.markAnimated();

        int viewportX = layout.x + MODEL_INSET_X;
        int viewportY = layout.y + MODEL_INSET_TOP;
        int viewportWidth = layout.width - MODEL_INSET_X * 2;
        int viewportHeight = layout.height - MODEL_INSET_TOP - FOOTER_HEIGHT - 8;
        Box modelBounds = itemState.getModelBoundingBox();

        float projectedWidth = (float) Math.max(0.25, modelBounds.getLengthX());
        float projectedHeight = (float) Math.max(0.25, modelBounds.getLengthY());
        float scaleX = (viewportWidth - 30f) / (16f * projectedWidth);
        float scaleY = (viewportHeight - 30f) / (16f * projectedHeight);
        float itemScale = Math.max(0.25f, Math.min(8f, Math.min(scaleX, scaleY)));
        float modelCenterX = viewportX + viewportWidth / 2f;
        float modelCenterY = viewportY + viewportHeight / 2f;

        double boundsCenterX = (modelBounds.minX + modelBounds.maxX) * 0.5;
        double boundsCenterY = (modelBounds.minY + modelBounds.maxY) * 0.5;
        float unscaledCenterX = 8f + (float) boundsCenterX * 16f;
        float unscaledCenterY = 8f - (float) boundsCenterY * 16f;

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(modelCenterX - unscaledCenterX * itemScale,
                modelCenterY - unscaledCenterY * itemScale);
        matrices.scale(itemScale, itemScale);
        ((DrawContextAccessor) context).getState().addItem(new ItemGuiElementRenderState(
                "vesence:folet_preview/" + current.weaponName,
                new Matrix3x2f(matrices),
                itemState,
                0,
                0,
                null
        ));
        matrices.popMatrix();
    }

    public static void renderDecoration(Renderer2D renderer) {
        PreviewLayout layout = activeLayout;
        String weaponName = activeWeaponName;
        MinecraftClient client = MinecraftClient.getInstance();
        if (renderer == null || layout == null || weaponName == null || client == null
                || client.getWindow() == null) return;

        float framebufferScaleX = client.getWindow().getFramebufferWidth()
                / (float) Math.max(1, client.getWindow().getScaledWidth());
        float framebufferScaleY = client.getWindow().getFramebufferHeight()
                / (float) Math.max(1, client.getWindow().getScaledHeight());
        float centerX = (layout.x + layout.width / 2f) * framebufferScaleX;
        float footerY = (layout.y + layout.height - FOOTER_HEIGHT) * framebufferScaleY;
        float fontSize = 13.5f * Math.min(framebufferScaleX, framebufferScaleY);
        float maxWidth = (layout.width - 24f) * framebufferScaleX;
        String displayName = fitText(renderer, weaponName, fontSize, maxWidth);
        renderer.textCenter(FontRegistry.SF_SEMI, centerX,
                footerY + 21f * framebufferScaleY, fontSize, displayName, 0xFFF3EEF8);
    }

    private static String fitText(Renderer2D renderer, String text, float fontSize, float maxWidth) {
        if (renderer.measureText(FontRegistry.SF_SEMI, text, fontSize).width <= maxWidth) return text;
        String suffix = "…";
        int end = text.length();
        while (end > 1 && renderer.measureText(FontRegistry.SF_SEMI,
                text.substring(0, end).stripTrailing() + suffix, fontSize).width > maxWidth) {
            end--;
        }
        return text.substring(0, Math.max(1, end)).stripTrailing() + suffix;
    }

    public static final class PreviewItemRenderState extends KeyedItemRenderState {
        private final float yawDegrees;
        private final float pitchDegrees;

        public PreviewItemRenderState(float yawDegrees, float pitchDegrees) {
            this.yawDegrees = yawDegrees;
            this.pitchDegrees = pitchDegrees;
        }

        public float yawDegrees() {
            return yawDegrees;
        }

        public float pitchDegrees() {
            return pitchDegrees;
        }

        @Override
        public Box getModelBoundingBox() {
            Box bounds = super.getModelBoundingBox();
            double centerX = (bounds.minX + bounds.maxX) * 0.5;
            double centerY = (bounds.minY + bounds.maxY) * 0.5;
            double xSpan = bounds.getLengthX();
            double ySpan = bounds.getLengthY();
            double zSpan = bounds.getLengthZ();
            double yawSpan = Math.hypot(xSpan, zSpan);
            double pitch = Math.toRadians(Math.abs(pitchDegrees));
            double pitchSpan = ySpan * Math.cos(pitch) + yawSpan * Math.sin(pitch);

            double paddedX = Math.max(1.02, yawSpan + 0.24);
            double paddedY = Math.max(1.02, pitchSpan + 0.24);
            return new Box(centerX - paddedX * 0.5, centerY - paddedY * 0.5, bounds.minZ,
                    centerX + paddedX * 0.5, centerY + paddedY * 0.5, bounds.maxZ);
        }
    }

    private static float rotationDegrees(long nowNanos) {

        return (nowNanos / 1_000_000L % 7_500L) * (360f / 7_500f);
    }

    private static PreviewLayout place(HoverRequest hover, int screenWidth, int screenHeight,
                                       int panelWidth, int panelHeight) {
        float guiScale = (float) Math.max(0.0001, CompactGuiScreen.guiScale)
                * (CompactGuiScreen.isAppleWindowAnimationActive()
                ? CompactGuiScreen.getWindowWarpTopScale() : 1f);
        float guiCenterX = CompactGuiScreen.x + CompactGuiScreen.GUI_W / 2f;
        float guiLeft = guiCenterX + (CompactGuiScreen.x - guiCenterX) * guiScale;
        float guiRight = guiCenterX
                + (CompactGuiScreen.x + CompactGuiScreen.GUI_W - guiCenterX) * guiScale;

        float roomLeft = guiLeft - SCREEN_MARGIN - GUI_GAP;
        float roomRight = screenWidth - SCREEN_MARGIN - guiRight - GUI_GAP;
        float x;
        if (roomRight >= panelWidth || roomRight >= roomLeft) {
            x = guiRight + GUI_GAP;
        } else {
            x = guiLeft - GUI_GAP - panelWidth;
        }

        if (x < SCREEN_MARGIN || x + panelWidth > screenWidth - SCREEN_MARGIN) {
            float leftEdge = SCREEN_MARGIN;
            float rightEdge = screenWidth - SCREEN_MARGIN - panelWidth;
            float hoverCenterX = (hover.left + hover.right) * 0.5f;
            x = Math.abs(hoverCenterX - leftEdge) >= Math.abs(hoverCenterX - rightEdge)
                    ? leftEdge : rightEdge;
        }

        float hoverCenterY = (hover.top + hover.bottom) * 0.5f;
        float y = hoverCenterY - panelHeight / 2f;
        float maximumY = screenHeight - SCREEN_MARGIN - panelHeight;
        y = Math.max(SCREEN_MARGIN, Math.min(maximumY, y));
        if (x >= guiRight && hoverCenterY < screenHeight * 0.5f) {

            y = Math.max(y, Math.min(screenHeight * 0.25f, maximumY));
        }
        return new PreviewLayout(Math.round(x), Math.round(y), panelWidth, panelHeight);
    }

    private static void drawPanel(DrawContext context, int x, int y, int width, int height) {
        int accent = ColorUtil.theme(220);
        int accentSoft = ColorUtil.theme(78);
        int accentFaint = ColorUtil.theme(30);
        int shadow = 0x70000000;
        int outer = 0xF00E0B12;
        int inner = 0xEE15101B;
        int viewport = 0xD9110D18;
        int footer = 0xF218121F;

        context.fill(x + 5, y + 6, x + width + 3, y + height + 4, shadow);
        context.fill(x + 5, y + 3, x + width - 5, y + height - 3, accent);
        context.fill(x + 3, y + 5, x + width - 3, y + height - 5, accent);
        context.fill(x + 6, y + 4, x + width - 6, y + height - 4, outer);
        context.fill(x + 4, y + 6, x + width - 4, y + height - 6, outer);
        context.fill(x + 7, y + 7, x + width - 7, y + height - 7, inner);

        int vx = x + MODEL_INSET_X;
        int vy = y + MODEL_INSET_TOP;
        int vw = width - MODEL_INSET_X * 2;
        int vh = height - MODEL_INSET_TOP - FOOTER_HEIGHT - 8;
        context.fill(vx, vy, vx + vw, vy + vh, accentFaint);
        context.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, viewport);

        int footerY = y + height - FOOTER_HEIGHT;
        context.fill(x + 7, footerY, x + width - 7, y + height - 7, footer);
        context.fill(x + 15, footerY, x + width / 2 - 7, footerY + 1, accentSoft);
        context.fill(x + width / 2 + 7, footerY, x + width - 15, footerY + 1, accentSoft);

        int cx = x + width / 2;
        context.fill(cx - 1, footerY - 3, cx + 2, footerY + 4, accent);
        context.fill(cx - 3, footerY - 1, cx + 4, footerY + 2, accent);
        drawCornerRune(context, x + 8, y + 8, 1, 1, accent, accentSoft);
        drawCornerRune(context, x + width - 9, y + 8, -1, 1, accent, accentSoft);
        drawCornerRune(context, x + 8, y + height - 9, 1, -1, accent, accentSoft);
        drawCornerRune(context, x + width - 9, y + height - 9, -1, -1, accent, accentSoft);

        int midY = vy + vh / 2;
        context.fill(x + 6, midY - 8, x + 8, midY + 9, accentSoft);
        context.fill(x + width - 8, midY - 8, x + width - 6, midY + 9, accentSoft);
        context.fill(x + 8, midY - 2, x + 10, midY + 3, accent);
        context.fill(x + width - 10, midY - 2, x + width - 8, midY + 3, accent);
    }

    private static void drawCornerRune(DrawContext context, int x, int y, int dx, int dy,
                                       int accent, int accentSoft) {
        int x2 = x + dx * 11;
        int y2 = y + dy * 2;
        context.fill(Math.min(x, x2), Math.min(y, y2), Math.max(x, x2) + 1, Math.max(y, y2) + 1,
                accent);
        int x3 = x + dx * 2;
        int y3 = y + dy * 11;
        context.fill(Math.min(x, x3), Math.min(y, y3), Math.max(x, x3) + 1, Math.max(y, y3) + 1,
                accent);
        int sx = x + dx * 5;
        int sy = y + dy * 5;
        context.fill(Math.min(sx, sx + dx * 3), Math.min(sy, sy + dy),
                Math.max(sx, sx + dx * 3) + 1, Math.max(sy, sy + dy) + 1, accentSoft);
    }

    private record HoverRequest(String weaponName, float left, float top, float right, float bottom,
                                long requestedAtNanos) {
    }

    private record PreviewLayout(int x, int y, int width, int height) {
    }
}
