package net.arna.jcraft.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.arna.jcraft.client.aim.GunAimHandler;
import net.arna.jcraft.common.item.Peacemaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemInHandRenderer.class})
public class ItemInHandRendererMixin {
   @Unique
   private static final float JCRAFT$GUN_RAISE_SPEED = 0.4F;
   @Unique
   private static final float JCRAFT$AIM_RAISE = 0.3F;
   @Shadow
   private float mainHandHeight;
   @Shadow
   private float oMainHandHeight;
   @Shadow
   private ItemStack mainHandItem;

   @Inject(
      method = {"tick"},
      at = {@At("HEAD")}
   )
   private void jcraft$holdGunReference(CallbackInfo ci) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         ItemStack mainHand = player.getMainHandItem();
         if (mainHand.getItem() instanceof Peacemaker) {
            if (!ItemStack.isSameItem(this.mainHandItem, mainHand)) {
               this.oMainHandHeight = 0.0F;
               this.mainHandHeight = 0.0F;
            }

            this.mainHandItem = mainHand;
         }
      }
   }

   @Inject(
      method = {"tick"},
      at = {@At("TAIL")}
   )
   private void jcraft$keepGunAtRest(CallbackInfo ci) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         if (player.getMainHandItem().getItem() instanceof Peacemaker) {
            this.mainHandHeight = this.mainHandHeight + Mth.clamp(1.0F - this.mainHandHeight, -0.4F, 0.4F);
         }
      }
   }

   @Inject(
      method = {"applyItemArmTransform"},
      at = {@At("TAIL")}
   )
   private void jcraft$centerGunOnAim(PoseStack poseStack, HumanoidArm arm, float equippedProgress, CallbackInfo ci) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && arm == minecraft.player.getMainArm()) {
         if (minecraft.player.getMainHandItem().getItem() instanceof Peacemaker) {
            float aim = GunAimHandler.progress(minecraft.getFrameTime());
            if (!(aim <= 0.0F)) {
               int side = arm == HumanoidArm.RIGHT ? 1 : -1;
               ItemDisplayContext displayContext = arm == HumanoidArm.RIGHT
                  ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                  : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
               ItemTransform transform = minecraft.getItemRenderer()
                  .getModel(minecraft.player.getMainHandItem(), minecraft.level, minecraft.player, 0)
                  .getTransforms()
                  .getTransform(displayContext);
               float displayX = (float)side * transform.translation.x();
               poseStack.translate(((float)(-side) * 0.56F - displayX) * aim, 0.3F * aim, 0.0F);
            }
         }
      }
   }
}
