package realclient.zenith;

import it.unimi.dsi.fastutil.floats.Float2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.PowderSnowBlock;
import net.minecraft.block.ScaffoldingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.EnchantmentEffectComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.enchantment.effect.EnchantmentEffectEntry;
import net.minecraft.enchantment.effect.EnchantmentValueEffect;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.condition.AllOfLootCondition;
import net.minecraft.loot.condition.AlternativeLootCondition;
import net.minecraft.loot.condition.AnyOfLootCondition;
import net.minecraft.loot.condition.DamageSourcePropertiesLootCondition;
import net.minecraft.loot.condition.InvertedLootCondition;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.predicate.TagPredicate;
import net.minecraft.predicate.entity.DamageSourcePredicate;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos.Mutable;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

public final class DamageCalculator implements MinecraftAccess {
    private boolean flag2;
    public static final float VALUE_6_0 = 6.0F;
    public static final float VALUE_5_0 = 5.0F;
    private static final EquipmentSlot[] EQUIPMENT_SLOT = new EquipmentSlot[]{
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final BlockState state = Blocks.OBSIDIAN.getDefaultState();
    private static final int VALUE_40 = 40;
    private static final int VALUE_20 = 20;
    private static final int VALUE_16384 = 16384;
    private static final byte VALUE = 0;
    private static final byte VALUE_12 = 1;
    private static final byte VALUE_22 = 2;
    private static final byte VALUE_0 = 0;
    private static final byte VALUE_1 = 1;
    private static final byte VALUE_2 = 2;
    private static Field field;
    private static boolean flag;
    private final Map<DamageCalculator.ExplosionKey, DamageCalculator.BlockCache> blockCacheByExplosionKey = new HashMap<>();
    private final Int2ObjectOpenHashMap<DamageCalculator.DamageContext> int2ObjectOpenHashMap = new Int2ObjectOpenHashMap<>();
    private final DamageCalculator.ExposureRaycaster exposureRaycaster = new DamageCalculator.ExposureRaycaster();
    private final Random random = Random.create(0L);
    private WeakReference<ClientWorld> weakReference = new WeakReference<>(null);
    private int value4;
    private int value2;
    private int value3;
    private DynamicRegistryManager dynamicRegistryManager;
    private RegistryEntry<Enchantment> registryEntry;
    private RegistryEntry<Enchantment> registryEntry3;
    private RegistryEntry<DamageType> registryEntry2;
    private RegistryEntry<DamageType> registryEntry4;

    public void handleFlag(boolean flag5) {
        if (this.flag2 != flag5) {
            this.flag2 = flag5;
            this.reset();
        }
    }

    public void reset() {
        this.blockCacheByExplosionKey.clear();
        this.value3 = 0;
        this.int2ObjectOpenHashMap.clear();
    }

    public void handleValue(int value17) {
        this.int2ObjectOpenHashMap.clear();
        this.clear();
        if (this.value3 > 0) {
            this.blockCacheByExplosionKey.values().removeIf(blockCache -> blockCache.flag3);
            this.value3 = 0;
        }

        if (value17 < this.value4) {
            this.run();
            this.value2 = value17;
        } else if (value17 - this.value2 >= 20) {
            this.value2 = value17;
            int value18 = value17 - 40;
            this.blockCacheByExplosionKey.values().removeIf(blockCache2 -> blockCache2.value5 < value18);
        }

        if (this.blockCacheByExplosionKey.size() > 16384) {
            int value19 = value17 - 1;
            this.blockCacheByExplosionKey.values().removeIf(blockCache3 -> blockCache3.value5 < value19);
            if (this.blockCacheByExplosionKey.size() > 16384) {
                this.blockCacheByExplosionKey.clear();
            }
        }

        this.value4 = value17;
    }

    public void removeIf(BlockPos fromLong) {
        if (fromLong != null && !this.blockCacheByExplosionKey.isEmpty()) {
            int x = fromLong.getX();
            int y = fromLong.getY();
            int z = fromLong.getZ();
            this.blockCacheByExplosionKey.values().removeIf(blockCache -> blockCache.isValidValue(x, y, z));
        }
    }

    public void run() {
        this.blockCacheByExplosionKey.clear();
        this.value3 = 0;
    }

    public float computeValue5(Vec3d entityPos, float power, LivingEntity player, Box box, BlockPos immutable, BlockPos pos3) {
        return this.getId2(player, this.computeValue10(entityPos, power, player, box, immutable, pos3));
    }

    public float computeValue6(Vec3d vec3, float value17, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3) {
        return this.getId2(entity2, this.computeValue11(vec3, value17, entity2, box, pos3, pos4, state3));
    }

    public float distanceTo(Vec3d vec3, float value17, LivingEntity player, Box box) {
        return this.getId2(player, this.computeValue9(vec3, value17, player, box));
    }

    public float computeValue10(Vec3d position, float power, LivingEntity player, Box potential, BlockPos air, BlockPos pos3) {
        return this.distanceTo2(position, power, player, potential, air, pos3, null, true);
    }

    public float computeValue11(Vec3d vec3, float value17, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3) {
        return this.distanceTo2(vec3, value17, entity2, box, pos3, pos4, state3, true);
    }

    public float computeValue9(Vec3d position, float value17, LivingEntity player, Box box) {
        return this.distanceTo2(position, value17, player, box, null, null, null, false);
    }

    public boolean isValidVec(Vec3d position, float value17, LivingEntity player, Box box, BlockPos pos3, BlockPos pos4, float min) {
        return this.isNaN(position, value17, player, box, pos3, pos4, null, min);
    }

    public boolean isNaN(Vec3d vec3, float value17, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3, float value18) {
        if (Float.isNaN(value18)) {
            return false;
        } else if (entity2 != null && box != null && mc.world != null && !entity2.isRemoved()) {
            double value19 = value17 * 2.0;
            Vec3d vec4 = new Vec3d((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
            double distance = vec4.distanceTo(vec3) / value19;
            if (distance > 1.0) {
                return 0.0F >= value18;
            } else {
                boolean flag5 = entity2 instanceof PlayerEntity;
                if (this.getId2(entity2, this.getDifficulty2(distance, value19, flag5, 1.0F)) < value18) {
                    return false;
                } else if (this.getId2(entity2, this.getDifficulty2(distance, value19, flag5, 0.0F)) >= value18) {
                    return true;
                } else {
                    DamageCalculator.BlockCache blockCache = this.computeBlockCache(vec3, entity2, box, pos3, pos4, state3);
                    if (blockCache == null) {
                        return false;
                    } else if (blockCache.flag4) {
                        return this.getId2(entity2, this.getDifficulty2(distance, value19, flag5, blockCache.value())) >= value18;
                    } else {
                        int value20 = this.computeValue2(entity2, distance, value19, flag5, blockCache.value10, value18);
                        if (blockCache.value8 < value20 && blockCache.value8 + blockCache.value10 - blockCache.value13 >= value20
                            )
                         {
                            this.handleBlockCache(blockCache, value20);
                        }

                        return blockCache.value8 >= value20;
                    }
                }
            }
        } else {
            return 0.0F >= value18;
        }
    }

    public float getId3(LivingEntity entity2, float value17) {
        if (entity2 != null && !(value17 <= 0.0F)) {
            DamageCalculator.DamageContext id = this.getId(entity2);
            if (id.float2FloatOpenHashMap == null) {
                id.float2FloatOpenHashMap = new Float2FloatOpenHashMap();
            } else if (id.float2FloatOpenHashMap.containsKey(value17)) {
                return id.float2FloatOpenHashMap.get(value17);
            }

            float value18 = this.computeValue8(entity2, value17, null, 1.0F);
            id.float2FloatOpenHashMap.put(value17, value18);
            return value18;
        } else {
            return 0.0F;
        }
    }

    public float getId2(LivingEntity player, float value17) {
        if (player != null && !(value17 <= 0.0F)) {
            DamageCalculator.DamageContext id = this.getId(player);
            float value18 = id.computeValue14(value17) * id.value6;
            value18 = computeValue12(value18, id.getRegistryManager());
            return Math.max(0.0F, value18);
        } else {
            return 0.0F;
        }
    }

    public float computeValue(LivingEntity entity2, float value17, RegistryEntry<DamageType> registryEntry5) {
        if (registryEntry5 == null) {
            return this.getId2(entity2, value17);
        } else if (entity2 != null && !(value17 <= 0.0F)) {
            DamageCalculator.DamageContext id = this.getId(entity2);
            float value18 = registryEntry5.isIn(DamageTypeTags.BYPASSES_ARMOR) ? value17 : id.computeValue14(value17);
            if (registryEntry5.isIn(DamageTypeTags.BYPASSES_EFFECTS)) {
                return Math.max(0.0F, value18);
            } else {
                if (!registryEntry5.isIn(DamageTypeTags.BYPASSES_RESISTANCE)) {
                    value18 *= id.value6;
                }

                return !(value18 <= 0.0F) && !registryEntry5.isIn(DamageTypeTags.BYPASSES_ENCHANTMENTS)
                    ? Math.max(0.0F, computeValue12(value18, id.getRegistryManager2(registryEntry5)))
                    : Math.max(0.0F, value18);
            }
        } else {
            return 0.0F;
        }
    }

    public float getId4(LivingEntity entity2, float value17) {
        if (entity2 != null && !(value17 <= 0.0F)) {
            DamageCalculator.DamageContext id = this.getId(entity2);
            float value18 = id.computeValue14(value17) * id.value6;
            return Math.max(0.0F, computeValue12(value18, id.getRegistryManager3()));
        } else {
            return 0.0F;
        }
    }

    public float computeValue13(LivingEntity entity2, float value17) {
        return this.computeValue7(entity2, value17, 1.0F);
    }

    public float computeValue7(LivingEntity entity2, float value17, float value18) {
        return this.computeValue8(entity2, value17, null, value18);
    }

    public float computeValue3(LivingEntity entity2, float value17, RegistryEntry<DamageType> registryEntry5, float value18) {
        return this.computeValue8(entity2, value17, registryEntry5, value18);
    }

    private float computeValue8(LivingEntity entity2, float value17, RegistryEntry<DamageType> registryEntry5, float value18) {
        if (entity2 != null && !(value17 <= 0.0F)) {
            float value19 = value17;

            while (this.computeValue(entity2, value19, registryEntry5) * value18 < value17 && value19 < 10000.0F) {
                value19 *= 2.0F;
            }

            float value20 = value19 == value17 ? 0.0F : value19 * 0.5F;

            for (int i = 0; i < 24; i++) {
                float value21 = (value20 + value19) * 0.5F;
                if (this.computeValue(entity2, value21, registryEntry5) * value18 < value17) {
                    value20 = value21;
                } else {
                    value19 = value21;
                }
            }

            return value19;
        } else {
            return 0.0F;
        }
    }

    private float distanceTo2(Vec3d vec3, float value17, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3, boolean flag5) {
        if (entity2 != null && box != null && mc.world != null && !entity2.isRemoved()) {
            double value18 = value17 * 2.0;
            Vec3d vec4 = new Vec3d((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
            double distance = vec4.distanceTo(vec3) / value18;
            if (distance > 1.0) {
                return 0.0F;
            } else {
                float value19 = flag5 ? this.value2(vec3, entity2, box, pos3, pos4, state3) : 1.0F;
                return this.getDifficulty2(distance, value18, entity2 instanceof PlayerEntity, value19);
            }
        } else {
            return 0.0F;
        }
    }

    private float getDifficulty2(double value17, double value18, boolean flag5, float value19) {
        double value20 = (1.0 - value17) * Math.max(0.0, (double)value19);
        float difficulty = (float)((value20 * value20 + value20) / 2.0 * 7.0 * value18 + 1.0);
        if (flag5) {
            difficulty = this.getDifficulty(difficulty);
        }

        return Math.max(0.0F, difficulty);
    }

    private int computeValue2(LivingEntity entity2, double value17, double value18, boolean flag5, int max, float value19) {
        int value20 = MathHelper.clamp(this.getDifficulty3(entity2, value17, value18, flag5, max, value19), 1, max);

        while (value20 > 1 && this.getId2(entity2, this.getDifficulty2(value17, value18, flag5, (float)(value20 - 1) / max)) >= value19) {
            value20--;
        }

        while (value20 < max && this.getId2(entity2, this.getDifficulty2(value17, value18, flag5, (float)value20 / max)) < value19) {
            value20++;
        }

        return value20;
    }

    private int getDifficulty3(LivingEntity entity2, double value17, double value18, boolean flag5, int max, float value19) {
        double value20 = this.getId3(entity2, value19);
        if (flag5 && !this.flag2) {
            value20 = switch (mc.world.getDifficulty()) {
                case PEACEFUL -> Double.POSITIVE_INFINITY;
                case EASY -> value20 <= 2.0 ? value20 : (value20 - 1.0) * 2.0;
                case NORMAL -> value20;
                case HARD -> value20 / 1.5;
            };
        }

        double value21 = (value20 - 1.0) * 2.0 / (7.0 * value18);
        double value22 = value21 <= 0.0 ? 0.0 : (Math.sqrt(1.0 + 4.0 * value21) - 1.0) * 0.5;
        double value23 = value22 / Math.max(1.0E-9, 1.0 - value17);
        return !(value23 < 2.0) ? max : (int)Math.ceil(value23 * max);
    }

    private float value2(Vec3d vec3, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3) {
        DamageCalculator.BlockCache blockCache = this.computeBlockCache(vec3, entity2, box, pos3, pos4, state3);
        if (blockCache == null) {
            return 0.0F;
        } else {
            if (!blockCache.flag4) {
                this.handleBlockCache(blockCache, 0);
            }

            return blockCache.value();
        }
    }

    private DamageCalculator.BlockCache computeBlockCache(Vec3d vec3, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3) {
        this.clear();
        BlockPos pos5 = pos3 == null ? null : pos3.toImmutable();
        BlockPos pos6 = pos4 == null ? null : pos4.toImmutable();
        BlockState state4 = pos4 == null ? null : (state3 == null ? state : state3);
        DamageCalculator.ExplosionKey explosionKey = new DamageCalculator.ExplosionKey(entity2.getId(), vec3, box, pos5, pos6, state4);
        DamageCalculator.BlockCache blockCache = this.blockCacheByExplosionKey.get(explosionKey);
        if (blockCache != null) {
            blockCache.value5 = this.value4;
            if (!blockCache.flag4) {
                this.exposureRaycaster.isValidWorld(mc.world, vec3, entity2, box, pos5, pos6, state4);
            }

            return blockCache;
        } else if (!this.exposureRaycaster.isValidWorld(mc.world, vec3, entity2, box, pos5, pos6, state4)) {
            return null;
        } else {
            blockCache = new DamageCalculator.BlockCache(
                MathHelper.floor(Math.min(box.minX, vec3.x)) - 1,
                MathHelper.floor(Math.min(box.minY, vec3.y)) - 1,
                MathHelper.floor(Math.min(box.minZ, vec3.z)) - 1,
                MathHelper.floor(Math.max(box.maxX, vec3.x)) + 1,
                MathHelper.floor(Math.max(box.maxY, vec3.y)) + 1,
                MathHelper.floor(Math.max(box.maxZ, vec3.z)) + 1,
                this.exposureRaycaster.computeValue18(),
                this.value4
            );
            this.blockCacheByExplosionKey.put(explosionKey, blockCache);
            return blockCache;
        }
    }

    private void handleBlockCache(DamageCalculator.BlockCache blockCache, int value17) {
        DamageCalculator.ExposureRaycaster exposureRaycaster2 = this.exposureRaycaster;
        if (blockCache.value14 == 0) {
            blockCache.value14 = (byte)(exposureRaycaster2.check2() ? 1 : 2);
        }

        boolean flag5 = blockCache.value14 == 1;
        int value18 = blockCache.value10;
        if (value17 <= 0 && blockCache.value13 == 0) {
            int value19 = 0;

            for (int i = 0; i < value18; i++) {
                if (exposureRaycaster2.isValidValue(i, flag5)) {
                    value19++;
                }
            }

            blockCache.value8 = value19;
            blockCache.value13 = value18;
        } else {
            if (blockCache.values == null) {
                blockCache.values = new long[value18 + 63 >>> 6];
            }

            for (int i2 = 0; i2 < value18; i2++) {
                long value20 = 1L << i2;
                int value21 = i2 >>> 6;
                if ((blockCache.values[value21] & value20) == 0L) {
                    blockCache.values[value21] = blockCache.values[value21] | value20;
                    blockCache.value13++;
                    if (exposureRaycaster2.isValidValue(i2, flag5)) {
                        blockCache.value8++;
                    }

                    if (value17 > 0 && (blockCache.value8 >= value17 || blockCache.value8 + value18 - blockCache.value13 < value17)) {
                        break;
                    }
                }
            }
        }

        if (blockCache.value13 == value18) {
            blockCache.flag4 = true;
            blockCache.values = null;
        }

        if (exposureRaycaster2.flag3 && !blockCache.flag3) {
            blockCache.flag3 = true;
            this.value3++;
        }
    }

    private void clear() {
        ClientWorld referent = mc.world;
        if (this.weakReference.get() != referent) {
            this.run();
            this.int2ObjectOpenHashMap.clear();
            this.weakReference = new WeakReference<>(referent);
        }
    }

    private float getDifficulty(float value17) {
        if (this.flag2) {
            return value17;
        } else {
            return switch (mc.world.getDifficulty()) {
                case PEACEFUL -> 0.0F;
                case EASY -> Math.min(value17 / 2.0F + 1.0F, value17);
                case NORMAL -> value17;
                case HARD -> value17 * 1.5F;
            };
        }
    }

    private static float computeValue12(float value17, float registryManager) {
        return value17 * (1.0F - MathHelper.clamp(registryManager, 0.0F, 20.0F) / 25.0F);
    }

    private DamageCalculator.DamageContext getId(LivingEntity entity2) {
        DamageCalculator.DamageContext damageContext = this.int2ObjectOpenHashMap.get(entity2.getId());
        if (damageContext == null || damageContext.entity != entity2) {
            damageContext = new DamageCalculator.DamageContext(entity2);
            this.int2ObjectOpenHashMap.put(entity2.getId(), damageContext);
        }

        return damageContext;
    }

    private float getSeed(LivingEntity entity2, RegistryEntry<DamageType> registryEntry5, boolean isIn) {
        try {
            this.random.setSeed(0L);
            float inputValue = 0.0F;

            for (EquipmentSlot slot : EquipmentSlot.VALUES) {
                ItemStack equippedStack = entity2.getEquippedStack(slot);
                if (!equippedStack.isEmpty()) {
                    ItemEnchantmentsComponent itemEnchantmentsComponent = equippedStack.get(DataComponentTypes.ENCHANTMENTS);
                    if (itemEnchantmentsComponent != null && !itemEnchantmentsComponent.isEmpty()) {
                        for (Entry enchantmentEntry : itemEnchantmentsComponent.getEnchantmentEntries()) {
                            net.minecraft.registry.entry.RegistryEntry<net.minecraft.enchantment.Enchantment> key = (RegistryEntry)enchantmentEntry.getKey();
                            if (((Enchantment)key.value()).slotMatches(slot)) {
                                int intValue = enchantmentEntry.getIntValue();

                                for (EnchantmentEffectEntry enchantmentEffectEntry : ((Enchantment)key.value()).getEffect(EnchantmentEffectComponentTypes.DAMAGE_PROTECTION)) {
                                    if (this.matchesKey(enchantmentEffectEntry, key, registryEntry5, isIn)) {
                                        inputValue = ((EnchantmentValueEffect)enchantmentEffectEntry.effect()).apply(intValue, this.random, inputValue);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            return inputValue;
        } catch (RuntimeException e) {
            return this.getEquippedStack(entity2, isIn);
        }
    }

    private float getEquippedStack(LivingEntity entity2, boolean flag5) {
        int value17 = 0;

        for (EquipmentSlot slot : EQUIPMENT_SLOT) {
            ItemStack equippedStack = entity2.getEquippedStack(slot);
            if (!equippedStack.isEmpty()) {
                if (this.registryEntry != null) {
                    value17 += EnchantmentHelper.getLevel(this.registryEntry, equippedStack);
                }

                if (flag5 && this.registryEntry3 != null) {
                    value17 += EnchantmentHelper.getLevel(this.registryEntry3, equippedStack) * 2;
                }
            }
        }

        return value17;
    }

    private boolean matchesKey(
        EnchantmentEffectEntry<EnchantmentValueEffect> enchantmentEffectEntry, RegistryEntry<Enchantment> key, RegistryEntry<DamageType> registryEntry5, boolean flag5
    ) {
        java.util.Optional<net.minecraft.loot.condition.LootCondition> requirements = enchantmentEffectEntry.requirements();
        byte value17 = requirements.isEmpty() ? 1 : this.term((LootCondition)requirements.get(), registryEntry5, flag5);
        if (value17 != 2) {
            return value17 == 1;
        } else {
            return key.matchesKey(Enchantments.PROTECTION) ? true : flag5 && key.matchesKey(Enchantments.BLAST_PROTECTION);
        }
    }

    private byte term(LootCondition term, RegistryEntry<DamageType> registryEntry5, boolean flag5) {
        if (!(term instanceof DamageSourcePropertiesLootCondition var4)) {
            if (term instanceof InvertedLootCondition var11) {
                byte term2 = this.term(var11.term(), registryEntry5, flag5);
                return (byte)(term2 == 2 ? 2 : (term2 == 1 ? 0 : 1));
            } else if (!(term instanceof AllOfLootCondition) && !(term instanceof AnyOfLootCondition)) {
                return 2;
            } else {
                java.util.List<net.minecraft.loot.condition.LootCondition> declaredFields = getDeclaredFields((AlternativeLootCondition)term);
                if (declaredFields == null) {
                    return 2;
                } else {
                    boolean flag6 = term instanceof AllOfLootCondition;
                    int value17 = flag6 ? 1 : 0;

                    for (LootCondition declaredField : (Iterable<LootCondition>) (Iterable<?>) (declaredFields)) {
                        byte term3 = this.term(declaredField, registryEntry5, flag5);
                        value17 = flag6 ? and((byte)value17, term3) : or((byte)value17, term3);
                    }

                    return (byte)value17;
                }
            }
        } else if (var4.predicate().isEmpty()) {
            return 1;
        } else {
            DamageSourcePredicate damageSourcePredicate = (DamageSourcePredicate)var4.predicate().get();
            byte and = 1;

            for (TagPredicate tag : damageSourcePredicate.tags()) {
                byte value18 = computeValue4(registryEntry5, tag.tag(), flag5);
                and = and(and, (byte)(value18 == 2 ? 2 : (value18 == 1 == tag.expected() ? 1 : 0)));
            }

            if (damageSourcePredicate.directEntity().isPresent() || damageSourcePredicate.sourceEntity().isPresent() || damageSourcePredicate.isDirect().isPresent()) {
                and = and(and, (byte)2);
            }

            return and;
        }
    }

    private static byte computeValue4(RegistryEntry<DamageType> registryEntry5, TagKey<DamageType> tag, boolean flag5) {
        if (registryEntry5 != null) {
            return (byte)(registryEntry5.isIn(tag) ? 1 : 0);
        } else if (tag.equals(DamageTypeTags.IS_EXPLOSION)) {
            return (byte)(flag5 ? 1 : 0);
        } else {
            return (byte)(tag.equals(DamageTypeTags.BYPASSES_INVULNERABILITY) ? 0 : 2);
        }
    }

    private static byte and(byte value17, byte value18) {
        if (value17 != 0 && value18 != 0) {
            return (byte)(value17 != 2 && value18 != 2 ? 1 : 2);
        } else {
            return 0;
        }
    }

    private static byte or(byte value17, byte value18) {
        if (value17 != 1 && value18 != 1) {
            return (byte)(value17 != 2 && value18 != 2 ? 0 : 2);
        } else {
            return 1;
        }
    }

    private static List<LootCondition> getDeclaredFields(AlternativeLootCondition alternativeLootCondition) {
        if (!flag) {
            flag = true;

            try {
                for (Field declaredField : AlternativeLootCondition.class.getDeclaredFields()) {
                    if (List.class.isAssignableFrom(declaredField.getType())) {
                        declaredField.setAccessible(true);
                        field = declaredField;
                        break;
                    }
                }
            } catch (RuntimeException e) {
                field = null;
            }
        }

        if (field == null) {
            return null;
        } else {
            try {
                return (List<LootCondition>)field.get(alternativeLootCondition);
            } catch (RuntimeException | IllegalAccessException e2) {
                return null;
            }
        }
    }

    private void updateRegistryManager() {
        ClientWorld world2 = mc.world;
        if (world2 != null) {
            DynamicRegistryManager registryManager = world2.getRegistryManager();
            if (this.dynamicRegistryManager != registryManager) {
                net.minecraft.registry.Registry<net.minecraft.enchantment.Enchantment> registry = registryManager.getOptional(RegistryKeys.ENCHANTMENT).orElse(null);
                this.registryEntry = registry == null ? null : registry.getOptional(Enchantments.PROTECTION).orElse(null);
                this.registryEntry3 = registry == null ? null : registry.getOptional(Enchantments.BLAST_PROTECTION).orElse(null);
                net.minecraft.registry.Registry<net.minecraft.entity.damage.DamageType> registry2 = registryManager.getOptional(RegistryKeys.DAMAGE_TYPE).orElse(null);
                this.registryEntry2 = registry2 == null ? null : registry2.getOptional(DamageTypes.PLAYER_EXPLOSION).orElse(null);
                this.registryEntry4 = registry2 == null ? null : registry2.getOptional(DamageTypes.PLAYER_ATTACK).orElse(null);
                this.dynamicRegistryManager = registryManager;
            }
        }
    }

    private static final class BlockCache {
        final int value;
        final int value11;
        final int value7;
        final int value6;
        final int value9;
        final int value12;
        final int value10;
        long[] values;
        int value13;
        int value8;
        boolean flag4;
        boolean flag3;
        byte value14 = 0;
        int value5;

        BlockCache(int value17, int value18, int value19, int value20, int value21, int value22, int value23, int value24) {
            this.value = value17;
            this.value11 = value18;
            this.value7 = value19;
            this.value6 = value20;
            this.value9 = value21;
            this.value12 = value22;
            this.value10 = value23;
            this.value5 = value24;
        }

        boolean isValidValue(int x, int y, int z) {
            return x >= this.value
                && x <= this.value6
                && y >= this.value11
                && y <= this.value9
                && z >= this.value7
                && z <= this.value12;
        }

        float value() {
            return this.value10 == 0 ? 0.0F : (float)this.value8 / this.value10;
        }
    }

    private final class DamageContext {
        final LivingEntity entity;
        final float armor;
        final float value5;
        final float value6;
        private boolean flag4;
        private float value;
        private boolean flag3;
        private float seed;
        private Reference2FloatOpenHashMap<RegistryEntry<DamageType>> reference2FloatOpenHashMap;
        Float2FloatOpenHashMap float2FloatOpenHashMap;

        DamageContext(LivingEntity entity2) {
            this.entity = entity2;
            this.armor = entity2.getArmor();
            this.value5 = this.armor > 0.0F ? (float)entity2.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS) : 0.0F;
            StatusEffectInstance statusEffect = entity2.getStatusEffect(StatusEffects.RESISTANCE);
            this.value6 = statusEffect == null ? 1.0F : 1.0F - MathHelper.clamp((statusEffect.getAmplifier() + 1) * 0.2F, 0.0F, 1.0F);
        }

        float computeValue14(float value17) {
            if (this.armor <= 0.0F) {
                return value17;
            } else {
                float value18 = 2.0F + this.value5 / 4.0F;
                float value19 = MathHelper.clamp(this.armor - value17 / value18, this.armor * 0.2F, 20.0F);
                return value17 * (1.0F - value19 / 25.0F);
            }
        }

        float getRegistryManager() {
            if (!this.flag4) {
                DamageCalculator.this.updateRegistryManager();
                this.value = DamageCalculator.this.getSeed(this.entity, DamageCalculator.this.registryEntry2, true);
                this.flag4 = true;
            }

            return this.value;
        }

        float getRegistryManager3() {
            if (!this.flag3) {
                DamageCalculator.this.updateRegistryManager();
                this.seed = DamageCalculator.this.getSeed(
                    this.entity, DamageCalculator.this.registryEntry4, false
                );
                this.flag3 = true;
            }

            return this.seed;
        }

        float getRegistryManager2(RegistryEntry<DamageType> registryEntry5) {
            DamageCalculator.this.updateRegistryManager();
            if (registryEntry5 == DamageCalculator.this.registryEntry2) {
                return this.getRegistryManager();
            } else if (registryEntry5 == DamageCalculator.this.registryEntry4) {
                return this.getRegistryManager3();
            } else {
                if (this.reference2FloatOpenHashMap == null) {
                    this.reference2FloatOpenHashMap = new Reference2FloatOpenHashMap<>();
                } else if (this.reference2FloatOpenHashMap.containsKey(registryEntry5)) {
                    return this.reference2FloatOpenHashMap.getFloat(registryEntry5);
                }

                float seed2 = DamageCalculator.this.getSeed(this.entity, registryEntry5, registryEntry5.isIn(DamageTypeTags.IS_EXPLOSION));
                this.reference2FloatOpenHashMap.put(registryEntry5, seed2);
                return seed2;
            }
        }
    }

    private record ExplosionKey(int entity, Vec3d source, Box box, BlockPos air, BlockPos solid, BlockState solidState) {
    }

    private static final class ExposureRaycaster {
        private static final double VALUE2 = 1.0E-5;
        private static final int VALUE_64 = 64;
        private static final int VALUE_48 = 48;
        private ClientWorld world;
        private LivingEntity entity;
        private ShapeContext shapeContext;
        private Vec3d vec;
        private BlockPos pos;
        private BlockPos pos2;
        private BlockState state2;
        private double[] values2 = new double[4];
        private double[] values = new double[8];
        private double[] values3 = new double[4];
        private int value14;
        private int value9;
        private int value13;
        private int value6;
        private int value12;
        private int value8;
        private int value7;
        private int value10;
        private int value15;
        private final Long2ObjectOpenHashMap<VoxelShape> long2ObjectOpenHashMap = new Long2ObjectOpenHashMap<>();
        private final Mutable mutable = new Mutable();
        private Vec3d vec2;
        private int value11;
        private int value16;
        private int value5;
        private int sign2;
        private int value;
        private int sign;
        boolean flag3;

        boolean isValidWorld(ClientWorld world2, Vec3d vec3, LivingEntity entity2, Box box, BlockPos pos3, BlockPos pos4, BlockState state3) {
            double value17 = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
            double value18 = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
            double value19 = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
            if (!(value17 < 0.0) && !(value18 < 0.0) && !(value19 < 0.0)) {
                int value20 = computeValue17(value17);
                int value21 = computeValue17(value18);
                int value22 = computeValue17(value19);
                if (value20 <= 64 && value21 <= 64 && value22 <= 64) {
                    double value23 = (1.0 - Math.floor(1.0 / value17) * value17) / 2.0;
                    double value24 = (1.0 - Math.floor(1.0 / value19) * value19) / 2.0;
                    this.values2 = computeValues(this.values2, value20, value17, box.minX, box.maxX, value23, true);
                    this.values = computeValues(this.values, value21, value18, box.minY, box.maxY, 0.0, false);
                    this.values3 = computeValues(this.values3, value22, value19, box.minZ, box.maxZ, value24, true);
                    this.value14 = value20;
                    this.value9 = value21;
                    this.value13 = value22;
                    this.world = world2;
                    this.entity = entity2;
                    this.vec = vec3;
                    this.pos = pos3;
                    this.pos2 = pos4;
                    this.state2 = state3;
                    this.shapeContext = null;
                    this.flag3 = false;
                    this.long2ObjectOpenHashMap.clear();
                    this.value6 = MathHelper.floor(Math.min(computeValue16(this.values2, this.value14), vec3.x));
                    this.value12 = MathHelper.floor(Math.min(computeValue16(this.values, this.value9), vec3.y));
                    this.value8 = MathHelper.floor(Math.min(computeValue16(this.values3, this.value13), vec3.z));
                    this.value7 = MathHelper.floor(Math.max(computeValue15(this.values2, this.value14), vec3.x));
                    this.value10 = MathHelper.floor(
                        Math.max(computeValue15(this.values, this.value9), vec3.y)
                    );
                    this.value15 = MathHelper.floor(
                        Math.max(computeValue15(this.values3, this.value13), vec3.z)
                    );
                    return true;
                } else {
                    return false;
                }
            } else {
                return false;
            }
        }

        int computeValue18() {
            return this.value14 * this.value9 * this.value13;
        }

        boolean check2() {
            int value25 = this.value7 - this.value6;
            int value26 = this.value10 - this.value12;
            int value27 = this.value15 - this.value8;
            if (value25 <= 48 && value26 <= 48 && value27 <= 48) {
                long value28 = (long)(value25 + 1) * (value26 + 1) * (value27 + 1);
                if (value28 * 2L > (long)this.computeValue18() * (value25 + value26 + value27 + 1)) {
                    return false;
                } else {
                    for (int i = this.value12; i <= this.value10; i++) {
                        for (int x = this.value6; x <= this.value7; x++) {
                            for (int z = this.value8; z <= this.value15; z++) {
                                if (!this.empty(this.mutable.set(x, i, z)).isEmpty()) {
                                    return false;
                                }
                            }
                        }
                    }

                    return true;
                }
            } else {
                return false;
            }
        }

        boolean isValidValue(int value29, boolean flag5) {
            int value30 = value29 % this.value13;
            int value31 = value29 / this.value13;
            int value32 = value31 % this.value9;
            int value33 = value31 / this.value9;
            Vec3d start = new Vec3d(this.values2[value33], this.values[value32], this.values3[value30]);
            if (flag5 && this.check(start)) {
                return true;
            } else {
                this.vec2 = start;
                return BlockView.raycast(
                    start, this.vec, this, DamageCalculator.ExposureRaycaster::empty2, DamageCalculator.ExposureRaycaster::computeValue14
                );
            }
        }

        private static Boolean computeValue14(DamageCalculator.ExposureRaycaster exposureRaycaster2) {
            return Boolean.TRUE;
        }

        private Boolean empty2(BlockPos pos5) {
            VoxelShape empty = this.empty(pos5);
            return !empty.isEmpty() && empty.raycast(this.vec2, this.vec, pos5) != null ? Boolean.FALSE : null;
        }

        private boolean check(Vec3d start2) {
            if (start2.equals(this.vec)) {
                return true;
            } else {
                double value34 = MathHelper.lerp(-1.0E-7, start2.x, this.vec.x);
                double value35 = MathHelper.lerp(-1.0E-7, start2.y, this.vec.y);
                double value36 = MathHelper.lerp(-1.0E-7, start2.z, this.vec.z);
                this.value11 = MathHelper.floor(value34);
                this.value16 = MathHelper.floor(value35);
                this.value5 = MathHelper.floor(value36);
                this.sign2 = MathHelper.sign(MathHelper.lerp(-1.0E-7, this.vec.x, start2.x) - value34);
                this.value = MathHelper.sign(MathHelper.lerp(-1.0E-7, this.vec.y, start2.y) - value35);
                this.sign = MathHelper.sign(MathHelper.lerp(-1.0E-7, this.vec.z, start2.z) - value36);
                return this.isValidVec2(start2, start2.x, start2.y, start2.z) && this.isValidVec2(start2, this.vec.x, this.vec.y, this.vec.z);
            }
        }

        private boolean isValidVec2(Vec3d start3, double x2, double y, double z2) {
            int value37 = MathHelper.floor(x2 - 1.0E-5);
            int value38 = MathHelper.floor(x2 + 1.0E-5);
            int value39 = MathHelper.floor(y - 1.0E-5);
            int value40 = MathHelper.floor(y + 1.0E-5);
            int value41 = MathHelper.floor(z2 - 1.0E-5);
            int value42 = MathHelper.floor(z2 + 1.0E-5);

            for (int i2 = value37; i2 <= value38; i2++) {
                for (int i3 = value39; i3 <= value40; i3++) {
                    for (int i4 = value41; i4 <= value42; i4++) {
                        if ((
                                i2 < this.value6
                                    || i2 > this.value7
                                    || i3 < this.value12
                                    || i3 > this.value10
                                    || i4 < this.value8
                                    || i4 > this.value15
                            )
                            && isValidValue2(i2, this.value11, this.sign2)
                            && isValidValue2(i3, this.value16, this.value)
                            && isValidValue2(i4, this.value5, this.sign)) {
                            VoxelShape voxelShape = this.asLong(i2, i3, i4);
                            if (!voxelShape.isEmpty() && voxelShape.raycast(start3, this.vec, this.mutable.set(i2, i3, i4)) != null) {
                                return false;
                            }
                        }
                    }
                }
            }

            return true;
        }

        private static boolean isValidValue2(int value43, int value44, int sign3) {
            return sign3 == 0 ? value43 == value44 : (sign3 > 0 ? value43 >= value44 : value43 <= value44);
        }

        private VoxelShape asLong(int x3, int y2, int z3) {
            long longValue = BlockPos.asLong(x3, y2, z3);
            VoxelShape empty2 = this.long2ObjectOpenHashMap.get(longValue);
            if (empty2 == null) {
                empty2 = this.empty(this.mutable.set(x3, y2, z3));
                this.long2ObjectOpenHashMap.put(longValue, empty2);
            }

            return empty2;
        }

        private VoxelShape empty(BlockPos set) {
            if (this.pos != null && this.pos.equals(set)) {
                return VoxelShapes.empty();
            } else {
                BlockState state4 = this.pos2 != null && this.pos2.equals(set)
                    ? this.state2
                    : this.world.getBlockState(set);
                if (state4.isAir()) {
                    return VoxelShapes.empty();
                } else {
                    Block block = state4.getBlock();
                    if (!(block instanceof ScaffoldingBlock) && !(block instanceof PowderSnowBlock) && !(block instanceof FluidBlock)) {
                        return state4.getCollisionShape(this.world, set);
                    } else {
                        if (this.shapeContext == null) {
                            this.shapeContext = ShapeContext.of(this.entity);
                        }

                        if (!(block instanceof FluidBlock) || !(this.entity instanceof PlayerEntity)) {
                            this.flag3 = true;
                        }

                        return state4.getCollisionShape(this.world, set, this.shapeContext);
                    }
                }
            }
        }

        private static int computeValue17(double value45) {
            int value46 = 0;
            double value47 = 0.0;

            while (value47 <= 1.0 && value46 <= 64) {
                value46++;
                value47 += value45;
            }

            return value46;
        }

        private static double[] computeValues(double[] values4, int value48, double value49, double minX, double end, double value50, boolean flag6) {
            double[] values5 = values4.length < value48 ? new double[value48] : values4;
            int value51 = 0;
            double delta = 0.0;

            while (delta <= 1.0 && value51 < value48) {
                double value52 = MathHelper.lerp(delta, minX, end);
                values5[value51++] = flag6 ? value52 + value50 : value52;
                delta += value49;
            }

            return values5;
        }

        private static double computeValue16(double[] values6, int value53) {
            double min = values6[0];

            for (int i5 = 1; i5 < value53; i5++) {
                min = Math.min(min, values6[i5]);
            }

            return min;
        }

        private static double computeValue15(double[] values7, int value54) {
            double max = values7[0];

            for (int i6 = 1; i6 < value54; i6++) {
                max = Math.max(max, values7[i6]);
            }

            return max;
        }
    }
}
