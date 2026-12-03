package net.arna.jcraft.client.renderer.entity.npc;

import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.npc.DarbyOlderEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class DarbyOlderRenderer extends AbstractEntityRenderer<DarbyOlderEntity> {
   public static final String ID = "darby_older";

   public DarbyOlderRenderer(Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("darby_older"), "darby_older");
   }
}
