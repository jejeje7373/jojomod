package com.jojo.mod.mob.client;

import com.jojo.mod.mob.HumanStandUserEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class HumanStandUserRenderer extends HumanoidMobRenderer<HumanStandUserEntity, PlayerModel<HumanStandUserEntity>> {
   private static final ResourceLocation[] SKINS = buildSkinLocations();

   public HumanStandUserRenderer(Context var1) {
      super(var1, new PlayerModel(var1.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
   }

   public ResourceLocation getTextureLocation(HumanStandUserEntity var1) {
      int var2 = Mth.clamp(var1.getSkinVariant(), 0, SKINS.length - 1);
      return SKINS[var2];
   }

   private static ResourceLocation[] buildSkinLocations() {
      ResourceLocation[] var0 = new ResourceLocation[6];

      for (int var1 = 0; var1 < var0.length; var1++) {
         var0[var1] = new ResourceLocation("jojo", "textures/entity/stand_user/skin_" + var1 + ".png");
      }

      return var0;
   }
}
