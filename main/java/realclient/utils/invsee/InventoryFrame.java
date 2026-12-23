package realclient.utils.invsee;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Identifier;
import realclient.mixin.ScreenHandlerPropertiesAccessor;

/** Кадр инвентаря, передаваемый между двумя клиентами (Silent InventoryFrame). */
public record InventoryFrame(Identifier menuType, Text title, List<ItemStack> items, ItemStack carried, int[] data) {

    public static InventoryFrame decode(DataInputStream input) throws IOException {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            throw new IOException("Вы не в игре");
        }
        RegistryOps<NbtElement> ops = client.world.getRegistryManager().getOps(NbtOps.INSTANCE);
        NbtSizeTracker tracker = NbtSizeTracker.of(67108864L);
        Identifier menuType = Identifier.of(input.readUTF());
        Text title = TextCodecs.CODEC.parse(ops, NbtIo.read(input, tracker)).getOrThrow();
        int slots = input.readInt();
        if (slots < 1 || slots > 256) {
            throw new IOException("Некорректное число слотов");
        }
        ArrayList<ItemStack> stacks = new ArrayList<>(slots);
        for (int i = 0; i < slots; i++) {
            stacks.add(ItemStack.OPTIONAL_CODEC.parse(ops, NbtIo.read(input, tracker)).getOrThrow());
        }
        ItemStack carried = ItemStack.OPTIONAL_CODEC.parse(ops, NbtIo.read(input, tracker)).getOrThrow();
        int dataCount = input.readInt();
        if (dataCount < 0 || dataCount > 128) {
            throw new IOException("Некорректные данные окна");
        }
        int[] data = new int[dataCount];
        for (int i = 0; i < dataCount; i++) {
            data[i] = input.readInt();
        }
        if (input.available() != 0) {
            throw new IOException("Лишние данные инвентаря");
        }
        return new InventoryFrame(menuType, title, stacks, carried, data);
    }

    public static byte[] capture(HandledScreen<?> screen) throws IOException {
        MinecraftClient client = MinecraftClient.getInstance();
        ScreenHandler handler = screen.getScreenHandler();
        RegistryOps<NbtElement> ops = client.world.getRegistryManager().getOps(NbtOps.INSTANCE);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeByte(0);
        output.writeUTF(Registries.SCREEN_HANDLER.getId(handler.getType()).toString());
        NbtIo.writeForPacket(TextCodecs.CODEC.encodeStart(ops, screen.getTitle()).getOrThrow(), output);
        if (handler.slots.size() > 256) {
            throw new IOException("Слишком много слотов в окне");
        }
        output.writeInt(handler.slots.size());
        for (Slot slot : handler.slots) {
            NbtIo.writeForPacket(ItemStack.OPTIONAL_CODEC.encodeStart(ops, slot.getStack()).getOrThrow(), output);
        }
        NbtIo.writeForPacket(ItemStack.OPTIONAL_CODEC.encodeStart(ops, handler.getCursorStack()).getOrThrow(), output);
        List<Property> properties = ((ScreenHandlerPropertiesAccessor) handler).silentrot$invseeData();
        if (properties.size() > 128) {
            throw new IOException("Слишком много данных окна");
        }
        output.writeInt(properties.size());
        for (Property property : properties) {
            output.writeInt(property.get());
        }
        if (buffer.size() > 16777216) {
            throw new IOException("Инвентарь слишком большой");
        }
        return buffer.toByteArray();
    }

    public static byte[] status(int code, String message) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(buffer);
            output.writeByte(code);
            output.writeUTF(message);
            return buffer.toByteArray();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
