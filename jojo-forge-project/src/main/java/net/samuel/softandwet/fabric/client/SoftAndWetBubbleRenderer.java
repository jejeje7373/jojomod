package net.samuel.softandwet.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.common.entity.BubbleTrapEntity;
import net.samuel.softandwet.common.entity.HeldCollectBubbleEntity;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class SoftAndWetBubbleRenderer extends AbstractEntityRenderer<SoftAndWetBubbleEntity> {
   private static final ResourceLocation MODEL = SoftAndWetAddon.jcraftId("geo/saw_bubble.geo.json");
   private static final ResourceLocation BARRICADE_MODEL = SoftAndWetAddon.jcraftId("geo/saw_bubble_trap.geo.json");
   private static final ResourceLocation TRAP_MODEL = SoftAndWetAddon.jcraftId("geo/bubble_trap.geo.json");
   private static final ResourceLocation HELD_MODEL = SoftAndWetAddon.jcraftId("geo/bubble_collect_held.geo.json");
   private static final ResourceLocation TRAP_ANIMATION = SoftAndWetAddon.jcraftId("animations/bubble_trap.animation.json");
   private static final ResourceLocation HELD_ANIMATION = SoftAndWetAddon.jcraftId("animations/bubble_collect_held.animation.json");
   private static final ResourceLocation TRAP_TEXTURE = SoftAndWetAddon.jcraftId("textures/projectile/bubble_trap.png");
   private static final ResourceLocation ANIMATION = SoftAndWetAddon.jcraftId("animations/saw_bubble.animation.json");
   private static final ResourceLocation REGULAR_TEXTURE = SoftAndWetAddon.jcraftId("textures/projectile/saw_bubble_regular.png");

   public SoftAndWetBubbleRenderer(Context context) {
      super(createConfig(), context);
   }

   public void render(SoftAndWetBubbleEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
      if (entity.getMode() != SoftAndWetBubbleEntity.Mode.BLOCK_TRAP) {
         pose.pushPose();
         if (entity.isSideHeld()) {
            Vec3 offset = entity.getSideHoldPosition(partialTick).subtract(entity.getPosition(partialTick));
            pose.translate(offset.x, offset.y, offset.z);
         }

         super.render(entity, yaw, partialTick, pose, buffers, light);
         if (entity.getCapturedEntity() instanceof PrimedTnt) {
            pose.pushPose();
            pose.scale(0.8F, 0.8F, 0.8F);
            pose.translate(-0.5, -0.5, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.TNT.defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
         }

         if (entity.getStoredFluid() != Fluids.EMPTY) {
            HeldFluidRenderer.render(entity, pose, buffers, light);
         }

         if (entity.isItemBubble() && !entity.getStoredItem().isEmpty()) {
            pose.pushPose();
            pose.scale(0.5F, 0.5F, 0.5F);
            Minecraft.getInstance()
               .getItemRenderer()
               .renderStatic(
                  entity.getStoredItem(), ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId()
               );
            pose.popPose();
         }

         pose.popPose();
      }
   }

   private static AzEntityRendererConfig<SoftAndWetBubbleEntity> createConfig() {
      return AzEntityRendererConfig.builder(SoftAndWetBubbleRenderer::getModel, SoftAndWetBubbleRenderer::getTexture)
         .setAnimatorProvider(
            () -> new AbstractEntityRenderer.EntityAnimator<SoftAndWetBubbleEntity>(ANIMATION) {
                  public ResourceLocation getAnimationLocation(SoftAndWetBubbleEntity entity) {
                     if (entity == null) {
                        return SoftAndWetBubbleRenderer.ANIMATION;
                     } else if (!(entity instanceof BubbleTrapEntity) && entity.getMode() != SoftAndWetBubbleEntity.Mode.CAPTURED) {
                        return !(entity instanceof HeldCollectBubbleEntity) && !entity.isCaptureBubble() && !entity.isItemBubble()
                           ? SoftAndWetBubbleRenderer.ANIMATION
                           : SoftAndWetBubbleRenderer.HELD_ANIMATION;
                     } else {
                        return SoftAndWetBubbleRenderer.TRAP_ANIMATION;
                     }
                  }
               }
         )
         .setModelRenderer((pipeline, layer) -> new SoftAndWetBubbleModelRenderer((AzEntityRendererPipeline<SoftAndWetBubbleEntity>)pipeline, layer))
         .setRenderType(
            entity -> !entity.isCaptureBubble() && !entity.isItemBubble() ? RenderType.entityCutout(getTexture(entity)) : RenderType.entityTranslucent(getTexture(entity))
         )
         .build();
   }

   private static ResourceLocation getModel(SoftAndWetBubbleEntity entity) {
      if (entity instanceof BubbleTrapEntity || entity.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED) {
         return TRAP_MODEL;
      } else if (!(entity instanceof HeldCollectBubbleEntity) && !entity.isCaptureBubble() && !entity.isItemBubble()) {
         return entity.getMode() == SoftAndWetBubbleEntity.Mode.TRAP ? BARRICADE_MODEL : MODEL;
      } else {
         return HELD_MODEL;
      }
   }

   private static ResourceLocation getTexture(SoftAndWetBubbleEntity entity) {
      if (entity instanceof BubbleTrapEntity || entity.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED) {
         return TRAP_TEXTURE;
      } else if (entity instanceof HeldCollectBubbleEntity || entity.isCaptureBubble() || entity.isItemBubble()) {
         return SoftAndWetAddon.jcraftId(BubbleTexturePaths.heldCollect(SoftAndWetClientConfig.get().allBubblesAreBlue));
      } else {
         return entity.getMode() == SoftAndWetBubbleEntity.Mode.TRAP
            ? REGULAR_TEXTURE
            : SoftAndWetAddon.jcraftId(BubbleTexturePaths.plunder(entity.getKind(), SoftAndWetClientConfig.get().allBubblesAreBlue));
      }
   }
}
