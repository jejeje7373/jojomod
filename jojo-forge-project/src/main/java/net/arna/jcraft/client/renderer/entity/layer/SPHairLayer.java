package net.arna.jcraft.client.renderer.entity.layer;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.stands.StandEntityRenderer;
import net.arna.jcraft.common.entity.stand.AbstractStarPlatinumEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SPHairLayer extends AbstractRenderLayer<AbstractStarPlatinumEntity<?, ?>> {
   private static final List<ResourceLocation> SKINS = IntStream.range(0, 4)
      .mapToObj(i -> JCraft.id("textures/entity/stands/star_platinum/" + (i == 0 ? "default" : "skin" + i) + "_hair.png"))
      .toList();

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, AbstractStarPlatinumEntity<?, ?>> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         AbstractStarPlatinumEntity<?, ?> sp = (AbstractStarPlatinumEntity<?, ?>)pc.animatable();
         if (!StandEntityRenderer.standIsFirstPersonViewers(sp)) {
            RenderType cameo = RenderType.eyes(SKINS.get(sp.getSkin()));
            pc.setRenderType(cameo);
            pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
            pc.setPackedLight(OverlayTexture.NO_OVERLAY);
            pc.setRed(1.0F);
            pc.setGreen(1.0F);
            pc.setBlue(1.0F);
            pc.setAlpha(1.0F);
            pc.rendererPipeline().reRender(pc);
         }
      }
   }
}
