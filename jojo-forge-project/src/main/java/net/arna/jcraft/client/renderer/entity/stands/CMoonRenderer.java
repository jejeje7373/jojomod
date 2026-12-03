package net.arna.jcraft.client.renderer.entity.stands;

import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.CMoonEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

@OnlyIn(Dist.CLIENT)
public class CMoonRenderer extends StandEntityRenderer<CMoonEntity> {
   private int currentTick = -1;
   private static final ParticleOptions chargeParticle = new DustParticleOptions(new Vector3f(0.8F, 0.2F, 1.0F), 2.0F);

   public CMoonRenderer(Context context) {
      super(context, b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()), (StandType)JStandTypeRegistry.C_MOON.get(), 0.0F, 0.0F);
   }
}
