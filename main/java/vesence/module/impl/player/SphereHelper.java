package vesence.module.impl.player;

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
import vesence.utils.swap.SwapManager;
import vesence.utils.swap.SwapSettings;

/**
 * Uses the selected sphere (Ice/Blood): swaps it into the offhand, sneaks for the configured
 * delay so the server registers the sneak with the sphere held, then swaps it back.
 * Swaps go through the SwapManager like AutoTotem's: movement is blocked and waited out
 * before the click, so the swap lands even while running.
 */
@IModule(name = "SphereHelper", description = "Uses the Ice/Blood sphere from the offhand", category = Category.COMBAT, bind = -1)
@Environment(EnvType.CLIENT)
public final class SphereHelper extends Module {
    private enum Phase { IDLE, SWAPPING_TO, SNEAK, RESTORE, VERIFY_BACK }

    private static final String SWAP_TO_ID = "SphereHelperToOffhand";
    private static final String SWAP_BACK_ID = "SphereHelperBack";
    private static final int OFFHAND_SWAP_BUTTON = 40;

    private final ModeSetting sphere = new ModeSetting("Sphere", "Ice", "Ice", "Blood");
    private final BindSettings useKey = new BindSettings("Use key", -1);
    private final SliderSetting delay = new SliderSetting("Delay (ms)", 250.0, 0.0, 1000.0, 10.0);
    private final BooleanSetting notifications = new BooleanSetting("Notifications", true);

    private Phase phase = Phase.IDLE;
    private long phaseAt;
    private long restoreReadyAt;
    private int sneakTicks;
    private int toAttempts;
    private int backAttempts;
    private int sourceSlotId = -1;
    private boolean backQueued;
    private boolean wasDown;

    public SphereHelper() {
        addSettings(new Setting[]{sphere, useKey, delay, notifications});
    }

    @Override
    public void onDisable() {
        SwapManager.cancelSwap(SWAP_TO_ID);
        SwapManager.cancelSwap(SWAP_BACK_ID);
        releaseSneak();
        // Best effort: put a sphere we took into the offhand straight back.
        if (this.phase != Phase.IDLE && this.sourceSlotId >= 0 && mc.currentScreen == null) {
            clickSwap(this.sourceSlotId);
        }
        this.phase = Phase.IDLE;
        this.sourceSlotId = -1;
        this.backQueued = false;
        this.wasDown = false;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        SwapManager.tick();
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
            case SWAPPING_TO -> {
                // SwapManager runs the swap and calls back into SNEAK on completion;
                // re-queue if the request vanished (cancelled) before running.
                if (!SwapManager.isSwapQueued(SWAP_TO_ID)) queueToSwap();
            }
            case SNEAK -> {
                this.sneakTicks++;
                // Two ticks in, verify the sphere really is in the offhand (not rolled back
                // or cancelled by SwapManager — its cancel path also fires the completion
                // callback). If it is gone, redo the swap instead of sneaking with nothing.
                if (this.sneakTicks == 2 && this.sourceSlotId >= 0 && !isWantedSphere(offhandStack())) {
                    releaseSneak();
                    if (this.toAttempts < 3) {
                        this.toAttempts++;
                        queueToSwap();
                    } else {
                        if (notifications.get()) ClientChat.info("SphereHelper", "Offhand swap keeps failing, giving up");
                        this.sourceSlotId = -1;
                        this.phase = Phase.IDLE;
                    }
                    return;
                }
                // At least three ticks of sneak so the server sees the sneak edge with the
                // sphere already synced into the offhand, even at zero configured delay.
                if (this.sneakTicks >= 3 && now - this.phaseAt >= delayMs) {
                    releaseSneak();
                    if (this.sourceSlotId >= 0) {
                        this.restoreReadyAt = now + 50L;
                        this.phase = Phase.RESTORE;
                    } else {
                        this.phase = Phase.IDLE;
                    }
                }
            }
            case RESTORE -> {
                if (now >= this.restoreReadyAt) tryQueueBack();
            }
            case VERIFY_BACK -> {
                if (now >= this.phaseAt) {
                    // The swap-back callback also fires on cancel/timeout, so trust but verify:
                    // if the sphere is still in the offhand, swap it back again.
                    if (isWantedSphere(offhandStack()) && this.backAttempts < 3) {
                        this.backAttempts++;
                        this.backQueued = false;
                        this.phase = Phase.RESTORE;
                        this.restoreReadyAt = now;
                    } else {
                        this.sourceSlotId = -1;
                        this.phase = Phase.IDLE;
                    }
                }
            }
        }
    }

    private void start(long now) {
        if (ServerActionCoordinator.isCombatBlocked()) return;
        if (SwapManager.isSwapQueued(SWAP_TO_ID) || SwapManager.isSwapQueued(SWAP_BACK_ID)) return;
        var player = mc.player;
        var handler = player.playerScreenHandler;
        if (!handler.getCursorStack().isEmpty()) return;

        if (isWantedSphere(offhandStack())) {
            this.sourceSlotId = -1;
            beginSneak(now);
            return;
        }

        int source = -1;
        for (int i = 9; i < handler.slots.size() - 1; i++) {
            if (isWantedSphere(handler.getSlot(i).getStack())) {
                source = i;
                break;
            }
        }
        if (source < 0) {
            if (notifications.get()) ClientChat.info("SphereHelper", sphere.get() + " sphere not found");
            return;
        }
        this.sourceSlotId = source;
        this.toAttempts = 1;
        this.backAttempts = 0;
        queueToSwap();
    }

    private void queueToSwap() {
        int slotId = this.sourceSlotId;
        if (slotId < 0) {
            this.phase = Phase.IDLE;
            return;
        }
        this.phase = Phase.SWAPPING_TO;
        SwapManager.queueSwap(SWAP_TO_ID, 0,
                () -> clickSwap(slotId), swapSettings(),
                () -> {
                    this.phase = Phase.SNEAK;
                    this.phaseAt = System.currentTimeMillis();
                    this.sneakTicks = 0;
                    if (mc.options != null) mc.options.sneakKey.setPressed(true);
                });
    }

    private ItemStack offhandStack() {
        if (mc.player == null) return ItemStack.EMPTY;
        var handler = mc.player.playerScreenHandler;
        return handler.slots.isEmpty() ? ItemStack.EMPTY : handler.getSlot(handler.slots.size() - 1).getStack();
    }

    private void beginSneak(long now) {
        this.phase = Phase.SNEAK;
        this.phaseAt = now;
        this.sneakTicks = 0;
        mc.options.sneakKey.setPressed(true);
    }

    private void tryQueueBack() {
        if (this.backQueued || this.sourceSlotId < 0) return;
        if (mc.currentScreen != null || SwapManager.isSwapQueued(SWAP_TO_ID)) return;
        int slotId = this.sourceSlotId;
        this.backQueued = SwapManager.queueSwap(SWAP_BACK_ID, 0,
                () -> clickSwap(slotId), swapSettings(),
                () -> {
                    this.backQueued = false;
                    this.phase = Phase.VERIFY_BACK;
                    this.phaseAt = System.currentTimeMillis() + 200L;
                });
    }

    /**
     * The ReallyWorld AutoTotem swap settings, verbatim (except closeInventory: the helper
     * must not close a screen the user opened mid-sequence). The 45ms pre-swap wait after
     * the movement stop is what makes the server accept the swap instead of rolling it back.
     */
    private SwapSettings swapSettings() {
        return new SwapSettings()
                .stopMovement(true)
                .stopSprint(false)
                .closeInventory(false)
                .preStopDelay(0, 0)
                .waitStopDelay(0, 0)
                .minimumStopDelay(0)
                .preSwapDelay(45, 45)
                .postSwapDelay(0, 0)
                .resumeDelay(0, 0);
    }

    private void clickSwap(int slotId) {
        if (mc.player == null || mc.interactionManager == null) return;
        var handler = mc.player.playerScreenHandler;
        if (slotId < 0 || slotId >= handler.slots.size()) return;
        mc.interactionManager.clickSlot(handler.syncId, slotId, OFFHAND_SWAP_BUTTON, SlotActionType.SWAP, mc.player);
    }

    private void releaseSneak() {
        if (mc.options != null) mc.options.sneakKey.setPressed(false);
    }

    private boolean isWantedSphere(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String name = stack.getName().getString();
        String donor = "";
        NbtComponent component = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (component != null) {
            donor = component.copyNbt().getString("don-item", "");
        }
        String lore = "";
        var loreComponent = stack.get(DataComponentTypes.LORE);
        if (loreComponent != null) {
            StringBuilder joined = new StringBuilder();
            loreComponent.lines().forEach(line -> joined.append(line.getString()).append(' '));
            lore = joined.toString();
        }
        return matchesSphere(name, donor, lore, stack.isOf(Items.PLAYER_HEAD), sphere.is("Ice"));
    }

    /**
     * Sphere identity from the visible item: name ("Шар Льда" / "Шар Крови"), don-item NBT
     * (sphere-ice / sphere-blood), or the lore effect line as a fallback. Letters only, so
     * color codes and spacing in the server name cannot break the match.
     */
    static boolean matchesSphere(String name, String donor, String lore, boolean isHead, boolean ice) {
        String letters = lettersOnly(name) + lettersOnly(donor);
        String loreLetters = lettersOnly(lore);
        boolean sphereLike = letters.contains("sphere") || letters.contains("сфер")
                || letters.contains("шар") || loreLetters.contains("заморозк")
                || loreLetters.contains("моментальныйурон")
                || (!donor.isBlank() && isHead);
        if (!sphereLike) return false;
        if (ice) {
            return letters.contains("ice") || letters.contains("лёд") || letters.contains("лед")
                    || letters.contains("льд") || loreLetters.contains("заморозк");
        }
        return letters.contains("blood") || letters.contains("кров")
                || loreLetters.contains("моментальныйурон") || loreLetters.contains("игнорируетброню");
    }

    private static String lettersOnly(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) out.append(Character.toLowerCase(c));
        }
        return out.toString();
    }
}
