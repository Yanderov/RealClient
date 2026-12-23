package realclient.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.util.memory.ObjectPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Accessor
	ObjectPool getPool();
	@Accessor
	FogRenderer getFogRenderer();
	@Accessor("guiRenderer")
	GuiRenderer getGuiRenderer();
	@Accessor("guiState")
	GuiRenderState getGuiState();
}
