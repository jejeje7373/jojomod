package net.samuel.softandwet.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.entity.item.PrimedTnt;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class SmoothTntRenderer extends TntRenderer {
   public SmoothTntRenderer(Context context) {
      super(context);
   }

   public void render(PrimedTnt tnt, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
      if (!SoftAndWetBubbleEntity.isCollectCaptured(tnt)) {
         super.render(tnt, yaw, partialTick, pose, buffers, light);
      }
   }
}
