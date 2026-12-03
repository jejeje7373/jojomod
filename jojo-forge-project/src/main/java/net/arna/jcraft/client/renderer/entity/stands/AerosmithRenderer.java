package net.arna.jcraft.client.renderer.entity.stands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererConfig;
import mod.azure.azurelib.render.AzRendererPipeline;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.StandEntityModelRenderer;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class AerosmithRenderer {
   public static StandEntityRenderer<AerosmithEntity> of(@NonNull Context context) {
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         StandType type = (StandType)JStandTypeRegistry.AEROSMITH.get();
         String id = type.getId().getPath();
         ResourceLocation animation = JCraft.id("animations/%s.animation.json".formatted(id));
         ResourceLocation model = type.getId().withPath("geo/%s.geo.json".formatted(id));
         ResourceLocation texture = StandEntityRenderer.getTextureLocation(type);
         return StandEntityRenderer.of(
            AzEntityRendererConfig.<AerosmithEntity>builder(e -> model, StandEntityRenderer::getTextureLocation)
               .setAnimatorProvider(() -> new AerosmithRenderer.AerosmithAnimator(animation))
               .setModelRenderer((ctx, layerRenderer) -> new AerosmithRenderer.AerosmithModelRenderer(ctx, layerRenderer, context.getItemRenderer()))
               .setRenderType(AerosmithRenderer::aerosmithRenderType)
               .setPrerenderEntry(StandEntityRenderer.preRenderEntry())
               .build(),
            context
         );
      }
   }

   private static RenderType aerosmithRenderType(AerosmithEntity stand) {
      ResourceLocation texture = StandEntityRenderer.getTextureLocation(stand);
      Player player = Minecraft.getInstance().player;
      if (StandEntityRenderer.standIsFirstPersonViewers(stand)) {
         return stand.isRemote() && !stand.isInLineOfSight() && stand.getUser() == player ? RenderType.entityTranslucent(texture) : RenderType.entityNoOutline(texture);
      } else {
         return RenderType.entityTranslucent(texture);
      }
   }

   public static class AerosmithAnimator extends StandEntityRenderer.StandAnimator<AerosmithEntity> {
      public AerosmithAnimator(@NonNull ResourceLocation animation) {
         super(animation, false, false, 0.0F, 0.0F, 0.0F);
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         }
      }
   }

   public static class AerosmithModelRenderer extends StandEntityModelRenderer<AerosmithEntity> {
      private final ItemRenderer itemRenderer;

      public AerosmithModelRenderer(
         @NonNull AzRendererPipeline<UUID, AerosmithEntity> entityRendererPipeline,
         @NonNull AzLayerRenderer<UUID, AerosmithEntity> layerRenderer,
         @NonNull ItemRenderer itemRenderer
      ) {
         super(entityRendererPipeline, layerRenderer);
         if (entityRendererPipeline == null) {
            throw new NullPointerException("entityRendererPipeline is marked non-null but is null");
         } else if (layerRenderer == null) {
            throw new NullPointerException("layerRenderer is marked non-null but is null");
         } else if (itemRenderer == null) {
            throw new NullPointerException("itemRenderer is marked non-null but is null");
         } else {
            this.itemRenderer = itemRenderer;
         }
      }

      @Override
      public void render(@NonNull AzRendererPipelineContext<UUID, AerosmithEntity> ctx, boolean isReRender) {
         if (ctx == null) {
            throw new NullPointerException("ctx is marked non-null but is null");
         } else {
            AerosmithEntity animatable = (AerosmithEntity)ctx.animatable();
            float partialTick = ctx.partialTick();
            if (!(StandEntityRenderer.getAlpha(animatable, partialTick) <= 0.0F)) {
               if (!isReRender) {
                  AerosmithEntity entity = (AerosmithEntity)ctx.animatable();
                  if (entity != null) {
                     PoseStack poseStack = ctx.poseStack();
                     ItemStack item = entity.getHeldItem();
                     if (!item.isEmpty()) {
                        poseStack.pushPose();
                        poseStack.translate(0.0F, -1.0F, 0.0F);
                        this.itemRenderer
                           .renderStatic(
                              item,
                              ItemDisplayContext.GROUND,
                              ctx.packedLight(),
                              OverlayTexture.NO_OVERLAY,
                              poseStack,
                              ctx.multiBufferSource(),
                              entity.level(),
                              entity.getId()
                           );
                        poseStack.popPose();
                        ctx.setVertexConsumer(ctx.multiBufferSource().getBuffer(ctx.renderType()));
                     }
                  }
               }

               PoseStack poseStack = ctx.poseStack();
               poseStack.pushPose();
               float lerpBodyRot = getStandLerpRot(animatable, partialTick);
               float nativeScale = animatable.getScale();
               float ageInTicks = (float)animatable.tickCount + partialTick;
               poseStack.scale(nativeScale, nativeScale, nativeScale);
               if (animatable.isRemote()) {
                  Vec3 vel = animatable.getDeltaMovement();
                  double horizontalDistance = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
                  float targetYaw = (float)(Math.atan2(-vel.x, vel.z) * 57.29577951308232) + 180.0F;
                  float targetPitch = (float)(Math.atan2(-vel.y, horizontalDistance) * 57.29577951308232);
                  float lerpSpeed = 0.15F;
                  animatable.yaw = Mth.rotLerp(0.15F, animatable.yaw, targetYaw);
                  animatable.pitch = Mth.rotLerp(0.15F, animatable.pitch, targetPitch);
                  poseStack.mulPose(Axis.YN.rotationDegrees(Mth.rotLerp(partialTick, animatable.oldYaw, animatable.yaw)));
                  poseStack.mulPose(Axis.XN.rotationDegrees(Mth.rotLerp(partialTick, animatable.oldPitch, animatable.pitch)));
                  poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.rotLerp(partialTick, animatable.oldRoll, animatable.roll)));
                  animatable.oldPitch = animatable.pitch;
                  animatable.oldYaw = animatable.yaw;
                  animatable.oldRoll = animatable.roll;
               } else {
                  this.applyRotations(animatable, poseStack, ageInTicks, lerpBodyRot, partialTick, nativeScale);
               }

               if (!isReRender) {
                  AzEntityAnimator<AerosmithEntity> animator = this.entityRendererPipeline.getRenderer().getAnimator();
                  if (animator != null) {
                     this.handleAnimation(animator, animatable, ctx.partialTick());
                  }
               }

               this.entityRendererPipeline.modelRenderTranslations.set(poseStack.last().pose());
               if (ctx.vertexConsumer() != null) {
                  ctx.rendererPipeline().updateAnimatedTextureFrame(animatable);

                  for (AzBone bone : ctx.bakedModel().getTopLevelBones()) {
                     this.renderRecursively(ctx, bone, isReRender);
                  }

                  AzRendererConfig<UUID, AerosmithEntity> config = ctx.rendererPipeline().config();
                  config.renderEntry(ctx);
               }

               poseStack.popPose();
            }
         }
      }
   }
}
