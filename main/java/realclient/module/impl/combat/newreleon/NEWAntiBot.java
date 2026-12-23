package realclient.module.impl.combat.newreleon;

import com.mojang.authlib.GameProfile;
import realclient.module.impl.combat.newreleon.event.annotation.NEWSubscribeEvent;
import realclient.module.impl.combat.newreleon.event.impl.NEWPacketEvent;
import realclient.module.impl.combat.newreleon.NEWModule;
import realclient.module.api.Category;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;

public class NEWAntiBot extends NEWModule {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final Set<UUID> BOT_SET = new HashSet<>();
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static NEWAntiBot instance;

    private final Set<UUID> suspectSet = new HashSet<>();

    // The mode itself stays (ReallyWorld filtering below is built around it), but it
    // is locked: there is exactly one option and nothing to configure, so the setting
    // is hidden from every GUI and cannot be clicked/right-clicked at all.
    @SuppressWarnings("unused")
    private final realclient.module.impl.combat.newreleon.setting.NEWModeSetting mode = register(
            new realclient.module.impl.combat.newreleon.setting.NEWModeSetting(
                    "Режим", "Режим фильтрации ботов.", "ReallyWorld", "ReallyWorld"))
            .visibleWhen(() -> false);


    public NEWAntiBot() {
        super("AntiBot", "Фильтрует поддельные серверные сущности.", Category.COMBAT);
        this.displayName = "Анти Бот";
        instance = this;
    }

    @Override
    public void onTick(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            reset();
            return;
        }
        reallyWorldMode();
    }

    @NEWSubscribeEvent
    private void onPacket(NEWPacketEvent event) {
        if (!event.isReceive()) {
            return;
        }
        switch (event.getPacket()) {
            case PlayerListS2CPacket packet -> packet.getPlayerAdditionEntries().forEach(this::checkPlayerAfterSpawn);
            case PlayerRemoveS2CPacket packet -> packet.profileIds().forEach(uuid -> {
                suspectSet.remove(uuid);
                BOT_SET.remove(uuid);
            });
            default -> {
            }
        }
    }

    private void checkPlayerAfterSpawn(PlayerListS2CPacket.Entry entry) {
        GameProfile profile = entry.profile();
        if (profile == null || entry.latency() < 2 || profile.properties() != null && !profile.properties().isEmpty()) {
            return;
        }
        if (isDuplicateProfile(profile)) {
            BOT_SET.add(profile.id());
        } else {
            suspectSet.add(profile.id());
        }
    }

    private void reallyWorldMode() {
        if (MC.world == null) {
            return;
        }
        for (PlayerEntity player : MC.world.getPlayers()) {
            if (player != MC.player && hasForeignUuid(player)) {
                BOT_SET.add(player.getUuid());
            }
        }
    }

    private boolean isDuplicateProfile(GameProfile profile) {
        return MC.getNetworkHandler() != null && MC.getNetworkHandler().getPlayerList().stream()
                .filter(player -> player.getProfile().name().equals(profile.name()) && !player.getProfile().id().equals(profile.id()))
                .count() == 1;
    }

    private boolean isFullyEquipped(PlayerEntity player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
            if (stack.isEmpty() || equippable == null || stack.hasEnchantments()) {
                return false;
            }
        }
        return true;
    }

    public boolean isBot(PlayerEntity player) {
        return player != null && (BOT_SET.contains(player.getUuid()) || isNameBot(player) || isBotU(player) || hasForeignUuid(player));
    }

    public static boolean shouldIgnore(PlayerEntity player) {
        return instance != null && instance.isEnabled() && instance.isBot(player);
    }

    public static boolean isBotEntity(Entity entity) {
        return entity instanceof PlayerEntity player && shouldIgnore(player);
    }

    public static boolean isDetectedBot(Entity entity) {
        return entity != null && BOT_SET.contains(entity.getUuid());
    }

    public static boolean isKnownBot(UUID uuid) {
        return BOT_SET.contains(uuid);
    }

    public static boolean hasForeignUuid(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        String name = player.getName().getString();
        if (name.contains("NPC") || name.startsWith("[ZNPC]")) {
            return false;
        }
        return !player.getUuid().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)));
    }

    private boolean isNameBot(PlayerEntity player) {
        String name = player.getName().getString();
        return name.startsWith("CIT-") && !name.contains("NPC") && !name.startsWith("[ZNPC]");
    }

    private boolean isBotU(Entity entity) {
        String name = entity.getName().getString();
        return entity.isInvisible()
                && !name.contains("NPC")
                && !name.startsWith("[ZNPC]")
                && !entity.getUuid().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)));
    }

    private void reset() {
        suspectSet.clear();
        BOT_SET.clear();
    }

    @Override
    public void onDisable() {
        reset();
        super.onDisable();
    }
}
