package realclient.utils.inventory;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.Component;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.datafixer.TypeReferences;
import net.minecraft.entity.TypedEntityData;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryOps;
import net.minecraft.util.collection.DefaultedList;

public final class ShulkerContents {
    private static final int WAVE_DATA_VERSION = 2586;

    private ShulkerContents() {
    }

    public static DefaultedList<ItemStack> fromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }

        ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
        if (container != null) {
            DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
            container.copyTo(items);
            if (hasItems(items)) {
                return items;
            }
        }

        TypedEntityData<?> blockEntityData = stack.get(DataComponentTypes.BLOCK_ENTITY_DATA);
        if (blockEntityData != null) {
            DefaultedList<ItemStack> items = fromNbt(blockEntityData.copyNbtWithoutId());
            if (items != null) {
                return items;
            }
        }

        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (customData != null) {
            DefaultedList<ItemStack> items = fromNbt(customData.copyNbt());
            if (items != null) {
                return items;
            }
        }

        DefaultedList<ItemStack> componentItems = fromEveryComponent(stack);
        if (hasItems(componentItems)) {
            return componentItems;
        }

        return fromEncodedStack(stack);
    }

    private static DefaultedList<ItemStack> fromEveryComponent(ItemStack stack) {
        DynamicOps<NbtElement> ops = registryOps();
        if (ops == null) {
            return null;
        }
        for (Component<?> component : stack.getComponents()) {
            Object value = component.value();
            if (value instanceof ContainerComponent container) {
                DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
                container.copyTo(items);
                if (hasItems(items)) {
                    return items;
                }
            } else if (value instanceof NbtComponent nbt) {
                DefaultedList<ItemStack> items = findContents(nbt.copyNbt(), ops, 0);
                if (hasItems(items)) {
                    return items;
                }
            } else if (value instanceof TypedEntityData<?> entityData) {
                DefaultedList<ItemStack> items = findContents(entityData.copyNbtWithoutId(), ops, 0);
                if (hasItems(items)) {
                    return items;
                }
            }

            try {
                Optional<NbtElement> encoded = component.encode(ops).result();
                if (encoded.isPresent()) {
                    DefaultedList<ItemStack> items = findContents(encoded.get(), ops, 0);
                    if (hasItems(items)) {
                        return items;
                    }
                }
            } catch (RuntimeException ignored) {

            }
        }
        return null;
    }

    public static DefaultedList<ItemStack> fromNbt(NbtCompound root) {
        if (root == null) {
            return null;
        }
        DynamicOps<NbtElement> ops = registryOps();
        return ops == null ? null : findContents(root, ops, 0);
    }

    private static DefaultedList<ItemStack> fromEncodedStack(ItemStack stack) {
        DynamicOps<NbtElement> ops = registryOps();
        if (ops == null) {
            return null;
        }
        Optional<NbtElement> encoded = ItemStack.CODEC.encodeStart(ops, stack).result();
        return encoded.map(element -> findContents(element, ops, 0)).orElse(null);
    }

    private static DynamicOps<NbtElement> registryOps() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return null;
        }
        return RegistryOps.of(NbtOps.INSTANCE, client.world.getRegistryManager());
    }

    private static DefaultedList<ItemStack> findContents(
            NbtElement element, DynamicOps<NbtElement> ops, int depth) {
        if (element == null || depth > 10) {
            return null;
        }
        if (element instanceof NbtCompound compound) {

            for (String key : List.of("minecraft:container", "container", "Items", "items")) {
                NbtElement value = compound.get(key);
                if (value instanceof NbtList list) {
                    DefaultedList<ItemStack> decoded = decodeItemList(list, ops);
                    if (hasItems(decoded)) {
                        return decoded;
                    }
                }
            }

            for (String key : List.of(
                    "BlockEntityTag", "block_entity_data", "minecraft:block_entity_data",
                    "custom_data", "minecraft:custom_data", "tag", "components")) {
                DefaultedList<ItemStack> nested = findContents(compound.get(key), ops, depth + 1);
                if (hasItems(nested)) {
                    return nested;
                }
            }
            for (NbtElement value : compound.values()) {
                if (value instanceof NbtCompound || value instanceof NbtList) {
                    DefaultedList<ItemStack> nested = findContents(value, ops, depth + 1);
                    if (hasItems(nested)) {
                        return nested;
                    }
                }
            }
        } else if (element instanceof NbtList list) {
            for (NbtElement value : list) {
                if (value instanceof NbtCompound || value instanceof NbtList) {
                    DefaultedList<ItemStack> nested = findContents(value, ops, depth + 1);
                    if (hasItems(nested)) {
                        return nested;
                    }
                }
            }
        }
        return null;
    }

    private static DefaultedList<ItemStack> decodeItemList(
            NbtList encodedItems, DynamicOps<NbtElement> ops) {
        DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
        for (int index = 0; index < encodedItems.size(); index++) {
            if (!(encodedItems.get(index) instanceof NbtCompound encodedItem)) {
                continue;
            }

            int slot = index;
            if (encodedItem.getInt("slot").isPresent()) {
                slot = encodedItem.getInt("slot", index);
            } else if (encodedItem.getByte("Slot").isPresent()) {
                slot = Byte.toUnsignedInt(encodedItem.getByte("Slot", (byte) index));
            }
            if (slot < 0 || slot >= items.size()) {
                continue;
            }

            NbtCompound itemData;
            if (encodedItem.get("item") instanceof NbtCompound nestedItem) {
                itemData = nestedItem.copy();
            } else {
                itemData = encodedItem.copy();
                itemData.remove("slot");
                itemData.remove("Slot");
            }
            Optional<ItemStack> decoded = decodeItem(itemData, ops);
            if (decoded.isPresent()) {
                items.set(slot, decoded.get());
            }
        }
        return hasItems(items) ? items : null;
    }

    private static Optional<ItemStack> decodeItem(NbtCompound itemData, DynamicOps<NbtElement> ops) {
        if (itemData.contains("Count") || itemData.contains("tag")) {
            NbtElement fixed = MinecraftClient.getInstance().getDataFixer().update(
                    TypeReferences.ITEM_STACK,
                    new Dynamic<>(NbtOps.INSTANCE, itemData),
                    WAVE_DATA_VERSION,
                    SharedConstants.getGameVersion().dataVersion().id()
            ).getValue();
            if (fixed instanceof NbtCompound compound) {
                return ItemStack.CODEC.parse(ops, compound).result();
            }
            return Optional.empty();
        }
        return ItemStack.CODEC.parse(ops, itemData).result();
    }

    public static DefaultedList<ItemStack> copy(DefaultedList<ItemStack> source) {
        if (source == null) {
            return null;
        }
        DefaultedList<ItemStack> copy = DefaultedList.ofSize(27, ItemStack.EMPTY);
        for (int i = 0; i < copy.size() && i < source.size(); i++) {
            copy.set(i, source.get(i).copy());
        }
        return copy;
    }

    public static boolean hasItems(DefaultedList<ItemStack> items) {
        if (items == null) {
            return false;
        }
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
