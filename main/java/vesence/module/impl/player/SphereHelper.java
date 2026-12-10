package vesence.module.impl.player;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.ModeSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.chat.ClientChat;
import vesence.utils.combat.ServerActionCoordinator;

/**
 * Uses the selected sphere (Ice/Blood): swaps it into the offhand, sneaks for the configured
 * delay so the server registers the sneak with the sphere held, then swaps it back.
 */
@IModule(name = "SphereHelper", description = "Uses the Ice/Blood sphere from the offhand", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class SphereHelper extends Module {
    private enum Phase { IDLE, TO_OFFHAND, SNEAK, RESTORE }

    private static final int OFFHAND_SWAP_BUTTON = 40;

    private final ModeSetting sphere = new ModeSetting("Sphere", "Ice", "Ice", "Blood");
    private final BindSettings useKey = new BindSettings("Use key", -1);
    private final SliderSetting delay = new SliderSetting("Delay (ms)", 60.0, 0.0, 500.0, 10.0);
    private final BooleanSetting notifications = new BooleanSetting("Notifications", true);

    private Phase phase = Phase.IDLE;
    private long phaseAt;
    private int sourceSlotId = -1;
    private boolean wasDown;

    public SphereHelper() {
        addSettings(new Setting[]{sphere, useKey, delay, notifications});
    }

    @Override
    public void onDisable() {
        releaseSneak();
        if (this.phase != Phase.IDLE) {
            swapBack();
            this.phase = Phase.IDLE;
        }
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) {
            releaseSneak();
            this.phase = Phase.IDLE;
            this.wasDown = false;
            return;
        }
        boolean down = useKey.isPressed();
        boolean edge = down && !wasDown;
        this.wasDown = down;

        long now = System.currentTimeMillis();
        long delayMs = this.delay.get().longValue();
        switch (this.phase) {
            case IDLE -> {
                if (edge && mc.currentScreen == null) start(now);
            }
            case TO_OFFHAND -> {
                if (now - this.phaseAt >= delayMs) {
                    mc.options.sneakKey.setPressed(true);
                    this.phase = Phase.SNEAK;
                    this.phaseAt = now;
                }
            }
            case SNEAK -> {
                if (now - this.phaseAt >= delayMs) {
                    releaseSneak();
                    if (this.sourceSlotId >= 0) {
                        this.phase = Phase.RESTORE;
                    } else {
                        this.phase = Phase.IDLE;
                    }
                }
            }
            case RESTORE -> {
                // Wait until no GUI is open so the swap goes to the player inventory handler.
                if (mc.currentScreen == null) {
                    swapBack();
                    this.phase = Phase.IDLE;
                }
            }
        }
    }

    private void start(long now) {
        if (ServerActionCoordinator.isCombatBlocked()) return;
        var player = mc.player;
        var handler = player.playerScreenHandler;
        if (!handler.getCursorStack().isEmpty()) return;

        int offhandSlot = handler.slots.size() - 1; // player handler: last slot is the offhand
        ItemStack offhand = handler.getSlot(offhandSlot).getStack();
        if (isWantedSphere(offhand)) {
            this.sourceSlotId = -1;
            this.phase = Phase.SNEAK;
            mc.options.sneakKey.setPressed(true);
            this.phaseAt = now;
            return;
        }

        int source = -1;
        for (int i = 9; i < handler.slots.size(); i++) {
            if (isWantedSphere(handler.getSlot(i).getStack())) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            if (notifications.get()) ClientChat.info("SphereHelper", sphere.get() + " sphere not found");
            return;
        }
        mc.interactionManager.clickSlot(handler.syncId, source, OFFHAND_SWAP_BUTTON, SlotActionType.SWAP, player);
        this.sourceSlotId = source;
        this.phase = Phase.TO_OFFHAND;
        this.phaseAt = now;
    }

    private void swapBack() {
        if (this.sourceSlotId < 0 || mc.player == null || mc.interactionManager == null) return;
        var handler = mc.player.playerScreenHandler;
        if (this.sourceSlotId < handler.slots.size()) {
            mc.interactionManager.clickSlot(handler.syncId, this.sourceSlotId, OFFHAND_SWAP_BUTTON,
                    SlotActionType.SWAP, mc.player);
        }
        this.sourceSlotId = -1;
    }

    private void releaseSneak() {
        if (mc.options != null) mc.options.sneakKey.setPressed(false);
    }

    private boolean isWantedSphere(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stack.getName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        String donor = "";
        NbtComponent component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (component != null) {
            donor = component.copyNbt().getString("don-item", "").toLowerCase(Locale.ROOT);
        }
        String haystack = name + " " + donor;
        boolean sphereLike = haystack.contains("sphere") || haystack.contains("сфер")
                || haystack.contains("шар") || (!donor.isEmpty() && stack.isOf(Items.PLAYER_HEAD));
        if (!sphereLike) return false;
        return sphere.is("Ice")
                ? haystack.contains("ice") || haystack.contains("лёд") || haystack.contains("лед")
                        || haystack.contains("льд")
                : haystack.contains("blood") || haystack.contains("кров");
    }
}
