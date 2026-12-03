package net.arna.jcraft.client.renderer.entity.npc;

import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.npc.DarbyYoungerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class DarbyYoungerRenderer extends AbstractEntityRenderer<DarbyYoungerEntity> {
   public static final String ID = "darby_younger";

   public DarbyYoungerRenderer(Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("darby_younger"), "darby_younger");
   }
}
