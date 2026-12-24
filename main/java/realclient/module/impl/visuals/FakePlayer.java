package realclient.module.impl.visuals;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;

/**
 * Порт FakePlayer из Dimasik: спавнит фейковых игроков-клонов вокруг локального игрока
 * (по умолчанию один автоматически, остальные — через API). ID сущностей убывают от -1,
 * как в оригинале, чтобы не конфликтовать с серверными.
 */
@IModule(name = "FakePlayer", description = "Создаёт и настраивает несколько фейковых игроков", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class FakePlayer extends Module {
    private static FakePlayer INSTANCE;

    private static final EquipmentSlot[] EQUIPMENT_SLOTS = new EquipmentSlot[]{
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };
    private final Map<String, OtherClientPlayerEntity> map = new LinkedHashMap<>();
    private ClientWorld level;
    private boolean enabled;
    private int count = 1;
    private static int total = -1;

    public FakePlayer() {
        INSTANCE = this;
        addSettings(new Setting[0]);
    }

    public static FakePlayer getInstance() {
        return INSTANCE;
    }

    /** Совместимость со старым API: true, если сущность была создана этим модулем. */
    public static boolean isFakePlayer(Entity entity) {
        return entity != null && INSTANCE != null && INSTANCE.computeRemotePlayerByEntity(entity) != null;
    }

    public boolean addItem(String name, ItemStack stack) {
        OtherClientPlayerEntity remotePlayer = this.computeRemotePlayer(name);
        return remotePlayer != null && stack != null && !stack.isEmpty() && remotePlayer.getInventory().insertStack(stack.copy());
    }

    public boolean removePlayer(String name) {
        String key = this.findText(name);
        if (key == null) {
            return false;
        }
        OtherClientPlayerEntity remotePlayer = this.map.remove(key);
        if (remotePlayer == null) {
            return false;
        }
        removeFromWorld(remotePlayer);
        return true;
    }

    public int clearAll() {
        int size = this.map.size();
        for (OtherClientPlayerEntity remotePlayer : this.map.values()) {
            if (remotePlayer != null && !remotePlayer.isRemoved()) {
                removeFromWorld(remotePlayer);
            }
        }
        this.map.clear();
        this.level = null;
        return size;
    }

    static OtherClientPlayerEntity createRemotePlayer(String name, UUID uuid) {
        OtherClientPlayerEntity remotePlayer = new OtherClientPlayerEntity(mc.world, new GameProfile(uuid, name));
        while (mc.world.getEntityById(total) != null) {
            total--;
        }
        remotePlayer.setId(total--);
        remotePlayer.refreshPositionAndAngles(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYaw(), mc.player.getPitch());
        remotePlayer.setHeadYaw(mc.player.getHeadYaw());
        remotePlayer.setBodyYaw(mc.player.getBodyYaw());
        remotePlayer.setHealth(mc.player.getHealth());
        remotePlayer.setAbsorptionAmount(mc.player.getAbsorptionAmount());
        applyRemotePlayer(remotePlayer);
        mc.world.addEntity(remotePlayer);
        return remotePlayer;
    }

    public boolean syncPlayer(String name) {
        OtherClientPlayerEntity remotePlayer = this.computeRemotePlayer(name);
        if (remotePlayer != null && mc.player != null) {
            applyRemotePlayer(remotePlayer);
            return true;
        }
        return false;
    }

    public boolean setEquipment(String name, EquipmentSlot equipmentSlot, ItemStack stack) {
        OtherClientPlayerEntity remotePlayer = this.computeRemotePlayer(name);
        if (remotePlayer != null && equipmentSlot != null && stack != null) {
            remotePlayer.equipStack(equipmentSlot, stack.copy());
            return true;
        }
        return false;
    }

    public OtherClientPlayerEntity spawnPlayer(String name) {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        if (!this.enable) {
            this.enabled = true;
            this.clearAll();
        }
        String resolved = this.resolveText(name);
        if (resolved == null) {
            resolved = this.resolveText();
        }
        return this.computeRemotePlayer(resolved) != null ? null : this.findRemotePlayer(resolved);
    }

    private static void applyRemotePlayer(OtherClientPlayerEntity remotePlayer) {
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            remotePlayer.getInventory().setStack(i, mc.player.getInventory().getStack(i).copy());
        }
        for (EquipmentSlot equipmentSlot : EQUIPMENT_SLOTS) {
            remotePlayer.equipStack(equipmentSlot, mc.player.getEquippedStack(equipmentSlot).copy());
        }
    }

    private String resolveText() {
        String text;
        do {
            text = "FakePlayer" + this.count++;
        } while (this.computeRemotePlayer(text) != null);
        return text;
    }

    @Override
    public void onDisable() {
        this.clearAll();
        this.enabled = false;
        super.onDisable();
    }

    private String resolveText(String text) {
        if (text != null && !text.isBlank()) {
            String otherText = text.trim().replaceAll("[^A-Za-z0-9_]", "");
            return otherText.isEmpty() ? null : otherText.substring(0, Math.min(16, otherText.length()));
        }
        return null;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        this.onPlayerTick();
        if (!this.enabled && this.map.isEmpty() && mc.player != null && mc.world != null) {
            this.findRemotePlayer(this.resolveText());
        }
        this.enabled = false;
    }

    private String findText(String text) {
        String otherText = this.resolveText(text);
        return otherText == null ? null : otherText.toLowerCase(Locale.ROOT);
    }

    private OtherClientPlayerEntity findRemotePlayer(String text) {
        OtherClientPlayerEntity remotePlayer = createRemotePlayer(text, UUID.nameUUIDFromBytes(("dimasik-fake:" + text).getBytes(StandardCharsets.UTF_8)));
        this.map.put(this.findText(text), remotePlayer);
        this.level = mc.world;
        return remotePlayer;
    }

    public OtherClientPlayerEntity computeRemotePlayer(String text) {
        String otherText = this.findText(text);
        return otherText == null ? null : this.map.get(otherText);
    }

    public OtherClientPlayerEntity computeRemotePlayerByEntity(Entity entity) {
        for (OtherClientPlayerEntity remotePlayer : this.map.values()) {
            if (remotePlayer == entity) {
                return remotePlayer;
            }
        }
        return null;
    }

    public List<String> playerNames() {
        ArrayList<String> list = new ArrayList<>();
        for (OtherClientPlayerEntity remotePlayer : this.map.values()) {
            list.add(remotePlayer.getGameProfile().name());
        }
        return List.copyOf(list);
    }

    private void onPlayerTick() {
        if (!this.map.isEmpty()) {
            if (mc.world != null && this.level == mc.world) {
                this.map.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().isRemoved());
            } else {
                this.clearAll();
            }
        }
    }

    private static void removeFromWorld(OtherClientPlayerEntity remotePlayer) {
        if (mc.world != null && mc.world.getEntityById(remotePlayer.getId()) == remotePlayer) {
            mc.world.removeEntity(remotePlayer.getId(), Entity.RemovalReason.DISCARDED);
        }
        remotePlayer.discard();
    }
}
