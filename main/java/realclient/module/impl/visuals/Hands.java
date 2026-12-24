package realclient.module.impl.visuals;

import java.awt.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.event.player.AttackEvent;
import realclient.event.render.GlassHandsRenderEvent;
import realclient.event.render.HandShadowRenderEvent;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.HueSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.renderengine.postfx.GlassHandsRenderer;
import realclient.renderengine.postfx.HandShaderRenderer;
import realclient.renderengine.postfx.HandShadowTrailRenderer;
import realclient.renderengine.postfx.RelevantHandFireRenderer;
import realclient.renderengine.postfx.ShaderHandsOverlayRenderer;
import realclient.renderengine.render.Renderer2D;

@IModule(name = "Hands", description = "Визуальные эффекты рук от первого лица", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class Hands extends Module {
    public static Hands INSTANCE;

    private static HueSetting hueSetting(String name, int argb, java.util.function.Supplier<Boolean> hidden) {
        float[] hsb = Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
        HueSetting s = new HueSetting(name, hsb[0] * 106.0F, hsb[1], hsb[2]);
        s.alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        if (hidden != null) s.hidden(hidden);
        return s;
    }

    public final ModeSetting mode = new ModeSetting("Режим", "Nothing", "Nothing", "Заливка", "Шейдер", "Зеркало", "Шейдер + Зеркало");
    public final BooleanSetting autoColorPod = new BooleanSetting("Авто цвет под тему", true);
    public final BooleanSetting autoColorPodOption = new BooleanSetting("Авто цвет под предмет", false);
    public final SliderSetting widthPereliva = (SliderSetting) new SliderSetting("Ширина перелива", 0.22, 0.05, 0.65, 0.01).hidden(() -> !shouldApply());
    public final SliderSetting smeshivanie = (SliderSetting) new SliderSetting("Смешивание", 0.5, 0.0, 1.0, 0.01).hidden(() -> !canRun());
    public final SliderSetting iskazhenieZerkala = (SliderSetting) new SliderSetting("Искажение зеркала", 0.0, 0.0, 1.0, 0.05).hidden(() -> !canRun());
    public final SliderSetting strengthRazmytiya = (SliderSetting) new SliderSetting("Сила размытия", 1.0, 0.1, 3.0, 0.05).hidden(() -> !canRun());
    public final BooleanSetting raduzhnaya = (BooleanSetting) new BooleanSetting("Радужная", false).hidden(() -> !checkCondition());
    public final SliderSetting speedRadugi = (SliderSetting) new SliderSetting("Скорость радуги", 0.4, 0.0, 2.0, 0.05).hidden(() -> !checkCondition() || !raduzhnaya.get());
    public final SliderSetting scaleRadugi = (SliderSetting) new SliderSetting("Масштаб радуги", 1.0, 0.2, 3.0, 0.1).hidden(() -> !checkCondition() || !raduzhnaya.get());
    public final HueSetting colorZalivki = hueSetting("Цвет заливки", -48060, () -> !checkCondition() || raduzhnaya.get() || autoColorPod.get());
    public final SliderSetting opacityZalivki = (SliderSetting) new SliderSetting("Прозрачность заливки", 0.8, 0.0, 1.0, 0.05).hidden(() -> !checkCondition());
    public final BooleanSetting sohranitTeni = (BooleanSetting) new BooleanSetting("Сохранить тени", true).hidden(() -> !checkCondition());
    public final SliderSetting strengthTenei = (SliderSetting) new SliderSetting("Сила теней", 0.3, 0.0, 1.0, 0.05).hidden(() -> !checkCondition() || !sohranitTeni.get());
    public final ModeSetting styleSheidera = (ModeSetting) new ModeSetting("Стиль шейдера", "Лава", "Лава", "Аврора", "Водоворот", "Пламя", "Плазма", "Галактика", "Ледяной кристалл").hidden(() -> !shouldApply());
    public final HueSetting colorSheidera = hueSetting("Цвет шейдера 1", -3632385, () -> !shouldApply() || autoColorPod.get());
    public final BooleanSetting vtoroiColor = (BooleanSetting) new BooleanSetting("Второй цвет", true).hidden(() -> !shouldApply());
    public final HueSetting colorSheideraOption = hueSetting("Цвет шейдера 2", -11534136, () -> !shouldApply() || !vtoroiColor.get() || autoColorPod.get());
    public final SliderSetting speedSheidera = (SliderSetting) new SliderSetting("Скорость шейдера", 0.6, 0.05, 2.5, 0.05).hidden(() -> !shouldApply());
    public final SliderSetting shaderScale = (SliderSetting) new SliderSetting("Масштаб шейдера", 1.5, 0.2, 5.0, 0.1).hidden(() -> !shouldApply());
    public final SliderSetting glowSheidera = (SliderSetting) new SliderSetting("Свечение шейдера", 0.65, 0.0, 3.0, 0.05).hidden(() -> !shouldApply());
    public final SliderSetting kachestvoSheidera = (SliderSetting) new SliderSetting("Качество шейдера", 2.0, 1.0, 3.0, 1.0).hidden(() -> !shouldApply() || styleSheidera.is("Градиент"));
    public final BooleanSetting zvezdy = (BooleanSetting) new BooleanSetting("Звёзды", false).hidden(() -> !shouldApply());
    public final SliderSetting opacitySheidera = (SliderSetting) new SliderSetting("Прозрачность шейдера", 1.0, 0.0, 1.0, 0.05).hidden(() -> !shouldApply());
    public final BooleanSetting sohranitTeniSheidera = (BooleanSetting) new BooleanSetting("Сохранить тени шейдера", false).hidden(() -> !shouldApply());
    public final SliderSetting strengthTeneiSheidera = (SliderSetting) new SliderSetting("Сила теней шейдера", 0.5, 0.0, 1.0, 0.05).hidden(() -> !shouldApply() || !sohranitTeniSheidera.get());
    public final BooleanSetting glov = new BooleanSetting("Глов", true);
    public final SliderSetting blur = (SliderSetting) new SliderSetting("Размытие", 3.0, 1.0, 5.0, 1.0).hidden(() -> !glov.get());
    public final SliderSetting brightness = (SliderSetting) new SliderSetting("Яркость", 1.0, 0.5, 5.0, 0.1).hidden(() -> !glov.get());
    public final HueSetting colorGlova = hueSetting("Цвет глова 1", -11713, () -> !glov.get() || autoColorPod.get() || autoColorPodOption.get());
    public final HueSetting colorGlovaOption = hueSetting("Цвет глова 2", -54784, () -> !glov.get() || autoColorPod.get() || autoColorPodOption.get());
    public final SliderSetting vnutrenneeGlow = (SliderSetting) new SliderSetting("Внутреннее свечение", 0.3, 0.0, 1.5, 0.05).hidden(() -> !glov.get());
    public final BooleanSetting obvodka = new BooleanSetting("Обводка", true);
    public final HueSetting colorObvodki = hueSetting("Цвет обводки", -1, () -> !obvodka.get() || autoColorPod.get() || autoColorPodOption.get());
    public final SliderSetting thicknessObvodki = (SliderSetting) new SliderSetting("Толщина обводки", 1.0, 0.5, 2.0, 0.5).hidden(() -> !obvodka.get());
    public final BooleanSetting shleif = (BooleanSetting) new BooleanSetting("Шлейф", true).hidden(() -> !glov.get());
    public final ModeSetting modeTrail = (ModeSetting) new ModeSetting("Режим шлейфа", "Обычный", "Обычный", "Энергия", "Ленты").hidden(() -> !accepts());
    public final SliderSetting lengthEnergii = (SliderSetting) new SliderSetting("Длина энергии", 1.0, 0.4, 2.0, 0.05).hidden(() -> !isEmpty());
    public final SliderSetting brightnessEnergii = (SliderSetting) new SliderSetting("Яркость энергии", 1.35, 0.5, 2.5, 0.05).hidden(() -> !isEmpty());
    public final SliderSetting dvizhenieEnergii = (SliderSetting) new SliderSetting("Движение энергии", 1.3, 0.0, 2.0, 0.05).hidden(() -> !isEmpty());
    public final SliderSetting pulseEnergii = (SliderSetting) new SliderSetting("Пульсация энергии", 1.0, 0.0, 2.0, 0.05).hidden(() -> !isEmpty());
    public final SliderSetting shleifZaKameroi = (SliderSetting) new SliderSetting("Шлейф за камерой", 0.05, 0.0, 2.0, 0.05).hidden(() -> !isEmpty());
    public final SliderSetting lengthLent = (SliderSetting) new SliderSetting("Длина лент", 0.3, 0.15, 3.0, 0.05).hidden(() -> !supports());
    public final SliderSetting widthLent = (SliderSetting) new SliderSetting("Ширина лент", 0.55, 0.25, 1.5, 0.05).hidden(() -> !supports());
    public final SliderSetting brightnessLent = (SliderSetting) new SliderSetting("Яркость лент", 1.0, 0.0, 2.5, 0.05).hidden(() -> !supports());
    public final SliderSetting strengthLentZa = (SliderSetting) new SliderSetting("Сила лент за камерой", 0.1, 0.0, 2.0, 0.05).hidden(() -> !supports());
    public final SliderSetting podemLent = (SliderSetting) new SliderSetting("Подъём лент", 0.32, 0.0, 1.0, 0.01).hidden(() -> !supports());
    public final SliderSetting izgibLent = (SliderSetting) new SliderSetting("Изгиб лент", 2.0, 0.0, 2.0, 0.05).hidden(() -> !supports());
    public final SliderSetting speedVoln = (SliderSetting) new SliderSetting("Скорость волн", 1.5, 0.0, 3.0, 0.05).hidden(() -> !supports());
    public final BooleanSetting shleifPriUdare = (BooleanSetting) new BooleanSetting("Шлейф при ударе", true).hidden(() -> !accepts());
    public final BooleanSetting shleifPriEde = (BooleanSetting) new BooleanSetting("Шлейф при еде", true).hidden(() -> !accepts());
    public final SliderSetting speedZatuhaniya = (SliderSetting) new SliderSetting("Скорость затухания", 0.04, 0.002, 0.2, 0.002).hidden(() -> !isFinished());
    public final SliderSetting podem = (SliderSetting) new SliderSetting("Подъём", 0.2, 0.0, 1.5, 0.05).hidden(() -> !isFinished());
    public final SliderSetting kachanie = (SliderSetting) new SliderSetting("Качание", 0.0, 0.0, 0.2, 0.005).hidden(() -> !isFinished());
    public final SliderSetting shleifOtKamery = (SliderSetting) new SliderSetting("Шлейф от камеры", 0.0, 0.0, 2.0, 0.05).hidden(() -> !isFinished());
    public final SliderSetting turbulentnost = (SliderSetting) new SliderSetting("Турбулентность", 0.02, 0.0, 0.6, 0.01).hidden(() -> !isFinished());
    public final SliderSetting mertsanie = (SliderSetting) new SliderSetting("Мерцание", 0.0, 0.0, 0.2, 0.01).hidden(() -> !isFinished());

    private static final org.joml.Vector4f[] smoothedVecs = new org.joml.Vector4f[4];
    private static final long[] smoothedTimes = new long[4];
    private long frameTimestamp = System.nanoTime();

    public Hands() {
        INSTANCE = this;
        addSettings(mode, autoColorPod, autoColorPodOption, widthPereliva, smeshivanie, iskazhenieZerkala,
                strengthRazmytiya, raduzhnaya, speedRadugi, scaleRadugi, colorZalivki, opacityZalivki,
                sohranitTeni, strengthTenei, styleSheidera, colorSheidera, vtoroiColor, colorSheideraOption,
                speedSheidera, shaderScale, glowSheidera, kachestvoSheidera, zvezdy, opacitySheidera,
                sohranitTeniSheidera, strengthTeneiSheidera, glov, blur, brightness, colorGlova, colorGlovaOption,
                vnutrenneeGlow, obvodka, colorObvodki, thicknessObvodki, shleif, modeTrail, shleifPriUdare,
                shleifPriEde, lengthEnergii, brightnessEnergii, dvizhenieEnergii, pulseEnergii, shleifZaKameroi,
                lengthLent, widthLent, brightnessLent, strengthLentZa, podemLent, izgibLent, speedVoln,
                speedZatuhaniya, podem, kachanie, shleifOtKamery, turbulentnost, mertsanie);
    }

    public static boolean shouldRenderHands() {
        Hands h = INSTANCE;
        return h != null && h.enable && h.isEligible();
    }

    public static void captureBeforeHands() {
        Hands h = INSTANCE;
        if (h == null || !h.enable || !h.isEligible()) return;
        if (h.accepts() && h.shleif.get()) {
            configureTrail(h).captureSceneBefore();
        } else {
            HandShadowTrailRenderer.getInstance().setEnabled(false);
        }
        if (h.shouldApply() || h.checkCondition() || h.canRun() || h.glov.get() || h.obvodka.get()) {
            ShaderHandsOverlayRenderer.getInstance().captureBefore();
        } else {
            ShaderHandsOverlayRenderer.getInstance().deactivate();
        }
        if (h.canRun() || h.isReady()) {
            configureGlass(h).captureSceneBeforeHands();
        } else {
            GlassHandsRenderer.getInstance().setEnabled(false);
        }
        if (h.shouldApply()) {
            configureHandShader(h).captureSceneBeforeHands();
        } else {
            HandShaderRenderer.getInstance().setEnabled(false);
        }
    }

    public static void captureAfterHands() {
        Hands h = INSTANCE;
        if (h == null || !h.enable || !h.isEligible()) return;
        ShaderHandsOverlayRenderer.getInstance().captureAfter();
        if (h.accepts() && h.shleif.get()) {
            HandShadowTrailRenderer.getInstance().captureSceneAfter();
        }
        if (h.canRun() || h.isReady()) {
            GlassHandsRenderer.getInstance().captureSceneAfterHands();
        }
    }

    public static void compositeHands() {
        Hands h = INSTANCE;
        if (h == null || !h.enable || !h.isEligible()) return;
        ShaderHandsOverlayRenderer overlay = ShaderHandsOverlayRenderer.getInstance();
        try {
            if (h.checkCondition() && h.opacityZalivki.get() > 0.0) {
                overlay.renderSilentEffect(h.resolveFillColor(), 0,
                        (float) (h.opacityZalivki.get() * h.smeshivanie.get()), 0.0F, 1.0F, 0.0F, 0.0F);
            }
            if (h.shouldApply()) {
                int effect = switch (h.depthOf()) {
                    case 3, 4 -> 1;
                    default -> 2;
                };
                float time = (float) (System.nanoTime() / 1_000_000_000.0) * (float) (double) h.speedSheidera.get();
                overlay.renderSilentEffect(h.pickMetric(), effect,
                        (float) (double) h.opacitySheidera.get(), h.widthOf(),
                        h.clampedShaderScale(), time, h.glowSheidera.get().floatValue());
                overlay.renderHandShader(configureHandShader(h));
            }
            if (h.canRun()) {
                GlassHandsRenderer.getInstance().renderGlassEffect();
            }
            if (h.glov.get()) {
                overlay.renderSilentEffect(h.resolvePath(), 4, 1.0F, 0.0F,
                        h.marginOf(), 0.0F, h.findMetric());
            }
            if (h.obvodka.get()) {
                overlay.renderOutline(new int[]{h.resolveStep()}, true, h.score(),
                        false, 0.0F, false, 0.0F, 2.0F);
            }
            if (h.accepts() && h.shleif.get()) {
                HandShadowTrailRenderer.getInstance().render();
            }
        } finally {
            overlay.finishComposite();
        }
    }

    @EventInit
    public void onAttack(AttackEvent event) {
        if (enable && shouldApply() && shleifPriUdare.get()) {
            HandShaderRenderer.getInstance().pulseAttack();
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        frameTimestamp = System.nanoTime();
    }

    @EventInit
    public void onHandsRender(GlassHandsRenderEvent event) {
        if (!enable || !isEligible()) return;
        if (event.getPhase() == GlassHandsRenderEvent.Phase.PRE) captureBeforeHands();
        else captureAfterHands();
    }

    @EventInit
    public void onHandsComposite(HandShadowRenderEvent event) {
        if (!enable || event.getPhase() != HandShadowRenderEvent.Phase.POST) return;
        compositeHands();
    }

    @Override
    public void onDisable() {
        ShaderHandsOverlayRenderer.getInstance().deactivate();
        HandShadowTrailRenderer.getInstance().setEnabled(false);
        GlassHandsRenderer.getInstance().setEnabled(false);
        HandShaderRenderer.getInstance().setEnabled(false);
        RelevantHandFireRenderer.getInstance().setEnabled(false);
        super.onDisable();
    }

    public boolean shouldApply() { return mode.is("Шейдер") || isReady(); }
    public boolean isReady() { return mode.is("Шейдер + Зеркало"); }
    public boolean canRun() { return mode.is("Зеркало") || isReady(); }
    public boolean checkCondition() { return mode.is("Заливка"); }
    public boolean matches() { return mode.is("Nothing"); }
    public boolean isEligible() { return enable && (!matches() || glov.get() || obvodka.get()); }
    public boolean accepts() { return glov.get() && shleif.get(); }
    public boolean isEmpty() { return accepts() && modeTrail.is("Энергия"); }
    public boolean supports() { return accepts() && modeTrail.is("Ленты"); }
    public boolean isFinished() { return accepts() && modeTrail.is("Обычный"); }
    public boolean isBlocked() { return autoColorPodOption.get(); }
    public boolean isRunning() { return shouldApply() || isBlocked(); }

    public int depthOf() {
        if (styleSheidera.is("Галактика")) return 5;
        if (styleSheidera.is("Ледяной кристалл")) return 6;
        if (styleSheidera.is("Плазма") || styleSheidera.is("HandShader")) return 3;
        if (styleSheidera.is("Аврора") || styleSheidera.is("Туманность")) return 1;
        if (styleSheidera.is("Водоворот") || styleSheidera.is("Космос")) return 2;
        return !styleSheidera.is("Пламя") && !styleSheidera.is("Homie") ? 0 : 4;
    }

    public int resolveItem() {
        int index = (int) Math.round(kachestvoSheidera.get());
        return index == 1 ? 3 : (index == 3 ? 8 : 5);
    }

    public float clampedShaderScale() {
        double min = resolveSlot();
        double max = resolveScaleMax();
        return (float) Math.max(min, Math.min(max, shaderScale.get()));
    }

    private float resolveSlot() {
        return switch (depthOf()) {
            case 0 -> 1.0F;
            case 1 -> 4.0F;
            case 3 -> 3.5F;
            case 4 -> 1.5F;
            case 5, 6 -> 0.5F;
            default -> 0.2F;
        };
    }

    private float resolveScaleMax() {
        return switch (depthOf()) {
            case 0 -> 2.0F;
            case 4 -> 3.0F;
            case 5, 6 -> 4.0F;
            default -> 5.0F;
        };
    }

    public float resolvePass() {
        if (matches()) return 4;
        return checkCondition() ? 0 : (mode.is("Шейдер") ? 1 : (mode.is("Зеркало") ? 2 : 3));
    }

    public float weigh() { return shouldApply() ? 2.0F : (isBlocked() ? 1.0F : 0.0F); }
    public int resolveTask() { return supports() ? 2 : (isEmpty() ? 1 : 0); }

    public float factorOf() {
        long time = System.nanoTime();
        if (frameTimestamp == 0L) frameTimestamp = time;
        return (float) ((time - frameTimestamp) * 1.0E-9 % 3600.0);
    }

    public int radiusOf() { return autoColorPod.get() ? themeMain() : colorZalivki.getRGBAWithAlpha(); }
    public int pickMetric() { return interpolate(autoColorPod.get() ? themeMain() : colorSheidera.getRGBAWithAlpha(), 0); }
    public int indexOf() {
        return autoColorPod.get()
                ? interpolate(vtoroiColor.get() ? themeMainTwo() : themeMain(), 1)
                : interpolate(vtoroiColor.get() ? colorSheideraOption.getRGBAWithAlpha() : colorSheidera.getRGBAWithAlpha(), 1);
    }
    public int resolvePath() { return interpolate(autoColorPod.get() ? themeMain() : colorGlova.getRGBAWithAlpha(), 2); }
    public int sizeOf() { return interpolate(autoColorPod.get() ? themeMainTwo() : colorGlovaOption.getRGBAWithAlpha(), 3); }
    public int resolveStep() {
        if (autoColorPodOption.get()) return resolveItemColor();
        return autoColorPod.get() ? themeMain() : colorObvodki.getRGBAWithAlpha();
    }
    public int distanceTo() { return themeMain(); }

    private int resolveFillColor() {
        if (raduzhnaya.get()) {
            float hue = (System.currentTimeMillis() % 3000L) / 3000.0F;
            float scale = scaleRadugi.get().floatValue();
            return Color.HSBtoRGB((hue * scale) % 1.0F, 1.0F, 1.0F) | 0xFF000000;
        }
        return radiusOf();
    }

    private int resolveItemColor() {
        if (mc.player == null) return 0xFFFFFFFF;
        ItemStack stack = mc.player.getMainHandStack();
        if (stack.isEmpty()) stack = mc.player.getOffHandStack();
        if (stack.isEmpty()) return 0xFFE6E6E6;
        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        if (path.contains("diamond")) return 0xFF55DDE0;
        if (path.contains("netherite")) return 0xFF5B4A67;
        if (path.contains("gold")) return 0xFFFFD45A;
        if (path.contains("iron")) return 0xFFD8DEE8;
        if (path.contains("emerald")) return 0xFF35D06F;
        if (path.contains("redstone")) return 0xFFE23B3B;
        if (path.contains("lapis")) return 0xFF3156D4;
        return 0xFFE6E6E6;
    }

    private static int themeMain() { return Renderer2D.ColorUtil.getClientColor() | 0xFF000000; }
    private static int themeMainTwo() { return Renderer2D.ColorUtil.getClientColor2() | 0xFF000000; }

    private int interpolate(int argb, int slot) {
        long now = System.nanoTime();
        long last = smoothedTimes[slot];
        smoothedTimes[slot] = now;
        org.joml.Vector4f vec = smoothedVecs[slot];
        if (vec == null) {
            smoothedVecs[slot] = new org.joml.Vector4f(
                    ((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F,
                    (argb & 0xFF) / 255.0F, ((argb >>> 24) & 0xFF) / 255.0F);
            return argb;
        }
        org.joml.Vector4f target = new org.joml.Vector4f(
                ((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F,
                (argb & 0xFF) / 255.0F, ((argb >>> 24) & 0xFF) / 255.0F);
        if (vec.equals(target)) return argb;
        float dt = Math.max(0.0F, Math.min(0.1F, (float) (now - last) / 1.0E9F));
        vec.lerp(target, 1.0F - (float) Math.exp(-dt * 7.0F));
        return (Math.round(vec.w * 255.0F) << 24) | (Math.round(vec.x * 255.0F) << 16)
                | (Math.round(vec.y * 255.0F) << 8) | Math.round(vec.z * 255.0F);
    }

    public float sum() { return smeshivanie.get().floatValue(); }
    public float interpolate() { return iskazhenieZerkala.get().floatValue(); }
    public float estimate() { return strengthRazmytiya.get().floatValue(); }
    public float evaluate() { return speedRadugi.get().floatValue(); }
    public float stepMetric() { return scaleRadugi.get().floatValue(); }
    public float deltaOf() { return opacityZalivki.get().floatValue(); }
    public boolean isVisible() { return sohranitTeni.get(); }
    public float fetchMetric() { return strengthTenei.get().floatValue(); }
    public float widthOf() { return speedSheidera.get().floatValue(); }
    public float count() { return clampedShaderScale(); }
    public float calculate() { return glowSheidera.get().floatValue(); }
    public boolean isSelected() { return zvezdy.get(); }
    public float derive() { return opacitySheidera.get().floatValue(); }
    public boolean isAvailable() { return sohranitTeniSheidera.get(); }
    public float sample() { return strengthTeneiSheidera.get().floatValue(); }
    public boolean hasTarget() { return glov.get(); }
    public float findMetric() { return blur.get().floatValue(); }
    public float getMetric() { return brightness.get().floatValue(); }
    public float marginOf() { return vnutrenneeGlow.get().floatValue(); }
    public boolean isInside() { return obvodka.get(); }
    public float score() { return thicknessObvodki.get().floatValue(); }
    public float angleTo() { return lengthEnergii.get().floatValue(); }
    public float resolveRule() { return brightnessEnergii.get().floatValue(); }
    public float limitOf() { return dvizhenieEnergii.get().floatValue(); }
    public float heightOf() { return pulseEnergii.get().floatValue(); }
    public float scaleOf() { return shleifZaKameroi.get().floatValue(); }
    public float clamp() { return lengthLent.get().floatValue(); }
    public float rank() { return widthLent.get().floatValue(); }
    public float resolveEntry() { return brightnessLent.get().floatValue(); }
    public float resolveNode() { return strengthLentZa.get().floatValue(); }
    public float average() { return podemLent.get().floatValue(); }
    public float alphaOf() { return izgibLent.get().floatValue(); }
    public float readMetric() { return speedVoln.get().floatValue(); }
    public boolean isValid() { return shleifPriEde.get(); }
    public boolean verifyState() { return shleifPriUdare.get(); }
    public float measure() { return speedZatuhaniya.get().floatValue(); }
    public float offsetOf() { return podem.get().floatValue(); }
    public float resolveBound() { return kachanie.get().floatValue(); }
    public float compute() { return shleifOtKamery.get().floatValue(); }
    public float rateOf() { return turbulentnost.get().floatValue(); }
    public float nextMetric() { return mertsanie.get().floatValue(); }
    public float prevMetric() { return widthPereliva.get().floatValue(); }
    public boolean isHovered() { return raduzhnaya.get(); }

    private static GlassHandsRenderer configureGlass(Hands h) {
        GlassHandsRenderer r = GlassHandsRenderer.getInstance();
        r.setEnabled(true);
        r.setBlurRadius(h.isReady() ? h.strengthRazmytiya.get().floatValue() / 18.0F : h.strengthRazmytiya.get().floatValue());
        r.setBlurIterations(Math.max(1, Math.min(4, (int) Math.ceil(h.strengthRazmytiya.get().floatValue() / 16.0F))));
        r.setSaturation(1.0F);
        r.setReflect(true);
        r.setSilentMirror(h.isReady());
        r.setTintColor(h.resolveFillColor());
        r.setTintIntensity(h.smeshivanie.get().floatValue() * 0.5F);
        r.setEdgeGlowIntensity(0.0F);
        return r;
    }

    private static HandShaderRenderer configureHandShader(Hands h) {
        HandShaderRenderer r = HandShaderRenderer.getInstance();
        r.setEnabled(true);
        r.setIntensity(h.glowSheidera.get().floatValue());
        r.setRadius(0.35F);
        r.setSpeed(h.speedSheidera.get().floatValue());
        r.setFlameHeight(h.clampedShaderScale());
        r.setTrailFade(0.9F);
        r.setTrailSoftness(2.5F);
        r.setTrailBlurRadius(h.resolveItem() / 5.0F);
        r.setHandFade(0.9F);
        r.setHandSoftness(2.5F);
        r.setHandBlurRadius(0.2F);
        r.setSmoke(h.zvezdy.get() ? 0.8F : 0.0F);
        int c = h.pickMetric();
        r.setColor(((c >> 16) & 0xFF) / 255.0F, ((c >> 8) & 0xFF) / 255.0F, (c & 0xFF) / 255.0F, 1.0F);
        return r;
    }

    private static HandShadowTrailRenderer configureTrail(Hands h) {
        HandShadowTrailRenderer r = HandShadowTrailRenderer.getInstance();
        r.setEnabled(true);
        r.setShadowColor(h.resolvePath());
        r.setShadowOpacity(0.42F);
        r.setShadowSoftness(1.35F + h.findMetric() * 0.08F);
        r.setTrailDecay(h.isFinished() ? Math.max(0.0F, Math.min(1.0F, 1.0F - h.measure())) : 0.90F);
        r.setTrailIntensity(h.isEmpty() ? h.resolveRule() : 0.72F);
        r.setBlurIterations(Math.max(1, Math.min(6, h.resolveItem())));
        r.setItemBlurAmount(0.0F);
        r.setFireShape(h.clamp(), 0.55F, 0.0F, h.resolveEntry(), 0.12F, 0.0F, 0.0F);
        r.setFireFlags(true, false, false);
        return r;
    }
}