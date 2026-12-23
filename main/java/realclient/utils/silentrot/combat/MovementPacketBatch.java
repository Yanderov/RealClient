package realclient.utils.silentrot.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class MovementPacketBatch<P> {

    private double z;

    private final List<P> interactions = new ArrayList<>();

    private double y;

    private final List<P> pongs = new ArrayList<>();

    private int smallMovementTick;

    private double x = Double.NaN;

    private boolean descending;

    public MovementPacketBatch() {
        this.y = Double.NaN;
        this.z = Double.NaN;
        this.smallMovementTick = Integer.MIN_VALUE;
    }

    public boolean interaction(P var1, boolean var2, boolean var3) {
        if (!this.interactions.isEmpty() || !var2 && var3) {
            this.interactions.add((P) var1);
            return true;
        } else {
            return false;
        }
    }

    public boolean endTick(Consumer<P> consumer) {
        if (this.interactions.isEmpty() && this.pongs.isEmpty()) {
            return false;
        } else {
            this.flush(consumer);
            return true;
        }
    }

    public void movement(boolean var1, double x, double y, double z, int smallMovementTick) {
        if (!var1) {
            this.descending = false;
        } else {
            if (Double.isNaN(this.y)) {
                this.descending = false;
            } else {
                this.descending = y < this.y - 1.0E-9;
                double var9 = x - this.x;
                double var11 = y - this.y;
                double var13 = z - this.z;
                if (var9 * var9 + var11 * var11 + var13 * var13 < 9.0E-4) {
                    this.smallMovementTick = smallMovementTick;
                }
            }
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public void reset() {
        this.interactions.clear();
        this.pongs.clear();
        this.x = this.y = this.z = Double.NaN;
        this.descending = false;
        this.smallMovementTick = Integer.MIN_VALUE;
    }

    public boolean pong(P var1, boolean var2, Consumer<P> consumer) {
        if (var2) {
            this.pongs.add((P) var1);
            return true;
        } else {
            this.flushPongs(consumer);
            return false;
        }
    }

    public void flushPongs(Consumer<P> consumer) {
        List<P> list = List.copyOf(this.pongs);
        this.pongs.clear();
        list.forEach(consumer);
    }

    public boolean recentSmallMovement(int var1) {
        return this.smallMovementTick != Integer.MIN_VALUE && var1 - this.smallMovementTick <= 2;
    }

    public void flush(Consumer<P> consumer) {
        this.flushPongs(consumer);
        List<P> list = List.copyOf(this.interactions);
        this.interactions.clear();
        list.forEach(consumer);
    }

    public boolean descending() {
        return this.descending;
    }
}
