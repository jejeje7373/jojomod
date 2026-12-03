package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.common.entity.projectile.BulletProjectile;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class BulletRenderer extends ProjectileRenderer<BulletProjectile> {
   public BulletRenderer(@NonNull Context context) {
      super(context, "bullet");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public void render(BulletProjectile animatable, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
      poseStack.pushPose();
      float scale = animatable.getCaliber() * 0.016F;
      poseStack.scale(scale, scale, scale);
      super.render(animatable, yaw, partialTick, poseStack, bufferSource, packedLight);
      poseStack.popPose();
   }
}
