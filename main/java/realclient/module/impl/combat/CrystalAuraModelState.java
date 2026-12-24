package realclient.module.impl.combat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.render.EventRender3D;
import realclient.zenith.ZWorldRender;

/**
 * Yarn port of Dimasik's CrystalAuraModelState ghost-crystal state.
 * List lifecycle (calculate/calculateVec/isValid/clear, 1200ms spawn-wait,
 * 450ms fade-out, max 32 entries) is verbatim; the GPU ghost-crystal shader
 * pass has no RealClient equivalent, so entries render as ZWorldRender boxes
 * with the source glow colour (10373375).
 */
@Environment(EnvType.CLIENT)
public final class CrystalAuraModelState {
    private final List<TargetCandidate> list = new ArrayList<>();
    private long timestamp;
    private float value;

    public void clear() {
        this.list.clear();
        this.timestamp = 0L;
    }

    public void calculateVec(Vec3d vec) {
        if (vec != null) {
            for (TargetCandidate targetCandidate : this.list) {
                if (targetCandidate.lastTickMs == 0L && !(targetCandidate.vec.squaredDistanceTo(vec) >= 0.25)) {
                    targetCandidate.lastTickMs = System.currentTimeMillis();
                    targetCandidate.active = true;
                    return;
                }
            }

            for (TargetCandidate otherTargetCandidate : this.list) {
                if (otherTargetCandidate.vec.squaredDistanceTo(vec) < 0.25) {
                    return;
                }
            }

            this.calculate(vec);
            TargetCandidate nextTargetCandidate = this.list.get(this.list.size() - 1);
            nextTargetCandidate.lastTickMs = System.currentTimeMillis();
            nextTargetCandidate.active = true;
        }
    }

    public boolean isValid(double delta, double alpha, double scale) {
        return this.list.stream().anyMatch(targetCandidate -> Math.abs(delta - targetCandidate.vec.x) < 0.3
            && Math.abs(scale - targetCandidate.vec.z) < 0.3
            && Math.abs(alpha - targetCandidate.vec.y) < 0.5);
    }

    public void onRender3DEvent(EventRender3D obj) {
        long time = System.currentTimeMillis();
        float delta = this.timestamp == 0L ? 0.0F : MathHelper.clamp((float) (time - this.timestamp) / 1000.0F, 0.0F, 0.1F);
        this.timestamp = time;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            this.clear();
        } else {
            this.value += delta * 20.0F;
            Iterator<TargetCandidate> iterator = this.list.iterator();

            while (iterator.hasNext()) {
                TargetCandidate targetCandidate = iterator.next();
                if (targetCandidate.lastTickMs == 0L) {
                    boolean flag = !mc.world.getEntitiesByClass(
                        EndCrystalEntity.class,
                        new Box(targetCandidate.vec.add(-0.5, -0.5, -0.5), targetCandidate.vec.add(0.5, 1.0, 0.5)),
                        endCrystal -> endCrystal.isAlive() && endCrystal.getEntityPos().squaredDistanceTo(targetCandidate.vec) < 0.25
                    ).isEmpty();
                    if (flag) {
                        targetCandidate.enabled = true;
                    } else if (targetCandidate.enabled || time - targetCandidate.elapsedMs >= 1200L) {
                        targetCandidate.lastTickMs = time;
                        targetCandidate.active = targetCandidate.enabled;
                    }
                }

                if (targetCandidate.lastTickMs != 0L && time - targetCandidate.lastTickMs >= 450L) {
                    iterator.remove();
                } else {
                    // Source renders the ghost EndCrystal with the glow shader; Yarn box route.
                    ZWorldRender.queue(
                        new Box(targetCandidate.vec.add(-0.5, -0.5, -0.5), targetCandidate.vec.add(0.5, 1.0, 0.5)),
                        0xFF000000 | 10373375);
                }
            }
        }
    }

    public void calculate(Vec3d vec) {
        if (vec != null) {
            for (TargetCandidate targetCandidate : this.list) {
                if (targetCandidate.lastTickMs == 0L && targetCandidate.vec.squaredDistanceTo(vec) < 0.25) {
                    return;
                }
            }

            if (this.list.size() >= 32) {
                this.list.remove(0);
            }

            this.list.add(new TargetCandidate(vec));
        }
    }

    private static final class TargetCandidate {
        private final Vec3d vec;
        private final long elapsedMs = System.currentTimeMillis();
        private long lastTickMs;
        private boolean enabled;
        private boolean active;

        private TargetCandidate(Vec3d otherVec) {
            this.vec = otherVec;
        }
    }
}
