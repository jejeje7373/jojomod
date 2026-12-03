package net.arna.jcraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.AzAnimator;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityRenderer;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig.Builder;
import mod.azure.azurelib.render.layer.AzBlockAndItemLayer;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.util.AlphaMultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@OnlyIn(Dist.CLIENT)
public abstract class AbstractEntityRenderer<T extends Entity> extends AzEntityRenderer<T> {
   public static final String MODEL_STR_TEMPLATE = "geo/%s.geo.json";
   public static final String TEXTURE_STR_TEMPLATE = "textures/entity/%s.png";
   public static final String ANIMATION_STR_TEMPLATE = "animations/%s.animation.json";
   protected static final String LEFT_HAND = "bipedHandLeft";
   protected static final String RIGHT_HAND = "bipedHandRight";

   protected AbstractEntityRenderer(@NonNull AzEntityRendererConfig<T> config, @NonNull Context context) {
      super(config, context);
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected AbstractEntityRenderer(
      @NonNull Context context, @NonNull Supplier<AzAnimator<UUID, T>> animatorSupplier, @NonNull ResourceLocation model, @NonNull ResourceLocation texture
   ) {
      this(AzEntityRendererConfig.<T>builder(model, texture).setAnimatorProvider(animatorSupplier).build(), context);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   protected AbstractEntityRenderer(@NonNull Context context, @NonNull Supplier<AzAnimator<UUID, T>> animatorSupplier, @NonNull String id) {
      this(context, animatorSupplier, JCraft.id("geo/%s.geo.json".formatted(id)), JCraft.id("textures/entity/%s.png".formatted(id)));
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   protected AbstractEntityRenderer(
      @NonNull Context context,
      @NonNull Supplier<AzAnimator<UUID, T>> animatorSupplier,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull ResourceLocation model,
      @NonNull ResourceLocation texture
   ) {
      this(additionalConfigs.apply(AzEntityRendererConfig.<T>builder(model, texture).setAnimatorProvider(animatorSupplier)).build(), context);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   protected AbstractEntityRenderer(
      @NonNull Context context,
      @NonNull Supplier<AzAnimator<UUID, T>> animatorSupplier,
      @NonNull Function<Builder<T>, Builder<T>> additionalConfigs,
      @NonNull String id
   ) {
      this(
         additionalConfigs.apply(
               AzEntityRendererConfig.<T>builder(JCraft.id("geo/%s.geo.json".formatted(id)), JCraft.id("textures/entity/%s.png".formatted(id)))
                  .setAnimatorProvider(animatorSupplier)
            )
            .build(),
         context
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   public static class EntityAnimator<T extends Entity> extends AzEntityAnimator<T> {
      @NonNull
      protected final ResourceLocation animation;

      public EntityAnimator(@NonNull ResourceLocation animation) {
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         } else {
            this.animation = animation;
         }
      }

      public EntityAnimator(@NonNull String id) {
         this(JCraft.id("animations/%s.animation.json".formatted(id)));
         if (id == null) {
            throw new NullPointerException("id is marked non-null but is null");
         }
      }

      public void registerControllers(@NonNull AzAnimationControllerContainer<T> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(
               AzAnimationController.builder(this, "base_controller").setTransitionLength(0).build(), new AzAnimationController[0]
            );
         }
      }

      @NotNull
      public ResourceLocation getAnimationLocation(@Nullable T animatable) {
         return this.animation;
      }
   }

   public static class HandItemsRenderLayer<T extends Mob> extends AzBlockAndItemLayer<UUID, T> {
      protected ItemStack mainHandItem;
      protected ItemStack offHandItem;

      public void preRender(AzRendererPipelineContext<UUID, T> context) {
         this.mainHandItem = ((Mob)context.animatable()).getMainHandItem();
         this.offHandItem = ((Mob)context.animatable()).getOffhandItem();
      }

      public ItemStack itemStackForBone(AzBone bone, T animatable) {
         String var3 = bone.getName();

         return switch (var3) {
            case "bipedHandLeft" -> animatable.isLeftHanded() ? this.mainHandItem : this.offHandItem;
            case "bipedHandRight" -> animatable.isLeftHanded() ? this.offHandItem : this.mainHandItem;
            default -> null;
         };
      }

      protected ItemDisplayContext getTransformTypeForStack(AzBone bone, ItemStack stack, T animatable) {
         String var4 = bone.getName();

         return switch (var4) {
            case "bipedHandLeft" -> ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            case "bipedHandRight" -> ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            default -> ItemDisplayContext.NONE;
         };
      }

      protected void renderItemForBone(AzRendererPipelineContext<UUID, T> context, AzBone bone, ItemStack itemStack, T animatable) {
         PoseStack poseStack = context.poseStack();
         if (itemStack == this.mainHandItem) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, -0.25);
            }
         } else if (itemStack == this.offHandItem) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, 0.25);
               poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
         }

         this.renderItemStack(context, bone, itemStack, animatable);
      }

      protected void superRenderItemForBone(AzRendererPipelineContext<UUID, T> context, AzBone bone, ItemStack itemStack, T animatable) {
         this.renderItemStack(context, bone, itemStack, animatable);
      }

      private void renderItemStack(AzRendererPipelineContext<UUID, T> context, AzBone bone, ItemStack itemStack, T animatable) {
         float alpha = this.getItemAlpha(context, animatable);
         MultiBufferSource bufferSource = context.multiBufferSource();
         if (alpha < 1.0F) {
            bufferSource = new AlphaMultiBufferSource(bufferSource, alpha);
         }

         Minecraft.getInstance()
            .getItemRenderer()
            .renderStatic(
               animatable,
               itemStack,
               this.getTransformTypeForStack(bone, itemStack, animatable),
               false,
               context.poseStack(),
               bufferSource,
               animatable.level(),
               context.packedLight(),
               context.packedOverlay(),
               animatable.getId()
            );
      }

      protected float getItemAlpha(AzRendererPipelineContext<UUID, T> context, T animatable) {
         return 1.0F;
      }
   }
}
