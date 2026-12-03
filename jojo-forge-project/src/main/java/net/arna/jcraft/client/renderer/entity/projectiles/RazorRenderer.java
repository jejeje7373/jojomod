package net.arna.jcraft.client.renderer.entity.projectiles;

import java.util.Map;
import lombok.NonNull;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.projectile.RazorProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class RazorRenderer extends ProjectileRenderer<RazorProjectile> {
   protected static final Map<Integer, ResourceLocation> SKINS = Map.of(
      0,
      JCraft.id("textures/entity/projectiles/razor.png"),
      1,
      JCraft.id("textures/entity/projectiles/nail.png"),
      2,
      JCraft.id("textures/entity/projectiles/scissors.png")
   );
   public static final String ID = "razor";

   public RazorRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.builder(entity -> JCraft.id("geo/%s.geo.json".formatted("razor")), RazorRenderer::getTexture)
            .setRenderType(entity -> RenderType.entityTranslucent(getTexture(entity)))
            .setModelRenderer((pipeline, layer) -> new ProjectileModelRenderer((AzEntityRendererPipeline)pipeline, layer))
            .build(),
         context,
         "razor"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected static ResourceLocation getTexture(@NonNull RazorProjectile razor) {
      if (razor == null) {
         throw new NullPointerException("razor is marked non-null but is null");
      } else {
         return SKINS.get(razor.getId() % 3);
      }
   }
}
