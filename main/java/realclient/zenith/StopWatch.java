package realclient.zenith;

import lombok.Generated;

public class StopWatch {
    private long lastTime;

    public StopWatch() {
        this.reset();
    }

    public boolean hasElapsedAndReset(long value) {
        boolean hasElapsed = this.hasElapsed(value);
        if (hasElapsed) {
            this.reset();
        }

        return hasElapsed;
    }

    public boolean hasElapsedFloat(float value) {
        return System.currentTimeMillis() - (long)value >= this.lastTime;
    }

    public boolean hasElapsed(long value) {
        return System.currentTimeMillis() - value >= this.lastTime;
    }

    public void reset() {
        this.lastTime = System.currentTimeMillis();
    }

    public long getElapsed() {
        return System.currentTimeMillis() - this.lastTime;
    }

    @Generated
    public long getLastTime() {
        return this.lastTime;
    }

    @Generated
    public void setLastTime(long value) {
        this.lastTime = value;
    }
}
