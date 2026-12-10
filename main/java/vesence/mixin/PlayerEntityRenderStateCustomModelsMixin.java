package vesence.mixin;

import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import vesence.access.ICustomModelRenderState;

@Mixin(PlayerEntityRenderState.class)
public class PlayerEntityRenderStateCustomModelsMixin implements ICustomModelRenderState {
    @Unique
    private boolean vesence$inventoryPreview;
    @Unique
    private boolean vesence$targetHudHeadOnly;

    @Override
    public boolean vesence$isInventoryPreview() {
        return vesence$inventoryPreview;
    }

    @Override
    public void vesence$setInventoryPreview(boolean inventoryPreview) {
        vesence$inventoryPreview = inventoryPreview;
    }

    @Override
    public boolean vesence$isTargetHudHeadOnly() {
        return vesence$targetHudHeadOnly;
    }

    @Override
    public void vesence$setTargetHudHeadOnly(boolean targetHudHeadOnly) {
        vesence$targetHudHeadOnly = targetHudHeadOnly;
    }
}
