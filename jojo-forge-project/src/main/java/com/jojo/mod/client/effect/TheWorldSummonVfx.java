package com.jojo.mod.client.effect;

import com.jojo.mod.client.camera.TuskAct4VHitCutsceneCamera;
import com.jojo.mod.client.camera.TuskAct4VIntroCutsceneCamera;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.TextureStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldSummonVfx {
   private static final float CLOCK_DURATION_TICKS = 24.0F;
   private static final float FLARE_DURATION_TICKS = 6.25F;
   private static final float ENERGY_RING_START_TICKS = 5.95F;
   private static final float ENERGY_RING_DURATION_TICKS = 14.0F;
   private static final float CLOCK_MAX_RADIUS = 1.85F;
   private static final float FLARE_START_RADIUS = 0.006F;
   private static final float FLARE_MAX_RADIUS = 2.55F;
   private static final float ENERGY_RING_START_RADIUS = 0.1F;
   private static final float ENERGY_RING_MAX_RADIUS = 3.75F;
   private static final float CLOCK_FACE_ROTATIONS = 0.275F;
   private static final float MINUTE_HAND_ROTATIONS = 1.35F;
   private static final float HOUR_HAND_ROTATIONS = 0.72F;
   private static final float CLOCK_ALPHA_MULTIPLIER = 0.6F;
   private static final float MINUTE_HAND_HEIGHT_SCALE = 1.52F;
   private static final float MINUTE_HAND_WIDTH_SCALE = 0.48F;
   private static final float HOUR_HAND_HEIGHT_SCALE = 1.3F;
   private static final float HOUR_HAND_WIDTH_SCALE = 0.58F;
   private static final float FLARE_OUTER_SCALE = 1.16F;
   private static final float FLARE_OUTER_ALPHA = 0.34F;
   private static final float ENERGY_RING_SIZE_MULTIPLIER = 1.0F;
   private static final double SEARCH_RADIUS = 192.0;
   private static final ResourceLocation CLOCK_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_clock_black.png");
   private static final ResourceLocation MINUTE_HAND_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_minute_hand_clean.png");
   private static final ResourceLocation HOUR_HAND_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_hour_hand_clean.png");
   private static final ResourceLocation FLARE_TEXTURE = new ResourceLocation("jojo", "textures/effect/the_world_summon_flare_alpha.png");
   private static final ResourceLocation ENERGY_RING_TEXTURE = new ResourceLocation("jojo", "textures/effect/smoky_energy_ring_transparent.png");
   private static final BufferSource CLOCK_BUFFERS = createBufferSource();
   private static final BufferSource MINUTE_HAND_BUFFERS = createBufferSource();
   private static final BufferSource HOUR_HAND_BUFFERS = createBufferSource();
   private static final BufferSource FLARE_BUFFERS = createBufferSource();
   private static final BufferSource ENERGY_RING_BUFFERS = createBufferSource();
   private static final RenderType CLOCK_TYPE = TheWorldSummonVfx.VfxRenderType.createLayered("jojo_the_world_summon_clock", CLOCK_TEXTURE);
   private static final RenderType MINUTE_HAND_TYPE = TheWorldSummonVfx.VfxRenderType.createLayered("jojo_the_world_summon_minute_hand", MINUTE_HAND_TEXTURE);
   private static final RenderType HOUR_HAND_TYPE = TheWorldSummonVfx.VfxRenderType.createLayered("jojo_the_world_summon_hour_hand", HOUR_HAND_TEXTURE);
   private static final RenderType FLARE_SEE_THROUGH_TYPE = TheWorldSummonVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_summon_flare_see_through", FLARE_TEXTURE
   );
   private static final RenderType ENERGY_RING_SEE_THROUGH_TYPE = TheWorldSummonVfx.VfxRenderType.createSeeThroughTranslucent(
      "jojo_the_world_summon_energy_ring_see_through", ENERGY_RING_TEXTURE
   );

   private TheWorldSummonVfx() {
   }

   private static BufferSource createBufferSource() {
      return MultiBufferSource.immediate(new BufferBuilder(8192));
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent var0) {
      if (!TuskAct4VHitClientState.isLocalSequenceActorLocked() && !TuskAct4VHitCutsceneCamera.isActive() && !TuskAct4VIntroCutsceneCamera.isActive()) {
         if (var0.getStage() == Stage.AFTER_ENTITIES) {
            Minecraft var1 = Minecraft.getInstance();
            if (var1.level != null && var1.player != null) {
               List<TheWorldStandEntity> var2 = var1.level
                  .getEntitiesOfClass(
                     TheWorldStandEntity.class,
                     var1.player.getBoundingBox().inflate(192.0),
                     stand -> stand.isAlive() && !stand.isRemoved() && !stand.isVisuallyHidden() && stand.getActionState() == StandActionState.SUMMONING
                  );
               if (!var2.isEmpty()) {
                  Camera var3 = var1.gameRenderer.getMainCamera();
                  Vec3 var4 = var3.getPosition();
                  Vec3 var5 = rotatedCameraAxis(var3, 1.0F, 0.0F, 0.0F);
                  Vec3 var6 = rotatedCameraAxis(var3, 0.0F, 1.0F, 0.0F);
                  Vec3 var7 = safeDirection(var5.cross(var6));
                  float var8 = var0.getPartialTick();
                  RenderType var9 = CLOCK_TYPE;
                  RenderType var10 = MINUTE_HAND_TYPE;
                  RenderType var11 = HOUR_HAND_TYPE;
                  RenderType var12 = FLARE_SEE_THROUGH_TYPE;
                  RenderType var13 = ENERGY_RING_SEE_THROUGH_TYPE;
                  PoseStack var14 = var0.getPoseStack();
                  var14.pushPose();
                  var14.translate(-var4.x, -var4.y, -var4.z);

                  try {
                     Matrix4f var15 = var14.last().pose();
                     Matrix3f var16 = var14.last().normal();
                     VertexConsumer var17 = CLOCK_BUFFERS.getBuffer(var9);
                     VertexConsumer var18 = MINUTE_HAND_BUFFERS.getBuffer(var10);
                     VertexConsumer var19 = HOUR_HAND_BUFFERS.getBuffer(var11);
                     VertexConsumer var20 = FLARE_BUFFERS.getBuffer(var12);
                     VertexConsumer var21 = ENERGY_RING_BUFFERS.getBuffer(var13);

                     for (TheWorldStandEntity var23 : var2) {
                        renderStandSummon(var15, var16, var17, var18, var19, var20, var21, var23, var5, var6, var7, var8);
                     }
                  } finally {
                     CLOCK_BUFFERS.endBatch(var9);
                     MINUTE_HAND_BUFFERS.endBatch(var10);
                     HOUR_HAND_BUFFERS.endBatch(var11);
                     FLARE_BUFFERS.endBatch(var12);
                     ENERGY_RING_BUFFERS.endBatch(var13);
                     var14.popPose();
                  }
               }
            }
         }
      }
   }

   private static void renderStandSummon(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer clockConsumer,
      VertexConsumer minuteConsumer,
      VertexConsumer hourConsumer,
      VertexConsumer flareConsumer,
      VertexConsumer energyRingConsumer,
      TheWorldStandEntity stand,
      Vec3 cameraRight,
      Vec3 cameraUp,
      Vec3 cameraFacingNormal,
      float partialTick
   ) {
      Player owner = stand.getOwnerPlayer();
      if (owner != null) {
         float age = Math.max(0.0F, (float)stand.tickCount + partialTick);
         Vec3 bodyCenter = stand.getRenderAnchor(owner, partialTick).add(0.0, (double)stand.getBbHeight() * 0.52, 0.0);
         float clockProgress = Mth.clamp(age / 24.0F, 0.0F, 1.0F);
         if (clockProgress < 1.0F) {
            float growth = easeOutBack(clockProgress);
            float clockRadius = Mth.lerp(growth, 0.06F, 1.85F);
            float clockAlpha = smoothStep(Mth.clamp(clockProgress / 0.07F, 0.0F, 1.0F))
               * (1.0F - smoothStep(Mth.clamp((clockProgress - 0.46F) / 0.54F, 0.0F, 1.0F)))
               * 0.6F;
            float smoothRotation = smootherStep(clockProgress);
            float clockRotation = -smoothRotation * 6.2831855F * 0.275F;
            Vec3 faceCenter = bodyCenter.add(cameraFacingNormal.scale(0.075));
            texturedQuad(pose, normal, clockConsumer, faceCenter, cameraRight, cameraUp, clockRadius, clockRadius, clockRotation, 1.0F, 1.0F, 1.0F, clockAlpha);
            float handSpin = smootherStep(clockProgress);
            texturedPivotedHand(
               pose,
               normal,
               minuteConsumer,
               faceCenter.add(cameraFacingNormal.scale(0.012)),
               cameraUp,
               cameraRight,
               handSpin * 6.2831855F * 1.35F,
               clockRadius * 1.52F,
               clockRadius * 0.48F,
               0.65F,
               1.0F,
               1.0F,
               1.0F,
               clockAlpha
            );
            texturedPivotedHand(
               pose,
               normal,
               hourConsumer,
               faceCenter.add(cameraFacingNormal.scale(0.024)),
               cameraUp,
               cameraRight,
               -handSpin * 6.2831855F * 0.72F,
               clockRadius * 1.3F,
               clockRadius * 0.58F,
               0.61F,
               1.0F,
               1.0F,
               1.0F,
               clockAlpha
            );
         }

         Vec3 flareCenter = bodyCenter.add(cameraFacingNormal.scale(0.115));
         float flareProgress = Mth.clamp(age / 6.25F, 0.0F, 1.0F);
         if (age < 6.25F) {
            float flareRadius = Mth.lerp(smootherStep(flareProgress), 0.006F, 2.55F);
            float flareAlpha = smootherStep(Mth.clamp(flareProgress / 0.07F, 0.0F, 1.0F))
               * (1.0F - smootherStep(Mth.clamp((flareProgress - 0.22F) / 0.78F, 0.0F, 1.0F)));
            texturedQuad(
               pose,
               normal,
               flareConsumer,
               flareCenter,
               cameraRight,
               cameraUp,
               flareRadius * 1.16F,
               flareRadius * 1.16F,
               0.0F,
               1.0F,
               1.0F,
               1.0F,
               flareAlpha * 0.34F
            );
            texturedQuad(
               pose,
               normal,
               flareConsumer,
               flareCenter.add(cameraFacingNormal.scale(0.002)),
               cameraRight,
               cameraUp,
               flareRadius,
               flareRadius,
               0.0F,
               1.0F,
               1.0F,
               1.0F,
               flareAlpha
            );
         }

         float energyRingAge = age - 5.95F;
         if (energyRingAge >= 0.0F && energyRingAge < 14.0F) {
            float ringProgress = Mth.clamp(energyRingAge / 14.0F, 0.0F, 1.0F);
            float ringRadius = Mth.lerp(easeOutCubic(ringProgress), 0.1F, 3.75F) * 1.0F;
            float ringAlpha = smootherStep(Mth.clamp(ringProgress / 0.055F, 0.0F, 1.0F))
               * (1.0F - smootherStep(Mth.clamp((ringProgress - 0.04F) / 0.96F, 0.0F, 1.0F)));
            float ringRotation = ringProgress * 3.1415927F * 0.18F;
            texturedQuad(
               pose,
               normal,
               energyRingConsumer,
               flareCenter.add(cameraFacingNormal.scale(0.006)),
               cameraRight,
               cameraUp,
               ringRadius,
               ringRadius,
               -ringRotation * 0.45F,
               1.0F,
               1.0F,
               1.0F,
               ringAlpha
            );
         }
      }
   }

   private static Vec3 rotatedCameraAxis(Camera camera, float x, float y, float z) {
      Vector3f vector = new Vector3f(x, y, z);
      vector.rotate(camera.rotation());
      return safeDirection(new Vec3((double)vector.x(), (double)vector.y(), (double)vector.z()));
   }

   private static void texturedQuad(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(halfWidth <= 0.001F) && !(halfHeight <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 right = safeDirection(baseA.scale((double)Mth.cos(rotation)).add(baseB.scale((double)Mth.sin(rotation))));
         Vec3 up = safeDirection(baseB.scale((double)Mth.cos(rotation)).subtract(baseA.scale((double)Mth.sin(rotation))));
         Vec3 faceNormal = safeDirection(right.cross(up));
         Vec3 rightSize = right.scale((double)halfWidth);
         Vec3 upSize = up.scale((double)halfHeight);
         texturedVertex(pose, normalMatrix, consumer, center.subtract(rightSize).add(upSize), 0.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.add(rightSize).add(upSize), 1.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.add(rightSize).subtract(upSize), 1.0F, 1.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.subtract(rightSize).subtract(upSize), 0.0F, 1.0F, faceNormal, red, green, blue, alpha);
      }
   }

   private static void texturedPivotedHand(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 pivot,
      Vec3 axisA,
      Vec3 axisB,
      float angle,
      float canvasHeight,
      float canvasWidth,
      float pivotV,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(canvasHeight <= 0.001F) && !(canvasWidth <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 direction = safeDirection(baseA.scale((double)Mth.cos(angle)).add(baseB.scale((double)Mth.sin(angle))));
         Vec3 tangent = safeDirection(baseA.scale((double)(-Mth.sin(angle))).add(baseB.scale((double)Mth.cos(angle))));
         Vec3 faceNormal = safeDirection(tangent.cross(direction));
         float clampedPivot = Mth.clamp(pivotV, 0.0F, 1.0F);
         Vec3 top = pivot.add(direction.scale((double)(canvasHeight * clampedPivot)));
         Vec3 bottom = pivot.subtract(direction.scale((double)(canvasHeight * (1.0F - clampedPivot))));
         Vec3 side = tangent.scale((double)(canvasWidth * 0.5F));
         texturedVertex(pose, normalMatrix, consumer, top.subtract(side), 0.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, top.add(side), 1.0F, 0.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottom.add(side), 1.0F, 1.0F, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, bottom.subtract(side), 0.0F, 1.0F, faceNormal, red, green, blue, alpha);
      }
   }

   private static void texturedVertex(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 point,
      float u,
      float v,
      Vec3 faceNormal,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(normalMatrix, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static Vec3 safeDirection(Vec3 vector) {
      return vector.lengthSqr() < 1.0E-8 ? new Vec3(1.0, 0.0, 0.0) : vector.normalize();
   }

   private static float smoothStep(float value) {
      float clamped = Mth.clamp(value, 0.0F, 1.0F);
      return clamped * clamped * (3.0F - 2.0F * clamped);
   }

   private static float smootherStep(float value) {
      float clamped = Mth.clamp(value, 0.0F, 1.0F);
      return clamped * clamped * clamped * (clamped * (clamped * 6.0F - 15.0F) + 10.0F);
   }

   private static float easeOutCubic(float value) {
      float inverse = 1.0F - Mth.clamp(value, 0.0F, 1.0F);
      return 1.0F - inverse * inverse * inverse;
   }

   private static float easeOutBack(float value) {
      float shifted = Mth.clamp(value, 0.0F, 1.0F) - 1.0F;
      float overshoot = 1.35F;
      return 1.0F + (overshoot + 1.0F) * shifted * shifted * shifted + overshoot * shifted * shifted;
   }

   private static final class VfxRenderType extends RenderType {
      private VfxRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("VfxRenderType is a static RenderType factory");
      }

      private static RenderType createLayered(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, false, true, state);
      }

      private static RenderType createSeeThroughTranslucent(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(NO_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, false, true, state);
      }

      private static RenderType createSeeThroughGlow(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(ADDITIVE_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(NO_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 256, false, true, state);
      }
   }
}
