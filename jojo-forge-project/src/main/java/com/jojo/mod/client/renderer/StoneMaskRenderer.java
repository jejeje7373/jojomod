package com.jojo.mod.client.renderer;

import com.jojo.mod.client.model.StoneMaskModel;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.item.StoneMaskItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class StoneMaskRenderer extends GeoItemRenderer<StoneMaskItem> {
   private static final ResourceLocation GUI_ICON_TEXTURE = new ResourceLocation("jojo", "textures/item/stone_mask_icon.png");
   private static final int MIN_IDLE_TICKS = 55;
   private static final int MAX_IDLE_TICKS = 160;
   private static final int BURST_DURATION_TICKS = 12;
   private final RandomSource random = RandomSource.create();
   private long lastUpdateTick = -1L;
   private long nextBurstTick = -1L;
   private boolean burstActive = false;
   private int burstTick = 0;

   public StoneMaskRenderer() {
      super(new StoneMaskModel());
   }

   public void renderByItem(
      ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay
   ) {
      poseStack.pushPose();
      if (this.shouldHideHeldMask(displayContext)) {
         poseStack.popPose();
      } else if (displayContext == ItemDisplayContext.GUI) {
         this.renderGuiIcon(poseStack, bufferSource);
         poseStack.popPose();
      } else {
         boolean firstPerson = displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
         if (firstPerson && !StoneMaskUseSequence.isActive()) {
            this.updateIdleBurstState();
            this.applyIdleBurstWobble(displayContext, poseStack);
         }

         super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
         poseStack.popPose();
      }
   }

   private boolean shouldHideHeldMask(ItemDisplayContext displayContext) {
      boolean handContext = displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
         || displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
         || displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
         || displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
      return !handContext ? false : StoneMaskUseSequence.isActive() && !StoneMaskHandMaskRenderState.isRenderingTrackedHandMask();
   }

   private void renderGuiIcon(PoseStack poseStack, MultiBufferSource bufferSource) {
      VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(GUI_ICON_TEXTURE));
      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();
      float z = 0.5F;
      this.vertex(consumer, pose, normal, 0.0F, 1.0F, z, 0.0F, 0.0F);
      this.vertex(consumer, pose, normal, 1.0F, 1.0F, z, 1.0F, 0.0F);
      this.vertex(consumer, pose, normal, 1.0F, 0.0F, z, 1.0F, 1.0F);
      this.vertex(consumer, pose, normal, 0.0F, 0.0F, z, 0.0F, 1.0F);
   }

   private void vertex(VertexConsumer consumer, Matrix4f pose, Matrix3f normal, float x, float y, float z, float u, float v) {
      consumer.vertex(pose, x, y, z)
         .color(255, 255, 255, 255)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
   }

   private void updateIdleBurstState() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         long gameTime = minecraft.level.getGameTime();
         if (gameTime != this.lastUpdateTick) {
            this.lastUpdateTick = gameTime;
            if (this.nextBurstTick < 0L) {
               this.nextBurstTick = gameTime + (long)this.randomIdleDelay();
            } else if (!this.burstActive && gameTime >= this.nextBurstTick) {
               this.burstActive = true;
               this.burstTick = 0;
            } else {
               if (this.burstActive) {
                  this.burstTick++;
                  if (this.burstTick >= 12) {
                     this.burstActive = false;
                     this.burstTick = 0;
                     this.nextBurstTick = gameTime + (long)this.randomIdleDelay();
                  }
               }
            }
         }
      }
   }

   private int randomIdleDelay() {
      return 55 + this.random.nextInt(106);
   }

   private void applyIdleBurstWobble(ItemDisplayContext displayContext, PoseStack poseStack) {
      if (this.burstActive) {
         Minecraft minecraft = Minecraft.getInstance();
         float partialTick = minecraft.getFrameTime();
         boolean leftHand = displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
         float side = leftHand ? -1.0F : 1.0F;
         float t = ((float)this.burstTick + partialTick) / 12.0F;
         t = Mth.clamp(t, 0.0F, 1.0F);
         float envelope = Mth.sin(t * 3.1415927F);
         float wave = Mth.sin(t * 3.1415927F * 2.0F * 4.0F);
         float sideMove = wave * 0.035F * envelope;
         float roll = wave * 5.5F * envelope;
         float yaw = wave * 2.0F * envelope;
         float bounce = Math.abs(wave) * 0.006F * envelope;
         poseStack.translate(side * sideMove, bounce, 0.0F);
         poseStack.mulPose(Axis.ZP.rotationDegrees(side * roll));
         poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
      }
   }
}
