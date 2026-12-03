package net.samuel.softandwet.fabric.client;

import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.stands.StandEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public class SoftAndWetStandRenderer extends StandEntityRenderer<SoftAndWetStandEntity> {
   public SoftAndWetStandRenderer(Context renderManager) {
      this(renderManager, false);
   }

   public SoftAndWetStandRenderer(Context renderManager, boolean goBeyond) {
      super(
         renderManager,
         builder -> builder.setRenderType(stand -> renderTypeOf(stand, getTexture(stand, goBeyond)))
               .setAnimatorProvider(
                  () -> new StandEntityRenderer.StandAnimator(
                        SoftAndWetAddon.jcraftId("animations/soft_and_wet.animation.json"), false, false, 0.0F, 0.0F, 90.0F
                     )
               ),
         stand -> SoftAndWetAddon.jcraftId("geo/" + folder(goBeyond) + ".geo.json"),
         stand -> getTexture(stand, goBeyond),
         goBeyond ? (StandType)SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get() : (StandType)SoftAndWetRegistries.SOFT_AND_WET.get(),
         false,
         false,
         0.0F,
         0.0F,
         90.0F
      );
   }

   private static ResourceLocation getTexture(SoftAndWetStandEntity stand, boolean goBeyond) {
      int skin = stand.getSkin();
      String texture = skin <= 0 ? "default" : "skin" + skin;
      return SoftAndWetAddon.jcraftId("textures/entity/stands/" + folder(goBeyond) + "/" + texture + ".png");
   }

   private static String folder(boolean goBeyond) {
      return goBeyond ? "soft_and_wet_go_beyond" : "soft_and_wet";
   }
}
