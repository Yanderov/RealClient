package realclient.module.impl.world;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPose;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/**
 * Verbatim Yarn port of Dimasik KeyFinderNuzhenFlyState:
 * DESCEND -> TRAVEL -> HOLD/ASCEND void-clip teleport with 9.5 step divisor,
 * 0.001 arrive epsilon, 190-block range, chunk-load wait (delay), landing scan.
 * KeyFinder timers drive it via process() per tick and apply() on teleport packet.
 */
@Environment(EnvType.CLIENT)
public final class KeyFinderNuzhenFlyState {
    private static final KeyFinderNuzhenFlyState INSTANCE = new KeyFinderNuzhenFlyState();
    private double amount = 2.5;
    private int count = 1;
    private int total;
    private int limit = 2;
    private int ticks = 40;
    private int delay = 100;
    private Stage stage = Stage.IDLE;
    private State state = State.NONE;
    private String text = "";
    private Vec3d vec;
    private Vec3d vec3;
    private double factor;
    private double progress;
    private int interval;
    private int duration;
    private int elapsed;
    private long timestamp = Long.MIN_VALUE;
    private boolean enabled;
    private boolean active;
    private boolean running;

    public double getAmountState() {
        return this.progress;
    }

    public boolean isValidPlayer(ClientPlayerEntity player, ClientWorld level, double value, double delta, double alpha) {
        return this.isPlayerValid(player, level, value, delta, alpha, false);
    }

    private boolean isPlayerValid(ClientPlayerEntity player, ClientWorld level, double value, double delta, double alpha, boolean flag) {
        this.state = State.NONE;
        this.text = "";
        if (player == null || level == null) {
            return this.isTextValid("No player or world");
        } else if (!player.getAbilities().allowFlying) {
            return this.isTextValid("/fly required");
        } else {
            double scale = level.getBottomY() - player.getDimensions(EntityPose.STANDING).height() - 0.05;
            if (!(player.getY() - scale > 190.0) && !(delta - scale > 190.0)) {
                processPlayer(player);
                this.vec = player.getEntityPos();
                this.progress = this.vec.y;
                this.vec3 = new Vec3d(value, delta, alpha);
                this.factor = scale;
                this.duration = 0;
                this.elapsed = 0;
                this.total = 0;
                this.enabled = false;
                this.active = flag;
                this.running = false;
                this.interval = calculate(this.vec.y - this.factor) + this.limit;
                this.stage = Stage.DESCEND;
                this.state = State.RUNNING;
                return true;
            } else {
                return this.isTextValid(String.format(Locale.ROOT, "слишком высоко, клип под бедрок работает до Y=%.0f", scale + 190.0));
            }
        }
    }

    public boolean isReady(Object obj) {
        return this.stage != Stage.IDLE
            && this.stage != Stage.WAIT
            && (obj instanceof PlayerMoveC2SPacket || obj instanceof ClientTickEndC2SPacket);
    }

    public Vec3d getVecValue() {
        return this.vec3;
    }

    public State readState() {
        return this.state;
    }

    public void update(double value) {
        this.amount = Math.max(0.1, value);
    }

    private void applyLevel(ClientWorld level) {
        double value = this.vec3.x - this.vec.x;
        double delta = this.vec3.z - this.vec.z;
        double alpha = Math.sqrt(value * value + delta * delta);
        if (alpha < 0.001) {
            this.stage = this.active ? Stage.HOLD : Stage.ASCEND;
            this.interval = -1;
        } else {
            double scale = Math.min(this.amount, alpha) / alpha;
            Vec3d otherVec = new Vec3d(this.vec.x + value * scale, this.factor, this.vec.z + delta * scale);
            if (!level.isChunkLoaded(ChunkSectionPos.getSectionCoord(otherVec.x), ChunkSectionPos.getSectionCoord(otherVec.z))) {
                if (++this.elapsed >= this.delay) {
                    if (this.active) {
                        this.elapsed = 0;
                        this.stage = Stage.HOLD;
                        return;
                    }
                    this.text = "чанк не загрузился";
                    this.tickFail();
                }
            } else {
                this.elapsed = 0;
                if (++this.total < this.count) {
                    sendVec(this.vec);
                } else {
                    this.total = 0;
                    sendVec(otherVec);
                    this.vec = otherVec;
                }
            }
        }
    }

    private static void sendVec(Vec3d otherVec) {
        ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
        if (handler == null) {
            return;
        }
        handler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(otherVec, false, false));
        handler.sendPacket(ClientTickEndC2SPacket.INSTANCE);
    }

    public boolean isPlayerValid(ClientPlayerEntity player, ClientWorld level, double value, double delta) {
        return this.isPlayerValid(player, level, value, Double.NaN, delta, false);
    }

    private void handlePlayer(ClientPlayerEntity player, ClientWorld level) {
        if (this.running && !level.isSpaceEmpty(player, player.getDimensions(EntityPose.STANDING).getBoxAt(this.vec3))) {
            this.active = true;
            this.running = false;
            this.stage = Stage.HOLD;
            this.interval = -1;
            this.text = "место посадки занято";
        } else {
            if (this.interval < 0) {
                if (Double.isNaN(this.vec3.y)) {
                    this.vec3 = new Vec3d(
                        this.vec3.x, level.getTopY(Heightmap.Type.MOTION_BLOCKING, (int) Math.floor(this.vec3.x), (int) Math.floor(this.vec3.z)), this.vec3.z
                    );
                }
                Double value = this.resolveDouble(player, level);
                if (value == null) {
                    this.stage = Stage.IDLE;
                    this.state = State.FAILED;
                    this.text = "над целью нет свободного места";
                    return;
                }
                this.vec3 = new Vec3d(this.vec3.x, value, this.vec3.z);
                this.interval = calculate(value - this.factor) + this.limit;
            }
            this.handleVec(this.vec3, Stage.IDLE);
            if (this.stage == Stage.IDLE) {
                this.state = this.enabled ? State.FAILED : State.ARRIVED;
            }
        }
    }

    private KeyFinderNuzhenFlyState() {
    }

    public void refresh() {
        if (this.stage == Stage.IDLE) {
            this.state = State.NONE;
        }
    }

    private void handleVec(Vec3d otherVec, Stage otherStage) {
        if (this.interval-- <= 0) {
            int index = calculate(Math.abs(otherVec.y - this.vec.y));
            for (int i = 1; i < index; i++) {
                sendVec(this.vec);
            }
            sendVec(otherVec);
            this.vec = otherVec;
            this.stage = otherStage;
        }
    }

    public boolean matchesPlayer(ClientPlayerEntity player, ClientWorld level, double value, double delta, double alpha) {
        boolean flag = this.isPlayerValid(player, level, value, delta, alpha, false);
        if (flag) {
            this.running = true;
        }
        return flag;
    }

    public void update(int index, int size, int width, int height) {
        this.count = Math.max(1, index);
        this.limit = Math.max(0, size);
        this.ticks = Math.max(1, width);
        this.delay = Math.max(1, height);
    }

    private void tickFail() {
        this.enabled = true;
        this.running = false;
        this.elapsed = 0;
        this.vec3 = new Vec3d(this.vec.x, this.progress, this.vec.z);
        this.interval = -1;
        this.stage = Stage.ASCEND;
    }

    public void apply() {
        if (this.stage != Stage.IDLE && this.stage != Stage.WAIT) {
            this.duration = this.ticks;
            this.stage = Stage.WAIT;
        }
    }

    private void handlePlayer(ClientPlayerEntity player) {
        if (!player.getAbilities().allowFlying) {
            this.stage = Stage.IDLE;
            this.state = State.FAILED;
            this.text = "/fly required";
        } else {
            processPlayer(player);
            this.vec = player.getEntityPos();
            this.interval = calculate(this.vec.y - this.factor) + this.limit;
            this.stage = Stage.DESCEND;
        }
    }

    public boolean isVisible() {
        return this.stage != Stage.IDLE;
    }

    private boolean isTextValid(String otherText) {
        this.text = otherText;
        this.state = State.FAILED;
        return false;
    }

    public static KeyFinderNuzhenFlyState getInstance() {
        return INSTANCE;
    }

    public void update() {
        this.stage = Stage.IDLE;
        this.state = State.NONE;
        this.active = false;
        this.running = false;
    }

    public boolean isValidPlayer(ClientPlayerEntity player, ClientWorld level, double value, double delta) {
        return this.isPlayerValid(player, level, value, player.getY(), delta, true);
    }

    private static void processPlayer(ClientPlayerEntity player) {
        if (!player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.sendAbilitiesUpdate();
        }
    }

    private Double resolveDouble(ClientPlayerEntity player, ClientWorld level) {
        if (this.running) {
            return this.vec3.y;
        }
        for (double value = this.vec3.y; value <= this.factor + 190.0; value = Math.floor(value) + 1.0) {
            Vec3d otherVec = new Vec3d(this.vec3.x, value, this.vec3.z);
            if (level.isSpaceEmpty(player, player.getDimensions(EntityPose.STANDING).getBoxAt(otherVec))) {
                return value;
            }
        }
        return null;
    }

    private static int calculate(double value) {
        return Math.max(1, (int) Math.ceil(value / 9.5));
    }

    public boolean isValidPlayer(ClientPlayerEntity player, ClientWorld level, double value, double delta, double alpha, boolean flag) {
        Vec3d otherVec = new Vec3d(value, delta, alpha);
        if (!this.isReady() || otherVec.y - this.factor > 190.0) {
            return false;
        }
        if (!level.isSpaceEmpty(player, player.getDimensions(EntityPose.STANDING).getBoxAt(otherVec))) {
            return false;
        }
        this.vec3 = otherVec;
        this.active = false;
        this.running = true;
        this.enabled = false;
        this.elapsed = 0;
        if (this.stage == Stage.HOLD) {
            this.stage = Stage.TRAVEL;
        }
        return true;
    }

    public void update(double value, double delta) {
        if (this.isReady()) {
            this.vec3 = new Vec3d(value, this.progress, delta);
            this.elapsed = 0;
            if (this.stage == Stage.HOLD) {
                this.stage = Stage.TRAVEL;
            }
        }
    }

    public boolean isReady() {
        return this.active && this.isVisible();
    }

    public String readText() {
        return this.text;
    }

    public void process() {
        if (this.stage != Stage.IDLE) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClientPlayerEntity player = mc.player;
            ClientWorld level = mc.world;
            if (player != null && level != null) {
                long time = level.getTime();
                if (time != this.timestamp) {
                    this.timestamp = time;
                    if (this.stage == Stage.WAIT) {
                        if (--this.duration <= 0) {
                            this.handlePlayer(player);
                        }
                    } else {
                        switch (this.stage) {
                            case DESCEND:
                                this.handleVec(new Vec3d(this.vec.x, this.factor, this.vec.z), Stage.TRAVEL);
                                break;
                            case TRAVEL:
                                this.applyLevel(level);
                                break;
                            case HOLD:
                                sendVec(this.vec);
                                break;
                            case ASCEND:
                                this.handlePlayer(player, level);
                        }
                        player.setPosition(this.vec);
                        player.setVelocity(Vec3d.ZERO);
                        player.fallDistance = 0.0;
                    }
                }
            } else {
                this.stage = Stage.IDLE;
                this.state = State.FAILED;
                this.text = "No player or world";
            }
        }
    }

    public boolean isValid() {
        return this.isReady() && this.stage == Stage.HOLD;
    }

    public boolean isValid(Object obj) {
        return obj instanceof PlayerPositionLookS2CPacket;
    }

    // Compat accessors for KeyFinder's current calls.
    public Stage stage() {
        return this.stage;
    }

    public enum Stage {
        IDLE,
        WAIT,
        DESCEND,
        TRAVEL,
        HOLD,
        ASCEND;
    }

    public enum State {
        NONE,
        RUNNING,
        ARRIVED,
        DONE,
        FAILED;
    }
}
