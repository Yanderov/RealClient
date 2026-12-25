package realclient.module.impl.visuals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import realclient.access.ICustomModelRenderState;
import realclient.RealClient;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import net.minecraft.entity.EquipmentSlot;
import realclient.utils.friends.FriendStorage;
import realclient.utils.render.utils.SoundUtil;

@Environment(EnvType.CLIENT)
@IModule(name = "CustomModels", description = "Кастомные модели игроков", category = Category.VISUALS, bind = -1)
public final class CustomModels extends Module {
    public static final BooleanSetting hideArmor = new BooleanSetting("Спрятать броню", false)
            .description("Не показывать броню на кастомной модели (Boykisser).");
    public static final MultiBooleanSetting hiddenArmor = new MultiBooleanSetting("Что прятать",
            new BooleanSetting("Helmet", true),
            new BooleanSetting("Chestplate", true),
            new BooleanSetting("Leggings", true),
            new BooleanSetting("Boots", true))
            .hidden(() -> !hideArmor.get());

    public CustomModels() {

        this.defaultEnabled = true;
        this.enable = true;
        this.addSettings(hideArmor, hiddenArmor);
    }

    /** True when armor in this slot must not be drawn on the custom model. */
    public static boolean hidesArmor(EquipmentSlot slot) {
        if (!hideArmor.get()) return false;
        return switch (slot) {
            case HEAD -> hiddenArmor.get("Helmet");
            case CHEST -> hiddenArmor.get("Chestplate");
            case LEGS -> hiddenArmor.get("Leggings");
            case FEET -> hiddenArmor.get("Boots");
            default -> false;
        };
    }

    public static boolean shouldRender(AbstractClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || player == null || !isActive()) return false;
        if (player == client.player) return !client.options.getPerspective().isFirstPerson();
        return FriendStorage.isFriend(player.getName().getString());
    }

    private static boolean isActive() {
        if (!RealClient.isModInitialized() || RealClient.get == null || RealClient.get.manager == null) return false;
        CustomModels module = RealClient.get.manager.get(CustomModels.class);
        return module != null && module.enable;
    }

    public static boolean shouldRender(PlayerEntityRenderState state) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || !isActive()) return false;
        if (state.id == client.player.getId()) {
            boolean inventoryPreview = state instanceof ICustomModelRenderState customState
                    && customState.realclient$isInventoryPreview();
            return inventoryPreview || !client.options.getPerspective().isFirstPerson();
        }
        return client.world != null
                && client.world.getEntityById(state.id) instanceof AbstractClientPlayerEntity player
                && FriendStorage.isFriend(player.getName().getString());
    }

    public static boolean shouldRenderFirstPersonArm() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.player != null && isActive();
    }

    public static AbstractClientPlayerEntity resolvePlayer(PlayerEntityRenderState state) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) return null;
        if (state.id == client.player.getId()) return client.player;
        return client.world != null && client.world.getEntityById(state.id) instanceof AbstractClientPlayerEntity player
                ? player : null;
    }

    public static void playMeow() {
        SillyCatModel.triggerAnimation("meow");
        SoundUtil.playUi("notification_low", 0.7F, 80L);
    }

    public static void playNya() {
        // no face animation on a sent chat message: the head must not change
        SoundUtil.playUi("playerping", 0.6F, 80L);
    }

    public static void playBlowKiss() {
        SillyCatModel.triggerAnimation("blowKiss");
        SoundUtil.playUi("welcome", 0.8F, 120L);
    }
}
