package realclient.module.impl.world;

import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.VaultBlock;
import net.minecraft.block.entity.VaultBlockEntity;
import net.minecraft.block.enums.VaultState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import realclient.event.EventInit;
import realclient.event.impl.EventUpdate;
import realclient.module.api.Category;
import realclient.module.api.IModule;
import realclient.module.api.Module;
import realclient.module.api.setting.Setting;
import realclient.module.api.setting.impl.BooleanSetting;
import realclient.module.api.setting.impl.ListSetting;
import realclient.module.api.setting.impl.SliderSetting;
import realclient.module.api.setting.impl.StringSetting;

@IModule(name = "Auto Vault", description = "Автоматически открывает вольты, когда в них крутится нужный предмет", category = Category.PVE, bind = -1)
@Environment(EnvType.CLIENT)
public final class AutoVault extends Module {
    private final BooleanSetting obychnyeVolty = new BooleanSetting("Обычные вольты", true);
    private final BooleanSetting ominousVolty = new BooleanSetting("Ominous вольты", true);
    private final BooleanSetting filterPoPredmetu = new BooleanSetting("Фильтр по предмету", true);
    private final ListSetting multiSelectSetting = new ListSetting(
            "Нужные предметы",
            "Трезубец",
            "Булава",
            "Тяжёлое ядро",
            "Зачарованная книга"
        ).hidden(() -> !this.filterPoPredmetu.get());
    private final BooleanSetting onlyWindBurst = new BooleanSetting("Только Wind Burst", true)
        .hidden(() -> !(this.filterPoPredmetu.get() && this.isSelected("Зачарованная книга")));
    private final BooleanSetting showItemOption = new BooleanSetting("Показывать предмет", true);
    private final StringSetting textInputSetting = new StringSetting("Свои предметы (id через запятую)", "", 256)
        .hidden(() -> !this.filterPoPredmetu.get());
    private final SliderSetting delayTiki = new SliderSetting("Задержка (тики)", 8.0, 2.0, 20.0, 1.0);
    private int count;

    private boolean isSelected(String name) {
        return this.multiSelectSetting.selected.contains(name);
    }

    private void handleItemStack(ItemStack stack, boolean flag, boolean active) {
        if (mc.inGameHud != null) {
            Formatting chatFormatting = active ? Formatting.GREEN : Formatting.RED;
            MutableText text = Text.literal(flag ? "Ominous: " : "Вольт: ")
                .formatted(Formatting.GRAY)
                .append(stack.getName().copy().formatted(chatFormatting));
            if (stack.isOf(Items.ENCHANTED_BOOK) && this.isStackValid(stack)) {
                text.append(Text.literal(" [Wind Burst]").formatted(Formatting.LIGHT_PURPLE));
            }

            mc.inGameHud.setOverlayMessage(text, false);
        }
    }

    private boolean isStackValid(ItemStack stack) {
        ItemEnchantmentsComponent itemEnchantments = stack.getOrDefault(DataComponentTypes.STORED_ENCHANTMENTS, ItemEnchantmentsComponent.DEFAULT);
        if (itemEnchantments.isEmpty()) {
            return false;
        }

        for (net.minecraft.registry.entry.RegistryEntry<net.minecraft.enchantment.Enchantment> holder : itemEnchantments.getEnchantments()) {
            if (holder.matchesKey(Enchantments.WIND_BURST)) {
                return true;
            }
        }

        return false;
    }

    private boolean matchesItemStack(ItemStack stack) {
        String text = this.textInputSetting.input;
        if (text != null && !text.isBlank()) {
            for (String otherText : text.split("[,;\\s]+")) {
                if (!otherText.isBlank()) {
                    Identifier id = Identifier.tryParse(otherText.trim().toLowerCase(Locale.ROOT));
                    if (id != null) {
                        Item item = Registries.ITEM.getOptionalValue(id).orElse(null);
                        if (item != null && stack.isOf(item)) {
                            return true;
                        }
                    }
                }
            }

            return false;
        } else {
            return false;
        }
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.count = 0;
    }

    @Override
    public void onDisable() {
        this.count = 0;
        super.onDisable();
    }

    private boolean isValidItemStack(ItemStack stack) {
        if (this.isSelected("Трезубец") && stack.isOf(Items.TRIDENT)) {
            return true;
        } else if (this.isSelected("Булава") && stack.isOf(Items.MACE)) {
            return true;
        } else if (this.isSelected("Тяжёлое ядро") && stack.isOf(Items.HEAVY_CORE)) {
            return true;
        } else {
            return !this.isSelected("Зачарованная книга") || !stack.isOf(Items.ENCHANTED_BOOK) || this.onlyWindBurst.get() && !this.isStackValid(stack)
                ? this.matchesItemStack(stack)
                : true;
        }
    }

    @EventInit
    public void onUpdate(EventUpdate event) {
        if (mc.player != null && mc.world != null && mc.interactionManager != null) {
            if (this.count > 0) {
                this.count--;
            }

            if (mc.currentScreen == null && !mc.player.isUsingItem() && !mc.player.isDead()) {
                if (mc.crosshairTarget instanceof BlockHitResult hit) {
                    BlockState state = mc.world.getBlockState(hit.getBlockPos());
                    if (state.getBlock() instanceof VaultBlock) {
                        if (state.get(VaultBlock.VAULT_STATE) == VaultState.ACTIVE) {
                            boolean flag = state.get(VaultBlock.OMINOUS);
                            if (flag ? this.ominousVolty.get() : this.obychnyeVolty.get()) {
                                if (mc.world.getBlockEntity(hit.getBlockPos()) instanceof VaultBlockEntity vaultBlockEntity) {
                                    ItemStack stack = vaultBlockEntity.getSharedData().getDisplayItem();
                                    boolean active;
                                    if (this.filterPoPredmetu.get()) {
                                        if (stack.isEmpty()) {
                                            return;
                                        }

                                        active = this.isValidItemStack(stack);
                                    } else {
                                        active = true;
                                    }

                                    if (!stack.isEmpty() && this.showItemOption.get()) {
                                        this.handleItemStack(stack, flag, active);
                                    }

                                    if (this.count <= 0 && active) {
                                        Hand interactionHand = this.resolveInteractionHand(flag);
                                        if (interactionHand != null) {
                                            if (mc.interactionManager.interactBlock(mc.player, interactionHand, hit).isAccepted()) {
                                                mc.player.swingHand(interactionHand);
                                                this.count = Math.max(1, Math.round(this.delayTiki.get().floatValue()));
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public AutoVault() {
        this.multiSelectSetting.selected.addAll(java.util.Arrays.asList("Трезубец", "Булава", "Тяжёлое ядро", "Зачарованная книга"));
        this.addSettings(new Setting[]{this.obychnyeVolty, this.ominousVolty, this.filterPoPredmetu, this.multiSelectSetting, this.onlyWindBurst, this.showItemOption, this.textInputSetting, this.delayTiki});
    }

    private Hand resolveInteractionHand(boolean flag) {
        Item item = flag ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY;
        if (mc.player.getMainHandStack().isOf(item)) {
            return Hand.MAIN_HAND;
        } else {
            return mc.player.getOffHandStack().isOf(item) ? Hand.OFF_HAND : null;
        }
    }
}
