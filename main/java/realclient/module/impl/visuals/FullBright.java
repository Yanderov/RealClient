package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import realclient.event.EventInit;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.render.EventRender3D;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * Порт FullBright из Dimasik.
 *
 * Режим «Обычный»: гамма плавно доводится до заданной яркости (gamma override в
 * LightmapTextureManagerMixin подхватывает {@link #gammaValue()}).
 * Режим «Адаптивный»: яркость вычисляется по свету блоков/неба на позиции глаз,
 * отдельно осветляются тёмные углы через packed-light override
 * ({@link #calculateVec(int, Vec3d)} / {@link #calculatePos(int, BlockPos)}) и
 * перестраивается область вокруг игрока при смене уровня света.
 *
 * По умолчанию включён «Адаптивный» режим (как в оригинале второй пункт списка;
 * здесь он первый, чтобы сохранённый индекс конфига не уезжал).
 */
@IModule(name = "FullBright", description = "Плавно осветляет тёмные места и сохраняет атмосферу мира", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public class FullBright extends Module {
    public final ModeSetting mode = new ModeSetting("Режим", "Обычный", "Обычный", "Адаптивный");
    public final SliderSetting brightness = (SliderSetting) new SliderSetting("Яркость", 1.0, 0.0, 1.0, 0.05)
            .hidden(() -> !mode.is("Обычный"));

    private float value;
    private long timestamp;
    private volatile Vec3d vec;
    private volatile int count;
    private Vec3d vec3;
    private int total;
    private long elapsedMs;

    public FullBright() {
        addSettings(new Setting[]{mode, brightness});
    }

    /** Гамма для LightmapTextureManagerMixin (только режим «Обычный»). */
    public float gammaValue() {
        if (!enable || !mode.is("Обычный") || mc.player == null) {
            return -1.0F;
        }
        return value * 0.96F;
    }

    public boolean isActive() {
        return enable && vec != null && count > 0;
    }

    public int calculateVec(int packedLight, Vec3d pos) {
        Vec3d center = vec;
        int radius = count;
        return center != null && radius > 0 ? measureVec(packedLight, pos.x, pos.y, pos.z, center, radius) : packedLight;
    }

    public int calculatePos(int packedLight, BlockPos pos) {
        Vec3d center = vec;
        int radius = count;
        return center != null && radius > 0
                ? measureVec(packedLight, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, center, radius)
                : packedLight;
    }

    private static int measureVec(int packedLight, double x, double y, double z, Vec3d center, int radius) {
        int blockLight = (packedLight >> 4) & 0xF;
        if (blockLight >= radius) {
            return packedLight;
        }
        double dx = x - center.x;
        double dy = y - center.y;
        double dz = z - center.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int height = MathHelper.clamp((int) Math.floor(radius - dist + 0.5), 0, 15);
        return height <= blockLight ? packedLight : (packedLight & 0xF) | (height << 4);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = MathHelper.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private float calculateAdaptive() {
        BlockPos pos = BlockPos.ofFloored(mc.player.getEyePos());
        float blockLight = mc.world.getLightLevel(LightType.BLOCK, pos) / 15.0F;
        float skyLight = mc.world.getLightLevel(LightType.SKY, pos) / 15.0F;
        // Mojang getSkyDarken(): 0 днём .. 1 в полночь. В Yarn прямого геттера нет —
        // берём время суток из DimensionType как меру дневного света.
        double dayTime = mc.world.getTimeOfDay() % 24000L / 24000.0;
        float darken = MathHelper.clamp((float) (0.5F + Math.cos(dayTime * Math.PI * 2.0) * 0.5F), 0.0F, 1.0F);
        float factor = Math.max(blockLight, skyLight * (1.0F - darken));
        float ratio = 1.0F - smoothstep(0.08F, 0.76F, factor);
        boolean covered = !mc.world.isSkyVisible(pos) && mc.world.getLightLevel(LightType.SKY, pos) < 15;
        float dist = ratio * (covered ? 1.0F : 0.68F);
        return MathHelper.clamp(dist, 0.0F, 1.0F);
    }

    private void refresh(float target) {
        long time = System.nanoTime();
        float dt = timestamp == 0L ? 0.016666668F : MathHelper.clamp((float) (time - timestamp) / 1.0E9F, 0.0F, 0.1F);
        timestamp = time;
        float scale = target > value ? 3.4F : 1.55F;
        float offset = 1.0F - (float) Math.exp(-scale * dt);
        value = value + (target - value) * offset;
        if (Math.abs(target - value) < 0.001F) {
            value = target;
        }
    }

    private void resetSmoothed() {
        value = 0.0F;
        timestamp = 0L;
    }

    private void clearAdaptive() {
        Vec3d oldCenter = vec3;
        int oldRadius = total;
        vec = null;
        count = 0;
        vec3 = null;
        total = 0;
        elapsedMs = 0L;
        if (oldCenter != null && oldRadius > 0) {
            handleVec(oldCenter, oldCenter, oldRadius);
        }
    }

    private void handleVec(Vec3d from, Vec3d to, int radius) {
        if (to != null && radius > 0 && mc.worldRenderer != null) {
            int size = radius + 2;
            Vec3d prev = from == null ? to : from;
            mc.worldRenderer.scheduleChunkRenders(
                    (int) Math.floor(Math.min(prev.x, to.x)) - size,
                    (int) Math.floor(Math.min(prev.y, to.y)) - size,
                    (int) Math.floor(Math.min(prev.z, to.z)) - size,
                    (int) Math.floor(Math.max(prev.x, to.x)) + size,
                    (int) Math.floor(Math.max(prev.y, to.y)) + size,
                    (int) Math.floor(Math.max(prev.z, to.z)) + size);
        }
    }

    private void updateAdaptive(float tickDelta) {
        if (!enable || mc.player == null || mc.world == null) {
            clearAdaptive();
            return;
        }
        if (!mode.is("Адаптивный")) {
            clearAdaptive();
            return;
        }
        refresh(calculateAdaptive());
        Vec3d eye = mc.player.getEyePos();
        int radius = MathHelper.clamp(Math.round(value * 15.0F), 0, 15);
        vec = eye;
        count = radius;
        long time = System.nanoTime();
        boolean moved = vec3 == null || eye.squaredDistanceTo(vec3) >= 0.01;
        boolean changed = radius != total;
        if (vec3 == null || (moved || changed) && time - elapsedMs >= 50_000_000L) {
            handleVec(vec3, eye, Math.max(total, radius));
            vec3 = eye;
            total = radius;
            elapsedMs = time;
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        if (mc.player == null || mc.world == null) {
            clearAdaptive();
            resetSmoothed();
            return;
        }
        if (!enable || !mode.is("Обычный")) {
            resetSmoothed();
        } else {
            refresh(brightness.get().floatValue());
        }
        // Адаптивная часть обновляется в рендере (нужен tickDelta для позиции глаз);
        // здесь только сбрасываем состояние при выключении/смене режима.
        if (!enable) {
            clearAdaptive();
        }
    }

    @EventInit
    public void onRender3D(EventRender3D event) {
        updateAdaptive(event.getTickDelta());
        if (enable && mode.is("Обычный") && mc.worldRenderer != null) {
            // Гамма применяется миксином каждый кадр; релоад не нужен.
        }
    }

    @EventInit
    public void onPacket(EventPacket event) {
        if (event.isReceive() && event.getPacket() instanceof PlayerPositionLookS2CPacket) {
            clearAdaptive();
            resetSmoothed();
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        resetSmoothed();
        clearAdaptive();
    }

    @Override
    public void onDisable() {
        clearAdaptive();
        resetSmoothed();
        super.onDisable();
    }
}
