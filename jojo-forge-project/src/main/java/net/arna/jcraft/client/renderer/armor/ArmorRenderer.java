package net.arna.jcraft.client.renderer.armor;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import lombok.NonNull;
import mod.azure.azurelib.animation.AzAnimator;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.impl.AzItemAnimator;
import mod.azure.azurelib.render.AzRendererPipeline;
import mod.azure.azurelib.render.armor.AzArmorRenderer;
import mod.azure.azurelib.render.armor.AzArmorRendererConfig;
import mod.azure.azurelib.render.armor.AzArmorRendererPipelineContext;
import mod.azure.azurelib.render.armor.AzArmorRendererConfig.Builder;
import mod.azure.azurelib.render.armor.bone.AzArmorBoneContext;
import mod.azure.azurelib.render.armor.bone.AzArmorBoneProvider;
import net.arna.jcraft.JCraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

@Deprecated
public class ArmorRenderer extends AzArmorRenderer {
   protected static final String MODEL_STR_TEMPLATE = "geo/%s.geo.json";
   protected static final String TEXTURE_STR_TEMPLATE = "textures/armor/%s.png";
   protected static final String ANIMATION_STR_TEMPLATE = "animations/%s.animation.json";
   private static final AzArmorBoneProvider BONE_PROVIDER = new ArmorBoneProvider();
   @NonNull
   protected final ResourceLocation model;
   @NonNull
   protected final ResourceLocation texture;

   protected ArmorRenderer(@NonNull AzArmorRendererConfig config, @NonNull ResourceLocation model, @NonNull ResourceLocation texture) {
      super(config);
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      } else {
         this.model = model;
         this.texture = texture;
      }
   }

   protected ArmorRenderer(@NonNull Supplier<AzAnimator<UUID, ItemStack>> animatorSupplier, @NonNull ResourceLocation model, @NonNull ResourceLocation texture) {
      this(animatorSupplier, UnaryOperator.identity(), model, texture);
      if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   protected ArmorRenderer(@NonNull Supplier<AzAnimator<UUID, ItemStack>> animatorSupplier, @NonNull String id) {
      this(animatorSupplier, JCraft.id("geo/%s.geo.json".formatted(id)), JCraft.id("textures/armor/%s.png".formatted(id)));
      if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   protected ArmorRenderer(
      @NonNull Supplier<AzAnimator<UUID, ItemStack>> animatorSupplier,
      @NonNull Function<Builder, Builder> additionalConfigs,
      @NonNull ResourceLocation model,
      @NonNull ResourceLocation texture
   ) {
      this(animatorSupplier, new AzArmorBoneContext(), additionalConfigs, model, texture);
      if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   protected ArmorRenderer(
      @NonNull Supplier<AzAnimator<UUID, ItemStack>> animatorSupplier,
      @NonNull AzArmorBoneContext boneContext,
      @NonNull Function<Builder, Builder> additionalConfigs,
      @NonNull ResourceLocation model,
      @NonNull ResourceLocation texture
   ) {
      this(
         additionalConfigs.apply(
               AzArmorRendererConfig.builder(model, texture)
                  .setAnimatorProvider(animatorSupplier)
                  .setBoneProvider(BONE_PROVIDER)
                  .setPipelineContext(pipeline -> new AzArmorRendererPipelineContext(pipeline) {
                        private final AzArmorBoneContext ourContext = boneContext;

                        public AzArmorBoneContext boneContext() {
                           return this.ourContext;
                        }
                     })
            )
            .build(),
         model,
         texture
      );
      if (animatorSupplier == null) {
         throw new NullPointerException("animatorSupplier is marked non-null but is null");
      } else if (boneContext == null) {
         throw new NullPointerException("boneContext is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   public static Supplier<AzArmorRenderer> simple(String id) {
      return () -> new ArmorRenderer(() -> new ArmorRenderer.ArmorAnimator(id), id);
   }

   public static class ArmorAnimator extends AzItemAnimator {
      @NonNull
      protected final ResourceLocation animation;

      public ArmorAnimator(@NonNull ResourceLocation animation) {
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         } else {
            this.animation = animation;
         }
      }

      public ArmorAnimator(@NonNull String id) {
         this(JCraft.id("animations/%s.animation.json".formatted(id)));
         if (id == null) {
            throw new NullPointerException("id is marked non-null but is null");
         }
      }

      public void registerControllers(@NonNull AzAnimationControllerContainer<ItemStack> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(AzAnimationController.builder(this, "base_controller").build(), new AzAnimationController[0]);
         }
      }

      @NotNull
      public ResourceLocation getAnimationLocation(@NonNull ItemStack animatable) {
         if (animatable == null) {
            throw new NullPointerException("animatable is marked non-null but is null");
         } else {
            return this.animation;
         }
      }
   }
}
