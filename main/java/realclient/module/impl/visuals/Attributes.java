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

    public final BooleanSetting tail = new BooleanSetting("Tail", true);
    public final BooleanSetting ears = new BooleanSetting("Ears", true);
    public final BooleanSetting neck = new BooleanSetting("Neck", false);

    public final BooleanSetting nimbus = new BooleanSetting("Nimbus", false);

    public final BooleanSetting wings = new BooleanSetting("Wings", false);

    public final BooleanSetting chinaHat = new BooleanSetting("Chinese Hat", false);
    public final BooleanSetting naruto = new BooleanSetting("Naruto Run", false);

    public final MultiBooleanSetting backAttributes = new MultiBooleanSetting(
            "Back Attributes",
            new BooleanSetting("Trident", false),
            new BooleanSetting("Katana", true),
            new BooleanSetting("Pig", false),
            new BooleanSetting("Axolotl", false)
    );
    public final SliderSetting backAttributeScale = new SliderSetting("Back Attribute Scale", 1.0, 0.5, 1.5, 0.05)
            .hidden(() -> !hasBackWeaponEnabled());
    public final SliderSetting pigRunSpeed = new SliderSetting("Pig Run Speed", 1.0, 0.0, 3.0, 0.05)
            .hidden(() -> !isBackAttributeEnabled("Pig"));
    public final ModeSetting axolotlVariant = new ModeSetting("Axolotl Color", "Pink",
            "Pink", "Wild", "Golden", "Blue", "Cyan")
            .hidden(() -> !isBackAttributeEnabled("Axolotl"));
    public final SliderSetting axolotlSwimSpeed = new SliderSetting("Axolotl Swim Speed", 1.0, 0.0, 3.0, 0.05)
            .hidden(() -> !isBackAttributeEnabled("Axolotl"));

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
        return isBackAttributeEnabled("Trident")
                || isBackAttributeEnabled("Katana");
    }

    public int resolveThemeColor() {
        return ColorUtil.theme(255) & 0xFFFFFF;
    }
}
