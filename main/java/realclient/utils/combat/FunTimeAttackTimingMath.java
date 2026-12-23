package realclient.utils.combat;

public final class FunTimeAttackTimingMath {
    public static final double RANDOMIZATION = 0.15D;

    private FunTimeAttackTimingMath() {
    }

    public static int sampleDelayTicks(double baseTicks, double unitSample) {
        if (!Double.isFinite(baseTicks) || baseTicks <= 0.0D) {
            return 1;
        }
        double sample = Double.isFinite(unitSample)
                ? Math.max(0.0D, Math.min(1.0D, unitSample))
                : 0.5D;
        double factor = (1.0D - RANDOMIZATION)
                + sample * (RANDOMIZATION * 2.0D);
        return Math.max(1, (int) Math.round(baseTicks * factor));
    }
}
