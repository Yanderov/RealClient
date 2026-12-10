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
import vesence.utils.inventory.InventorySorter;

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

    @Unique
    private ButtonWidget vesence$inventorySortButton;

    @Unique
    private ButtonWidget vesence$containerSortButton;

    @Unique
    private ButtonWidget vesence$containerInventorySortButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void vesence$addTransferButtons(CallbackInfo ci) {
        Object self = this;
        if (self instanceof InventoryScreen) {
            String sortLabel = "\u0421\u043e\u0440\u0442\u0438\u0440\u043e\u0432\u0430\u0442\u044c";
            String dropLabel = "\u0412\u044b\u0431\u0440\u043e\u0441\u0438\u0442\u044c \u0432\u0441\u0435";
            int sortWidth = this.textRenderer.getWidth(sortLabel) + 20;
            int dropWidth = this.textRenderer.getWidth(dropLabel) + 20;
            int totalWidth = sortWidth + 4 + dropWidth;
            int startX = this.width / 2 - totalWidth / 2;
            this.vesence$inventorySortButton = ButtonWidget
                    .builder(Text.literal(sortLabel), button -> InventorySorter.sortPlayerInventory())
                    .dimensions(startX, this.y - 25, sortWidth, 20)
                    .build();
            this.vesence$inventoryDropButton = ButtonWidget
                    .builder(Text.literal(dropLabel), button -> ContainerTransfer.dropPlayerInventory())
                    .dimensions(startX + sortWidth + 4, this.y - 25, dropWidth, 20)
                    .build();
            this.addDrawableChild(this.vesence$inventorySortButton);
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
        this.vesence$containerSortButton = ButtonWidget
                .builder(Text.literal("Sort chest"), button -> InventorySorter.sortContainer())
                .dimensions(buttonX, buttonY + 78, 85, 20)
                .build();
        this.vesence$containerInventorySortButton = ButtonWidget
                .builder(Text.literal("Sort inv."), button -> InventorySorter.sortPlayerInventory())
                .dimensions(buttonX, buttonY + 104, 85, 20)
                .build();

        this.addDrawableChild(this.vesence$storeButton);
        this.addDrawableChild(this.vesence$takeButton);
        this.addDrawableChild(this.vesence$dropButton);
        this.addDrawableChild(this.vesence$containerSortButton);
        this.addDrawableChild(this.vesence$containerInventorySortButton);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vesence$updateTransferButtons(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (this.vesence$inventoryDropButton != null) {
            this.vesence$inventoryDropButton.visible = true;
            this.vesence$inventoryDropButton.active = ContainerTransfer.hasPlayerInventoryItems();
            this.vesence$inventorySortButton.visible = true;
            this.vesence$inventorySortButton.active = InventorySorter.canSortPlayerInventory();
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
        this.vesence$containerSortButton.visible = !blocked;
        this.vesence$containerInventorySortButton.visible = !blocked;

        this.vesence$storeButton.active = hasPlayerItems;
        this.vesence$takeButton.active = hasContainerItems;
        this.vesence$dropButton.active = hasContainerItems;
        this.vesence$containerSortButton.active = InventorySorter.canSortContainer();
        this.vesence$containerInventorySortButton.active = InventorySorter.canSortPlayerInventory();
    }
}
