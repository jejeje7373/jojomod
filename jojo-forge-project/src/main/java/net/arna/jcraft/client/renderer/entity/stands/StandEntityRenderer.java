package net.arna.jcraft.client.renderer.entity.stands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import lombok.NonNull;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig.Builder;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.client.renderer.entity.StandEntityModelRenderer;
import net.arna.jcraft.client.util.JClientUtils;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class StandEntityRenderer<T extends StandEntity<?, ?>> extends AbstractEntityRenderer<T> {
   protected static final String TEXTURE_STR_TEMPLATE = "textures/entity/stands/%s/%s.png";
   protected static final Map<StandEntityRenderer.TypeSkin, ResourceLocation> TEXTURE_MAP = new HashMap<>();

   protected static <T extends StandEntity<?, ?>> StandEntityRenderer<T> of(@NonNull AzEntityRendererConfig<T> config, @NonNull Context context) {
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         return new StandEntityRenderer<>(config, context);
      }
   }

   protected StandEntityRenderer(@NonNull AzEntityRendererConfig<T> config, @NonNull Context context) {
      super(config, context);
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected StandEntityRenderer(
      @NonNull Context context,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull Function<T, ResourceLocation> model,
      @NonNull Function<T, ResourceLocation> texture,
      @NonNull StandType type,
      boolean flipBody,
      boolean flipHead,
      float torsoPitchOffset,
      float headPitchOffset,
      float velInfluence
   ) {
      super(
         additionalConfigs.apply(
               AzEntityRendererConfig.<T>builder(model, texture)
                  .setAnimatorProvider(
                     () -> new StandEntityRenderer.StandAnimator(
                           type.getId().withPath(xva$0 -> "animations/%s.animation.json".formatted(xva$0)),
                           flipBody,
                           flipHead,
                           torsoPitchOffset,
                           headPitchOffset,
                           velInfluence
                        )
                  )
                  .setModelRenderer((pc, layer) -> new StandEntityModelRenderer<T>((mod.azure.azurelib.render.AzRendererPipeline<UUID, T>)pc, (mod.azure.azurelib.render.AzLayerRenderer<UUID, T>)layer))
                  .setRenderType(renderType())
                  .setPrerenderEntry(preRenderEntry())
            )
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   protected StandEntityRenderer(
      @NonNull Context context,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull StandType type,
      boolean flipBody,
      boolean flipHead,
      float torsoPitchOffset,
      float headPitchOffset,
      float velInfluence
   ) {
      this(
         context,
         additionalConfigs,
         entity -> type.getId().withPath(xva$0 -> "geo/%s.geo.json".formatted(xva$0)),
         StandEntityRenderer::getTextureLocation,
         type,
         flipBody,
         flipHead,
         torsoPitchOffset,
         headPitchOffset,
         velInfluence
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   protected StandEntityRenderer(
      @NonNull Context context,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull StandType type,
      float torsoPitchOffset,
      float headPitchOffset,
      float velInfluence
   ) {
      this(context, additionalConfigs, type, false, false, torsoPitchOffset, headPitchOffset, velInfluence);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public StandEntityRenderer(
      @NonNull Context context,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull StandType type,
      float torsoPitchOffset,
      float headPitchOffset
   ) {
      this(context, additionalConfigs, type, false, false, torsoPitchOffset, headPitchOffset, 90.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public StandEntityRenderer(@NonNull Context context, @NonNull StandType type, float torsoPitchOffset, float headPitchOffset, float velInfluence) {
      this(context, UnaryOperator.identity(), type, false, false, torsoPitchOffset, headPitchOffset, velInfluence);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public StandEntityRenderer(@NonNull Context context, @NonNull StandType type, float torsoPitchOffset, float headPitchOffset) {
      this(context, UnaryOperator.identity(), type, false, false, torsoPitchOffset, headPitchOffset, 90.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public StandEntityRenderer(@NonNull Context context, @NonNull StandType type) {
      this(context, UnaryOperator.identity(), type, 0.0F, 0.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public boolean shouldRender(@NotNull T livingEntity, @NotNull Frustum camera, double camX, double camY, double camZ) {
      return JClientUtils.shouldRenderStands() && super.shouldRender(livingEntity, camera, camX, camY, camZ);
   }

   @NonNull
   protected static <T extends StandEntity<?, ?>> Function<T, RenderType> renderType() {
      return stand -> renderTypeOf(stand, getTextureLocation(stand));
   }

   @NonNull
   protected static <T extends StandEntity<?, ?>> Function<T, RenderType> renderType(@NonNull Function<ResourceLocation, RenderType> renderTypeSelector) {
      if (renderTypeSelector == null) {
         throw new NullPointerException("renderTypeSelector is marked non-null but is null");
      } else {
         return stand -> renderTypeSelector.apply(getTextureLocation(stand));
      }
   }

   protected static ResourceLocation typeSkinToTexture(@NonNull StandEntityRenderer.TypeSkin ts) {
      if (ts == null) {
         throw new NullPointerException("ts is marked non-null but is null");
      } else {
         return ts.type().getId().withPath(p -> "textures/entity/stands/%s/%s.png".formatted(p, ts.skin() == 0 ? "default" : "skin" + ts.skin()));
      }
   }

   @NonNull
   protected static ResourceLocation getTextureLocation(@NonNull StandEntity<?, ?> stand) {
      if (stand == null) {
         throw new NullPointerException("stand is marked non-null but is null");
      } else {
         return TEXTURE_MAP.computeIfAbsent(new StandEntityRenderer.TypeSkin(stand.getStandType(), stand.getSkin()), StandEntityRenderer::typeSkinToTexture);
      }
   }

   @NonNull
   protected static ResourceLocation getTextureLocation(@NonNull StandType type) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else {
         return TEXTURE_MAP.computeIfAbsent(new StandEntityRenderer.TypeSkin(type, 0), StandEntityRenderer::typeSkinToTexture);
      }
   }

   @NonNull
   protected static <T extends StandEntity<?, ?>> Function<AzRendererPipelineContext<UUID, T>, AzRendererPipelineContext<UUID, T>> preRenderEntry() {
      return pc -> {
         T animatable = (T)pc.animatable();
         float partialTick = pc.partialTick();
         if (animatable.tickCount == 0) {
            pc.setAlpha(0.2F * partialTick);
            pc.poseStack().scale(partialTick, 1.0F, partialTick);
            return pc;
         } else {
            if (animatable.tickCount == 1) {
               if (animatable.getMoveStun() <= 0 && animatable.isPlaySummonAnim()) {
                  animatable.playSummonAnimation();
               } else {
                  animatable.playStateAnimation();
               }
            } else if (animatable.tickCount > animatable.getStandData().getSummonData().getAnimDuration() && animatable.isIdle()) {
               animatable.playStateAnimation();
            }

            float a = getAlpha(animatable, partialTick);
            a *= pc.alpha();
            if (a > 0.01F) {
               pc.setAlpha(a);
            }

            return pc;
         }
      };
   }

   public static boolean standIsFirstPersonViewers(StandEntity<?, ?> stand) {
      Minecraft mcClient = Minecraft.getInstance();
      return mcClient.options.getCameraType().isFirstPerson() && mcClient.player != null && JUtils.getStand(mcClient.player) == stand;
   }

   public static RenderType renderTypeOf(StandEntity<?, ?> stand, ResourceLocation textureLocation) {
      return standIsFirstPersonViewers(stand) ? RenderType.entityNoOutline(textureLocation) : RenderType.entityTranslucent(textureLocation);
   }

   public static boolean shouldApplyAlpha(StandEntity<?, ?> stand) {
      Minecraft mcClient = Minecraft.getInstance();
      return mcClient.player != null && mcClient.options.getCameraType().isFirstPerson() && JUtils.getStand(mcClient.player) == stand;
   }

   public static float getAlpha(StandEntity<?, ?> stand, float tickDelta) {
      if (!shouldApplyAlpha(stand)) {
         return 1.0F;
      } else if (stand.hasAlphaOverride() && stand.getPrevAlpha() >= 0.0F) {
         return stand.getAlphaOverride();
      } else {
         JClientConfig config = JClientConfig.getInstance();
         float alphaMult = config.getFirstPersonStandOpacityMult();
         float a = config.isDynamicFirstPersonStandOpacity()
            ? alphaMult * Mth.clamp((float)stand.distanceToSqr(Minecraft.getInstance().player) / 2.0F, 0.0F, 1.0F)
            : alphaMult;
         return !stand.hasAlphaOverride() ? a : Mth.lerp(tickDelta, a, stand.getAlphaOverride());
      }
   }

   protected float getRed(T stand, float red, float alpha) {
      return red;
   }

   protected float getGreen(T stand, float green, float alpha) {
      return green;
   }

   protected float getBlue(T stand, float blue, float alpha) {
      return blue;
   }

   public static float getItemRenderAlpha(StandEntity<?, ?> stand, float partialTick) {
      return shouldApplyAlpha(stand) ? getAlpha(stand, partialTick) : 1.0F;
   }

   public static class StandAnimator<T extends StandEntity<?, ?>> extends AbstractEntityRenderer.EntityAnimator<T> {
      protected boolean flipBody;
      protected boolean flipHead;
      protected float torsoPitchOffset;
      protected float headPitchOffset;
      protected float velInfluence;

      public StandAnimator(
         @NonNull ResourceLocation animation, boolean flipBody, boolean flipHead, float torsoPitchOffset, float headPitchOffset, float velInfluence
      ) {
         super(animation);
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         } else {
            this.flipBody = flipBody;
            this.flipHead = flipHead;
            this.torsoPitchOffset = torsoPitchOffset;
            this.headPitchOffset = headPitchOffset;
            this.velInfluence = velInfluence;
         }
      }

      public StandAnimator(@NonNull String id, boolean flipBody, boolean flipHead, float torsoPitchOffset, float headPitchOffset, float velInfluence) {
         this(JCraft.id("animations/%s.animation.json".formatted(id)), flipBody, flipHead, torsoPitchOffset, headPitchOffset, velInfluence);
         if (id == null) {
            throw new NullPointerException("id is marked non-null but is null");
         }
      }

      public void setCustomAnimations(@NonNull T animatable, float partialTicks) {
         if (animatable == null) {
            throw new NullPointerException("animatable is marked non-null but is null");
         } else {
            JClientUtils.animateGenericHumanoid(
               this.context(), animatable, this.flipBody, this.flipHead, this.torsoPitchOffset, this.headPitchOffset, this.velInfluence
            );
         }
      }
   }

   public static class StandHandItemsRenderLayer<T extends StandEntity<?, ?>> extends AbstractEntityRenderer.HandItemsRenderLayer<T> {
      protected void renderItemForBone(AzRendererPipelineContext<UUID, T> context, AzBone bone, ItemStack stack, T animatable) {
         PoseStack poseStack = context.poseStack();
         poseStack.mulPose(Axis.XP.rotationDegrees(bone.getRotX() * 57.29578F));
         poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
         super.renderItemForBone(context, bone, stack, animatable);
      }

      protected float getItemAlpha(AzRendererPipelineContext<UUID, T> context, T animatable) {
         return StandEntityRenderer.getItemRenderAlpha(animatable, context.partialTick());
      }
   }

   public static record TypeSkin(StandType type, Integer skin) {
   }
}
