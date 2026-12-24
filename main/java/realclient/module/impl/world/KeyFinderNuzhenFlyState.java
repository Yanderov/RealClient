package realclient.module.impl.world;

import java.util.Locale;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.packet.c2s.play.ClientTickEndC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

/**
 * Dimasik KeyFinder fly/clip helper, ported to Yarn packets.
 * Constants preserved: step amount 2.5, count 1, limit 2, ticks 40, delay 100,
 * MinY-0.05 clip floor, 190-block range check.
 */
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

    public enum Stage { IDLE, DESCEND, WAIT, CLIMB }
    public enum State { NONE, RUNNING, DONE, FAILED }

    public static KeyFinderNuzhenFlyState getInstance() { return INSTANCE; }
    public String readText() { return this.text; }
    public State readState() { return this.state; }
    public Stage stage() { return this.stage; }
    public double getAmountState() { return this.progress; }
    public Vec3d getVecValue() { return this.vec3; }

    public boolean isTextValid(String message) {
        this.text = message;
        this.state = State.FAILED;
        return false;
    }

    public boolean isValidPlayer(ClientPlayerEntity player, ClientWorld level, double x, double y, double z) {
        return isPlayerValid(player, level, x, y, z, false);
    }

    private boolean isPlayerValid(ClientPlayerEntity player, ClientWorld level, double x, double y, double z, boolean flag) {
        this.state = State.NONE;
        this.text = "";
        if (player == null || level == null) return isTextValid("нет игрока или мира");
        if (!player.getAbilities().allowFlying) return isTextValid("нужен /fly");
        double floor = level.getDimension().minY() - 1.0 - 0.05;
        if (player.getY() - floor > 190.0 || y - floor > 190.0) {
            return isTextValid(String.format(Locale.ROOT, "слишком высоко, клип под бедрок работает до Y=%.0f", floor + 190.0));
        }
        this.vec = player.getEntityPos();
        this.progress = this.vec.y;
        this.vec3 = new Vec3d(x, y, z);
        this.factor = floor;
        this.duration = 0;
        this.elapsed = 0;
        this.total = 0;
        this.interval = calculate(this.vec.y - this.factor) + this.limit;
        this.stage = Stage.DESCEND;
        this.state = State.RUNNING;
        this.timestamp = System.currentTimeMillis();
        return true;
    }

    private int calculate(double distance) {
        return Math.max(0, (int) Math.ceil(distance / Math.max(0.05, this.amount)));
    }

    public boolean isReady(Object packet) {
        return this.stage != Stage.IDLE && this.stage != Stage.WAIT
            && (packet instanceof PlayerMoveC2SPacket || packet instanceof ClientTickEndC2SPacket);
    }

    private void sendPos(ClientPlayerEntity player, double x, double y, double z) {
        if (player.networkHandler == null) return;
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(new Vec3d(x, y, z), false, player.horizontalCollision));
        player.networkHandler.sendPacket(ClientTickEndC2SPacket.INSTANCE);
    }

    /** One step per call; returns true while still moving. */
    public boolean tick(ClientPlayerEntity player) {
        if (player == null || this.stage == Stage.IDLE) return false;
        switch (this.stage) {
            case DESCEND -> {
                this.progress = Math.max(this.factor, this.progress - this.amount * this.count);
                sendPos(player, this.vec.x, this.progress, this.vec.z);
                if (++this.duration >= this.interval) {
                    this.stage = Stage.WAIT;
                    this.duration = 0;
                    this.timestamp = System.currentTimeMillis();
                }
            }
            case WAIT -> {
                if (System.currentTimeMillis() - this.timestamp >= this.delay) this.stage = Stage.CLIMB;
            }
            case CLIMB -> {
                double targetY = this.vec3.y;
                this.progress = Math.min(targetY, this.progress + this.amount * this.count);
                sendPos(player, this.vec3.x, this.progress, this.vec3.z);
                if (++this.elapsed >= this.ticks || this.progress >= targetY) {
                    this.stage = Stage.IDLE;
                    this.state = State.DONE;
                    return false;
                }
            }
            default -> {
            }
        }
        return this.stage != Stage.IDLE;
    }

    public void reset() {
        this.stage = Stage.IDLE;
        this.state = State.NONE;
        this.text = "";
        this.duration = 0;
        this.elapsed = 0;
    }
}
