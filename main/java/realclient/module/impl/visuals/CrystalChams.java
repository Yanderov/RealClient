package realclient.module.impl.visuals;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import realclient.event.lifecycle.ClientTickEvent;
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
import realclient.renderengine.EntityFramebufferCaptureManager;
import realclient.renderengine.FrameEntityIndex;
import realclient.renderengine.providers.GlState;
import realclient.renderengine.render.Renderer2D;
import realclient.renderengine.shaders.ShaderEspPipeline;
import realclient.utils.render.world.WorldRenderer;

/**
 * Crystal Chams ported from CatLean (su.catlean...cosmetic.CrystalChams): end crystals get a
 * custom look - optional vanilla texture, fill/outline box, tracer frame and a through-wall
 * shader pass (Default/Bloom/Mirror/Double/Camouflage), plus scale (with age grow-in) and a
 * bobbing Y offset driven by the crystal age. Shader capture/composite reuses the same
 * framebuffer capture + ShaderEspPipeline machinery as ShaderESP.
 */
@IModule(name = "Crystal Chams", description = "Custom crystal rendering: box, tracers and shader chams", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class CrystalChams extends Module {
    public static CrystalChams INSTANCE;

    private final BooleanSetting defaultRender = new BooleanSetting("Default", false);
    private final BooleanSetting box = new BooleanSetting("Box", false);
    private final BooleanSetting frame = new BooleanSetting("Frame", false);
    private final BooleanSetting shader = new BooleanSetting("Shader", false);
    private final ModeSetting renderMode = new ModeSetting("Render mode", "Both", "Fill", "Outline", "Both")
            .hidden(() -> !box.get() && !defaultRender.get());
    private final ModeSetting shaderMode = new ModeSetting("Shader mode", "Default",
            "Default", "Bloom", "Mirror", "Double", "Camouflage")
            .hidden(() -> !shader.get());
    private final HueSetting shaderColor = new HueSetting("Shader color", 0.0F, 0.0F, 1.0F)
            .hidden(() -> !shader.get());
    private final HueSetting fillColor = new HueSetting("Fill", 0.0F, 0.0F, 1.0F)
            .hidden(() -> !box.get() && !defaultRender.get());
    private final HueSetting lineColor = new HueSetting("Line", 0.0F, 0.0F, 1.0F)
            .hidden(() -> !box.get() && !defaultRender.get() && !frame.get());
    private final BooleanSetting glass = new BooleanSetting("Glass", false)
            .hidden(() -> !shader.get() || !shaderMode.is("Mirror"));
    private final BooleanSetting borders = new BooleanSetting("Borders", false)
            .hidden(() -> !shader.get() || !shaderMode.is("Mirror"));
    private final SliderSetting radius = (SliderSetting) new SliderSetting("Radius", 6.0F, 0.0F, 15.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Bloom"));
    private final SliderSetting distance = (SliderSetting) new SliderSetting("Distance", 1.3F, 0.0F, 15.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Bloom"));
    private final SliderSetting glowAlpha = (SliderSetting) new SliderSetting("Glow alpha", 1.7F, 1.0F, 5.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Bloom"));
    private final SliderSetting lineWidth = (SliderSetting) new SliderSetting("Line width", 4.0F, 1.0F, 4.0F, 0.1F)
            .hidden(() -> !shader.get() || !(shaderMode.is("Default") || shaderMode.is("Bloom")));
    private final SliderSetting alpha = (SliderSetting) new SliderSetting("Alpha", 0.2F, 0.0F, 2.0F, 0.05F)
            .hidden(() -> !shader.get() || !shaderMode.is("Mirror"));
    private final HueSetting secondColor = new HueSetting("Second color", 0.0F, 0.0F, 1.0F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final ModeSetting colorMode = new ModeSetting("Color mode", "RGB",
            "Single", "RGB", "Double", "Double up", "TV")
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting glowQuality = (SliderSetting) new SliderSetting("Glow quality", 2.0F, 1.0F, 4.0F, 1.0F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting glowRadius = (SliderSetting) new SliderSetting("Glow radius", 4.0F, 1.0F, 16.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting glowAlphaMult = (SliderSetting) new SliderSetting("Glow alpha multiplier", 2.0F, 0.0F, 4.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting fillAlphaMult = (SliderSetting) new SliderSetting("Fill alpha multiplier", 0.6F, 0.0F, 1.0F, 0.05F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting saturation = (SliderSetting) new SliderSetting("Saturation", 0.7F, 0.0F, 5.0F, 0.05F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting brightness = (SliderSetting) new SliderSetting("Brightness", 2.0F, 0.0F, 45.0F, 0.1F)
            .hidden(() -> !shader.get() || !shaderMode.is("Double"));
    private final SliderSetting maxHorizontalDistance = new SliderSetting("Max horizontal distance", 64.0F, 1.0F, 256.0F, 1.0F);
    private final SliderSetting maxVerticalDistance = new SliderSetting("Max vertical distance", 32.0F, 1.0F, 256.0F, 1.0F);
    private final BooleanSetting customObsidian = new BooleanSetting("Custom obsidian", false)
            .description("Highlights valid crystal spots (obsidian/bedrock with air above) in fill/line colors");
    private final BooleanSetting texture = new BooleanSetting("Texture", true);
    private final SliderSetting scale = new SliderSetting("Scale", 1.0F, 0.1F, 2.0F, 0.05F);
    private final BooleanSetting ageScale = new BooleanSetting("Age scale", false)
            .hidden(() -> scale.get() == 1.0F);
    private final SliderSetting bobSpeed = new SliderSetting("Bob speed", 0.2F, 0.0F, 1.0F, 0.05F);
    private final SliderSetting bobAmplitude = new SliderSetting("Bob amplitude", 0.4F, 0.0F, 1.0F, 0.05F);

    private final EntityFramebufferCaptureManager crystalCapture =
            new EntityFramebufferCaptureManager("realclient_crystal_chams");
    private int capturedTextureId;
    private final List<BlockPos> obsidianSpots = new ArrayList<>();
    private int obsidianScanTicks;

    public CrystalChams() {
        INSTANCE = this;
        fillColor.alpha = 120.0F / 255.0F;
        addSettings(new Setting[]{defaultRender, box, frame, shader, renderMode, shaderMode,
                shaderColor, fillColor, lineColor, glass, borders, radius, distance, glowAlpha,
                lineWidth, alpha, secondColor, colorMode, glowQuality, glowRadius, glowAlphaMult,
                fillAlphaMult, saturation, brightness, maxHorizontalDistance, maxVerticalDistance,
                customObsidian, texture, scale, ageScale, bobSpeed, bobAmplitude});
    }

    /** Vanilla crystal is hidden when the texture is off (the capture pass re-renders it for the shader). */
    public boolean shouldHideVanilla() {
        return enable && !texture.get() && !EntityFramebufferCaptureManager.isAnyCaptureActive();
    }

    /** CatLean's scale: constant, or grown in with an ease-out-expo over the first 10 ticks of age. */
    public float crystalScale(float age) {
        float base = scale.get().floatValue();
        if (!ageScale.get()) return base;
        double t = Math.max(0.0, Math.min(1.0, age / 10.0));
        double eased = t >= 1.0 ? 1.0 : 1.0 - Math.pow(2.0, -10.0 * t);
        return (float) (base * eased);
    }

    /** CatLean's bob offset replacement for the vanilla crystal Y bob. */
    public float crystalYOffset(float age) {
        float s = (float) Math.sin(age * bobSpeed.get().floatValue()) / 2.0F + 0.5F;
        return (s * s + s) * bobAmplitude.get().floatValue() - 1.4F;
    }

    private final List<EndCrystalEntity> crystalsBuffer = new ArrayList<>();

    private List<EndCrystalEntity> crystalsInRange(Vec3d cameraPos) {
        List<EndCrystalEntity> out = this.crystalsBuffer;
        out.clear();
        double maxH = maxHorizontalDistance.get();
        double maxV = maxVerticalDistance.get();
        for (var entity : FrameEntityIndex.entities(mc.world)) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) continue;
            double dx = crystal.getX() - cameraPos.x;
            double dz = crystal.getZ() - cameraPos.z;
            if (Math.hypot(dx, dz) > maxH) continue;
            if (Math.abs(crystal.getY() - cameraPos.y) > maxV) continue;
            out.add(crystal);
        }
        return out;
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        if (!enable || !customObsidian.get() || mc.player == null || mc.world == null) {
            obsidianSpots.clear();
            return;
        }
        if (++obsidianScanTicks < 10) return;
        obsidianScanTicks = 0;
        obsidianSpots.clear();
        BlockPos center = mc.player.getBlockPos();
        for (BlockPos pos : BlockPos.iterate(center.add(-16, -6, -16), center.add(16, 6, 16))) {
            var state = mc.world.getBlockState(pos);
            if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.CRYING_OBSIDIAN)
                    && !state.isOf(Blocks.BEDROCK)) {
                continue;
            }
            BlockPos above = pos.up();
            if (mc.world.getBlockState(above).isReplaceable()) {
                obsidianSpots.add(above.toImmutable());
            }
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (!enable || mc.player == null || mc.world == null) {
            crystalCapture.setEnabled(false);
            capturedTextureId = 0;
            return;
        }
        List<EndCrystalEntity> crystals = crystalsInRange(event.getCameraPos());

        capturedTextureId = 0;
        if (shader.get() && !crystals.isEmpty()) {
            try {
                crystalCapture.setEnabled(true);
                crystalCapture.invalidateFrame();
                crystalCapture.beginFrame(event.getCameraPos(), event.cameraRotationView(),
                        event.getMatrixStack().peek().getPositionMatrix());
                for (EndCrystalEntity crystal : crystals) {
                    crystalCapture.captureEntity(crystal, event.getTickDelta());
                }
            } catch (Throwable error) {
                // A failed capture pass must not poison GL state for the world render.
                capturedTextureId = 0;
                crystalCapture.setEnabled(false);
                System.err.println("[CrystalChams] capture failed: " + error.getMessage());
            } finally {
                if (crystalCapture.isCaptureFrameActive()) {
                    crystalCapture.endFrame();
                }
            }
            if (crystalCapture.hasCapturedFrame()) {
                capturedTextureId = crystalCapture.getCapturedColorTextureId();
            }
        } else {
            crystalCapture.setEnabled(false);
        }

        if ((box.get() || frame.get()) && !crystals.isEmpty()
                || customObsidian.get() && !obsidianSpots.isEmpty()) {
            renderBoxAndFrame(event, crystals);
        }
    }

    private void renderBoxAndFrame(EventRender3D event, List<EndCrystalEntity> crystals) {
        WorldRenderer renderer = WorldRenderer.begin(mc, mc.getRenderTickCounter(), mc.gameRenderer.getCamera(),
                event.getMatrixStack().peek().getPositionMatrix(), event.renderProjectionMatrixView());
        try {
            int fill = fillColor.getRGBAWithAlpha();
            int line = lineColor.getRGBAWithAlpha();
            double edgeWidth = Math.max(1.0, Math.min(2.5, lineWidth.get() / 2.0));
            Vec3d eye = mc.player.getEyePos();
            for (EndCrystalEntity crystal : crystals) {
                Box bounds = crystal.getBoundingBox();
                if (box.get()) {
                    if (!renderMode.is("Outline")) {
                        renderer.drawCube(new Vec3d(bounds.minX, bounds.minY, bounds.minZ),
                                new Vec3d(bounds.maxX, bounds.maxY, bounds.maxZ), fill, false);
                    }
                    if (!renderMode.is("Fill")) {
                        drawEdges(renderer, bounds, edgeWidth, line);
                    }
                }
                if (frame.get()) {
                    renderer.drawLine(eye, crystal.getEntityPos().add(0.0, 0.5, 0.0), edgeWidth, line, false);
                }
            }
            if (customObsidian.get()) {
                for (BlockPos spot : obsidianSpots) {
                    renderer.drawCube(Vec3d.of(spot), Vec3d.of(spot).add(1, 1, 1), fill, false);
                    drawEdges(renderer, new Box(spot), edgeWidth, line);
                }
            }
        } finally {
            renderer.flush();
            renderer.close();
        }
    }

    private static void drawEdges(WorldRenderer renderer, Box box, double width, int color) {
        Vec3d x0y0z0 = new Vec3d(box.minX, box.minY, box.minZ);
        Vec3d x1y0z0 = new Vec3d(box.maxX, box.minY, box.minZ);
        Vec3d x1y1z0 = new Vec3d(box.maxX, box.maxY, box.minZ);
        Vec3d x0y1z0 = new Vec3d(box.minX, box.maxY, box.minZ);
        Vec3d x0y0z1 = new Vec3d(box.minX, box.minY, box.maxZ);
        Vec3d x1y0z1 = new Vec3d(box.maxX, box.minY, box.maxZ);
        Vec3d x1y1z1 = new Vec3d(box.maxX, box.maxY, box.maxZ);
        Vec3d x0y1z1 = new Vec3d(box.minX, box.maxY, box.maxZ);
        renderer.drawLine(x0y0z0, x1y0z0, width, color, false);
        renderer.drawLine(x1y0z0, x1y1z0, width, color, false);
        renderer.drawLine(x1y1z0, x0y1z0, width, color, false);
        renderer.drawLine(x0y1z0, x0y0z0, width, color, false);
        renderer.drawLine(x0y0z1, x1y0z1, width, color, false);
        renderer.drawLine(x1y0z1, x1y1z1, width, color, false);
        renderer.drawLine(x1y1z1, x0y1z1, width, color, false);
        renderer.drawLine(x0y1z1, x0y0z1, width, color, false);
        renderer.drawLine(x0y0z0, x0y0z1, width, color, false);
        renderer.drawLine(x1y0z0, x1y0z1, width, color, false);
        renderer.drawLine(x1y1z0, x1y1z1, width, color, false);
        renderer.drawLine(x0y1z0, x0y1z1, width, color, false);
    }

    @EventInit
    public void onRender2D(EventScreenPre event) {
        if (!enable || !shader.get() || capturedTextureId <= 0 || !ShaderEspPipeline.isReady()) {
            capturedTextureId = 0;
            return;
        }
        int fbW = mc.getWindow().getFramebufferWidth();
        int fbH = mc.getWindow().getFramebufferHeight();
        if (fbW <= 0 || fbH <= 0) {
            capturedTextureId = 0;
            return;
        }
        event.renderer().flush();
        ShaderEspPipeline.beginShaderEspFrame();
        GlState.Snapshot snapshot = ShaderEspPipeline.beginRender();
        try {
            int mask = capturedTextureId;
            int color = shaderColor.getRGBAWithAlpha();
            float time = System.nanoTime() / 1_000_000_000.0F;
            boolean needsScene = shaderMode.is("Mirror") || shaderMode.is("Camouflage")
                    || (shaderMode.is("Double") && false);
            int scene = needsScene ? ShaderEspPipeline.captureChamsScene() : 0;
            ShaderEspPipeline.bindMainTarget(snapshot, fbW, fbH);
            switch (shaderMode.get()) {
                case "Bloom" -> {
                    int iterations = Math.max(1, Math.min(5, Math.round(radius.get().floatValue() / 2.0F)));
                    float offset = Math.max(0.5F, Math.min(4.0F, distance.get().floatValue()));
                    int bloom = ShaderEspPipeline.renderShaderEspBloom(mask, iterations, offset, 12.0F);
                    if (bloom > 0) {
                        ShaderEspPipeline.bindMainTarget(snapshot, fbW, fbH);
                        int glowColor = withAlpha(color, Math.min(1.0F, glowAlpha.get().floatValue() / 1.7F));
                        ShaderEspPipeline.drawBloomTinted(bloom, glowColor, fbW, fbH);
                    }
                    ShaderEspPipeline.bindMainTarget(snapshot, fbW, fbH);
                    ShaderEspPipeline.drawSilentChams(snapshot, mask, 0, color, "plasma", false,
                            true, false, false, true, false, false, false, false,
                            1.0F, time, lineWidth.get().floatValue(), radius.get().floatValue(),
                            glowAlpha.get().floatValue(), distance.get().floatValue(), fbW, fbH);
                }
                case "Mirror" -> ShaderEspPipeline.drawSilentChams(snapshot, mask, scene, color, "plasma",
                        false, false, false, glass.get(), borders.get(), false, false, true, false,
                        alpha.get().floatValue(), time, lineWidth.get().floatValue(),
                        radius.get().floatValue(), 1.0F, distance.get().floatValue(), fbW, fbH);
                case "Double" -> {
                    int[] palette = doublePalette(color, time);
                    float fillOpacity = Math.max(0.0F, Math.min(1.0F, fillAlphaMult.get().floatValue()));
                    ShaderEspPipeline.drawPaletteTinted(mask, palette, fbW, fbH, 0.0F, false, fillOpacity, time);
                    float glowMult = glowAlphaMult.get().floatValue();
                    if (glowMult > 0.01F) {
                        int iterations = Math.max(1, Math.min(5, glowQuality.get().intValue()));
                        float offset = Math.max(0.5F, Math.min(4.0F, glowRadius.get().floatValue() / 4.0F));
                        int bloom = ShaderEspPipeline.renderShaderEspBloom(mask, iterations, offset, 12.0F);
                        if (bloom > 0) {
                            ShaderEspPipeline.bindMainTarget(snapshot, fbW, fbH);
                            ShaderEspPipeline.drawPaletteBloomTinted(bloom, palette, fbW, fbH,
                                    false, Math.min(1.0F, glowMult), time);
                        }
                    }
                }
                case "Camouflage" -> ShaderEspPipeline.drawSilentChams(snapshot, mask, scene, color, "plasma",
                        false, false, false, true, false, false, false, false, false,
                        0.5F, time, lineWidth.get().floatValue(), radius.get().floatValue(),
                        1.0F, distance.get().floatValue(), fbW, fbH);
                default -> ShaderEspPipeline.drawSilentChams(snapshot, mask, scene, color, "plasma",
                        false, true, false, glass.get(), borders.get(), false, false, false, false,
                        1.0F, time, lineWidth.get().floatValue(), radius.get().floatValue(),
                        glowAlpha.get().floatValue(), distance.get().floatValue(), fbW, fbH);
            }
        } finally {
            ShaderEspPipeline.useFullRenderRegion();
            ShaderEspPipeline.endRender(snapshot);
            capturedTextureId = 0;
        }
    }

    private int[] doublePalette(int color, float time) {
        int first = adjustColor(color, saturation.get().floatValue(), brightness.get().floatValue());
        int second = adjustColor(secondColor.getRGBAWithAlpha(),
                saturation.get().floatValue(), brightness.get().floatValue());
        return switch (colorMode.get()) {
            case "Single" -> new int[]{first};
            case "RGB" -> new int[]{
                    hueShift(first, time * 0.25F),
                    hueShift(first, time * 0.25F + 0.33F),
                    hueShift(first, time * 0.25F + 0.66F)};
            case "TV" -> new int[]{
                    hueShift(first, time * 0.5F),
                    hueShift(second, time * 0.5F + 0.5F)};
            default -> new int[]{first, second};
        };
    }

    private static int adjustColor(int argb, float saturationMul, float brightnessMul) {
        float alpha = ((argb >>> 24) & 255) / 255.0F;
        float[] hsb = Color.RGBtoHSB((argb >>> 16) & 255, (argb >>> 8) & 255, argb & 255, null);
        hsb[1] = Math.max(0.0F, Math.min(1.0F, hsb[1] * saturationMul));
        hsb[2] = Math.max(0.0F, Math.min(1.0F, hsb[2] * brightnessMul));
        int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        return (rgb & 0x00FFFFFF) | ((int) (alpha * 255.0F) << 24);
    }

    private static int hueShift(int argb, float shift) {
        float alpha = ((argb >>> 24) & 255) / 255.0F;
        float[] hsb = Color.RGBtoHSB((argb >>> 16) & 255, (argb >>> 8) & 255, argb & 255, null);
        hsb[0] = (hsb[0] + shift) % 1.0F;
        if (hsb[0] < 0.0F) hsb[0] += 1.0F;
        int rgb = Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
        return (rgb & 0x00FFFFFF) | ((int) (alpha * 255.0F) << 24);
    }

    private static int withAlpha(int argb, float factor) {
        int alpha = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 255) * factor)));
        return (argb & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    public void onDisable() {
        crystalCapture.setEnabled(false);
        capturedTextureId = 0;
        super.onDisable();
    }
}
