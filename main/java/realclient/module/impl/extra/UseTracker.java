package realclient.module.impl.extra;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PotionItem;
import net.minecraft.network.packet.s2c.play.EntityAnimationS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityAttributesS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import realclient.event.EventInit;
import realclient.event.impl.EventChangeWorld;
import realclient.event.impl.EventPacket;
import realclient.event.lifecycle.ClientTickEvent;
import realclient.mixin.PlayerListHudAccessor;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.MultiBooleanSetting;
import realclient.utils.chat.ClientChat;
import realclient.module.impl.visuals.elements.UseTrackerHudData;
import realclient.utils.render.text.ColorFormat;
import realclient.utils.render.text.RichTextUtil;

/** Independent port of donor's item, totem and server-potion use tracker. */
@Environment(EnvType.CLIENT)
@IModule(name = "UseTracker", description = "Уведомления об использовании предметов игроками", category = Category.MISC, bind = -1)
public final class UseTracker extends Module {
    private static UseTracker instance;

    private final MultiBooleanSetting tracked = new MultiBooleanSetting("Отслеживать использования",
            new BooleanSetting("Тотема", true),
            new BooleanSetting("Potions", true),
            new BooleanSetting("Предмета", true));
    private final BooleanSetting otslezhivatSnesennyeTotemy = new BooleanSetting("Отслеживать снесенные тотемы", true);
    private final List<TrackedEffectBatch> predictedEffects = new ArrayList<>();
    private final Map<Integer, PendingUse> pendingUses = new HashMap<>();
    private final Map<Integer, Long> recentMainHandSwings = new HashMap<>();
    private final Map<Integer, ConsumptionStamp> recentConsumptionReports = new HashMap<>();
    private final Map<Integer, ItemStack> lastKnownTotems = new HashMap<>();
    private final Map<Integer, Long> recentTotemReports = new HashMap<>();

    public UseTracker() {
        instance = this;
        addSettings(tracked, otslezhivatSnesennyeTotemy);
    }

    public static void onPotionParticles(int color, BlockPos position) {
        UseTracker module = instance;
        if (module != null && module.enable && module.tracked.get("Potions")) {
            module.handlePotionParticles(color, position);
        }
    }

    /** Snapshot consumed by NameTag; rendering deliberately stays inside that module. */
    public static List<TrackedPotionEffect> getTrackedPotionEffects(int entityId) {
        UseTracker module = instance;
        if (module == null || !module.enable || !module.tracked.get("Potions")) return List.of();

        List<StatusEffectInstance> effects = module.remainingEffectsFor(entityId);
        if (effects.isEmpty()) return List.of();
        return effects.stream()
                .sorted(Comparator.comparing(effect -> effect.getEffectType().value().getTranslationKey()))
                .map(effect -> new TrackedPotionEffect(
                        effectLine(effect), 0xFF000000 | effect.getEffectType().value().getColor()))
                .toList();
    }

    @EventInit
    private void onTick(ClientTickEvent event) {
        if (mc.world == null || mc.player == null) return;
        pruneTrackedEffects();
        long now = System.currentTimeMillis();
        pruneUseDetectionState(now);
        if (tracked.get("Тотема")) {
            for (PlayerEntity player : mc.world.getPlayers()) cacheTotem(player);
        }
        if (!tracked.get("Предмета")) {
            pendingUses.clear();
            return;
        }

        // RelevantPremium's packet-diff gives the authoritative before/after count. donor's
        // original last-use-tick signal remains as a fallback for servers that do not send a
        // usable equipment update, but is delayed briefly so the exact packet count wins.
        flushPendingUses(now);

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;
            ItemStack active = player.getActiveItem();
            if (!looksConsumable(active) || player.getItemUseTimeLeft() != 1) continue;

            EquipmentSlot slot = player.getActiveHand() == Hand.OFF_HAND
                    ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
            pendingUses.compute(player.getId(), (ignored, current) -> {
                if (current != null && sameItem(current.stack, active)) return current;
                return new PendingUse(active.copy(), slot, now);
            });
        }
    }

    @EventInit
    private void onPacket(EventPacket event) {
        if (!event.isReceive() || mc.world == null) return;
        if (event.getPacket() instanceof EntityAnimationS2CPacket packet) {
            if (packet.getAnimationId() == 0) {
                recentMainHandSwings.put(packet.getEntityId(), System.currentTimeMillis());
            }
        } else if (event.getPacket() instanceof EntityEquipmentUpdateS2CPacket packet) {
            handleEquipmentUpdate(packet);
        } else if (event.getPacket() instanceof EntityAttributesS2CPacket packet) {
            handleAttributes(packet);
        } else if (event.getPacket() instanceof EntityStatusS2CPacket packet) {
            handleEntityStatus(packet);
        }
    }

    private void handleEquipmentUpdate(EntityEquipmentUpdateS2CPacket packet) {
        if (!tracked.get("Предмета")) return;
        Entity entity = mc.world.getEntityById(packet.getEntityId());
        if (!(entity instanceof PlayerEntity player) || player == mc.player) return;

        long now = System.currentTimeMillis();
        Long swingAt = recentMainHandSwings.get(player.getId());
        PendingUse pending = pendingUses.get(player.getId());
        for (Pair<EquipmentSlot, ItemStack> change : packet.getEquipmentList()) {
            EquipmentSlot slot = change.getFirst();
            if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) continue;

            ItemStack before = player.getEquippedStack(slot).copy();
            ItemStack after = change.getSecond();
            boolean guardedDrop = slot == EquipmentSlot.MAINHAND && swingAt != null && now - swingAt < 300L;
            if (guardedDrop) {
                if (pending != null && pending.slot == slot) pendingUses.remove(player.getId());
                continue;
            }

            int used = 0;
            int remaining = after.isEmpty() ? 0 : after.getCount();
            if (looksConsumable(before) && sameItem(before, after) && after.getCount() < before.getCount()) {
                used = before.getCount() - after.getCount();
            } else if (pending != null && pending.slot == slot && sameItem(pending.stack, before)
                    && !sameItem(before, after)) {
                // Potion -> bottle and the final item of a stack -> empty both change item type.
                used = 1;
                remaining = 0;
                before = pending.stack.copy();
            }

            if (used > 0) {
                pendingUses.remove(player.getId());
                if (before.isOf(Items.MILK_BUCKET)) removeTracked(player.getId());
                reportItemUse(player, before, used, remaining, now);
            }
        }
    }

    private void flushPendingUses(long now) {
        List<Integer> completed = new ArrayList<>();
        for (Map.Entry<Integer, PendingUse> entry : pendingUses.entrySet()) {
            PendingUse pending = entry.getValue();
            if (now - pending.detectedAt < 350L) continue;
            Entity entity = mc.world.getEntityById(entry.getKey());
            if (entity instanceof PlayerEntity player) {
                int remaining = Math.max(0, pending.stack.getCount() - 1);
                if (pending.stack.isOf(Items.MILK_BUCKET)) removeTracked(player.getId());
                reportItemUse(player, pending.stack, 1, remaining, now);
            }
            completed.add(entry.getKey());
        }
        completed.forEach(pendingUses::remove);
    }

    private void reportItemUse(PlayerEntity player, ItemStack stack, int used, int remaining, long now) {
        if (stack.isEmpty() || used <= 0) return;
        ConsumptionStamp previous = recentConsumptionReports.get(player.getId());
        if (previous != null && previous.item == stack.getItem() && now - previous.reportedAt < 600L) return;
        recentConsumptionReports.put(player.getId(), new ConsumptionStamp(stack.getItem(), now));

        String playerName = player.getName().getString();
        MutableText chat = Text.empty()
                .append(Text.literal(playerName + " used \"").setStyle(mutedStyle()))
                .append(stack.getName().copy())
                .append(Text.literal("\" x" + used + " (left: " + remaining + ")").setStyle(mutedStyle()));
        ClientChat.info("UseTracker", chat);

        ItemStack icon = stack.copy();
        icon.setCount(Math.max(1, used));
        String notification = ColorFormat.color(235, 235, 235, 255)
                + playerName + " used "
                + RichTextUtil.itemName(stack, 255)
                + ColorFormat.color(200, 200, 200, 255)
                + " x" + used + " (left: " + remaining + ")";
        UseTrackerHudData.add(icon, notification, 0xFFFFD36B, 1.5);
    }

    private static boolean looksConsumable(ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.getItem() instanceof PotionItem
                || stack.contains(DataComponentTypes.FOOD)
                || stack.contains(DataComponentTypes.CONSUMABLE)
                || stack.isOf(Items.MILK_BUCKET)
                || stack.isOf(Items.HONEY_BOTTLE)
                || stack.isOf(Items.CHORUS_FRUIT));
    }

    private static boolean sameItem(ItemStack first, ItemStack second) {
        return first != null && second != null && !first.isEmpty() && !second.isEmpty()
                && ItemStack.areItemsEqual(first, second);
    }

    private void pruneUseDetectionState(long now) {
        recentMainHandSwings.entrySet().removeIf(entry -> now - entry.getValue() > 2_000L);
        recentConsumptionReports.entrySet().removeIf(entry -> now - entry.getValue().reportedAt > 2_000L);
        recentTotemReports.entrySet().removeIf(entry -> now - entry.getValue() > 2_000L);
        pendingUses.entrySet().removeIf(entry -> mc.world.getEntityById(entry.getKey()) == null);
        lastKnownTotems.entrySet().removeIf(entry -> mc.world.getEntityById(entry.getKey()) == null);
    }

    private void handleAttributes(EntityAttributesS2CPacket packet) {
        Entity entity = mc.world.getEntityById(packet.getEntityId());
        if (!(entity instanceof PlayerEntity)) return;
        for (EntityAttributesS2CPacket.Entry entry : packet.getEntries()) {
            String attributeId = entry.attribute().getKey().map(Object::toString).orElse("");
            if (!attributeId.contains("minecraft:movement_speed")) continue;
            for (EntityAttributeModifier modifier : entry.modifiers()) {
                if ("minecraft:effect.speed".equals(modifier.id().toString())
                        && modifier.value() <= 0.40000001199465773D
                        && modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                    removeTracked(packet.getEntityId());
                }
            }
        }
    }

    private void handleEntityStatus(EntityStatusS2CPacket packet) {
        if (packet.getStatus() != 35) return;
        Entity entity = packet.getEntity(mc.world);
        if (!(entity instanceof PlayerEntity player)) return;
        removeTracked(player.getId());
        if (!tracked.get("Тотема") || !this.otslezhivatSnesennyeTotemy.get()) return;

        long now = System.currentTimeMillis();
        Long lastReport = recentTotemReports.get(player.getId());
        if (lastReport != null && now - lastReport < 1_000L) return;
        recentTotemReports.put(player.getId(), now);

        ItemStack totem = player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)
                ? player.getMainHandStack()
                : player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) ? player.getOffHandStack()
                : lastKnownTotems.getOrDefault(player.getId(), new ItemStack(Items.TOTEM_OF_UNDYING));
        totem = totem.copy();
        Text itemName = displayTotemName(totem);
        String owner = player == mc.player ? "Вы потеряли " : player.getName().getString() + " потерял ";
        boolean enchanted = isActuallyEnchanted(totem);
        int remaining = Math.max(0, totem.getCount() - 1);
        int indicatorRgb = enchanted ? 0x55FF55 : 0xFF5555;
        MutableText detail = Text.empty()
                .append(Text.literal(owner).setStyle(mutedStyle()))
                .append(itemName.copy())
                .append(Text.literal(" x1 (left: " + remaining + "), ").setStyle(mutedStyle()))
                .append(Text.literal(enchanted ? "enchanted ●" : "plain ●")
                        .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(indicatorRgb))));
        ClientChat.info("UseTracker", detail);
        ItemStack icon = totem.copy();
        icon.setCount(1);
        String notification = ColorFormat.color(235, 235, 235, 255) + owner
                + RichTextUtil.toColorFormat(itemName, 0xFFFFFF, 255)
                + ColorFormat.color(200, 200, 200, 255)
                + " x1 (left: " + remaining + "), "
                + ColorFormat.color(indicatorRgb, 255)
                + (enchanted ? "enchanted ●" : "plain ●");
        UseTrackerHudData.add(icon, notification, 0xFFFFD36B, 1.5);
        lastKnownTotems.remove(player.getId());
    }

    private static Text displayTotemName(ItemStack totem) {
        Text nativeName = totem.getName();
        String plain = nativeName.getString();
        String mapped = isFunTime() ? funTimeTotemName(totem) : plain;
        if (!mapped.equals(plain) && (plain.isBlank() || plain.equals(Text.translatable("item.minecraft.totem_of_undying").getString()))) {
            return Text.literal(mapped).setStyle(nativeName.getStyle());
        }
        return nativeName;
    }

    private static boolean isActuallyEnchanted(ItemStack stack) {
        return stack != null && !stack.isEmpty() && (stack.hasGlint() || !stack.getEnchantments().isEmpty());
    }

    private static Style mutedStyle() {
        return Style.EMPTY.withColor(TextColor.fromRgb(0xA9AFBA));
    }

    private void cacheTotem(PlayerEntity player) {
        if (!tracked.get("Тотема")) return;
        ItemStack stack = player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                ? player.getOffHandStack() : player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING)
                ? player.getMainHandStack() : ItemStack.EMPTY;
        if (!stack.isEmpty()) lastKnownTotems.put(player.getId(), stack.copy());
    }

    private void handlePotionParticles(int color, BlockPos position) {
        if (mc.world == null || position == null) return;
        PotionType type = PotionType.byThrowColor(color);
        if (type == null) return;

        Vec3d splash = position.toCenterPos();
        Box area = new Box(position.getX() - 4, position.getY() - 4, position.getZ() - 4,
                position.getX() + 5, position.getY() + 5, position.getZ() + 5);
        for (PlayerEntity player : mc.world.getEntitiesByClass(PlayerEntity.class, area, LivingEntity::isAlive)) {
            Box bounds = player.getBoundingBox();
            double dx = splash.x - MathHelper.clamp(splash.x, bounds.minX, bounds.maxX);
            double dy = splash.y - MathHelper.clamp(splash.y, bounds.minY, bounds.maxY);
            double dz = splash.z - MathHelper.clamp(splash.z, bounds.minZ, bounds.maxZ);
            double factor = 1.0D - Math.sqrt(dx * dx + dy * dy + dz * dz) / 4.0D;
            if (factor <= 0.0D) continue;

            int percentage = (int) (factor * 100.0D);
            if (player != mc.player) {
                ClientChat.info("UseTracker", player.getName().getString() + " received effects from \"" + type.displayName + "\"");
                ClientChat.info("UseTracker", "- Success: §a" + percentage + "%");
            }
            String notification = player == mc.player
                    ? "You received effects from " + type.displayName + " (" + percentage + "%)"
                    : player.getName().getString() + " received effects from " + type.displayName + " (" + percentage + "%)";
            UseTrackerHudData.add(new ItemStack(Items.SPLASH_POTION), notification, 0xFFB47CFF, 2.0);

            List<StatusEffectInstance> displayEffects = new ArrayList<>();
            for (EffectSpec spec : type.effects) {
                int duration = Math.max(0, MathHelper.floor(spec.durationTicks * factor + 0.5D));
                if (duration <= 20) continue;
                if (player != mc.player) {
                    int seconds = duration / 20;
                ClientChat.info("UseTracker", "- §c" + Text.translatable(spec.effect.value().getTranslationKey()).getString()
                            + " " + roman(spec.amplifier) + " §7(" + seconds / 60 + ":" + String.format("%02d", seconds % 60) + ")");
                }
                if (shouldDisplay(spec.effect)) {
                    displayEffects.add(new StatusEffectInstance(spec.effect, duration, spec.amplifier));
                }
            }
            if (!displayEffects.isEmpty()) {
                predictedEffects.add(new TrackedEffectBatch(List.copyOf(displayEffects), player.getId(), player.age));
            }
        }
    }

    private List<StatusEffectInstance> remainingEffectsFor(int entityId) {
        if (mc.world == null) return List.of();
        Entity entity = mc.world.getEntityById(entityId);
        if (!(entity instanceof LivingEntity living)) return List.of();

        List<StatusEffectInstance> result = new ArrayList<>();
        for (TrackedEffectBatch batch : predictedEffects) {
            if (batch.entityId != entityId || living.age < batch.startAge) continue;
            int elapsed = Math.max(0, living.age - batch.startAge);
            for (StatusEffectInstance effect : batch.effects) {
                int remaining = effect.getDuration() - elapsed;
                if (remaining <= 0) continue;
                StatusEffectInstance candidate = new StatusEffectInstance(effect.getEffectType(), remaining, effect.getAmplifier());
                StatusEffectInstance existing = result.stream()
                        .filter(value -> value.getEffectType().equals(candidate.getEffectType())).findFirst().orElse(null);
                if (existing == null) result.add(candidate);
                else if (candidate.getAmplifier() > existing.getAmplifier()
                        || candidate.getAmplifier() == existing.getAmplifier() && candidate.getDuration() > existing.getDuration()) {
                    result.remove(existing);
                    result.add(candidate);
                }
            }
        }
        return List.copyOf(result);
    }

    private void pruneTrackedEffects() {
        if (mc.world == null) {
            predictedEffects.clear();
            return;
        }
        predictedEffects.removeIf(batch -> {
            Entity entity = mc.world.getEntityById(batch.entityId);
            if (!(entity instanceof LivingEntity living) || living.age < batch.startAge) return true;
            int elapsed = living.age - batch.startAge;
            return batch.effects.stream().noneMatch(effect -> effect.getDuration() - elapsed > 0);
        });
    }

    private void removeTracked(int entityId) {
        predictedEffects.removeIf(batch -> batch.entityId == entityId);
    }

    @EventInit
    private void onWorldChanged(EventChangeWorld event) {
        clearRuntimeState();
    }

    @Override
    public void onDisable() {
        clearRuntimeState();
        super.onDisable();
    }

    private void clearRuntimeState() {
        predictedEffects.clear();
        pendingUses.clear();
        recentMainHandSwings.clear();
        recentConsumptionReports.clear();
        lastKnownTotems.clear();
        recentTotemReports.clear();
    }

    private static boolean isFunTime() {
        String header = "";
        try {
            Text value = ((PlayerListHudAccessor) mc.inGameHud.getPlayerListHud()).realclient$getHeader();
            if (value != null) header = value.getString();
        } catch (RuntimeException ignored) {
        }
        ServerInfo info = mc.getCurrentServerEntry();
        String address = info == null ? "" : info.address;
        return header.toLowerCase(Locale.ROOT).contains("funtime") || address.toLowerCase(Locale.ROOT).contains("funtime");
    }

    private static String funTimeTotemName(ItemStack stack) {
        CustomModelDataComponent data = stack.get(DataComponentTypes.CUSTOM_MODEL_DATA);
        int id = data == null || data.floats().isEmpty() ? 0 : data.floats().getFirst().intValue();
        return switch (id) {
            case 1 -> "Gloom Talisman";
            case 2 -> "Талисман Вихря";
            case 3 -> "Demon Talisman";
            case 4 -> "Discord Talisman";
            case 5 -> "Fury Talisman";
            case 6 -> "Crusher Talisman";
            case 7 -> "Punisher Talisman";
            case 8 -> "Tyrant Talisman";
            default -> "Тотем бессмертия";
        };
    }

    private static boolean shouldDisplay(RegistryEntry<StatusEffect> effect) {
        return effect.equals(StatusEffects.BLINDNESS) || effect.equals(StatusEffects.STRENGTH)
                || effect.equals(StatusEffects.SLOWNESS) || effect.equals(StatusEffects.WITHER)
                || effect.equals(StatusEffects.POISON) || effect.equals(StatusEffects.WEAKNESS)
                || effect.equals(StatusEffects.REGENERATION) || effect.equals(StatusEffects.HEALTH_BOOST)
                || effect.equals(StatusEffects.RESISTANCE);
    }

    private static String effectLine(StatusEffectInstance effect) {
        int seconds = effect.getDuration() / 20;
        return Text.translatable(effect.getEffectType().value().getTranslationKey()).getString() + " "
                + roman(effect.getAmplifier()) + " - " + seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    private static String roman(int amplifier) {
        String[] values = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return amplifier >= 0 && amplifier < values.length ? values[amplifier] : Integer.toString(amplifier + 1);
    }

    public record TrackedPotionEffect(String text, int color) {
    }

    private record EffectSpec(RegistryEntry<StatusEffect> effect, int durationTicks, int amplifier) {
    }

    private record TrackedEffectBatch(List<StatusEffectInstance> effects, int entityId, int startAge) {
    }

    private record PendingUse(ItemStack stack, EquipmentSlot slot, long detectedAt) {
    }

    private record ConsumptionStamp(Item item, long reportedAt) {
    }

    private enum PotionType {
        POPPER("[★] Хлопушка", new int[]{16738740}, List.of(
                effect(StatusEffects.SLOWNESS, 200, 9), effect(StatusEffects.SPEED, 300, 4),
                effect(StatusEffects.BLINDNESS, 100, 9), effect(StatusEffects.GLOWING, 3600, 0))),
        HOLY_WATER("[★] Святая вода", new int[]{16777215}, List.of(
                effect(StatusEffects.REGENERATION, 900, 1), effect(StatusEffects.INVISIBILITY, 12000, 1),
                effect(StatusEffects.INSTANT_HEALTH, 0, 2))),
        RAGE("[★] Зелье Гнева", new int[]{10040115}, List.of(
                effect(StatusEffects.STRENGTH, 600, 4), effect(StatusEffects.SLOWNESS, 600, 3))),
        PALLADIN("[★] Зелье Паладина", new int[]{65535}, List.of(
                effect(StatusEffects.RESISTANCE, 12000, 0), effect(StatusEffects.FIRE_RESISTANCE, 12000, 0),
                effect(StatusEffects.HEALTH_BOOST, 1200, 2), effect(StatusEffects.INVISIBILITY, 18000, 2))),
        ASSASSIN("[★] Зелье Ассасина", new int[]{3355443}, List.of(
                effect(StatusEffects.STRENGTH, 1200, 3), effect(StatusEffects.SPEED, 6000, 2),
                effect(StatusEffects.HASTE, 1200, 0), effect(StatusEffects.INSTANT_DAMAGE, 0, 1))),
        RADIATION("[★] Зелье Радиации", new int[]{3329330}, List.of(
                effect(StatusEffects.POISON, 1200, 1), effect(StatusEffects.WITHER, 1200, 1),
                effect(StatusEffects.SLOWNESS, 1800, 2), effect(StatusEffects.HUNGER, 1200, 4),
                effect(StatusEffects.GLOWING, 2400, 0))),
        SLEEPING("[★] Снотворное", new int[]{255, 4737096}, List.of(
                effect(StatusEffects.WEAKNESS, 1800, 1), effect(StatusEffects.MINING_FATIGUE, 200, 1),
                effect(StatusEffects.WITHER, 1800, 2), effect(StatusEffects.BLINDNESS, 200, 0)));

        private final String displayName;
        private final int[] throwColors;
        private final List<EffectSpec> effects;

        PotionType(String displayName, int[] throwColors, List<EffectSpec> effects) {
            this.displayName = displayName;
            this.throwColors = throwColors;
            this.effects = effects;
        }

        private static PotionType byThrowColor(int color) {
            int rgb = color & 0xFFFFFF;
            for (PotionType type : values()) {
                for (int candidate : type.throwColors) {
                    if ((candidate & 0xFFFFFF) == rgb) return type;
                }
            }
            return null;
        }

        private static EffectSpec effect(RegistryEntry<StatusEffect> effect, int duration, int amplifier) {
            return new EffectSpec(effect, duration, amplifier);
        }
    }
}
