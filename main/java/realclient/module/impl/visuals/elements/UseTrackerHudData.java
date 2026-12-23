package realclient.module.impl.visuals.elements;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Environment(EnvType.CLIENT)
public final class UseTrackerHudData {
    private static final int MAX_ENTRIES = 5;
    private static final CopyOnWriteArrayList<Entry> ENTRIES = new CopyOnWriteArrayList<>();

    private UseTrackerHudData() {
    }

    public static void add(ItemStack icon, String text, int accent, double lifetimeSeconds) {
        long now = System.currentTimeMillis();
        ENTRIES.removeIf(entry -> entry.expiresAtMs() <= now);
        ENTRIES.add(0, new Entry(icon == null ? ItemStack.EMPTY : icon.copy(), text,
                accent, now, now + (long) (Math.max(0.25, lifetimeSeconds) * 1000.0)));
        while (ENTRIES.size() > MAX_ENTRIES) ENTRIES.remove(ENTRIES.size() - 1);
    }

    public static List<Entry> visible() {
        long now = System.currentTimeMillis();
        ENTRIES.removeIf(entry -> entry.expiresAtMs() <= now);
        return List.copyOf(ENTRIES);
    }

    public record Entry(ItemStack icon, String text, int accent, long createdAtMs, long expiresAtMs) {
        public float alpha(long now) {
            long remaining = expiresAtMs - now;
            if (remaining <= 0L) return 0.0F;
            return Math.min(1.0F, Math.min((now - createdAtMs) / 120.0F, remaining / 220.0F));
        }
    }
}
