package net.arna.jcraft.client.renderer.block;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import mod.azure.azurelib.animation.AzAnimatorConfig;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.impl.AzBlockAnimator;
import mod.azure.azurelib.render.block.AzBlockEntityRenderer;
import mod.azure.azurelib.render.block.AzBlockEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.block.tile.CoffinTileEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class CoffinTileRenderer extends AzBlockEntityRenderer<CoffinTileEntity> {
   public static final ResourceLocation GEO = JCraft.id("geo/coffin.geo.json");
   public static final ResourceLocation TEXTURE = JCraft.id("textures/block/coffin.png");
   public static final ResourceLocation ANIMATION = JCraft.id("animations/coffin.animation.json");

   public CoffinTileRenderer() {
      super(AzBlockEntityRendererConfig.<CoffinTileEntity>builder(GEO, TEXTURE).setAnimatorProvider(CoffinTileRenderer.CoffinAnimator::new).build());
   }

   public void render(
      @NonNull CoffinTileEntity animatable,
      float partialTick,
      @NonNull PoseStack poseStack,
      @NonNull MultiBufferSource bufferSource,
      int packedLight,
      int packedOverlay
   ) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else if (poseStack == null) {
         throw new NullPointerException("poseStack is marked non-null but is null");
      } else if (bufferSource == null) {
         throw new NullPointerException("bufferSource is marked non-null but is null");
      } else if (BedPart.HEAD != animatable.getBlockState().getValue(BedBlock.PART)) {
         super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
      }
   }

   public static class CoffinAnimator extends AzBlockAnimator<CoffinTileEntity> {
      public CoffinAnimator() {
         super(AzAnimatorConfig.defaultConfig());
      }

      public void registerControllers(AzAnimationControllerContainer<CoffinTileEntity> animationControllerContainer) {
         animationControllerContainer.add(AzAnimationController.builder(this, "base_controller").setTransitionLength(30).build(), new AzAnimationController[0]);
      }

      @NotNull
      public ResourceLocation getAnimationLocation(CoffinTileEntity animatable) {
         return CoffinTileRenderer.ANIMATION;
      }
   }
}
