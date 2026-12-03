package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.spin.SteelBallSpinVisuals;
import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class SteelBallProjectileRenderer extends EntityRenderer<SteelBallProjectile> {
   private static final float MODEL_SCALE = 1.25F;
   private final ItemRenderer itemRenderer;

   public SteelBallProjectileRenderer(Context var1) {
      super(var1);
      this.itemRenderer = var1.getItemRenderer();
   }

   protected int getBlockLightLevel(SteelBallProjectile var1, BlockPos var2) {
      return 15;
   }

   public void render(SteelBallProjectile var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
      float var7 = (float)var1.tickCount + var3;
      SteelBallSpinVisuals.renderProjectile(var1, var3, var4, var5, var6);
      super.render(var1, var2, var3, var4, var5, var6);
   }

   public ResourceLocation getTextureLocation(SteelBallProjectile var1) {
      return TextureAtlas.LOCATION_BLOCKS;
   }
}
