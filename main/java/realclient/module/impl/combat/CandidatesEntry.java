package realclient.module.impl.combat;

public final class CandidatesEntry {
    private CandidatesEntry() {
    }

    public static boolean isValid(boolean flag, boolean active, boolean enabled, float value) {
        return !flag || !active || !enabled || !(value > 30.0F);
    }

    public record BlockTarget(int blocks, float ticks, boolean current, boolean preferred, float score)
        implements Comparable<BlockTarget> {
        public int compareTo(BlockTarget blockTarget) {
            if (this.blocks == 0 != (blockTarget.blocks == 0)) {
                return this.blocks == 0 ? -1 : 1;
            }
            if (this.blocks > 0) {
                if (Float.compare(this.ticks, blockTarget.ticks) != 0) {
                    return Float.compare(this.ticks, blockTarget.ticks);
                }
                if (this.blocks != blockTarget.blocks) {
                    return Integer.compare(this.blocks, blockTarget.blocks);
                }
                if (this.current != blockTarget.current) {
                    return this.current ? -1 : 1;
                }
            }
            if (this.preferred != blockTarget.preferred) {
                return this.preferred ? -1 : 1;
            } else {
                return Float.compare(blockTarget.score, this.score);
            }
        }
    }
}
