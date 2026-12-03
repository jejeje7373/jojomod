package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public final class TuskPlaceholderRenderer extends EntityRenderer<TuskStandEntity> {
   private static final ResourceLocation PLACEHOLDER = new ResourceLocation("jojo", "textures/entity/stand/tusk_placeholder.png");

   public TuskPlaceholderRenderer(Context context) {
      super(context);
      this.shadowRadius = 0.0F;
   }

   public ResourceLocation getTextureLocation(TuskStandEntity entity) {
      return PLACEHOLDER;
   }
}
