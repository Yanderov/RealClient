package realclient.utils.silentrot.event;

/** Буст фейерверком на элитрах (Silent FireworkBoostEvent): скорость можно менять/отменять до применения. */
public final class FireworkBoostEvent {
    private final int fireworkAge;
    private float speed;
    private float ySpeed;
    private boolean cancelled;

    public FireworkBoostEvent(float speed, float ySpeed, int fireworkAge) {
        this.speed = speed;
        this.ySpeed = ySpeed;
        this.fireworkAge = fireworkAge;
    }

    public int getFireworkAge() {
        return this.fireworkAge;
    }

    public void setYSpeed(float ySpeed) {
        this.ySpeed = ySpeed;
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public float getYSpeed() {
        return this.ySpeed;
    }

    public float getSpeed() {
        return this.speed;
    }

    public float getMovementSpeed() {
        return this.speed;
    }

    public boolean isCancelled() {
        return this.cancelled;
    }

    public void cancel() {
        this.cancelled = true;
    }
}
