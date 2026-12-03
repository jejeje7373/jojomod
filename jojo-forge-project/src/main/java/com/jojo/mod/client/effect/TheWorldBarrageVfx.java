package com.jojo.mod.client.effect;

import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldRushGeometry;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldBarrageVfx {
   public static float FOV_BOOST_DEGREES = 30.0F;
   public static float FOV_ENTER_PER_TICK = 0.18F;
   public static float FOV_EXIT_PER_TICK = 0.14F;
   private static final double SEARCH_RADIUS = 160.0;
   private static final int TRAIL_COUNT = 22;
   private static final int RING_STREAM_COUNT = 7;
   private static final Vec3 WORLD_UP = new Vec3(0.0, 1.0, 0.0);
   private static final TheWorldBarrageVfx.BarragePalette THE_WORLD_PALETTE = new TheWorldBarrageVfx.BarragePalette(
      1.0F,
      0.64F,
      0.045F,
      1.0F,
      0.84F,
      0.3F,
      0.008F,
      0.005F,
      0.002F,
      0.006F,
      0.004F,
      0.002F,
      1.0F,
      0.68F,
      0.055F,
      1.0F,
      0.8F,
      0.12F,
      1.0F,
      0.985F,
      0.88F,
      1.0F,
      1.0F,
      0.96F,
      0.55F,
      0.84F,
      0.012F,
      0.24F,
      1.0F,
      0.08F,
      0.12F,
      0.04F,
      0.68F,
      1.0F
   );
   private static final TheWorldBarrageVfx.BarragePalette TUSK_PALETTE = new TheWorldBarrageVfx.BarragePalette(
      1.0F,
      0.1F,
      0.55F,
      1.0F,
      0.48F,
      0.78F,
      0.16F,
      0.006F,
      0.055F,
      0.12F,
      0.004F,
      0.045F,
      1.0F,
      0.18F,
      0.6F,
      1.0F,
      0.25F,
      0.7F,
      1.0F,
      0.8431F,
      0.0F,
      1.0F,
      0.82F,
      0.93F,
      0.1F,
      0.38F,
      0.4F,
      0.78F,
      1.0F,
      0.04F,
      0.42F,
      1.0F,
      0.36F,
      0.78F
   );
   private static final ResourceLocation IMPACT_RING_TEXTURE = texture("the_world_barrage_impact_ring.png");
   private static final ResourceLocation BURST_RING_TEXTURE = texture("the_world_barrage_burst_ring.png");
   private static final ResourceLocation AIR_VORTEX_TEXTURE = texture("the_world_barrage_air_vortex.png");
   private static final ResourceLocation AIR_ARC_TEXTURE = texture("the_world_barrage_air_arc.png");
   private static final ResourceLocation WIDE_TRAIL_TEXTURE = texture("the_world_barrage_strike_wide_lr.png");
   private static final ResourceLocation NARROW_TRAIL_TEXTURE = texture("the_world_barrage_strike_wide_ud.png");
   private static final ResourceLocation FAN_STREAK_TEXTURE = texture("the_world_barrage_fan_streaks.png");
   private static final ResourceLocation SPEED_LINES_TEXTURE = texture("the_world_barrage_straight_speed_lines.png");
   private static final ResourceLocation SPARK_SHARDS_TEXTURE = texture("the_world_barrage_impact_spark_shards.png");
   private static final RenderType DARK_SPEED_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent(
      "jojo_the_world_barrage_straight_speed", SPEED_LINES_TEXTURE
   );
   private static final RenderType GOLD_SPEED_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_gold_speed", SPEED_LINES_TEXTURE
   );
   private static final RenderType DARK_TRAIL_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent(
      "jojo_the_world_barrage_dark_trail", WIDE_TRAIL_TEXTURE
   );
   private static final RenderType AIR_VORTEX_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent(
      "jojo_the_world_barrage_air_vortex", AIR_VORTEX_TEXTURE
   );
   private static final RenderType AIR_ARC_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughTranslucent(
      "jojo_the_world_barrage_air_arc", AIR_ARC_TEXTURE
   );
   private static final RenderType WIDE_TRAIL_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_wide_trail", WIDE_TRAIL_TEXTURE
   );
   private static final RenderType NARROW_TRAIL_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_narrow_trail", NARROW_TRAIL_TEXTURE
   );
   private static final RenderType FAN_STREAK_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_fan_streak", FAN_STREAK_TEXTURE
   );
   private static final RenderType IMPACT_RING_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_impact_ring", IMPACT_RING_TEXTURE
   );
   private static final RenderType BURST_RING_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_burst_ring", BURST_RING_TEXTURE
   );
   private static final RenderType SPARK_SHARDS_TYPE = TheWorldBarrageVfx.VfxRenderType.createSeeThroughGlow(
      "jojo_the_world_barrage_spark_shards", SPARK_SHARDS_TEXTURE
   );
   private static final BufferSource DARK_SPEED_BUFFERS = bufferSource();
   private static final BufferSource GOLD_SPEED_BUFFERS = bufferSource();
   private static final BufferSource DARK_TRAIL_BUFFERS = bufferSource();
   private static final BufferSource AIR_VORTEX_BUFFERS = bufferSource();
   private static final BufferSource AIR_ARC_BUFFERS = bufferSource();
   private static final BufferSource WIDE_TRAIL_BUFFERS = bufferSource();
   private static final BufferSource NARROW_TRAIL_BUFFERS = bufferSource();
   private static final BufferSource FAN_STREAK_BUFFERS = bufferSource();
   private static final BufferSource IMPACT_RING_BUFFERS = bufferSource();
   private static final BufferSource BURST_RING_BUFFERS = bufferSource();
   private static final BufferSource SPARK_SHARDS_BUFFERS = bufferSource();
   private static final Map<Integer, TheWorldBarrageVfx.RandomBurstState> RANDOM_BURSTS = new HashMap<>();
   private static float previousFovBlend;
   private static float fovBlend;

   private TheWorldBarrageVfx() {
   }

   private static ResourceLocation texture(String fileName) {
      return new ResourceLocation("jojo", "textures/effect/barrage/" + fileName);
   }

   private static BufferSource bufferSource() {
      return MultiBufferSource.immediate(new BufferBuilder(16384));
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         previousFovBlend = fovBlend;
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            float target = isLocalRushActive() ? 1.0F : 0.0F;
            float step = target > fovBlend ? FOV_ENTER_PER_TICK : FOV_EXIT_PER_TICK;
            fovBlend = Mth.approach(fovBlend, target, Math.max(0.001F, step));
         } else {
            fovBlend = 0.0F;
            previousFovBlend = 0.0F;
            RANDOM_BURSTS.clear();
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onComputeFov(ComputeFov event) {
      if (event.usedConfiguredFov()) {
         float partialTick = Mth.clamp(Minecraft.getInstance().getFrameTime(), 0.0F, 1.0F);
         float blend = smootherStep(Mth.lerp(partialTick, previousFovBlend, fovBlend));
         if (blend > 1.0E-4F) {
            event.setFOV(event.getFOV() + (double)(FOV_BOOST_DEGREES * blend));
         }
      }
   }

   private static boolean isLocalRushActive() {
      AbstractStandEntity stand = StandClientState.getLocalStand();
      return supportsBarrageVfx(stand)
         && stand.isAlive()
         && !stand.isRemoved()
         && !stand.isVisuallyHidden()
         && (stand.getActionState() == StandActionState.PUNCH_RUSH || stand.getActionState() == StandActionState.KICK_RUSH);
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_TRANSLUCENT_BLOCKS) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            List<AbstractStandEntity> activeStands = minecraft.level
               .getEntitiesOfClass(
                  AbstractStandEntity.class,
                  minecraft.player.getBoundingBox().inflate(160.0),
                  standx -> supportsBarrageVfx(standx)
                        && standx.isAlive()
                        && !standx.isRemoved()
                        && !standx.isVisuallyHidden()
                        && isBarrageVfxRenderActive(standx)
               );
            Set<Integer> activeIds = new HashSet<>();

            for (AbstractStandEntity stand : activeStands) {
               activeIds.add(stand.getId());
            }

            RANDOM_BURSTS.keySet().retainAll(activeIds);
            if (!activeStands.isEmpty()) {
               Vec3 cameraPosition = minecraft.gameRenderer.getMainCamera().getPosition();
               PoseStack stack = event.getPoseStack();
               stack.pushPose();
               stack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

               try {
                  Matrix4f pose = stack.last().pose();
                  Matrix3f normal = stack.last().normal();
                  float partialTick = event.getPartialTick();
                  VertexConsumer darkSpeed = DARK_SPEED_BUFFERS.getBuffer(DARK_SPEED_TYPE);
                  VertexConsumer goldSpeed = GOLD_SPEED_BUFFERS.getBuffer(GOLD_SPEED_TYPE);
                  VertexConsumer darkTrail = DARK_TRAIL_BUFFERS.getBuffer(DARK_TRAIL_TYPE);
                  VertexConsumer airVortex = AIR_VORTEX_BUFFERS.getBuffer(AIR_VORTEX_TYPE);
                  VertexConsumer airArc = AIR_ARC_BUFFERS.getBuffer(AIR_ARC_TYPE);
                  VertexConsumer wideTrail = WIDE_TRAIL_BUFFERS.getBuffer(WIDE_TRAIL_TYPE);
                  VertexConsumer narrowTrail = NARROW_TRAIL_BUFFERS.getBuffer(NARROW_TRAIL_TYPE);
                  VertexConsumer fanStreak = FAN_STREAK_BUFFERS.getBuffer(FAN_STREAK_TYPE);
                  VertexConsumer impactRing = IMPACT_RING_BUFFERS.getBuffer(IMPACT_RING_TYPE);
                  VertexConsumer burstRing = BURST_RING_BUFFERS.getBuffer(BURST_RING_TYPE);
                  VertexConsumer shards = SPARK_SHARDS_BUFFERS.getBuffer(SPARK_SHARDS_TYPE);

                  for (AbstractStandEntity stand : activeStands) {
                     renderStandBarrage(
                        pose,
                        normal,
                        darkSpeed,
                        goldSpeed,
                        darkTrail,
                        airVortex,
                        airArc,
                        wideTrail,
                        narrowTrail,
                        fanStreak,
                        impactRing,
                        burstRing,
                        shards,
                        stand,
                        partialTick
                     );
                  }
               } finally {
                  DARK_SPEED_BUFFERS.endBatch(DARK_SPEED_TYPE);
                  GOLD_SPEED_BUFFERS.endBatch(GOLD_SPEED_TYPE);
                  DARK_TRAIL_BUFFERS.endBatch(DARK_TRAIL_TYPE);
                  AIR_VORTEX_BUFFERS.endBatch(AIR_VORTEX_TYPE);
                  AIR_ARC_BUFFERS.endBatch(AIR_ARC_TYPE);
                  WIDE_TRAIL_BUFFERS.endBatch(WIDE_TRAIL_TYPE);
                  NARROW_TRAIL_BUFFERS.endBatch(NARROW_TRAIL_TYPE);
                  FAN_STREAK_BUFFERS.endBatch(FAN_STREAK_TYPE);
                  IMPACT_RING_BUFFERS.endBatch(IMPACT_RING_TYPE);
                  BURST_RING_BUFFERS.endBatch(BURST_RING_TYPE);
                  SPARK_SHARDS_BUFFERS.endBatch(SPARK_SHARDS_TYPE);
                  stack.popPose();
               }
            }
         } else {
            RANDOM_BURSTS.clear();
         }
      }
   }

   private static void renderStandBarrage(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer darkSpeed,
      VertexConsumer goldSpeed,
      VertexConsumer darkTrail,
      VertexConsumer airVortex,
      VertexConsumer airArc,
      VertexConsumer wideTrail,
      VertexConsumer narrowTrail,
      VertexConsumer fanStreak,
      VertexConsumer impactRing,
      VertexConsumer burstRing,
      VertexConsumer shards,
      AbstractStandEntity stand,
      float partialTick
   ) {
      Player owner = stand.getOwnerPlayer();
      if (owner != null) {
         float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
         boolean kick = stand.getActionState() == StandActionState.KICK_RUSH;
         TheWorldBarrageVfx.BarragePalette palette = stand instanceof TuskStandEntity ? TUSK_PALETTE : THE_WORLD_PALETTE;
         TheWorldRushGeometry.RushFrame standFrame = TheWorldRushGeometry.renderFrame(owner, stand, partial, kick);
         Vec3 origin = standFrame.origin();
         Vec3 forward = standFrame.forward();
         Vec3 attackRight = safeDirection(new Vec3(-forward.z, 0.0, forward.x));
         Vec3 attackUp = kick ? safeDirection(attackRight.cross(forward)) : WORLD_UP;
         Vec3 impact = origin.add(forward.scale(4.0));
         float age = TuskTimeStopHitClientSupport.getBarrageVfxTime(stand, partialTick);
         float actionAge = TuskTimeStopHitClientSupport.getBarrageVfxActionAge(stand, partialTick);
         float globalAlpha = smoothStep(Mth.clamp(actionAge / 2.5F, 0.0F, 1.0F));
         int seed = stand.getId() * 73244475;
         renderStraightSpeedLines(pose, normal, darkSpeed, goldSpeed, origin, forward, attackRight, attackUp, age, seed, globalAlpha, palette);
         if (kick) {
            renderKickImpactRings(pose, normal, impactRing, impact, forward, attackRight, attackUp, age, seed, globalAlpha, palette);
         } else {
            double standFeetY = origin.y - (double)stand.getBbHeight() * 0.52;
            Vec3 groundImpact = new Vec3(impact.x, standFeetY + 0.055, impact.z);
            float airRadius = Math.max(16.0F, owner.getBbHeight() * 10.0F);
            renderDarkTrails(pose, normal, darkTrail, origin, forward, attackRight, attackUp, age, seed, globalAlpha, palette);
            renderLargeAir(pose, normal, airVortex, airArc, impact, groundImpact, forward, attackRight, attackUp, age, seed, airRadius, globalAlpha);
            renderGoldTrails(pose, normal, wideTrail, narrowTrail, origin, forward, attackRight, attackUp, age, seed, globalAlpha, palette);
            renderFanStreaks(pose, normal, fanStreak, origin, forward, attackRight, attackUp, age, seed, globalAlpha, palette);
            renderImpactLayers(
               pose, normal, impactRing, burstRing, shards, impact, forward, attackRight, attackUp, age, seed, stand.getId(), globalAlpha, palette
            );
         }
      }
   }

   private static boolean supportsBarrageVfx(AbstractStandEntity stand) {
      if (stand instanceof TheWorldStandEntity) {
         return true;
      } else {
         if (stand instanceof TuskStandEntity tusk && tusk.getAct() == 4) {
            return true;
         }

         return false;
      }
   }

   private static boolean isBarrageVfxRenderActive(AbstractStandEntity stand) {
      if (stand == null) {
         return false;
      } else {
         StandActionState action = stand.getActionState();
         return action == StandActionState.PUNCH_RUSH
            || action == StandActionState.KICK_RUSH
            || action == StandActionState.TUSK_ACT4_V_BARRAGE && TuskAct4VHitClientState.isBarrageVfxActive(stand);
      }
   }

   private static void renderStraightSpeedLines(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer darkConsumer,
      VertexConsumer goldConsumer,
      Vec3 origin,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int stream = 0; stream < 7; stream++) {
         float period = 3.55F;
         float shifted = age + (float)stream * 0.49F;
         int cycle = Mth.floor(shifted / period);
         float local = shifted - (float)cycle * period;
         float lifetime = 2.72F;
         if (!(local < 0.0F) && !(local >= lifetime)) {
            float progress = local / lifetime;
            float open = Mth.lerp(smoothStep(Mth.clamp(progress / 0.28F, 0.0F, 1.0F)), 0.045F, 1.0F);
            float envelope = smoothStep(Mth.clamp(progress / 0.1F, 0.0F, 1.0F)) * (1.0F - smoothStep(Mth.clamp((progress - 0.68F) / 0.32F, 0.0F, 1.0F)));
            float travel = Mth.lerp(smootherStep(progress), 0.72F, 3.12F);
            float side = Mth.lerp(hash01(seed, cycle, stream * 29 + 3), -1.42F, 1.42F);
            float vertical = Mth.lerp(hash01(seed, cycle, stream * 31 + 5), -1.02F, 1.18F);
            float roll = Mth.lerp(hash01(seed, cycle, stream * 37 + 7), -0.48F, 0.48F);
            Vec3 center = origin.add(forward.scale((double)travel)).add(right.scale((double)side)).add(up.scale((double)vertical));
            Vec3 rolledSide = rollAroundForward(right, up, roll);
            float sidewaysGrowth = Mth.lerp(smootherStep(progress), 0.1F, 1.0F);
            texturedQuad(
               pose,
               normal,
               darkConsumer,
               center,
               rolledSide,
               forward,
               2.18F,
               1.12F * open * sidewaysGrowth,
               1.5707964F,
               palette.darkR(),
               palette.darkG(),
               palette.darkB(),
               envelope * 0.8F * globalAlpha
            );
            texturedQuad(
               pose,
               normal,
               goldConsumer,
               center.add(up.scale(0.012)),
               rolledSide,
               forward,
               2.04F,
               0.88F * open * sidewaysGrowth,
               1.5707964F,
               palette.speedR(),
               palette.speedG(),
               palette.speedB(),
               envelope * (stream % 3 == 0 ? 0.62F : 0.34F) * globalAlpha
            );
         }
      }
   }

   private static void renderDarkTrails(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int lane = 0; lane < 5; lane++) {
         TheWorldBarrageVfx.TrailSample sample = trailSample(age, seed, lane + 91);
         if (sample.visible) {
            Vec3 center = trailCenter(origin, forward, right, up, sample);
            float shrink = Mth.lerp(sample.progress, 1.0F, 0.34F);
            Vec3 rolledSide = rollAroundForward(right, up, sample.roll);
            texturedQuad(
               pose,
               normal,
               consumer,
               center,
               rolledSide,
               forward,
               (sample.horizontal ? 0.86F : 0.64F) * sample.size * shrink,
               1.48F * sample.size * shrink,
               0.0F,
               palette.darkTrailR(),
               palette.darkTrailG(),
               palette.darkTrailB(),
               sample.alpha * 0.58F * globalAlpha
            );
         }
      }
   }

   private static void renderLargeAir(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer vortexConsumer,
      VertexConsumer arcConsumer,
      Vec3 impact,
      Vec3 groundImpact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float targetRadius,
      float globalAlpha
   ) {
      for (int stream = 0; stream < 18; stream++) {
         float lifetime = 8.6F + (float)stream * 0.29F;
         float raw = age / lifetime + (float)stream / 18.0F;
         int cycle = Mth.floor(raw);
         float progress = raw - (float)cycle;
         float growth = smootherStep(progress);
         float sizeVariation = Mth.lerp(hash01(seed, cycle, stream * 41 + 11), 0.88F, 1.08F);
         float radius = Mth.lerp(growth, targetRadius * 0.16F, targetRadius * sizeVariation);
         float envelope = (float)Math.pow((double)Math.max(0.0F, Mth.sin(progress * 3.1415927F)), 0.62);
         boolean groundPlane = hash01(seed, cycle, stream * 43 + 13) < 0.5F;
         boolean useVortex = hash01(seed, cycle, stream * 47 + 17) < 0.5F;
         float rotation = hash01(seed, cycle, stream * 53 + 19) * 6.2831855F + progress * (stream % 2 == 0 ? 0.34F : -0.29F);
         Vec3 center;
         Vec3 axisA;
         Vec3 axisB;
         if (groundPlane) {
            center = groundImpact.add(right.scale((double)Mth.lerp(hash01(seed, cycle, stream * 59 + 23), -0.65F, 0.65F)))
               .add(forward.scale((double)Mth.lerp(hash01(seed, cycle, stream * 61 + 29), -0.52F, 0.52F)));
            axisA = right;
            axisB = forward;
         } else {
            center = impact.add(right.scale((double)Mth.lerp(hash01(seed, cycle, stream * 67 + 31), -0.72F, 0.72F)))
               .add(up.scale((double)Mth.lerp(hash01(seed, cycle, stream * 71 + 37), -0.58F, 0.58F)));
            axisA = right;
            axisB = up;
         }

         texturedQuad(
            pose,
            normal,
            useVortex ? vortexConsumer : arcConsumer,
            center,
            axisA,
            axisB,
            radius,
            radius * Mth.lerp(hash01(seed, cycle, stream * 73 + 41), 0.82F, 1.12F),
            rotation,
            1.0F,
            0.98F,
            0.9F,
            envelope * 0.18F * globalAlpha
         );
      }
   }

   private static void renderGoldTrails(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer wideConsumer,
      VertexConsumer narrowConsumer,
      Vec3 origin,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int lane = 0; lane < 22; lane++) {
         TheWorldBarrageVfx.TrailSample sample = trailSample(age, seed, lane);
         if (sample.visible) {
            Vec3 center = trailCenter(origin, forward, right, up, sample);
            float shrink = Mth.lerp(sample.progress, 1.12F, 0.36F);
            float brightness = Mth.lerp(hash01(seed, sample.cycle, lane * 79 + 43), 0.72F, 1.0F);
            float red = palette.primaryR();
            float green = Mth.lerp(brightness, palette.trailGreenMin(), palette.trailGreenMax());
            float blue = Mth.lerp(brightness, palette.trailBlueMin(), palette.trailBlueMax());
            VertexConsumer consumer = sample.horizontal ? wideConsumer : narrowConsumer;
            Vec3 rolledSide = rollAroundForward(right, up, sample.roll);
            float halfWidth = (sample.horizontal ? 0.92F : 0.66F) * sample.size * shrink;
            float halfHeight = (sample.horizontal ? 1.58F : 1.48F) * sample.size * shrink;
            texturedQuad(pose, normal, consumer, center, rolledSide, forward, halfWidth, halfHeight, 0.0F, red, green, blue, sample.alpha * 0.98F * globalAlpha);
            texturedQuad(
               pose,
               normal,
               consumer,
               center.add(up.scale(0.014)),
               rolledSide,
               forward,
               halfWidth * 0.55F,
               halfHeight * 0.68F,
               0.0F,
               palette.trailCoreR(),
               palette.trailCoreG(),
               palette.trailCoreB(),
               sample.alpha * 0.42F * globalAlpha
            );
         }
      }
   }

   private static void renderFanStreaks(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 origin,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int stream = 0; stream < 5; stream++) {
         float period = 4.25F;
         float shifted = age + (float)stream * 0.83F;
         int cycle = Mth.floor(shifted / period);
         float local = shifted - (float)cycle * period;
         float lifetime = 2.95F;
         if (!(local < 0.0F) && !(local >= lifetime)) {
            float progress = local / lifetime;
            float open = Mth.lerp(smoothStep(Mth.clamp(progress / 0.36F, 0.0F, 1.0F)), 0.06F, 1.0F);
            float envelope = smoothStep(Mth.clamp(progress / 0.14F, 0.0F, 1.0F)) * (1.0F - smoothStep(Mth.clamp((progress - 0.62F) / 0.38F, 0.0F, 1.0F)));
            float travel = Mth.lerp(smootherStep(progress), 0.72F, 3.1F);
            float side = Mth.lerp(hash01(seed, cycle, stream * 83 + 47), -1.55F, 1.55F);
            float vertical = Mth.lerp(hash01(seed, cycle, stream * 89 + 53), -1.08F, 1.26F);
            float roll = Mth.lerp(hash01(seed, cycle, stream * 97 + 59), -0.52F, 0.52F);
            Vec3 center = origin.add(forward.scale((double)travel)).add(right.scale((double)side)).add(up.scale((double)vertical));
            Vec3 rolledSide = rollAroundForward(right, up, roll);
            float sidewaysGrowth = Mth.lerp(smootherStep(progress), 0.08F, 1.0F);
            texturedQuad(
               pose,
               normal,
               consumer,
               center,
               rolledSide,
               forward,
               1.72F,
               1.24F * open * sidewaysGrowth,
               1.5707964F,
               palette.fanR(),
               palette.fanG(),
               palette.fanB(),
               envelope * 0.86F * globalAlpha
            );
         }
      }
   }

   private static void renderImpactLayers(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer ringConsumer,
      VertexConsumer burstConsumer,
      VertexConsumer shardConsumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      int standId,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int stream = 0; stream < 7; stream++) {
         renderBrokenRing(pose, normal, ringConsumer, impact, forward, right, up, age, seed, stream, globalAlpha, palette);
      }

      TheWorldBarrageVfx.RandomBurstState burstState = RANDOM_BURSTS.computeIfAbsent(standId, ignored -> new TheWorldBarrageVfx.RandomBurstState(age, seed));
      renderOccasionalBurst(pose, normal, burstConsumer, impact, forward, right, up, age, burstState, globalAlpha, palette);
      renderCentralFlash(pose, normal, ringConsumer, impact, forward, right, up, age, seed, globalAlpha, palette);
      renderShards(pose, normal, shardConsumer, impact, forward, right, up, age, seed, globalAlpha, palette);
      renderChromaticEcho(pose, normal, ringConsumer, impact, forward, right, up, age, seed, globalAlpha, palette);
   }

   private static void renderKickImpactRings(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer ringConsumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int stream = 0; stream < 7; stream++) {
         renderBrokenRing(pose, normal, ringConsumer, impact, forward, right, up, age, seed, stream, globalAlpha, palette);
      }
   }

   private static void renderBrokenRing(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      int stream,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      float period = Mth.lerp(hash01(seed, stream, 197), 2.72F, 4.48F);
      float shifted = age + (float)stream * 0.73F + hash01(seed, stream, 199) * period;
      int cycle = Mth.floor(shifted / period);
      float local = shifted - (float)cycle * period;
      float lifetime = period * Mth.lerp(hash01(seed, stream, 211), 0.62F, 0.86F);
      if (!(local < 0.0F) && !(local >= lifetime)) {
         float progress = local / lifetime;
         int frame = Mth.clamp(Mth.floor(progress * 8.0F), 0, 7);
         float envelope = Mth.sin(progress * 3.1415927F);
         Vec3 center = impact.add(right.scale((double)Mth.lerp(hash01(seed, cycle, stream * 101 + 61), -1.44F, 1.44F)))
            .add(up.scale((double)Mth.lerp(hash01(seed, cycle, stream * 103 + 67), -1.04F, 1.04F)))
            .add(forward.scale((double)Mth.lerp(hash01(seed, cycle, stream * 107 + 71), -0.1F, 0.14F)));
         float baseRadius = Mth.lerp(hash01(seed, cycle, stream * 109 + 73), 1.08F, 1.53F);
         float radius = baseRadius * Mth.lerp(smootherStep(progress), 0.78F, 1.18F);
         float rotation = hash01(seed, cycle, stream * 113 + 79) * 6.2831855F + progress * (stream % 2 == 0 ? 0.13F : -0.11F);
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            center,
            right,
            up,
            radius,
            radius,
            rotation,
            frame,
            4,
            palette.primaryR(),
            palette.primaryG(),
            palette.primaryB(),
            envelope * 0.94F * globalAlpha
         );
      }
   }

   private static void renderOccasionalBurst(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      TheWorldBarrageVfx.RandomBurstState state,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      state.update(age);
      float local = age - state.activeStartAge;
      float lifetime = state.lifetime;
      if (!(local < 0.0F) && !(local >= lifetime)) {
         float progress = local / lifetime;
         int frame = Mth.clamp(Mth.floor(progress * 12.0F), 0, 11);
         float enter = smoothStep(Mth.clamp(progress / 0.14F, 0.0F, 1.0F));
         float exit = 1.0F - smoothStep(Mth.clamp((progress - 0.64F) / 0.36F, 0.0F, 1.0F));
         Vec3 center = impact.add(right.scale((double)state.sideOffset))
            .add(up.scale((double)state.upOffset))
            .add(forward.scale(0.035));
         float radius = Mth.lerp(smootherStep(progress), 0.82F, state.maxRadius);
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            center,
            right,
            up,
            radius,
            radius,
            state.rotation,
            frame,
            4,
            palette.paleR(),
            palette.paleG(),
            palette.paleB(),
            enter * exit * 0.78F * globalAlpha
         );
      }
   }

   private static void renderCentralFlash(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      float period = 1.32F;
      int cycle = Mth.floor(age / period);
      float local = age - (float)cycle * period;
      float lifetime = 0.72F;
      if (!(local < 0.0F) && !(local >= lifetime)) {
         float progress = local / lifetime;
         float envelope = 1.0F - smootherStep(progress);
         Vec3 center = impact.add(right.scale((double)Mth.lerp(hash01(seed, cycle, 149), -0.27F, 0.27F)))
            .add(up.scale((double)Mth.lerp(hash01(seed, cycle, 151), -0.34F, 0.34F)))
            .add(forward.scale(0.045));
         float outer = Mth.lerp(smootherStep(progress), 0.28F, 0.68F);
         float rotation = hash01(seed, cycle, 157) * 6.2831855F;
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            center,
            right,
            up,
            outer,
            outer,
            rotation,
            1,
            4,
            palette.primaryR(),
            palette.primaryG(),
            palette.primaryB(),
            envelope * 0.94F * globalAlpha
         );
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            center.add(forward.scale(0.01)),
            right,
            up,
            outer * 0.52F,
            outer * 0.52F,
            -rotation,
            1,
            4,
            palette.flashCoreR(),
            palette.flashCoreG(),
            palette.flashCoreB(),
            envelope * globalAlpha
         );
      }
   }

   private static void renderShards(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      for (int stream = 0; stream < 2; stream++) {
         float period = 3.2F;
         float shifted = age + (float)stream * 1.55F;
         int cycle = Mth.floor(shifted / period);
         float local = shifted - (float)cycle * period;
         float lifetime = 1.65F;
         if (!(local < 0.0F) && !(local >= lifetime)) {
            float progress = local / lifetime;
            float envelope = Mth.sin(progress * 3.1415927F);
            Vec3 center = impact.add(right.scale((double)Mth.lerp(hash01(seed, cycle, stream * 163 + 83), -0.52F, 0.52F)))
               .add(up.scale((double)Mth.lerp(hash01(seed, cycle, stream * 167 + 89), -0.72F, 0.72F)))
               .add(forward.scale(0.06));
            float radius = Mth.lerp(smootherStep(progress), 0.48F, 1.08F);
            texturedQuad(
               pose,
               normal,
               consumer,
               center,
               right,
               up,
               radius,
               radius,
               hash01(seed, cycle, stream * 173 + 97) * 6.2831855F + progress * 0.22F,
               palette.paleR(),
               palette.paleG(),
               palette.paleB(),
               envelope * 0.58F * globalAlpha
            );
         }
      }
   }

   private static void renderChromaticEcho(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      float age,
      int seed,
      float globalAlpha,
      TheWorldBarrageVfx.BarragePalette palette
   ) {
      float period = 14.0F;
      int cycle = Mth.floor(age / period);
      float local = age - (float)cycle * period;
      if (!(local < 0.0F) && !(local >= 1.55F)) {
         float progress = local / 1.55F;
         float envelope = Mth.sin(progress * 3.1415927F) * 0.26F * globalAlpha;
         float radius = Mth.lerp(progress, 0.82F, 1.32F);
         float rotation = hash01(seed, cycle, 181) * 6.2831855F;
         int frame = Mth.clamp(3 + Mth.floor(progress * 3.0F), 3, 5);
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            impact.add(right.scale(-0.052)).add(up.scale(0.015)).add(forward.scale(0.065)),
            right,
            up,
            radius,
            radius,
            rotation,
            frame,
            4,
            palette.echoOneR(),
            palette.echoOneG(),
            palette.echoOneB(),
            envelope
         );
         texturedSpriteFrame(
            pose,
            normal,
            consumer,
            impact.add(right.scale(0.052)).add(up.scale(-0.015)).add(forward.scale(0.07)),
            right,
            up,
            radius,
            radius,
            rotation,
            frame,
            4,
            palette.echoTwoR(),
            palette.echoTwoG(),
            palette.echoTwoB(),
            envelope
         );
      }
   }

   private static TheWorldBarrageVfx.TrailSample trailSample(float age, int seed, int lane) {
      float speed = Mth.lerp(hash01(seed, lane, 191), 0.31F, 0.49F);
      float raw = age * speed + (float)lane * 0.317F + hash01(seed, lane, 193);
      int cycle = Mth.floor(raw);
      float phase = raw - (float)cycle;
      if (!(phase < 0.035F) && !(phase > 0.88F)) {
         float progress = smootherStep((phase - 0.035F) / 0.845F);
         float enter = smoothStep(Mth.clamp((phase - 0.035F) / 0.1F, 0.0F, 1.0F));
         float exit = 1.0F - smoothStep(Mth.clamp((phase - 0.56F) / 0.32F, 0.0F, 1.0F));
         float alpha = Mth.lerp(hash01(seed, cycle, lane * 197 + 101), 0.58F, 0.96F) * enter * exit;
         float side = Mth.lerp(hash01(seed, cycle, lane * 199 + 103), -1.62F, 1.62F);
         float up = Mth.lerp(hash01(seed, cycle, lane * 211 + 107), -1.2F, 1.34F);
         boolean horizontal = hash01(seed, cycle, lane * 223 + 109) < 0.52F;
         float baseRoll = horizontal ? 0.0F : 1.5707964F;
         float tilt = Mth.lerp(hash01(seed, cycle, lane * 227 + 113), -0.58F, 0.58F);
         float size = Mth.lerp(hash01(seed, cycle, lane * 229 + 127), 0.9F, 1.38F);
         return new TheWorldBarrageVfx.TrailSample(true, cycle, progress, alpha, side, up, baseRoll + tilt, size, horizontal);
      } else {
         return TheWorldBarrageVfx.TrailSample.hidden(cycle);
      }
   }

   private static Vec3 trailCenter(Vec3 origin, Vec3 forward, Vec3 right, Vec3 up, TheWorldBarrageVfx.TrailSample sample) {
      return origin.add(forward.scale((double)Mth.lerp(sample.progress, 0.44F, 3.12F)))
         .add(right.scale((double)sample.side))
         .add(up.scale((double)sample.up));
   }

   private static void texturedSpriteFrame(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      int frame,
      int columns,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      int safeColumns = Math.max(1, columns);
      int safeFrame = Math.max(0, frame);
      int column = safeFrame % safeColumns;
      int row = safeFrame / safeColumns;
      float unit = 1.0F / (float)safeColumns;
      texturedQuadUv(
         pose,
         normal,
         consumer,
         center,
         axisA,
         axisB,
         halfWidth,
         halfHeight,
         rotation,
         (float)column * unit,
         (float)row * unit,
         (float)(column + 1) * unit,
         (float)(row + 1) * unit,
         red,
         green,
         blue,
         alpha
      );
   }

   private static void texturedQuad(
      Matrix4f pose,
      Matrix3f normal,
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
      texturedQuadUv(pose, normal, consumer, center, axisA, axisB, halfWidth, halfHeight, rotation, 0.0F, 0.0F, 1.0F, 1.0F, red, green, blue, alpha);
   }

   private static void texturedQuadUv(
      Matrix4f pose,
      Matrix3f normalMatrix,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 axisA,
      Vec3 axisB,
      float halfWidth,
      float halfHeight,
      float rotation,
      float u0,
      float v0,
      float u1,
      float v1,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (!(halfWidth <= 0.001F) && !(halfHeight <= 0.001F) && !(alpha <= 0.001F)) {
         Vec3 baseA = safeDirection(axisA);
         Vec3 baseB = safeDirection(axisB);
         Vec3 quadRight = safeDirection(baseA.scale((double)Mth.cos(rotation)).add(baseB.scale((double)Mth.sin(rotation))));
         Vec3 quadUp = safeDirection(baseB.scale((double)Mth.cos(rotation)).subtract(baseA.scale((double)Mth.sin(rotation))));
         Vec3 faceNormal = safeDirection(quadRight.cross(quadUp));
         Vec3 rightSize = quadRight.scale((double)halfWidth);
         Vec3 upSize = quadUp.scale((double)halfHeight);
         texturedVertex(pose, normalMatrix, consumer, center.subtract(rightSize).add(upSize), u0, v0, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.add(rightSize).add(upSize), u1, v0, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.add(rightSize).subtract(upSize), u1, v1, faceNormal, red, green, blue, alpha);
         texturedVertex(pose, normalMatrix, consumer, center.subtract(rightSize).subtract(upSize), u0, v1, faceNormal, red, green, blue, alpha);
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

   private static Vec3 interpolatedPosition(Player player, float partialTick) {
      float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)partial, player.xOld, player.getX()),
         Mth.lerp((double)partial, player.yOld, player.getY()),
         Mth.lerp((double)partial, player.zOld, player.getZ())
      );
   }

   private static Vec3 rollAroundForward(Vec3 right, Vec3 up, float roll) {
      return safeDirection(right.scale((double)Mth.cos(roll)).add(up.scale((double)Mth.sin(roll))));
   }

   private static Vec3 safeDirection(Vec3 vector) {
      return vector.lengthSqr() < 1.0E-8 ? new Vec3(1.0, 0.0, 0.0) : vector.normalize();
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float smootherStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
   }

   private static float hash01(int a, int b, int c) {
      int value = a * 521288629 ^ b * 1821285621 ^ c * -1640531527;
      value ^= value >>> 16;
      value *= 2146121005;
      value ^= value >>> 15;
      value *= -2073254261;
      value ^= value >>> 16;
      return (float)(value & 16777215) / 1.6777215E7F;
   }

   private static record BarragePalette(
      float primaryR,
      float primaryG,
      float primaryB,
      float paleR,
      float paleG,
      float paleB,
      float darkR,
      float darkG,
      float darkB,
      float darkTrailR,
      float darkTrailG,
      float darkTrailB,
      float speedR,
      float speedG,
      float speedB,
      float fanR,
      float fanG,
      float fanB,
      float trailCoreR,
      float trailCoreG,
      float trailCoreB,
      float flashCoreR,
      float flashCoreG,
      float flashCoreB,
      float trailGreenMin,
      float trailGreenMax,
      float trailBlueMin,
      float trailBlueMax,
      float echoOneR,
      float echoOneG,
      float echoOneB,
      float echoTwoR,
      float echoTwoG,
      float echoTwoB
   ) {
   }

   private static final class RandomBurstState {
      private final Random random;
      private float lastAge;
      private float nextBurstAge;
      private float activeStartAge = -10000.0F;
      private float lifetime = 9.6F;
      private float maxRadius = 6.3F;
      private float rotation;
      private float sideOffset;
      private float upOffset;

      private RandomBurstState(float age, int seed) {
         long mixedSeed = System.nanoTime() ^ (long)seed << 32 ^ Double.doubleToLongBits(Math.random());
         this.random = new Random(mixedSeed);
         this.lastAge = age;
         this.nextBurstAge = age + this.randomRange(0.7F, 8.5F);
      }

      private void update(float age) {
         if (age < this.lastAge - 1.0F) {
            this.activeStartAge = -10000.0F;
            this.nextBurstAge = age + this.randomRange(0.7F, 8.5F);
         }

         this.lastAge = age;
         if (!(age < this.nextBurstAge)) {
            this.activeStartAge = age;
            this.lifetime = this.randomRange(7.8F, 12.8F);
            this.maxRadius = this.randomRange(5.475F, 8.025F);
            this.rotation = this.randomRange(0.0F, 6.2831855F);
            this.sideOffset = this.randomRange(-1.24F, 1.24F);
            this.upOffset = this.randomRange(-0.96F, 0.96F);
            float shaped = (float)Math.pow((double)this.random.nextFloat(), 0.72);
            this.nextBurstAge = age + 3.8F + shaped * 31.0F;
         }
      }

      private float randomRange(float min, float max) {
         return Mth.lerp(this.random.nextFloat(), min, max);
      }
   }

   private static record TrailSample(boolean visible, int cycle, float progress, float alpha, float side, float up, float roll, float size, boolean horizontal) {
      private static TheWorldBarrageVfx.TrailSample hidden(int cycle) {
         return new TheWorldBarrageVfx.TrailSample(false, cycle, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, true);
      }
   }

   public static final class VfxRenderType extends RenderType {
      private VfxRenderType(
         String name, VertexFormat format, Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState
      ) {
         super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
         throw new IllegalStateException("VfxRenderType is a static RenderType factory");
      }

      public static RenderType createSeeThroughTranslucent(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 512, false, true, state);
      }

      public static RenderType createSeeThroughGlow(String name, ResourceLocation texture) {
         CompositeState state = CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
            .setTextureState(new TextureStateShard(texture, true, false))
            .setTransparencyState(ADDITIVE_TRANSPARENCY)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setDepthTestState(LEQUAL_DEPTH_TEST)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false);
         return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, Mode.QUADS, 512, false, true, state);
      }
   }
}
