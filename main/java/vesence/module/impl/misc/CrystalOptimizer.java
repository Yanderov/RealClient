package vesence.module.impl.misc;

import java.util.Set;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.event.GameEvent;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.impl.combat.AutoExplosion;

/** CrystalOptimizer ported from Zenith: crystals die on the client the moment they are hit / hit on right click. */
@IModule(name = "CrystalOptimizer", description = "Мгновенно убирает кристалл у вас после удара", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class CrystalOptimizer extends Module {
    private static final String NORMAL = "Обычный";
    private static final String FOR_CA = "Для CrystalAura";

    private static final Set<Item> VALUABLE = Set.of(
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.NETHERITE_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_PICKAXE, Items.DIAMOND_PICKAXE,
            Items.NETHERITE_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_AXE, Items.DIAMOND_AXE,
            Items.TOTEM_OF_UNDYING, Items.END_CRYSTAL, Items.ENCHANTED_GOLDEN_APPLE, Items.GOLDEN_APPLE,
            Items.ENDER_PEARL, Items.TRIDENT, Items.CROSSBOW, Items.ELYTRA);

    /** Set by CrystalAura so the optimizer knows whether it is running. */
    public static BooleanSupplier crystalAuraActive = () -> false;
    private static CrystalOptimizer instance;

    private final BooleanSetting protectValuableDrops = new BooleanSetting("Защита ценных дропов", true);
    private final ModeSetting mode = new ModeSetting("Режим", NORMAL, NORMAL, FOR_CA);

    public CrystalOptimizer() {
        instance = this;
        this.addSettings(new Setting[]{protectValuableDrops, mode});
    }

    public static CrystalOptimizer getInstance() {
        return instance;
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mode.is(FOR_CA) || mc.player == null || mc.world == null || mc.interactionManager == null) return;
        EndCrystalEntity crystal = findCrystal();
        if (crystal != null && mc.options.useKey.isPressed()) {
            ((vesence.mixin.MinecraftClientAccessor) mc).setItemUseCooldown(0);
            mc.interactionManager.attackEntity(mc.player, crystal);
            mc.player.swingHand(Hand.MAIN_HAND);
        }
    }

    /** Called after the player hit an entity. */
    public static void onAttack(Entity target) {
        CrystalOptimizer self = instance;
        if (self == null || !self.enable || !(target instanceof EndCrystalEntity crystal)) return;
        if (AutoExplosion.isProtectedCrystal(crystal)) return;
        if (self.mode.is(FOR_CA)) {
            self.discard(crystal);
        } else if (!crystalAuraActive.getAsBoolean() && mc().isOnThread() && !crystal.isRemoved()) {
            crystal.remove(Entity.RemovalReason.DISCARDED);
        }
    }

    private static net.minecraft.client.MinecraftClient mc() {
        return net.minecraft.client.MinecraftClient.getInstance();
    }

    private void discard(EndCrystalEntity crystal) {
        if (!mc.isOnThread() || mc.player == null || crystal.getEntityWorld() != mc.world || crystal.isRemoved()) return;
        if (attackDamage() > 0.0) {
            crystal.remove(Entity.RemovalReason.KILLED);
            crystal.emitGameEvent(GameEvent.ENTITY_DIE);
        }
    }

    private double attackDamage() {
        double base = mc.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        double[] held = {0.0};
        mc.player.getMainHandStack().applyAttributeModifiers(EquipmentSlot.MAINHAND, (entry, modifier) -> {
            if (EntityAttributes.ATTACK_DAMAGE.equals(entry)) held[0] += modifier.value();
        });
        StatusEffectInstance strength = mc.player.getStatusEffect(StatusEffects.STRENGTH);
        StatusEffectInstance weakness = mc.player.getStatusEffect(StatusEffects.WEAKNESS);
        double plus = strength == null ? 0.0 : 3.0 * (strength.getAmplifier() + 1);
        double minus = weakness == null ? 0.0 : 4.0 * (weakness.getAmplifier() + 1);
        return Math.max(0.0, base + held[0] + plus - minus);
    }

    private EndCrystalEntity findCrystal() {
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity crystal
                    && mc.player.distanceTo(crystal) <= 3.0F
                    && looksAt(crystal)
                    && !AutoExplosion.isProtectedCrystal(crystal)
                    && (!protectValuableDrops.get() || !valuableDropsNear(crystal.getBlockPos()))) {
                return crystal;
            }
        }
        return null;
    }

    private boolean looksAt(EndCrystalEntity crystal) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(mc.player.getRotationVec(1.0F).multiply(3.0));
        EntityHitResult hit = ProjectileUtil.getEntityCollision(mc.world, mc.player, eye, end,
                new Box(eye, end).expand(1.0), entity -> entity == crystal, 0.3F);
        if (hit != null) return true;
        BlockHitResult ray = mc.world.raycast(new RaycastContext(eye, end,
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        return ray.getType() == HitResult.Type.BLOCK && ray.getBlockPos().equals(crystal.getBlockPos().down());
    }

    private boolean valuableDropsNear(BlockPos pos) {
        Box box = new Box(pos.getX() - 3.0, pos.getY() - 3.0, pos.getZ() - 3.0,
                pos.getX() + 4.0, pos.getY() + 5.0, pos.getZ() + 4.0);
        return mc.world.getOtherEntities(null, box).stream()
                .filter(ItemEntity.class::isInstance)
                .map(ItemEntity.class::cast)
                .map(item -> item.getStack().getItem())
                .anyMatch(VALUABLE::contains);
    }
}
