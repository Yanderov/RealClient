package realclient.access;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;

public interface ILivingEntityRendererAccess {
    void realclient$invokeSetupTransforms(LivingEntityRenderState state, MatrixStack matrices, float bodyYaw, float scale);
    void realclient$invokeScale(LivingEntityRenderState state, MatrixStack matrices);
}
