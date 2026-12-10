package vesence.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.HeldItemContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vesence.module.impl.misc.NameProtect;

@Environment(EnvType.CLIENT)
@Mixin(ItemModelManager.class)
public abstract class ItemModelManagerSphereHeadMixin {

    @ModifyVariable(
        method = "update(Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/world/World;Lnet/minecraft/util/HeldItemContext;I)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private ItemStack vesence$swapSphereForHead(ItemStack stack, ItemRenderState state, ItemStack stackArg,
                                                ItemDisplayContext mode, World world, HeldItemContext ctx, int seed) {
        PlayerEntity holder = null;
        if (ctx != null) {
            LivingEntity entity = ctx.getEntity();
            if (entity instanceof PlayerEntity p) {
                holder = p;
            }
        }
        return vesence$swap(stack, holder);
    }

    @ModifyVariable(
        method = "updateForLivingEntity(Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/entity/LivingEntity;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private ItemStack vesence$swapSphereForHeadLiving(ItemStack stack, ItemRenderState state, ItemStack stackArg,
                                                      ItemDisplayContext mode, LivingEntity entity) {
        PlayerEntity holder = entity instanceof PlayerEntity p ? p : null;
        return vesence$swap(stack, holder);
    }

    private static ItemStack vesence$swap(ItemStack stack, PlayerEntity holder) {
        NameProtect np = NameProtect.getInstance();
        if (np == null || !np.shouldHideSpheres()) return stack;
        if (stack == null || stack.isEmpty()) return stack;

        String name;
        try {
            name = stack.getName().getString();
        } catch (Throwable t) {
            return stack;
        }
        if (!np.isSphereItemName(name)) return stack;

        if (holder == null) {
            MinecraftClient mc = MinecraftClient.getInstance();
            holder = mc != null ? mc.player : null;
        }
        if (holder == null) return stack;

        ItemStack head = np.buildHeadReplacement(holder);
        return head != null ? head : stack;
    }
}
