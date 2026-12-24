package realclient.module.impl.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

public final class CrystalAuraConfig {
    private final Map<Integer, Integer> map = new HashMap<>();
    private int count = -1;

    public void clear() {
        this.map.clear();
        this.count = -1;
    }

    public void clearIntPredicate(int index, IntPredicate intPredicate) {
        if (index < this.count) {
            this.clear();
        }
        this.count = index;
        this.map.entrySet().removeIf(entry -> index >= entry.getValue() || !intPredicate.test(entry.getKey()));
    }

    public boolean isValid() {
        return !this.map.isEmpty();
    }

    public void update(int index, int size, int width) {
        this.map.putIfAbsent(index, size + Math.max(1, width));
    }
}
