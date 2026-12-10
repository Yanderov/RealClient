package vesence.utils.fakeplayer;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.Entity.RemovalReason;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import vesence.module.impl.combat.newreleon.NEWAttackAura;
import vesence.utils.chat.ClientChat;

/** Управление фейк-плеером: порт Phobia FakePlayers. */
public final class FakePlayers {

    private static FakePlayer fakePlayer;

    public static final int FAKE_PLAYER_ID = -99999;

    public static void createElytra() {
        create(true);
    }

    public static boolean isTargetingFake() {
        if (isSpawned() && fakePlayer != null) {
            NEWAttackAura aura = NEWAttackAura.getInstance();
            return aura != null && aura.isEnabled() && isFakePlayer(aura.getTarget());
        } else {
            return false;
        }
    }

    public static void clear() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (fakePlayer != null || client.world != null && client.world.getEntityById(FAKE_PLAYER_ID) != null) {
            removeSilent();
            ClientChat.info("FakePlayer", "Fake player removed.");
        } else {
            ClientChat.error("FakePlayer", "Fake player not found.");
        }
    }

    public static void handleAttack(PlayerEntity player, FakePlayer fakePlayer) {
        if (player != null && fakePlayer != null && fakePlayer.isAlive()) {
            player.swingHand(Hand.MAIN_HAND);
            float attackStrengthScale = player.getAttackCooldownProgress(0.5F);
            ItemStack mainHandItem = player.getMainHandStack();
            float damage = 1.0F;
            if (!mainHandItem.isEmpty()) {
                if (mainHandItem.isOf(Items.NETHERITE_SWORD)) {
                    damage = 8.0F;
                } else if (mainHandItem.isOf(Items.DIAMOND_SWORD)) {
                    damage = 7.0F;
                } else if (mainHandItem.isOf(Items.IRON_SWORD)) {
                    damage = 6.0F;
                } else if (mainHandItem.isOf(Items.STONE_SWORD)) {
                    damage = 5.0F;
                } else if (mainHandItem.isOf(Items.WOODEN_SWORD) || mainHandItem.isOf(Items.GOLDEN_SWORD)) {
                    damage = 4.0F;
                } else if (mainHandItem.isOf(Items.NETHERITE_AXE)) {
                    damage = 10.0F;
                } else if (mainHandItem.isOf(Items.DIAMOND_AXE)) {
                    damage = 9.0F;
                } else if (mainHandItem.isOf(Items.IRON_AXE) || mainHandItem.isOf(Items.STONE_AXE) || mainHandItem.isOf(Items.WOODEN_AXE)) {
                    damage = 9.0F;
                } else if (mainHandItem.isOf(Items.MACE)) {
                    damage = 7.0F;
                } else if (mainHandItem.isIn(ItemTags.SWORDS)) {
                    damage = 6.0F;
                } else if (mainHandItem.isIn(ItemTags.AXES)) {
                    damage = 9.0F;
                } else {
                    try {
                        damage = (float) player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
                    } catch (Throwable failure) {
                    }
                }
            }
            float scaled = damage * (0.2F + attackStrengthScale * attackStrengthScale * 0.8F);
            boolean crit = attackStrengthScale > 0.9F
                && player.fallDistance > 0.0
                && !player.isOnGround()
                && !player.isClimbing()
                && !player.isTouchingWater()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !player.hasVehicle()
                && !player.isSprinting();
            if (crit) {
                scaled *= 1.5F;
                fakePlayer.getEntityWorld().playSoundClient(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1.0F, 1.0F);
                player.addCritParticles(fakePlayer);
            } else if (attackStrengthScale > 0.9F) {
                fakePlayer.getEntityWorld().playSoundClient(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1.0F, 1.0F);
            } else {
                fakePlayer.getEntityWorld().playSoundClient(SoundEvents.ENTITY_PLAYER_ATTACK_WEAK, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            fakePlayer.applyDamage(scaled);
            player.resetTicksSinceLastAttack();
        }
    }

    public static boolean isFakePlayer(Entity entity) {
        return entity != null && fakePlayer != null && (entity == fakePlayer || entity.getId() == FAKE_PLAYER_ID);
    }

    public static void create() {
        create(false);
    }

    private FakePlayers() {
    }

    public static FakePlayer getFakePlayer() {
        return fakePlayer;
    }

    public static boolean isSpawned() {
        MinecraftClient client = MinecraftClient.getInstance();
        return fakePlayer != null && fakePlayer.isAlive() && client.world != null && client.world.getEntityById(fakePlayer.getId()) != null;
    }

    private static void create(boolean elytra) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld level = client.world;
        if (player != null && level != null) {
            if (fakePlayer != null || level.getEntityById(FAKE_PLAYER_ID) != null) {
                removeSilent();
            }
            GameProfile gameProfile = player.getGameProfile();
            GameProfile gameProfile2 = new GameProfile(UUID.randomUUID(), gameProfile.name());
            try {
                gameProfile2.properties().putAll(gameProfile.properties());
            } catch (Exception failure) {
            }
            FakePlayer fake = elytra ? new ElytraFakePlayer(
                level,
                gameProfile2,
                player.getX(),
                player.getZ(),
                player.getYaw(),
                player.getY()) : new FakePlayer(level, gameProfile2);
            fake.setId(FAKE_PLAYER_ID);
            if (!elytra) {
                fake.setPosition(player.getX(), player.getY(), player.getZ());
                fake.setYaw(player.getYaw());
                fake.setPitch(player.getPitch());
                fake.headYaw = player.getHeadYaw();
                fake.bodyYaw = player.bodyYaw;
                fake.lastYaw = player.getYaw();
                fake.lastPitch = player.getPitch();
            }
            for (EquipmentSlot equipmentSlot : EquipmentSlot.values()) {
                ItemStack itemBySlot = player.getEquippedStack(equipmentSlot);
                if (!itemBySlot.isEmpty()) {
                    fake.equipStack(equipmentSlot, itemBySlot.copy());
                }
            }
            fake.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            fake.setHealth(20.0F);
            if (fake instanceof ElytraFakePlayer elytraFakePlayer) {
                elytraFakePlayer.prepareFlight();
            }
            level.addEntity(fake);
            fakePlayer = fake;
            ClientChat.info("FakePlayer", "Fake player created at "
                + String.format("%.1f, %.1f, %.1f", fake.getX(), fake.getY(), fake.getZ())
                + " | HP: 20 | Totems: ∞");
            if (elytra) {
                ClientChat.info("FakePlayer", "Flight: 30–40 blocks above ground, climbs and turns | Firework: every 10 seconds");
            }
        } else {
            ClientChat.error("FakePlayer", "World is not loaded!");
        }
    }

    private static void removeSilent() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (fakePlayer != null) {
            if (client.world != null) {
                try {
                    client.world.removeEntity(fakePlayer.getId(), RemovalReason.DISCARDED);
                } catch (Exception failure) {
                }
            }
            fakePlayer.discard();
            fakePlayer = null;
        }
        if (client.world != null) {
            Entity entity = client.world.getEntityById(FAKE_PLAYER_ID);
            if (entity != null) {
                entity.discard();
                try {
                    client.world.removeEntity(FAKE_PLAYER_ID, RemovalReason.DISCARDED);
                } catch (Exception failure2) {
                }
            }
        }
    }
}
