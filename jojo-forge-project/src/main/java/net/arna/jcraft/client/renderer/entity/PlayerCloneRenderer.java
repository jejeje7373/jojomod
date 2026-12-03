package net.arna.jcraft.client.renderer.entity;

import com.mojang.authlib.minecraft.MinecraftProfileTexture.Type;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.arna.jcraft.client.rendering.CloneSkinTracker;
import net.arna.jcraft.client.util.PlayerCloneClientPlayerEntity;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class PlayerCloneRenderer extends HumanoidMobRenderer<PlayerCloneEntity, HumanoidModel<PlayerCloneEntity>> {
   private final PlayerRenderer parent;

   public PlayerCloneRenderer(Context ctx, boolean slim) {
      super(ctx, new PlayerModel(ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim), 0.5F);
      this.parent = new PlayerRenderer(ctx, slim);
   }

   public boolean shouldRender(PlayerCloneEntity clone, Frustum frustum, double d, double e, double f) {
      boolean s = super.shouldRender(clone, frustum, d, e, f);
      if (clone.shouldRenderForMaster()) {
         return s;
      } else {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null) {
            UUID masterId = clone.getMasterId();
            return masterId == null ? s : !masterId.equals(player.getUUID());
         } else {
            return s;
         }
      }
   }

   public void render(PlayerCloneEntity clone, float f, float g, PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i) {
      PlayerCloneClientPlayerEntity clonePlayer = CloneSkinTracker.toPlayer(clone);
      if (clonePlayer != null) {
         this.parent.render(clonePlayer, f, g, matrixStack, vertexConsumerProvider, i);
      }
   }

   public ResourceLocation getTextureLocation(PlayerCloneEntity entity) {
      return CloneSkinTracker.getSkinFor(entity, Type.SKIN);
   }
}
