package realclient.module.impl.combat.aura.util;

public enum TaskPriority {
    WALL_BYPASS(120),
    MODULE_OVERRIDE(110),
    HIGH_IMPORTANCE_1(100),
    HIGH_IMPORTANCE_2(90),
    NORMAL(0);

    private final int priority;

    TaskPriority(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }
}
