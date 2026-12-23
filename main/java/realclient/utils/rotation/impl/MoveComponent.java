package realclient.utils.rotation.impl;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.InputUtil;
import realclient.event.EventInit;
import realclient.event.player.EventInput;
import realclient.utils.rotation.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

@Environment(EnvType.CLIENT)
public class MoveComponent extends Component {

    public static int stopTicks = 0;
    public static boolean stop = false;
    private static final Map<String, Integer> timedStops = new HashMap<>();
    private static final Set<String> ownedStops = new HashSet<>();
    private boolean wasStopped;

    public static void acquireStop(String owner) {
        if (owner != null && !owner.isBlank()) {
            ownedStops.add(owner);
        }
    }

    public static void requestStop(String owner, int ticks) {
        if (owner == null || owner.isBlank() || ticks <= 0) {
            return;
        }
        timedStops.merge(owner, ticks, Math::max);
    }

    public static void releaseStop(String owner) {
        if (owner != null) {
            timedStops.remove(owner);
            ownedStops.remove(owner);
        }
    }

    public static boolean hasStopRequest(String owner) {
        return owner != null && (timedStops.containsKey(owner) || ownedStops.contains(owner));
    }

    public static boolean isStopped() {
        return stop || !timedStops.isEmpty() || !ownedStops.isEmpty();
    }

    /** Re-syncs the sprint binding with the physical key after a stop forced it off. */
    private void restoreSprintKeyFromPhysical() {
        try {
            if (mc.options == null || mc.options.sprintKey == null || mc.getWindow() == null) return;
            int code = InputUtil.fromTranslationKey(mc.options.sprintKey.getBoundKeyTranslationKey()).getCode();
            mc.options.sprintKey.setPressed(InputUtil.isKeyPressed(mc.getWindow(), code));
        } catch (Throwable ignored) {
        }
    }

    @EventInit
    public void onEvent(EventInput event) {
        if (!isStopped()) {
            if (this.wasStopped) {
                this.wasStopped = false;
                this.restoreSprintKeyFromPhysical();
            }
            return;
        }
        this.wasStopped = true;
        if (isStopped()) {
            event.setStrafe(0.0F);
            event.setForward(0.0F);
            event.setJump(false);
            if (mc.options != null && mc.options.sprintKey != null) {
                mc.options.sprintKey.setPressed(false);
            }
            if (mc.player != null) {
                mc.player.setSprinting(false);
            }

            if (stopTicks > 0) {
                stopTicks--;
                if (stopTicks == 0) {
                    stop = false;
                }
            }

            Iterator<Map.Entry<String, Integer>> iterator = timedStops.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, Integer> entry = iterator.next();
                int remaining = entry.getValue() - 1;
                if (remaining <= 0) {
                    iterator.remove();
                } else {
                    entry.setValue(remaining);
                }
            }
        }
    }
}
