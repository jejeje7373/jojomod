package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.GoldExperienceEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GoldExperienceRenderer extends StandEntityRenderer<GoldExperienceEntity> {
   private int currentTick = -1;
   private static final ParticleOptions chargeParticle = ParticleTypes.COMPOSTER;

   public GoldExperienceRenderer(@NonNull Context context) {
      super(
         context, b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()), (StandType)JStandTypeRegistry.GOLD_EXPERIENCE.get(), 0.0F, -0.1F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
