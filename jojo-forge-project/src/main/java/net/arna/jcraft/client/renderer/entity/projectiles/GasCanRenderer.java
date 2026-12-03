package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mod.azure.azurelib.render.entity.AzEntityRenderer;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.projectile.GasCanProjectile;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class GasCanRenderer extends AzEntityRenderer<GasCanProjectile> {
   private static final ResourceLocation model = JCraft.id("geo/canister.geo.json");
   private static final ResourceLocation texture = JCraft.id("textures/item/gascan.png");

   public GasCanRenderer(Context context) {
      super(AzEntityRendererConfig.<GasCanProjectile>builder(model, texture).build(), context);
   }

   public void render(
      @NotNull GasCanProjectile entity,
      float entityYaw,
      float partialTick,
      @NotNull PoseStack poseStack,
      @NotNull MultiBufferSource bufferSource,
      int packedLight
   ) {
      poseStack.pushPose();
      Vec3 prevVelocity = entity.getPrevDeltaMovement();
      Vec3 curVelocity = entity.getDeltaMovement();
      Vec3 velocity = new Vec3(
         Mth.lerp((double)partialTick, prevVelocity.x, curVelocity.x),
         Mth.lerp((double)partialTick, prevVelocity.y, curVelocity.y),
         Mth.lerp((double)partialTick, prevVelocity.z, curVelocity.z)
      );
      if (velocity.lengthSqr() > 1.0E-5) {
         double horizontalDist = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
         float pitch = (float)Math.toDegrees(Math.atan2(-velocity.y, horizontalDist)) + 90.0F;
         float yaw = (float)Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
         poseStack.mulPose(Axis.YN.rotationDegrees(yaw));
         poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
         poseStack.mulPose(Axis.YN.rotationDegrees(yaw));
      }

      super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
      poseStack.popPose();
   }
}
