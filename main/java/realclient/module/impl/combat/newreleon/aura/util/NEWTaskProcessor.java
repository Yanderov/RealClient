package realclient.module.impl.combat.newreleon.aura.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

public final class NEWTaskProcessor<T> {
    private final List<NEWTask<T>> activeTasks = new ArrayList<>();
    private int tickCounter;

    public void addTask(NEWTask<T> task) {
        if (task != null) {
            activeTasks.add(task);
            activeTasks.sort(Comparator.comparingInt(NEWTask<T>::priority).reversed());
        }
    }

    public T fetchActiveTaskValue() {
        return activeTasks.isEmpty() ? null : activeTasks.getFirst().value();
    }

    public int tickCounter() {
        return tickCounter;
    }

    public void tick(int ticks) {
        tickCounter += ticks;
        Iterator<NEWTask<T>> iterator = activeTasks.iterator();
        while (iterator.hasNext()) {
            NEWTask<T> task = iterator.next();
            task.age += ticks;
            if (task.age >= task.duration()) {
                iterator.remove();
            }
        }
        // tickCounter deliberately stays monotonic: resetting it whenever the queue
        // emptied made the "rotation plan finished" check in NEWAngleConnection
        // unreachable and left plans rotating toward the camera for six ticks.
    }

    public void clear() {
        activeTasks.clear();
        tickCounter = 0;
    }

    /** Snapshot of the queue + tick counter (bot sessions swap it in/out per tick). */
    public record Snapshot<T>(List<NEWTask<T>> tasks, int tickCounter) {
    }

    public Snapshot<T> snapshot() {
        List<NEWTask<T>> copy = new ArrayList<>(activeTasks.size());
        for (NEWTask<T> task : activeTasks) {
            NEWTask<T> copied = new NEWTask<>(task.duration, task.priority, task.provider, task.value);
            copied.age = task.age;
            copy.add(copied);
        }
        return new Snapshot<>(copy, tickCounter);
    }

    public void restore(Snapshot<T> snapshot) {
        activeTasks.clear();
        tickCounter = 0;
        if (snapshot == null) return;
        activeTasks.addAll(snapshot.tasks());
        tickCounter = snapshot.tickCounter();
    }

    public static final class NEWTask<T> {
        private final int duration;
        private final int priority;
        private final Object provider;
        private final T value;
        private int age;

        public NEWTask(int duration, int priority, Object provider, T value) {
            this.duration = Math.max(1, duration);
            this.priority = priority;
            this.provider = provider;
            this.value = value;
        }

        public int duration() {
            return duration;
        }

        public int priority() {
            return priority;
        }

        public Object provider() {
            return provider;
        }

        public T value() {
            return value;
        }
    }
}
