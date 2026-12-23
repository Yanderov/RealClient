package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Environment(EnvType.CLIENT)
@Mixin(Frustum.class)
public interface FrustumInvoker {
    @Invoker("init")
    void realclient$invokeInit(Matrix4f positionMatrix, Matrix4f projectionMatrix);
}
