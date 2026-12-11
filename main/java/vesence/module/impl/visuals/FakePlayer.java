package vesence.module.impl.visuals;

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
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;

/**
 * Fake players ported from Dimasik's FakePlayer module: creates and manages several
 * client-side dummy players (spawned at you with your inventory/equipment/health),
 * tracked by name, removed on disable or world change.
 */
@IModule(name = "FakePlayer", description = "Creates and manages fake players", category = Category.VISUALS, bind = -1)
@Environment(EnvType.CLIENT)
public final class FakePlayer extends Module {
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    public static FakePlayer INSTANCE;

    private final Map<String, OtherClientPlayerEntity> fakes = new LinkedHashMap<>();
    private ClientWorld level;
    private boolean spawnRequested;
    private int counter = 1;
    private static int nextEntityId = -1;

    public FakePlayer() {
        INSTANCE = this;
    }

    public static FakePlayer getInstance() {
        return INSTANCE;
    }

    private String nextName() {
        String name;
        do {
            name = String.valueOf(this.counter++);
        } while (this.getByName(name) != null);
        return name;
    }

    public boolean addItem(String name, ItemStack stack) {
        OtherClientPlayerEntity fake = this.getByName(name);
        return fake != null && stack != null && !stack.isEmpty()
                && fake.getInventory().insertStack(stack.copy());
    }

    @Override
    public void onEnable() {
        if (!this.spawnRequested && this.fakes.isEmpty() && mc.player != null && mc.world != null) {
            this.createFakePlayer(this.nextName());
        }
        this.spawnRequested = false;
        super.onEnable();
    }

    public OtherClientPlayerEntity getByName(String name) {
        String normalized = this.normalizeName(name);
        return normalized == null ? null : this.fakes.get(normalized);
    }

    public List<String> getNames() {
        List<String> names = new ArrayList<>();
        for (OtherClientPlayerEntity fake : this.fakes.values()) {
            names.add(fake.getGameProfile().name());
        }
        return List.copyOf(names);
    }

    public boolean isFake(Entity entity) {
        return entity != null && this.fakes.containsValue(entity);
    }

    public static boolean isFakePlayer(Entity entity) {
        return INSTANCE != null && INSTANCE.isFake(entity);
    }

    /** Attacks on a fake never reach the server (negative ids); just swing locally. */
    public static void handleAttack(PlayerEntity player, Entity target) {
        if (player != null && target != null && target.isAlive()) {
            player.swingHand(Hand.MAIN_HAND);
            player.resetTicksSinceLastAttack();
        }
    }

    public OtherClientPlayerEntity spawn(String name) {
        if (mc.player != null && mc.world != null) {
            if (!this.enable) {
                this.spawnRequested = true;
                this.setState(true);
            }
            String sanitized = this.sanitizeName(name);
            if (sanitized == null) {
                sanitized = this.nextName();
            }
            return this.getByName(sanitized) != null ? null : this.createFakePlayer(sanitized);
        }
        return null;
    }

    /** Copies your current inventory/equipment onto the fake (Dimasik's "copy" action). */
    public boolean removeByName(String name) {
        OtherClientPlayerEntity fake = this.getByName(name);
        if (fake != null && mc.player != null) {
            this.copyInventory(fake);
            return true;
        }
        return false;
    }

    private String sanitizeName(String name) {
        if (name != null && !name.isBlank()) {
            String cleaned = name.trim().replaceAll("[^A-Za-z0-9_]", "");
            return cleaned.isEmpty() ? null : cleaned.substring(0, Math.min(16, cleaned.length()));
        }
        return null;
    }

    public boolean remove(String name) {
        String normalized = this.normalizeName(name);
        if (normalized == null) return false;
        OtherClientPlayerEntity fake = this.fakes.remove(normalized);
        if (fake == null) return false;
        fake.remove(Entity.RemovalReason.DISCARDED);
        return true;
    }

    public boolean equipItem(String name, EquipmentSlot slot, ItemStack stack) {
        OtherClientPlayerEntity fake = this.getByName(name);
        if (fake != null && slot != null && stack != null) {
            fake.equipStack(slot, stack.copy());
            return true;
        }
        return false;
    }

    @EventInit
    public void onTick(EventUpdate event) {
        if (!this.fakes.isEmpty()) {
            if (mc.world != null && this.level == mc.world) {
                this.fakes.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().isRemoved());
            } else {
                this.removeAll();
            }
        }
    }

    public int removeAll() {
        int removed = this.fakes.size();
        for (OtherClientPlayerEntity fake : this.fakes.values()) {
            if (fake != null && !fake.isRemoved()) {
                fake.remove(Entity.RemovalReason.DISCARDED);
            }
        }
        this.fakes.clear();
        this.level = null;
        return removed;
    }

    private void copyInventory(OtherClientPlayerEntity fake) {
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            fake.getInventory().setStack(i, mc.player.getInventory().getStack(i).copy());
        }
        for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
            fake.equipStack(slot, mc.player.getEquippedStack(slot).copy());
        }
    }

    private String normalizeName(String name) {
        String sanitized = this.sanitizeName(name);
        return sanitized == null ? null : sanitized.toLowerCase(Locale.ROOT);
    }

    @Override
    public void onDisable() {
        this.removeAll();
        super.onDisable();
    }

    private OtherClientPlayerEntity createFakePlayer(String name) {
        UUID uuid = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        OtherClientPlayerEntity fake = new OtherClientPlayerEntity(mc.world, new GameProfile(uuid, name));

        while (mc.world.getEntityById(nextEntityId) != null) {
            nextEntityId--;
        }
        fake.setId(nextEntityId--);
        fake.refreshPositionAndAngles(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                mc.player.getYaw(), mc.player.getPitch());
        fake.headYaw = mc.player.getHeadYaw();
        fake.bodyYaw = mc.player.bodyYaw;
        fake.setHealth(mc.player.getHealth());
        fake.setAbsorptionAmount(mc.player.getAbsorptionAmount());
        this.copyInventory(fake);
        mc.world.addEntity(fake);
        this.fakes.put(this.normalizeName(name), fake);
        this.level = mc.world;
        return fake;
    }
}
