package realclient.module.impl.combat.aura.rotations;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector2f;
import realclient.module.impl.combat.aura.Angle;
import realclient.module.impl.combat.aura.impl.RotateConstructor;
import realclient.module.impl.combat.aura.util.SensitivityGcd;

/**
 * Dimasik "Neuro" rotation (AttackAuraRotationModeState + MlNeuroAimStore) ported to the
 * RotateConstructor contract. The trained model is loaded from
 * {@code <gameDir>/dimasik/ml/neuro_aim.bin} if present, else from the classpath resource
 * {@code assets/realclient/ml/neuro_aim.bin}. Without the model file this rotation falls
 * back to the Smooth (Плавная) quantised step so the aura still works.
 */
public final class NeuroAngle extends RotateConstructor {
    private final Post post;

    public NeuroAngle() {
        super("Neuro");
        this.post = new Post(() -> {
            MinecraftClient c = MinecraftClient.getInstance();
            if (c == null || c.player == null) return null;
            Entity target = null;
            // target is supplied via limitAngleChange entity arg through ThreadLocal below
            return NeuroAngle.CURRENT.get();
        });
    }

    private static final ThreadLocal<LivingEntity> CURRENT = new ThreadLocal<>();

    public NeuroAngle(Supplier<LivingEntity> targetSupplier) {
        super("Neuro");
        this.post = new Post(() -> {
            LivingEntity fromCurrent = CURRENT.get();
            if (fromCurrent != null) {
                return fromCurrent;
            }
            return targetSupplier == null ? null : targetSupplier.get();
        });
    }

    public NeuroAngle(Supplier<LivingEntity> targetSupplier, Supplier<Post.ColorSpec> specSupplier) {
        super("Neuro");
        this.post = new Post(() -> {
            LivingEntity fromCurrent = CURRENT.get();
            if (fromCurrent != null) {
                return fromCurrent;
            }
            return targetSupplier == null ? null : targetSupplier.get();
        }, specSupplier);
    }

    public static void tickModel() {
        Model.tick();
        History.getInstance().onTick();
    }

    public static void resetState() {
        if (CURRENT.get() != null) {
            CURRENT.remove();
        }
    }

    @Override
    public Angle limitAngleChange(Angle currentAngle, Angle targetAngle, Vec3d ignored, Entity entity) {
        float curYaw = currentAngle.getYaw();
        float curPitch = currentAngle.getPitch();
        float tgtYaw = targetAngle.getYaw();
        float tgtPitch = targetAngle.getPitch();
        if (entity instanceof LivingEntity living) {
            CURRENT.set(living);
        } else {
            CURRENT.remove();
        }
        Vector2f in = new Vector2f(curYaw, curPitch);
        Vector2f want = new Vector2f(tgtYaw, tgtPitch);
        Vector2f out;
        try {
            out = post.resolveVector2f(in, want);
        } catch (Throwable t) {
            out = want;
        }
        if (out == null || !Float.isFinite(out.x) || !Float.isFinite(out.y)) {
            out = want;
        }
        if ((out.x == in.x && out.y == in.y) || (out.x == want.x && out.y == want.y)) {
            // Model not loaded / no target yet: source returns cur unchanged; use the
            // GCD-stepped плавная step so the aura still tracks the target.
            out = smoothStep(in, want);
        }
        return new Angle(out.x, MathHelper.clamp(out.y, -90.0F, 90.0F));
    }

    @Override
    public Vec3d randomValue() {
        return Vec3d.ZERO;
    }

    private static Vector2f smoothStep(Vector2f cur, Vector2f tgt) {
        MinecraftClient c = MinecraftClient.getInstance();
        double sens = c != null && c.options != null ? c.options.getMouseSensitivity().getValue() : 0.5D;
        float factor = (float) sens * 0.6F + 0.2F;
        float step = Math.max(1.0E-4F, factor * factor * factor * 8.0F * 0.15F);
        float yawDelta = MathHelper.wrapDegrees(tgt.x - cur.x);
        float pitchDelta = tgt.y - cur.y;
        float yaw = cur.x + Math.round(yawDelta / step) * step;
        float pitch = MathHelper.clamp(cur.y + Math.round(pitchDelta / step) * step, -90.0F, 90.0F);
        return new Vector2f(yaw, pitch);
    }

    /** Local replacement for Dimasik NetworkHandlerContext: reads sent yaw history from the client player packet stream via tick sampling. */
    static final class History {
        private static final History INSTANCE = new History();
        static History getInstance() { return INSTANCE; }
        private long tickCount;
        private float lastYaw;
        private float lastPitch;
        private float prevYaw;
        private float prevPitch;
        private final double[] doubles = new double[64];
        private final int[] ints = new int[64];
        private Object obj;
        private Object object;
        private boolean seeded;

        void onTick() {
            MinecraftClient c = MinecraftClient.getInstance();
            if (c == null || c.player == null) { seeded = false; return; }
            tickCount++;
            if (!seeded || obj != c.player || object != c.world) {
                obj = c.player; object = c.world; seeded = true;
                Arrays.fill(ints, Integer.MIN_VALUE); Arrays.fill(doubles, 0.0);
                lastYaw = c.player.getYaw(); prevYaw = lastYaw;
                lastPitch = c.player.getPitch(); prevPitch = lastPitch;
                return;
            }
            float yaw = c.player.getYaw(); float pitch = c.player.getPitch();
            double dyaw = MathHelper.wrapDegrees(yaw - lastYaw);
            int idx = (int) Math.floorMod(tickCount, 64);
            if (Math.abs(dyaw) <= 90.0 && Double.isFinite(dyaw)) {
                if (ints[idx] == (int) tickCount) doubles[idx] += dyaw; else { ints[idx] = (int) tickCount; doubles[idx] = dyaw; }
            }
            prevYaw = lastYaw; prevPitch = lastPitch; lastYaw = yaw; lastPitch = pitch;
        }

        double calculate(Object o, Object w, int index) {
            if (o != null && w != null && o == obj && w == object) {
                int size = Math.floorMod(index, 64);
                return ints[size] == index ? doubles[size] : 0.0;
            }
            return 0.0;
        }

        int readCount() { return (int) Math.min(tickCount, Integer.MAX_VALUE); }
        float readValue() { return lastYaw; }
        float getProgress() { return lastPitch; }
        float getOffset() { return lastYaw; }
        float getStrength() { return prevYaw; }
        float getSmooth() { return lastPitch; }
        float getWeight() { return prevPitch; }

        boolean hasFreshRotation(int tick) {
            return seeded && Math.abs(tick - tickCount) <= 1;
        }
    }



    static final class Model {
    public static final int COUNT = 40;
    private static final Object OBJ = new Object();
    private static volatile Model instance;
    private static volatile String text = "";
    private static volatile String label = "";
    private static CompletableFuture<Void> completableFuture;
    public final int count;
    public final int total;
    public final int ticks;
    public final int delay;
    public final int interval;
    public final int duration;
    public final int elapsed;
    public final float value;
    public final float progress;
    public final float smooth;
    private final double[] doubles;
    private final double[] currentDoubles;
    private final float[] floats;
    private final float[] currentFloats;
    private final float[] lastFloats;
    private final float[] activeFloats;
    private final float[] pendingFloats;
    private final float[][] floatsArray;
    private final float[][] arrays;
    private final float[][] currentArrays;
    private final float[][] lastArrays;
    private final float[] cachedFloats;
    private final float[] defaultFloats;
    private final float[] targetFloats;
    private final float[] primaryFloats;
    private final float[] floatsCurrent;
    private final float[] floatsLast;
    private final float[] secondaryFloats;
    private final float[] fallbackFloats;
    private final float[] customFloats;
    private final float[] localFloats;
    private final float[] sharedFloats;

    private int calculateRandomGenerator(int index, double delta, RandomGenerator randomGenerator) {
        if (index != 0 && delta > 0.0 && Double.isFinite(delta)) {
            boolean flag = index <= this.interval;
            int size = flag ? index - 1 : index - 1 - this.interval;
            double alpha = Math.log(this.doubles[size]);
            double scale = Math.log(this.doubles[size + 1]);
            double offset = randomGenerator.nextDouble();
            double factor = 0.0;
            int width = this.elapsed - 1;
            int height = index * this.elapsed;

            for (int i = 0; i < this.elapsed; i++) {
                factor += this.floats[height + i];
                if (offset < factor) {
                    width = i;
                    break;
                }
            }

            double ratio = (scale - alpha) / this.elapsed;
            double dist = Math.exp(alpha + width * ratio);
            double coord = Math.exp(alpha + (width + 1) * ratio);
            long time = (long)Math.ceil(dist / delta);
            long otherTime = (long)Math.floor(coord / delta);
            long nextTime;
            if (time <= otherTime) {
                nextTime = time + (long)Math.floor(randomGenerator.nextDouble() * (otherTime - time + 1L));
            } else {
                time = (long)Math.ceil(this.doubles[size] / delta);
                otherTime = (long)Math.floor(this.doubles[size + 1] / delta);
                if (time <= otherTime) {
                    nextTime = time + (long)Math.floor(randomGenerator.nextDouble() * (otherTime - time + 1L));
                } else {
                    double amount = Math.exp(alpha + (scale - alpha) * randomGenerator.nextDouble());
                    nextTime = randomGenerator.nextDouble() < amount / delta ? 1L : 0L;
                }
            }

            int color = (int)Math.min(nextTime, 2147483647L);
            return flag ? color : -color;
        } else {
            return 0;
        }
    }

    public static Model resolveModel(Path path) throws IOException {
        return new Model(Files.readAllBytes(path));
    }

    private int calculateRandomGenerator(float[] otherFloats, float delta, float alpha, RandomGenerator randomGenerator, double[] otherDoubles, int[] ints) {
        this.execute(otherFloats, delta, alpha, otherDoubles, ints);
        return this.calculateRandomGenerator(otherDoubles, randomGenerator);
    }

    private static double calculate(double delta) {
        double alpha = (delta + 180.0) % 360.0;
        return alpha < 0.0 ? alpha + 180.0 : alpha - 180.0;
    }

    public static String findText() {
        Model mlNeuroAimStore = instance;
        if (mlNeuroAimStore != null) {
            return "Нейро-модель активна: " + text + " (h=" + mlNeuroAimStore.total + "x" + mlNeuroAimStore.ticks + ")";
        } else {
            return label.isEmpty() ? "Нейро-модель ещё не загружена" : "Ошибка нейро-модели: " + label;
        }
    }

    private void execute(float[] otherFloats, float delta, float alpha, double[] otherDoubles, int[] ints) {
        double scale = otherFloats[0];

        for (int i = 1; i < this.duration; i++) {
            if (otherFloats[i] > scale) {
                scale = otherFloats[i];
            }
        }

        double offset = 0.0;

        for (int j = 0; j < this.duration; j++) {
            double factor = Math.exp(otherFloats[j] - scale);
            otherDoubles[j] = factor;
            offset += factor;
        }

        double ratio = otherDoubles[0] / offset;
        int index = this.duration - 1;
        double dist = Math.abs(delta - 1.0F) > 1.0E-4F ? 1.0 / delta : 1.0;
        double coord = Double.NEGATIVE_INFINITY;

        for (int k = 1; k < this.duration; k++) {
            double amount = otherFloats[k] * dist;
            if (amount > coord) {
                coord = amount;
            }
        }

        double weight = 0.0;

        for (int idx = 1; idx < this.duration; idx++) {
            double x = Math.exp(otherFloats[idx] * dist - coord);
            otherDoubles[idx] = x;
            weight += x;
        }

        if (weight > 0.0) {
            double y = 1.0 / weight;

            for (int step = 1; step < this.duration; step++) {
                otherDoubles[step] *= y;
            }

            if (alpha > 0.0F && alpha < 0.999F) {
                for (int n = 0; n < index; n++) {
                    int size = n + 1;
                    double z = otherDoubles[size];

                    int width;
                    for (width = n - 1; width >= 0 && otherDoubles[ints[width]] < z; width--) {
                        ints[width + 1] = ints[width];
                    }

                    ints[width + 1] = size;
                }

                double otherValue = 0.0;
                int height = 0;

                while (height < index) {
                    otherValue += otherDoubles[ints[height]];
                    height++;
                    if (otherValue >= alpha) {
                        break;
                    }
                }

                for (int m = height; m < index; m++) {
                    otherDoubles[ints[m]] = 0.0;
                }

                if (otherValue > 0.0) {
                    double nextValue = (1.0 - ratio) / otherValue;

                    for (int row = 0; row < height; row++) {
                        otherDoubles[ints[row]] = otherDoubles[ints[row]] * nextValue;
                    }
                }
            } else {
                double prevValue = 1.0 - ratio;

                for (int col = 1; col < this.duration; col++) {
                    otherDoubles[col] *= prevValue;
                }
            }
        } else {
            for (int color = 1; color < this.duration; color++) {
                otherDoubles[color] = 0.0;
            }
        }

        otherDoubles[0] = ratio;
    }

    private static void refresh(float[] otherFloats, int index, float[] nextFloats, float[] prevFloats, float[] curFloats, int size) {
        for (int i = 0; i < size; i++) {
            float delta = prevFloats[i];
            int width = i * index;

            for (int j = 0; j < index; j++) {
                delta += nextFloats[width + j] * otherFloats[j];
            }

            curFloats[i] = delta;
        }
    }

    public static synchronized void update() {
        if (instance == null && completableFuture != null && completableFuture.isDone()) {
            completableFuture = null;
        }
    }

    public static Path resolvePath() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("dimasik").resolve("ml").resolve("neuro_aim.bin");
    }

    public void handleState(Model.State state) {
        refresh(state.floatsOuter, this.total, this.targetFloats, this.primaryFloats, state.trackedFloats, this.total);
        handle(state.trackedFloats, this.total);
        refresh(state.trackedFloats, this.total, this.floatsCurrent, this.floatsLast, state.recentFloats, this.duration);
    }

    private int calculateRandomGenerator(double[] otherDoubles, RandomGenerator randomGenerator) {
        double delta = randomGenerator.nextDouble();
        double alpha = 0.0;

        for (int i = 0; i < this.duration; i++) {
            alpha += otherDoubles[i];
            if (delta < alpha) {
                return i;
            }
        }

        return this.duration - 1;
    }

    public float[] parse(
        float[] otherFloats,
        float[] nextFloats,
        double delta,
        double alpha,
        double scale,
        float offset,
        float factor,
        float ratio,
        float dist,
        float coord,
        float amount,
        float weight,
        float x,
        boolean flag,
        int index,
        double y,
        double z,
        double otherValue,
        double nextValue,
        double prevValue,
        double curValue,
        double tmpValue,
        double altValue,
        double subValue,
        double srcValue,
        double dstValue,
        double minValue,
        double maxValue
    ) {
        if (offset <= 1.0E-6F
            && ratio <= 1.0E-6F
            && amount <= 1.0E-6F
            && subValue <= 1.0E-6
            && srcValue <= 1.0E-6
            && dstValue <= 1.0E-6
            && Math.abs(maxValue) <= 1.0E-6
            && index < 1) {
            return otherFloats;
        }

        System.arraycopy(otherFloats, 0, nextFloats, 0, this.duration);
        double oldValue = Math.abs(delta);
        double newValue = Math.abs(scale);
        double firstValue = Math.max(x, 1.0);
        double secondValue = newValue / Math.max(firstValue * 0.42, 4.5);
        double thirdValue = 1.0 / (1.0 + secondValue * secondValue);
        double extraValue = (oldValue - alpha * 1.15) / Math.max(alpha * 0.65, 5.0);
        if (extraValue < -12.0) {
            extraValue = -12.0;
        } else if (extraValue > 12.0) {
            extraValue = 12.0;
        }

        double innerValue = 1.0 / (1.0 + Math.exp(-extraValue));
        double outerValue = 1.0 - innerValue;
        double localValue = Math.min(alpha * curValue, 18.0);
        if (outerValue > 1.0E-4 && ratio > 1.0E-6F) {
            double cachedValue = alpha * 1.18;
            double activeValue = Math.max(alpha, 7.0);
            double targetValue = outerValue * ratio * thirdValue;

            for (int i = 1; i < this.duration; i++) {
                double resultValue = Math.abs(calculate(delta - this.currentDoubles[i]));
                if (resultValue > cachedValue) {
                    double entryValue = Math.min((resultValue - cachedValue) / activeValue, 2.0);
                    nextFloats[i] -= (float)(targetValue * entryValue);
                }
            }
        }

        if (offset > 1.0E-6F && innerValue > 1.0E-4) {
            double itemValue = Math.max(10.0, Math.min(oldValue * nextValue, newValue * otherValue + z));
            double valValue = oldValue + alpha * 1.05;
            double elemValue = Math.max(alpha, 12.0);
            double rawValue = Math.sqrt(2.0 * Math.max(weight, 1.5) * Math.max(oldValue + alpha * 0.8, 1.0));
            double baseValue = (double)offset * factor;
            double mainValue = offset * 1.05;
            double leftValue = 0.15 + 0.85 * thirdValue;
            double rightValue = (double)offset * dist * thirdValue;
            double topValue = (double)offset * coord;
            boolean active = dist > 1.0E-6F;
            boolean enabled = coord > 1.0E-6F;

            for (int j = 1; j < this.duration; j++) {
                double bottomValue = this.currentDoubles[j];
                double startValue = Math.abs(bottomValue);
                double endValue = Math.abs(calculate(delta - bottomValue));
                double frontValue = (oldValue - endValue) / itemValue;
                double backValue = 0.0;
                if (frontValue > 0.0) {
                    backValue += baseValue * Math.min(frontValue, y);
                } else if (frontValue < 0.0) {
                    double nearValue = bottomValue * scale > 0.0 && startValue < newValue ? leftValue : 1.0;
                    backValue -= mainValue * nearValue * Math.min(-frontValue, 2.0);
                }

                if (active && startValue > valValue) {
                    backValue -= rightValue * Math.min((startValue - valValue) / elemValue, 2.0);
                }

                if (enabled && startValue > rawValue) {
                    backValue -= topValue * Math.min((startValue - rawValue) / 12.0, 2.0);
                }

                nextFloats[j] += (float)(innerValue * backValue);
            }

            if (!flag && oldValue > alpha * 1.45) {
                nextFloats[0] -= (float)(innerValue * offset * Math.min(1.2, (oldValue - alpha * 1.45) / 22.0));
            }
        }

        if (dstValue > 1.0E-6 && outerValue > 1.0E-4) {
            double farValue = outerValue * dstValue;

            for (int k = 1; k < this.duration; k++) {
                double hiValue = Math.abs(this.currentDoubles[k]);
                if (hiValue > minValue) {
                    nextFloats[k] -= (float)(farValue * Math.min((hiValue - minValue) / 4.5, 2.5));
                }
            }
        }

        if (amount > 1.0E-6F) {
            double loValue = Math.max(firstValue * 0.34, 3.5) + 0.25 * Math.min(newValue, firstValue);
            double deltaValue = amount;

            for (int idx = 0; idx < this.duration; idx++) {
                double scaledValue = Math.abs(this.currentDoubles[idx] - scale);
                double clampedValue = scaledValue / loValue - 0.64;
                if (clampedValue > 0.0) {
                    nextFloats[idx] -= (float)(deltaValue * Math.pow(clampedValue, 1.4));
                }
            }
        }

        if (subValue > 1.0E-6 && tmpValue > 1.0) {
            double sortedValue = altValue > 1.0 && newValue < 4.5 ? Math.min(tmpValue, altValue) : tmpValue;
            double filteredValue = Math.max(sortedValue * 0.26, 3.5);
            double mappedValue = subValue * 3.0;

            for (int step = 0; step < this.duration; step++) {
                double parsedValue = Math.abs(this.currentDoubles[step] - scale);
                if (parsedValue > sortedValue) {
                    nextFloats[step] -= (float)(mappedValue * Math.pow((parsedValue - sortedValue) / filteredValue, 1.6));
                }
            }
        }

        if (srcValue > 1.0E-6) {
            double savedValue = Math.max(firstValue * 0.11, 2.2);
            double loadedValue = srcValue * 4.0;

            for (int n = 1; n < this.duration; n++) {
                double pendingValue = Math.abs(this.currentDoubles[n]);
                if (pendingValue > firstValue) {
                    nextFloats[n] -= (float)(loadedValue * Math.pow((pendingValue - firstValue) / savedValue, 1.6));
                }
            }
        }

        if (flag && newValue < 3.0 && (oldValue <= localValue || index < 1 && oldValue <= prevValue)) {
            double priorValue = otherFloats[1];
            double lastValue = nextFloats[1];

            for (int m = 2; m < this.duration; m++) {
                if (otherFloats[m] > priorValue) {
                    priorValue = otherFloats[m];
                }

                if (nextFloats[m] > lastValue) {
                    lastValue = nextFloats[m];
                }
            }

            double upperValue = 0.0;
            double lowerValue = 0.0;

            for (int row = 1; row < this.duration; row++) {
                upperValue += Math.exp(otherFloats[row] - priorValue);
                lowerValue += Math.exp(nextFloats[row] - lastValue);
            }

            double auxValue = lastValue + Math.log(lowerValue + 1.0E-30) - (priorValue + Math.log(upperValue + 1.0E-30));
            double spareValue = 1.0 - newValue / 3.0;
            nextFloats[0] = (float)(nextFloats[0] + spareValue * (otherFloats[0] + auxValue - nextFloats[0]));
        }

        if (Math.abs(maxValue) > 1.0E-6) {
            nextFloats[0] += (float)maxValue;
        }

        if (index >= 1 && oldValue > localValue && innerValue > 1.0E-4) {
            double fallbackValue = Math.min(1.0, (oldValue - localValue) / 14.0);
            double alphaValue = index == 1 ? 1.4 : Math.min(14.0, 3.2 * index);
            nextFloats[0] -= (float)(innerValue * alphaValue * fallbackValue);
            if (index >= 2 && oldValue > prevValue) {
                double betaValue = innerValue * Math.min(8.0, 1.8 * (index - 1)) * fallbackValue;
                double gammaValue = delta >= 0.0 ? 1.0 : -1.0;
                double omegaValue = innerValue * thirdValue * Math.min(8.5, 2.6 * (index - 1)) * fallbackValue;

                for (int col = 1; col < this.duration; col++) {
                    double otherNextValue = this.currentDoubles[col];
                    double otherPrevValue = Math.abs(otherNextValue);
                    if (otherPrevValue < 2.0) {
                        nextFloats[col] -= (float)(betaValue * (1.0 - otherPrevValue / 2.0));
                    }

                    if (otherNextValue * gammaValue < 0.0) {
                        nextFloats[col] -= (float)(omegaValue * Math.min(1.0, otherPrevValue / 6.0));
                    }
                }
            }
        }

        return nextFloats;
    }

    public static String resolveText() {
        boolean flag = isValid();
        Model mlNeuroAimStore = instance;
        return flag && mlNeuroAimStore != null
            ? "Нейро-модель загружена (" + text + ", h=" + mlNeuroAimStore.total + "x" + mlNeuroAimStore.ticks + ")"
            : "Не удалось загрузить нейро-модель: " + label;
    }

    private static boolean isValid() {
        synchronized (OBJ) {
            Path path = null;
            String otherText = "";

            try {
                path = resolvePath();
                if (Files.isRegularFile(path)) {
                    Model mlNeuroAimStore = resolveModel(path);
                    text = path.getFileName().toString() + " (локальная)";
                    label = "";
                    instance = mlNeuroAimStore;
                    return true;
                }
            } catch (Exception ex) {
                String nextText = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                otherText = (path != null ? path.getFileName() + ": " : "") + nextText;
                label = (path != null ? path + ": " : "") + nextText;
            }

            try (InputStream stream = Model.class.getClassLoader().getResourceAsStream("assets/realclient/ml/neuro_aim.bin")) {
                if (stream != null) {
                    Model otherMlNeuroAimStore = readModel(stream);
                    text = otherText.isEmpty() ? "встроенная" : "встроенная (локальная отклонена: " + otherText + ")";
                    label = "";
                    instance = otherMlNeuroAimStore;
                    return true;
                } else {
                    label = otherText.isEmpty()
                        ? "отсутствует ресурс assets/realclient/ml/neuro_aim.bin"
                        : otherText + "; отсутствует ресурс assets/dimasik/ml/neuro_aim.bin";
                    return false;
                }
            } catch (Exception err) {
                String prevText = err.getMessage() == null ? err.getClass().getSimpleName() : err.getMessage();
                label = otherText.isEmpty() ? prevText : otherText + "; встроенная: " + prevText;
                return false;
            }
        }
    }

    private static void handle(float[] otherFloats, int index) {
        for (int i = 0; i < index; i++) {
            otherFloats[i] *= measure(otherFloats[i]);
        }
    }

    public void parseState(
        float[] otherFloats,
        Model.State state,
        float delta,
        float alpha,
        float scale,
        float offset,
        double factor,
        double ratio,
        double dist,
        double coord,
        double amount,
        double weight,
        double x,
        double y,
        float z,
        float otherValue,
        float nextValue,
        float prevValue,
        float curValue,
        float tmpValue,
        float altValue,
        float subValue,
        float srcValue,
        float dstValue,
        float minValue,
        double maxValue,
        double oldValue,
        double newValue,
        double firstValue,
        double secondValue,
        double thirdValue,
        double extraValue,
        double innerValue,
        double outerValue,
        double localValue,
        double cachedValue,
        double activeValue,
        double targetValue,
        double resultValue,
        double entryValue,
        int index,
        int size,
        double itemValue,
        double valValue,
        double elemValue,
        double rawValue,
        double baseValue,
        double mainValue,
        int width,
        double leftValue,
        int height,
        double rightValue,
        float topValue,
        float bottomValue,
        float startValue,
        boolean flag,
        int color,
        int slot,
        int limit,
        double endValue,
        RandomGenerator randomGenerator,
        int[] ints
    ) {
        this.processState(otherFloats, state);
        this.handleState(state);
        float[] nextFloats = this.parse(
            state.recentFloats,
            state.floatsTarget,
            ratio,
            amount,
            x,
            z,
            nextValue,
            prevValue,
            curValue,
            tmpValue,
            altValue,
            srcValue,
            dstValue,
            flag,
            color,
            maxValue,
            oldValue,
            newValue,
            firstValue,
            secondValue,
            thirdValue,
            extraValue,
            innerValue,
            outerValue,
            localValue,
            0.0,
            0.0,
            resultValue
        );
        nextFloats = this.resolveResult(nextFloats, state.floatsTarget, leftValue, height, factor, slot, rightValue, topValue, bottomValue, startValue);
        this.execute(nextFloats, delta, scale, state.lastDoubles, state.ints);
        double frontValue = Math.abs(factor);
        int len;
        if (frontValue > itemValue) {
            len = !(mainValue >= 0.999) && !(randomGenerator.nextDouble() < mainValue) ? 1 : size;
        } else if (frontValue > amount * 1.05) {
            len = !(baseValue >= 0.999) && !(randomGenerator.nextDouble() < baseValue) ? 1 : index;
        } else {
            len = 1;
        }

        int step;
        if (len <= 1) {
            step = this.calculateRandomGenerator(state.lastDoubles, randomGenerator);
        } else {
            double backValue = Math.abs(dist);
            double nearValue = backValue + amount * 0.55;
            double farValue = Math.abs(x);
            int code = 0;
            double hiValue = Double.POSITIVE_INFINITY;

            for (int i = 0; i < len; i++) {
                int mask = this.calculateRandomGenerator(state.lastDoubles, randomGenerator);
                double loValue = this.currentDoubles[mask];
                double deltaValue = Math.abs(calculate(dist - loValue));
                double scaledValue = Math.max(0.0, Math.abs(loValue) - nearValue);
                double clampedValue = 0.0;
                if (rawValue > 0.0 && farValue > 3.5 && loValue * x < 0.0) {
                    clampedValue = rawValue * Math.min(1.0, farValue / 12.0) * Math.min(1.0, Math.abs(loValue) / 8.0);
                }

                double sortedValue = deltaValue + valValue * Math.abs(loValue - x) + elemValue * scaledValue + clampedValue;
                if (sortedValue < hiValue) {
                    hiValue = sortedValue;
                    code = mask;
                }
            }

            step = code;
        }

        this.handleState(state, step);
        double filteredValue = Math.abs(this.currentDoubles[step]);
        double mappedValue = 1.0 - filteredValue / Math.max(targetValue, 4.0);
        double parsedValue = cachedValue * (mappedValue < 0.0 ? 0.0 : Math.min(mappedValue, 1.0));
        float[] prevFloats = this.parse(
            state.initialFloats,
            state.floatsTarget,
            coord,
            weight,
            y,
            otherValue,
            0.45F,
            otherValue * 0.3F,
            0.0F,
            0.0F,
            subValue,
            srcValue * 0.5F,
            minValue,
            true,
            limit,
            1.0,
            14.0,
            1.1,
            0.7,
            35.0,
            1.35,
            14.0,
            12.0,
            0.1,
            0.15,
            parsedValue,
            activeValue,
            entryValue
        );
        int otherCount;
        if (width > 1 && !(Math.abs(coord) <= weight * 1.15)) {
            this.execute(prevFloats, alpha, offset, state.lastDoubles, state.ints);
            double savedValue = Math.abs(coord);
            double loadedValue = savedValue + weight * 0.55;
            double pendingValue = Math.abs(y);
            int nextCount = 0;
            double priorValue = Double.POSITIVE_INFINITY;

            for (int j = 0; j < width; j++) {
                int prevCount = this.calculateRandomGenerator(state.lastDoubles, randomGenerator);
                double lastValue = this.currentDoubles[prevCount];
                double upperValue = Math.abs(coord - lastValue);
                double lowerValue = Math.max(0.0, Math.abs(lastValue) - loadedValue);
                double auxValue = 0.0;
                if (rawValue > 0.0 && pendingValue > 2.5 && lastValue * y < 0.0) {
                    auxValue = rawValue * 0.6 * Math.min(1.0, pendingValue / 8.0) * Math.min(1.0, Math.abs(lastValue) / 6.0);
                }

                double spareValue = upperValue + 0.3 * Math.abs(lastValue - y) + 0.4 * lowerValue + auxValue;
                if (spareValue < priorValue) {
                    priorValue = spareValue;
                    nextCount = prevCount;
                }
            }

            otherCount = nextCount;
        } else {
            otherCount = this.calculateRandomGenerator(prevFloats, alpha, offset, randomGenerator, state.lastDoubles, state.ints);
        }

        ints[0] = this.calculateRandomGenerator(step, endValue, randomGenerator);
        ints[1] = this.calculateRandomGenerator(otherCount, endValue, randomGenerator);
    }

    private Model(byte[] bytes) throws IOException {
        if (bytes.length < 48) {
            throw new IOException("truncated header");
        }

        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (buffer.getInt() != 1296646478) {
            throw new IOException("bad magic");
        }

        int index = buffer.getInt();
        if (index != 1) {
            throw new IOException("unsupported version " + index);
        }

        this.count = buffer.getInt();
        this.total = buffer.getInt();
        this.ticks = buffer.getInt();
        this.delay = buffer.getInt();
        this.interval = buffer.getInt();
        this.elapsed = buffer.getInt();
        int size = buffer.getInt();
        this.value = buffer.getFloat();
        this.progress = buffer.getFloat();
        this.smooth = buffer.getFloat();
        if (this.count == 40 && this.total > 0 && this.ticks > 0 && this.delay > 0 && this.interval > 0 && this.elapsed > 0 && size >= 0) {
            this.duration = this.interval * 2 + 1;
            this.doubles = new double[this.interval + 1];

            for (int i = 0; i < this.doubles.length; i++) {
                this.doubles[i] = buffer.getFloat();
            }

            this.currentDoubles = new double[this.duration];

            for (int j = 0; j < this.interval; j++) {
                double delta = Math.sqrt(this.doubles[j] * this.doubles[j + 1]);
                this.currentDoubles[1 + j] = delta;
                this.currentDoubles[1 + this.interval + j] = -delta;
            }

            this.floats = findResult(buffer, this.duration * this.elapsed);
            float[] otherFloats = findResult(buffer, size * this.count);
            int[] ints = new int[size];

            for (int k = 0; k < size; k++) {
                ints[k] = buffer.getInt();
            }

            float[] nextFloats = findResult(buffer, size * this.duration);
            float[] prevFloats = findResult(buffer, size * this.duration);
            this.currentFloats = buildResult(buffer, this.total * this.count);
            this.lastFloats = buildResult(buffer, this.total);
            this.activeFloats = buildResult(buffer, this.total);
            this.pendingFloats = buildResult(buffer, this.total);
            this.floatsArray = new float[this.ticks][];
            this.arrays = new float[this.ticks][];
            this.currentArrays = new float[this.ticks][];
            this.lastArrays = new float[this.ticks][];

            for (int idx = 0; idx < this.ticks; idx++) {
                this.floatsArray[idx] = buildResult(buffer, 3 * this.total * this.total);
                this.arrays[idx] = buildResult(buffer, 3 * this.total * this.total);
                this.currentArrays[idx] = buildResult(buffer, 3 * this.total);
                this.lastArrays[idx] = buildResult(buffer, 3 * this.total);
            }

            this.cachedFloats = buildResult(buffer, this.total);
            this.defaultFloats = buildResult(buffer, this.total);
            this.targetFloats = buildResult(buffer, this.total * this.total);
            this.primaryFloats = buildResult(buffer, this.total);
            this.floatsCurrent = buildResult(buffer, this.duration * this.total);
            this.floatsLast = buildResult(buffer, this.duration);
            this.secondaryFloats = buildResult(buffer, this.duration * this.delay);
            this.fallbackFloats = buildResult(buffer, this.total * (this.total + this.delay));
            this.customFloats = buildResult(buffer, this.total);
            this.localFloats = buildResult(buffer, this.duration * this.total);
            this.sharedFloats = buildResult(buffer, this.duration);
            if (size > 0) {
                this.apply(size, otherFloats, ints, nextFloats, prevFloats);
            }
        } else {
            throw new IOException("invalid dimensions");
        }
    }

    private static float[] findResult(ByteBuffer buffer, int index) throws IOException {
        if (buffer.remaining() < index * 4L) {
            throw new IOException("unexpected eof f32");
        }

        float[] otherFloats = new float[index];

        for (int i = 0; i < index; i++) {
            otherFloats[i] = buffer.getFloat();
        }

        return otherFloats;
    }

    public static synchronized boolean isReady() {
        return instance == null && completableFuture != null && completableFuture.isDone();
    }

    public void handleState(Model.State state, int index) {
        System.arraycopy(state.floatsOuter, 0, state.storedFloats, 0, this.total);
        System.arraycopy(this.secondaryFloats, index * this.delay, state.storedFloats, this.total, this.delay);
        refresh(state.storedFloats, this.total + this.delay, this.fallbackFloats, this.customFloats, state.trackedFloats, this.total);
        handle(state.trackedFloats, this.total);
        refresh(state.trackedFloats, this.total, this.localFloats, this.sharedFloats, state.initialFloats, this.duration);
    }

    private static void process(float[] otherFloats, float[] nextFloats, float[] prevFloats, int index) {
        double delta = 0.0;

        for (int i = 0; i < index; i++) {
            delta += otherFloats[i];
        }

        delta /= index;
        double alpha = 0.0;

        for (int j = 0; j < index; j++) {
            double scale = otherFloats[j] - delta;
            alpha += scale * scale;
        }

        float offset = (float)(1.0 / Math.sqrt(alpha / index + 1.0E-5));

        for (int k = 0; k < index; k++) {
            otherFloats[k] = (float)((otherFloats[k] - delta) * offset) * nextFloats[k] + prevFloats[k];
        }
    }

    private static float measure(float delta) {
        if (delta >= 0.0F) {
            return (float)(1.0 / (1.0 + Math.exp(-delta)));
        }

        double alpha = Math.exp(delta);
        return (float)(alpha / (1.0 + alpha));
    }

    public static synchronized void tick() {
        if (instance == null) {
            if (completableFuture == null || completableFuture.isDone()) {
                completableFuture = CompletableFuture.runAsync(Model::isValid);
            }
        }
    }

    private void apply(int index, float[] otherFloats, int[] ints, float[] nextFloats, float[] prevFloats) throws IOException {
        Model.State state = new Model.State(this);
        float[] curFloats = new float[this.count];
        float delta = 0.0F;

        for (int i = 0; i < index; i++) {
            System.arraycopy(otherFloats, i * this.count, curFloats, 0, this.count);
            this.processState(curFloats, state);
            this.handleState(state);
            int size = i * this.duration;

            for (int j = 0; j < this.duration; j++) {
                float alpha = Math.abs(state.recentFloats[j] - nextFloats[size + j]);
                if (alpha > delta) {
                    delta = alpha;
                }
            }

            this.handleState(state, ints[i]);

            for (int k = 0; k < this.duration; k++) {
                float scale = Math.abs(state.initialFloats[k] - prevFloats[size + k]);
                if (scale > delta) {
                    delta = scale;
                }
            }
        }

        if (!Float.isFinite(delta) || delta > 0.002F) {
            throw new IOException("reference parity mismatch " + delta);
        }
    }

    public static Model computeModel() {
        Model mlNeuroAimStore = instance;
        if (mlNeuroAimStore == null) {
            tick();
        }

        return mlNeuroAimStore;
    }

    private float[] resolveResult(float[] otherFloats, float[] nextFloats, double delta, int index, double alpha, int size, double scale, float offset, float factor, float ratio) {
        double dist = Math.abs(delta);
        if (!(factor <= 1.0E-6F) && !(dist <= offset)) {
            if (otherFloats != nextFloats) {
                System.arraycopy(otherFloats, 0, nextFloats, 0, this.duration);
            }

            double coord = Math.min((dist - offset) / 110.0, 2.5);
            double amount = delta > 0.0 ? 1.0 : -1.0;
            double weight = factor;
            if (index == 0 && alpha * amount > 0.0 && size >= 1) {
                int width = Math.min(size, 4);

                for (int i = 0; i < width; i++) {
                    weight *= 0.4;
                }
            }

            for (int j = 1; j < this.duration; j++) {
                double x = this.currentDoubles[j];
                if (x * amount > 0.0) {
                    nextFloats[j] -= (float)(weight * coord * Math.min(Math.abs(x) / 10.0, 3.0));
                } else if (index != 0 && ratio > 1.0E-6F && x * index > 0.0 && Math.abs(x) <= 28.0) {
                    nextFloats[j] += (float)(ratio * coord * Math.min(Math.abs(x) / 14.0, 1.5));
                }
            }

            if (index != 0) {
                nextFloats[0] -= (float)(1.2 * coord);
            }

            return nextFloats;
        } else if (index != 0 && ratio > 1.0E-6F && dist >= scale) {
            if (otherFloats != nextFloats) {
                System.arraycopy(otherFloats, 0, nextFloats, 0, this.duration);
            }

            for (int k = 1; k < this.duration; k++) {
                double y = this.currentDoubles[k];
                if (y * index > 0.0 && Math.abs(y) <= 28.0) {
                    nextFloats[k] += (float)(1.5 * Math.min(Math.abs(y) / 14.0, 1.5));
                }
            }

            nextFloats[0] -= 1.2F;
            return nextFloats;
        } else {
            return otherFloats;
        }
    }

    private static float[] buildResult(ByteBuffer buffer, int index) throws IOException {
        if (buffer.remaining() < index * 2L) {
            throw new IOException("unexpected eof f16");
        }

        float[] otherFloats = new float[index];

        for (int i = 0; i < index; i++) {
            otherFloats[i] = Float.float16ToFloat(buffer.getShort());
        }

        return otherFloats;
    }

    public void processState(float[] otherFloats, Model.State state) {
        refresh(otherFloats, this.count, this.currentFloats, this.lastFloats, state.nextFloats, this.total);
        process(state.nextFloats, this.activeFloats, this.pendingFloats, this.total);
        handle(state.nextFloats, this.total);
        float[] nextFloats = state.nextFloats;
        int index = this.total;
        int size = index * 2;

        for (int i = 0; i < this.ticks; i++) {
            float[] prevFloats = state.nextArrays[i];
            refresh(nextFloats, index, this.floatsArray[i], this.currentArrays[i], state.prevFloats, 3 * index);
            refresh(prevFloats, index, this.arrays[i], this.lastArrays[i], state.floatsInner, 3 * index);

            for (int j = 0; j < index; j++) {
                float delta = measure(state.prevFloats[j] + state.floatsInner[j]);
                float alpha = measure(state.prevFloats[index + j] + state.floatsInner[index + j]);
                float scale = (float)Math.tanh(state.prevFloats[size + j] + delta * state.floatsInner[size + j]);
                prevFloats[j] = (1.0F - alpha) * scale + alpha * prevFloats[j];
            }

            nextFloats = prevFloats;
        }

        System.arraycopy(nextFloats, 0, state.floatsOuter, 0, index);
        process(state.floatsOuter, this.cachedFloats, this.defaultFloats, index);
    }

    public static Model readModel(InputStream stream) throws IOException {
        return new Model(stream.readAllBytes());
    }

    public static final class State {
        final float[][] nextArrays;
        final float[] nextFloats;
        final float[] prevFloats;
        final float[] floatsInner;
        final float[] floatsOuter;
        final float[] trackedFloats;
        final float[] storedFloats;
        public final float[] recentFloats;
        public final float[] initialFloats;
        final float[] floatsTarget;
        final double[] lastDoubles;
        final int[] ints;

        public State(Model mlNeuroAimStore) {
            this.nextArrays = new float[mlNeuroAimStore.ticks][mlNeuroAimStore.total];
            this.nextFloats = new float[mlNeuroAimStore.total];
            this.prevFloats = new float[3 * mlNeuroAimStore.total];
            this.floatsInner = new float[3 * mlNeuroAimStore.total];
            this.floatsOuter = new float[mlNeuroAimStore.total];
            this.trackedFloats = new float[mlNeuroAimStore.total];
            this.storedFloats = new float[mlNeuroAimStore.total + mlNeuroAimStore.delay];
            this.recentFloats = new float[mlNeuroAimStore.duration];
            this.initialFloats = new float[mlNeuroAimStore.duration];
            this.floatsTarget = new float[mlNeuroAimStore.duration];
            this.lastDoubles = new double[mlNeuroAimStore.duration];
            this.ints = new int[mlNeuroAimStore.duration - 1];
        }

        public void draw() {
            for (float[] otherFloats : this.nextArrays) {
                Arrays.fill(otherFloats, 0.0F);
            }
        }
    }
    }



    public static final class Post {
    private static final double AMOUNT = Math.log1p(40.0);
    private static final double AMOUNT_VALUE = Math.log1p(40.0);
    private static final double AMOUNT_STATE = Math.log1p(60.0);
    public static final Post.ColorSpec COLOR_SPEC = new Post.ColorSpec(
        0.96F,
        1.01F,
        1.02F,
        0.99F,
        0.992F,
        0.0F,
        0.09F,
        0.8F,
        0.6F,
        0.2F,
        0.14F,
        0.075F,
        9.5F,
        43.5F,
        14.8F,
        true,
        0.0,
        18.0,
        55.0,
        45.0,
        0.95F,
        1.3F,
        1.2,
        15.5,
        1.14,
        0.7,
        21.0,
        1.26,
        24.0,
        19.5,
        0.45,
        0.55,
        0.77F,
        0.7,
        1.25,
        14.0,
        1.05,
        0.74F,
        0.9F,
        0.55,
        2,
        3,
        40.0,
        0.38,
        0.5,
        9.0,
        0.55,
        0.45,
        0.8,
        0.4,
        0.2
    );
    public static final Post.ColorSpec COLOR_SPEC_VALUE = new Post.ColorSpec(
        0.98F,
        1.0F,
        1.01F,
        0.99F,
        0.992F,
        0.0F,
        0.1F,
        0.8F,
        0.68F,
        0.2F,
        0.14F,
        0.075F,
        9.5F,
        46.5F,
        15.0F,
        true,
        0.14,
        18.0,
        55.0,
        45.0,
        1.15F,
        1.5F,
        1.2,
        15.5,
        1.14,
        0.7,
        21.0,
        1.26,
        24.0,
        19.5,
        0.45,
        0.55,
        0.77F,
        0.8,
        1.25,
        14.0,
        0.95,
        0.74F,
        0.9F,
        0.65,
        2,
        3,
        32.0,
        0.34,
        0.48,
        8.0,
        0.6,
        0.75,
        0.92,
        0.25,
        0.0
    );
    public static final Post.ColorSpec COLOR_SPEC_STATE = new Post.ColorSpec(
        1.0F,
        0.99F,
        1.0F,
        0.99F,
        0.992F,
        0.1F,
        0.12F,
        0.8F,
        0.75F,
        0.2F,
        0.14F,
        0.075F,
        9.5F,
        50.0F,
        15.5F,
        true,
        0.18,
        18.0,
        55.0,
        45.0,
        1.4F,
        1.7F,
        1.2,
        15.5,
        1.14,
        0.7,
        21.0,
        1.26,
        24.0,
        19.5,
        0.45,
        0.55,
        0.77F,
        0.75,
        1.25,
        14.0,
        0.8,
        0.74F,
        0.9F,
        0.75,
        3,
        4,
        30.0,
        0.28,
        0.42,
        6.5,
        0.65,
        0.9,
        1.0,
        0.15,
        0.0
    );
    private final Supplier<LivingEntity> supplier;
    private final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
    private final Supplier<Post.ColorSpec> currentSupplier;
    private final float[] floats = new float[40];
    private final int[] ints = new int[2];
    private final double[] doubles = new double[60];
    private final Vector2f vec = new Vector2f();
    private Model mlNeuroAimStore;
    private Model.State state;
    private Object obj;
    private Object object;
    private int count = Integer.MIN_VALUE;
    private int total = Integer.MIN_VALUE;
    private boolean enabled;
    private boolean running;
    private boolean visible;
    private boolean dirty;
    private boolean locked;
    private double amount;
    private double progress;
    private double smooth;
    private double strength;
    private double threshold;
    private double margin;
    private double padding;
    private double radius;
    private double speed;
    private double amountCurrent;
    private double amountLast;
    private double rate;
    private double intensity;
    private double opacity;
    private double pitch;
    private double yaw;
    private boolean pending;
    private double angle;
    private double span;
    private double amountInner = 40.0;
    private double amountOuter;
    private float value;
    private float bias;
    private boolean initialized;
    private Object currentObject;
    private Object lastObject;
    private int ticks = Integer.MIN_VALUE;
    private int delay;
    private int interval;
    private int duration;
    private int elapsed;
    private int capacity;
    private int stride;
    private int countCurrent;
    private int countLast;
    private int depth;
    private double gain;
    private int level;
    private double decay;
    private boolean paused;

    Post(Supplier<LivingEntity> otherSupplier) {
        this.supplier = otherSupplier;
        this.currentSupplier = null;
    }

    Post(Supplier<LivingEntity> otherSupplier, Supplier<Post.ColorSpec> specSupplier) {
        this.supplier = otherSupplier;
        this.currentSupplier = specSupplier;
    }

    public void render() {
        Model.update();
        this.update();
        this.obj = null;
        this.object = null;
        this.count = Integer.MIN_VALUE;
        this.total = Integer.MIN_VALUE;
        this.enabled = false;
        this.interval = 0;
    }

    public boolean isVisible() {
        return true;
    }

    public Vector2f resolveVector2f(Vector2f otherVec, Box box, int index, float delta, int width) {
        if (client.player != null && client.world != null && box != null) {
            Model otherMlNeuroAimStore = Model.computeModel();
            if (otherMlNeuroAimStore == null) {
                return new Vector2f(otherVec);
            }

            this.running = false;
            return this.parseVector2f(otherVec, box, index, delta, width, otherMlNeuroAimStore);
        } else {
            this.render();
            return new Vector2f(otherVec);
        }
    }

    private static double estimate(double delta, double alpha, double scale) {
        return delta < alpha ? alpha : Math.min(delta, scale);
    }

    public boolean isValid() {
        Model otherMlNeuroAimStore = Model.computeModel();
        if (otherMlNeuroAimStore != null) {
            this.running = false;
            return true;
        }

        if (!this.running && Model.isReady()) {
            this.running = true;
            net.minecraft.client.MinecraftClient.getInstance().player.sendMessage(net.minecraft.text.Text.literal(Model.findText()), false);
        }

        return false;
    }

    public void tick() {
        this.enabled = true;
    }

    public boolean canRun() {
        return true;
    }

    private static float measure(double delta, double alpha) {
        double scale = delta / alpha;
        double offset = Math.abs(scale);
        return (float)(Math.copySign(Math.log(offset + Math.sqrt(offset * offset + 1.0)), scale) / 3.0);
    }

    private double calculate() {
        double delta = 0.0;

        for (int i = 0; i < 60; i++) {
            delta += this.doubles[i];
        }

        return delta;
    }

    private static double evaluate(double delta) {
        double alpha = (delta + 180.0) % 360.0;
        return alpha < 0.0 ? alpha + 180.0 : alpha - 180.0;
    }

    private void update() {
        if (this.state != null) {
            this.state.draw();
        }

        this.visible = false;
        this.dirty = false;
        this.locked = false;
        this.amount = this.progress = this.smooth = 0.0;
        this.strength = this.threshold = 0.0;
        this.margin = this.padding = 0.0;
        this.radius = this.speed = 0.0;
        this.amountCurrent = this.amountLast = 0.0;
        this.angle = this.span = 0.0;
        this.amountInner = 40.0;
        this.amountOuter = 0.0;
        this.initialized = false;
        this.interval = 0;
        this.duration = 0;
        this.elapsed = 0;
        this.capacity = 0;
        this.stride = 0;
        this.countCurrent = 0;
        this.countLast = 0;
        this.depth = 0;
        this.gain = 0.0;
        this.level = 0;
        this.decay = 0.0;
        this.paused = false;
        this.pending = false;
    }

    private void update(int index, double delta) {
        this.doubles[this.delay] = Double.isFinite(delta) ? delta : 0.0;
        this.delay = (this.delay + 1) % 60;
        this.ticks = index;
    }

    private void update(Object otherObj, Object nextObj, int index) {
        // (history service ported locally)
        History networkHandlerContext = History.getInstance();
        boolean flag = this.currentObject != otherObj || this.lastObject != nextObj || this.ticks == Integer.MIN_VALUE || index <= this.ticks || index - this.ticks - 1 >= 60;
        if (flag) {
            this.delay = 0;

            for (int i = 60; i >= 1; i--) {
                this.doubles[this.delay] = networkHandlerContext != null ? networkHandlerContext.calculate(otherObj, nextObj, index - i) : 0.0;
                this.delay = (this.delay + 1) % 60;
            }

            this.currentObject = otherObj;
            this.lastObject = nextObj;
        } else {
            int width = index - this.ticks - 1;

            for (int j = 0; j < width; j++) {
                this.doubles[this.delay] = networkHandlerContext != null ? networkHandlerContext.calculate(otherObj, nextObj, this.ticks + 1 + j) : 0.0;
                this.delay = (this.delay + 1) % 60;
            }
        }

        this.ticks = index - 1;
    }

    private Vector2f parseVector2f(Vector2f otherVec, Box box, int index, float delta, int width, Model otherMlNeuroAimStore) {
        int height = client.player.age;
        int color = this.total;
        double alpha = this.amountCurrent;
        double scale = this.amountLast;
        boolean flag = this.visible;
        boolean active = this.locked;
        boolean valid = this.obj == client.player && this.object == client.world;
        boolean ready = false;
        if (this.mlNeuroAimStore != otherMlNeuroAimStore) {
            this.mlNeuroAimStore = otherMlNeuroAimStore;
            this.state = new Model.State(otherMlNeuroAimStore);
            this.update();
        }

        if (this.obj != client.player || this.object != client.world || this.count != index) {
            this.update();
            this.obj = client.player;
            this.object = client.world;
            this.count = index;
            this.total = Integer.MIN_VALUE;
        }

        if (height == this.total) {
            return new Vector2f(this.vec);
        }

        if (this.total != Integer.MIN_VALUE && height - this.total != 1) {
            this.update();
        }

        this.update(client.player, client.world, height);
        this.total = height;
        if (this.initialized && (Math.abs(MathHelper.wrapDegrees(otherVec.x - this.value)) > 0.001F || Math.abs(otherVec.y - this.bias) > 0.001F)) {
            this.update();
            ready = true;
        }

        if (!this.visible) {
            boolean found = flag || active;
            if (!ready && valid && found && color != Integer.MIN_VALUE && height - color == 1) {
                this.amountCurrent = alpha;
                this.amountLast = scale;
            } else if (!ready && height > 1) {
                // (history service ported locally)
                History networkHandlerContext = History.getInstance();
                boolean matched = History.getInstance().hasFreshRotation(height);
                if (networkHandlerContext != null && networkHandlerContext.readCount() > 1) {
                    double offset = evaluate(otherVec.x - networkHandlerContext.readValue());
                    double factor = otherVec.y - networkHandlerContext.getProgress();
                    if (Double.isFinite(offset) && Double.isFinite(factor) && (Math.abs(offset) > 0.25 || Math.abs(factor) > 0.25)) {
                        if (!matched && Math.abs(offset) <= 90.0 && Math.abs(factor) <= 60.0) {
                            this.amountCurrent = estimate(offset, -45.0, 45.0);
                            this.amountLast = estimate(factor, -25.0, 25.0);
                            this.update(height, offset);
                        } else {
                            this.amountCurrent = 0.0;
                            this.amountLast = 0.0;
                            this.update(height, 0.0);
                        }

                        this.locked = true;
                        this.value = otherVec.x;
                        this.bias = otherVec.y;
                        this.initialized = true;
                        this.vec.set(otherVec);
                        return new Vector2f(otherVec);
                    }

                    double ratio = matched ? 0.0 : evaluate(networkHandlerContext.getOffset() - networkHandlerContext.getStrength());
                    double dist = matched ? 0.0 : networkHandlerContext.getSmooth() - networkHandlerContext.getWeight();
                    if (Double.isFinite(ratio) && Double.isFinite(dist) && Math.abs(ratio) <= 45.0 && Math.abs(dist) <= 25.0) {
                        this.amountCurrent = ratio;
                        this.amountLast = dist;
                    } else {
                        this.amountCurrent = 0.0;
                        this.amountLast = 0.0;
                    }
                } else {
                    this.amountCurrent = 0.0;
                    this.amountLast = 0.0;
                }
            } else {
                this.amountCurrent = 0.0;
                this.amountLast = 0.0;
            }

            this.locked = true;
        }

        double coord = SensitivityGcd.estimate();
        double weight = coord * 0.15F;
        if (weight > 0.0 && Double.isFinite(weight)) {
            Post.ColorSpec colorSpec = this.currentSupplier != null ? this.currentSupplier.get() : null;
            float x = colorSpec != null ? colorSpec.intent() : otherMlNeuroAimStore.value;
            float y = colorSpec != null ? colorSpec.tempYaw() : otherMlNeuroAimStore.progress;
            float z = colorSpec != null ? colorSpec.tempPitch() : otherMlNeuroAimStore.smooth;
            float otherValue = colorSpec != null ? colorSpec.topPYaw() : 0.99F;
            float nextValue = colorSpec != null ? colorSpec.topPPitch() : 0.992F;
            float prevValue = colorSpec != null ? colorSpec.betaYaw() : 0.0F;
            float curValue = colorSpec != null ? colorSpec.betaPitch() : 0.1F;
            float tmpValue = colorSpec != null ? colorSpec.pull() : 0.8F;
            float altValue = colorSpec != null ? colorSpec.hold() : 0.68F;
            float subValue = colorSpec != null ? colorSpec.overWeight() : 0.2F;
            float srcValue = colorSpec != null ? colorSpec.brakeWeight() : 0.14F;
            float dstValue = colorSpec != null ? colorSpec.smoothA() : 0.075F;
            float minValue = colorSpec != null ? colorSpec.brakeA() : 9.5F;
            float maxValue = colorSpec != null ? colorSpec.maxSpeed() : 46.5F;
            float oldValue = colorSpec != null ? colorSpec.pitchMaxSpeed() : 15.0F;
            boolean allowed = colorSpec == null || colorSpec.keepZero();
            double newValue = colorSpec != null ? colorSpec.yawLeadTicks() : 0.26;
            double firstValue = colorSpec != null ? colorSpec.yawLeadMax() : 18.0;
            double secondValue = colorSpec != null ? colorSpec.backBetaStart() : 55.0;
            double thirdValue = colorSpec != null ? colorSpec.backBetaSpan() : 45.0;
            float extraValue = colorSpec != null ? colorSpec.backBetaFloor() : 1.15F;
            float innerValue = colorSpec != null ? colorSpec.backBetaForced() : 1.5F;
            double outerValue = colorSpec != null ? colorSpec.diffCap() : 1.2;
            double localValue = colorSpec != null ? colorSpec.stepBase() : 15.5;
            double cachedValue = colorSpec != null ? colorSpec.stepApK() : 1.14;
            double activeValue = colorSpec != null ? colorSpec.stepAeK() : 0.7;
            double targetValue = colorSpec != null ? colorSpec.kzMaxErr() : 21.0;
            double resultValue = colorSpec != null ? colorSpec.kzHalfMult() : 1.26;
            double entryValue = colorSpec != null ? colorSpec.cliffDeg() : 24.0;
            double itemValue = colorSpec != null ? colorSpec.onsetDeg() : 19.5;
            double valValue = colorSpec != null ? colorSpec.cliffW() : 0.45;
            double elemValue = colorSpec != null ? colorSpec.vmaxW() : 0.55;
            float rawValue = colorSpec != null ? colorSpec.wakeOnCd() : 0.77F;
            double baseValue = colorSpec != null ? colorSpec.pitchCalm() : 0.95;
            double mainValue = colorSpec != null ? colorSpec.pitchCalmFree() : 1.25;
            double leftValue = colorSpec != null ? colorSpec.pitchCalmFastYaw() : 14.0;
            double rightValue = colorSpec != null ? colorSpec.cdPauseBoost() : 0.95;
            float topValue = colorSpec != null ? colorSpec.cdPauseMaxCd() : 0.74F;
            float bottomValue = colorSpec != null ? colorSpec.atkCdWake() : 0.9F;
            double startValue = colorSpec != null ? colorSpec.atkCdPen() : 0.65;
            int slot = colorSpec != null ? colorSpec.bokMid() : 2;
            int limit = colorSpec != null ? colorSpec.bokFar() : 3;
            double endValue = colorSpec != null ? colorSpec.bokFarDeg() : 32.0;
            double frontValue = colorSpec != null ? colorSpec.bokAccW() : 0.34;
            double backValue = colorSpec != null ? colorSpec.bokOverPen() : 0.48;
            double nearValue = colorSpec != null ? colorSpec.bokRevPen() : 8.0;
            double farValue = colorSpec != null ? colorSpec.pitchPauseK() : 0.6;
            double hiValue = colorSpec != null ? colorSpec.bokProbMid() : 0.75;
            double loValue = colorSpec != null ? colorSpec.bokProbFar() : 0.92;
            double deltaValue = colorSpec != null ? colorSpec.aimBiasFrac() : 0.25;
            double scaledValue = colorSpec != null ? colorSpec.errLagAlpha() : 0.0;
            float clampedValue = dstValue * 0.25F;
            double sortedValue = this.calculateBounds(otherVec.x, box);
            double filteredValue = this.calculate();
            double mappedValue = Double.NaN;
            if (this.interval != 0) {
                this.duration++;
                double parsedValue = Math.abs(sortedValue);
                boolean done = sortedValue * this.interval < 0.0;
                boolean ok = done && filteredValue * -this.interval < 120.0 && parsedValue < 148.0;
                if (parsedValue < 48.0 || done && parsedValue < 92.0 || this.duration > 16 || ok) {
                    this.interval = 0;
                    this.duration = 0;
                }
            }

            if (this.interval == 0 && this.elapsed == 0 && Math.abs(filteredValue) >= 180.0 && sortedValue * filteredValue > 0.0) {
                double savedValue = Math.abs(filteredValue);
                double loadedValue = savedValue >= 315.0 ? 78.0 : (savedValue >= 300.0 ? 105.0 : (savedValue >= 240.0 ? 120.0 : 135.0));
                if (Math.abs(sortedValue) >= loadedValue) {
                    this.interval = filteredValue > 0.0 ? -1 : 1;
                    this.duration = 0;
                }
            }

            if (this.interval != 0) {
                this.elapsed = 0;
            } else {
                double pendingValue = Math.abs(sortedValue);
                if (this.elapsed != 0 && pendingValue < 110.0) {
                    this.elapsed = 0;
                }

                if (this.elapsed == 0 && pendingValue >= 148.0) {
                    if (Math.abs(filteredValue) >= 180.0) {
                        this.elapsed = filteredValue > 0.0 ? -1 : 1;
                    } else if (pendingValue >= 148.0 && Math.abs(this.amountCurrent) >= 6.0) {
                        this.elapsed = this.amountCurrent > 0.0 ? 1 : -1;
                    } else {
                        this.elapsed = sortedValue >= 0.0 ? 1 : -1;
                    }
                }
            }

            int len = this.interval != 0 ? this.interval : this.elapsed;
            if (len != 0 && (sortedValue * len < 0.0 || Math.abs(sortedValue) > 125.0)) {
                mappedValue = len * 125.0;
            }

            this.update(otherVec.x, otherVec.y, box, x, mappedValue);
            this.enabled = false;
            ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();
            float priorValue = prevValue;
            double lastValue = Math.abs(this.rate);
            if (lastValue > secondValue && lastValue > this.opacity * 1.1) {
                double upperValue = Math.min(1.0, (lastValue - secondValue) / thirdValue);
                priorValue = (float)Math.max(priorValue, prevValue + (extraValue - prevValue) * upperValue);
            }

            if (this.interval != 0 && priorValue < innerValue) {
                priorValue = innerValue;
            }

            boolean otherFlag = this.interval == 0 && Math.abs(filteredValue) > 240.0 && sortedValue * filteredValue > 0.0;
            double lowerValue = Math.abs(sortedValue);
            if (this.countCurrent > 0) {
                if (!otherFlag || lowerValue <= Math.max(this.opacity * 1.1, 14.0)) {
                    this.countCurrent = 0;
                }
            } else if (otherFlag && this.capacity >= 2 && lowerValue > Math.max(this.opacity * 1.15, 20.0)) {
                this.countCurrent = 8;
            }

            int step = this.countCurrent > 0 ? Math.max(this.capacity, 4) : this.capacity;
            if (this.countCurrent > 0) {
                this.countCurrent--;
            }

            if (deltaValue > 0.0) {
                if (this.level <= 0) {
                    this.gain = threadLocalRandom.nextDouble(-deltaValue, deltaValue);
                    this.level = threadLocalRandom.nextInt(5, 13);
                } else {
                    this.level--;
                }
            } else {
                this.gain = 0.0;
                this.level = 0;
            }

            double auxValue = this.rate;
            if (scaledValue > 0.0) {
                if (!this.paused) {
                    this.decay = this.rate;
                    this.paused = true;
                } else if (lastValue < 45.0 && this.interval == 0 && this.elapsed == 0) {
                    double spareValue = evaluate(this.decay - this.amountCurrent);
                    auxValue = evaluate((1.0 - scaledValue) * this.rate + scaledValue * spareValue);
                }

                this.decay = this.rate;
            }

            double fallbackValue = this.interval == 0 && this.elapsed == 0 && lastValue > this.opacity * 0.9 && newValue > 0.0
                ? estimate(this.yaw * newValue, -firstValue, firstValue)
                : 0.0;
            double alphaValue = fallbackValue != 0.0 ? evaluate(this.rate + fallbackValue) : this.rate;
            double betaValue = evaluate(auxValue + this.gain * this.opacity + fallbackValue);
            float gammaValue;
            if (this.interval == 0 && lowerValue < 120.0) {
                if (Math.abs(filteredValue) >= 305.0 && sortedValue * filteredValue > 0.0 && lowerValue >= 45.0) {
                    gammaValue = 0.72F;
                } else {
                    gammaValue = 0.0F;
                }
            } else {
                gammaValue = 1.6F;
            }

            float omegaValue = delta;
            boolean nextFlag = allowed && (!(rawValue > 0.0F) || !(omegaValue >= rawValue) || this.pending);
            double otherNextValue = 0.0;
            double otherPrevValue = 0.0;
            if (rightValue > 0.0 && this.pending && omegaValue < topValue && lowerValue < this.opacity * 0.94 && Math.abs(this.amountCurrent) < 7.0) {
                otherNextValue = rightValue;
                otherPrevValue = rightValue * farValue;
            } else if (startValue > 0.0 && omegaValue >= bottomValue) {
                otherNextValue = -startValue * (Math.abs(this.amountCurrent) < 1.0E-4 ? 1.6 : 1.0);
            }

            otherMlNeuroAimStore.parseState(
                this.floats,
                this.state,
                y,
                z,
                otherValue,
                nextValue,
                this.rate,
                alphaValue,
                betaValue,
                this.intensity,
                this.opacity,
                this.pitch,
                this.amountCurrent,
                this.amountLast,
                priorValue,
                curValue,
                tmpValue,
                altValue,
                subValue,
                srcValue,
                dstValue,
                clampedValue,
                minValue,
                maxValue,
                oldValue,
                outerValue,
                localValue,
                cachedValue,
                activeValue,
                targetValue,
                resultValue,
                entryValue,
                itemValue,
                valValue,
                elemValue,
                baseValue,
                mainValue,
                leftValue,
                otherNextValue,
                otherPrevValue,
                slot,
                limit,
                endValue,
                frontValue,
                backValue,
                nearValue,
                hiValue,
                loValue,
                width,
                filteredValue,
                this.interval,
                180.0,
                240.0F,
                gammaValue,
                1.6F,
                nextFlag,
                this.capacity,
                step,
                this.stride,
                weight,
                threadLocalRandom,
                this.ints
            );
            int code = this.ints[0];
            int mask = this.ints[1];
            float otherCurValue = SensitivityGcd.computeTime(code, coord);
            if (Math.abs(otherCurValue) >= 3.5F && this.countLast != 0 && code > 0 == this.countLast > 0 && Math.abs(code - this.countLast) <= 1) {
                int otherCount = threadLocalRandom.nextInt(2, 5) * (threadLocalRandom.nextBoolean() ? 1 : -1);
                int nextCount = code + otherCount;
                if (nextCount == 0 || nextCount > 0 != code > 0 || Math.abs(nextCount - this.countLast) <= 1) {
                    nextCount = code - otherCount;
                }

                code = nextCount;
                otherCurValue = SensitivityGcd.computeTime(code, coord);
            }

            float otherTmpValue = SensitivityGcd.computeTime(mask, coord);
            if (Math.abs(otherTmpValue) >= 1.5F && this.depth != 0 && mask == this.depth) {
                int prevCount = threadLocalRandom.nextInt(1, 3) * (threadLocalRandom.nextBoolean() ? 1 : -1);
                int curCount = mask + prevCount;
                if (curCount == 0 || curCount > 0 != mask > 0) {
                    curCount = mask - prevCount;
                }

                mask = curCount;
                otherTmpValue = SensitivityGcd.computeTime(mask, coord);
            }

            while (otherVec.y + otherTmpValue > 90.0F && mask > 0) {
                mask -= 1;
                otherTmpValue = SensitivityGcd.computeTime(mask, coord);
            }

            while (otherVec.y + otherTmpValue < -90.0F && mask < 0) {
                mask += 1;
                otherTmpValue = SensitivityGcd.computeTime(mask, coord);
            }

            float otherAltValue = otherVec.x + otherCurValue;
            float otherSubValue = MathHelper.clamp(otherVec.y + otherTmpValue, -90.0F, 90.0F);
            if (Float.isFinite(otherAltValue) && Float.isFinite(otherSubValue)) {
                this.amountCurrent = otherCurValue;
                this.amountLast = otherSubValue - otherVec.y;
                this.countLast = code;
                this.depth = mask;
                boolean prevFlag = code == 0;
                double otherSrcValue = Math.max(this.opacity * 1.15, otherFlag ? 22.0 : 40.0);
                if (!prevFlag && lastValue > otherSrcValue) {
                    double otherDstValue = this.rate >= 0.0 ? otherCurValue : -otherCurValue;
                    double otherMinValue = Math.min(3.5, Math.max(1.5, lastValue * 0.025));
                    if (otherDstValue < otherMinValue && (Math.abs(otherCurValue) < 6.0 || otherDstValue <= 0.0)) {
                        prevFlag = true;
                    }
                }

                this.capacity = prevFlag ? Math.min(this.capacity + 1, 16) : 0;
                this.stride = mask == 0 ? Math.min(this.stride + 1, 16) : 0;
                this.update(height, otherCurValue);
                this.value = otherAltValue;
                this.bias = otherSubValue;
                this.initialized = true;
                this.vec.set(otherAltValue, otherSubValue);
                return new Vector2f(this.vec);
            } else {
                this.update();
                this.vec.set(otherVec);
                return new Vector2f(otherVec);
            }
        } else {
            this.vec.set(otherVec);
            return new Vector2f(otherVec);
        }
    }

    private void update(float delta, float alpha, Box box, float scale, double offset) {
        Vec3d otherVec = client.player.getEyePos();
        double factor = (box.minX + box.maxX) * 0.5;
        double ratio = (box.minY + box.maxY) * 0.5;
        double dist = (box.minZ + box.maxZ) * 0.5;
        double coord = factor - otherVec.x;
        double weight = ratio - otherVec.y;
        double x = dist - otherVec.z;
        double y = Math.max(0.1, (box.getLengthX() + box.getLengthZ()) * 0.5);
        double z = Math.max(0.1, box.getLengthY());
        double otherValue = Math.max(Math.hypot(coord, x), 0.05);
        double nextValue = Math.max(0.0, Math.abs(coord) - y * 0.5);
        double prevValue = Math.max(0.0, Math.abs(weight) - z * 0.5);
        double curValue = Math.max(0.0, Math.abs(x) - y * 0.5);
        double tmpValue = Math.sqrt(nextValue * nextValue + prevValue * prevValue + curValue * curValue);
        double altValue = Math.toDegrees(Math.atan2(-coord, x));
        double subValue = -Math.toDegrees(Math.atan2(weight, otherValue));
        double srcValue = -Math.toDegrees(Math.atan2(weight + z * 0.5, otherValue));
        double dstValue = -Math.toDegrees(Math.atan2(weight - z * 0.5, otherValue));
        double minValue = estimate(Math.toDegrees(Math.atan2(y * 0.5, otherValue)), 0.5, 90.0);
        double maxValue = estimate(Math.toDegrees(Math.atan2(z * 0.5, otherValue)), 0.5, 90.0);
        double oldValue = Double.isFinite(offset) ? offset : evaluate(altValue - delta);
        double newValue = subValue - alpha;
        this.rate = oldValue;
        this.intensity = newValue;
        this.opacity = minValue;
        this.pitch = Math.min(maxValue, Math.max(0.5 * Math.abs(dstValue - srcValue), 4.0));
        double firstValue = srcValue - alpha;
        double secondValue = dstValue - alpha;
        double thirdValue = isReady(delta, alpha, coord, weight, x, y, z) ? 1.0 : 0.0;
        this.pending = thirdValue > 0.5;
        boolean flag = this.visible || this.locked;
        double extraValue = flag ? 1.0 : 0.0;
        double innerValue = flag ? this.amountCurrent : 0.0;
        double outerValue = flag ? this.amountLast : 0.0;
        double localValue = Math.abs(innerValue) < 1.0E-6 ? 1.0 : 0.0;
        double cachedValue = Math.abs(outerValue) < 1.0E-6 ? 1.0 : 0.0;
        if (flag) {
            if (localValue > 0.5 && cachedValue > 0.5) {
                this.angle = Math.min(this.angle + 1.0, 40.0);
                this.span = 0.0;
            } else {
                this.span = Math.min(this.span + 1.0, 40.0);
                this.angle = 0.0;
            }
        }

        double activeValue = 0.0;
        double targetValue = 0.0;
        double resultValue = 0.0;
        double entryValue = 0.0;
        double itemValue = 0.0;
        double valValue = 0.0;
        double elemValue = 0.0;
        if (this.visible) {
            double rawValue = coord - this.amount;
            double baseValue = weight - this.progress;
            double mainValue = x - this.smooth;
            if (Math.sqrt(rawValue * rawValue + baseValue * baseValue + mainValue * mainValue) > 2.5) {
                mainValue = 0.0;
                baseValue = 0.0;
                rawValue = 0.0;
            }

            double leftValue = Math.toRadians(delta);
            double rightValue = -Math.sin(leftValue);
            double topValue = Math.cos(leftValue);
            double bottomValue = -Math.cos(leftValue);
            double startValue = -Math.sin(leftValue);
            activeValue = estimate((rawValue * rightValue + mainValue * topValue) / 0.3, -4.0, 4.0);
            targetValue = estimate((rawValue * bottomValue + mainValue * startValue) / 0.3, -4.0, 4.0);
            resultValue = estimate(baseValue / 0.3, -4.0, 4.0);
            entryValue = estimate(evaluate(altValue - this.strength), -60.0, 60.0);
            itemValue = estimate(subValue - this.threshold, -60.0, 60.0);
            valValue = Double.isFinite(offset) ? evaluate(entryValue - innerValue) : evaluate(oldValue - this.margin);
            elemValue = newValue - this.padding;
        }

        this.yaw = entryValue;
        double endValue = this.dirty ? this.radius : 0.0;
        double frontValue = this.dirty ? this.speed : 0.0;
        double backValue = this.dirty ? innerValue - endValue : 0.0;
        double nearValue = this.dirty ? outerValue - frontValue : 0.0;
        if (this.enabled) {
            this.amountInner = 0.0;
        } else if (this.visible) {
            this.amountInner = Math.min(this.amountInner + 1.0, 40.0);
        }

        double farValue = this.amountOuter;
        this.amountOuter = Math.min(this.amountOuter + 1.0, 60.0);
        this.floats[0] = measure(oldValue, 1.0);
        this.floats[1] = measure(oldValue, 8.0);
        this.floats[2] = (float)estimate(oldValue / 45.0, -4.0, 4.0);
        this.floats[3] = measure(newValue, 1.0);
        this.floats[4] = measure(newValue, 8.0);
        this.floats[5] = (float)estimate(newValue / 45.0, -4.0, 4.0);
        this.floats[6] = measure(oldValue / minValue, 1.0);
        this.floats[7] = measure(newValue / maxValue, 1.0);
        this.floats[8] = measure(firstValue, 2.0);
        this.floats[9] = measure(secondValue, 2.0);
        this.floats[10] = (float)thirdValue;
        this.floats[11] = measure(innerValue, 0.5);
        this.floats[12] = measure(innerValue, 5.0);
        this.floats[13] = measure(outerValue, 0.5);
        this.floats[14] = measure(outerValue, 5.0);
        this.floats[15] = measure(endValue, 1.0);
        this.floats[16] = measure(frontValue, 1.0);
        this.floats[17] = measure(backValue, 1.0);
        this.floats[18] = measure(nearValue, 1.0);
        this.floats[19] = (float)extraValue;
        this.floats[20] = (float)localValue;
        this.floats[21] = (float)cachedValue;
        this.floats[22] = (float)(Math.log1p(this.angle) / AMOUNT);
        this.floats[23] = (float)(Math.log1p(this.span) / AMOUNT);
        this.floats[24] = measure(entryValue, 0.5);
        this.floats[25] = measure(itemValue, 0.5);
        this.floats[26] = measure(valValue, 1.0);
        this.floats[27] = measure(elemValue, 1.0);
        this.floats[28] = (float)activeValue;
        this.floats[29] = (float)targetValue;
        this.floats[30] = (float)resultValue;
        this.floats[31] = (float)(Math.log(Math.max(tmpValue, 0.05) + 0.3) / 2.0);
        this.floats[32] = (float)(Math.log(minValue) / 3.0);
        this.floats[33] = (float)estimate(alpha / 90.0, -1.0, 1.0);
        this.floats[34] = client.player.isOnGround() ? 1.0F : 0.0F;
        this.floats[35] = client.player.isSprinting() ? 1.0F : 0.0F;
        this.floats[36] = this.enabled ? 1.0F : 0.0F;
        this.floats[37] = (float)(Math.log1p(this.amountInner) / AMOUNT_VALUE);
        this.floats[38] = (float)(Math.log1p(farValue) / AMOUNT_STATE);
        this.floats[39] = (float)estimate(scale, -1.0, 1.0);
        this.dirty = this.visible;
        this.visible = true;
        this.locked = false;
        this.amount = coord;
        this.progress = weight;
        this.smooth = x;
        this.strength = altValue;
        this.threshold = subValue;
        this.margin = oldValue;
        this.padding = newValue;
        this.radius = innerValue;
        this.speed = outerValue;
    }

    public boolean shouldApply() {
        return Model.computeModel() != null;
    }

    public Vector2f resolveVector2f(Vector2f otherVec, Vector2f nextVec) {
        if (client.player != null && client.world != null) {
            LivingEntity entity = this.supplier != null ? this.supplier.get() : null;
            if (entity != null && entity.isAlive() && !entity.isRemoved() && entity.getEntityWorld() == client.world) {
                Model otherMlNeuroAimStore = Model.computeModel();
                if (otherMlNeuroAimStore == null) {
                    if (!this.running) {
                        this.running = true;
                        net.minecraft.client.MinecraftClient.getInstance().player.sendMessage(net.minecraft.text.Text.literal(Model.findText()), false);
                    }

                    return new Vector2f(otherVec);
                } else {
                    this.running = false;
                    return this.parseVector2f(otherVec, entity.getBoundingBox(), entity.getId(), client.player.getAttackCooldownProgress(0.5F), 1, otherMlNeuroAimStore);
                }
            } else {
                this.render();
                return new Vector2f(otherVec);
            }
        } else {
            this.render();
            return new Vector2f(otherVec);
        }
    }

    private double calculateBounds(float delta, Box box) {
        Vec3d otherVec = client.player.getEyePos();
        double alpha = (box.minX + box.maxX) * 0.5 - otherVec.x;
        double scale = (box.minZ + box.maxZ) * 0.5 - otherVec.z;
        double offset = Math.toDegrees(Math.atan2(-alpha, scale));
        return evaluate(offset - delta);
    }

    private static boolean isReady(double delta, double alpha, double scale, double offset, double factor, double ratio, double dist) {
        double coord = ratio * 0.5;
        double weight = dist * 0.5;
        double x = ratio * 0.5;
        if (Math.abs(scale) <= coord && Math.abs(offset) <= weight && Math.abs(factor) <= x) {
            return true;
        }

        double y = Math.toRadians(delta);
        double z = Math.toRadians(alpha);
        double otherValue = Math.cos(z);
        double nextValue = -Math.sin(y) * otherValue;
        double prevValue = -Math.sin(z);
        double curValue = Math.cos(y) * otherValue;
        double tmpValue = -1.0E18;
        double altValue = 1.0E18;
        if (Math.abs(nextValue) < 1.0E-12) {
            if (Math.abs(scale) > coord) {
                return false;
            }
        } else {
            double subValue = (scale - coord) / nextValue;
            double srcValue = (scale + coord) / nextValue;
            tmpValue = Math.max(tmpValue, Math.min(subValue, srcValue));
            altValue = Math.min(altValue, Math.max(subValue, srcValue));
        }

        if (Math.abs(prevValue) < 1.0E-12) {
            if (Math.abs(offset) > weight) {
                return false;
            }
        } else {
            double dstValue = (offset - weight) / prevValue;
            double minValue = (offset + weight) / prevValue;
            tmpValue = Math.max(tmpValue, Math.min(dstValue, minValue));
            altValue = Math.min(altValue, Math.max(dstValue, minValue));
        }

        if (Math.abs(curValue) < 1.0E-12) {
            if (Math.abs(factor) > x) {
                return false;
            }
        } else {
            double maxValue = (factor - x) / curValue;
            double oldValue = (factor + x) / curValue;
            tmpValue = Math.max(tmpValue, Math.min(maxValue, oldValue));
            altValue = Math.min(altValue, Math.max(maxValue, oldValue));
        }

        return tmpValue <= altValue && altValue >= 0.0 && tmpValue <= 6.0;
    }

    public record ColorSpec(
        float intent,
        float tempYaw,
        float tempPitch,
        float topPYaw,
        float topPPitch,
        float betaYaw,
        float betaPitch,
        float pull,
        float hold,
        float overWeight,
        float brakeWeight,
        float smoothA,
        float brakeA,
        float maxSpeed,
        float pitchMaxSpeed,
        boolean keepZero,
        double yawLeadTicks,
        double yawLeadMax,
        double backBetaStart,
        double backBetaSpan,
        float backBetaFloor,
        float backBetaForced,
        double diffCap,
        double stepBase,
        double stepApK,
        double stepAeK,
        double kzMaxErr,
        double kzHalfMult,
        double cliffDeg,
        double onsetDeg,
        double cliffW,
        double vmaxW,
        float wakeOnCd,
        double pitchCalm,
        double pitchCalmFree,
        double pitchCalmFastYaw,
        double cdPauseBoost,
        float cdPauseMaxCd,
        float atkCdWake,
        double atkCdPen,
        int bokMid,
        int bokFar,
        double bokFarDeg,
        double bokAccW,
        double bokOverPen,
        double bokRevPen,
        double pitchPauseK,
        double bokProbMid,
        double bokProbFar,
        double aimBiasFrac,
        double errLagAlpha
    ) {
    }
    }

}
