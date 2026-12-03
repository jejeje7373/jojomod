package net.arna.jcraft.client.renderer.entity.layer;

import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.client.renderer.entity.projectiles.RapierRenderer;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SCRapierLayer extends AbstractRenderLayer<SilverChariotEntity> {
   @Override
   public void render(@NonNull AzRendererPipelineContext<UUID, SilverChariotEntity> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         SilverChariotEntity sc = (SilverChariotEntity)pc.animatable();
         if (sc.hasRapier()) {
            int skin = sc.getSkin();
            SilverChariotEntity.Mode mode = sc.getMode();
            RenderType cameo = RenderType.armorCutoutNoCull(
               mode == SilverChariotEntity.Mode.POSSESSED
                  ? RapierRenderer.POSSESSED_SKINS.get(skin)
                  : (mode == SilverChariotEntity.Mode.ARMORLESS ? RapierRenderer.ARMOR_OFF_TEXTURE : RapierRenderer.SKINS.get(skin))
            );
            pc.setRenderType(cameo);
            pc.setVertexConsumer(pc.multiBufferSource().getBuffer(cameo));
            pc.rendererPipeline().reRender(pc);
         }
      }
   }
}
