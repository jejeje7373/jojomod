package net.arna.jcraft.client.renderer.entity.layer;

import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class HorusEyesLayer extends AbstractRenderLayer<HorusEntity> {
   private static final ResourceLocation LAYER = new ResourceLocation("jcraft", "textures/entity/stands/horus/eyes.png");

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, HorusEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         RenderType cameo = RenderType.eyes(LAYER);
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         setDefaultGlow(pc);
         pc.rendererPipeline().reRender(pc);
      }
   }
}
