package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.AbstractBlock;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.module.impl.movement.WebIgnore;
import realclient.module.impl.movement.NoWebController;

/** Skycore Web Ignore hook: emptied cobweb shapes let the crosshair pass through to the block behind. */
@Environment(EnvType.CLIENT)
@Mixin(AbstractBlock.AbstractBlockState.class)
public abstract class WebIgnoreBlockStateMixin {

    @Inject(method = "getCollisionShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void realclient$webIgnoreCollision(BlockView world, net.minecraft.util.math.BlockPos pos,
                                               CallbackInfoReturnable<VoxelShape> cir) {
        if (WebIgnore.shouldIgnore((AbstractBlock.AbstractBlockState) (Object) this)
                || NoWebController.isCobwebBypass((AbstractBlock.AbstractBlockState) (Object) this)) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }

    @Inject(method = "getOutlineShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void realclient$webIgnoreOutline(BlockView world, net.minecraft.util.math.BlockPos pos,
                                             CallbackInfoReturnable<VoxelShape> cir) {
        if (WebIgnore.shouldIgnore((AbstractBlock.AbstractBlockState) (Object) this)
                || NoWebController.isCobwebBypass((AbstractBlock.AbstractBlockState) (Object) this)) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }

    @Inject(method = "getRaycastShape(Lnet/minecraft/world/BlockView;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/shape/VoxelShape;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void realclient$webIgnoreRaycast(BlockView world, net.minecraft.util.math.BlockPos pos,
                                             CallbackInfoReturnable<VoxelShape> cir) {
        if (WebIgnore.shouldIgnore((AbstractBlock.AbstractBlockState) (Object) this)
                || NoWebController.isCobwebBypass((AbstractBlock.AbstractBlockState) (Object) this)) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }
}
