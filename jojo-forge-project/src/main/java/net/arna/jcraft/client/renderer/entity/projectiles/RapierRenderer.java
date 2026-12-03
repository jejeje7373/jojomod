package net.arna.jcraft.client.renderer.entity.projectiles;

import java.util.List;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.RapierProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class RapierRenderer extends ProjectileRenderer<RapierProjectile> {
   public static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/silver_chariot/rapier_" + (i == 0 ? "default" : "skin" + i) + ".png"))
      .toList();
   public static final List<ResourceLocation> POSSESSED_SKINS = IntStream.rangeClosed(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/silver_chariot/rapier_possessed" + i + ".png"))
      .toList();
   public static final ResourceLocation ARMOR_OFF_TEXTURE = JCraft.id("textures/entity/stands/silver_chariot/rapier_no_armor.png");
   public static final String ID = "rapier";

   public RapierRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.<RapierProjectile>builder(entity -> JCraft.id("geo/%s.geo.json".formatted("rapier")), RapierRenderer::getTexture)
            .setRenderType(entity -> RenderType.entityTranslucent(getTexture(entity)))
            .setAnimatorProvider(() -> new AbstractEntityRenderer.EntityAnimator<>("rapier"))
            .setModelRenderer((pipeline, layer) -> new ProjectileModelRenderer<>((AzEntityRendererPipeline)pipeline, layer))
            .build(),
         context,
         "rapier"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   @NonNull
   public ResourceLocation getTextureLocation(@NonNull RapierProjectile rapier) {
      if (rapier == null) {
         throw new NullPointerException("rapier is marked non-null but is null");
      } else {
         return getTexture(rapier);
      }
   }

   protected static ResourceLocation getTexture(@NonNull RapierProjectile rapier) {
      if (rapier == null) {
         throw new NullPointerException("rapier is marked non-null but is null");
      } else {
         int skin = rapier.getSkin();

         return switch (skin) {
            case -2 -> (ResourceLocation)POSSESSED_SKINS.get(0);
            case -1 -> ARMOR_OFF_TEXTURE;
            default -> (ResourceLocation)SKINS.get(skin);
         };
      }
   }
}
