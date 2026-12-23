package realclient.mixin;

import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import realclient.access.ICustomModelRenderState;

@Mixin(PlayerEntityRenderState.class)
public class PlayerEntityRenderStateCustomModelsMixin implements ICustomModelRenderState {
    @Unique
    private boolean realclient$inventoryPreview;
    @Unique
    private boolean realclient$targetHudHeadOnly;

    @Override
    public boolean realclient$isInventoryPreview() {
        return realclient$inventoryPreview;
    }

    @Override
    public void realclient$setInventoryPreview(boolean inventoryPreview) {
        realclient$inventoryPreview = inventoryPreview;
    }

    @Override
    public boolean realclient$isTargetHudHeadOnly() {
        return realclient$targetHudHeadOnly;
    }

    @Override
    public void realclient$setTargetHudHeadOnly(boolean targetHudHeadOnly) {
        realclient$targetHudHeadOnly = targetHudHeadOnly;
    }
}
