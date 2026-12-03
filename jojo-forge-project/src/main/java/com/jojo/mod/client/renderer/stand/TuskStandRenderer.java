package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.animation.TuskWormholeClientState;
import com.jojo.mod.client.effect.TuskAct1SummonVfx;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.model.stand.TuskStandModel;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class TuskStandRenderer extends GeoEntityRenderer<TuskStandEntity> {
   private static final Map<ResourceLocation, RenderType> FADE_COLOR_TYPES = new HashMap<>();
   private static final Map<ResourceLocation, RenderType> FADE_DEPTH_TYPES = new HashMap<>();

   public TuskStandRenderer(Context context) {
      super(context, new TuskStandModel());
      this.shadowRadius = 0.0F;
      this.addRenderLayer(new TuskSummonVfxAnchorLayer(this));
      this.addRenderLayer(new TheWorldBarrageArmLayer(this));
   }

   public boolean shouldRender(TuskStandEntity stand, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
      if (isVisuallyHidden(stand, 1.0F)) {
         return false;
      } else {
         Player owner = stand.getOwnerPlayer();
         return super.shouldRender(stand, frustum, cameraX, cameraY, cameraZ) || owner != null && frustum.isVisible(owner.getBoundingBox().inflate(4.0));
      }
   }

   public void render(TuskStandEntity stand, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
      if (!isVisuallyHidden(stand, partialTick)) {
         super.render(stand, entityYaw, partialTick, poseStack, bufferSource, packedLight);
      }
   }

   private static boolean isVisuallyHidden(TuskStandEntity stand, float partialTick) {
      if (TuskAct4VHitClientState.shouldHideSequenceStand(stand, partialTick)) {
         return true;
      } else if (stand.getAct() == 4 && stand.usesAct4VSummonPresentationAnchor() && TuskAct1SummonVfx.isPresentationActive(stand)) {
         return false;
      } else {
         Player owner = stand.getOwnerPlayer();
         if (owner != null && TuskWormholeClientState.shouldHideStand(owner, partialTick)) {
            return true;
         } else {
            return owner != null && TuskAct4VTimeStopClientData.isOwner(owner.getUUID()) ? !stand.isAct4VReadyPositioned() : stand.isVisuallyHidden();
         }
      }
   }

   private static boolean usesAct4VRenderTransform(TuskStandEntity stand) {
      return stand.getAct() == 4
         && (stand.isAct4VReadyPositioned() || stand.usesAct4VSummonPresentationAnchor() && TuskAct1SummonVfx.isPresentationActive(stand));
   }

   public Vec3 getRenderOffset(TuskStandEntity stand, float partialTick) {
      Player owner = stand.getOwnerPlayer();
      if (owner == null) {
         return super.getRenderOffset(stand, partialTick);
      } else {
         float p = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 interpolatedStandPosition = new Vec3(
            Mth.lerp((double)p, stand.xOld, stand.getX()),
            Mth.lerp((double)p, stand.yOld, stand.getY()),
            Mth.lerp((double)p, stand.zOld, stand.getZ())
         );

         double verticalOffset = switch (stand.getAct()) {
            case 1 -> 0.72;
            case 2 -> 0.48;
            case 3 -> 0.1;
            default -> 0.0;
         };
         Vec3 renderAnchor = usesAct4VRenderTransform(stand) ? TuskStandEntity.getAct4VReadyAnchor(owner, p) : stand.getRenderAnchor(owner, p);
         return renderAnchor.add(0.0, verticalOffset, 0.0).subtract(interpolatedStandPosition);
      }
   }

   protected void applyRotations(TuskStandEntity stand, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick) {
      Player owner = stand.getOwnerPlayer();
      float ownerYaw;
      if (owner != null && usesAct4VRenderTransform(stand)) {
         ownerYaw = TuskStandEntity.getAct4VReadyYaw(owner, partialTick);
      } else if (owner != null && !stand.usesActionOwnedPosition()) {
         ownerYaw = Mth.rotLerp(Mth.clamp(partialTick, 0.0F, 1.0F), owner.yRotO, owner.getYRot());
      } else {
         ownerYaw = rotationYaw;
      }

      float standYaw = ownerYaw + stand.getCounterBodyYawOffset(partialTick);
      super.applyRotations(stand, poseStack, ageInTicks, standYaw, partialTick);
      if (usesAct4VRenderTransform(stand)) {
         poseStack.mulPose(Axis.XP.rotationDegrees(TuskStandEntity.ACT4_V_STAND_PITCH_DEGREES));
         poseStack.mulPose(Axis.ZP.rotationDegrees(TuskStandEntity.ACT4_V_STAND_ROLL_DEGREES));
      }
   }

   protected int getSkyLightLevel(TuskStandEntity stand, BlockPos standPosition) {
      Player owner = stand.getOwnerPlayer();
      BlockPos samplePosition = owner != null && !stand.usesActionOwnedPosition()
         ? BlockPos.containing(owner.getX(), owner.getY() + (double)owner.getBbHeight() * 0.55, owner.getZ())
         : standPosition;
      return super.getSkyLightLevel(stand, samplePosition);
   }

   protected int getBlockLightLevel(TuskStandEntity stand, BlockPos standPosition) {
      Player owner = stand.getOwnerPlayer();
      BlockPos samplePosition = owner != null && !stand.usesActionOwnedPosition()
         ? BlockPos.containing(owner.getX(), owner.getY() + (double)owner.getBbHeight() * 0.55, owner.getZ())
         : standPosition;
      return super.getBlockLightLevel(stand, samplePosition);
   }

   public Color getRenderColor(TuskStandEntity animatable, float partialTick, int packedLight) {
      float alpha = getModelAlpha(animatable, partialTick);
      return Color.ofRGBA(1.0F, 1.0F, 1.0F, alpha);
   }

   private static float getModelAlpha(TuskStandEntity animatable, float partialTick) {
      float alpha = animatable.getPresentationAlpha(partialTick) * TuskAct1SummonVfx.getStandRevealAlpha(animatable, partialTick);
      return Mth.clamp(alpha, 0.0F, 1.0F);
   }

   public RenderType getRenderType(TuskStandEntity animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
      float alpha = getModelAlpha(animatable, partialTick);
      if (alpha >= 0.999F) {
         return RenderType.entityCutoutNoCull(texture);
      } else {
         boolean writeDepth = alpha > 0.01F;
         Map<ResourceLocation, RenderType> cache = writeDepth ? FADE_DEPTH_TYPES : FADE_COLOR_TYPES;
         return cache.computeIfAbsent(texture, key -> TuskStandRenderer.SummonStandRenderType.create(key, writeDepth));
      }
   }

   public void preRender(
      PoseStack poseStack,
      TuskStandEntity animatable,
      BakedGeoModel model,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      boolean isReRender,
      float partialTick,
      int packedLight,
      int packedOverlay,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      updateAct4ArmVisibility(animatable, model);

      float scale = switch (animatable.getAct()) {
         case 1 -> 0.78F;
         case 2 -> 0.84F;
         case 3 -> 0.93F;
         default -> 1.0F;
      };
      poseStack.scale(scale, scale, scale);
      super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
   }

   private static void setBoneHidden(BakedGeoModel var0, String var1, boolean var2) {
      GeoBone var3 = (GeoBone)var0.getBone(var1).orElse(null);
      if (var3 != null) {
         var3.setHidden(var2);
         var3.setChildrenHidden(var2);
      }
   }

   private static void updateAct4ArmVisibility(TuskStandEntity var0, BakedGeoModel var1) {
      boolean var10000;
      label25: {
         if (var0 != null && var1 != null && var0.getAct() == 4) {
            StandActionState var2 = var0.getActionState();
            if (var2 == StandActionState.BARRAGE
               || var2 == StandActionState.PUNCH_RUSH
               || var2 == StandActionState.TUSK_ACT4_V_BARRAGE && TuskAct4VHitClientState.isArmAfterimageActive(var0)) {
               var10000 = true;
               break label25;
            }
         }

         var10000 = false;
      }

      boolean var3 = var10000;
      setBoneHidden(var1, "right_arm", var3);
      setBoneHidden(var1, "left_arm", var3);
      setBoneHidden(var1, "upright_arm", var3);
      setBoneHidden(var1, "upleft_arm", var3);
      setBoneHidden(var1, "downright_arm", var3);
      setBoneHidden(var1, "downleft_arm", var3);
   }

   private static final class SummonStandRenderType extends RenderType {
      private SummonStandRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("SummonStandRenderType is a static RenderType factory");
      }

      private static RenderType create(ResourceLocation texture, boolean writeDepth) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(writeDepth ? COLOR_DEPTH_WRITE : COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(
            (writeDepth ? "jojo_tusk_fade_depth_" : "jojo_tusk_fade_color_") + texture.getPath().replace('/', '_'),
            DefaultVertexFormat.NEW_ENTITY,
            Mode.QUADS,
            256,
            false,
            true,
            state
         );
      }
   }
}
