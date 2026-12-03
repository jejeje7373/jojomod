package net.arna.jcraft.client.renderer.entity.layer;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class CreamVoidLayer extends AbstractRenderLayer<CreamEntity> {
   private static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/cream/void" + i + ".png"))
      .toList();

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, CreamEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         CreamEntity cream = (CreamEntity)pc.animatable();
         if (cream.tickCount != 0) {
            RenderType cameo = RenderType.dragonExplosionAlpha(SKINS.get(cream.getSkin()));
            pc.setRenderType(cameo);
            pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
            setDefaultGlow(pc);
            pc.rendererPipeline().reRender(pc);
         }
      }
   }
}
