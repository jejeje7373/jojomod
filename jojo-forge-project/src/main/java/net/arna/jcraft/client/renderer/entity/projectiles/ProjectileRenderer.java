package net.arna.jcraft.client.renderer.entity.projectiles;

import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import lombok.NonNull;
import mod.azure.azurelib.animation.AzAnimator;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig.Builder;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class ProjectileRenderer<T extends AbstractArrow> extends AbstractEntityRenderer<T> {
   protected static final String TEXTURE_STR_TEMPLATE = "textures/entity/projectiles/%s.png";

   public ProjectileRenderer(
      @NonNull Context context,
      @NonNull Supplier<AzAnimator<UUID, T>> azAnimatorSupplier,
      @NonNull UnaryOperator<Builder<T>> additionalConfigs,
      ResourceLocation model,
      ResourceLocation texture
   ) {
      super(
         context,
         azAnimatorSupplier,
         additionalConfigs.compose(b -> b.setModelRenderer((pipeline, layer) -> new ProjectileModelRenderer((AzEntityRendererPipeline<T>)pipeline, layer))),
         model,
         texture
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (azAnimatorSupplier == null) {
         throw new NullPointerException("azAnimatorSupplier is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      }
   }

   public ProjectileRenderer(
      @NonNull Context context,
      @NonNull Supplier<AzAnimator<UUID, T>> azAnimatorSupplier,
      @NonNull UnaryOperator<Builder<T>> additionalConfigs,
      @NonNull String id
   ) {
      this(
         context,
         azAnimatorSupplier,
         additionalConfigs,
         JCraft.id("geo/%s.geo.json".formatted(id)),
         JCraft.id("textures/entity/projectiles/%s.png".formatted(id))
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (azAnimatorSupplier == null) {
         throw new NullPointerException("azAnimatorSupplier is marked non-null but is null");
      } else if (additionalConfigs == null) {
         throw new NullPointerException("additionalConfigs is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   public ProjectileRenderer(
      @NonNull Context context, @NonNull Supplier<AzAnimator<UUID, T>> azAnimatorSupplier, @NonNull ResourceLocation model, @NonNull ResourceLocation texture
   ) {
      this(context, azAnimatorSupplier, UnaryOperator.identity(), model, texture);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (azAnimatorSupplier == null) {
         throw new NullPointerException("azAnimatorSupplier is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   public ProjectileRenderer(@NonNull Context context, @NonNull Supplier<AzAnimator<UUID, T>> azAnimatorSupplier, @NonNull String id) {
      this(context, azAnimatorSupplier, JCraft.id("geo/%s.geo.json".formatted(id)), JCraft.id("textures/entity/projectiles/%s.png".formatted(id)));
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (azAnimatorSupplier == null) {
         throw new NullPointerException("azAnimatorSupplier is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   public ProjectileRenderer(@NonNull Context context, @NonNull String id) {
      this(context, () -> new AbstractEntityRenderer.EntityAnimator(id), id);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   protected ProjectileRenderer(
      @NonNull AzEntityRendererConfig<T> config, @NonNull Context context, @NonNull ResourceLocation model, @NonNull ResourceLocation texture
   ) {
      super(config, context);
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   protected ProjectileRenderer(@NonNull AzEntityRendererConfig<T> config, @NonNull Context context, @NonNull String id) {
      this(config, context, JCraft.id("geo/%s.geo.json".formatted(id)), JCraft.id("textures/entity/projectiles/%s.png".formatted(id)));
      if (config == null) {
         throw new NullPointerException("config is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NonNull T animatable) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else {
         return false;
      }
   }
}
