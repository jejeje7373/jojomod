package net.arna.jcraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.CarbonDioxideRadarEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class CarbonDioxideRadarRenderer extends AbstractEntityRenderer<CarbonDioxideRadarEntity> {
   private static final ResourceLocation MODEL = JCraft.id("geo/carbon_dioxide_radar.geo.json");
   private static final ResourceLocation ANIM = JCraft.id("animations/carbon_dioxide_radar.animation.json");
   private static final ResourceLocation TEX_DEF = JCraft.id("textures/entity/carbon_dioxide_radar/default.png");
   private static final ResourceLocation TEX_SKIN1 = JCraft.id("textures/entity/carbon_dioxide_radar/skin1.png");
   private static final ResourceLocation TEX_SKIN2 = JCraft.id("textures/entity/carbon_dioxide_radar/skin2.png");
   private static final ResourceLocation TEX_SKIN3 = JCraft.id("textures/entity/carbon_dioxide_radar/skin3.png");
   private static final double HEAD_Y_OFFSET = 0.25;
   private static final double SWIM_HEAD_FWD = 0.7;

   public CarbonDioxideRadarRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.builder(e -> MODEL, CarbonDioxideRadarRenderer::texture)
            .setAnimatorProvider(CarbonDioxideRadarRenderer.RadarAnimator::new)
            .setAlpha(CarbonDioxideRadarRenderer::alpha)
            .setRenderType(e -> RenderType.entityTranslucent(texture(e)))
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   private static ResourceLocation texture(CarbonDioxideRadarEntity entity) {
      return switch (entity.getSkin()) {
         case 1 -> TEX_SKIN1;
         case 2 -> TEX_SKIN2;
         case 3 -> TEX_SKIN3;
         default -> TEX_DEF;
      };
   }

   private static float alpha(CarbonDioxideRadarEntity entity) {
      Minecraft mc = Minecraft.getInstance();
      return mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == entity.getUser() ? 0.1F : 1.0F;
   }

   public void render(
      @NonNull CarbonDioxideRadarEntity entity,
      float entityYaw,
      float partialTick,
      @NonNull PoseStack poseStack,
      @NonNull MultiBufferSource bufferSource,
      int packedLight
   ) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (poseStack == null) {
         throw new NullPointerException("poseStack is marked non-null but is null");
      } else if (bufferSource == null) {
         throw new NullPointerException("bufferSource is marked non-null but is null");
      } else {
         LivingEntity user = entity.getUser();
         if (user != null) {
            updateRotation(entity, partialTick, poseStack, user);
         }

         super.render(entity, entity.getYRot(), partialTick, poseStack, bufferSource, packedLight);
      }
   }

   private static void updateRotation(@NotNull CarbonDioxideRadarEntity entity, float partialTick, @NotNull PoseStack poseStack, LivingEntity user) {
      double userX = Mth.lerp((double)partialTick, user.xo, user.getX());
      double userY = Mth.lerp((double)partialTick, user.yo, user.getY());
      double userZ = Mth.lerp((double)partialTick, user.zo, user.getZ());
      boolean horizontal = user.isVisuallySwimming() || user.isFallFlying();
      double headX;
      double headY;
      double headZ;
      if (horizontal) {
         Vec3 look = user.getViewVector(partialTick);
         double centerY = userY + (double)user.getBbHeight() * 0.5;
         headX = userX + look.x * 0.7;
         headY = centerY + look.y * 0.7;
         headZ = userZ + look.z * 0.7;
      } else {
         headX = userX;
         headY = userY + (double)user.getEyeHeight() - 0.25;
         headZ = userZ;
      }

      double entLerpX = Mth.lerp((double)partialTick, entity.xo, entity.getX());
      double entLerpY = Mth.lerp((double)partialTick, entity.yo, entity.getY());
      double entLerpZ = Mth.lerp((double)partialTick, entity.zo, entity.getZ());
      poseStack.translate(headX - entLerpX, headY - entLerpY, headZ - entLerpZ);
      float headYaw = Mth.lerp(partialTick, user.yHeadRotO, user.yHeadRot);
      entity.setYRot(headYaw);
      entity.yRotO = headYaw;
      float headPitch = Mth.lerp(partialTick, user.xRotO, user.getXRot());
      entity.setXRot(headPitch);
      entity.xRotO = headPitch;
   }

   private static class RadarAnimator extends AbstractEntityRenderer.EntityAnimator<CarbonDioxideRadarEntity> {
      public RadarAnimator() {
         super(CarbonDioxideRadarRenderer.ANIM);
      }

      public void setCustomAnimations(@NonNull CarbonDioxideRadarEntity animatable, float partialTicks) {
         if (animatable == null) {
            throw new NullPointerException("animatable is marked non-null but is null");
         } else {
            AzBakedModel model = this.context().boneCache().getBakedModel();
            AzBone base = model.getBoneOrNull("base");
            if (base != null) {
               base.setRotX(-animatable.getXRot() * 0.017453292F);
            }
         }
      }
   }
}
