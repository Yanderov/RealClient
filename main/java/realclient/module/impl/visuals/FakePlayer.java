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
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import realclient.access.IPlayerInteractEntityC2SPacketAccess;
import realclient.event.impl.EventPacket;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.SliderSetting;

/**
 * Порт FakePlayer из Dimasik: спавнит фейковых игроков-клонов вокруг локального игрока
 * (по умолчанию один автоматически, остальные — через API). ID сущностей убывают от -1,
 * как в оригинале, чтобы не конфликтовать с серверными.
 */
@IModule(name = "FakePlayer", description = "Creates and configures several fake players", category = Category.VISUALS, bind = -1)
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
    private final java.util.Map<String, Long> pendingRespawns = new LinkedHashMap<>();

    public final SliderSetting fakeCount = new SliderSetting("Fake Count", 1.0, 1.0, 5.0, 1.0);
    public final SliderSetting offsetX = new SliderSetting("Offset X", 0.0, -3.0, 3.0, 0.5);
    public final SliderSetting offsetZ = new SliderSetting("Offset Z", 0.0, -3.0, 3.0, 0.5);
    public final BooleanSetting copyEquipment = new BooleanSetting("Copy Equipment", true);
    public final BooleanSetting syncEquipment = new BooleanSetting("Sync Equipment", false);
    public final BooleanSetting takeDamage = new BooleanSetting("Take Damage", true);
    public final BooleanSetting autoRespawn = new BooleanSetting("Auto Respawn", true);

    public FakePlayer() {
        INSTANCE = this;
        addSettings(fakeCount, offsetX, offsetZ, copyEquipment, syncEquipment, takeDamage, autoRespawn);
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
        if (INSTANCE == null || INSTANCE.copyEquipment.get()) {
            applyRemotePlayer(remotePlayer);
        }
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
        if (mc.player != null && mc.world != null) {
            if (!this.pendingRespawns.isEmpty()) {
                long now = System.currentTimeMillis();
                var due = this.pendingRespawns.entrySet().stream()
                        .filter(e -> e.getValue() <= now).map(java.util.Map.Entry::getKey).toList();
                for (String name : due) {
                    this.pendingRespawns.remove(name);
                    if (this.computeRemotePlayer(name) == null) {
                        this.findRemotePlayer(name);
                    }
                }
            }
            if (!this.enabled) {
                int wanted = Math.max(1, this.fakeCount.get().intValue());
                while (this.map.size() < wanted) {
                    this.findRemotePlayer(this.resolveText());
                }
                while (this.map.size() > wanted) {
                    String last = null;
                    for (String key : this.map.keySet()) {
                        last = key;
                    }
                    if (last == null) {
                        break;
                    }
                    OtherClientPlayerEntity extra = this.map.remove(last);
                    if (extra != null) {
                        removeFromWorld(extra);
                    }
                }
            }
            if (this.syncEquipment.get()) {
                for (OtherClientPlayerEntity fake : this.map.values()) {
                    if (fake != null && !fake.isRemoved()) {
                        applyRemotePlayer(fake);
                    }
                }
            }
        }
        this.enabled = false;
    }

    /** Client-side damage for fakes: attack packets against them apply locally. */
    @EventInit
    public void onPacket(EventPacket event) {
        if (!this.enable || !this.takeDamage.get() || event.isReceive() || event.isCancelled()) {
            return;
        }
        if (!(event.getPacket() instanceof PlayerInteractEntityC2SPacket packet) || mc.player == null) {
            return;
        }
        final boolean[] attack = {false};
        packet.handle(new PlayerInteractEntityC2SPacket.Handler() {
            @Override
            public void interact(Hand hand) {
            }

            @Override
            public void interactAt(Hand hand, Vec3d pos) {
            }

            @Override
            public void attack() {
                attack[0] = true;
            }
        });
        if (!attack[0]) {
            return;
        }
        int entityId = ((IPlayerInteractEntityC2SPacketAccess) (Object) packet).realclient$getEntityId();
        OtherClientPlayerEntity fake = null;
        for (OtherClientPlayerEntity candidate : this.map.values()) {
            if (candidate != null && candidate.getId() == entityId) {
                fake = candidate;
                break;
            }
        }
        if (fake == null || fake.isRemoved()) {
            return;
        }
        float cooldown = mc.player.getAttackCooldownProgress(0.5F);
        double base = mc.player.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE) == null
                ? 1.0 : mc.player.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE).getValue();
        float damage = Math.max(0.5F, (float) (base * (0.2F + 0.8F * cooldown)));
        float remaining = fake.getHealth() - damage;
        fake.hurtTime = 10;
        Vec3d look = mc.player.getRotationVec(1.0F);
        fake.setVelocity(fake.getVelocity().add(look.x * 0.4, 0.0, look.z * 0.4));
        fake.velocityDirty = true;
        if (remaining <= 0.0F) {
            String key = this.findText(fake.getGameProfile().name());
            this.map.remove(key);
            removeFromWorld(fake);
            if (this.autoRespawn.get() && key != null) {
                this.pendingRespawns.put(fake.getGameProfile().name(), System.currentTimeMillis() + 1000L);
            }
        } else {
            fake.setHealth(remaining);
        }
    }

    private String findText(String text) {
        String otherText = this.resolveText(text);
        return otherText == null ? null : otherText.toLowerCase(Locale.ROOT);
    }

    private OtherClientPlayerEntity findRemotePlayer(String text) {
        OtherClientPlayerEntity remotePlayer = createRemotePlayer(text, UUID.nameUUIDFromBytes(("dimasik-fake:" + text).getBytes(StandardCharsets.UTF_8)));
        if (mc.player != null && (this.offsetX.get() != 0.0 || this.offsetZ.get() != 0.0)) {
            remotePlayer.setPosition(mc.player.getX() + this.offsetX.get(), mc.player.getY(),
                    mc.player.getZ() + this.offsetZ.get());
        }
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
