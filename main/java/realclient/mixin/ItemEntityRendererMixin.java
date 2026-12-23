package realclient.mixin;

import java.util.HashMap;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import realclient.RealClient;
import realclient.accessor.IItemEntityRenderState;
import realclient.module.impl.visuals.ItemPhysic;

@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin extends EntityRenderer<ItemEntity, ItemEntityRenderState> {

    @Shadow
    @Final
    private Random random;

    @Unique
    private static final HashMap<Integer, Integer> realclient$groundHoldMap = new HashMap<>();

    protected ItemEntityRendererMixin(EntityRendererFactory.Context context) {
        super(context);
    }

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
    private void onUpdateRenderState(ItemEntity entity, ItemEntityRenderState state, float tickDelta, CallbackInfo ci) {
        boolean stableGround = realclient$resolveGroundState(entity, entity.isOnGround());
        ((IItemEntityRenderState) state).setOnGround(stableGround);
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void onRender(ItemEntityRenderState state, MatrixStack matrixStack, OrderedRenderCommandQueue orderedRenderCommandQueue, CameraRenderState cameraRenderState, CallbackInfo ci) {
        if (RealClient.get != null && RealClient.get.manager != null) {
            ItemPhysic itemPhysic = RealClient.get.manager.get(ItemPhysic.class);
            if (itemPhysic != null && itemPhysic.enable) {
                if (state.itemRenderState.isEmpty()) {
                    ci.cancel();
                    return;
                }
                matrixStack.push();
                Box box = state.itemRenderState.getModelBoundingBox();
                float f6 = (float) -box.minY;

                matrixStack.translate(0.0f, f6, 0.0f);

                float itemRotation = ItemEntity.getRotation(state.age, state.uniqueOffset);
                boolean onGround = ((IItemEntityRenderState) state).isOnGround();

                if (onGround) {
                    matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
                    matrixStack.multiply(RotationAxis.POSITIVE_Z.rotation(itemRotation));
                } else {
                    matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(itemRotation * 300.0f));
                    matrixStack.multiply(RotationAxis.POSITIVE_Y.rotation(itemRotation));
                }

                ItemEntityRenderer.render(matrixStack, orderedRenderCommandQueue, state.light, state, this.random, box);

                matrixStack.pop();

                super.render(state, matrixStack, orderedRenderCommandQueue, cameraRenderState);

                ci.cancel();
            }
        }
    }

    @Unique
    private static boolean realclient$resolveGroundState(ItemEntity entity, boolean onGround) {
        int entityId = entity.getId();
        if (onGround) {
            realclient$groundHoldMap.put(entityId, 8);
            if (realclient$groundHoldMap.size() > 4096) {
                realclient$groundHoldMap.clear();
            }
            return true;
        }
        Integer holdTicks = realclient$groundHoldMap.get(entityId);
        if (holdTicks == null || holdTicks <= 0) {
            return false;
        }
        Vec3d velocity = entity.getVelocity();
        boolean lowMotion = Math.abs(velocity.x) <= 0.08 && Math.abs(velocity.y) <= 0.08 && Math.abs(velocity.z) <= 0.08;
        if (!lowMotion) {
            realclient$groundHoldMap.remove(entityId);
            return false;
        }
        if (holdTicks == 1) {
            realclient$groundHoldMap.remove(entityId);
        } else {
            realclient$groundHoldMap.put(entityId, holdTicks - 1);
        }
        return true;
    }
}
