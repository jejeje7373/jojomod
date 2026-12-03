package com.jojo.mod.client.effect;

import com.jojo.mod.client.camera.VampireLaserHeadAnchor;
import com.jojo.mod.network.C2SVampireLaserAimPacket;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2CVampireLaserAimPacket;
import com.jojo.mod.network.S2CVampireLaserEffectPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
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
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireLaserClientEffects {
   private static final int FIRE_START_TICK = 15;
   private static final int SPARK_START_TICK = 8;
   private static final int FADE_START_TICK = 44;
   private static final double LASER_RANGE = 128.0;
   private static final float MAX_BODY_YAW_OFFSET = 30.0F;
   private static final float MAX_BODY_YAW_STEP = 6.0F;
   private static final float BODY_YAW_SMOOTHING = 0.6F;
   private static final float BODY_YAW_SCREEN_POLARITY = -1.0F;
   private static final float RED = 1.0F;
   private static final float GREEN = 0.1F;
   private static final float BLUE = 0.55F;
   public static final float LASER_VISUAL_THICKNESS = 0.025F;
   private static final float LASER_WIDTH_PULSE = 0.0025F;
   private static final float LASER_NEAR_TAPER = 0.72F;
   private static final float LASER_FAR_TAPER = 1.1F;
   private static final float LASER_CORE_SCALE = 0.46F;
   private static final float LASER_MIDDLE_SCALE = 1.18F;
   private static final float LASER_GLOW_SCALE = 3.65F;
   private static final float LASER_LATTICE_RADIUS_SCALE = 1.72F;
   private static final int LASER_LATTICE_SIDES = 8;
   private static final int LASER_LATTICE_MAX_RINGS = 96;
   private static final int LASER_LATTICE_MAX_SEGMENTS = 160;
   private static final double LASER_ELLIPSE_RING_SPACING = 0.25;
   private static final double LASER_ELLIPSE_MAX_DISTANCE = 5.0;
   private static final float LASER_ELLIPSE_MAJOR_SCALE = 2.55F;
   private static final float LASER_ELLIPSE_MINOR_SCALE = 2.2F;
   private static final float LASER_ELLIPSE_THICKNESS_SCALE = 0.28F;
   private static final int LASER_ELLIPSE_RING_SIDES = 20;
   private static final int LASER_ELLIPSE_MAX_RINGS = 20;
   private static final Map<Integer, VampireLaserClientEffects.ActiveEffect> ACTIVE = new HashMap<>();
   private static final Map<Integer, VampireLaserClientEffects.SavedPose> SAVED_POSES = new HashMap<>();

   private VampireLaserClientEffects() {
   }

   public static void start(S2CVampireLaserEffectPacket packet) {
      if (packet.durationTicks() <= 0) {
         ACTIVE.remove(packet.casterId());
         SAVED_POSES.remove(packet.casterId());
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if ((minecraft.level != null ? minecraft.level.getEntity(packet.casterId()) : null) instanceof Player player) {
            ACTIVE.put(packet.casterId(), new VampireLaserClientEffects.ActiveEffect(packet.durationTicks(), player.getYRot(), true));
         } else {
            ACTIVE.put(packet.casterId(), new VampireLaserClientEffects.ActiveEffect(packet.durationTicks(), 0.0F, false));
         }
      }
   }

   public static boolean isActiveFor(Player player) {
      return player != null && ACTIVE.containsKey(player.getId());
   }

   public static void updateAim(S2CVampireLaserAimPacket packet) {
      if (packet != null) {
         VampireLaserClientEffects.ActiveEffect effect = ACTIVE.get(packet.casterId());
         Vec3 direction = new Vec3((double)packet.x(), (double)packet.y(), (double)packet.z());
         if (effect != null && isFinite(direction) && !(direction.lengthSqr() < 1.0E-6)) {
            effect.aimDirection = direction.normalize();
            if (!effect.bodyYawInitialized) {
               effect.initializeBodyYaw(packet.bodyYaw());
            } else if (Float.isFinite(packet.bodyYaw())) {
               effect.bodyYaw = wrapDegrees(packet.bodyYaw());
            }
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
            VampireLaserHeadAnchor.clear();
         } else {
            Iterator<Entry<Integer, VampireLaserClientEffects.ActiveEffect>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<Integer, VampireLaserClientEffects.ActiveEffect> entry = iterator.next();
               Entity caster = minecraft.level.getEntity(entry.getKey());
               VampireLaserClientEffects.ActiveEffect effect = entry.getValue();
               effect.age++;
               if (caster instanceof Player player && caster.isAlive() && effect.age <= effect.durationTicks) {
                  effect.ensureBodyYaw(player.getYRot());
                  if (minecraft.player != null && player.getId() == minecraft.player.getId()) {
                     VampireLaserClientEffects.HeadPose pose = resolveHeadPose(player, 1.0F);
                     if (effect.age < 15) {
                        adjustBodyYawTowardScreenCenter(minecraft, player, pose, effect);
                     }

                     Vec3 origin = pose.center();
                     Vec3 direction = safeDirection(pose.forward);
                     effect.aimDirection = direction;
                     ModNetwork.sendToServer(
                        new C2SVampireLaserAimPacket(
                           origin.x,
                           origin.y,
                           origin.z,
                           (float)direction.x,
                           (float)direction.y,
                           (float)direction.z,
                           effect.bodyYaw
                        )
                     );
                  }
                  continue;
               }

               iterator.remove();
               SAVED_POSES.remove(entry.getKey());
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      Player player = event.getEntity();
      VampireLaserClientEffects.ActiveEffect effect = ACTIVE.get(player.getId());
      if (effect != null) {
         effect.ensureBodyYaw(player.getYRot());
         SAVED_POSES.put(player.getId(), VampireLaserClientEffects.SavedPose.capture(player));
         applyRenderOnlyBodyYaw(player, effect.bodyYaw);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      Player player = event.getEntity();
      VampireLaserClientEffects.SavedPose savedPose = SAVED_POSES.remove(player.getId());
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
            Vector3f cameraRightVector = new Vector3f(1.0F, 0.0F, 0.0F);
            cameraRightVector.rotate(camera.rotation());
            Vector3f cameraUpVector = new Vector3f(0.0F, 1.0F, 0.0F);
            cameraUpVector.rotate(camera.rotation());
            Vec3 cameraRight = new Vec3((double)cameraRightVector.x, (double)cameraRightVector.y, (double)cameraRightVector.z);
            Vec3 cameraUp = new Vec3((double)cameraUpVector.x, (double)cameraUpVector.y, (double)cameraUpVector.z);
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
            Matrix4f pose = poseStack.last().pose();
            BufferSource buffers = minecraft.renderBuffers().bufferSource();
            float partialTick = event.getPartialTick();
            if (!ACTIVE.isEmpty()) {
               RenderType laserRenderType = RenderType.lightning();
               VertexConsumer laserConsumer = buffers.getBuffer(laserRenderType);

               for (Entry<Integer, VampireLaserClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
                  Entity entity = minecraft.level.getEntity(entry.getKey());
                  if (entity instanceof Player) {
                     Player player = (Player)entity;
                     if (player.isAlive()) {
                        renderLaserEffect(minecraft, pose, laserConsumer, player, entry.getValue(), partialTick, cameraRight, cameraUp);
                     }
                  }
               }

               buffers.endBatch(laserRenderType);
            }

            poseStack.popPose();
         }
      }
   }

   private static void renderLaserEffect(
      Minecraft minecraft,
      Matrix4f pose,
      VertexConsumer consumer,
      Player player,
      VampireLaserClientEffects.ActiveEffect effect,
      float partialTick,
      Vec3 cameraRight,
      Vec3 cameraUp
   ) {
      float age = (float)effect.age + partialTick;
      VampireLaserClientEffects.HeadPose head = resolveHeadPose(player, partialTick);
      if (age < 15.0F) {
         float chargeProgress = Mth.clamp(age / 15.0F, 0.0F, 1.0F);
         renderEyeCharge(pose, consumer, head.leftEye, head, age, chargeProgress, cameraRight, cameraUp);
         renderEyeCharge(pose, consumer, head.rightEye, head, age + 1.7F, chargeProgress, cameraRight, cameraUp);
      }

      if (age >= 8.0F) {
         renderEyeSpark(pose, consumer, head.leftEye, head, age, cameraRight, cameraUp);
         renderEyeSpark(pose, consumer, head.rightEye, head, age + 0.7F, cameraRight, cameraUp);
      }

      if (!(age < 15.0F)) {
         float fade = age <= 44.0F ? 1.0F : Mth.clamp(1.0F - (age - 44.0F) / Math.max(1.0F, (float)(effect.durationTicks - 44)), 0.0F, 1.0F);
         float appear = smoothStep(Mth.clamp((age - 15.0F) / 2.0F, 0.0F, 1.0F));
         float strength = fade * appear;
         if (!(strength <= 0.005F)) {
            Vec3 direction = safeDirection(head.forward);
            double length = clippedLength(minecraft, player, head.center(), direction);
            float pulse = 0.5F + 0.5F * Mth.sin(age * 0.72F);
            float configuredHalfWidth = Math.max(0.002F, 0.025F);
            float baseHalfWidth = (configuredHalfWidth + pulse * 0.0025F) * (0.15F + 0.85F * fade);
            float fadeProgress = age <= 44.0F ? 0.0F : Mth.clamp((age - 44.0F) / Math.max(1.0F, (float)(effect.durationTicks - 44)), 0.0F, 1.0F);
            float spin = age * 0.025F + fadeProgress * 6.2831855F * 2.75F;
            renderOneBeam(
               pose, consumer, head.leftEye.add(direction.scale(0.025)), direction, head.right, head.up, length, baseHalfWidth, spin, strength, age
            );
            renderOneBeam(
               pose,
               consumer,
               head.rightEye.add(direction.scale(0.025)),
               direction,
               head.right,
               head.up,
               length,
               baseHalfWidth,
               spin,
               strength,
               age + 0.65F
            );
         }
      }
   }

   private static void renderEyeCharge(
      Matrix4f pose, VertexConsumer consumer, Vec3 eye, VampireLaserClientEffects.HeadPose head, float age, float progress, Vec3 cameraRight, Vec3 cameraUp
   ) {
      float collapse = 1.0F - progress * 0.82F;

      for (int arm = 0; arm < 5; arm++) {
         Vec3 previous = null;

         for (int step = 0; step < 11; step++) {
            float trail = ((float)step + 1.0F) / 11.0F;
            float angle = age * 0.7F - (float)step * 0.7F + (float)arm * 1.2566371F;
            double radius = (0.07 + 0.52 * (double)trail) * (double)collapse;
            double forwardDistance = 0.06 + 1.35 * (double)trail * (1.0 - (double)progress * 0.82);
            Vec3 position = eye.add(head.forward.scale(forwardDistance))
               .add(head.right.scale((double)Mth.cos(angle) * radius))
               .add(head.up.scale((double)Mth.sin(angle) * radius));
            if (previous != null) {
               renderChargeRibbon(pose, consumer, previous, position, cameraRight, cameraUp, 0.03F + progress * 0.018F, 0.2F + progress * 0.32F);
            }

            float alpha = Mth.clamp((0.4F + 0.82F * (1.0F - trail)) * (0.55F + progress * 0.65F), 0.0F, 1.0F);
            float size = 0.03F + (1.0F - trail) * 0.075F;
            renderDiamond(pose, consumer, position, cameraRight, cameraUp, size, size, 1.0F, 0.18F + 0.3F * progress, 0.78F, alpha);
            previous = position;
         }
      }

      float glow = 0.55F + 0.45F * Mth.sin(age * 0.8F);
      renderDiamond(
         pose,
         consumer,
         eye.add(head.forward.scale(0.012)),
         cameraRight,
         cameraUp,
         0.18F + progress * 0.2F,
         0.18F + progress * 0.2F,
         1.0F,
         0.28F,
         0.78F,
         Mth.clamp((0.42F + progress * 0.58F) * glow, 0.0F, 1.0F)
      );
   }

   private static void renderChargeRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 cameraRight, Vec3 cameraUp, float width, float alpha
   ) {
      Vec3 segment = end.subtract(start);
      Vec3 side = segment.cross(cameraUp);
      if (side.lengthSqr() < 1.0E-6) {
         side = cameraRight;
      }

      side = safeDirection(side).scale((double)width);
      quad(
         pose,
         consumer,
         start.subtract(side),
         start.add(side),
         end.add(side),
         end.subtract(side),
         1.0F,
         0.08F,
         0.62F,
         Mth.clamp(alpha, 0.0F, 1.0F)
      );
   }

   private static void renderEyeSpark(
      Matrix4f pose, VertexConsumer consumer, Vec3 eye, VampireLaserClientEffects.HeadPose head, float age, Vec3 cameraRight, Vec3 cameraUp
   ) {
      float sparkLife;
      if (age < 15.0F) {
         sparkLife = Mth.clamp((age - 8.0F) / 2.0F, 0.0F, 1.0F);
      } else {
         sparkLife = Mth.clamp(1.0F - (age - 15.0F) / 14.0F, 0.0F, 1.0F);
      }

      if (!(sparkLife <= 0.001F)) {
         float flicker = 0.72F + 0.28F * Mth.sin(age * 1.65F);
         Vec3 center = eye.add(head.forward.scale(0.022));
         float horizontal = (0.58F + flicker * 0.42F) * sparkLife;
         float vertical = (0.52F + flicker * 0.36F) * sparkLife;
         renderDiamond(pose, consumer, center, head.right, head.up, horizontal * 1.45F, 0.07F * sparkLife, 1.0F, 0.04F, 0.48F, 0.32F * sparkLife);
         renderDiamond(pose, consumer, center, head.right, head.up, horizontal, 0.026F * sparkLife, 1.0F, 0.48F, 0.82F, 0.95F * sparkLife);
         renderDiamond(pose, consumer, center, head.up, head.right, vertical * 1.35F, 0.065F * sparkLife, 1.0F, 0.04F, 0.48F, 0.31F * sparkLife);
         renderDiamond(pose, consumer, center, head.up, head.right, vertical, 0.024F * sparkLife, 1.0F, 0.54F, 0.86F, 0.96F * sparkLife);
         renderDiamond(pose, consumer, center, cameraRight, cameraUp, 0.16F, 0.16F, 1.0F, 0.82F, 0.94F, 0.92F * sparkLife);
      }
   }

   private static void renderOneBeam(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 direction,
      Vec3 headRight,
      Vec3 headUp,
      double length,
      float halfWidth,
      float spin,
      float strength,
      float age
   ) {
      Vec3 right = orthogonalized(headRight, direction);
      Vec3 up = safeDirection(direction.cross(right));
      float cos = Mth.cos(spin);
      float sin = Mth.sin(spin);
      Vec3 spunRight = right.scale((double)cos).add(up.scale((double)sin));
      Vec3 spunUp = right.scale((double)(-sin)).add(up.scale((double)cos));
      Vec3 end = start.add(direction.scale(Math.max(0.05, length)));
      float nearWidth = halfWidth * 0.72F;
      float farWidth = halfWidth * 1.1F;
      renderTaperedPrism(pose, consumer, start, end, spunRight, spunUp, nearWidth * 3.65F, farWidth * 3.65F, 1.0F, 0.0F, 0.48F, 0.1F * strength);
      renderTaperedPrism(pose, consumer, start, end, spunRight, spunUp, nearWidth * 1.18F, farWidth * 1.18F, 1.0F, 0.14F, 0.68F, 0.62F * strength);
      renderTaperedPrism(pose, consumer, start, end, spunRight, spunUp, nearWidth * 0.46F, farWidth * 0.46F, 1.0F, 0.9F, 1.0F, 1.0F * strength);
      renderBeamLattice(pose, consumer, start, direction, spunRight, spunUp, length, nearWidth * 1.72F, farWidth * 1.72F, spin, age, strength);
   }

   private static void renderBeamLattice(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 direction,
      Vec3 right,
      Vec3 up,
      double length,
      float startRadius,
      float endRadius,
      float spin,
      float age,
      float strength
   ) {
      double safeLength = Math.max(0.05, length);
      int ringCount = Mth.clamp((int)Math.ceil(safeLength / 0.72), 2, 96);
      float ringThickness = Math.max(0.0012F, 0.002375F);

      for (int ring = 1; ring <= ringCount; ring++) {
         float progress = (float)ring / (float)ringCount;
         float radius = Mth.lerp(progress, startRadius, endRadius);
         radius *= 0.96F + 0.04F * Mth.sin(age * 0.55F + (float)ring * 0.78F);
         Vec3 center = start.add(direction.scale(safeLength * (double)progress));
         float phase = spin * 1.9F + (float)ring * 0.14F;
         renderRingStrip(pose, consumer, center, right, up, radius, ringThickness, phase, 1.0F, 0.7F, 0.96F, 0.7F * strength);
      }

      renderAccentEllipseRings(pose, consumer, start, direction, right, up, safeLength, startRadius, endRadius, spin, age, strength);
      renderHelixStrip(pose, consumer, start, direction, right, up, safeLength, startRadius, endRadius, spin, age, 1.0F, 0.0F, strength);
      renderHelixStrip(pose, consumer, start, direction, right, up, safeLength, startRadius, endRadius, spin, age, 1.0F, 3.1415927F, strength);
      renderHelixStrip(pose, consumer, start, direction, right, up, safeLength, startRadius, endRadius, spin, age, -1.0F, 1.5707964F, strength);
      renderHelixStrip(pose, consumer, start, direction, right, up, safeLength, startRadius, endRadius, spin, age, -1.0F, 4.712389F, strength);
   }

   private static void renderRingStrip(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      float radius,
      float thickness,
      float phase,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      float innerRadius = Math.max(5.0E-4F, radius - thickness);
      float outerRadius = radius + thickness;

      for (int side = 0; side < 8; side++) {
         float a0 = phase + 6.2831855F * (float)side / 8.0F;
         float a1 = phase + 6.2831855F * (float)(side + 1) / 8.0F;
         Vec3 outer0 = radialPoint(center, right, up, a0, outerRadius);
         Vec3 outer1 = radialPoint(center, right, up, a1, outerRadius);
         Vec3 inner1 = radialPoint(center, right, up, a1, innerRadius);
         Vec3 inner0 = radialPoint(center, right, up, a0, innerRadius);
         quad(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, alpha);
      }
   }

   private static void renderAccentEllipseRings(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 direction,
      Vec3 right,
      Vec3 up,
      double length,
      float startRadius,
      float endRadius,
      float spin,
      float age,
      float strength
   ) {
      double ringDistanceLimit = Math.min(length, 5.0);
      int ringCount = Mth.clamp((int)Math.floor(ringDistanceLimit / 0.25), 0, 20);
      float coreThickness = Math.max(0.0015F, 0.007F);
      float ellipseSpin = spin * 1.35F + age * 0.018F;
      float cos = Mth.cos(ellipseSpin);
      float sin = Mth.sin(ellipseSpin);
      Vec3 majorAxis = right.scale((double)cos).add(up.scale((double)sin));
      Vec3 minorAxis = right.scale((double)(-sin)).add(up.scale((double)cos));

      for (int ring = 1; ring <= ringCount; ring++) {
         double distanceFromEyes = (double)ring * 0.25;
         float progress = Mth.clamp((float)(distanceFromEyes / Math.max(0.05, length)), 0.0F, 1.0F);
         Vec3 center = start.add(direction.scale(distanceFromEyes));
         float baseRadius = Mth.lerp(progress, startRadius, endRadius);
         float breathe = 1.0F + 0.03F * Mth.sin(age * 0.42F + (float)ring * 1.17F);
         float majorRadius = baseRadius * 2.55F * breathe;
         float minorRadius = baseRadius * 2.2F * breathe;
         renderEllipseStrip(pose, consumer, center, majorAxis, minorAxis, majorRadius, minorRadius, coreThickness * 2.8F, 1.0F, 0.04F, 0.58F, 0.3F * strength);
         renderEllipseStrip(pose, consumer, center, majorAxis, minorAxis, majorRadius, minorRadius, coreThickness, 1.0F, 0.9F, 1.0F, 1.0F * strength);
      }
   }

   private static void renderEllipseStrip(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 majorAxis,
      Vec3 minorAxis,
      float majorRadius,
      float minorRadius,
      float thickness,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      float innerMajor = Math.max(5.0E-4F, majorRadius - thickness);
      float outerMajor = majorRadius + thickness;
      float innerMinor = Math.max(5.0E-4F, minorRadius - thickness);
      float outerMinor = minorRadius + thickness;

      for (int side = 0; side < 20; side++) {
         float a0 = 6.2831855F * (float)side / 20.0F;
         float a1 = 6.2831855F * (float)(side + 1) / 20.0F;
         Vec3 outer0 = ellipsePoint(center, majorAxis, minorAxis, a0, outerMajor, outerMinor);
         Vec3 outer1 = ellipsePoint(center, majorAxis, minorAxis, a1, outerMajor, outerMinor);
         Vec3 inner1 = ellipsePoint(center, majorAxis, minorAxis, a1, innerMajor, innerMinor);
         Vec3 inner0 = ellipsePoint(center, majorAxis, minorAxis, a0, innerMajor, innerMinor);
         quad(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, alpha);
         quad(pose, consumer, inner0, inner1, outer1, outer0, red, green, blue, alpha);
      }
   }

   private static Vec3 ellipsePoint(Vec3 center, Vec3 majorAxis, Vec3 minorAxis, float angle, float majorRadius, float minorRadius) {
      return center.add(majorAxis.scale((double)(Mth.cos(angle) * majorRadius)))
         .add(minorAxis.scale((double)(Mth.sin(angle) * minorRadius)));
   }

   private static void renderHelixStrip(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 direction,
      Vec3 right,
      Vec3 up,
      double length,
      float startRadius,
      float endRadius,
      float spin,
      float age,
      float winding,
      float phaseOffset,
      float strength
   ) {
      int segmentCount = Mth.clamp((int)Math.ceil(length / 0.55), 8, 160);
      float angularHalfWidth = 0.045F;
      float scroll = age * 0.12F * winding;

      for (int segment = 0; segment < segmentCount; segment++) {
         float t0 = (float)segment / (float)segmentCount;
         float t1 = (float)(segment + 1) / (float)segmentCount;
         float radius0 = Mth.lerp(t0, startRadius, endRadius);
         float radius1 = Mth.lerp(t1, startRadius, endRadius);
         float angle0 = spin * 2.1F + phaseOffset + scroll + winding * (float)(length * (double)t0 * 2.75);
         float angle1 = spin * 2.1F + phaseOffset + scroll + winding * (float)(length * (double)t1 * 2.75);
         Vec3 center0 = start.add(direction.scale(length * (double)t0));
         Vec3 center1 = start.add(direction.scale(length * (double)t1));
         Vec3 p0Left = radialPoint(center0, right, up, angle0 - angularHalfWidth, radius0);
         Vec3 p0Right = radialPoint(center0, right, up, angle0 + angularHalfWidth, radius0);
         Vec3 p1Right = radialPoint(center1, right, up, angle1 + angularHalfWidth, radius1);
         Vec3 p1Left = radialPoint(center1, right, up, angle1 - angularHalfWidth, radius1);
         quad(pose, consumer, p0Left, p0Right, p1Right, p1Left, 1.0F, 0.76F, 0.98F, 0.58F * strength);
      }
   }

   private static Vec3 radialPoint(Vec3 center, Vec3 right, Vec3 up, float angle, float radius) {
      return center.add(right.scale((double)(Mth.cos(angle) * radius))).add(up.scale((double)(Mth.sin(angle) * radius)));
   }

   private static void renderTaperedPrism(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 end,
      Vec3 right,
      Vec3 up,
      float startHalfWidth,
      float endHalfWidth,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      Vec3 startRight = right.scale((double)startHalfWidth);
      Vec3 startUp = up.scale((double)startHalfWidth);
      Vec3 endRight = right.scale((double)endHalfWidth);
      Vec3 endUp = up.scale((double)endHalfWidth);
      Vec3 s0 = start.add(startRight).add(startUp);
      Vec3 s1 = start.subtract(startRight).add(startUp);
      Vec3 s2 = start.subtract(startRight).subtract(startUp);
      Vec3 s3 = start.add(startRight).subtract(startUp);
      Vec3 e0 = end.add(endRight).add(endUp);
      Vec3 e1 = end.subtract(endRight).add(endUp);
      Vec3 e2 = end.subtract(endRight).subtract(endUp);
      Vec3 e3 = end.add(endRight).subtract(endUp);
      quad(pose, consumer, s0, e0, e1, s1, red, green, blue, alpha);
      quad(pose, consumer, s1, e1, e2, s2, red, green, blue, alpha);
      quad(pose, consumer, s2, e2, e3, s3, red, green, blue, alpha);
      quad(pose, consumer, s3, e3, e0, s0, red, green, blue, alpha);
      quad(pose, consumer, e0, e3, e2, e1, red, green, blue, alpha);
   }

   private static void renderDiamond(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 axisA, Vec3 axisB, float halfA, float halfB, float red, float green, float blue, float alpha
   ) {
      Vec3 a = safeDirection(axisA).scale((double)halfA);
      Vec3 b = safeDirection(axisB).scale((double)halfB);
      quad(pose, consumer, center.add(a), center.add(b), center.subtract(a), center.subtract(b), red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 position, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)position.x, (float)position.y, (float)position.z).color(red, green, blue, alpha).endVertex();
   }

   private static VampireLaserClientEffects.HeadPose resolveHeadPose(Player player, float partialTick) {
      VampireLaserHeadAnchor.HeadAnchor captured = VampireLaserHeadAnchor.getFresh(player);
      if (captured != null) {
         return new VampireLaserClientEffects.HeadPose(
            captured.leftEye(), captured.rightEye(), safeDirection(captured.forward()), safeDirection(captured.right()), safeDirection(captured.up())
         );
      } else {
         float pitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
         float yaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
         Vec3 direction = Vec3.directionFromRotation(pitch, yaw);
         direction = safeDirection(direction);
         Vec3 right = direction.cross(new Vec3(0.0, 1.0, 0.0));
         if (right.lengthSqr() < 1.0E-6) {
            right = new Vec3(-1.0, 0.0, 0.0);
         } else {
            right = right.normalize();
         }

         Vec3 up = safeDirection(right.cross(direction));
         Vec3 center = player.getEyePosition(partialTick).add(direction.scale(0.025)).add(up.scale(-0.055));
         Vec3 leftEye = center.subtract(right.scale(0.105));
         Vec3 rightEye = center.add(right.scale(0.105));
         return new VampireLaserClientEffects.HeadPose(leftEye, rightEye, direction, right, up);
      }
   }

   private static Vec3 resolveCenterGuideDirection(Minecraft minecraft, Player caster, VampireLaserClientEffects.HeadPose head) {
      if (minecraft.level == null) {
         return safeDirection(head.forward);
      } else {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         Vec3 cameraStart = camera.getPosition();
         Vec3 cameraDirection = safeDirection(Vec3.directionFromRotation(camera.getXRot(), camera.getYRot()));
         Vec3 cameraEnd = cameraStart.add(cameraDirection.scale(128.0));
         BlockHitResult blockHit = minecraft.level.clip(new ClipContext(cameraStart, cameraEnd, Block.COLLIDER, Fluid.NONE, caster));
         Vec3 targetPoint = blockHit.getType() == Type.MISS ? cameraEnd : blockHit.getLocation();
         double nearestDistanceSqr = cameraStart.distanceToSqr(targetPoint);
         AABB entitySearch = new AABB(cameraStart, targetPoint).inflate(1.0);

         for (LivingEntity target : minecraft.level
            .getEntitiesOfClass(LivingEntity.class, entitySearch, targetx -> targetx != caster && targetx.isAlive() && targetx.isPickable())) {
            Optional<Vec3> intersection = target.getBoundingBox().inflate(0.05).clip(cameraStart, targetPoint);
            if (!intersection.isEmpty()) {
               Vec3 hit = intersection.get();
               double distanceSqr = cameraStart.distanceToSqr(hit);
               if (distanceSqr < nearestDistanceSqr) {
                  nearestDistanceSqr = distanceSqr;
                  targetPoint = hit;
               }
            }
         }

         Vec3 fromEyes = targetPoint.subtract(head.center());
         return fromEyes.lengthSqr() < 1.0E-6 ? cameraDirection : fromEyes.normalize();
      }
   }

   private static void adjustBodyYawTowardScreenCenter(
      Minecraft minecraft, Player caster, VampireLaserClientEffects.HeadPose head, VampireLaserClientEffects.ActiveEffect effect
   ) {
      Vec3 guideDirection = resolveCenterGuideDirection(minecraft, caster, head);
      float headYaw = yawFromDirection(head.forward, effect.bodyYaw);
      float guideYaw = yawFromDirection(guideDirection, headYaw);
      float neededCorrection = wrapDegrees(guideYaw - headYaw);
      float screenCorrectedStep = Mth.clamp(neededCorrection * -1.0F, -6.0F, 6.0F);
      float requestedYaw = wrapDegrees(effect.bodyYaw + screenCorrectedStep);
      float offsetFromStart = Mth.clamp(wrapDegrees(requestedYaw - effect.baseBodyYaw), -30.0F, 30.0F);
      float targetYaw = wrapDegrees(effect.baseBodyYaw + offsetFromStart);
      effect.bodyYaw = lerpDegrees(effect.bodyYaw, targetYaw, 0.6F);
   }

   private static float yawFromDirection(Vec3 direction, float fallbackYaw) {
      Vec3 safe = safeDirection(direction);
      return safe.x * safe.x + safe.z * safe.z < 1.0E-8
         ? fallbackYaw
         : wrapDegrees((float)(Math.toDegrees(Math.atan2(safe.z, safe.x)) - 90.0));
   }

   private static void applyRenderOnlyBodyYaw(Player player, float yaw) {
      player.setYRot(yaw);
      player.yRotO = yaw;
      player.setXRot(0.0F);
      player.xRotO = 0.0F;
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static double clippedLength(Minecraft minecraft, Player caster, Vec3 start, Vec3 direction) {
      if (minecraft.level == null) {
         return 128.0;
      } else {
         Vec3 end = start.add(direction.scale(128.0));
         BlockHitResult result = minecraft.level.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, caster));
         return result.getType() == Type.MISS ? 128.0 : Math.max(0.05, start.distanceTo(result.getLocation()));
      }
   }

   private static Vec3 orthogonalized(Vec3 candidate, Vec3 direction) {
      Vec3 result = candidate.subtract(direction.scale(candidate.dot(direction)));
      if (result.lengthSqr() >= 1.0E-6) {
         return result.normalize();
      } else {
         result = direction.cross(new Vec3(0.0, 1.0, 0.0));
         return result.lengthSqr() >= 1.0E-6 ? result.normalize() : new Vec3(1.0, 0.0, 0.0);
      }
   }

   private static Vec3 safeDirection(Vec3 direction) {
      return direction != null
            && !(direction.lengthSqr() < 1.0E-6)
            && Double.isFinite(direction.x)
            && Double.isFinite(direction.y)
            && Double.isFinite(direction.z)
         ? direction.normalize()
         : new Vec3(0.0, 0.0, 1.0);
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float lerpDegrees(float from, float to, float amount) {
      return wrapDegrees(from + wrapDegrees(to - from) * Mth.clamp(amount, 0.0F, 1.0F));
   }

   private static float wrapDegrees(float degrees) {
      float wrapped = degrees % 360.0F;
      if (wrapped >= 180.0F) {
         wrapped -= 360.0F;
      }

      if (wrapped < -180.0F) {
         wrapped += 360.0F;
      }

      return wrapped;
   }

   private static final class ActiveEffect {
      private final int durationTicks;
      private float baseBodyYaw;
      private float bodyYaw;
      private boolean bodyYawInitialized;
      private Vec3 aimDirection;
      private int age;

      private ActiveEffect(int durationTicks, float initialBodyYaw, boolean bodyYawInitialized) {
         this.durationTicks = Math.max(1, durationTicks);
         this.baseBodyYaw = VampireLaserClientEffects.wrapDegrees(initialBodyYaw);
         this.bodyYaw = this.baseBodyYaw;
         this.bodyYawInitialized = bodyYawInitialized && Float.isFinite(initialBodyYaw);
      }

      private void ensureBodyYaw(float fallbackYaw) {
         if (!this.bodyYawInitialized) {
            this.initializeBodyYaw(fallbackYaw);
         }
      }

      private void initializeBodyYaw(float yaw) {
         float safeYaw = Float.isFinite(yaw) ? VampireLaserClientEffects.wrapDegrees(yaw) : 0.0F;
         this.baseBodyYaw = safeYaw;
         this.bodyYaw = safeYaw;
         this.bodyYawInitialized = true;
      }
   }

   private static record HeadPose(Vec3 leftEye, Vec3 rightEye, Vec3 forward, Vec3 right, Vec3 up) {
      private Vec3 center() {
         return this.leftEye.add(this.rightEye).scale(0.5);
      }
   }

   private static record SavedPose(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static VampireLaserClientEffects.SavedPose capture(Player player) {
         return new VampireLaserClientEffects.SavedPose(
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
