package net.arna.jcraft.client.renderer.entity.projectiles;

import java.util.List;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.SunBeamProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SunBeamRenderer extends ProjectileRenderer<SunBeamProjectile> {
   protected static final List<ResourceLocation> SKINS = IntStream.range(0, 4).mapToObj(i -> JCraft.id("textures/entity/sunbeam/skin_" + i + ".png")).toList();
   public static final String ID = "sunbeam";

   public SunBeamRenderer(@NonNull Context context) {
      super(
         AzEntityRendererConfig.<SunBeamProjectile>builder(entity -> JCraft.id("geo/%s.geo.json".formatted("sunbeam")), entity -> SKINS.get(entity.getSkin()))
            .setRenderType(entity -> RenderType.eyes(SKINS.get(entity.getSkin())))
            .setAnimatorProvider(() -> new AbstractEntityRenderer.EntityAnimator<>("sunbeam"))
            .setModelRenderer((pipeline, layer) -> new ProjectileModelRenderer<>((AzEntityRendererPipeline)pipeline, layer))
            .build(),
         context,
         "sunbeam"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public int getBlockLightLevel(@NonNull SunBeamProjectile entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }
}
