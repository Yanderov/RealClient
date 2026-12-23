package realclient.utils.silentrot.util;

public final class MillisecondTimer {

    private long time = System.currentTimeMillis();

    public void reset() {
        this.time = System.currentTimeMillis();
    }

    public void setTime(long time) {
        this.time = time;
    }

    public boolean finished(long var1) {
        return System.currentTimeMillis() - this.time >= var1;
    }

    public long getTime() {
        return System.currentTimeMillis() - this.time;
    }
}
