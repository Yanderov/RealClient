package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.utils.render.AnimatedCapeTexture;
import realclient.utils.friends.FriendStorage;
import realclient.utils.render.cape.WaveyCapeRenderer;

@Environment(EnvType.CLIENT)
@IModule(name = "Cape", description = "Кастомный плащ для вас и друзей", category = Category.VISUALS)
public class Cape extends Module {

    public static final Identifier STATIC_CAPE = Identifier.of("realclient", "textures/cape/cape.png");

    public static final Identifier STATIC_ELYTRA = Identifier.of("realclient", "textures/cape/cape.png");

    public final ModeSetting mode = new ModeSetting("Mode", "Animated", "Normal", "Animated");

    public Cape() {
        mode.hidden(() -> true); // chosen in the cosmetics menu
        addSettings(mode);
    }

    public Identifier getCapeTexture() {
        if (mode.is("Animated")) {
            Identifier frame = AnimatedCapeTexture.getCurrentFrame();
            return frame != null ? frame : STATIC_CAPE;
        }
        return STATIC_CAPE;
    }

    public Identifier getElytraTexture() {
        return STATIC_ELYTRA;
    }

    public boolean shouldRenderFor(AbstractClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        return player == client.player
                || FriendStorage.isFriend(player.getGameProfile().name());
    }

    @Override
    public void onDisable() {
        super.onDisable();
        AnimatedCapeTexture.reset();
        WaveyCapeRenderer.clear();
    }
}
