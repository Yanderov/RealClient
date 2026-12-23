package realclient.module.impl.combat.newreleon.aura;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import realclient.module.impl.combat.newreleon.aura.impl.NEWLinearConstructor;
import realclient.module.impl.combat.newreleon.aura.impl.NEWRotateConstructor;

public class NEWAngleConfig {
    public static final NEWAngleConfig DEFAULT = new NEWAngleConfig(new NEWLinearConstructor(), true, true);

    private final NEWRotateConstructor angleSmooth;
    private final boolean moveCorrection;
    private final boolean freeCorrection;
    private final int resetThreshold = 1;

    public NEWAngleConfig(boolean moveCorrection, boolean freeCorrection) {
        this(new NEWLinearConstructor(), moveCorrection, freeCorrection);
    }

    public NEWAngleConfig(NEWRotateConstructor angleSmooth, boolean moveCorrection, boolean freeCorrection) {
        this.angleSmooth = angleSmooth;
        this.moveCorrection = moveCorrection;
        this.freeCorrection = freeCorrection;
    }

    public NEWAngleConstructor createRotationPlan(NEWAngle angle, Vec3d vec, Entity entity, int reset) {
        return new NEWAngleConstructor(angle, vec, entity, angleSmooth, reset, resetThreshold, moveCorrection, freeCorrection);
    }
}
