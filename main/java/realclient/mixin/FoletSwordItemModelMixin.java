package realclient.mixin;

import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import realclient.RealClient;
import realclient.module.impl.visuals.FoletSword;

@Mixin(ItemModelManager.class)
public abstract class FoletSwordItemModelMixin {
    private static final Identifier FOLET_MODEL_SELECTOR = Identifier.of("minecraft", "diamond_sword");

    @ModifyVariable(
            method = "update(Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/world/World;Lnet/minecraft/util/HeldItemContext;I)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private ItemStack realclient$applyFoletSwordModel(
            ItemStack original,
            ItemRenderState renderState,
            ItemStack methodStack,
            ItemDisplayContext displayContext,
            World world,
            HeldItemContext itemOwner,
            int seed
    ) {

        if (FoletSword.isPreviewStack(original)) {
            return original;
        }

        FoletSword module = realclient$getFoletSword();
        if (module == null || !module.enable) {
            return original;
        }

        String selectedSkin = module.getSelectedSkin(original);
        if (selectedSkin == null) {
            return original;
        }

        if (module.isSelfOnly()) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || itemOwner == null || itemOwner.getEntity() != client.player) {
                return original;
            }
        }

        ItemStack renderStack = original.copy();
        renderStack.set(DataComponentTypes.ITEM_MODEL, FOLET_MODEL_SELECTOR);
        renderStack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(
                List.of(),
                List.of(),
                List.of(selectedSkin),
                List.of()
        ));
        return renderStack;
    }

    private static FoletSword realclient$getFoletSword() {
        if (!RealClient.isModInitialized() || RealClient.get == null || RealClient.get.manager == null) {
            return null;
        }
        return RealClient.get.manager.get(FoletSword.class);
    }
}
