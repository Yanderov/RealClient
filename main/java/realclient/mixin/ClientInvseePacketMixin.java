package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerPropertyUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.utils.invsee.InventoryCaptureSession;

/** Invsee exploit: сообщает сессии захвата об обновлении содержимого контейнера (Silent ClientInvseePacketMixin). */
@Environment(EnvType.CLIENT)
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientInvseePacketMixin {

    @Inject(method = "onInventory", at = @At("TAIL"))
    private void silentrot$invseeContent(InventoryS2CPacket packet, CallbackInfo callback) {
        InventoryCaptureSession.contentReceived(packet.syncId());
    }

    @Inject(method = "onScreenHandlerSlotUpdate", at = @At("TAIL"))
    private void silentrot$invseeSlot(ScreenHandlerSlotUpdateS2CPacket packet, CallbackInfo callback) {
        InventoryCaptureSession.slotReceived(packet.getSyncId());
    }

    @Inject(method = "onScreenHandlerPropertyUpdate", at = @At("TAIL"))
    private void silentrot$invseeData(ScreenHandlerPropertyUpdateS2CPacket packet, CallbackInfo callback) {
        InventoryCaptureSession.slotReceived(packet.getSyncId());
    }
}
