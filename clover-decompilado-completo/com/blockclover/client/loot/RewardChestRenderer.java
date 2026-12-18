package com.blockclover.client.loot;

import com.blockclover.BlockClover;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChestRules;
import com.blockclover.registry.CloverEntities;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.DataTickets;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class RewardChestRenderer<R extends EntityRenderState & GeoRenderState> extends GeoEntityRenderer<RewardChestEntity, R> {
   private static final float U = 0.0625F;
   private static final double DEG_TO_RAD = Math.PI / 180.0;
   private static final Identifier GLOW_TEXTURE = BlockClover.id("textures/entity/reward_chest_glowmask.png");
   private static final Identifier BLOOM_CLOVER_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_clover.png");
   private static final Identifier BLOOM_POOL_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_pool.png");
   private static final Identifier BLOOM_MOTE_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_mote.png");
   private static final Identifier BLOOM_COLUMN_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_column.png");
   private static final Identifier BLOOM_RAY_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_ray.png");
   private static final Identifier BLOOM_RING_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_ring.png");
   private static final Identifier BLOOM_SEAM_TEXTURE = BlockClover.id("textures/entity/reward_chest_bloom_seam.png");
   private static final Identifier BLOOM_SHADER = BlockClover.id("core/reward_chest_bloom");
   private static final RenderPipeline BLOOM_PIPELINE = RenderPipeline.builder(new Snippet[]{RenderPipelines.MATRICES_FOG_SNIPPET})
      .withLocation(BlockClover.id("pipeline/reward_chest_bloom"))
      .withVertexShader(BLOOM_SHADER)
      .withFragmentShader(BLOOM_SHADER)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.LIGHTNING), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .build();
   private static final RenderType BLOOM_CLOVER_TYPE = bloomType("blockclover_reward_chest_bloom_clover", BLOOM_CLOVER_TEXTURE);
   private static final RenderType BLOOM_POOL_TYPE = bloomType("blockclover_reward_chest_bloom_pool", BLOOM_POOL_TEXTURE);
   private static final RenderType BLOOM_MOTE_TYPE = bloomType("blockclover_reward_chest_bloom_mote", BLOOM_MOTE_TEXTURE);
   private static final RenderType BLOOM_COLUMN_TYPE = bloomType("blockclover_reward_chest_bloom_column", BLOOM_COLUMN_TEXTURE);
   private static final RenderType BLOOM_RAY_TYPE = bloomType("blockclover_reward_chest_bloom_ray", BLOOM_RAY_TEXTURE);
   private static final RenderType BLOOM_RING_TYPE = bloomType("blockclover_reward_chest_bloom_ring", BLOOM_RING_TEXTURE);
   private static final RenderType BLOOM_SEAM_TYPE = bloomType("blockclover_reward_chest_bloom_seam", BLOOM_SEAM_TEXTURE);
   private static final DataTicket<Integer> RARITY_GLOW_ARGB = DataTicket.create("blockclover_reward_chest_glow_argb", Integer.class);
   private static final DataTicket<RewardChestRenderer.OpenBloomState> OPEN_BLOOM_STATE = DataTicket.create(
      "blockclover_reward_chest_open_bloom", RewardChestRenderer.OpenBloomState.class
   );

   public RewardChestRenderer(Context context) {
      super(context, new DefaultedEntityGeoModel(BlockClover.id("reward_chest")));
      this.shadowRadius = 0.55F;
      this.withRenderLayer(RewardChestRenderer.RarityGlowLayer::new);
      this.withRenderLayer(RewardChestRenderer.OpenBloomLayer::new);
   }

   private static RenderType bloomType(String name, Identifier texture) {
      return RenderType.create(name, RenderSetup.builder(BLOOM_PIPELINE).withTexture("Sampler0", texture).createRenderSetup());
   }

   protected AABB getBoundingBoxForCulling(RewardChestEntity chest) {
      AABB box = chest.getBoundingBox();
      return !chest.isOpen() ? box : new AABB(box.minX - 2.6, box.minY, box.minZ - 2.6, box.maxX + 2.6, box.maxY + 4.9, box.maxZ + 2.6);
   }

   protected int getBlockLightLevel(RewardChestEntity chest, BlockPos pos) {
      int base = super.getBlockLightLevel(chest, pos);
      if (!chest.isOpen()) {
         return base;
      } else {
         double openSeconds = Math.max(0.0, (chest.level().getGameTime() - chest.stateTick()) / 20.0);
         int lifted = (int)Math.round(15.0 * RewardChestRules.selfLightBoost(openSeconds));
         return Math.max(base, lifted);
      }
   }

   protected float calculateYRot(RewardChestEntity chest, float headYRot, float partialTick) {
      return chest.getYRot();
   }

   public void captureDefaultRenderState(RewardChestEntity chest, Void relatedObject, R state, float partialTick) {
      super.captureDefaultRenderState(chest, relatedObject, state, partialTick);
      double timeSeconds = ((double)chest.level().getGameTime() + partialTick) / 20.0;
      int argb = RewardChestRules.glowTintArgb(chest.resolvedTintRgb(), timeSeconds, chest.isOpen());
      state.addGeckolibData(RARITY_GLOW_ARGB, argb);
      if (chest.isOpen()) {
         double openSeconds = Math.max(0.0, ((double)(chest.level().getGameTime() - chest.stateTick()) + partialTick) / 20.0);
         if (openSeconds > 0.0) {
            String rarity = chest.rarity();
            int custom = chest.customTintRgb();
            double power = RewardChestRules.bloomPower(rarity, custom);
            double baseColHeightU = RewardChestRules.bloomColumnHeightU(rarity);
            double baseGroundSizeU = RewardChestRules.bloomGroundSizeU(rarity);
            RewardChestRules.OpenBloom bloom = RewardChestRules.openBloom(openSeconds, power, baseColHeightU, baseGroundSizeU);
            if (bloom.visible()) {
               state.addGeckolibData(
                  OPEN_BLOOM_STATE,
                  new RewardChestRenderer.OpenBloomState(
                     openSeconds, RewardChestRules.bloomDeepRgb(rarity, custom), RewardChestRules.bloomCoreRgb(rarity, custom), baseColHeightU, bloom
                  )
               );
            }
         }
      }
   }

   private static int alphaByte(double alpha) {
      return Math.clamp((long)((int)Math.round(alpha * 255.0)), 0, 255);
   }

   private static void emitHorizontalQuad(VertexConsumer consumer, Pose pose, float y, float halfX, float halfZ, int r, int g, int b, int a) {
      emitVertex(consumer, pose, -halfX, y, -halfZ, 0.0F, 0.0F, r, g, b, a);
      emitVertex(consumer, pose, -halfX, y, halfZ, 0.0F, 1.0F, r, g, b, a);
      emitVertex(consumer, pose, halfX, y, halfZ, 1.0F, 1.0F, r, g, b, a);
      emitVertex(consumer, pose, halfX, y, -halfZ, 1.0F, 0.0F, r, g, b, a);
   }

   private static void emitVerticalQuad(
      VertexConsumer consumer, Pose pose, float cx, float yBottom, float yTop, float cz, float halfW, float cosY, float sinY, int r, int g, int b, int a
   ) {
      float rx = cosY * halfW;
      float rz = -sinY * halfW;
      emitVertex(consumer, pose, cx - rx, yTop, cz - rz, 0.0F, 0.0F, r, g, b, a);
      emitVertex(consumer, pose, cx - rx, yBottom, cz - rz, 0.0F, 1.0F, r, g, b, a);
      emitVertex(consumer, pose, cx + rx, yBottom, cz + rz, 1.0F, 1.0F, r, g, b, a);
      emitVertex(consumer, pose, cx + rx, yTop, cz + rz, 1.0F, 0.0F, r, g, b, a);
   }

   private static void emitBillboard(
      VertexConsumer consumer,
      Pose pose,
      float cx,
      float cy,
      float cz,
      float halfW,
      float halfH,
      float wrx,
      float wry,
      float wrz,
      float wux,
      float wuy,
      float wuz,
      int r,
      int g,
      int b,
      int a
   ) {
      Matrix4f m = pose.pose();
      float c0Sq = m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02();
      float c1Sq = m.m10() * m.m10() + m.m11() * m.m11() + m.m12() * m.m12();
      float c2Sq = m.m20() * m.m20() + m.m21() * m.m21() + m.m22() * m.m22();
      if (!(c0Sq < 1.0E-8F) && !(c1Sq < 1.0E-8F) && !(c2Sq < 1.0E-8F)) {
         float rx = (m.m00() * wrx + m.m01() * wry + m.m02() * wrz) / c0Sq * halfW;
         float ry = (m.m10() * wrx + m.m11() * wry + m.m12() * wrz) / c1Sq * halfW;
         float rz = (m.m20() * wrx + m.m21() * wry + m.m22() * wrz) / c2Sq * halfW;
         float ux = (m.m00() * wux + m.m01() * wuy + m.m02() * wuz) / c0Sq * halfH;
         float uy = (m.m10() * wux + m.m11() * wuy + m.m12() * wuz) / c1Sq * halfH;
         float uz = (m.m20() * wux + m.m21() * wuy + m.m22() * wuz) / c2Sq * halfH;
         emitVertex(consumer, pose, cx - rx + ux, cy - ry + uy, cz - rz + uz, 0.0F, 0.0F, r, g, b, a);
         emitVertex(consumer, pose, cx - rx - ux, cy - ry - uy, cz - rz - uz, 0.0F, 1.0F, r, g, b, a);
         emitVertex(consumer, pose, cx + rx - ux, cy + ry - uy, cz + rz - uz, 1.0F, 1.0F, r, g, b, a);
         emitVertex(consumer, pose, cx + rx + ux, cy + ry + uy, cz + rz + uz, 1.0F, 0.0F, r, g, b, a);
      }
   }

   private static void emitVertex(VertexConsumer consumer, Pose pose, float x, float y, float z, float u, float v, int r, int g, int b, int a) {
      consumer.addVertex(pose, x, y, z).setUv(u, v).setColor(r, g, b, a);
   }

   private static final class OpenBloomLayer<R extends EntityRenderState & GeoRenderState> extends GeoRenderLayer<RewardChestEntity, Void, R> {
      private final double[] moteScratch = new double[5];

      OpenBloomLayer(GeoRenderer<RewardChestEntity, Void, R> renderer) {
         super(renderer);
      }

      public void submitRenderTask(RenderPassInfo<R> info, SubmitNodeCollector collector) {
         if (info.willRender() && !info.model().isMissingno()) {
            RewardChestRenderer.OpenBloomState bloomState = (RewardChestRenderer.OpenBloomState)info.getGeckolibData(RewardChestRenderer.OPEN_BLOOM_STATE);
            if (bloomState != null) {
               double openSeconds = bloomState.openSeconds();
               int deepRgb = bloomState.deepRgb();
               int coreRgb = bloomState.coreRgb();
               double baseColHeightU = bloomState.baseColHeightU();
               RewardChestRules.OpenBloom bloom = bloomState.bloom();
               int dr = deepRgb >> 16 & 0xFF;
               int dg = deepRgb >> 8 & 0xFF;
               int db = deepRgb & 0xFF;
               int cr = coreRgb >> 16 & 0xFF;
               int cg = coreRgb >> 8 & 0xFF;
               int cb = coreRgb & 0xFF;
               Quaternionf q = info.cameraState().orientation;
               float qx = q.x();
               float qy = q.y();
               float qz = q.z();
               float qw = q.w();
               float wrx = 1.0F - 2.0F * (qy * qy + qz * qz);
               float wry = 2.0F * (qx * qy + qz * qw);
               float wrz = 2.0F * (qx * qz - qy * qw);
               float wux = 2.0F * (qx * qy - qz * qw);
               float wuy = 1.0F - 2.0F * (qx * qx + qz * qz);
               float wuz = 2.0F * (qy * qz + qx * qw);
               OrderedSubmitNodeCollector ordered = collector.order(2);
               info.renderPosed(
                  () -> {
                     PoseStack stack = info.poseStack();
                     if (bloom.cloverAlpha() > 0.004) {
                        GeoBone lidBone = (GeoBone)info.model().getBone("lid").orElse(null);
                        if (lidBone != null) {
                           int a = RewardChestRenderer.alphaByte(bloom.cloverAlpha());
                           float half = (float)(3.9 * bloom.cloverScale()) * 0.0625F;
                           float y = 0.61625F;
                           float cz = 0.009375F;
                           stack.pushPose();

                           try {
                              RenderUtil.transformToBone(stack, lidBone);
                              lidBone.translateAwayFromPivotPoint(stack);
                              ordered.submitCustomGeometry(stack, RewardChestRenderer.BLOOM_CLOVER_TYPE, (pose, consumer) -> {
                                 RewardChestRenderer.emitVertex(consumer, pose, half, y, cz - half, 0.0F, 0.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVertex(consumer, pose, half, y, cz + half, 0.0F, 1.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVertex(consumer, pose, -half, y, cz + half, 1.0F, 1.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVertex(consumer, pose, -half, y, cz - half, 1.0F, 0.0F, cr, cg, cb, a);
                              });
                           } finally {
                              stack.popPose();
                           }
                        }
                     }

                     GeoBone bodyBone = (GeoBone)info.model().getBone("body").orElse(null);
                     if (bodyBone != null) {
                        stack.pushPose();

                        try {
                           RenderUtil.transformToBone(stack, bodyBone);
                           bodyBone.translateAwayFromPivotPoint(stack);
                           if (bloom.groundAlpha() > 0.004 || bloom.floorPoolAlpha() > 0.004 || bloom.mouthPoolAlpha() > 0.004 || bloom.veilAlpha() > 0.004) {
                              ordered.submitCustomGeometry(
                                 stack,
                                 RewardChestRenderer.BLOOM_POOL_TYPE,
                                 (pose, consumer) -> {
                                    if (bloom.groundAlpha() > 0.004) {
                                       float halfG = (float)(bloom.groundSizeU() * 0.5) * 0.0625F;
                                       RewardChestRenderer.emitHorizontalQuad(
                                          consumer, pose, 0.021875F, halfG, halfG, dr, dg, db, RewardChestRenderer.alphaByte(bloom.groundAlpha())
                                       );
                                    }

                                    if (bloom.floorPoolAlpha() > 0.004) {
                                       RewardChestRenderer.emitHorizontalQuad(
                                          consumer, pose, 0.19375F, 0.36875F, 0.24375F, dr, dg, db, RewardChestRenderer.alphaByte(bloom.floorPoolAlpha())
                                       );
                                    }

                                    if (bloom.mouthPoolAlpha() > 0.004) {
                                       RewardChestRenderer.emitHorizontalQuad(
                                          consumer, pose, 0.509375F, 0.41875F, 0.29375F, cr, cg, cb, RewardChestRenderer.alphaByte(bloom.mouthPoolAlpha())
                                       );
                                    }

                                    if (bloom.veilAlpha() > 0.004) {
                                       float halfW = (float)(bloom.veilScaleU() * 0.5) * 0.0625F;
                                       float halfH = halfW * 1.15F;
                                       RewardChestRenderer.emitBillboard(
                                          consumer,
                                          pose,
                                          0.0F,
                                          0.7625F,
                                          0.0F,
                                          halfW,
                                          halfH,
                                          wrx,
                                          wry,
                                          wrz,
                                          wux,
                                          wuy,
                                          wuz,
                                          dr,
                                          dg,
                                          db,
                                          RewardChestRenderer.alphaByte(bloom.veilAlpha())
                                       );
                                    }
                                 }
                              );
                           }

                           if (bloom.ringAlpha() > 0.004) {
                              ordered.submitCustomGeometry(
                                 stack,
                                 RewardChestRenderer.BLOOM_RING_TYPE,
                                 (pose, consumer) -> {
                                    float halfR = (float)(bloom.ringSizeU() * 0.5) * 0.0625F;
                                    RewardChestRenderer.emitHorizontalQuad(
                                       consumer, pose, 0.03F, halfR, halfR, dr, dg, db, RewardChestRenderer.alphaByte(bloom.ringAlpha())
                                    );
                                 }
                              );
                           }

                           if (bloom.seamAlpha() > 0.004) {
                              ordered.submitCustomGeometry(stack, RewardChestRenderer.BLOOM_SEAM_TYPE, (pose, consumer) -> {
                                 int a = RewardChestRenderer.alphaByte(bloom.seamAlpha());
                                 float halfH = (float)(bloom.seamHeightU() * 0.5) * 0.0625F;
                                 float yBot = 0.528125F - halfH;
                                 float yTop = 0.528125F + halfH;
                                 RewardChestRenderer.emitVerticalQuad(consumer, pose, 0.0F, yBot, yTop, -0.3825F, 0.4875F, 1.0F, 0.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVerticalQuad(consumer, pose, 0.0F, yBot, yTop, 0.3825F, 0.4875F, 1.0F, 0.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVerticalQuad(consumer, pose, -0.5075F, yBot, yTop, 0.0F, 0.36875F, 0.0F, 1.0F, cr, cg, cb, a);
                                 RewardChestRenderer.emitVerticalQuad(consumer, pose, 0.5075F, yBot, yTop, 0.0F, 0.36875F, 0.0F, 1.0F, cr, cg, cb, a);
                              });
                           }

                           boolean drawColOuter = bloom.columnOuterAlpha() > 0.004 && bloom.columnHeightU() > 0.5;
                           boolean drawColCore = bloom.columnCoreAlpha() > 0.004 && bloom.columnHeightU() > 0.5;
                           if (drawColOuter || drawColCore) {
                              ordered.submitCustomGeometry(
                                 stack,
                                 RewardChestRenderer.BLOOM_COLUMN_TYPE,
                                 (pose, consumer) -> {
                                    float yBot = 0.4625F;
                                    if (drawColOuter) {
                                       int a = RewardChestRenderer.alphaByte(bloom.columnOuterAlpha());
                                       float halfW = (float)(6.5 * bloom.columnWidthScale()) * 0.0625F;
                                       float yTop = (float)(7.4 + bloom.columnHeightU()) * 0.0625F;
                                       double spin = openSeconds * 0.16;

                                       for (int i = 0; i < 3; i++) {
                                          double ang = i * Math.PI / 3.0 + spin;
                                          RewardChestRenderer.emitVerticalQuad(
                                             consumer, pose, 0.0F, yBot, yTop, 0.0F, halfW, (float)Math.cos(ang), (float)Math.sin(ang), dr, dg, db, a
                                          );
                                       }
                                    }

                                    if (drawColCore) {
                                       int a = RewardChestRenderer.alphaByte(bloom.columnCoreAlpha());
                                       float halfW = (float)(3.2 * bloom.columnWidthScale()) * 0.0625F;
                                       float yTop = (float)(7.4 + bloom.columnHeightU() * 0.9) * 0.0625F;
                                       double spin = -openSeconds * 0.22;

                                       for (int i = 0; i < 2; i++) {
                                          double ang = i * Math.PI / 2.0 + (Math.PI / 6) + spin;
                                          RewardChestRenderer.emitVerticalQuad(
                                             consumer, pose, 0.0F, yBot, yTop, 0.0F, halfW, (float)Math.cos(ang), (float)Math.sin(ang), cr, cg, cb, a
                                          );
                                       }
                                    }
                                 }
                              );
                           }

                           if (bloom.rayAlpha() > 0.004 && bloom.rayLengthU() > 0.5) {
                              ordered.submitCustomGeometry(stack, RewardChestRenderer.BLOOM_RAY_TYPE, (pose, consumer) -> {
                                 int a = RewardChestRenderer.alphaByte(bloom.rayAlpha());
                                 float baseY = 0.4875F;
                                 float halfW = 0.175F;

                                 for (int i = 0; i < 6; i++) {
                                    double yaw = bloom.raySpinRad() + (i * 60.0 + 18.0) * (Math.PI / 180.0);
                                    double tilt = (i % 2 == 0 ? 22.0 : 33.0) * (Math.PI / 180.0);
                                    float len = (float)(bloom.rayLengthU() * (i % 2 == 0 ? 1.0 : 0.78)) * 0.0625F;
                                    float cosY = (float)Math.cos(yaw);
                                    float sinY = (float)Math.sin(yaw);
                                    float cosT = (float)Math.cos(tilt);
                                    float sinT = (float)Math.sin(tilt);
                                    float rx = cosY * halfW;
                                    float rz = -sinY * halfW;
                                    float ux = sinT * sinY * len;
                                    float uy = cosT * len;
                                    float uz = sinT * cosY * len;
                                    RewardChestRenderer.emitVertex(consumer, pose, -rx + ux, baseY + uy, -rz + uz, 0.0F, 0.0F, dr, dg, db, a);
                                    RewardChestRenderer.emitVertex(consumer, pose, -rx, baseY, -rz, 0.0F, 1.0F, dr, dg, db, a);
                                    RewardChestRenderer.emitVertex(consumer, pose, rx, baseY, rz, 1.0F, 1.0F, dr, dg, db, a);
                                    RewardChestRenderer.emitVertex(consumer, pose, rx + ux, baseY + uy, rz + uz, 1.0F, 0.0F, dr, dg, db, a);
                                 }
                              });
                           }

                           if (bloom.moteGain() > 0.004) {
                              ordered.submitCustomGeometry(
                                 stack,
                                 RewardChestRenderer.BLOOM_MOTE_TYPE,
                                 (pose, consumer) -> {
                                    for (int i = 0; i < 8; i++) {
                                       if (RewardChestRules.fillMotePose(i, openSeconds, bloom.moteGain(), baseColHeightU, this.moteScratch)) {
                                          float half = (float)(this.moteScratch[3] * 0.5) * 0.0625F;
                                          RewardChestRenderer.emitBillboard(
                                             consumer,
                                             pose,
                                             (float)this.moteScratch[0] * 0.0625F,
                                             (float)this.moteScratch[1] * 0.0625F,
                                             (float)this.moteScratch[2] * 0.0625F,
                                             half,
                                             half,
                                             wrx,
                                             wry,
                                             wrz,
                                             wux,
                                             wuy,
                                             wuz,
                                             cr,
                                             cg,
                                             cb,
                                             RewardChestRenderer.alphaByte(this.moteScratch[4])
                                          );
                                       }
                                    }
                                 }
                              );
                           }
                        } finally {
                           stack.popPose();
                        }
                     }
                  }
               );
            }
         }
      }
   }

   private record OpenBloomState(double openSeconds, int deepRgb, int coreRgb, double baseColHeightU, RewardChestRules.OpenBloom bloom) {
   }

   private static final class RarityGlowLayer<R extends EntityRenderState & GeoRenderState> extends AutoGlowingGeoLayer<RewardChestEntity, Void, R> {
      RarityGlowLayer(GeoRenderer<RewardChestEntity, Void, R> renderer) {
         super(renderer);
      }

      protected Identifier getTextureResource(R renderState) {
         return RewardChestRenderer.GLOW_TEXTURE;
      }

      protected boolean shouldAddZOffset(R renderState) {
         return true;
      }

      public void submitRenderTask(RenderPassInfo<R> info, SubmitNodeCollector collector) {
         int tintArgb = (Integer)info.getOrDefaultGeckolibData(RewardChestRenderer.RARITY_GLOW_ARGB, -1);
         int prevColor = info.renderColor();
         ((GeoRenderState)((EntityRenderState)info.renderState())).addGeckolibData(DataTickets.RENDER_COLOR, tintArgb);

         try {
            super.submitRenderTask(info, collector);
         } finally {
            ((GeoRenderState)((EntityRenderState)info.renderState())).addGeckolibData(DataTickets.RENDER_COLOR, prevColor);
         }
      }
   }

   @EventBusSubscriber(
      modid = "blockclover",
      value = {Dist.CLIENT}
   )
   static final class Registration {
      private Registration() {
      }

      @SubscribeEvent
      static void renderers(RegisterRenderers event) {
         event.registerEntityRenderer(CloverEntities.REWARD_CHEST.get(), RewardChestRenderer::new);
      }

      @SubscribeEvent
      static void pipelines(RegisterRenderPipelinesEvent event) {
         event.registerPipeline(RewardChestRenderer.BLOOM_PIPELINE);
      }
   }
}
