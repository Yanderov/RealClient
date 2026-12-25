package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.impl.visuals.attributes.AttributesChinaHat;
import realclient.module.impl.visuals.attributes.AttributesEars;
import realclient.module.impl.visuals.attributes.AttributesNeck;
import realclient.module.impl.visuals.attributes.AttributesNimbus;
import realclient.module.impl.visuals.attributes.AttributesTail;
import realclient.module.impl.visuals.attributes.AttributesWings;
import realclient.utils.render.ColorUtil;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
@IModule(name = "Attributes", description = "Tail, ears and other accessories", category = Category.VISUALS)
public class Attributes extends Module {

    public final BooleanSetting tail = new BooleanSetting("\u0425\u0432\u043e\u0441\u0442", true);
    public final BooleanSetting ears = new BooleanSetting("\u0423\u0448\u043a\u0438", true);
    public final BooleanSetting neck = new BooleanSetting("\u0428\u0435\u044f", false);

    public final BooleanSetting nimbus = new BooleanSetting("\u041d\u0438\u043c\u0431", false);

    public final BooleanSetting wings = new BooleanSetting("\u041a\u0440\u044b\u043b\u044c\u044f", false);

    public final BooleanSetting chinaHat = new BooleanSetting("\u041a\u0438\u0442\u0430\u0439\u0441\u043a\u0430\u044f \u0448\u043b\u044f\u043f\u0430", false);
    public final BooleanSetting naruto = new BooleanSetting("\u041d\u0430\u0440\u0443\u0442\u043e \u0431\u0435\u0433", false);

    public final MultiBooleanSetting backAttributes = new MultiBooleanSetting(
            "\u0410\u0442\u0440\u0438\u0431\u0443\u0442\u044b \u043d\u0430 \u0441\u043f\u0438\u043d\u0443",
            new BooleanSetting("\u0422\u0440\u0435\u0437\u0443\u0431\u0435\u0446", false),
            new BooleanSetting("\u041a\u0430\u0442\u0430\u043d\u0430", true),
            new BooleanSetting("\u0421\u0432\u0438\u043d\u044c\u044f", false),
            new BooleanSetting("\u0410\u043a\u0441\u043e\u043b\u043e\u0442\u043b\u044c", false)
    );
    public final SliderSetting backAttributeScale = new SliderSetting("\u041c\u0430\u0441\u0448\u0442\u0430\u0431 \u0430\u0442\u0440\u0438\u0431\u0443\u0442\u043e\u0432 \u043d\u0430 \u0441\u043f\u0438\u043d\u0435", 1.0, 0.5, 1.5, 0.05)
            .hidden(() -> !hasBackWeaponEnabled());
    public final SliderSetting pigRunSpeed = new SliderSetting("\u0421\u043a\u043e\u0440\u043e\u0441\u0442\u044c \u0431\u0435\u0433\u0430 \u0441\u0432\u0438\u043d\u044c\u0438", 1.0, 0.0, 3.0, 0.05)
            .hidden(() -> !isBackAttributeEnabled("\u0421\u0432\u0438\u043d\u044c\u044f"));
    public final ModeSetting axolotlVariant = new ModeSetting("\u041e\u043a\u0440\u0430\u0441 \u0430\u043a\u0441\u043e\u043b\u043e\u0442\u043b\u044f", "\u0420\u043e\u0437\u043e\u0432\u044b\u0439",
            "\u0420\u043e\u0437\u043e\u0432\u044b\u0439", "\u0414\u0438\u043a\u0438\u0439", "\u0417\u043e\u043b\u043e\u0442\u043e\u0439", "\u0413\u043e\u043b\u0443\u0431\u043e\u0439", "\u0411\u0438\u0440\u044e\u0437\u043e\u0432\u044b\u0439")
            .hidden(() -> !isBackAttributeEnabled("\u0410\u043a\u0441\u043e\u043b\u043e\u0442\u043b\u044c"));
    public final SliderSetting axolotlSwimSpeed = new SliderSetting("\u0421\u043a\u043e\u0440\u043e\u0441\u0442\u044c \u043f\u043b\u0430\u0432\u0430\u043d\u0438\u044f \u0430\u043a\u0441\u043e\u043b\u043e\u0442\u043b\u044f", 1.0, 0.0, 3.0, 0.05)
            .hidden(() -> !isBackAttributeEnabled("\u0410\u043a\u0441\u043e\u043b\u043e\u0442\u043b\u044c"));

    private final AttributesTail tailRenderer = new AttributesTail(this);
    private final AttributesEars earsRenderer = new AttributesEars(this);
    private final AttributesNeck neckRenderer = new AttributesNeck(this);
    private final AttributesNimbus nimbusRenderer = new AttributesNimbus(this);
    private final AttributesWings wingsRenderer = new AttributesWings(this);
    private final AttributesChinaHat chinaHatRenderer = new AttributesChinaHat(this);

    private BufferAllocator sharedAllocator;
    private final List<PlayerEntity> renderCandidates = new ArrayList<>();
    private double viewForwardX;
    private double viewForwardY;
    private double viewForwardZ;

    public static final double MAX_RENDER_DISTANCE = 64.0;
    private static final double NEAR_ALWAYS_SQ = 36.0;
    private static final double MAX_RENDER_DISTANCE_SQ = MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE;

    public Attributes() {
        this.addSettings(new Setting[]{this.tail, this.ears, this.neck, this.nimbus, this.wings, this.chinaHat, this.naruto,
                this.backAttributes, this.backAttributeScale, this.pigRunSpeed, this.axolotlVariant, this.axolotlSwimSpeed});
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        if (this.nimbus.get() || this.wings.get() || this.chinaHat.get()) {
            prepareRenderCandidates(event.getCameraPos());
        } else {
            renderCandidates.clear();
        }
        if (this.tail.get()) {
            this.tailRenderer.onRender3D(event);
        }
        if (this.ears.get()) {
            this.earsRenderer.onRender3D(event);
        }
        if (this.neck.get()) {
            this.neckRenderer.onRender3D(event);
        }
        if (this.nimbus.get()) {
            this.nimbusRenderer.onRender3D(event);
        }
        if (this.wings.get()) {
            this.wingsRenderer.onRender3D(event);
        }
        if (this.chinaHat.get()) {
            this.chinaHatRenderer.onRender3D(event);
        }

    }

    @Override
    public void onDisable() {
        this.tailRenderer.deactivate();
        this.earsRenderer.deactivate();
        this.neckRenderer.deactivate();
        this.nimbusRenderer.deactivate();
        this.wingsRenderer.deactivate();
        this.chinaHatRenderer.deactivate();
        if (this.sharedAllocator != null) {
            try {
                this.sharedAllocator.close();
            } catch (Exception ignored) {
            }
            this.sharedAllocator = null;
        }
        super.onDisable();
    }

    public BufferAllocator allocator() {
        if (this.sharedAllocator == null) {
            this.sharedAllocator = new BufferAllocator(262144);
        }
        return this.sharedAllocator;
    }

    public boolean shouldRenderFor(PlayerEntity player, Vec3d cameraPos) {
        double dx = player.getX() - cameraPos.x;
        double dy = player.getY() + player.getHeight() + 0.3 - cameraPos.y;
        double dz = player.getZ() - cameraPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > MAX_RENDER_DISTANCE_SQ) {
            return false;
        }
        if (distSq < NEAR_ALWAYS_SQ) {
            return true;
        }
        double inverseLength = 1.0 / Math.sqrt(distSq);
        return (viewForwardX * dx + viewForwardY * dy + viewForwardZ * dz) * inverseLength > 0.15;
    }

    private void prepareRenderCandidates(Vec3d cameraPos) {
        Camera cam = mc.gameRenderer.getCamera();
        double yaw = Math.toRadians(cam.getYaw());
        double pitch = Math.toRadians(cam.getPitch());
        double cosPitch = Math.cos(pitch);
        viewForwardX = -Math.sin(yaw) * cosPitch;
        viewForwardY = -Math.sin(pitch);
        viewForwardZ = Math.cos(yaw) * cosPitch;

        renderCandidates.clear();
        for (PlayerEntity player : realclient.renderengine.FrameEntityIndex.players(mc.world)) {
            if (shouldRenderFor(player, cameraPos)) renderCandidates.add(player);
        }
    }

    public List<PlayerEntity> renderCandidates() {
        return renderCandidates;
    }

    public boolean isNarutoActive() {
        return this.enable && this.naruto.get();
    }

    public boolean hasBackAttributeEnabled() {
        for (BooleanSetting setting : this.backAttributes.settings) {
            if (setting.get()) return true;
        }
        return false;
    }

    public boolean isBackAttributeEnabled(String name) {
        return this.backAttributes.get(name);
    }

    public boolean hasBackWeaponEnabled() {
        return isBackAttributeEnabled("\u0422\u0440\u0435\u0437\u0443\u0431\u0435\u0446")
                || isBackAttributeEnabled("\u041a\u0430\u0442\u0430\u043d\u0430");
    }

    public int resolveThemeColor() {
        return ColorUtil.theme(255) & 0xFFFFFF;
    }
}
