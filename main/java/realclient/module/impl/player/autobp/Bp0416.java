package realclient.module.impl.player.autobp;

import net.minecraft.client.MinecraftClient;

/** Silent-rotation holder for the AutoBP port: C(yaw,pitch) only stores the target,
 *  applyForPacket() applies it right before the movement packet (EventPreMotion),
 *  restore() puts the camera angles back right after (EventPostMotion) — the camera
 *  itself never turns, same pattern as CrystalAura. */
public class Bp0416 {
    private static final Bp0416 INSTANCE = new Bp0416();

    private boolean hasTarget;
    private boolean applied;
    private float savedYaw;
    private float savedPitch;
    private float pendingYaw;
    private float pendingPitch;

    public static Bp0416 c() {
        return INSTANCE;
    }

    public void C(float yaw, float pitch) {
        this.pendingYaw = yaw;
        this.pendingPitch = pitch;
        this.hasTarget = true;
    }

    public void applyForPacket() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (this.hasTarget && mc != null && mc.player != null) {
            if (!this.applied) {
                this.savedYaw = mc.player.getYaw();
                this.savedPitch = mc.player.getPitch();
                this.applied = true;
            }
            mc.player.setYaw(this.pendingYaw);
            mc.player.setPitch(this.pendingPitch);
        }
    }

    public void restore() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (this.applied && mc != null && mc.player != null) {
            mc.player.setYaw(this.savedYaw);
            mc.player.setPitch(this.savedPitch);
        }
        this.applied = false;
    }
}
