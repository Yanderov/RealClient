package vesence.utils.fakeplayer;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;

/** Фейк-плеер (манекен): точный порт Phobia FakePlayer. */
public class FakePlayer extends OtherClientPlayerEntity {

    private float fakeHealth = 20.0F;

    public void popTotem() {
        this.fakeHealth = 20.0F;
        this.clearStatusEffects();
        this.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        this.handleStatus((byte) 35);
        this.getEntityWorld().playSoundClient(this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1.0F, 1.0F, false);
        this.hurtTime = 10;
        this.maxHurtTime = 10;
    }

    @Override
    public float getAbsorptionAmount() {
        return 0.0F;
    }

    @Override
    public float getHealth() {
        return this.fakeHealth;
    }

    @Override
    public boolean isAlive() {
        return !this.isRemoved();
    }

    @Override
    public SkinTextures getSkin() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return player != null ? player.getSkin() : super.getSkin();
    }

    @Override
    public void tick() {
        super.tick();
        ItemStack itemInHand = this.getStackInHand(Hand.OFF_HAND);
        if (itemInHand.isEmpty() || !itemInHand.isOf(Items.TOTEM_OF_UNDYING)) {
            this.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
        if (this.fakeHealth > 20.0F) {
            this.fakeHealth = 20.0F;
        }
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public void setHealth(float health) {
        this.fakeHealth = Math.max(0.0F, Math.min(20.0F, health));
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    public void applyDamage(float amount) {
        float current = this.fakeHealth;
        float fakeHealth = current - amount;
        if (fakeHealth <= 0.0F) {
            this.popTotem();
        } else {
            this.fakeHealth = fakeHealth;
            this.hurtTime = 10;
            this.maxHurtTime = 10;
            this.getEntityWorld()
                .playSoundClient(
                this.getX(),
                this.getY(),
                this.getZ(),
                SoundEvents.ENTITY_PLAYER_HURT,
                SoundCategory.PLAYERS,
                1.0F,
                (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F,
                false);
        }
    }

    @Override
    public boolean isDead() {
        return false;
    }

    public FakePlayer(ClientWorld level, GameProfile gameProfile) {
        super(level, gameProfile);
        this.fakeHealth = 20.0F;
        this.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
    }
}
