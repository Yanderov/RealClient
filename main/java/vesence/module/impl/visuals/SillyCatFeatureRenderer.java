package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import vesence.Vesence;

@Environment(EnvType.CLIENT)
public final class SillyCatFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private final SillyCatArmorRenderer armorRenderer;

    public SillyCatFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context,
                                   EntityRendererFactory.Context rendererContext) {
        super(context);
        this.armorRenderer = new SillyCatArmorRenderer(rendererContext);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        if (!CustomModels.shouldRender(state)) return;
        AbstractClientPlayerEntity player = CustomModels.resolvePlayer(state);
        if (player == null) return;
        SillyCatModel.INSTANCE.render(matrices, queue, light, state);
        Chams chams = Vesence.get != null && Vesence.get.manager != null
                ? Vesence.get.manager.get(Chams.class) : null;
        if (chams == null || !chams.shouldHideItemsAndCape(player)) {
            armorRenderer.render(matrices, queue, light, state);
        }
    }
}
