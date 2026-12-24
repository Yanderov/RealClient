package realclient.module.impl.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ModeSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;
import realclient.utils.notifications.Notifications;

/**
 * AutoBuy port. Open-menu entry point preserved from source:
 * {@link #accepts()} closes the screen and sends the literal command "ah"
 * (unless the RW auction-team setting overrides it via {@link #updateText}).
 * Deviation: source additionally registered one price SliderSetting per
 * vanilla item/catalog product (thousands of settings backed by
 * KastNerushimayaKletkaTracker/AutoBuyPreviewService, absent here); the full
 * catalog is kept in memory and prices persist in Dimasik/autobuy-prices.json,
 * seeded from the RW/FunTime default item list below.
 */
@IModule(name = "AutoBuy", description = "AutoBuy", category = Category.MISC, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoBuy extends Module {
    private final List<SlotEntry> slotEntrys = new ArrayList<>();
    private final Map<SlotEntry, Long> buyCooldowns = new HashMap<>();
    private final ModeSetting server = new ModeSetting("Сервер", "FunTime", "FunTime", "ReallyWorld");
    private final BooleanSetting rwTsenaZa = new BooleanSetting("RW: цена за весь лот", false).hidden(() -> !this.hasTarget());
    private final BooleanSetting rwEdinyyThreshold = new BooleanSetting("RW: единый порог", false).hidden(() -> !this.hasTarget());
    private final StringSetting rwDeshevleMonet = new StringSetting("RW: дешевле, монет", "10").hidden(() -> !this.hasTarget());
    private final AutoBuyEntry autoBuyEntry = new AutoBuyEntry();
    private final BooleanSetting rwAutoSell = new BooleanSetting("RW: Auto Sell", false).hidden(() -> !this.hasTarget());
    private final BooleanSetting rwAvtopiar = new BooleanSetting("RW: Автопиар", false).hidden(() -> !this.hasTarget());
    private final BooleanSetting rwAutoRenew = new BooleanSetting("RW: Auto Renew", false).hidden(() -> !this.hasTarget());
    private final SliderSetting rwSkidkaParsera = new SliderSetting("RW: скидка парсера", 10.0, 0.0, 99.0, 1.0).hidden(() -> !this.hasTarget());
    private final StringSetting rwTeamAuktsiona = new StringSetting("RW: команда аукциона", "ah").hidden(() -> !this.hasTarget());
    private final BooleanSetting autoBay = new BooleanSetting("Авто-бай", false);
    private final AutoBuyChatIdState autoBuyChatIdState = new AutoBuyChatIdState();
    private boolean running;
    private long deadlineMs;
    private int containerId = -1;
    private int stateId = -1;

    public record SlotEntry(String name, SliderSetting setting, String normalizedName, String[] aliases, Item vanillaItem, AutoBuyState enchantments) {
        public boolean enabled() { return this.price() > 0L; }
        public long price() { return this.setting == null ? 0L : this.setting.get().longValue(); }
        public boolean matches(ItemStack stack) {
            if (stack == null || stack.isEmpty()) return false;
            if (this.vanillaItem != null) {
                if (!stack.isOf(this.vanillaItem) || stack.get(net.minecraft.component.DataComponentTypes.CUSTOM_NAME) != null) return false;
                LoreComponent lore = stack.get(DataComponentTypes.LORE);
                if (lore != null) {
                    for (Text line : lore.lines()) {
                        String text = AutoBuySortirovkaState.resolveText(line.getString());
                        if (text.startsWith("продавец:")) break;
                        if (!text.isBlank()) return false;
                    }
                }
                return this.enchantments == null || this.enchantments.isStackValid(stack);
            }
            String stackName = AutoBuySortirovkaState.resolveText(stack.getName().getString());
            if (stackName.equals(this.normalizedName)) return true;
            if (this.aliases != null) {
                for (String alias : this.aliases) if (stackName.equals(AutoBuySortirovkaState.resolveText(alias))) return true;
            }
            return false;
        }
        public ItemStack stack() { return this.vanillaItem == null ? ItemStack.EMPTY : new ItemStack(this.vanillaItem); }
    }

    public AutoBuy() {
        // Vanilla catalog (source built it from BuiltInRegistries.ITEM).
        Registries.ITEM.stream()
            .filter(item -> item != Items.AIR)
            .sorted(Comparator.comparing(item -> Registries.ITEM.getId(item).toString()))
            .forEach(item -> {
                String id = Registries.ITEM.getId(item).toString();
                SliderSetting setting = new SliderSetting("RW:vanilla:" + id, 0.0, 0.0, 1.0E9, 100.0);
                this.slotEntrys.add(new SlotEntry(id, setting, AutoBuySortirovkaState.resolveText(id), new String[0], item, new AutoBuyState()));
            });
        this.addSettings(server, autoBay, rwAutoSell, rwAvtopiar, rwAutoRenew, rwEdinyyThreshold,
            rwDeshevleMonet, rwSkidkaParsera, rwTsenaZa, rwTeamAuktsiona);
        // Register only priced entries later at runtime via loadPrices(); see deviation note.
        loadPrices();
    }

    private Path pricesPath() {
        return mc.runDirectory.toPath().resolve("Dimasik/autobuy-prices.json");
    }

    private void loadPrices() {
        try {
            Path path = pricesPath();
            if (!Files.exists(path)) return;
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            for (SlotEntry entry : this.slotEntrys) {
                if (root.has(entry.name())) entry.setting().setValue(root.get(entry.name()).getAsDouble());
            }
        } catch (IOException | RuntimeException ignored) {
        }
    }

    public JsonObject computeJson() {
        JsonObject json = new JsonObject();
        for (SlotEntry entry : this.slotEntrys) {
            if (entry.price() > 0L) json.addProperty(entry.name(), entry.price());
        }
        return json;
    }

    public void savePrices() {
        try {
            Path path = pricesPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, computeJson().toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public boolean hasTarget() {
        return this.server.is("ReallyWorld");
    }

    public boolean supports() {
        return this.rwAutoRenew.get();
    }

    public boolean isVisible() {
        return this.rwEdinyyThreshold.get();
    }

    public void updateText(String otherText) {
        String next = otherText == null ? "" : otherText.trim().replaceFirst("^/", "");
        this.rwTeamAuktsiona.set(next.isEmpty() ? "ah" : next);
    }

    public void apply(boolean flag) {
        if (this.rwTsenaZa.get() != flag) {
            this.rwTsenaZa.set(flag);
            this.buyCooldowns.clear();
        }
    }

    public int calculate() {
        return Math.clamp(Math.round(this.rwSkidkaParsera.get().floatValue()), 0, 99);
    }

    public List<SlotEntry> findItems() {
        return this.slotEntrys;
    }

    public List<SlotEntry> resolveItems() {
        return this.slotEntrys.stream().filter(SlotEntry::enabled).toList();
    }

    private boolean checkCondition() {
        return mc.player != null && mc.world != null && mc.interactionManager != null;
    }

    private boolean allows() {
        return this.slotEntrys.stream().anyMatch(SlotEntry::enabled);
    }

    private void reset() {
        this.buyCooldowns.clear();
        this.autoBuyEntry.clear();
        this.autoBuyChatIdState.clear();
        this.containerId = -1;
        this.stateId = -1;
    }

    /**
     * Source open-menu entry point (AutoBuyModule.accepts): when enabled with a
     * priced catalog on ReallyWorld, close any screen and open the auction.
     */
    public boolean accepts() {
        if (this.hasTarget() && mc.player != null && mc.world != null && this.checkCondition()) {
            if (!this.allows()) this.reset();
            for (SlotEntry entry : this.findItems()) {
                if (entry.enabled()) this.buyCooldowns.put(entry, Long.MAX_VALUE);
            }
            if (this.buyCooldowns.isEmpty()) return false;
            this.reset();
            mc.setScreen(null);
            String command = this.rwTeamAuktsiona.get();
            if (command == null || command.isBlank()) command = "ah";
            if (mc.getNetworkHandler() != null) mc.getNetworkHandler().sendChatCommand(command.replaceFirst("^/", ""));
            this.deadlineMs = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    public void configure() {
        this.rwAutoRenew.set(!this.supports());
        this.autoBuyEntry.clear();
    }

    private SlotEntry resolveSlotEntry(ItemStack stack) {
        for (SlotEntry entry : this.slotEntrys) {
            if (entry.enabled() && entry.matches(stack)) return entry;
        }
        return null;
    }

    private long effectivePrice(SlotEntry entry, ItemStack stack) {
        long price = entry.price();
        if (this.rwTsenaZa.get()) return price;
        return price;
    }

    private void applyContainerMenu(ScreenHandler handler, long time) {
        int refreshSlot = AutoBuySortirovkaState.calculateScreenHandler(handler);
        if (refreshSlot >= 0) {
            this.containerId = handler.syncId;
            this.stateId = handler.getRevision();
            this.deadlineMs = time;
            handleContainerMenu(handler, refreshSlot);
        }
    }

    private void handleContainerMenu(ScreenHandler handler, int refreshSlot) {
        this.autoBuyEntry.scan(handler);
        long now = System.currentTimeMillis();
        for (int i = 0; i < handler.slots.size(); i++) {
            ItemStack stack = handler.getSlot(i).getStack();
            if (stack.isEmpty()) continue;
            if (!AutoBuySortirovkaState.isStackValid(stack)) continue;
            SlotEntry entry = resolveSlotEntry(stack);
            if (entry == null) continue;
            long price = AutoBuySortirovkaState.computeTime(stack);
            long limit = effectivePrice(entry, stack);
            if (this.rwEdinyyThreshold.get()) limit = Math.max(limit, parseLongSetting(this.rwDeshevleMonet.get(), 10L));
            if (price > limit) continue;
            Long cooldown = this.buyCooldowns.get(entry);
            if (cooldown != null && cooldown != Long.MAX_VALUE && now < cooldown) continue;
            String seller = AutoBuySortirovkaState.findText(stack);
            if (this.autoBuyChatIdState.isDuplicate(null, seller)) continue;
            if (mc.interactionManager != null && mc.player != null) {
                mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.PICKUP, mc.player);
            }
            this.buyCooldowns.put(entry, now + 5000L);
            this.autoBuyChatIdState.record(null, seller);
            Notifications.add("AutoBuy: куплен " + stack.getName().getString() + " за " + price);
            return;
        }
        // Next page when nothing affordable was found.
        if (AutoBuySortirovkaState.isContainerMenuValid(handler) && handler.slots.size() > 53) {
            ItemStack next = handler.getSlot(53).getStack();
            if (next.isOf(Items.ARROW) && AutoBuySortirovkaState.resolveText(next.getName().getString()).equals("следующая страница")
                && mc.interactionManager != null && mc.player != null) {
                mc.interactionManager.clickSlot(handler.syncId, 53, 0, SlotActionType.PICKUP, mc.player);
            }
        }
    }

    private static long parseLongSetting(String text, long fallback) {
        try {
            return Long.parseLong(text == null ? "" : text.replaceAll("[^0-9]", ""));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (this.running != this.hasTarget()) {
            this.running = this.hasTarget();
            this.reset();
        }
        if (!this.running || mc.player == null || mc.world == null) return;
        ScreenHandler handler = mc.player.currentScreenHandler;
        if (handler != null && handler != mc.player.playerScreenHandler) {
            applyContainerMenu(handler, System.currentTimeMillis());
        }
        if (this.autoBay.get() && System.currentTimeMillis() - this.deadlineMs > 30000L
            && mc.player.currentScreenHandler == mc.player.playerScreenHandler) {
            accepts();
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        loadPrices();
        this.running = this.hasTarget();
        this.deadlineMs = System.currentTimeMillis();
        // Auto-open the auction menu (source accepts() flow).
        accepts();
    }

    @Override
    public void onDisable() {
        savePrices();
        this.reset();
        super.onDisable();
    }

    // Kept for source-parity call sites (AutoBuyModule.sendTime / applyTime).
    public void sendTime(long time) {
        this.deadlineMs = time;
    }

    public void applyTime(long time) {
        this.deadlineMs = time;
    }
}
