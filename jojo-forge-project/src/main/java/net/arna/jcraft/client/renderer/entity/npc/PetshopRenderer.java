package net.arna.jcraft.client.renderer.entity.npc;

import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.npc.PetshopEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class PetshopRenderer extends AbstractEntityRenderer<PetshopEntity> {
   public static String ID = "petshop";

   public PetshopRenderer(Context renderManager) {
      super(renderManager, () -> new AbstractEntityRenderer.EntityAnimator(ID), ID);
   }
}
