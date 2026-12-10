package vesence.module.impl.player.keyfinder;

public record KeyFinderNavigationOptions(
        boolean allowBreak,
        boolean allowPlace,
        boolean allowSprint,
        boolean scanDroppedItems,
        int mineSearchRadius,
        boolean allowInteract,
        boolean fastMining,
        boolean protectClimbables,
        boolean strictBreakWhitelist,
        boolean rotateView) {

    public KeyFinderNavigationOptions {
        mineSearchRadius = Math.max(0, mineSearchRadius);
    }

    public static KeyFinderNavigationOptions mining() {
        return new KeyFinderNavigationOptions(true, true, true, true, 0, true, false, true, false, true);
    }

    public static KeyFinderNavigationOptions breakingOnly() {
        return new KeyFinderNavigationOptions(true, false, true, false, 15, false, true, true, true, true);
    }

    public static KeyFinderNavigationOptions walking() {
        return new KeyFinderNavigationOptions(false, false, true, false, 0, true, false, true, false, true);
    }

    public KeyFinderNavigationOptions withViewRotation(boolean enabled) {
        return new KeyFinderNavigationOptions(allowBreak, allowPlace, allowSprint, scanDroppedItems,
                mineSearchRadius, allowInteract, fastMining, protectClimbables, strictBreakWhitelist, enabled);
    }
}
