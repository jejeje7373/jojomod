package net.arna.jcraft.client.renderer.entity.layer;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SunGlowLayer extends AbstractRenderLayer<TheSunEntity> {
   private static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/the_sun/glow_" + i + ".png"))
      .toList();

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, TheSunEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         RenderType cameo = RenderType.eyes(SKINS.get(((TheSunEntity)pc.animatable()).getSkin()));
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         setDefaultGlow(pc);
         pc.rendererPipeline().reRender(pc);
      }
   }
}
