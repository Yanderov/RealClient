package vesence.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vesence.Vesence;
import vesence.event.EventManager;
import vesence.event.render.GlassHandsRenderEvent;
import vesence.event.render.HandAnimationEvent;
import vesence.event.render.HandOffsetEvent;
import vesence.event.render.HandShadowRenderEvent;
import vesence.event.render.ItemTransformEvent;
import vesence.event.render.RenderItemEvent;
import vesence.module.impl.movement.FreecamState;
import vesence.module.impl.visuals.CustomHand;
import vesence.module.impl.visuals.CustomModels;
import vesence.module.impl.visuals.ShaderHands;
import vesence.module.impl.visuals.SillyCatModel;
import vesence.module.impl.visuals.ViewModelEditorController;
import vesence.renderengine.postfx.HeldItemEditorOverlay;

@Environment(EnvType.CLIENT)
@Mixin({HeldItemRenderer.class})
public abstract class HeldItemRendererMixin {
   @Unique
   private Hand vesence$currentRenderedHand;

   @Shadow
   private ItemStack mainHand;
   @Shadow
   private ItemStack offHand;
   @Shadow
   private float equipProgressMainHand;
   @Shadow
   private float lastEquipProgressMainHand;
   @Shadow
   private float equipProgressOffHand;
   @Shadow
   private float lastEquipProgressOffHand;

   @Unique
   private static boolean vesence$shouldApplyCustomSwing(
           CustomHand customHand,
           AbstractClientPlayerEntity player,
           Hand hand
   ) {
      if (customHand == null
              || !customHand.willHandleSwing(hand)
              || player.isUsingRiptide()) {
         return false;
      }

      return !player.isUsingItem() || player.getActiveHand() != hand;
   }

   @Redirect(
           method = {"renderArmHoldingItem", "renderArm"},
           at = @At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/entity/PlayerEntityRenderer;renderRightArm(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/util/Identifier;Z)V"
           )
   )
   private void vesence$renderSillyCatRightArm(PlayerEntityRenderer renderer, MatrixStack matrices,
                                                OrderedRenderCommandQueue queue, int light,
                                                Identifier skinTexture, boolean sleeveVisible) {
      if (CustomModels.shouldRenderFirstPersonArm()) {
         SillyCatModel.renderFirstPersonArm(matrices, queue, light, Arm.RIGHT);
         return;
      }
      renderer.renderRightArm(matrices, queue, light, skinTexture, sleeveVisible);
   }

   @Redirect(
           method = {"renderArmHoldingItem", "renderArm"},
           at = @At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/entity/PlayerEntityRenderer;renderLeftArm(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/util/Identifier;Z)V"
           )
   )
   private void vesence$renderSillyCatLeftArm(PlayerEntityRenderer renderer, MatrixStack matrices,
                                               OrderedRenderCommandQueue queue, int light,
                                               Identifier skinTexture, boolean sleeveVisible) {
      if (CustomModels.shouldRenderFirstPersonArm()) {
         SillyCatModel.renderFirstPersonArm(matrices, queue, light, Arm.LEFT);
         return;
      }
      renderer.renderLeftArm(matrices, queue, light, skinTexture, sleeveVisible);
   }

   @Inject(
           method = {"renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"},
           at = {@At("HEAD")},
           cancellable = true
   )
   private void onRenderItemHead(CallbackInfo ci) {
      if (FreecamState.pos != null) {
         ci.cancel();
      }
   }

   @Inject(
           method = {"renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"},
           at = {@At("HEAD")}
   )
   private void onRenderItemPre(float tickProgress, MatrixStack matrices, OrderedRenderCommandQueue orderedRenderCommandQueue, ClientPlayerEntity player, int light, CallbackInfo ci) {
      HeldItemEditorOverlay.getInstance().beginFrame();
      if (FreecamState.pos == null && ShaderHands.shouldRender()) {
         EventManager.call(new GlassHandsRenderEvent(GlassHandsRenderEvent.Phase.PRE, matrices, tickProgress));
      }
   }

   @Inject(
           method = {"renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"},
           at = {@At("TAIL")}
   )
   private void onRenderItemPost(float tickProgress, MatrixStack matrices, OrderedRenderCommandQueue orderedRenderCommandQueue, ClientPlayerEntity player, int light, CallbackInfo ci) {
      if (FreecamState.pos == null && ShaderHands.shouldRender()) {
         EventManager.call(new GlassHandsRenderEvent(GlassHandsRenderEvent.Phase.POST, matrices, tickProgress));
         EventManager.call(new HandShadowRenderEvent(HandShadowRenderEvent.Phase.POST, matrices, tickProgress));
      }
      HeldItemEditorOverlay.getInstance().finishFrame();
   }

   @Inject(
           method = {"renderFirstPersonItem"},
           at = {@At("HEAD")}
   )
   private void onRenderFirstPersonItem(
           AbstractClientPlayerEntity player,
           float tickProgress,
           float pitch,
           Hand hand,
           float swingProgress,
           ItemStack stack,
           float equipProgress,
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           CallbackInfo ci
   ) {
      this.vesence$currentRenderedHand = hand;
      RenderItemEvent renderItemEvent = new RenderItemEvent(matrices, hand);
      EventManager.call(renderItemEvent);
   }

   @Inject(method = "renderFirstPersonItem", at = @At("TAIL"))
   private void vesence$finishRenderFirstPersonItem(
           AbstractClientPlayerEntity player,
           float tickProgress,
           float pitch,
           Hand hand,
           float swingProgress,
           ItemStack stack,
           float equipProgress,
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           CallbackInfo ci
   ) {
      this.vesence$currentRenderedHand = null;
   }

   @Inject(method = "renderFirstPersonMap", at = @At("HEAD"))
   private void vesence$mapItemTransformHook(
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           ItemStack stack,
           CallbackInfo ci
   ) {
      Hand hand = this.vesence$currentRenderedHand == null ? Hand.MAIN_HAND : this.vesence$currentRenderedHand;
      EventManager.call(new ItemTransformEvent(matrices, stack, hand));
      HeldItemEditorOverlay.getInstance().beginItem(hand, stack);
   }

   @Inject(method = "renderFirstPersonMap", at = @At("TAIL"))
   private void vesence$finishMapEditorMask(
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           ItemStack stack,
           CallbackInfo ci
   ) {
      Hand hand = this.vesence$currentRenderedHand == null ? Hand.MAIN_HAND : this.vesence$currentRenderedHand;
      ViewModelEditorController.recordTransform(hand, matrices, stack);
      HeldItemEditorOverlay.getInstance().finishItem(hand);
   }

   @Redirect(
           method = {"renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"},
           at = @At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw(F)F"
           )
   )
   private float redirectGetYaw(ClientPlayerEntity instance, float tickProgress) {

      return MathHelper.lerp(tickProgress, instance.lastRenderYaw, instance.renderYaw);
   }

   @Redirect(
           method = {"renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V"},
           at = @At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch(F)F"
           )
   )
   private float redirectGetPitch(ClientPlayerEntity instance, float tickProgress) {
      return MathHelper.lerp(tickProgress, instance.lastRenderPitch, instance.renderPitch);
   }

   @Inject(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/util/math/MatrixStack;push()V",
                   shift = At.Shift.AFTER
           )}
   )
   private void handOffsetHook(
           AbstractClientPlayerEntity player,
           float tickProgress,
           float pitch,
           Hand hand,
           float swingProgress,
           ItemStack stack,
           float equipProgress,
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           CallbackInfo ci
   ) {
      HandOffsetEvent event = new HandOffsetEvent(matrices, stack, hand);
      EventManager.call(event);

      float scale = event.getScale();
      if (scale != 1.0F) {
         matrices.scale(scale, scale, scale);
      }
   }

   @Inject(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V"
           )},
           require = 0
   )
   private void itemTransformHook(
           AbstractClientPlayerEntity player,
           float tickProgress,
           float pitch,
           Hand hand,
           float swingProgress,
           ItemStack stack,
           float equipProgress,
           MatrixStack matrices,
           OrderedRenderCommandQueue queue,
           int light,
           CallbackInfo ci
   ) {
      EventManager.call(new ItemTransformEvent(matrices, stack, hand));
   }

   @Inject(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V"
           )},
           require = 0
   )
   private void vesence$beginHeldItemEditorMask(
           AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
           float swingProgress, ItemStack stack, float equipProgress, MatrixStack matrices,
           OrderedRenderCommandQueue queue, int light, CallbackInfo ci
   ) {
      HeldItemEditorOverlay.getInstance().beginItem(hand, stack);
   }

   @Inject(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
                   shift = At.Shift.AFTER
           )},
           require = 0
   )
   private void vesence$finishHeldItemEditorMask(
           AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
           float swingProgress, ItemStack stack, float equipProgress, MatrixStack matrices,
           OrderedRenderCommandQueue queue, int light, CallbackInfo ci
   ) {
      HeldItemEditorOverlay.getInstance().finishItem(hand);
   }

   @WrapOperation(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/item/HeldItemRenderer;swingArm(FLnet/minecraft/client/util/math/MatrixStack;ILnet/minecraft/util/Arm;)V"
           )}
   )
   private void handAnimationHook(
           HeldItemRenderer instance,
           float swingProgress,
           MatrixStack matrices,
           int armX,
           Arm arm,
           Operation<Void> original,
           @Local(ordinal = 0, argsOnly = true) AbstractClientPlayerEntity player,
           @Local(ordinal = 0, argsOnly = true) Hand hand
   ) {
      CustomHand customHand = Vesence.get.getManager().get(CustomHand.class);

      if (vesence$shouldApplyCustomSwing(customHand, player, hand)) {
         return;
      }
      original.call(instance, swingProgress, matrices, armX, arm);
   }

   @WrapOperation(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipOffset(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/util/Arm;F)V"
           )}
   )
   private void wrapApplyEquipOffset(
           HeldItemRenderer instance,
           MatrixStack matrices,
           Arm arm,
           float equipProgress,
           Operation<Void> original,
           @Local(ordinal = 0, argsOnly = true) AbstractClientPlayerEntity player,
           @Local(ordinal = 0, argsOnly = true) Hand hand,
           @Local(ordinal = 2, argsOnly = true) float swingProgress
   ) {
      CustomHand customHand = Vesence.get.getManager().get(CustomHand.class);

      if (vesence$shouldApplyCustomSwing(customHand, player, hand)) {
         HandAnimationEvent event = new HandAnimationEvent(matrices, hand, swingProgress);
         EventManager.call(event);
         return;
      }
      if (customHand != null && customHand.isHideVanilla()) {
         equipProgress = 0.0F;
      }
      original.call(instance, matrices, arm, equipProgress);
   }

   @WrapOperation(
           method = {"renderFirstPersonItem"},
           at = {@At(
                   value = "INVOKE",
                   target = "Lnet/minecraft/client/render/entity/state/Lancing;method_75391(FLnet/minecraft/client/util/math/MatrixStack;ILnet/minecraft/util/Arm;)V"
           )},
           require = 0
   )
   private void wrapStabSwing(
           float swingProgress,
           MatrixStack matrices,
           int armX,
           Arm arm,
           Operation<Void> original,
           @Local(ordinal = 0, argsOnly = true) AbstractClientPlayerEntity player,
           @Local(ordinal = 0, argsOnly = true) Hand hand
   ) {
      CustomHand customHand = Vesence.get.getManager().get(CustomHand.class);

      if (vesence$shouldApplyCustomSwing(customHand, player, hand)) {
         return;
      }
      original.call(swingProgress, matrices, armX, arm);
   }
}
