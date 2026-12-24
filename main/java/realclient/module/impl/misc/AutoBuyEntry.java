package realclient.module.impl.misc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

/** Parses auction-container slots into buy candidates (ported from Dimasik AutoBuyEntry). */
public final class AutoBuyEntry {
    private final List<Entry> entries = new ArrayList<>();
    private Stage stage = Stage.IDLE;

    public enum Stage { IDLE, SCANNING, BUYING, DONE }

    public record Entry(String name, String enchants, int count, long price) {
    }

    public void clear() {
        this.entries.clear();
        this.stage = Stage.IDLE;
    }

    public Stage stage() {
        return this.stage;
    }

    public List<Entry> entries() {
        return List.copyOf(this.entries);
    }

    public void scan(ScreenHandler handler) {
        this.entries.clear();
        if (handler == null) return;
        this.stage = Stage.SCANNING;
        for (Slot slot : handler.slots) {
            var stack = slot.getStack();
            if (stack.isEmpty()) continue;
            long price = AutoBuySortirovkaState.computeTime(stack);
            if (price <= 0L) continue;
            String seller = AutoBuySortirovkaState.findText(stack);
            this.entries.add(new Entry(seller == null ? stack.getName().getString() : seller,
                stack.getName().getString(), stack.getCount(), price));
        }
        this.stage = Stage.DONE;
    }
}
