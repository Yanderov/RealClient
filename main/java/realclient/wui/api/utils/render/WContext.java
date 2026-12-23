package realclient.wui.api.utils.render;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Stand-in for the 1.21.4 DrawContext the wonderful UI was written against: a MatrixStack for the
 * Renderer2D bridge plus item drawing forwarded to the real 1.21.11 DrawContext.
 */
public final class WContext {
    private final MatrixStack matrices = new MatrixStack();
    private DrawContext vanilla;

    public WContext(DrawContext vanilla) {
        this.vanilla = vanilla;
    }

    public void setVanilla(DrawContext vanilla) {
        this.vanilla = vanilla;
    }

    public DrawContext vanilla() {
        return vanilla;
    }

    public MatrixStack getMatrices() {
        return matrices;
    }

    public void drawGuiSprite(net.minecraft.util.Identifier sprite, float x, float y, float size, float alpha) {
        if (vanilla == null || sprite == null || alpha <= 0.01f) return;
        Matrix4f m = matrices.peek().getPositionMatrix();
        vanilla.getMatrices().pushMatrix();
        vanilla.getMatrices().translate(m.m30(), m.m31());
        vanilla.getMatrices().scale(m.m00(), m.m11());
        vanilla.getMatrices().translate(x, y);
        float sc = size / 18f;
        vanilla.getMatrices().scale(sc, sc);
        vanilla.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, sprite, 0, 0, 18, 18, Math.min(1f, alpha));
        vanilla.getMatrices().popMatrix();
    }

    public void drawItem(ItemStack stack, int x, int y) {
        if (vanilla == null || stack == null || stack.isEmpty()) return;
        Matrix4f m = matrices.peek().getPositionMatrix();
        vanilla.getMatrices().pushMatrix();
        vanilla.getMatrices().translate(m.m30(), m.m31());
        vanilla.getMatrices().scale(m.m00(), m.m11());
        vanilla.drawItem(stack, x, y);
        vanilla.getMatrices().popMatrix();
    }
}
