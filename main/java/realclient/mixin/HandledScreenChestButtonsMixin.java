package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import realclient.utils.inventory.ContainerTransfer;

@Environment(EnvType.CLIENT)
@Mixin(HandledScreen.class)
public abstract class HandledScreenChestButtonsMixin extends Screen {

    @Shadow
    protected int x;

    @Shadow
    protected int y;

    @Shadow
    protected int backgroundWidth;

    @Shadow
    protected int backgroundHeight;

    private HandledScreenChestButtonsMixin(Text title) {
        super(title);
    }

    @Unique
    private ButtonWidget realclient$storeButton;

    @Unique
    private ButtonWidget realclient$takeButton;

    @Unique
    private ButtonWidget realclient$dropButton;

    @Unique
    private ButtonWidget realclient$inventoryDropButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void realclient$addTransferButtons(CallbackInfo ci) {
        Object self = this;
        if (self instanceof InventoryScreen) {
            String dropLabel = "Drop all";
            int dropWidth = this.textRenderer.getWidth(dropLabel) + 20;
            int startX = this.width / 2 - dropWidth / 2;
            this.realclient$inventoryDropButton = ButtonWidget
                    .builder(Text.literal(dropLabel), button -> ContainerTransfer.dropPlayerInventory())
                    .dimensions(startX, this.y - 25, dropWidth, 20)
                    .build();
            this.addDrawableChild(this.realclient$inventoryDropButton);
            return;
        }

        if (!ContainerTransfer.isSupported(
                MinecraftClient.getInstance().player == null
                        ? null
                        : MinecraftClient.getInstance().player.currentScreenHandler)) {
            return;
        }

        int buttonX = this.x + this.backgroundWidth + 4;
        int buttonY = this.y + 3;

        this.realclient$storeButton = ButtonWidget
                .builder(Text.literal("Deposit"), button -> ContainerTransfer.storeAll())
                .dimensions(buttonX, buttonY, 85, 20)
                .build();
        this.realclient$takeButton = ButtonWidget
                .builder(Text.literal("Take"), button -> ContainerTransfer.takeAll())
                .dimensions(buttonX, buttonY + 26, 85, 20)
                .build();
        this.realclient$dropButton = ButtonWidget
                .builder(Text.literal("Drop all"), button -> ContainerTransfer.dropAll())
                .dimensions(buttonX, buttonY + 52, 85, 20)
                .build();

        this.addDrawableChild(this.realclient$storeButton);
        this.addDrawableChild(this.realclient$takeButton);
        this.addDrawableChild(this.realclient$dropButton);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void realclient$updateTransferButtons(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.realclient$inventoryDropButton != null) {
            this.realclient$inventoryDropButton.visible = true;
            this.realclient$inventoryDropButton.active = ContainerTransfer.hasPlayerInventoryItems();
            return;
        }

        if (this.realclient$storeButton == null) {
            return;
        }

        boolean blocked = ContainerTransfer.isBlockedContainer();
        boolean hasContainerItems = !blocked && ContainerTransfer.hasContainerItems();
        boolean hasPlayerItems = !blocked && ContainerTransfer.hasPlayerItems();

        this.realclient$storeButton.visible = !blocked;
        this.realclient$takeButton.visible = !blocked;
        this.realclient$dropButton.visible = !blocked;

        this.realclient$storeButton.active = hasPlayerItems;
        this.realclient$takeButton.active = hasContainerItems;
        this.realclient$dropButton.active = hasContainerItems;
    }
}
