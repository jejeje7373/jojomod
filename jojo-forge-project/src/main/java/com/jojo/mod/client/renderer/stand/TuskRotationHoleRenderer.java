package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.animation.TuskAct1PalmAnchor;
import com.jojo.mod.client.renderer.TuskWormholeClippingVertexConsumer;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class TuskRotationHoleRenderer extends EntityRenderer<TuskRotationHoleEntity> {
   private static final ResourceLocation EMPTY = ResourceLocation.fromNamespaceAndPath("jojo", "textures/entity/empty.png");
   private static final ResourceLocation WHITE_PIXEL = ResourceLocation.fromNamespaceAndPath("jojo", "textures/effect/white_pixel.png");
   private static final int DISC_SEGMENTS = 40;
   private static final int RING_SEGMENTS = 52;
   private static final int VORTEX_SEGMENTS = 13;
   private static final float ACT3_X_HOLE_HORIZONTAL_SCALE = 4.0F;
   private static final float ACT3_X_VORTEX_RADIUS_SCALE = 0.75F;
   private static final float ACT3_X_VORTEX_PLANAR_SCALE = 0.65F;
   private static final float ACT3_X_VORTEX_OUTLINE_SCALE = 0.88F;
   private static final float ACT3_X_VORTEX_SPEED_SCALE = 2.35F;
   private static final int ACT3_X_GALAXY_ARM_COUNT = 6;
   private static final int ACT3_X_GALAXY_SUB_ARM_COUNT = 1;
   private static final int ACT3_X_GALAXY_SEGMENTS = 26;
   private static final float ACT3_X_GALAXY_RADIUS_SCALE = 1.02F;
   private static final float ACT3_X_GALAXY_CENTER_RADIUS_SCALE = 0.02F;
   private static final float ACT3_X_GALAXY_SURFACE_HEIGHT_SCALE = 0.98F;
   private static final float ACT3_X_GALAXY_DEPTH_SCALE = 1.18F;
   private static final float ACT3_X_GALAXY_TURNS = 1.9F;
   private static final float ACT3_X_GALAXY_BRANCH_PHASE = 0.18F;
   private static final Map<ResourceLocation, TuskRotationHoleRenderer.TextureSize> TEXTURE_SIZE_CACHE = new ConcurrentHashMap<>();
   private static final Map<ResourceLocation, TuskRotationHoleRenderer.SpritePixelData> SPRITE_PIXEL_CACHE = new ConcurrentHashMap<>();
   private static final double[] SUPPORT_BLOCK_PROBE_DEPTHS = new double[]{0.035, 0.1, 0.24, 0.48, 0.76, 1.05, 1.35};
   private static final double ACT3_ATTACHED_SURFACE_OFFSET = 0.026;
   private static final Map<TuskRotationHoleEntity, TuskRotationHoleRenderer.MaterialTexture> LAST_MOB_MATERIAL = Collections.synchronizedMap(
      new WeakHashMap<>()
   );
   private static final Map<TuskRotationHoleEntity, Integer> LAST_MOB_PIXEL_SCROLL = Collections.synchronizedMap(new WeakHashMap<>());
   private static final float[] NEUTRAL_LIGHT_CACHE = new float[256];
   private static ClientLevel neutralLightCacheLevel;
   private static long neutralLightCacheTick = -9223372036854775808L;

   public TuskRotationHoleRenderer(Context context) {
      super(context);
      this.shadowRadius = 0.0F;
   }

   public void render(TuskRotationHoleEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
      poseStack.pushPose();
      TuskRotationHoleRenderer.AttachmentRenderState attachment = resolveAttachmentRenderState(entity, partialTick);
      boolean act3Travel = entity.isAct3TravelHole();
      boolean act3HandEntry = entity.isAct3HandEntryHole();
      boolean act3HandExit = entity.isAct3HandExitHole();
      boolean smoothedSurfaceHole = act3Travel || act3HandExit;
      float age = (float)entity.tickCount + partialTick;
      float remaining = (float)entity.getVisualLifetime() - age;
      float appearProgress = Mth.clamp(age / (smoothedSurfaceHole ? 5.0F : 3.0F), 0.0F, 1.0F);
      float appear = smoothedSurfaceHole ? appearProgress * appearProgress * (3.0F - 2.0F * appearProgress) : appearProgress;
      boolean act4VCinematicHole = entity.isOriginVortex() && entity.isAct4VRushMarker();
      if (act4VCinematicHole) {
         float impactTick = (float)com.jojo.mod.stand.tusk.TuskCombatHandler.ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK;
         float openT = Mth.clamp((age - impactTick) / 10.0F, 0.0F, 1.0F);
         appear = openT * openT * (3.0F - 2.0F * openT);
      }

      float shrink;
      if (act4VCinematicHole) {
         float shrinkDuration = Math.max(1.0F, 20.0F);
         float collapse = Mth.clamp((age - (float)TuskRotationHoleEntity.ACT4_V_CINEMATIC_SHRINK_START) / shrinkDuration, 0.0F, 1.0F);
         collapse = collapse * collapse * (3.0F - 2.0F * collapse);
         shrink = 1.0F - collapse;
      } else {
         shrink = entity.isAct3Hole() ? 1.0F : Mth.clamp(remaining / 12.0F, 0.0F, 1.0F);
      }

      float collapseScale = entity.getCollapseScale(partialTick);
      float sizeScale = appear * shrink * collapseScale;
      float appearAlpha = act4VCinematicHole
         ? Mth.clamp((age - (float)com.jojo.mod.stand.tusk.TuskCombatHandler.ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK) / 2.5F, 0.0F, 1.0F)
         : Mth.clamp(age / 2.0F, 0.0F, 1.0F);
      float alpha = appearAlpha * Mth.clamp(remaining / 5.0F, 0.0F, 1.0F);
      if (!entity.isOriginVortex() && !entity.isAct3Hole()) {
         renderPersistentTrail(entity, partialTick, poseStack.last().pose(), poseStack.last().normal(), buffers, packedLight, alpha);
      }

      Vec3 renderedHolePosition = entity.getPosition(partialTick);
      if (attachment != null) {
         Vec3 correction = attachment.position().subtract(renderedHolePosition);
         poseStack.translate(correction.x, correction.y, correction.z);
      } else if (smoothedSurfaceHole) {
         Vec3 correction = entity.getSmoothedAct3RenderPosition(partialTick).subtract(renderedHolePosition);
         poseStack.translate(correction.x, correction.y, correction.z);
      }

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normalMatrix = poseStack.last().normal();
      if (sizeScale > 0.001F) {
         Vec3 normal = safeDirection(
            attachment == null ? (smoothedSurfaceHole ? entity.getSmoothedAct3SurfaceNormal(partialTick) : entity.getSurfaceNormal()) : attachment.normal(),
            new Vec3(0.0, 1.0, 0.0)
         );
         Vec3 travel = entity.getTravelDirection();
         Vec3 forward = travel.subtract(normal.scale(travel.dot(normal)));
         boolean moving = forward.lengthSqr() > 1.0E-8;
         forward = moving ? forward.normalize() : fallbackTangent(normal);
         Vec3 right = safeDirection(forward.cross(normal), fallbackTangent(normal));
         forward = safeDirection(normal.cross(right), forward);
         TuskRotationHoleRenderer.SurfaceBasis basis = new TuskRotationHoleRenderer.SurfaceBasis(right, forward, normal);
         boolean act2Origin = entity.isOriginVortex();
         boolean act4VCinematic = act2Origin && entity.isAct4VRushMarker();
         boolean act3Head = entity.isAct3HeadHole();
         boolean mobVortex = entity.isAttachedToTarget() || entity.isCollapsing();
         float baseCoreRadius;
         float baseOuterRadius;
         float baseLift;
         float baseRingThickness;
         float horizontalScale;
         float vortexRadiusScale;
         float vortexPlanarScale;
         float vortexOutlineScale;
         float effectAge;
         int strands;
         int fragmentCount;
         if (act4VCinematic) {
            baseCoreRadius = 0.44F;
            baseOuterRadius = 1.18F;
            baseLift = 0.3F;
            baseRingThickness = 0.09F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age * 1.35F;
            strands = 20;
            fragmentCount = 42;
         } else if (act3HandExit) {
            baseCoreRadius = 0.14F;
            baseOuterRadius = 0.23F;
            baseLift = 0.115F;
            baseRingThickness = 0.028F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age * 1.55F;
            strands = 8;
            fragmentCount = 12;
         } else if (act3HandEntry) {
            baseCoreRadius = 0.135F;
            baseOuterRadius = 0.22F;
            baseLift = 0.09F;
            baseRingThickness = 0.024F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age * 1.55F;
            strands = 7;
            fragmentCount = 10;
         } else if (act3Travel) {
            baseCoreRadius = 0.145F;
            baseOuterRadius = 0.385F;
            baseLift = 0.175F;
            baseRingThickness = 0.04F;
            horizontalScale = 4.0F;
            vortexRadiusScale = 0.75F;
            vortexPlanarScale = 0.65F;
            vortexOutlineScale = 0.88F;
            effectAge = age * 2.35F;
            strands = 16;
            fragmentCount = 28;
         } else if (act3Head) {
            baseCoreRadius = 0.105F;
            baseOuterRadius = 0.255F;
            baseLift = 0.125F;
            baseRingThickness = 0.032F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age;
            strands = 9;
            fragmentCount = 14;
         } else if (act2Origin) {
            baseCoreRadius = 0.145F;
            baseOuterRadius = 0.385F;
            baseLift = 0.175F;
            baseRingThickness = 0.04F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age;
            strands = 8;
            fragmentCount = 17;
         } else if (mobVortex) {
            baseCoreRadius = 0.105F;
            baseOuterRadius = 0.255F;
            baseLift = 0.125F;
            baseRingThickness = 0.032F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age;
            strands = 9;
            fragmentCount = 14;
         } else {
            baseCoreRadius = 0.092F;
            baseOuterRadius = 0.225F;
            baseLift = 0.105F;
            baseRingThickness = 0.025F;
            horizontalScale = 1.0F;
            vortexRadiusScale = 1.0F;
            vortexPlanarScale = 1.0F;
            vortexOutlineScale = 1.0F;
            effectAge = age;
            strands = 5;
            fragmentCount = 8;
         }

         float coreRadius = baseCoreRadius * horizontalScale * sizeScale;
         float lengthScale = !act2Origin && !act3Travel && moving && !mobVortex ? 1.16F : 1.0F;
         float outerRadius = baseOuterRadius * horizontalScale * sizeScale;
         float vortexOuterRadius = outerRadius * vortexRadiusScale * vortexPlanarScale;
         float vortexCoreRadius = coreRadius * vortexPlanarScale;
         float ringOuterRadius = vortexOuterRadius * vortexOutlineScale;
         float ringThickness = baseRingThickness * sizeScale * vortexPlanarScale * vortexOutlineScale;
         float lift = baseLift * sizeScale;
         float fixedCorePhase = (float)entity.getId() * 0.618034F;
         TuskRotationHoleRenderer.MaterialTexture material = resolveCurrentMaterial(entity);
         VertexConsumer materialConsumer = buffers.getBuffer(materialRenderType(material));
         VertexConsumer exactMaterialPixelConsumer = buffers.getBuffer(RenderType.entityTranslucent(WHITE_PIXEL));
         int animatedPixelScroll = Mth.floor(effectAge * 0.5F);
         int pixelScroll;
         if (entity.isCollapsing()) {
            pixelScroll = LAST_MOB_PIXEL_SCROLL.getOrDefault(entity, animatedPixelScroll);
         } else {
            pixelScroll = animatedPixelScroll;
            if (entity.isAttachedToTarget()) {
               LAST_MOB_PIXEL_SCROLL.put(entity, animatedPixelScroll);
            }
         }

         renderTexturedMaterialRing(
            pose,
            normalMatrix,
            materialConsumer,
            exactMaterialPixelConsumer,
            basis,
            ringOuterRadius,
            ringOuterRadius * lengthScale,
            ringThickness,
            fixedCorePhase,
            material,
            pixelScroll,
            packedLight,
            mobVortex ? alpha : 0.9F * alpha,
            0.005F
         );
         renderTexturedVortex(
            pose,
            normalMatrix,
            materialConsumer,
            exactMaterialPixelConsumer,
            basis,
            entity.getId(),
            effectAge,
            vortexOuterRadius,
            vortexOuterRadius * lengthScale,
            vortexCoreRadius,
            lift,
            strands,
            sizeScale,
            mobVortex || act3Travel || act3HandExit || act3HandEntry,
            material,
            pixelScroll,
            packedLight,
            mobVortex ? 1.0F : alpha
         );
         renderStableBlackCore(pose, buffers.getBuffer(RenderType.debugQuads()), basis, coreRadius, coreRadius * lengthScale, fixedCorePhase, alpha);
         if (act3Travel) {
            renderAct3GalaxyInflow(
               pose,
               normalMatrix,
               materialConsumer,
               exactMaterialPixelConsumer,
               basis,
               entity.getId(),
               effectAge,
               coreRadius,
               coreRadius * lengthScale,
               lift,
               strands,
               material,
               pixelScroll,
               packedLight,
               alpha
            );
         }

         renderTexturedFragments(
            pose,
            normalMatrix,
            buffers.getBuffer(materialRenderType(material)),
            exactMaterialPixelConsumer,
            basis,
            entity.getId(),
            effectAge,
            outerRadius,
            fragmentCount,
            mobVortex,
            material,
            pixelScroll,
            packedLight,
            sizeScale,
            alpha
         );
         if (act3HandExit && entity.isAct3HandReleased() && !entity.isCollapsing()) {
            renderAct3EmergingHand(entity, partialTick, poseStack, buffers, packedLight, basis);
         }
      }

      poseStack.popPose();
      super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
   }

   private static void renderAct3EmergingHand(
      TuskRotationHoleEntity hole,
      float partialTick,
      PoseStack poseStack,
      MultiBufferSource buffers,
      int packedLight,
      TuskRotationHoleRenderer.SurfaceBasis basis
   ) {
      if (!(hole.getOwnerLivingEntity() instanceof AbstractClientPlayer player) || player.isInvisible()) {
         return;
      }

      if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer playerRenderer) {
         PlayerModel model = (PlayerModel)playerRenderer.getModel();
         ModelPart arm = hole.isFiringRight() ? model.rightArm : model.leftArm;
         ModelPart sleeve = hole.isFiringRight() ? model.rightSleeve : model.leftSleeve;
         TuskRotationHoleRenderer.ModelPartState armState = TuskRotationHoleRenderer.ModelPartState.capture(arm);
         TuskRotationHoleRenderer.ModelPartState sleeveState = TuskRotationHoleRenderer.ModelPartState.capture(sleeve);
         float progress = hole.getAct3HandReleaseProgress(partialTick);
         progress = progress * progress * (3.0F - 2.0F * progress);
         float buriedOffset = Mth.lerp(progress, -0.72F, -0.25F);
         boolean slim = "slim".equals(player.getModelName());
         float horizontalCenterPixels = hole.isFiringRight() ? (slim ? 0.5F : 1.0F) : (slim ? -0.5F : -1.0F);
         poseStack.pushPose();
         poseStack.translate(
            basis.normal().x * (double)buriedOffset, basis.normal().y * (double)buriedOffset, basis.normal().z * (double)buriedOffset
         );
         poseStack.mulPose(surfaceArmOrientation(basis));
         poseStack.translate(horizontalCenterPixels / 16.0F, 0.0F, 0.0F);

         try {
            resetDetachedArmPart(arm);
            resetDetachedArmPart(sleeve);
            VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
            VertexConsumer clippedSkin = new TuskWormholeClippingVertexConsumer(skin, Vec3.ZERO, basis.normal(), 0.205);
            arm.render(poseStack, clippedSkin, packedLight, OverlayTexture.NO_OVERLAY);
            sleeve.render(poseStack, clippedSkin, packedLight, OverlayTexture.NO_OVERLAY);
         } finally {
            armState.restore(arm);
            sleeveState.restore(sleeve);
            poseStack.popPose();
         }

         return;
      }
   }

   private static Quaternionf surfaceArmOrientation(TuskRotationHoleRenderer.SurfaceBasis basis) {
      Vec3 up = safeDirection(basis.normal(), new Vec3(0.0, 1.0, 0.0));
      return new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float)up.x, (float)up.y, (float)up.z);
   }

   private static void resetDetachedArmPart(ModelPart part) {
      part.x = 0.0F;
      part.y = 0.0F;
      part.z = 0.0F;
      part.xRot = 0.0F;
      part.yRot = 0.0F;
      part.zRot = 0.0F;
      part.visible = true;
   }

   private static void renderPersistentTrail(
      TuskRotationHoleEntity entity, float partialTick, Matrix4f pose, Matrix3f normalMatrix, MultiBufferSource buffers, int packedLight, float globalAlpha
   ) {
      List<TuskRotationHoleEntity.TrailSample> samples = new ArrayList<>(entity.getClientTrailSamples());
      if (samples.size() >= 2) {
         Vec3 renderOrigin = entity.getPosition(partialTick);

         for (int i = 1; i < samples.size(); i++) {
            TuskRotationHoleEntity.TrailSample previous = samples.get(i - 1);
            TuskRotationHoleEntity.TrailSample current = samples.get(i);
            Vec3 segment = current.position().subtract(previous.position());
            double length = segment.length();
            if (!(length <= 0.005) && !(length > 1.5)) {
               float trailAge = (float)(entity.tickCount - current.tick()) + partialTick;
               float trailAlpha = Mth.clamp(1.0F - trailAge / 126.0F, 0.0F, 1.0F) * globalAlpha;
               if (!(trailAlpha <= 0.001F)) {
                  Vec3 tangent = segment.scale(1.0 / length);
                  Vec3 normalA = safeDirection(previous.normal(), new Vec3(0.0, 1.0, 0.0));
                  Vec3 normalB = safeDirection(current.normal(), normalA);
                  Vec3 sideA = safeDirection(tangent.cross(normalA), fallbackTangent(normalA));
                  Vec3 sideB = safeDirection(tangent.cross(normalB), sideA);
                  float noise = 0.5F + 0.5F * Mth.sin((float)i * 2.17F + (float)entity.getId() * 0.31F);
                  float widthA = 0.04F + noise * 0.02F;
                  float widthB = 0.04F + (1.0F - noise) * 0.023F;
                  Vec3 aCenter = previous.position().add(normalA.scale(0.014)).subtract(renderOrigin);
                  Vec3 bCenter = current.position().add(normalB.scale(0.014)).subtract(renderOrigin);
                  Vec3 a = aCenter.add(sideA.scale((double)widthA));
                  Vec3 b = bCenter.add(sideB.scale((double)widthB));
                  Vec3 c = bCenter.subtract(sideB.scale((double)widthB));
                  Vec3 d = aCenter.subtract(sideA.scale((double)widthA));
                  colorQuad(pose, buffers.getBuffer(RenderType.debugQuads()), a, b, c, d, 0.004F, 0.003F, 0.005F, 0.97F * trailAlpha);
                  if ((i & 1) == 0 || i == samples.size() - 1) {
                     TuskRotationHoleRenderer.MaterialTexture material = resolveTrailMaterial(entity, current);
                     VertexConsumer materialConsumer = buffers.getBuffer(materialRenderType(material));
                     renderTexturedTrailFragments(
                        pose,
                        normalMatrix,
                        materialConsumer,
                        buffers.getBuffer(RenderType.entityTranslucent(WHITE_PIXEL)),
                        renderOrigin,
                        previous,
                        current,
                        tangent,
                        sideB,
                        normalB,
                        i,
                        entity.getId(),
                        material,
                        packedLight,
                        trailAlpha
                     );
                  }
               }
            }
         }
      }
   }

   private static void renderTexturedTrailFragments(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      Vec3 renderOrigin,
      TuskRotationHoleEntity.TrailSample previous,
      TuskRotationHoleEntity.TrailSample current,
      Vec3 tangent,
      Vec3 side,
      Vec3 normal,
      int segmentIndex,
      int entityId,
      TuskRotationHoleRenderer.MaterialTexture material,
      int packedLight,
      float alpha
   ) {
      for (int edge = -1; edge <= 1; edge += 2) {
         float hash = hash01(entityId, segmentIndex * 17 + edge * 5);
         float along = 0.18F + hash * 0.66F;
         Vec3 centerWorld = previous.position().lerp(current.position(), (double)along);
         float outward = 0.072F + hash * 0.05F;
         centerWorld = centerWorld.add(side.scale((double)((float)edge * outward))).add(normal.scale(0.018 + (double)hash * 0.018));
         float halfAlong = 0.015F + hash * 0.03F;
         float halfAcross = 0.011F + hash01(entityId + edge, segmentIndex * 31) * 0.025F;
         Vec3 center = centerWorld.subtract(renderOrigin);
         Vec3 a = center.add(tangent.scale((double)halfAlong)).add(side.scale((double)halfAcross));
         Vec3 b = center.add(tangent.scale((double)halfAlong)).subtract(side.scale((double)halfAcross));
         Vec3 c = center.subtract(tangent.scale((double)(halfAlong * 0.75F))).subtract(side.scale((double)(halfAcross * 0.45F)));
         Vec3 d = center.subtract(tangent.scale((double)halfAlong)).add(side.scale((double)(halfAcross * 0.6F)));
         int pixelU = segmentIndex + edge * 3;
         int pixelV = entityId + segmentIndex * 2;
         float fragmentAlpha = (0.68F + hash * 0.28F) * alpha;
         if (!renderExactMaterialPixelQuad(
            pose, normalMatrix, exactMaterialPixelConsumer, a, b, c, d, material, pixelU, pixelV, pixelU + 1, pixelV + 1, normal, packedLight, fragmentAlpha
         )) {
            texturedQuad(pose, normalMatrix, consumer, a, b, c, d, material, pixelU, pixelV, pixelU + 1, pixelV + 1, normal, packedLight, fragmentAlpha);
         }
      }
   }

   private static void renderStableBlackCore(
      Matrix4f pose, VertexConsumer consumer, TuskRotationHoleRenderer.SurfaceBasis basis, float radiusX, float radiusY, float fixedPhase, float alpha
   ) {
      renderBlackDisc(pose, consumer, basis, radiusX * 1.22F, radiusY * 1.22F, fixedPhase, 0.035F, 0.031F, 0.029F, 0.99F * alpha, 0.009F);
      renderBlackDisc(pose, consumer, basis, radiusX, radiusY, fixedPhase, 0.001F, 0.001F, 0.002F, alpha, 0.012F);
   }

   private static void renderAct3GalaxyInflow(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      int entityId,
      float age,
      float coreRadiusX,
      float coreRadiusY,
      float maxLift,
      int sourceStrandCount,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float alpha
   ) {
      float outerRadiusX = coreRadiusX * 1.02F;
      float outerRadiusY = coreRadiusY * 1.02F;
      float centerRadiusX = Math.max(coreRadiusX * 0.02F, 0.006F);
      float centerRadiusY = Math.max(coreRadiusY * 0.02F, 0.006F);
      float surfaceHeight = maxLift * 0.98F;
      float sinkDepth = maxLift * 1.18F;

      for (int arm = 0; arm < 6; arm++) {
         float armRandom = hash01(entityId + 23, arm * 53 + 11);
         float armBasePhase = 6.2831855F * (float)arm / 6.0F + armRandom * 0.42F + age * (0.09F + armRandom * 0.028F);
         float armTurns = 6.2831855F * (1.9F + armRandom * 0.4F);

         for (int subArm = 0; subArm < 1; subArm++) {
            float branchOffset = ((float)subArm - 0.0F) * 0.18F;
            float branchRandom = hash01(entityId + subArm * 17, arm * 71 + 29);
            float startWidth = 0.0045F + armRandom * 0.004F + branchRandom * 0.002F;
            renderAct3GalaxyArm(
               pose,
               normalMatrix,
               consumer,
               exactMaterialPixelConsumer,
               basis,
               entityId,
               arm,
               subArm,
               armBasePhase + branchOffset,
               armTurns,
               outerRadiusX,
               outerRadiusY,
               centerRadiusX,
               centerRadiusY,
               surfaceHeight,
               sinkDepth,
               startWidth,
               sourceStrandCount,
               material,
               pixelScroll,
               packedLight,
               alpha,
               branchRandom
            );
         }
      }
   }

   private static void renderAct3GalaxyArm(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      int entityId,
      int armIndex,
      int subArmIndex,
      float basePhase,
      float turns,
      float outerRadiusX,
      float outerRadiusY,
      float centerRadiusX,
      float centerRadiusY,
      float surfaceHeight,
      float sinkDepth,
      float startWidth,
      int sourceStrandCount,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float alpha,
      float random
   ) {
      for (int segment = 0; segment < 26; segment++) {
         float t0 = (float)segment / 26.0F;
         float t1 = (float)(segment + 1) / 26.0F;
         TuskRotationHoleRenderer.GalaxyPoint p0 = galaxyPoint(
            basis, basePhase, turns, t0, outerRadiusX, outerRadiusY, centerRadiusX, centerRadiusY, surfaceHeight, sinkDepth, random
         );
         TuskRotationHoleRenderer.GalaxyPoint p1 = galaxyPoint(
            basis, basePhase, turns, t1, outerRadiusX, outerRadiusY, centerRadiusX, centerRadiusY, surfaceHeight, sinkDepth, random
         );
         float width0 = startWidth * (0.36F + (1.0F - t0) * 0.78F);
         float width1 = startWidth * (0.36F + (1.0F - t1) * 0.78F);
         Vec3 a = p0.center().add(p0.radial().scale((double)width0));
         Vec3 b = p1.center().add(p1.radial().scale((double)width1));
         Vec3 c = p1.center().subtract(p1.radial().scale((double)width1));
         Vec3 d = p0.center().subtract(p0.radial().scale((double)width0));
         int innerLineIndex = armIndex * 1 + subArmIndex;
         int innerLineCount = 6;
         int sourceStrand = Mth.clamp(
            Mth.floor(((float)innerLineIndex + 0.5F) * (float)Math.max(1, sourceStrandCount) / (float)innerLineCount), 0, Math.max(0, sourceStrandCount - 1)
         );
         int sourceSegment = Mth.clamp(Mth.floor(t0 * 13.0F), 0, 12);
         renderVortexMaterialSegment(
            pose,
            normalMatrix,
            consumer,
            exactMaterialPixelConsumer,
            a,
            b,
            c,
            d,
            basis.normal(),
            entityId,
            sourceStrand,
            sourceSegment,
            (float)sourceSegment / 13.0F,
            true,
            material,
            pixelScroll,
            packedLight,
            alpha
         );
      }
   }

   private static TuskRotationHoleRenderer.GalaxyPoint galaxyPoint(
      TuskRotationHoleRenderer.SurfaceBasis basis,
      float basePhase,
      float turns,
      float progress,
      float outerRadiusX,
      float outerRadiusY,
      float centerRadiusX,
      float centerRadiusY,
      float surfaceHeight,
      float sinkDepth,
      float random
   ) {
      float eased = progress * progress * (3.0F - 2.0F * progress);
      float contraction = (float)Math.pow((double)(1.0F - eased), 1.850000023841858);
      float angle = basePhase + turns * progress;
      float radiusX = centerRadiusX + (outerRadiusX - centerRadiusX) * contraction;
      float radiusY = centerRadiusY + (outerRadiusY - centerRadiusY) * contraction;
      float wobble = 1.0F + Mth.sin(angle * 2.4F + random * 5.3F) * 0.035F;
      float x = Mth.cos(angle) * radiusX * wobble;
      float y = Mth.sin(angle) * radiusY * wobble;
      float startHeight = surfaceHeight * (0.9F + 0.1F * Mth.sin(basePhase + progress * 1.8F));
      float sink = (float)Math.pow((double)eased, 1.350000023841858);
      float z = Mth.lerp(sink, startHeight, -sinkDepth * (0.94F + random * 0.06F));
      Vec3 center = basis.point(x, y, z);
      Vec3 radial = safeDirection(
         basis.right().scale((double)Mth.cos(angle)).add(basis.forward().scale((double)Mth.sin(angle))), basis.right()
      );
      return new TuskRotationHoleRenderer.GalaxyPoint(center, radial);
   }

   private static void renderTexturedVortex(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      int entityId,
      float age,
      float outerRadiusX,
      float outerRadiusY,
      float coreRadius,
      float lift,
      int strandCount,
      float sizeScale,
      boolean fullyVisible,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float alpha
   ) {
      for (int strand = 0; strand < strandCount; strand++) {
         float random = hash01(entityId, strand * 43 + 7);
         float direction = (strand & 1) == 0 ? 1.0F : -1.0F;
         float basePhase = 6.2831855F * (float)strand / (float)strandCount + random * 0.72F + direction * age * (0.065F + random * 0.035F);
         float turns = 6.2831855F * (0.74F + random * 0.56F);
         float strandLength = 0.7F + random * 0.3F;
         float startWidth = (0.016F + random * 0.025F) * sizeScale;

         for (int segment = 0; segment < 13; segment++) {
            float t0 = strandLength * (float)segment / 13.0F;
            float t1 = strandLength * (float)(segment + 1) / 13.0F;
            TuskRotationHoleRenderer.VortexPoint p0 = vortexPoint(basis, basePhase, turns, direction, t0, outerRadiusX, outerRadiusY, coreRadius, lift, random);
            TuskRotationHoleRenderer.VortexPoint p1 = vortexPoint(basis, basePhase, turns, direction, t1, outerRadiusX, outerRadiusY, coreRadius, lift, random);
            float width0 = startWidth * (0.35F + (1.0F - t0) * 0.9F);
            float width1 = startWidth * (0.35F + (1.0F - t1) * 0.9F);
            Vec3 a = p0.center().add(p0.radial().scale((double)width0));
            Vec3 b = p1.center().add(p1.radial().scale((double)width1));
            Vec3 c = p1.center().subtract(p1.radial().scale((double)width1));
            Vec3 d = p0.center().subtract(p0.radial().scale((double)width0));
            renderVortexMaterialSegment(
               pose,
               normalMatrix,
               consumer,
               exactMaterialPixelConsumer,
               a,
               b,
               c,
               d,
               basis.normal(),
               entityId,
               strand,
               segment,
               t0,
               fullyVisible,
               material,
               pixelScroll,
               packedLight,
               alpha
            );
         }
      }
   }

   private static TuskRotationHoleRenderer.VortexPoint vortexPoint(
      TuskRotationHoleRenderer.SurfaceBasis basis,
      float basePhase,
      float turns,
      float direction,
      float progress,
      float outerRadiusX,
      float outerRadiusY,
      float coreRadius,
      float lift,
      float random
   ) {
      float angle = basePhase + direction * turns * progress;
      float contraction = 1.0F - progress * (0.6F + random * 0.16F);
      float radiusX = Mth.lerp(1.0F - contraction, outerRadiusX, coreRadius * 1.1F);
      float radiusY = Mth.lerp(1.0F - contraction, outerRadiusY, coreRadius * 1.1F);
      float wobble = 1.0F + Mth.sin(angle * 3.0F + random * 5.0F) * 0.055F;
      float x = Mth.cos(angle) * radiusX * wobble;
      float y = Mth.sin(angle) * radiusY * wobble;
      float z = Mth.sin(3.1415927F * progress) * lift * (0.56F + random * 0.64F) + 0.01F;
      Vec3 center = basis.point(x, y, z);
      Vec3 radial = safeDirection(
         basis.right().scale((double)Mth.cos(angle)).add(basis.forward().scale((double)Mth.sin(angle))), basis.right()
      );
      return new TuskRotationHoleRenderer.VortexPoint(center, radial);
   }

   private static void renderVortexMaterialSegment(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      Vec3 a,
      Vec3 b,
      Vec3 c,
      Vec3 d,
      Vec3 faceNormal,
      int entityId,
      int strandIndex,
      int segmentIndex,
      float progress,
      boolean fullyVisible,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float alpha
   ) {
      int pixelU = pixelScroll + strandIndex * 3 + segmentIndex;
      int pixelV = entityId + strandIndex * 5 + segmentIndex / 2;
      float segmentAlpha = fullyVisible ? alpha : alpha * (0.56F + 0.44F * Mth.sin(3.1415927F * progress));
      if (!renderExactMaterialPixelQuad(
         pose, normalMatrix, exactMaterialPixelConsumer, a, b, c, d, material, pixelU, pixelV, pixelU + 1, pixelV + 1, faceNormal, packedLight, segmentAlpha
      )) {
         texturedQuad(pose, normalMatrix, consumer, a, b, c, d, material, pixelU, pixelV, pixelU + 1, pixelV + 1, faceNormal, packedLight, segmentAlpha);
      }
   }

   private static void renderTexturedMaterialRing(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      float radiusX,
      float radiusY,
      float thickness,
      float phase,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float alpha,
      float normalOffset
   ) {
      int phaseOffset = Mth.floor(phase * 3.0F);

      for (int i = 0; i < 52; i++) {
         if (Math.floorMod(i + phaseOffset, 9) >= 2) {
            float angle0 = 6.2831855F * (float)i / 52.0F;
            float angle1 = 6.2831855F * (float)(i + 1) / 52.0F;
            float wobble0 = 1.0F + Mth.sin(angle0 * 5.0F + phase) * 0.055F;
            float wobble1 = 1.0F + Mth.sin(angle1 * 5.0F + phase) * 0.055F;
            Vec3 outer0 = basis.point(
               Mth.cos(angle0) * (radiusX + thickness) * wobble0, Mth.sin(angle0) * (radiusY + thickness) * wobble0, normalOffset
            );
            Vec3 outer1 = basis.point(
               Mth.cos(angle1) * (radiusX + thickness) * wobble1, Mth.sin(angle1) * (radiusY + thickness) * wobble1, normalOffset
            );
            Vec3 inner1 = basis.point(
               Mth.cos(angle1) * (radiusX - thickness) * wobble1, Mth.sin(angle1) * (radiusY - thickness) * wobble1, normalOffset
            );
            Vec3 inner0 = basis.point(
               Mth.cos(angle0) * (radiusX - thickness) * wobble0, Mth.sin(angle0) * (radiusY - thickness) * wobble0, normalOffset
            );
            int pixelU = pixelScroll + i;
            int pixelV = phaseOffset + i / 3;
            if (!renderExactMaterialPixelQuad(
               pose,
               normalMatrix,
               exactMaterialPixelConsumer,
               outer0,
               outer1,
               inner1,
               inner0,
               material,
               pixelU,
               pixelV,
               pixelU + 1,
               pixelV + 1,
               basis.normal(),
               packedLight,
               alpha
            )) {
               texturedQuad(
                  pose,
                  normalMatrix,
                  consumer,
                  outer0,
                  outer1,
                  inner1,
                  inner0,
                  material,
                  pixelU,
                  pixelV,
                  pixelU + 1,
                  pixelV + 1,
                  basis.normal(),
                  packedLight,
                  alpha
               );
            }
         }
      }
   }

   private static void renderBlackDisc(
      Matrix4f pose,
      VertexConsumer consumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      float radiusX,
      float radiusY,
      float phase,
      float red,
      float green,
      float blue,
      float alpha,
      float normalOffset
   ) {
      Vec3 center = basis.point(0.0F, 0.0F, normalOffset);

      for (int i = 0; i < 40; i++) {
         float angle0 = 6.2831855F * (float)i / 40.0F;
         float angle1 = 6.2831855F * (float)(i + 1) / 40.0F;
         Vec3 edge0 = fixedIrregularPoint(basis, angle0, radiusX, radiusY, phase, normalOffset);
         Vec3 edge1 = fixedIrregularPoint(basis, angle1, radiusX, radiusY, phase, normalOffset);
         colorQuad(pose, consumer, center, edge0, edge1, center, red, green, blue, alpha);
      }
   }

   private static Vec3 fixedIrregularPoint(
      TuskRotationHoleRenderer.SurfaceBasis basis, float angle, float radiusX, float radiusY, float phase, float normalOffset
   ) {
      float irregularity = 1.0F + Mth.sin(angle * 4.0F + phase) * 0.028F + Mth.sin(angle * 9.0F - phase * 0.41F) * 0.015F;
      return basis.point(Mth.cos(angle) * radiusX * irregularity, Mth.sin(angle) * radiusY * irregularity, normalOffset);
   }

   private static void renderTexturedFragments(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      VertexConsumer exactMaterialPixelConsumer,
      TuskRotationHoleRenderer.SurfaceBasis basis,
      int entityId,
      float age,
      float outerRadius,
      int count,
      boolean fullyVisible,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelScroll,
      int packedLight,
      float sizeScale,
      float alpha
   ) {
      for (int i = 0; i < count; i++) {
         float random = hash01(entityId, i * 61 + 19);
         float angle = (float)i * 2.3999631F + age * (0.025F + random * 0.035F) + random;
         float radius = outerRadius * (0.84F + random * 0.55F);
         float centerX = Mth.cos(angle) * radius;
         float centerY = Mth.sin(angle) * radius;
         float height = (0.018F + Mth.sin(age * 0.16F + (float)i) * 0.012F + random * 0.055F) * sizeScale;
         float halfX = (0.01F + random * 0.027F) * sizeScale;
         float halfY = (0.008F + hash01(entityId + 11, i * 37) * 0.022F) * sizeScale;
         Vec3 center = basis.point(centerX, centerY, height);
         Vec3 a = center.add(basis.right().scale((double)halfX)).add(basis.forward().scale((double)halfY));
         Vec3 b = center.subtract(basis.right().scale((double)halfX)).add(basis.forward().scale((double)(halfY * 0.55F)));
         Vec3 c = center.subtract(basis.right().scale((double)(halfX * 0.65F))).subtract(basis.forward().scale((double)halfY));
         Vec3 d = center.add(basis.right().scale((double)(halfX * 0.5F))).subtract(basis.forward().scale((double)(halfY * 0.7F)));
         int pixelU = pixelScroll + i * 2;
         int pixelV = entityId + i * 3;
         float fragmentAlpha = fullyVisible ? alpha : (0.58F + random * 0.38F) * alpha;
         if (!renderExactMaterialPixelQuad(
            pose, normalMatrix, exactMaterialPixelConsumer, a, b, c, d, material, pixelU, pixelV, pixelU, pixelV, basis.normal(), packedLight, fragmentAlpha
         )) {
            texturedQuad(pose, normalMatrix, consumer, a, b, c, d, material, pixelU, pixelV, pixelU, pixelV, basis.normal(), packedLight, fragmentAlpha);
         }
      }
   }

   private static TuskRotationHoleRenderer.MaterialTexture resolveCurrentMaterial(TuskRotationHoleEntity hole) {
      LivingEntity target = hole.getTargetLivingEntity();
      if (hole.isCollapsing()) {
         TuskRotationHoleRenderer.MaterialTexture frozen = LAST_MOB_MATERIAL.get(hole);
         if (frozen != null) {
            return frozen;
         }

         if (target != null) {
            frozen = resolveMobMaterial(target, hole.getAttachmentLocalOffset());
            LAST_MOB_MATERIAL.put(hole, frozen);
            return frozen;
         }
      }

      if (hole.isAttachedToTarget() && target != null) {
         TuskRotationHoleRenderer.MaterialTexture material = resolveMobMaterial(target, hole.getAttachmentLocalOffset());
         LAST_MOB_MATERIAL.put(hole, material);
         return material;
      } else {
         Vec3 normal = safeDirection(hole.getSurfaceNormal(), new Vec3(0.0, 1.0, 0.0));
         BlockPos support = resolveSupportBlock(hole.level(), hole.position(), normal);
         return resolveBlockMaterial(hole.level(), support, normal, hole.position());
      }
   }

   private static TuskRotationHoleRenderer.AttachmentRenderState resolveAttachmentRenderState(TuskRotationHoleEntity hole, float partialTick) {
      if (hole.isAttachedToTarget() && !hole.isCollapsing()) {
         LivingEntity target = hole.getTargetLivingEntity();
         if (target == null) {
            return null;
         } else {
            if (target instanceof AbstractClientPlayer clientPlayer) {
               if (hole.isAct3HandEntryHole()) {
                  TuskAct1PalmAnchor.ArmMidpoint midpoint = TuskAct1PalmAnchor.getFreshArmMidpoint(clientPlayer, hole.isFiringRight());
                  if (midpoint != null) {
                     return new TuskRotationHoleRenderer.AttachmentRenderState(midpoint.position(), midpoint.normal());
                  }
               }

               if (hole.isAct3HeadHole()) {
                  TuskAct1PalmAnchor.Palms palms = TuskAct1PalmAnchor.getFresh(clientPlayer);
                  if (palms != null) {
                     Vec3 surfacePosition = hole.isFiringRight() ? palms.rightHead() : palms.leftHead();
                     Vec3 surfaceNormal = safeDirection(hole.isFiringRight() ? palms.rightHeadNormal() : palms.leftHeadNormal(), hole.getSurfaceNormal());
                     return new TuskRotationHoleRenderer.AttachmentRenderState(surfacePosition.add(surfaceNormal.scale(0.026)), surfaceNormal);
                  }
               }
            }

            float bodyYaw = Mth.rotLerp(Mth.clamp(partialTick, 0.0F, 1.0F), target.yBodyRotO, target.yBodyRot);
            Vec3 targetPosition = target.getPosition(partialTick);
            Vec3 position = targetPosition.add(targetLocalToWorld(hole.getAttachmentLocalOffset(), bodyYaw));
            Vec3 normal = safeDirection(targetLocalToWorld(hole.getAttachmentLocalNormal(), bodyYaw), hole.getSurfaceNormal());
            return new TuskRotationHoleRenderer.AttachmentRenderState(position, normal);
         }
      } else {
         return null;
      }
   }

   private static Vec3 targetLocalToWorld(Vec3 localVector, float bodyYawDegrees) {
      double yaw = Math.toRadians((double)bodyYawDegrees);
      double cosine = Math.cos(yaw);
      double sine = Math.sin(yaw);
      Vec3 right = new Vec3(cosine, 0.0, sine);
      Vec3 forward = new Vec3(-sine, 0.0, cosine);
      return right.scale(localVector.x).add(0.0, localVector.y, 0.0).add(forward.scale(localVector.z));
   }

   private static TuskRotationHoleRenderer.MaterialTexture resolveTrailMaterial(TuskRotationHoleEntity hole, TuskRotationHoleEntity.TrailSample sample) {
      if (sample.mobSurface() && hole.level().getEntity(sample.targetEntityId()) instanceof LivingEntity target) {
         Vec3 localOffset = sample.position().subtract(target.position());
         return resolveMobMaterial(target, localOffset);
      } else {
         return resolveBlockMaterial(hole.level(), sample.supportPos(), sample.normal(), sample.position());
      }
   }

   private static BlockPos resolveSupportBlock(Level level, Vec3 surfacePosition, Vec3 surfaceNormal) {
      Vec3 normal = safeDirection(surfaceNormal, new Vec3(0.0, 1.0, 0.0));
      BlockPos fallback = BlockPos.containing(surfacePosition.subtract(normal.scale(0.1)));

      for (double depth : SUPPORT_BLOCK_PROBE_DEPTHS) {
         BlockPos candidate = BlockPos.containing(surfacePosition.subtract(normal.scale(depth)));
         BlockState state = level.getBlockState(candidate);
         if (!state.isAir()) {
            return candidate;
         }
      }

      return fallback;
   }

   private static TuskRotationHoleRenderer.MaterialTexture resolveBlockMaterial(Level level, BlockPos blockPos, Vec3 surfaceNormal, Vec3 surfacePosition) {
      Minecraft minecraft = Minecraft.getInstance();
      BlockState state = level.getBlockState(blockPos);
      Direction face = Direction.getNearest((float)surfaceNormal.x, (float)surfaceNormal.y, (float)surfaceNormal.z);
      BakedModel model = minecraft.getBlockRenderer().getBlockModel(state);
      ModelData modelData = model.getModelData(level, blockPos, state, ModelData.EMPTY);
      List<BakedQuad> quads = model.getQuads(state, face, RandomSource.create(state.getSeed(blockPos)), modelData, null);
      if (quads.isEmpty()) {
         quads = model.getQuads(state, null, RandomSource.create(state.getSeed(blockPos)), modelData, null);
      }

      BakedQuad selected = null;

      for (BakedQuad quad : quads) {
         if (selected == null) {
            selected = quad;
         }

         if (quad.isTinted()) {
            selected = quad;
            break;
         }
      }

      TextureAtlasSprite sprite = selected == null ? model.getParticleIcon(modelData) : selected.getSprite();
      int tint = 16777215;
      if (selected != null && selected.isTinted()) {
         int resolvedTint = minecraft.getBlockColors().getColor(state, level, blockPos, selected.getTintIndex());
         if (resolvedTint != -1) {
            tint = resolvedTint & 16777215;
         }
      }

      int width = Math.max(1, sprite.contents().width());
      int height = Math.max(1, sprite.contents().height());
      TuskRotationHoleRenderer.PixelAnchor anchor = blockPixelAnchor(surfacePosition, face, width, height);
      return TuskRotationHoleRenderer.MaterialTexture.block(sprite, width, height, anchor.u(), anchor.v(), tint);
   }

   private static TuskRotationHoleRenderer.PixelAnchor blockPixelAnchor(Vec3 position, Direction face, int width, int height) {
      double localX = positiveFraction(position.x);
      double localY = positiveFraction(position.y);
      double localZ = positiveFraction(position.z);
      double u;
      double v;
      switch (face.getAxis()) {
         case Y:
            u = localX;
            v = localZ;
            break;
         case X:
            u = localZ;
            v = 1.0 - localY;
            break;
         case Z:
            u = localX;
            v = 1.0 - localY;
            break;
         default:
            u = localX;
            v = localZ;
      }

      return new TuskRotationHoleRenderer.PixelAnchor(Mth.floor(u * (double)width), Mth.floor(v * (double)height));
   }

   private static TuskRotationHoleRenderer.MaterialTexture resolveMobMaterial(LivingEntity target, Vec3 localHitOffset) {
      Minecraft minecraft = Minecraft.getInstance();
      EntityRenderer<? super LivingEntity> renderer = minecraft.getEntityRenderDispatcher().getRenderer(target);
      ResourceLocation texture = renderer.getTextureLocation(target);
      TuskRotationHoleRenderer.TextureSize size = TEXTURE_SIZE_CACHE.computeIfAbsent(texture, TuskRotationHoleRenderer::readTextureSize);
      double angle = Math.atan2(localHitOffset.x, localHitOffset.z);
      double normalizedAngle = angle / 6.283185307179586 + 0.5;
      double normalizedHeight = target.getBbHeight() <= 1.0E-6F ? 0.5 : Mth.clamp(localHitOffset.y / (double)target.getBbHeight(), 0.0, 1.0);
      int baseU = Mth.floor(normalizedAngle * (double)size.width());
      int baseV = Mth.floor(normalizedHeight * (double)size.height());
      return TuskRotationHoleRenderer.MaterialTexture.entity(texture, size.width(), size.height(), baseU, baseV);
   }

   private static TuskRotationHoleRenderer.TextureSize readTextureSize(ResourceLocation texture) {
      Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
      if (resource.isEmpty()) {
         return new TuskRotationHoleRenderer.TextureSize(64, 64);
      } else {
         try {
            TuskRotationHoleRenderer.TextureSize var4;
            try (InputStream stream = resource.get().open()) {
               NativeImage image = NativeImage.read(stream);

               try {
                  var4 = new TuskRotationHoleRenderer.TextureSize(Math.max(1, image.getWidth()), Math.max(1, image.getHeight()));
               } catch (Throwable var8) {
                  if (image != null) {
                     try {
                        image.close();
                     } catch (Throwable var7) {
                        var8.addSuppressed(var7);
                     }
                  }

                  throw var8;
               }

               if (image != null) {
                  image.close();
               }
            }

            return var4;
         } catch (Exception var10) {
            return new TuskRotationHoleRenderer.TextureSize(64, 64);
         }
      }
   }

   private static double positiveFraction(double value) {
      return value - Math.floor(value);
   }

   private static RenderType materialRenderType(TuskRotationHoleRenderer.MaterialTexture material) {
      return material.isBlockMaterial() ? RenderType.translucent() : RenderType.entityTranslucent(material.texture());
   }

   private static boolean renderExactMaterialPixelQuad(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 a,
      Vec3 b,
      Vec3 c,
      Vec3 d,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelU0,
      int pixelV0,
      int pixelU1,
      int pixelV1,
      Vec3 faceNormal,
      int packedLight,
      float alpha
   ) {
      TuskRotationHoleRenderer.SampledColor c00 = sampleMaterialPixel(material, pixelU0, pixelV0);
      TuskRotationHoleRenderer.SampledColor c10 = sampleMaterialPixel(material, pixelU1, pixelV0);
      TuskRotationHoleRenderer.SampledColor c11 = sampleMaterialPixel(material, pixelU1, pixelV1);
      TuskRotationHoleRenderer.SampledColor c01 = sampleMaterialPixel(material, pixelU0, pixelV1);
      if (c00 != null && c10 != null && c11 != null && c01 != null) {
         exactMaterialPixelVertex(pose, normalMatrix, consumer, a, c00, material, faceNormal, packedLight, alpha);
         exactMaterialPixelVertex(pose, normalMatrix, consumer, b, c10, material, faceNormal, packedLight, alpha);
         exactMaterialPixelVertex(pose, normalMatrix, consumer, c, c11, material, faceNormal, packedLight, alpha);
         exactMaterialPixelVertex(pose, normalMatrix, consumer, d, c01, material, faceNormal, packedLight, alpha);
         return true;
      } else {
         return false;
      }
   }

   private static void exactMaterialPixelVertex(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 point,
      TuskRotationHoleRenderer.SampledColor sampled,
      TuskRotationHoleRenderer.MaterialTexture material,
      Vec3 faceNormal,
      int packedLight,
      float alpha
   ) {
      boolean blockMaterial = material.isBlockMaterial();
      float brightness = blockMaterial ? blockFaceShade(faceNormal) : neutralMaterialBrightness(packedLight);
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(
            Mth.clamp(sampled.red() * brightness, 0.0F, 1.0F),
            Mth.clamp(sampled.green() * brightness, 0.0F, 1.0F),
            Mth.clamp(sampled.blue() * brightness, 0.0F, 1.0F),
            Mth.clamp(sampled.alpha() * alpha, 0.0F, 1.0F)
         )
         .uv(0.5F, 0.5F)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(blockMaterial ? packedLight : 15728880)
         .normal(normalMatrix, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static TuskRotationHoleRenderer.SampledColor sampleMaterialPixel(TuskRotationHoleRenderer.MaterialTexture material, int pixelU, int pixelV) {
      ResourceLocation textureFile;
      if (material.isBlockMaterial()) {
         if (material.sprite() == null) {
            return null;
         }

         ResourceLocation spriteName = material.sprite().contents().name();
         textureFile = ResourceLocation.fromNamespaceAndPath(spriteName.getNamespace(), "textures/" + spriteName.getPath() + ".png");
      } else {
         textureFile = material.texture();
      }

      TuskRotationHoleRenderer.SpritePixelData pixels = SPRITE_PIXEL_CACHE.computeIfAbsent(textureFile, TuskRotationHoleRenderer::readSpritePixels);
      if (!pixels.available()) {
         return null;
      } else {
         int logicalWidth = Math.max(1, material.width());
         int logicalHeight = Math.max(1, material.height());
         int x = Math.floorMod(material.baseU() + pixelU, logicalWidth);
         int y = Math.floorMod(material.baseV() + pixelV, logicalHeight);
         x = Mth.clamp(Mth.floor(((float)x + 0.5F) * (float)pixels.width() / (float)logicalWidth), 0, pixels.width() - 1);
         y = Mth.clamp(Mth.floor(((float)y + 0.5F) * (float)pixels.height() / (float)logicalHeight), 0, pixels.height() - 1);
         int abgr = pixels.abgr()[y * pixels.width() + x];
         float sourceAlpha = (float)(abgr >>> 24 & 0xFF) / 255.0F;
         float sourceBlue = (float)(abgr >>> 16 & 0xFF) / 255.0F;
         float sourceGreen = (float)(abgr >>> 8 & 0xFF) / 255.0F;
         float sourceRed = (float)(abgr & 0xFF) / 255.0F;
         return new TuskRotationHoleRenderer.SampledColor(
            sourceRed * material.tintRed(), sourceGreen * material.tintGreen(), sourceBlue * material.tintBlue(), sourceAlpha
         );
      }
   }

   private static TuskRotationHoleRenderer.SpritePixelData readSpritePixels(ResourceLocation textureFile) {
      Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(textureFile);
      if (resource.isEmpty()) {
         return TuskRotationHoleRenderer.SpritePixelData.MISSING;
      } else {
         try {
            TuskRotationHoleRenderer.SpritePixelData var14;
            try (InputStream stream = resource.get().open()) {
               NativeImage image = NativeImage.read(stream);

               try {
                  int width = Math.max(1, image.getWidth());
                  int height = Math.max(1, image.getHeight());
                  int[] abgr = new int[width * height];

                  for (int y = 0; y < height; y++) {
                     for (int x = 0; x < width; x++) {
                        abgr[y * width + x] = image.getPixelRGBA(x, y);
                     }
                  }

                  var14 = new TuskRotationHoleRenderer.SpritePixelData(width, height, abgr);
               } catch (Throwable var11) {
                  if (image != null) {
                     try {
                        image.close();
                     } catch (Throwable var10) {
                        var11.addSuppressed(var10);
                     }
                  }

                  throw var11;
               }

               if (image != null) {
                  image.close();
               }
            }

            return var14;
         } catch (Exception var13) {
            return TuskRotationHoleRenderer.SpritePixelData.MISSING;
         }
      }
   }

   private static void texturedPixelQuad(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 a,
      Vec3 b,
      Vec3 c,
      Vec3 d,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelU,
      int pixelV,
      Vec3 faceNormal,
      int packedLight,
      float alpha
   ) {
      float u = material.u(pixelU);
      float v = material.v(pixelV);
      texturedVertex(pose, normalMatrix, consumer, a, u, v, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, b, u, v, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, c, u, v, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, d, u, v, material, faceNormal, packedLight, alpha);
   }

   private static void texturedQuad(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 a,
      Vec3 b,
      Vec3 c,
      Vec3 d,
      TuskRotationHoleRenderer.MaterialTexture material,
      int pixelU0,
      int pixelV0,
      int pixelU1,
      int pixelV1,
      Vec3 faceNormal,
      int packedLight,
      float alpha
   ) {
      float u0 = material.u(pixelU0);
      float v0 = material.v(pixelV0);
      float u1 = material.u(pixelU1);
      float v1 = material.v(pixelV1);
      texturedVertex(pose, normalMatrix, consumer, a, u0, v0, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, b, u1, v0, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, c, u1, v1, material, faceNormal, packedLight, alpha);
      texturedVertex(pose, normalMatrix, consumer, d, u0, v1, material, faceNormal, packedLight, alpha);
   }

   private static void texturedVertex(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 point,
      float u,
      float v,
      TuskRotationHoleRenderer.MaterialTexture material,
      Vec3 faceNormal,
      int packedLight,
      float alpha
   ) {
      boolean blockMaterial = material.isBlockMaterial();
      float brightness = blockMaterial ? blockFaceShade(faceNormal) : neutralMaterialBrightness(packedLight);
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(material.tintRed() * brightness, material.tintGreen() * brightness, material.tintBlue() * brightness, Mth.clamp(alpha, 0.0F, 1.0F))
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(blockMaterial ? packedLight : 15728880)
         .normal(normalMatrix, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static float blockFaceShade(Vec3 faceNormal) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level == null) {
         return 1.0F;
      } else {
         Direction direction = Direction.getNearest((float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z);
         return level.getShade(direction, true);
      }
   }

   private static float neutralMaterialBrightness(int worldPackedLight) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level == null) {
         return 1.0F;
      } else {
         long gameTime = level.getGameTime();
         if (level != neutralLightCacheLevel || gameTime != neutralLightCacheTick) {
            neutralLightCacheLevel = level;
            neutralLightCacheTick = gameTime;
            Arrays.fill(NEUTRAL_LIGHT_CACHE, 0.0F);
         }

         int blockLight = Mth.clamp(LightTexture.block(worldPackedLight), 0, 15);
         int skyLight = Mth.clamp(LightTexture.sky(worldPackedLight), 0, 15);
         int cacheIndex = blockLight | skyLight << 4;
         float cached = NEUTRAL_LIGHT_CACHE[cacheIndex];
         if (cached > 0.0F) {
            return cached - 1.0F;
         } else {
            float blockBrightness = LightTexture.getBrightness(level.dimensionType(), blockLight);
            float skyDarken = level.getSkyFlashTime() > 0 ? 1.0F : level.getSkyDarken(1.0F) * 0.95F + 0.05F;
            float skyBrightness = LightTexture.getBrightness(level.dimensionType(), skyLight) * skyDarken;
            float environmentBrightness = Math.max(blockBrightness, skyBrightness);
            float gamma = Mth.clamp(((Double)minecraft.options.gamma().get()).floatValue(), 0.0F, 1.0F);
            float inverse = 1.0F - environmentBrightness;
            float gammaBrightness = 1.0F - inverse * inverse * inverse * inverse;
            environmentBrightness = Mth.lerp(gamma, environmentBrightness, gammaBrightness);
            float neutralBrightness = Mth.lerp(environmentBrightness, 0.24F, 1.0F);
            neutralBrightness = Mth.clamp(neutralBrightness, 0.24F, 1.0F);
            NEUTRAL_LIGHT_CACHE[cacheIndex] = neutralBrightness + 1.0F;
            return neutralBrightness;
         }
      }
   }

   private static Vec3 safeDirection(Vec3 value, Vec3 fallback) {
      return value != null
            && Double.isFinite(value.x)
            && Double.isFinite(value.y)
            && Double.isFinite(value.z)
            && value.lengthSqr() > 1.0E-8
         ? value.normalize()
         : fallback.normalize();
   }

   private static Vec3 fallbackTangent(Vec3 normal) {
      Vec3 reference = Math.abs(normal.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
      return safeDirection(reference.subtract(normal.scale(reference.dot(normal))), new Vec3(1.0, 0.0, 0.0));
   }

   private static float hash01(int first, int second) {
      int value = first * 73244475 + second * 668265261;
      value ^= value >>> 16;
      value *= 73244475;
      value ^= value >>> 16;
      return (float)(value & 2147483647) / 2.1474836E9F;
   }

   private static void colorQuad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      colorVertex(pose, consumer, a, red, green, blue, alpha);
      colorVertex(pose, consumer, b, red, green, blue, alpha);
      colorVertex(pose, consumer, c, red, green, blue, alpha);
      colorVertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void colorVertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z)
         .color(Mth.clamp(red, 0.0F, 1.0F), Mth.clamp(green, 0.0F, 1.0F), Mth.clamp(blue, 0.0F, 1.0F), Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   public ResourceLocation getTextureLocation(TuskRotationHoleEntity entity) {
      return EMPTY;
   }

   private static record AttachmentRenderState(Vec3 position, Vec3 normal) {
   }

   private static record GalaxyPoint(Vec3 center, Vec3 radial) {
   }

   private static record MaterialTexture(
      ResourceLocation texture, TextureAtlasSprite sprite, int width, int height, int baseU, int baseV, float tintRed, float tintGreen, float tintBlue
   ) {
      private static TuskRotationHoleRenderer.MaterialTexture block(TextureAtlasSprite sprite, int width, int height, int baseU, int baseV, int tint) {
         return new TuskRotationHoleRenderer.MaterialTexture(
            sprite.atlasLocation(),
            sprite,
            width,
            height,
            baseU,
            baseV,
            (float)(tint >> 16 & 0xFF) / 255.0F,
            (float)(tint >> 8 & 0xFF) / 255.0F,
            (float)(tint & 0xFF) / 255.0F
         );
      }

      private static TuskRotationHoleRenderer.MaterialTexture entity(ResourceLocation texture, int width, int height, int baseU, int baseV) {
         return new TuskRotationHoleRenderer.MaterialTexture(texture, null, width, height, baseU, baseV, 1.0F, 1.0F, 1.0F);
      }

      private boolean isBlockMaterial() {
         return this.sprite != null;
      }

      private float u(int pixelOffset) {
         int pixel = Math.floorMod(this.baseU + pixelOffset, this.width);
         if (this.sprite != null) {
            double logicalPixel = ((double)pixel + 0.5) * 16.0 / (double)this.width;
            return this.sprite.getU(logicalPixel);
         } else {
            return ((float)pixel + 0.5F) / (float)this.width;
         }
      }

      private float v(int pixelOffset) {
         int pixel = Math.floorMod(this.baseV + pixelOffset, this.height);
         if (this.sprite != null) {
            double logicalPixel = ((double)pixel + 0.5) * 16.0 / (double)this.height;
            return this.sprite.getV(logicalPixel);
         } else {
            return ((float)pixel + 0.5F) / (float)this.height;
         }
      }
   }

   private static record ModelPartState(float x, float y, float z, float xRot, float yRot, float zRot, boolean visible) {
      private static TuskRotationHoleRenderer.ModelPartState capture(ModelPart part) {
         return new TuskRotationHoleRenderer.ModelPartState(
            part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.visible
         );
      }

      private void restore(ModelPart part) {
         part.x = this.x;
         part.y = this.y;
         part.z = this.z;
         part.xRot = this.xRot;
         part.yRot = this.yRot;
         part.zRot = this.zRot;
         part.visible = this.visible;
      }
   }

   private static record PixelAnchor(int u, int v) {
   }

   private static record SampledColor(float red, float green, float blue, float alpha) {
   }

   private static record SpritePixelData(int width, int height, int[] abgr) {
      private static final TuskRotationHoleRenderer.SpritePixelData MISSING = new TuskRotationHoleRenderer.SpritePixelData(0, 0, new int[0]);

      private boolean available() {
         return this.width > 0 && this.height > 0 && this.abgr.length >= this.width * this.height;
      }
   }

   private static record SurfaceBasis(Vec3 right, Vec3 forward, Vec3 normal) {
      private Vec3 point(float x, float y, float z) {
         return this.right.scale((double)x).add(this.forward.scale((double)y)).add(this.normal.scale((double)z));
      }
   }

   private static record TextureSize(int width, int height) {
   }

   private static record VortexPoint(Vec3 center, Vec3 radial) {
   }
}
