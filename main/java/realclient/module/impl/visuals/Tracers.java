package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.event.render.EventScreenPre;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.render.Renderer2D;
import realclient.utils.friends.FriendStorage;
import realclient.utils.render.ColorUtil;

@IModule(name = "Tracers", description = "Lines To Players And Targets", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Tracers extends Module {

    private static final double MAX_SAFE_COORD = 3.0E7;
    private static final int FRIEND_TRACER_COLOR = 0xFF00FF38;
    private static final MinecraftClient MC = MinecraftClient.getInstance();

    private final SliderSetting height = new SliderSetting("Height", 0.0, 0.0, 2.0, 0.05, false);
    private final SliderSetting thickness = new SliderSetting("Line Thickness", 1.0, 0.3, 5.0, 0.1, false);
    private final BooleanSetting ignoreNaked = new BooleanSetting("Ignore Naked", false);

    private final ModeSetting colorMode = new ModeSetting("Color", "Theme", "Theme", "Custom");
    private final HueSetting customColor = (HueSetting) new HueSetting("Custom Color", 40.0F)
            .hidden(() -> !colorMode.is("Custom"));

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final Matrix4f clipMatrix = new Matrix4f();
    private final Vector4f clipPoint = new Vector4f();
    private float[] projectedTargets = new float[32];
    private boolean[] projectedFriends = new boolean[16];
    private int projectedTargetCount;
    private int projectedWidth;
    private int projectedHeight;

    public Tracers() {
        this.addSettings(new Setting[]{height, thickness, ignoreNaked, colorMode, customColor});
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        projectedTargetCount = 0;
        if (!this.enable || MC.player == null || MC.world == null || MC.gameRenderer == null
                || MC.options.getPerspective() == Perspective.THIRD_PERSON_FRONT) return;

        projectedWidth = MC.getWindow().getFramebufferWidth();
        projectedHeight = MC.getWindow().getFramebufferHeight();
        if (projectedWidth <= 0 || projectedHeight <= 0) return;

        float partialTicks = event.getTickDelta();
        double cameraX = event.getCameraPos().x;
        double cameraY = event.getCameraPos().y;
        double cameraZ = event.getCameraPos().z;
        clipMatrix.set(event.renderProjectionMatrixView())
                .mul(event.getMatrixStack().peek().getPositionMatrix());
        for (PlayerEntity player : realclient.renderengine.FrameEntityIndex.players(MC.world)) {
            if (player == null || player == MC.player || player.isRemoved()) continue;
            if (this.ignoreNaked.get() && this.isNaked(player)) continue;

            double targetX = MathHelper.lerp(partialTicks, player.lastRenderX, player.getX());
            double targetY = MathHelper.lerp(partialTicks, player.lastRenderY, player.getY()) + height.current;
            double targetZ = MathHelper.lerp(partialTicks, player.lastRenderZ, player.getZ());
            if (!isSafe(targetX, targetY, targetZ)) continue;
            if (project(targetX - cameraX, targetY - cameraY, targetZ - cameraZ)) {
                appendProjectedTarget(clipPoint.x, clipPoint.y,
                        FriendStorage.isFriend(player.getName().getString()));
            }
        }
    }

    @EventInit
    public void onRender2D(EventScreenPre event) {
        if (!this.enable || projectedTargetCount == 0 || projectedWidth <= 0 || projectedHeight <= 0) return;
        float scaleX = event.viewportWidth() / (float) projectedWidth;
        float scaleY = event.viewportHeight() / (float) projectedHeight;
        float startX = event.viewportWidth() * 0.5F;
        float startY = event.viewportHeight() * 0.5F;
        float lineWidth = Math.max(0.3F, thickness.get().floatValue());
        float half = lineWidth * 0.5F;
        int defaultColor = resolveColor() | 0xFF000000;
        int[] themePalette = colorMode.is("Custom")
                ? new int[] { defaultColor }
                : Renderer2D.ColorUtil.getClientPalette(255);

        for (int i = 0; i < projectedTargetCount; i++) {
            int color = projectedFriends[i] ? FRIEND_TRACER_COLOR : defaultColor;
            float endX = projectedTargets[i * 2] * scaleX;
            float endY = projectedTargets[i * 2 + 1] * scaleY;
            float dx = endX - startX;
            float dy = endY - startY;
            float length = (float) Math.hypot(dx, dy);
            if (length < 0.01F) continue;
            float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
            event.renderer().pushRotationAround(angle, startX, startY);
            if (projectedFriends[i] || themePalette.length == 1) {
                event.renderer().rect(startX, startY - half, length, lineWidth, half, color);
            } else {
                float segmentWidth = length / (themePalette.length - 1);
                for (int segment = 0; segment < themePalette.length - 1; segment++) {
                    int left = ColorUtil.replAlpha(themePalette[segment], 255);
                    int right = ColorUtil.replAlpha(themePalette[segment + 1], 255);
                    event.renderer().gradient(
                            startX + segment * segmentWidth, startY - half,
                            segmentWidth + 0.5f, lineWidth,
                            left, right, right, left);
                }
            }
            event.renderer().popRotation();
        }
    }

    private boolean project(double x, double y, double z) {
        clipPoint.set((float) x, (float) y, (float) z, 1.0F);
        clipMatrix.transform(clipPoint);
        float w = clipPoint.w;
        if (!Float.isFinite(w) || Math.abs(w) <= 1.0E-6F) return false;

        boolean behindCamera = w < 0.0F;
        float divisor = Math.max(Math.abs(w), 1.0E-6F);
        float ndcX = clipPoint.x / divisor;
        float ndcY = clipPoint.y / divisor;
        if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY)) return false;

        float centerX = projectedWidth * 0.5F;
        float centerY = projectedHeight * 0.5F;
        float screenX = (ndcX * 0.5F + 0.5F) * projectedWidth;
        float screenY = (0.5F - ndcY * 0.5F) * projectedHeight;
        float dx = screenX - centerX;
        float dy = screenY - centerY;

        if (behindCamera) {

            if (Math.abs(dx) < 1.0E-4F && Math.abs(dy) < 1.0E-4F) dy = centerY;
            float edgeScale = Float.POSITIVE_INFINITY;
            if (Math.abs(dx) > 1.0E-6F) edgeScale = Math.min(edgeScale, centerX / Math.abs(dx));
            if (Math.abs(dy) > 1.0E-6F) edgeScale = Math.min(edgeScale, centerY / Math.abs(dy));
            if (!Float.isFinite(edgeScale)) return false;
            clipPoint.x = MathHelper.clamp(centerX + dx * edgeScale, 0.0F, (float) projectedWidth);
            clipPoint.y = MathHelper.clamp(centerY + dy * edgeScale, 0.0F, (float) projectedHeight);
            return true;
        }

        float t = 1.0F;
        if (screenX < 0.0F) t = Math.min(t, -centerX / dx);
        else if (screenX > projectedWidth) t = Math.min(t, (projectedWidth - centerX) / dx);
        if (screenY < 0.0F) t = Math.min(t, -centerY / dy);
        else if (screenY > projectedHeight) t = Math.min(t, (projectedHeight - centerY) / dy);
        clipPoint.x = centerX + dx * t;
        clipPoint.y = centerY + dy * t;
        return Float.isFinite(clipPoint.x) && Float.isFinite(clipPoint.y);
    }

    private void appendProjectedTarget(float x, float y, boolean friend) {
        int index = projectedTargetCount * 2;
        if (index + 1 >= projectedTargets.length) {
            float[] grown = new float[projectedTargets.length * 2];
            System.arraycopy(projectedTargets, 0, grown, 0, projectedTargets.length);
            projectedTargets = grown;
            boolean[] grownFriends = new boolean[projectedFriends.length * 2];
            System.arraycopy(projectedFriends, 0, grownFriends, 0, projectedFriends.length);
            projectedFriends = grownFriends;
        }
        projectedTargets[index] = x;
        projectedTargets[index + 1] = y;
        projectedFriends[projectedTargetCount] = friend;
        projectedTargetCount++;
    }

    private boolean isSafe(double x, double y, double z) {
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Math.abs(x) <= MAX_SAFE_COORD && Math.abs(y) <= MAX_SAFE_COORD && Math.abs(z) <= MAX_SAFE_COORD;
    }

    private boolean isNaked(PlayerEntity player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    private int resolveColor() {
        if (colorMode.is("Custom")) {
            return customColor.getRGB();
        }
        return Renderer2D.ColorUtil.getClientColor();
    }
}
