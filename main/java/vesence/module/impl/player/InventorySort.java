package vesence.module.impl.player;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import vesence.event.EventInit;
import vesence.event.impl.EventUpdate;
import vesence.module.api.Category;
import vesence.module.api.IModule;
import vesence.module.api.Module;
import vesence.module.api.setting.Setting;
import vesence.module.api.setting.impl.BindSettings;
import vesence.module.api.setting.impl.BooleanSetting;
import vesence.module.api.setting.impl.SliderSetting;
import vesence.utils.chat.ClientChat;
import vesence.utils.combat.ServerActionCoordinator;
import vesence.utils.swap.InventoryUtils;

/**
 * Remembers where every item lies (hotbar, inventory, armor, offhand) on the first bind and puts the inventory
 * back into that layout on the second bind: same items into the same slots, armor is put on, offhand filled.
 * Items are matched by type, items with a custom name prefer the stack with the same name. Strictly one
 * inventory click per step (burst clicks in a single tick are what anticheats flag, potions included),
 * the pause between steps is configurable.
 */
@IModule(name = "InventorySort", description = "Запоминает раскладку инвентаря и раскладывает его обратно, надевая броню",
        category = Category.PLAYER, bind = -1)
@Environment(EnvType.CLIENT)
public final class InventorySort extends Module {
    /** Player inventory slots: 0-8 hotbar, 9-35 main, 36-39 armor (feet..head), 40 offhand. */
    private static final int SLOTS = 41;

    private final BindSettings saveKey = new BindSettings("Сохранить раскладку", -1);
    private final BindSettings sortKey = new BindSettings("Разложить", -1);
    private final SliderSetting delay = new SliderSetting("Задержка (тики)", 1.0, 0.0, 10.0, 1.0);
    private final BooleanSetting onlyInInventory = new BooleanSetting("Только в инвентаре", false);

    private final Map<Integer, String> layout = new LinkedHashMap<>();
    private boolean saveWasDown;
    private boolean sortWasDown;
    private boolean sorting;
    private int waitTicks;
    private int stepsLeft;
    /** In-flight PICKUP move: 0 none, 1 source picked up (place next), 2 displaced stack on cursor (put back). */
    private int moveStage;
    private int moveFrom = -1;
    private int moveTo = -1;

    public InventorySort() {
        addSettings(new Setting[]{saveKey, sortKey, delay, onlyInInventory});
        loadLayout();
    }

    @Override
    public void onDisable() {
        sorting = false;
        moveStage = 0;
        moveFrom = moveTo = -1;
        super.onDisable();
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player == null || mc.interactionManager == null) return;
        boolean saveDown = saveKey.isPressed();
        boolean sortDown = sortKey.isPressed();
        if (saveDown && !saveWasDown) saveLayout();
        if (sortDown && !sortWasDown) startSort();
        saveWasDown = saveDown;
        sortWasDown = sortDown;

        if (!sorting) return;
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        if (onlyInInventory.get() && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.InventoryScreen)) {
            return;
        }
        if (mc.currentScreen != null && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.InventoryScreen)) {
            return; // another container is open: its slot ids differ from the player inventory
        }
        if (--stepsLeft < 0 || !step()) {
            sorting = false;
            returnCursor();
            ClientChat.info("InventorySort", "Inventory sorted by the saved layout");
            return;
        }
        waitTicks = delay.get().intValue();
    }

    private void saveLayout() {
        layout.clear();
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (!stack.isEmpty()) layout.put(slot, key(stack));
        }
        writeLayout();
        ClientChat.info("InventorySort", "Layout saved: " + layout.size() + " items");
    }

    private void startSort() {
        if (layout.isEmpty()) {
            ClientChat.info("InventorySort", "Save a layout first");
            return;
        }
        sorting = true;
        waitTicks = 0;
        moveStage = 0;
        moveFrom = moveTo = -1;
        stepsLeft = SLOTS * 8;
    }

    /**
     * Does at most ONE inventory click towards the saved layout. False when nothing is left to do.
     * Moving into a main-inventory slot needs pickup -> place (-> put the displaced stack back);
     * those clicks used to fire back-to-back in the same tick, which is exactly what flags.
     */
    private boolean step() {
        if (moveStage == 1) {
            clickOnce(moveTo, 0, SlotActionType.PICKUP);
            moveStage = mc.player.playerScreenHandler.getCursorStack().isEmpty() ? 0 : 2;
            if (moveStage == 0) {
                moveFrom = moveTo = -1;
            }
            return true;
        }
        if (moveStage == 2) {
            clickOnce(moveFrom, 0, SlotActionType.PICKUP);
            moveStage = 0;
            moveFrom = moveTo = -1;
            return true;
        }
        if (!mc.player.playerScreenHandler.getCursorStack().isEmpty()) {
            returnCursor();
            return true;
        }
        Set<Integer> done = new HashSet<>();
        for (Map.Entry<Integer, String> entry : layout.entrySet()) {
            if (matches(mc.player.getInventory().getStack(entry.getKey()), entry.getValue())) done.add(entry.getKey());
        }
        for (int target : order()) {
            String wanted = layout.get(target);
            if (wanted == null || done.contains(target)) continue;
            int source = findSource(wanted, done, target);
            if (source < 0) continue;
            int from = handlerSlot(source);
            if (target <= 8) {
                // a hotbar slot is one click: swap the source with that hotbar slot
                clickOnce(from, target, SlotActionType.SWAP);
                return true;
            }
            if (target == 40) {
                clickOnce(from, 40, SlotActionType.SWAP);
                return true;
            }
            moveFrom = from;
            moveTo = handlerSlot(target);
            moveStage = 1;
            clickOnce(moveFrom, 0, SlotActionType.PICKUP);
            return true;
        }
        return false;
    }

    /** One click, coordinated with the other inventory modules; false when the lease is busy. */
    private boolean clickOnce(int slot, int button, SlotActionType type) {
        if (!ServerActionCoordinator.tryAcquire(ServerActionCoordinator.INVENTORY_SORT, 2)) {
            return false;
        }
        try {
            InventoryUtils.click(slot, button, type);
            return true;
        } finally {
            ServerActionCoordinator.release(ServerActionCoordinator.INVENTORY_SORT, 0);
        }
    }

    /** Armor and offhand first (they are put on), then the hotbar, then the rest of the inventory. */
    private static List<Integer> order() {
        List<Integer> order = new ArrayList<>(SLOTS);
        for (int slot = 39; slot >= 36; slot--) order.add(slot);
        order.add(40);
        for (int slot = 0; slot <= 35; slot++) order.add(slot);
        return order;
    }

    private int findSource(String wanted, Set<Integer> done, int target) {
        int fallback = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (slot == target || done.contains(slot)) continue;
            ItemStack stack = mc.player.getInventory().getStack(slot);
            if (stack.isEmpty()) continue;
            if (key(stack).equals(wanted)) return slot;
            if (fallback < 0 && itemId(stack).equals(itemOf(wanted))) fallback = slot;
        }
        return fallback;
    }

    /** Puts anything left on the cursor into an empty slot (one click). */
    private void returnCursor() {
        if (mc.player == null || mc.player.playerScreenHandler.getCursorStack().isEmpty()) return;
        for (int slot = 9; slot <= 35; slot++) {
            if (mc.player.getInventory().getStack(slot).isEmpty()) {
                clickOnce(handlerSlot(slot), 0, SlotActionType.PICKUP);
                return;
            }
        }
        for (int slot = 0; slot <= 8; slot++) {
            if (mc.player.getInventory().getStack(slot).isEmpty()) {
                clickOnce(handlerSlot(slot), 0, SlotActionType.PICKUP);
                return;
            }
        }
    }

    /** Player inventory index -> slot id in the player screen handler. */
    static int handlerSlot(int inventorySlot) {
        if (inventorySlot <= 8) return PlayerScreenHandler.HOTBAR_START + inventorySlot;
        if (inventorySlot <= 35) return inventorySlot;
        if (inventorySlot <= 39) return 8 - (inventorySlot - 36); // 36 feet -> 8 ... 39 head -> 5
        return PlayerScreenHandler.OFFHAND_ID;
    }

    private static boolean matches(ItemStack stack, String wanted) {
        return !stack.isEmpty() && key(stack).equals(wanted);
    }

    private static String itemId(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    private static String itemOf(String key) {
        int split = key.indexOf('|');
        return split < 0 ? key : key.substring(0, split);
    }

    /** Item id, plus the custom name when the item has one (so renamed kits keep their own slots). */
    private static String key(ItemStack stack) {
        String id = itemId(stack);
        return stack.getCustomName() == null ? id : id + "|" + stack.getCustomName().getString();
    }

    private static File file() {
        return new File(vesence.utils.config.VesencePaths.dataDirectory(), "inventory_layout.json");
    }

    private void writeLayout() {
        JsonObject json = new JsonObject();
        layout.forEach((slot, key) -> json.addProperty(String.valueOf(slot), key));
        try {
            File file = file();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), json.toString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            ClientChat.info("InventorySort", "Failed to save layout: " + error.getMessage());
        }
    }

    private void loadLayout() {
        try {
            File file = file();
            if (!file.isFile()) return;
            JsonObject json = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (String slot : json.keySet()) {
                int index = Integer.parseInt(slot);
                if (index >= 0 && index < SLOTS) layout.put(index, json.get(slot).getAsString());
            }
        } catch (Exception ignored) {
            layout.clear();
        }
    }
}
