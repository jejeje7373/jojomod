package net.arna.jcraft.client.renderer.entity.layer;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.stand.TheHandEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class HandErasureLayer extends AbstractRenderLayer<TheHandEntity> {
   private static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/the_hand/erase" + i + ".png"))
      .toList();
   private static final List<ResourceLocation> SKINS_OUTER = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/the_hand/erase_outer" + i + ".png"))
      .toList();

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, TheHandEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         setDefaultGlow(pc);
         int skin = ((TheHandEntity)pc.animatable()).getSkin();
         RenderType cameo = RenderType.dragonExplosionAlpha(SKINS.get(skin));
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         pc.rendererPipeline().reRender(pc);
         cameo = RenderType.eyes(SKINS_OUTER.get(skin));
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         pc.rendererPipeline().reRender(pc);
      }
   }
}
