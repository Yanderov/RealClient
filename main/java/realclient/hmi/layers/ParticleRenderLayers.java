package realclient.hmi.layers;

import java.util.function.Function;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

public class ParticleRenderLayers {
    private static final Function<Identifier, RenderLayer> PARTICLE_SOLID =
            Util.memoize((Identifier tex) -> RenderLayers.entityTranslucent(tex));
    private static final Function<Identifier, RenderLayer> PARTICLE_ADDITIVE =
            Util.memoize((Identifier tex) -> RenderLayers.entityTranslucentEmissive(tex));

    public static RenderLayer getSolidRenderLayer(Identifier texture) {
        return PARTICLE_SOLID.apply(texture);
    }

    public static RenderLayer getAdditiveRenderLayer(Identifier texture) {
        return PARTICLE_ADDITIVE.apply(texture);
    }
}
