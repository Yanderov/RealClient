package realclient.utils.swap;

import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import realclient.event.EventInit;
import realclient.event.EventManager;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.event.player.EventInput;

/**
 * Named inventory task scheduler ported from Dimasik's NamedTaskScheduler: LEGIT tasks wait
 * for no movement input and zero it via EventInput, MATRIX waits out FreeLook, RAGE runs
 * unconditionally. queueTask performs a SWAP click and registers the swapped slot pair in
 * the static entry list AntiServerSwap uses to ignore server overwrites of those slots.
 */
public final class NamedTaskScheduler {
    public enum SchedulerProfile { LEGIT, MATRIX, RAGE }

    public enum ScheduledTaskPhase { START, END }

    /** Millisecond-based stand-in for Dimasik's tick cooldown (20 ticks = 1000ms). */
    public static final class TickCooldown {
        private long resetAtMs = Long.MIN_VALUE;

        public void reset() {
            this.resetAtMs = System.currentTimeMillis();
        }

        public boolean hasElapsed(int ticks) {
            return System.currentTimeMillis() - this.resetAtMs >= ticks * 50L;
        }
    }

    public static final class ScheduledTaskEntry {
        public final int count;
        public final int count2;
        public final TickCooldown tickCooldown = new TickCooldown();

        public ScheduledTaskEntry(int count, int count2) {
            this.count = count;
            this.count2 = count2;
        }
    }

    public static final class NamedTask {
        public final String text;
        public final Runnable[] runnables;
        public final Runnable runnable;
        public final SchedulerProfile schedulerProfile;
        public ScheduledTaskPhase scheduledTaskPhase = ScheduledTaskPhase.START;
        public int count3;
        public int count4;
        public final TickCooldown tickCooldown2 = new TickCooldown();
        public final TickCooldown tickCooldown3 = new TickCooldown();

        public NamedTask(String text, Runnable[] runnables, Runnable runnable, SchedulerProfile profile) {
            this.text = text;
            this.runnables = runnables;
            this.runnable = runnable;
            this.schedulerProfile = profile;
        }

        public NamedTask(String text, Runnable runnable, Runnable onComplete, SchedulerProfile profile) {
            this.text = text;
            this.runnables = new Runnable[]{runnable};
            this.runnable = onComplete;
            this.schedulerProfile = profile;
        }
    }

    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final CopyOnWriteArrayList<ScheduledTaskEntry> SCHEDULED_ENTRIES = new CopyOnWriteArrayList<>();

    private final CopyOnWriteArrayList<NamedTask> namedTaskList = new CopyOnWriteArrayList<>();

    public NamedTaskScheduler() {
        EventManager.register(this);
    }

    public static CopyOnWriteArrayList<ScheduledTaskEntry> getScheduledTaskEntryList() {
        return SCHEDULED_ENTRIES;
    }

    public CopyOnWriteArrayList<NamedTask> getNamedTaskList() {
        return namedTaskList;
    }

    public void addNamedTask(String name, int delayTicks, Runnable... runnables) {
        for (NamedTask task : namedTaskList) {
            if (task.text.equals(name)) return;
        }
        NamedTask task = new NamedTask(name, runnables, null, SchedulerProfile.LEGIT);
        task.count3 = delayTicks;
        namedTaskList.add(task);
    }

    public void scheduleTask(String name, int delayTicks, Runnable... runnables) {
        for (NamedTask task : namedTaskList) {
            if (task.text.equals(name)) return;
        }
        NamedTask task = new NamedTask(name, runnables, null, SchedulerProfile.RAGE);
        task.count3 = delayTicks;
        namedTaskList.add(task);
    }

    /** IMMEDIATE swap click; also registers the slot pair so AntiServerSwap can protect it. */
    public void queueTask(int hotbarButton, int slot) {
        boolean exists = false;
        for (ScheduledTaskEntry entry : SCHEDULED_ENTRIES) {
            if (entry.count == hotbarButton && entry.count2 == slot) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            int normalized = hotbarButton;
            if (normalized < 9) normalized += 36;
            else if (normalized == 40) normalized = 45;
            ScheduledTaskEntry entry = new ScheduledTaskEntry(normalized, slot);
            entry.tickCooldown.reset();
            SCHEDULED_ENTRIES.add(entry);
        }
        if (mc.player != null && mc.interactionManager != null) {
            mc.interactionManager.clickSlot(0, slot, hotbarButton, SlotActionType.SWAP, mc.player);
        }
    }

    public int getNextSlot() {
        int selected = mc.player.getInventory().getSelectedSlot();
        return selected + 1 > 8 ? selected - 1 : selected + 1;
    }

    public void sendCloseContainer() {
        if (mc.currentScreen == null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(0));
        }
    }

    public void swapOffhand() {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ORIGIN, Direction.DOWN));
        }
    }

    @EventInit
    public void onTick(ClientTickEvent event) {
        if (!canRun()) {
            namedTaskList.clear();
            return;
        }
        for (NamedTask task : namedTaskList) {
            switch (task.schedulerProfile) {
                case LEGIT -> runLegit(task);
                case MATRIX -> runMatrix(task);
                case RAGE -> runRage(task);
            }
        }
    }

    @EventInit
    public void onInput(EventInput event) {
        boolean legitPresent = false;
        boolean matrixPresent = false;
        for (NamedTask task : namedTaskList) {
            if (task.schedulerProfile == SchedulerProfile.LEGIT) legitPresent = true;
            if (task.schedulerProfile == SchedulerProfile.MATRIX) matrixPresent = true;
        }
        if (legitPresent) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
            event.setJump(false);
            event.setSneak(false);
            event.setSprint(false);
        } else if (matrixPresent) {
            event.setSprint(false);
        }
    }

    private boolean canRun() {
        return mc.player != null && mc.world != null && mc.player.isAlive();
    }

    private boolean hasMovementInput() {
        return mc.options != null && (mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed());
    }

    private void runLegit(NamedTask task) {
        if (hasMovementInput()) return;
        if (task.runnables.length > 1) {
            if (task.scheduledTaskPhase == ScheduledTaskPhase.START && task.tickCooldown2.hasElapsed(task.count3)) {
                task.runnables[task.count4].run();
                task.tickCooldown2.reset();
                task.tickCooldown3.reset();
                task.count4++;
                if (task.count4 >= task.runnables.length) {
                    task.scheduledTaskPhase = ScheduledTaskPhase.END;
                }
            }
        } else if (task.scheduledTaskPhase == ScheduledTaskPhase.START) {
            task.runnables[task.count4].run();
            task.scheduledTaskPhase = ScheduledTaskPhase.END;
            task.tickCooldown3.reset();
        }
        if (task.scheduledTaskPhase == ScheduledTaskPhase.END && task.tickCooldown3.hasElapsed(2)) {
            if (task.runnable != null) task.runnable.run();
            namedTaskList.remove(task);
        }
    }

    private void runMatrix(NamedTask task) {
        if (realclient.utils.rotation.impl.FreeLookUtil.active) return;
        runSpaced(task);
    }

    private void runRage(NamedTask task) {
        runSpaced(task);
    }

    private void runSpaced(NamedTask task) {
        if (task.runnables.length > 1) {
            if (task.tickCooldown2.hasElapsed(task.count3)) {
                task.runnables[task.count4].run();
                task.count4++;
                task.tickCooldown2.reset();
            }
        } else {
            task.runnables[task.count4].run();
            namedTaskList.remove(task);
            return;
        }
        if (task.count4 >= task.runnables.length) {
            namedTaskList.remove(task);
        }
    }
}
