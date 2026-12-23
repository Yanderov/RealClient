package realclient.utils.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.SlotActionType;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Environment(EnvType.CLIENT)
public final class MaxDamageManager {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    private static final Pattern DAMAGE_PATTERN = Pattern.compile(
            "(?:урон|damage)[:\\s]*([+-]?\\d+(?:[.,]\\d+)?)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private int lastSwappedSlot = -1;
    private int swapBackTick = -1;
    private String itemFilter;
    /** Session the swap belongs to: after a bot/world switch these slots are meaningless. */
    private Object swapPlayer;
    private Object swapWorld;

    public void onPreAttack(boolean enabled, boolean grimBypass) {
        if (!enabled || !canCrit() || lastSwappedSlot != -1) return;
        // Never fight AutoTotem over the offhand: a totem save is worth more than bonus damage.
        realclient.module.impl.combat.AutoTotem totem = realclient.RealClient.get == null
                || realclient.RealClient.get.manager == null ? null
                : realclient.RealClient.get.manager.get(realclient.module.impl.combat.AutoTotem.class);
        if (totem != null && (totem.hasPendingTotemSwap() || totem.isProtectingNow())) return;
        int slot = findMaxDamageSlot();
        if (slot != -1) swapToOffhand(slot, grimBypass);
    }

    public void onPostAttack(boolean enabled, boolean grimBypass) {
        if (!enabled || lastSwappedSlot == -1 || MC.player == null) return;
        if (grimBypass) swapBackTick = MC.player.age + 1;
        else swapBackFromOffhand();
    }

    public void onTick() {
        if (swapBackTick == -1) return;
        if (MC.player == null || MC.player != swapPlayer || MC.world != swapWorld) {
            clearSwapState();
            return;
        }
        if (MC.player.age >= swapBackTick) {
            swapBackFromOffhand();
        }
    }

    public void reset() {
        boolean sameSession = MC.player != null && MC.player == swapPlayer && MC.world == swapWorld;
        if (lastSwappedSlot != -1 && sameSession && MC.interactionManager != null) {
            swapBackFromOffhand();
        }
        clearSwapState();
    }

    private void clearSwapState() {
        lastSwappedSlot = -1;
        swapBackTick = -1;
        swapPlayer = null;
        swapWorld = null;
    }

    private boolean canCrit() {
        return MC.player != null
                && !MC.player.isOnGround()
                && MC.player.getVelocity().y <= 0.0D
                && !MC.player.isClimbing()
                && !MC.player.isTouchingWater()
                && !MC.player.hasVehicle();
    }

    private int findMaxDamageSlot() {
        if (MC.player == null) return -1;
        int bestSlot = -1;
        double bestDamage = 0.0D;
        for (int slot = 0; slot < 36; slot++) {
            double damage = extractDamageFromItem(MC.player.getInventory().getStack(slot));
            if (damage > bestDamage) {
                bestDamage = damage;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private double extractDamageFromItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.isIn(ItemTags.SWORDS)) return 0.0D;

        String displayName = stack.getName().getString().toLowerCase(Locale.ROOT);
        if (!matchesFilter(stack, displayName)) return 0.0D;

        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore != null) {
            for (var line : lore.lines()) {
                double damage = extractDamageFromString(line.getString());
                if (damage > 0.0D) return damage;
            }
        }

        AttributeModifiersComponent modifiers = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (modifiers != null) {
            for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
                if (entry.attribute().value() == EntityAttributes.ATTACK_DAMAGE.value()) {
                    return Math.max(0.0D, entry.modifier().value());
                }
            }
        }

        return stack.getItem() instanceof AxeItem ? 9.0D : 0.0D;
    }

    private boolean matchesFilter(ItemStack stack, String displayName) {
        String filter = itemFilter;
        if (filter == null || filter.isBlank()) {
            return !displayName.contains("талисман") && !displayName.contains("сфер");
        }

        String normalizedFilter = filter.toLowerCase(Locale.ROOT);
        if (displayName.contains(normalizedFilter)) return true;

        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore != null) {
            for (var line : lore.lines()) {
                if (line.getString().toLowerCase(Locale.ROOT).contains(normalizedFilter)) return true;
            }
        }
        return false;
    }

    private double extractDamageFromString(String text) {
        if (text == null || text.isBlank()) return 0.0D;
        Matcher matcher = DAMAGE_PATTERN.matcher(text);
        if (!matcher.find()) return 0.0D;
        try {
            return Double.parseDouble(matcher.group(1).replace(',', '.'));
        } catch (NumberFormatException ignored) {
            return 0.0D;
        }
    }

    private void swapToOffhand(int slot, boolean grimBypass) {
        if (MC.player == null || MC.interactionManager == null || slot < 0 || slot > 35) return;
        if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.MAX_DAMAGE, 2)) return;
        try {
            int syncId = MC.player.currentScreenHandler.syncId;
            int containerSlot = slot < 9 ? 36 + slot : slot;
            MC.interactionManager.clickSlot(syncId, containerSlot, 40, SlotActionType.SWAP, MC.player);
            if (!grimBypass && MC.getNetworkHandler() != null) {
                MC.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(syncId));
            }
            lastSwappedSlot = slot;
            swapPlayer = MC.player;
            swapWorld = MC.world;
        } finally {
            ServerActionCoordinator.release(ServerActionCoordinator.MAX_DAMAGE, 0);
        }
    }

    private void swapBackFromOffhand() {
        if (MC.player == null || MC.interactionManager == null || lastSwappedSlot == -1) return;
        if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.MAX_DAMAGE, 2)) return;
        try {
            int syncId = MC.player.currentScreenHandler.syncId;
            int containerSlot = lastSwappedSlot < 9 ? 36 + lastSwappedSlot : lastSwappedSlot;
            MC.interactionManager.clickSlot(syncId, containerSlot, 40, SlotActionType.SWAP, MC.player);
            if (MC.getNetworkHandler() != null) {
                MC.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(syncId));
            }
            clearSwapState();
        } finally {
            ServerActionCoordinator.release(ServerActionCoordinator.MAX_DAMAGE, 0);
        }
    }

    public void setFilter(String filter) {
        itemFilter = filter == null || filter.isBlank() ? null : filter.trim();
    }

    public void clearFilter() {
        itemFilter = null;
    }

    public String getFilter() {
        return itemFilter;
    }
}
