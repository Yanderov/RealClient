package vesence.utils.fakeplayer;

public final class FakeFlight {

    public static final double CLEARANCE = 30.0;

    private int ticks;

    private double travel;

    private double speed = 1.35;

    private final double centerX;

    private final double startAngle;

    public static final int FIREWORK_INTERVAL = 200;

    private final double centerZ;

    public static final double RADIUS = 32.0;

    public static final int BOOST_TICKS = 50;

    private double altitude;

    public FakeFlight(double centerX, double centerZ, float var5, double var6) {
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.startAngle = Math.toRadians(var5) + (Math.PI / 2);
        this.altitude = var6 + 30.0;
    }

    public double x() {
        return this.centerX + Math.cos(this.startAngle) * 32.0 * Math.cos(this.travel) - Math.sin(this.startAngle) * this.routeZ();
    }

    private double routeZ() {
        return 32.0 * (this.figureEight() ? 0.5 * Math.sin(2.0 * this.travel) : Math.sin(this.travel));
    }

    public void followGround(double var1) {
        double var3 = 10.0 * Math.pow(Math.sin(this.travel * 0.5), 2.0);
        double var5 = var1 + 30.0 + var3 - this.altitude;
        this.altitude = this.altitude + Math.max(-0.6, Math.min(0.6, var5));
    }

    public double y() {
        return this.altitude;
    }

    private boolean figureEight() {
        return ((int) (this.travel / (Math.PI * 2)) & 1) != 0;
    }

    public double z() {
        return this.centerZ + Math.sin(this.startAngle) * 32.0 * Math.cos(this.travel) + Math.cos(this.startAngle) * this.routeZ();
    }

    public boolean advance() {
        this.ticks++;
        boolean var1 = (this.ticks - 1) % 200 == 0;
        int var2 = (this.ticks - 1) % 200;
        if (var2 < 50) {
            this.speed = this.speed + (1.65 - this.speed) * 0.12;
        } else {
            this.speed *= 0.998;
        }
        double var3 = this.travel % (Math.PI * 2);
        double var5 = -32.0 * Math.sin(var3);
        double var7 = 32.0 * (this.figureEight() ? Math.cos(2.0 * var3) : Math.cos(var3));
        this.travel = this.travel + this.speed / Math.max(12.8, Math.hypot(var5, var7));
        return var1;
    }
}
