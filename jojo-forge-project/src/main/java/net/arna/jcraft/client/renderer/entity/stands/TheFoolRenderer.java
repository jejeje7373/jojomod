package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

public class TheFoolRenderer extends StandEntityRenderer<TheFoolEntity> {
   public static final ResourceLocation MODEL = JCraft.id("geo/the_fool.geo.json");
   public static final ResourceLocation SAND_TEXTURE = JCraft.id("textures/entity/stands/the_fool/sand.png");

   public TheFoolRenderer(@NotNull Context context) {
      super(
         context,
         b -> b.setRenderType(TheFoolRenderer::renderType),
         entity -> MODEL,
         TheFoolRenderer::getTexture,
         (StandType)JStandTypeRegistry.THE_FOOL.get(),
         false,
         false,
         0.7854F,
         -0.349F,
         30.0F
      );
   }

   @NotNull
   private static RenderType renderType(@NonNull TheFoolEntity fool) {
      if (fool == null) {
         throw new NullPointerException("fool is marked non-null but is null");
      } else {
         return renderTypeOf(fool, getTexture(fool));
      }
   }

   private static ResourceLocation getTexture(TheFoolEntity fool) {
      return fool.isSand()
         ? SAND_TEXTURE
         : TEXTURE_MAP.computeIfAbsent(new StandEntityRenderer.TypeSkin(fool.getStandType(), fool.getSkin()), StandEntityRenderer::typeSkinToTexture);
   }
}
