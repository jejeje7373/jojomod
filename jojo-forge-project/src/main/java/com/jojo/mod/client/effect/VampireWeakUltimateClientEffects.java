package com.jojo.mod.client.effect;

import com.jojo.mod.client.camera.VampireFreezerHandAnchor;
import com.jojo.mod.network.S2CVampireWeakUltimatePacket;
import com.jojo.mod.vampire.config.VampireWeakUltimateTuning;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.RenderPlayerEvent.Post;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireWeakUltimateClientEffects {
   private static final int WAVE_BANDS = 11;
   private static final int WAVE_MIN_SEGMENTS = 18;
   private static final int WAVE_SEGMENT_STEP = 6;
   private static final float WAVE_INNER_RADIUS_RATIO = 0.28F;
   private static final float WAVE_DOT_MIN_FILL = 0.13F;
   private static final float WAVE_DOT_MAX_FILL = 0.46F;
   private static final float CINEMATIC_BAR_GUI_Z = 520.0F;
   private static final Map<Integer, VampireWeakUltimateClientEffects.ActiveEffect> ACTIVE = new HashMap<>();
   private static final Map<Integer, VampireWeakUltimateClientEffects.SavedPose> SAVED_POSES = new HashMap<>();

   private VampireWeakUltimateClientEffects() {
   }

   public static void start(S2CVampireWeakUltimatePacket packet) {
      if (packet.durationTicks() <= 0) {
         VampireWeakUltimateClientEffects.ActiveEffect removed = ACTIVE.remove(packet.casterId());
         SAVED_POSES.remove(packet.casterId());
         if (removed != null && removed.targetId >= 0) {
            SAVED_POSES.remove(removed.targetId);
         }
      } else {
         ACTIVE.put(
            packet.casterId(),
            new VampireWeakUltimateClientEffects.ActiveEffect(packet.targetId(), packet.durationTicks(), packet.randomSeed(), packet.startGameTime())
         );
      }
   }

   public static boolean isActiveForCaster(Player player) {
      return player != null && ACTIVE.containsKey(player.getId());
   }

   public static boolean isWeakFrozenTarget(int entityId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return false;
      } else {
         long now = minecraft.level.getGameTime();

         for (VampireWeakUltimateClientEffects.ActiveEffect effect : ACTIVE.values()) {
            if (effect.targetId == entityId) {
               float age = effect.age(now, 0.0F);
               boolean initialIce = age >= 18.0F && age < 53.0F;
               boolean refrozenIce = age >= 65.0F && age < 345.0F;
               if (initialIce || refrozenIce) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public static boolean isLocalInputLocked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         int localId = minecraft.player.getId();
         VampireWeakUltimateClientEffects.ActiveEffect localCasterEffect = ACTIVE.get(localId);
         if (localCasterEffect != null && localCasterEffect.targetId >= 0) {
            return minecraft.level == null ? false : localCasterEffect.age(minecraft.level.getGameTime(), 0.0F) < 400.0F;
         } else {
            for (VampireWeakUltimateClientEffects.ActiveEffect effect : ACTIVE.values()) {
               if (effect.targetId >= 0 && effect.targetId == localId) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public static VampireWeakUltimateClientEffects.CinematicView getLocalCinematicView(float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         VampireWeakUltimateClientEffects.ActiveEffect effect = ACTIVE.get(minecraft.player.getId());
         if (effect != null && effect.targetId >= 0) {
            if (minecraft.level.getEntity(effect.targetId) instanceof LivingEntity target && target.isAlive()) {
               return new VampireWeakUltimateClientEffects.CinematicView(
                  minecraft.player, target, effect.age(minecraft.level.getGameTime(), partialTick), effect.seed, effect.punchSchedule
               );
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static float getLocalCinematicBarAmount(float partialTick) {
      VampireWeakUltimateClientEffects.CinematicView view = getLocalCinematicView(partialTick);
      if (view == null) {
         return 0.0F;
      } else {
         float age = view.age();
         if (age < 0.0F || age >= 420.0F) {
            return 0.0F;
         } else if (age < 8.0F) {
            return smoothStep(age / Math.max(1.0F, 8.0F));
         } else {
            return age < 400.0F ? 1.0F : 1.0F - smoothStep((age - 400.0F) / Math.max(1.0F, 20.0F));
         }
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
            SAVED_POSES.clear();
         } else {
            Iterator<Entry<Integer, VampireWeakUltimateClientEffects.ActiveEffect>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<Integer, VampireWeakUltimateClientEffects.ActiveEffect> entry = iterator.next();
               VampireWeakUltimateClientEffects.ActiveEffect effect = entry.getValue();
               effect.remainingTicks--;
               long synchronizedAge = Math.max(0L, minecraft.level.getGameTime() - effect.startGameTime + 1L);
               if (effect.targetId >= 0 && !effect.initialShatterSpawned && synchronizedAge >= 53L) {
                  effect.initialShatterSpawned = true;
                  VampireFrozenClientEffects.spawnWeakShatter(effect.targetId);
               }

               if (effect.targetId >= 0 && !effect.finalShatterSpawned && synchronizedAge >= 345L) {
                  effect.finalShatterSpawned = true;
                  VampireFrozenClientEffects.spawnWeakShatter(effect.targetId);
               }

               if (effect.remainingTicks <= 0 || synchronizedAge >= (long)effect.durationTicks + 2L) {
                  iterator.remove();
                  SAVED_POSES.remove(entry.getKey());
                  SAVED_POSES.remove(effect.targetId);
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      Player player = event.getEntity();
      VampireWeakUltimateClientEffects.FacingOverride facing = resolveFacingOverride(player);
      if (facing != null) {
         SAVED_POSES.put(player.getId(), VampireWeakUltimateClientEffects.SavedPose.capture(player));
         applyRenderOnlyFacing(player, facing.yaw(), facing.pitch());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      Player player = event.getEntity();
      VampireWeakUltimateClientEffects.SavedPose savedPose = SAVED_POSES.remove(player.getId());
      if (savedPose != null) {
         savedPose.restore(player);
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES && !ACTIVE.isEmpty()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null) {
            Camera camera = minecraft.gameRenderer.getMainCamera();
            Vec3 cameraPosition = camera.getPosition();
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

            try {
               Matrix4f pose = poseStack.last().pose();
               BufferSource buffers = minecraft.renderBuffers().bufferSource();
               RenderType renderType = RenderType.debugQuads();
               VertexConsumer consumer = buffers.getBuffer(renderType);
               float partialTick = event.getPartialTick();

               for (Entry<Integer, VampireWeakUltimateClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
                  VampireWeakUltimateClientEffects.ActiveEffect effect = entry.getValue();
                  if (effect.targetId >= 0) {
                     Entity caster = minecraft.level.getEntity(entry.getKey());
                     if (caster != null && minecraft.level.getEntity(effect.targetId) instanceof LivingEntity target) {
                        float age = effect.age(minecraft.level.getGameTime(), partialTick);
                        renderWeakWorldEffects(pose, consumer, caster, target, effect, age, partialTick, cameraPosition);
                     }
                  }
               }

               buffers.endBatch(renderType);
            } finally {
               poseStack.popPose();
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
      float amount = getLocalCinematicBarAmount(Minecraft.getInstance().getFrameTime());
      if (!(amount <= 0.001F)) {
         renderCinematicBars(event.getGuiGraphics(), amount);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderOverlayPre(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
      if (!(getLocalCinematicBarAmount(event.getPartialTick()) <= 0.001F)
         && event.getOverlay() != null
         && event.getOverlay().id() != null
         && "crosshair".equals(event.getOverlay().id().getPath())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   private static void renderCinematicBars(GuiGraphics graphics, float amount) {
      Minecraft minecraft = Minecraft.getInstance();
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      int fullHeight = Math.max(1, Math.round((float)height * 0.14F));
      float progress = smoothStep(amount);
      int topY = Math.round((float)(-fullHeight) + (float)fullHeight * progress);
      int bottomY = Math.round((float)height - (float)fullHeight * progress);
      PoseStack stack = graphics.pose();
      stack.pushPose();
      stack.translate(0.0F, 0.0F, 520.0F);
      graphics.fill(0, topY, width, topY + fullHeight, -16777216);
      graphics.fill(0, bottomY, width, bottomY + fullHeight, -16777216);
      stack.popPose();
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      ACTIVE.clear();
      SAVED_POSES.clear();
   }

   private static void renderWeakWorldEffects(
      Matrix4f pose,
      VertexConsumer consumer,
      Entity caster,
      LivingEntity target,
      VampireWeakUltimateClientEffects.ActiveEffect effect,
      float age,
      float partialTick,
      Vec3 cameraPosition
   ) {
      Vec3 casterFeet = interpolatedPosition(caster, partialTick);
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 casterChest = casterFeet.add(0.0, Math.max(1.0, (double)caster.getBbHeight() * 0.66), 0.0);
      Vec3 targetChest = targetFeet.add(0.0, Math.max(0.72, (double)target.getBbHeight() * 0.58), 0.0);
      Vec3 forward = horizontalDirection(casterFeet, targetFeet);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 targetFrontNormal = casterFeet.subtract(targetFeet);
      targetFrontNormal = horizontalDirection(Vec3.ZERO, targetFrontNormal);
      Vec3 targetWaveRight = up.cross(targetFrontNormal).normalize();
      float initialAge = age - 53.0F;
      if (initialAge >= -0.35F && initialAge <= 12.0F) {
         Vec3 hand = resolveRightHand(caster, casterChest, forward, right);
         float progress = Mth.clamp((initialAge + 0.35F) / 11.0F, 0.0F, 1.0F);
         float radius = quantize(Mth.lerp(progress, 0.16F, 1.52F));
         float alpha = (1.0F - smoothStep(progress)) * 0.92F;
         renderGradientWave(pose, consumer, hand.add(forward.scale(0.14)), right, up, radius, alpha, 0.78F, 0.97F, 1.0F);
      }

      float refreezeAge = age - 65.0F;
      if (refreezeAge >= 0.0F && refreezeAge <= 12.0F) {
         float progress = Mth.clamp(refreezeAge / 12.0F, 0.0F, 1.0F);
         float radius = quantize(Mth.lerp(progress, 1.18F, 0.18F));
         float alpha = Mth.sin(progress * 3.1415927F) * 0.72F;
         renderGradientWave(pose, consumer, targetChest.add(targetFrontNormal.scale(0.2)), targetWaveRight, up, radius, alpha, 0.64F, 0.92F, 1.0F);
      }

      int[] majorHitTicks = VampireWeakUltimateTuning.majorHitTicks();

      for (int i = 0; i < majorHitTicks.length; i++) {
         float hitAge = age - (float)majorHitTicks[i];
         if (!(hitAge < 0.0F) && !(hitAge > 10.0F)) {
            RandomSource random = RandomSource.create(effect.seed ^ -3335678366873096957L * ((long)i + 1L));
            double bodyX = (double)(randomRange(random, -0.22F, 0.22F) * target.getBbWidth());
            double bodyY = (double)(randomRange(random, -0.24F, 0.3F) * target.getBbHeight());
            Vec3 impact = targetChest.add(targetWaveRight.scale(bodyX)).add(up.scale(bodyY)).add(targetFrontNormal.scale(0.23));
            float progress = Mth.clamp(hitAge / 10.0F, 0.0F, 1.0F);
            float radius = quantize(Mth.lerp(progress, 0.14F, 1.22F));
            float alpha = (1.0F - smoothStep(progress)) * 0.9F;
            renderGradientWave(pose, consumer, impact, targetWaveRight, up, radius, alpha, 0.84F, 0.98F, 1.0F);
         }
      }

      for (int ix = 0; ix < effect.punchSchedule.length; ix++) {
         float pulseAge = age - (float)effect.punchSchedule[ix];
         if (!(pulseAge < 0.0F) && !(pulseAge > 8.0F)) {
            RandomSource random = RandomSource.create(effect.seed ^ -7046029254386353131L * ((long)ix + 1L));
            double bodyX = (double)(randomRange(random, -0.34F, 0.34F) * target.getBbWidth());
            double bodyY = (double)(randomRange(random, -0.34F, 0.38F) * target.getBbHeight());
            Vec3 impact = targetChest.add(targetWaveRight.scale(bodyX)).add(up.scale(bodyY)).add(targetFrontNormal.scale(0.22));
            float progress = Mth.clamp(pulseAge / 8.0F, 0.0F, 1.0F);
            float radius = quantize(Mth.lerp(progress, 0.1F, 0.78F));
            float alpha = (1.0F - smoothStep(progress)) * 0.78F;
            renderGradientWave(pose, consumer, impact, targetWaveRight, up, radius, alpha, 0.76F, 0.96F, 1.0F);
            if (pulseAge <= 5.0F) {
               renderPunchAfterimages(pose, consumer, casterChest, impact, forward, right, up, cameraPosition, random, pulseAge, ix);
            }
         }
      }

      float finalAge = age - 345.0F;
      if (finalAge >= -0.25F && finalAge <= 18.0F) {
         float progress = Mth.clamp((finalAge + 0.25F) / 17.0F, 0.0F, 1.0F);
         float radius = quantize(Mth.lerp(progress, 0.32F, 2.75F));
         float alpha = (1.0F - smoothStep(progress)) * 0.96F;
         renderGradientWave(pose, consumer, targetChest.add(targetFrontNormal.scale(0.26)), targetWaveRight, up, radius, alpha, 0.9F, 0.99F, 1.0F);
      }
   }

   private static void renderPunchAfterimages(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 casterChest,
      Vec3 impact,
      Vec3 forward,
      Vec3 right,
      Vec3 up,
      Vec3 cameraPosition,
      RandomSource random,
      float age,
      int punchIndex
   ) {
      float life = Mth.clamp(age / 5.0F, 0.0F, 1.0F);
      float alpha = (1.0F - smoothStep(life)) * 0.64F;
      int handCount = punchIndex % 3 == 0 ? 3 : 2;

      for (int hand = 0; hand < handCount; hand++) {
         double sideSign = (punchIndex + hand & 1) == 0 ? 1.0 : -1.0;
         Vec3 start = casterChest.add(right.scale(sideSign * (double)randomRange(random, 0.28F, 0.64F)))
            .add(up.scale((double)randomRange(random, -0.36F, 0.42F)))
            .add(forward.scale((double)randomRange(random, -0.12F, 0.18F)));
         Vec3 end = impact.add(right.scale((double)randomRange(random, -0.18F, 0.18F)))
            .add(up.scale((double)randomRange(random, -0.14F, 0.14F)));
         float trailAlpha = alpha * (1.0F - (float)hand * 0.17F);
         renderTaperedHandTrail(pose, consumer, start, end, cameraPosition, 0.07F + (float)hand * 0.012F, 0.145F + (float)hand * 0.014F, trailAlpha);
         renderFistSquare(pose, consumer, end, cameraPosition, 0.115F + (float)hand * 0.012F, Math.min(0.82F, trailAlpha * 1.18F));
      }
   }

   private static void renderTaperedHandTrail(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 cameraPosition, float startHalfWidth, float endHalfWidth, float alpha
   ) {
      Vec3 along = end.subtract(start);
      if (!(along.lengthSqr() < 1.0E-7) && !(alpha <= 0.001F)) {
         along = along.normalize();
         Vec3 toCamera = cameraPosition.subtract(start.add(end).scale(0.5));
         Vec3 side = along.cross(toCamera);
         if (side.lengthSqr() < 1.0E-7) {
            side = along.cross(new Vec3(0.0, 1.0, 0.0));
         }

         side = side.normalize();
         Vec3 startWidth = side.scale((double)startHalfWidth);
         Vec3 endWidth = side.scale((double)endHalfWidth);
         solidVertex(pose, consumer, start.subtract(startWidth), 0.66F, 0.9F, 1.0F, alpha * 0.36F);
         solidVertex(pose, consumer, end.subtract(endWidth), 0.9F, 0.99F, 1.0F, alpha);
         solidVertex(pose, consumer, end.add(endWidth), 0.9F, 0.99F, 1.0F, alpha);
         solidVertex(pose, consumer, start.add(startWidth), 0.66F, 0.9F, 1.0F, alpha * 0.36F);
      }
   }

   private static void renderFistSquare(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 cameraPosition, float halfSize, float alpha) {
      Vec3 normal = cameraPosition.subtract(center);
      if (normal.lengthSqr() < 1.0E-7) {
         normal = new Vec3(0.0, 0.0, 1.0);
      } else {
         normal = normal.normalize();
      }

      Vec3 right = new Vec3(0.0, 1.0, 0.0).cross(normal);
      if (right.lengthSqr() < 1.0E-7) {
         right = new Vec3(1.0, 0.0, 0.0);
      } else {
         right = right.normalize();
      }

      Vec3 up = normal.cross(right).normalize();
      Vec3 r = right.scale((double)halfSize);
      Vec3 u = up.scale((double)halfSize);
      solidVertex(pose, consumer, center.subtract(r).add(u), 0.96F, 1.0F, 1.0F, alpha);
      solidVertex(pose, consumer, center.subtract(r).subtract(u), 0.82F, 0.96F, 1.0F, alpha);
      solidVertex(pose, consumer, center.add(r).subtract(u), 0.82F, 0.96F, 1.0F, alpha);
      solidVertex(pose, consumer, center.add(r).add(u), 0.96F, 1.0F, 1.0F, alpha);
   }

   private static void renderGradientWave(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 planeRight,
      Vec3 planeUp,
      float radius,
      float alpha,
      float ignoredRed,
      float ignoredGreen,
      float ignoredBlue
   ) {
      if (!(radius <= 0.005F) && !(alpha <= 0.001F)) {
         Vec3 right = safeDirection(planeRight, new Vec3(1.0, 0.0, 0.0));
         Vec3 up = safeDirection(planeUp, new Vec3(0.0, 1.0, 0.0));
         float usableRadius = radius * 0.72F;
         float radialStep = usableRadius / (float)Math.max(1, 10);

         for (int band = 0; band < 11; band++) {
            float outward = (float)band / (float)Math.max(1, 10);
            float easedOutward = smoothStep(outward);
            float radiusRatio = Mth.lerp(outward, 0.28F, 1.0F);
            float ringRadius = Math.max(0.03125F, quantize(radius * radiusRatio));
            int segments = 18 + band * 6;
            float fill = Mth.lerp(easedOutward, 0.13F, 0.46F);
            float dotHalfSize = Math.max(0.015625F, quantize(Math.max(radialStep * fill, radius * 0.012F)));
            float ringAlpha = alpha * Mth.lerp(easedOutward, 0.1F, 0.98F);
            float white = 1.0F;
            float phase = (band & 1) == 0 ? 3.1415927F / (float)segments : 0.0F;

            for (int segment = 0; segment < segments; segment++) {
               float angle = 6.2831855F * (float)segment / (float)segments + phase;
               double localRight = (double)quantize(Mth.cos(angle) * ringRadius);
               double localUp = (double)quantize(Mth.sin(angle) * ringRadius);
               Vec3 dotCenter = center.add(right.scale(localRight)).add(up.scale(localUp));
               float irregular = 0.9F + 0.1F * Mth.sin(angle * 5.0F + (float)band * 0.83F);
               renderPixelQuad(pose, consumer, dotCenter, right, up, dotHalfSize * irregular, white, white, white, ringAlpha);
            }
         }
      }
   }

   private static void renderPixelQuad(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, float halfSize, float red, float green, float blue, float alpha
   ) {
      Vec3 r = right.scale((double)halfSize);
      Vec3 u = up.scale((double)halfSize);
      solidVertex(pose, consumer, center.subtract(r).add(u), red, green, blue, alpha);
      solidVertex(pose, consumer, center.subtract(r).subtract(u), red, green, blue, alpha);
      solidVertex(pose, consumer, center.add(r).subtract(u), red, green, blue, alpha);
      solidVertex(pose, consumer, center.add(r).add(u), red, green, blue, alpha);
   }

   private static void solidVertex(Matrix4f pose, VertexConsumer consumer, Vec3 position, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)position.x, (float)position.y, (float)position.z)
         .color(red, green, blue, Mth.clamp(alpha, 0.0F, 1.0F))
         .endVertex();
   }

   private static Vec3 resolveRightHand(Entity caster, Vec3 fallbackChest, Vec3 forward, Vec3 right) {
      if (caster instanceof Player player) {
         VampireFreezerHandAnchor.HandTransform transform = VampireFreezerHandAnchor.getFreshRightHandTransform(player);
         if (transform != null && transform.position() != null) {
            return transform.position();
         }
      }

      return fallbackChest.add(right.scale(-0.34)).add(forward.scale(0.48));
   }

   private static VampireWeakUltimateClientEffects.FacingOverride resolveFacingOverride(Player player) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && player != null) {
         VampireWeakUltimateClientEffects.ActiveEffect casterEffect = ACTIVE.get(player.getId());
         if (casterEffect != null && casterEffect.targetId >= 0) {
            float age = casterEffect.age(minecraft.level.getGameTime(), 1.0F);
            if (age >= 400.0F) {
               return null;
            } else {
               if (minecraft.level.getEntity(casterEffect.targetId) instanceof LivingEntity target && target.isAlive()) {
                  float faceTargetYaw = yawToward(player.position(), target.position(), player.getYRot());
                  float yaw = ownerTurnYaw(faceTargetYaw, age);
                  float pitch = age < 320.0F ? pitchToward(player.getEyePosition(1.0F), target.getEyePosition(1.0F), 0.0F) : 0.0F;
                  return new VampireWeakUltimateClientEffects.FacingOverride(yaw, pitch);
               }

               return null;
            }
         } else {
            for (Entry<Integer, VampireWeakUltimateClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
               VampireWeakUltimateClientEffects.ActiveEffect effect = entry.getValue();
               if (effect.targetId == player.getId() && minecraft.level.getEntity(entry.getKey()) instanceof LivingEntity caster && caster.isAlive()) {
                  return new VampireWeakUltimateClientEffects.FacingOverride(
                     yawToward(player.position(), caster.position(), player.getYRot()), pitchToward(player.getEyePosition(1.0F), caster.getEyePosition(1.0F), 0.0F)
                  );
               }
            }

            return null;
         }
      } else {
         return null;
      }
   }

   private static float ownerTurnYaw(float faceTargetYaw, float age) {
      if (age <= 320.0F) {
         return faceTargetYaw;
      } else if (age >= 333.0F) {
         return Mth.wrapDegrees(faceTargetYaw + 180.0F);
      } else {
         float progress = (age - 320.0F) / Math.max(1.0F, 13.0F);
         progress = smoothStep(progress);
         return Mth.wrapDegrees(faceTargetYaw + 180.0F * progress);
      }
   }

   private static float yawToward(Vec3 from, Vec3 to, float fallback) {
      Vec3 delta = to.subtract(from).multiply(1.0, 0.0, 1.0);
      return delta.lengthSqr() < 1.0E-7 ? fallback : Mth.wrapDegrees((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
   }

   private static float pitchToward(Vec3 from, Vec3 to, float fallback) {
      Vec3 delta = to.subtract(from);
      double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
      return horizontal * horizontal + delta.y * delta.y < 1.0E-7
         ? fallback
         : Mth.clamp((float)(-Math.toDegrees(Math.atan2(delta.y, horizontal))), -90.0F, 90.0F);
   }

   private static void applyRenderOnlyFacing(Player player, float yaw, float pitch) {
      player.setYRot(yaw);
      player.yRotO = yaw;
      player.setXRot(pitch);
      player.xRotO = pitch;
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, entity.xo, entity.getX()),
         Mth.lerp((double)p, entity.yo, entity.getY()),
         Mth.lerp((double)p, entity.zo, entity.getZ())
      );
   }

   private static Vec3 horizontalDirection(Vec3 from, Vec3 to) {
      Vec3 delta = to.subtract(from).multiply(1.0, 0.0, 1.0);
      return delta.lengthSqr() < 1.0E-7 ? new Vec3(0.0, 0.0, 1.0) : delta.normalize();
   }

   private static Vec3 safeDirection(Vec3 value, Vec3 fallback) {
      return value != null && !(value.lengthSqr() < 1.0E-8) ? value.normalize() : fallback;
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float quantize(float value) {
      return (float)Math.round(value * 32.0F) / 32.0F;
   }

   private static float randomRange(RandomSource random, float min, float max) {
      return min + random.nextFloat() * (max - min);
   }

   private static final class ActiveEffect {
      private final int targetId;
      private final long seed;
      private final long startGameTime;
      private final int durationTicks;
      private final int[] punchSchedule;
      private int remainingTicks;
      private boolean initialShatterSpawned;
      private boolean finalShatterSpawned;

      private ActiveEffect(int targetId, int durationTicks, long seed, long startGameTime) {
         this.targetId = targetId;
         this.remainingTicks = Math.max(1, durationTicks);
         this.durationTicks = Math.max(1, durationTicks);
         this.seed = seed;
         this.startGameTime = startGameTime;
         this.punchSchedule = targetId < 0 ? new int[0] : VampireWeakUltimateTuning.buildPunchSchedule(seed);
      }

      private float age(long currentGameTime, float partialTick) {
         long wholeTicks = Math.max(0L, currentGameTime - this.startGameTime);
         return (float)(wholeTicks + 1L) + Mth.clamp(partialTick, 0.0F, 1.0F);
      }
   }

   public static record CinematicView(Entity caster, LivingEntity target, float age, long seed, int[] punchSchedule) {
   }

   private static record FacingOverride(float yaw, float pitch) {
   }

   private static record SavedPose(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static VampireWeakUltimateClientEffects.SavedPose capture(Player player) {
         return new VampireWeakUltimateClientEffects.SavedPose(
            player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.yBodyRot, player.yBodyRotO, player.getYHeadRot(), player.yHeadRotO
         );
      }

      private void restore(Player player) {
         player.setYRot(this.yRot);
         player.yRotO = this.yRotO;
         player.setXRot(this.xRot);
         player.xRotO = this.xRotO;
         player.setYBodyRot(this.yBodyRot);
         player.yBodyRotO = this.yBodyRotO;
         player.setYHeadRot(this.yHeadRot);
         player.yHeadRotO = this.yHeadRotO;
      }
   }
}
