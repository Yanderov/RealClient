package realclient.mixin;

import java.util.List;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.utils.inventory.ShulkerContents;
import realclient.utils.inventory.ShulkerContentsCache;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ShulkerNetworkCacheMixin {

    @Inject(
            method = "onEntityTrackerUpdate",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/world/ClientWorld;getEntityById(I)Lnet/minecraft/entity/Entity;"
            )
    )
    private void realclient$cacheDroppedShulkerStack(EntityTrackerUpdateS2CPacket packet, CallbackInfo ci) {
        for (DataTracker.SerializedEntry<?> entry : packet.trackedValues()) {
            if (!(entry.value() instanceof ItemStack stack)) {
                continue;
            }
            DefaultedList<ItemStack> items = ShulkerContents.fromStack(stack);
            if (ShulkerContents.hasItems(items)) {
                ShulkerContentsCache.putEntity(packet.id(), items);
            }
        }
    }

    @Inject(method = "onBlockEntityUpdate", at = @At("TAIL"))
    private void realclient$cacheShulkerBlockEntity(BlockEntityUpdateS2CPacket packet, CallbackInfo ci) {
        if (packet.getBlockEntityType() != BlockEntityType.SHULKER_BOX || packet.getNbt() == null) {
            return;
        }
        DefaultedList<ItemStack> items = ShulkerContents.fromNbt(packet.getNbt());
        if (ShulkerContents.hasItems(items)) {
            ShulkerContentsCache.put(packet.getPos(), items);
        }
    }

    @Inject(method = "onInventory", at = @At("TAIL"))
    private void realclient$cacheOpenedShulker(InventoryS2CPacket packet, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !(client.player.currentScreenHandler instanceof ShulkerBoxScreenHandler)
                || packet.syncId() != client.player.currentScreenHandler.syncId) {
            return;
        }
        BlockPos pos = ShulkerContentsCache.getLastOpenedPos();
        if (pos == null) {
            return;
        }
        List<ItemStack> contents = packet.contents();
        DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
        for (int i = 0; i < items.size() && i < contents.size(); i++) {
            items.set(i, contents.get(i).copy());
        }
        ShulkerContentsCache.put(pos, items);
    }

    @Inject(method = "onScreenHandlerSlotUpdate", at = @At("TAIL"))
    private void realclient$cacheOpenedShulkerSlot(ScreenHandlerSlotUpdateS2CPacket packet, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null
                || !(client.player.currentScreenHandler instanceof ShulkerBoxScreenHandler handler)
                || packet.getSyncId() != handler.syncId) {
            return;
        }
        BlockPos pos = ShulkerContentsCache.getLastOpenedPos();
        if (pos == null) {
            return;
        }
        DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
        for (int i = 0; i < items.size() && i < handler.slots.size(); i++) {
            items.set(i, handler.getSlot(i).getStack().copy());
        }
        ShulkerContentsCache.put(pos, items);
    }
}
