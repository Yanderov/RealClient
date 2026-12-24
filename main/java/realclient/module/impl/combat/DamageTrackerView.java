package realclient.module.impl.combat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Yarn subset of Dimasik's InventoryTrackerView (explosion-damage view) needed by
 * AntiCrystal.calculatePos and AutoTrapState. Exposure sampling, armor/toughness,
 * resistance and enchantment scaling match the source formulas exactly.
 */
@Environment(EnvType.CLIENT)
public final class DamageTrackerView {
    private static final MinecraftClient mc = MinecraftClient.getInstance();
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Map<TargetSnapshot, Float> MAP = new HashMap<>();
    private static final Map<BlockState, Float> MAP_VALUE = new HashMap<>();
    private static boolean enabled;

    private DamageTrackerView() {
    }

    private record TargetSnapshot(int entityId, Vec3d explosion, Box box) {
    }

    public static void clear() {
        MAP.clear();
        MAP_VALUE.clear();
        enabled = true;
    }

    public static void update() {
        enabled = false;
    }

    private static float difficultyFactor(float value) {
        if (mc.world == null) {
            return value;
        }
        return switch (mc.world.getDifficulty()) {
            case PEACEFUL -> 0.0F;
            case EASY -> Math.min(value / 2.0F + 1.0F, value);
            case HARD -> value * 1.5F;
            default -> value;
        };
    }

    public static float evaluateVec(Vec3d vec, LivingEntity entity, Box box, Box otherBox, List<BlockPos> posList, double value) {
        if (vec == null || entity == null || box == null || mc.world == null) {
            return 0.0F;
        }
        if (!entity.isAlive()) {
            return 0.0F;
        }
        Vec3d center = new Vec3d((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
        double delta = center.distanceTo(vec);
        if (delta > value) {
            return 0.0F;
        }
        float alpha = countVec(vec, box, entity, otherBox, posList == null ? List.of() : posList);
        double scale = (1.0 - delta / value) * alpha;
        float offset = (float) ((scale * scale + scale) * 0.5 * 7.0 * value + 1.0);
        offset = armorScale(entity, offset);
        offset = enchantmentScale(entity, offset);
        offset = resistanceScale(entity, offset);
        return Math.max(0.0F, offset);
    }

    public static float estimateVec(Vec3d vec, LivingEntity entity, Box box, Box otherBox, List<BlockPos> posList, double value, boolean flag) {
        if (vec != null && entity != null && box != null && mc.world != null && entity.isAlive()) {
            Vec3d center = new Vec3d((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
            double delta = center.distanceTo(vec);
            if (delta > value) {
                return 0.0F;
            }
            float alpha = flag ? countVec(vec, box, entity, otherBox, posList == null ? List.of() : posList) : 1.0F;
            double scale = (1.0 - delta / value) * alpha;
            float offset = (float) ((scale * scale + scale) * 0.5 * 7.0 * value + 1.0);
            if (entity instanceof PlayerEntity) {
                offset = difficultyFactor(offset);
            }
            offset = armorScale(entity, offset);
            offset = enchantmentScale(entity, offset);
            offset = resistanceScale(entity, offset);
            return Math.max(0.0F, offset);
        }
        return 0.0F;
    }

    public static float measureVec(Vec3d vec, LivingEntity entity, Box box, Box otherBox, List<BlockPos> posList) {
        return evaluateVec(vec, entity, box, otherBox, posList, 12.0);
    }

    public static float resolveVec(Vec3d vec, Entity entity, Box box) {
        return entity instanceof LivingEntity living ? measureVec(vec, living, box, null, List.of()) : 0.0F;
    }

    public static float calculateVec(Vec3d vec, Entity entity) {
        return entity == null ? 0.0F : resolveVec(vec, entity, entity.getBoundingBox());
    }

    public static float countVec(Vec3d vec, Box box, Entity entity, Box otherBox, List<BlockPos> posList) {
        boolean flag = otherBox != null || posList != null && !posList.isEmpty();
        if (!flag && enabled) {
            TargetSnapshot snapshot = new TargetSnapshot(entity.getId(), vec, box);
            Float cached = MAP.get(snapshot);
            if (cached != null) {
                return cached;
            }
            float delta = interpolateVec(vec, box, entity, null, List.of());
            MAP.put(snapshot, delta);
            return delta;
        }
        return interpolateVec(vec, box, entity, otherBox, posList == null ? List.of() : posList);
    }

    private static float interpolateVec(Vec3d vec, Box box, Entity entity, Box otherBox, List<BlockPos> posList) {
        double dx = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double dy = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double dz = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        if (!(dx < 0.0) && !(dy < 0.0) && !(dz < 0.0)) {
            double offX = (1.0 - Math.floor(1.0 / dx) * dx) * 0.5;
            double offZ = (1.0 - Math.floor(1.0 / dz) * dz) * 0.5;
            int visible = 0;
            int total = 0;
            for (double fx = 0.0; fx <= 1.0; fx += dx) {
                for (double fy = 0.0; fy <= 1.0; fy += dy) {
                    for (double fz = 0.0; fz <= 1.0; fz += dz) {
                        Vec3d otherVec = new Vec3d(
                                MathHelper.lerp(fx, box.minX, box.maxX) + offX,
                                MathHelper.lerp(fy, box.minY, box.maxY),
                                MathHelper.lerp(fz, box.minZ, box.maxZ) + offZ);
                        if (isVecValid(otherVec, vec, entity, otherBox, posList)) {
                            visible++;
                        }
                        total++;
                    }
                }
            }
            return total == 0 ? 0.0F : (float) visible / total;
        }
        return 0.0F;
    }

    private static boolean isVecValid(Vec3d from, Vec3d to, Entity entity, Box box, List<BlockPos> posList) {
        if (box != null && box.raycast(from, to).isPresent()) {
            return false;
        }
        Vec3d nextVec = from;
        int count = posList == null ? 0 : posList.size();
        int index = 0;
        while (index <= count) {
            BlockHitResult hit = mc.world.raycast(new RaycastContext(nextVec, to,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
            if (hit == null || hit.getType() == HitResult.Type.MISS) {
                return true;
            }
            if (posList != null && posList.contains(hit.getBlockPos())) {
                Vec3d dir = to.subtract(from).normalize();
                Vec3d past = findVec(hit.getPos(), dir, hit.getBlockPos());
                if (past != null && !(to.subtract(past).dotProduct(dir) <= 0.0)) {
                    nextVec = past;
                    index++;
                    continue;
                }
                return true;
            }
            return false;
        }
        return false;
    }

    private static Vec3d findVec(Vec3d vec, Vec3d otherVec, BlockPos pos) {
        Box box = new Box(pos);
        double value = Double.POSITIVE_INFINITY;
        double delta = 1.0E-8;
        if (otherVec.x > delta) {
            value = Math.min(value, (box.maxX - vec.x) / otherVec.x);
        } else if (otherVec.x < -delta) {
            value = Math.min(value, (box.minX - vec.x) / otherVec.x);
        }
        if (otherVec.y > delta) {
            value = Math.min(value, (box.maxY - vec.y) / otherVec.y);
        } else if (otherVec.y < -delta) {
            value = Math.min(value, (box.minY - vec.y) / otherVec.y);
        }
        if (otherVec.z > delta) {
            value = Math.min(value, (box.maxZ - vec.z) / otherVec.z);
        } else if (otherVec.z < -delta) {
            value = Math.min(value, (box.minZ - vec.z) / otherVec.z);
        }
        return Double.isFinite(value) && !(value < 0.0) ? vec.add(otherVec.multiply(value + 1.0E-4)) : vec.add(otherVec.multiply(1.0E-4));
    }

    private static float armorScale(LivingEntity entity, float value) {
        float armor = entity.getArmor();
        if (armor <= 0.0F) {
            return value;
        }
        float toughness = (float) entity.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.ARMOR_TOUGHNESS);
        float scale = 2.0F + toughness / 4.0F;
        float offset = MathHelper.clamp(armor - value / scale, armor * 0.2F, 20.0F);
        return value * (1.0F - offset / 25.0F);
    }

    private static RegistryEntry<Enchantment> enchantment(RegistryKey<Enchantment> key) {
        if (mc.world == null) {
            return null;
        }
        return mc.world.getRegistryManager().getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT).getEntry(key.getValue()).orElse(null);
    }

    private static int level(RegistryEntry<Enchantment> entry, ItemStack stack) {
        return entry == null ? 0 : EnchantmentHelper.getLevel(entry, stack);
    }

    private static float enchantmentScale(LivingEntity entity, float value) {
        if (mc.world == null) {
            return value;
        }
        RegistryEntry<Enchantment> prot = enchantment(Enchantments.PROTECTION);
        RegistryEntry<Enchantment> blast = enchantment(Enchantments.BLAST_PROTECTION);
        int count = 0;
        for (EquipmentSlot slot : EQUIPMENT_SLOTS) {
            ItemStack stack = entity.getEquippedStack(slot);
            if (!stack.isEmpty()) {
                count += level(prot, stack);
                count += level(blast, stack) * 2;
            }
        }
        count = MathHelper.clamp(count, 0, 20);
        return value * (1.0F - count / 25.0F);
    }

    private static float resistanceScale(LivingEntity entity, float value) {
        var effect = entity.getStatusEffect(StatusEffects.RESISTANCE);
        if (effect == null) {
            return value;
        }
        float delta = MathHelper.clamp((effect.getAmplifier() + 1) * 0.2F, 0.0F, 1.0F);
        return value * (1.0F - delta);
    }

    public static float selectBlockState(BlockState state, BlockPos pos) {
        if (state != null && pos != null && mc.player != null && mc.world != null) {
            Float cached = enabled ? MAP_VALUE.get(state) : null;
            if (cached != null) {
                return cached;
            }
            int count = select(state);
            int index = mc.player.getInventory().getSelectedSlot();
            float delta;
            try {
                if (count >= 0) {
                    mc.player.getInventory().setSelectedSlot(count);
                }
                delta = state.calcBlockBreakingDelta(mc.player, mc.world, pos);
            } finally {
                mc.player.getInventory().setSelectedSlot(index);
            }
            float alpha = delta > 0.0F ? (float) Math.ceil(1.0F / delta) : Float.POSITIVE_INFINITY;
            if (enabled) {
                MAP_VALUE.put(state, alpha);
            }
            return alpha;
        }
        return Float.POSITIVE_INFINITY;
    }

    public static int select(BlockState state) {
        if (state != null && mc.player != null) {
            int count = -1;
            ItemStack best = ItemStack.EMPTY;
            float value = calculateItemStack(best, state);
            for (int i = 0; i < 9; i++) {
                ItemStack other = mc.player.getInventory().getStack(i);
                float delta = calculateItemStack(other, state);
                if (isStackValid(other, best, delta, value, state)) {
                    count = i;
                    best = other;
                    value = delta;
                }
            }
            return count;
        }
        return -1;
    }

    private static boolean isStackValid(ItemStack stack, ItemStack otherStack, float value, float delta, BlockState state) {
        float alpha = 1.0E-4F;
        if (value > delta + alpha) {
            return true;
        }
        if (value + alpha < delta) {
            return false;
        }
        boolean flag = isStackValidFor(stack, state);
        boolean active = isStackValidFor(otherStack, state);
        if (flag != active) {
            return flag;
        }
        if (value <= 1.0F) {
            return false;
        }
        int count = efficiencyLevel(stack);
        int index = efficiencyLevel(otherStack);
        if (count != index) {
            return count > index;
        }
        boolean valid = isShearsNoEfficiency(stack);
        boolean ready = isShearsNoEfficiency(otherStack);
        return valid != ready && !valid;
    }

    private static boolean isStackValidFor(ItemStack stack, BlockState state) {
        return !state.isToolRequired() || stack != null && !stack.isEmpty() && stack.isSuitableFor(state);
    }

    private static boolean isShearsNoEfficiency(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isOf(Items.SHEARS) && efficiencyLevel(stack) == 0;
    }

    private static float calculateItemStack(ItemStack stack, BlockState state) {
        if (stack != null && !stack.isEmpty()) {
            float value = stack.getMiningSpeedMultiplier(state);
            int count = efficiencyLevel(stack);
            if (value > 1.0F && count > 0) {
                value += count * count + 1.0F;
            }
            return value;
        }
        return 1.0F;
    }

    private static int efficiencyLevel(ItemStack stack) {
        if (stack != null && !stack.isEmpty() && mc.world != null) {
            var ench = stack.get(net.minecraft.component.DataComponentTypes.ENCHANTMENTS);
            if (ench == null) {
                return 0;
            }
            RegistryEntry<Enchantment> eff = enchantment(Enchantments.EFFICIENCY);
            return eff == null ? 0 : ench.getLevel(eff);
        }
        return 0;
    }
}
