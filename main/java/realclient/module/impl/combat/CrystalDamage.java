package realclient.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.Difficulty;

/** End crystal damage (power 6) with an optional block treated as obsidian or as air (SantaClient port). */
@Environment(EnvType.CLIENT)
final class CrystalDamage {
    private CrystalDamage() {
    }

    static float damage(Vec3d explosion, PlayerEntity target) {
        return damage(explosion, target, null, null);
    }

    /** As if obsidian stood at {@code block}. */
    static float withObsidian(Vec3d explosion, PlayerEntity target, BlockPos block) {
        return damage(explosion, target, block, Blocks.OBSIDIAN.getDefaultState());
    }

    /** As if {@code block} was already removed. */
    static float withoutBlock(Vec3d explosion, PlayerEntity target, BlockPos block) {
        return damage(explosion, target, block, Blocks.AIR.getDefaultState());
    }

    private static float damage(Vec3d explosion, PlayerEntity target, BlockPos override, BlockState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || target == null
                || mc.world.getDifficulty() == Difficulty.PEACEFUL || target.isInvulnerable()) return 0.0F;
        double distance = target.squaredDistanceTo(explosion) / 144.0;
        if (distance > 1.0) return 0.0F;
        double impact = (1.0 - distance) * exposure(explosion, target.getBoundingBox(), override, state);
        float damage = (float) Math.floor((impact * impact + impact) / 2.0 * 7.0 * 12.0 + 1.0);
        if (mc.world.getDifficulty() == Difficulty.EASY) damage = Math.min(damage / 2.0F + 1.0F, damage);
        else if (mc.world.getDifficulty() == Difficulty.HARD) damage = damage * 3.0F / 2.0F;

        DamageSource source = mc.world.getDamageSources().explosion(null, mc.player);
        damage = DamageUtil.getDamageLeft(target, damage, source, target.getArmor(),
                (float) target.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));
        var resistance = target.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) {
            damage = Math.max(damage * (25 - (resistance.getAmplifier() + 1) * 5) / 25.0F, 0.0F);
        }
        if (damage <= 0.0F) return 0.0F;
        int protection = protection(target);
        if (protection > 0) damage = DamageUtil.getInflictedDamage(damage, protection);
        return Math.max(damage, 0.0F);
    }

    private static int protection(PlayerEntity target) {
        RegistryEntry<Enchantment> blast = entry(Enchantments.BLAST_PROTECTION);
        RegistryEntry<Enchantment> general = entry(Enchantments.PROTECTION);
        int total = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = target.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            if (blast != null) total += EnchantmentHelper.getLevel(blast, stack) * 2;
            if (general != null) total += EnchantmentHelper.getLevel(general, stack);
        }
        return total;
    }

    private static RegistryEntry<Enchantment> entry(RegistryKey<Enchantment> key) {
        return MinecraftClient.getInstance().world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT)
                .getOptional(key).orElse(null);
    }

    /** Share of sample points of the box that see the explosion. */
    private static float exposure(Vec3d explosion, Box box, BlockPos override, BlockState state) {
        double stepX = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double stepY = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double stepZ = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        double shiftX = (1.0 - Math.floor(1.0 / stepX) * stepX) / 2.0;
        double shiftZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) / 2.0;
        if (stepX < 0.0 || stepY < 0.0 || stepZ < 0.0) return 0.0F;
        int visible = 0;
        int total = 0;
        for (double x = 0.0; x <= 1.0; x += stepX) {
            for (double y = 0.0; y <= 1.0; y += stepY) {
                for (double z = 0.0; z <= 1.0; z += stepZ) {
                    Vec3d point = new Vec3d(MathHelper.lerp(x, box.minX, box.maxX) + shiftX,
                            MathHelper.lerp(y, box.minY, box.maxY), MathHelper.lerp(z, box.minZ, box.maxZ) + shiftZ);
                    if (!blocked(point, explosion, override, state)) visible++;
                    total++;
                }
            }
        }
        return total == 0 ? 0.0F : (float) visible / total;
    }

    private static boolean blocked(Vec3d from, Vec3d to, BlockPos override, BlockState state) {
        var world = MinecraftClient.getInstance().world;
        return BlockView.raycast(from, to, Boolean.TRUE, (context, pos) -> {
            BlockState at = override != null && override.equals(pos) ? state : world.getBlockState(pos);
            return at.getCollisionShape(world, pos).raycast(from, to, pos) != null ? Boolean.TRUE : null;
        }, context -> Boolean.FALSE);
    }
}
