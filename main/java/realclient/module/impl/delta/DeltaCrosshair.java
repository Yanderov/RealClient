package realclient.module.impl.delta;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;
import net.minecraft.util.hit.EntityHitResult;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

/** Independent logic port of Delta's four-segment Crosshair. */
@Environment(EnvType.CLIENT)
@IModule(name = "Crosshair Port", description = "Отображает настраиваемый прицел", category = Category.VISUALS, bind = -1)
public final class DeltaCrosshair extends Module {
    private static DeltaCrosshair instance;

    private final SliderSetting gap = new SliderSetting("Расстояние от центра", 0.0, 0.0, 6.0, 0.5);
    private final SliderSetting length = new SliderSetting("Длина сегментов", 2.5, 2.0, 5.0, 0.5);
    private final MultiBooleanSetting options = new MultiBooleanSetting("Параметры прицела",
            new BooleanSetting("Адаптивность", false),
            new BooleanSetting("Контур", true),
            new BooleanSetting("Центральная метка", false));

    public DeltaCrosshair() {
        instance = this;
        addSettings(gap, length, options);
    }

    public static boolean isActive() {
        return instance != null && instance.enable;
    }

    public static boolean renderIfActive(DrawContext context, float tickProgress) {
        DeltaCrosshair module = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!isActive() || client.player == null || client.options.hudHidden
                || !client.options.getPerspective().isFirstPerson()) return false;
        module.render(context, tickProgress);
        return true;
    }

    private void render(DrawContext context, float tickProgress) {
        MinecraftClient client = MinecraftClient.getInstance();
        float centerX = client.getWindow().getScaledWidth() / 2.0F;
        float centerY = client.getWindow().getScaledHeight() / 2.0F;
        float cooldown = 1.0F - client.player.getAttackCooldownProgress(tickProgress);
        float actualGap = gap.get().floatValue() + (options.get("Адаптивность") ? 8.0F * cooldown : 0.0F);
        float segment = length.get().floatValue();
        int color = client.crosshairTarget instanceof EntityHitResult ? 0xFFFF4040 : 0xFFFFFFFF;
        DeltaCrosshairGeometry.Layout geometry = DeltaCrosshairGeometry.calculate(
                centerX, centerY, actualGap, segment);

        if (options.get("Контур")) {
            rect(context, geometry.rightOutline(), 0xFF000000);
            rect(context, geometry.leftOutline(), 0xFF000000);
            rect(context, geometry.topOutline(), 0xFF000000);
            rect(context, geometry.bottomOutline(), 0xFF000000);
        }
        rect(context, geometry.right(), color);
        rect(context, geometry.left(), color);
        rect(context, geometry.top(), color);
        rect(context, geometry.bottom(), color);

        if (options.get("Центральная метка") && actualGap > 0.0F) {
            float x = centerX - 0.5F;
            float y = centerY - 0.5F;
            if (options.get("Контур")) rect(context, x - 0.5F, y - 0.5F, 2.0F, 2.0F, 0xFF000000);
            rect(context, x, y, 1.0F, 1.0F, color);
        }
    }

    private static void rect(DrawContext context, DeltaCrosshairGeometry.Rect rectangle, int color) {
        rect(context, rectangle.x(), rectangle.y(), rectangle.width(), rectangle.height(), color);
    }

    private static void rect(DrawContext context, float x, float y, float width, float height, int color) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(width, height);
        context.fill(0, 0, 1, 1, color);
        matrices.popMatrix();
    }
}
