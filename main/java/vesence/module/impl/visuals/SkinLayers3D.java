package vesence.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;

@IModule(name = "3D Skin Layers", description = "Делает второй слой скина объёмным", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class SkinLayers3D extends Module {
    public final BooleanSetting self = new BooleanSetting("Себя", true);
    public final BooleanSetting players = new BooleanSetting("Игроков", true);
    public final BooleanSetting hideOriginal = new BooleanSetting("Скрыть плоский слой", true);
    public final SliderSetting thickness = new SliderSetting("Толщина", 0.35, 0.15, 0.8, 0.05);
    public final SliderSetting distance = new SliderSetting("Дальность", 48.0, 8.0, 128.0, 1.0);

    public SkinLayers3D() {
        addSettings(self, players, hideOriginal, thickness, distance);
    }

    public boolean shouldRenderFor(AbstractClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!enable || player == null || client.player == null || player.isInvisible() || player.isSpectator()) return false;
        if (player == client.player) {
            return self.get() && client.options.getPerspective() != Perspective.FIRST_PERSON;
        }
        return players.get() && player.squaredDistanceTo(client.player) <= distance.get() * distance.get();
    }

    public boolean shouldHideOriginal(AbstractClientPlayerEntity player) {
        return hideOriginal.get() && shouldRenderFor(player);
    }
}
