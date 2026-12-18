package com.blockclover.mixin;

import com.blockclover.client.combat.ComboOneFirstPerson;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemInHandRenderer.class})
abstract class FirstPersonItemSleeveMixin {
   @Shadow
   private ItemStack offHandItem;

   @WrapOperation(
      method = {"submitHandsWithItems"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/client/renderer/ItemInHandRenderer$HandRenderSelection;renderMainHand:Z"
      )}
   )
   private boolean blockclover$chooseHands(@Coerce Object selection, Operation<Boolean> original) {
      ComboOneFirstPerson.beginHands(((FirstPersonHandSelectionAccessor)selection).blockclover$offHand() && !this.offHandItem.isEmpty());
      return (Boolean)original.call(new Object[]{selection});
   }

   @Inject(
      method = {"renderItem"},
      at = {@At("HEAD")}
   )
   private void blockclover$itemSleeve(
      LivingEntity entity, ItemStack item, ItemDisplayContext context, PoseStack stack, SubmitNodeCollector collector, int light, CallbackInfo ci
   ) {
      if (!item.isEmpty()
         && (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
         && entity instanceof AbstractClientPlayer player) {
         ComboOneFirstPerson.drawAtItem(player, context, stack, collector, light);
      }
   }
}
