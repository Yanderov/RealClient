package vesence.mixin;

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

import vesence.utils.inventory.ContainerTransfer;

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
    private ButtonWidget vesence$storeButton;

    @Unique
    private ButtonWidget vesence$takeButton;

    @Unique
    private ButtonWidget vesence$dropButton;

    @Unique
    private ButtonWidget vesence$inventoryDropButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void vesence$addTransferButtons(CallbackInfo ci) {
        Object self = this;
        if (self instanceof InventoryScreen) {
            String dropLabel = "Drop all";
            int dropWidth = this.textRenderer.getWidth(dropLabel) + 20;
            int startX = this.width / 2 - dropWidth / 2;
            this.vesence$inventoryDropButton = ButtonWidget
                    .builder(Text.literal(dropLabel), button -> ContainerTransfer.dropPlayerInventory())
                    .dimensions(startX, this.y - 25, dropWidth, 20)
                    .build();
            this.addDrawableChild(this.vesence$inventoryDropButton);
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

        this.vesence$storeButton = ButtonWidget
                .builder(Text.literal("Deposit"), button -> ContainerTransfer.storeAll())
                .dimensions(buttonX, buttonY, 85, 20)
                .build();
        this.vesence$takeButton = ButtonWidget
                .builder(Text.literal("Take"), button -> ContainerTransfer.takeAll())
                .dimensions(buttonX, buttonY + 26, 85, 20)
                .build();
        this.vesence$dropButton = ButtonWidget
                .builder(Text.literal("Drop all"), button -> ContainerTransfer.dropAll())
                .dimensions(buttonX, buttonY + 52, 85, 20)
                .build();

        this.addDrawableChild(this.vesence$storeButton);
        this.addDrawableChild(this.vesence$takeButton);
        this.addDrawableChild(this.vesence$dropButton);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vesence$updateTransferButtons(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.vesence$inventoryDropButton != null) {
            this.vesence$inventoryDropButton.visible = true;
            this.vesence$inventoryDropButton.active = ContainerTransfer.hasPlayerInventoryItems();
            return;
        }

        if (this.vesence$storeButton == null) {
            return;
        }

        boolean blocked = ContainerTransfer.isBlockedContainer();
        boolean hasContainerItems = !blocked && ContainerTransfer.hasContainerItems();
        boolean hasPlayerItems = !blocked && ContainerTransfer.hasPlayerItems();

        this.vesence$storeButton.visible = !blocked;
        this.vesence$takeButton.visible = !blocked;
        this.vesence$dropButton.visible = !blocked;

        this.vesence$storeButton.active = hasPlayerItems;
        this.vesence$takeButton.active = hasContainerItems;
        this.vesence$dropButton.active = hasContainerItems;
    }
}
