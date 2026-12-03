package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.camera.StoneMaskHandMaskAnchor;
import com.jojo.mod.client.renderer.StoneMaskHandMaskRenderState;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.item.StoneMaskItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class StoneMaskTrackedHandMaskLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   public StoneMaskTrackedHandMaskLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
      super(parent);
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      AbstractClientPlayer player,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (StoneMaskUseSequence.isActiveFor(player)) {
         StoneMaskHandMaskAnchor.updateFromRightArmModel((PlayerModel<AbstractClientPlayer>)this.getParentModel(), player);
         if (StoneMaskUseSequence.getPhase() == StoneMaskUseSequence.Phase.RIGHT_HAND_TRACK_CAMERA) {
            ItemStack stack = player.getMainHandItem();
            if (stack.getItem() instanceof StoneMaskItem) {
               poseStack.pushPose();
               ((PlayerModel)this.getParentModel()).translateToHand(HumanoidArm.RIGHT, poseStack);
               poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
               poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
               poseStack.translate(0.0625, 0.125, -0.625);
               StoneMaskHandMaskRenderState.beginTrackedHandMaskRender();

               try {
                  Minecraft.getInstance()
                     .getItemRenderer()
                     .renderStatic(
                        stack,
                        ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                        packedLight,
                        OverlayTexture.NO_OVERLAY,
                        poseStack,
                        bufferSource,
                        player.level(),
                        player.getId()
                     );
               } finally {
                  StoneMaskHandMaskRenderState.endTrackedHandMaskRender();
               }

               poseStack.popPose();
            }
         }
      }
   }
}
