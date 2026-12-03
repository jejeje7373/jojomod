package net.arna.jcraft.client.renderer.entity.npc;

import lombok.NonNull;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.npc.AyaTsujiEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class AyaTsujiRenderer extends AbstractEntityRenderer<AyaTsujiEntity> {
   public static final String ID = "aya_tsuji";

   public AyaTsujiRenderer(@NonNull Context context) {
      super(context, AyaTsujiRenderer.AyaTsujiAnimator::new, "aya_tsuji");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public static class AyaTsujiAnimator extends AbstractEntityRenderer.EntityAnimator<AyaTsujiEntity> {
      public AyaTsujiAnimator() {
         super("aya_tsuji");
      }

      public void setCustomAnimations(AyaTsujiEntity animatable, float partialTicks) {
         super.setCustomAnimations(animatable, partialTicks);
         this.context().boneCache().getBakedModel().getBone("head").ifPresent(head -> {
            head.setRotX(-animatable.getXRot() * 0.017453292F);
            head.setRotY((animatable.getYRot() - animatable.getViewYRot(partialTicks)) * 0.017453292F);
         });
      }
   }
}
