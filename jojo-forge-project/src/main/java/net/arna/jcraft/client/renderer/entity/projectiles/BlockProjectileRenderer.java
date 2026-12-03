package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class BlockProjectileRenderer extends AbstractEntityRenderer<BlockProjectile> {
   private final ItemRenderer itemRenderer;
   public static final String ID = "block";
   private static final RenderType RENDER_TYPE = RenderType.eyes(JCraft.id("textures/entity/%s.png".formatted("block")));

   public BlockProjectileRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("block"), b -> b.setRenderType(RENDER_TYPE), "block");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         this.itemRenderer = context.getItemRenderer();
      }
   }

   public boolean shouldShowName(@NotNull BlockProjectile entity) {
      return false;
   }

   public void render(BlockProjectile animatable, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
      poseStack.pushPose();
      this.itemRenderer
         .renderStatic(
            animatable,
            animatable.getMainHandItem(),
            ItemDisplayContext.HEAD,
            false,
            poseStack,
            bufferSource,
            null,
            packedLight,
            LivingEntityRenderer.getOverlayCoords(animatable, 0.0F),
            animatable.getId()
         );
      super.render(animatable, yaw, partialTick, poseStack, bufferSource, packedLight);
      poseStack.popPose();
   }
}
