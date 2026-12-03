package net.arna.jcraft.client.renderer.entity.layer;

import java.util.Map;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.common.entity.stand.TheWorldOverHeavenEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

@OnlyIn(Dist.CLIENT)
public class TWOHEyesLayer extends AbstractRenderLayer<TheWorldOverHeavenEntity> {
   private static final ResourceLocation LAYER = new ResourceLocation("jcraft", "textures/entity/stands/the_world_over_heaven/eyes.png");
   private static final Map<Integer, Vector3f> OVERWRITE_COLORS = Map.ofEntries(
      Map.entry(0, new Vector3f(1.0F, 1.0F, 1.0F)),
      Map.entry(1, new Vector3f(1.0F, 0.2F, 0.2F)),
      Map.entry(2, new Vector3f(0.6F, 0.2F, 1.0F)),
      Map.entry(3, new Vector3f(0.2F, 1.0F, 0.2F)),
      Map.entry(4, new Vector3f(1.0F, 0.8F, 0.0F))
   );

   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, TheWorldOverHeavenEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         RenderType cameo = RenderType.eyes(LAYER);
         pc.setRenderType(cameo);
         pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
         pc.setPackedLight(15728640);
         pc.setPackedLight(OverlayTexture.NO_OVERLAY);
         Vector3f color = OVERWRITE_COLORS.get(((TheWorldOverHeavenEntity)pc.animatable()).getOverwriteType());
         pc.setRed(color.x());
         pc.setGreen(color.y());
         pc.setBlue(color.z());
         pc.setAlpha(1.0F);
         pc.rendererPipeline().reRender(pc);
      }
   }
}
