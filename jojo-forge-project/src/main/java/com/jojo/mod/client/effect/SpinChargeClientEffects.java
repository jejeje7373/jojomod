package com.jojo.mod.client.effect;

import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinBalance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class SpinChargeClientEffects {
   private static final float BALL_PIVOT_X = 0.5F;
   private static final float BALL_PIVOT_Y = 0.421875F;
   private static final float BALL_PIVOT_Z = 0.5F;
   private static final ThreadLocal<ItemDisplayContext> LOCAL_HELD_BALL_RENDER = new ThreadLocal<>();
   private static final ThreadLocal<Boolean> BALL_TRANSFORM_PUSHED = ThreadLocal.withInitial(() -> false);

   private SpinChargeClientEffects() {
   }

   public static void beginHeldBallRender(LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext) {
      Minecraft minecraft = Minecraft.getInstance();
      boolean localHeldBall = minecraft.player != null
         && entity == minecraft.player
         && stack.is((Item)ModItems.STEEL_BALL.get())
         && isHandDisplay(displayContext)
         && SpinClientData.isAnySpinCharging();
      if (localHeldBall) {
         LOCAL_HELD_BALL_RENDER.set(displayContext);
      } else {
         LOCAL_HELD_BALL_RENDER.remove();
      }

      BALL_TRANSFORM_PUSHED.set(false);
   }

   public static void endHeldBallRender() {
      LOCAL_HELD_BALL_RENDER.remove();
      BALL_TRANSFORM_PUSHED.remove();
   }

   public static void beginHeldBallModelTransform(PoseStack poseStack) {
      if (LOCAL_HELD_BALL_RENDER.get() != null && SpinClientData.isAnySpinCharging()) {
         Minecraft minecraft = Minecraft.getInstance();
         Player player = minecraft.player;
         if (player != null) {
            float age = chargeAge(minecraft);
            float degreesPerTick = ballDegreesPerTick();
            poseStack.pushPose();
            BALL_TRANSFORM_PUSHED.set(true);
            if (SpinClientData.getEffectiveChargeBand() == SpinBalance.ChargeBand.OVERCHARGED) {
               poseStack.translate(overchargeWobble(age), 0.0F, 0.0F);
            }

            poseStack.translate(0.5F, 0.421875F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(age * degreesPerTick));
            poseStack.translate(-0.5F, -0.421875F, -0.5F);
         }
      }
   }

   public static void finishHeldBallModelRender(PoseStack poseStack, MultiBufferSource bufferSource) {
      if (BALL_TRANSFORM_PUSHED.get()) {
         poseStack.popPose();
         BALL_TRANSFORM_PUSHED.set(false);
         ItemDisplayContext displayContext = LOCAL_HELD_BALL_RENDER.get();
         if (displayContext != null && SpinClientData.isAnySpinCharging()) {
            Minecraft minecraft = Minecraft.getInstance();
            float age = chargeAge(minecraft);
            poseStack.pushPose();
            if (SpinClientData.getEffectiveChargeBand() == SpinBalance.ChargeBand.OVERCHARGED) {
               poseStack.translate(overchargeWobble(age), 0.0F, 0.0F);
            }

            Matrix4f pose = poseStack.last().pose();
            VertexConsumer consumer = bufferSource.getBuffer(RenderType.guiOverlay());
            Vec3 center = new Vec3(0.5, 0.421875, 0.5);
            Vec3 ringHorizontal = displayContext.firstPerson() ? new Vec3(0.0, 0.0, 1.0) : new Vec3(1.0, 0.0, 0.0);
            Vec3 ringVertical = new Vec3(0.0, 1.0, 0.0);
            boolean goldenCharge = SpinClientData.isGoldenRectangleCharging()
               || SpinClientData.isGoldenRectangleReady()
               || SpinClientData.getSpinGauge() > 0;
            switch (SpinClientData.getEffectiveChargeBand()) {
               case WEAK:
                  renderWeak(pose, consumer, center, ringHorizontal, ringVertical, age, goldenCharge);
                  break;
               case OPTIMAL:
                  renderOptimal(pose, consumer, center, ringHorizontal, ringVertical, age, goldenCharge);
                  break;
               case OVERCHARGED:
                  renderOvercharged(pose, consumer, center, ringHorizontal, ringVertical, age, goldenCharge);
            }

            poseStack.popPose();
         }
      }
   }

   private static boolean isHandDisplay(ItemDisplayContext displayContext) {
      return displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
         || displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
         || displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
         || displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
   }

   private static float chargeAge(Minecraft minecraft) {
      return (float)SpinClientData.getEffectiveChargeTicks() + Mth.clamp(minecraft.getFrameTime(), 0.0F, 1.0F);
   }

   private static float ballDegreesPerTick() {
      return switch (SpinClientData.getEffectiveChargeBand()) {
         case WEAK -> 3.0F;
         case OPTIMAL, OVERCHARGED -> 28.0F;
      };
   }

   private static float overchargeWobble(float age) {
      return Mth.sin(age * 0.72F) * 0.006F;
   }

   private static void renderWeak(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, float age, boolean golden) {
      float phase = age * 3.0F * 0.017453292F;
      float outerR = golden ? 1.0F : 0.0F;
      float outerG = golden ? 0.72F : 0.57F;
      float outerB = golden ? 0.08F : 1.0F;
      float coreR = golden ? 1.0F : 0.0F;
      float coreG = golden ? 0.94F : 0.72F;
      float coreB = golden ? 0.44F : 1.0F;

      for (int ring = -1; ring <= 1; ring += 2) {
         Vec3 ringCenter = center.add(up.scale((double)ring * 0.032));
         renderEllipseArc(pose, consumer, ringCenter, right, up, 0.096F, 0.048F, 0.0025F, 0.0F, 6.2831855F, 42, age, 0.0F, outerR, outerG, outerB, 0.43F);
         renderEllipseArc(
            pose,
            consumer,
            ringCenter,
            right,
            up,
            0.096F,
            0.048F,
            0.0035F,
            phase + (float)ring * 0.38F,
            phase + (float)ring * 0.38F + 1.18F,
            12,
            age,
            0.0F,
            coreR,
            coreG,
            coreB,
            0.86F
         );
      }
   }

   private static void renderOptimal(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, float age, boolean golden) {
      renderCenterGlow(pose, consumer, center, right, up, golden);
      renderChargeRings(pose, consumer, center, right, up, age, 0.0F, golden);
   }

   private static void renderOvercharged(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, float age, boolean golden) {
      renderCenterGlow(pose, consumer, center, right, up, golden);
      renderChargeRings(pose, consumer, center, right, up, age, 0.005F, golden);
   }

   private static void renderChargeRings(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, float age, float endpointJitter, boolean golden
   ) {
      float phase = age * 28.0F * 0.017453292F;
      float outerR = golden ? 1.0F : 0.0F;
      float outerG = golden ? 0.72F : 0.57F;
      float outerB = golden ? 0.08F : 1.0F;
      float coreR = golden ? 1.0F : 0.25F;
      float coreG = golden ? 0.94F : 0.85F;
      float coreB = golden ? 0.44F : 1.0F;

      for (int ring = -1; ring <= 1; ring++) {
         Vec3 ringCenter = center.add(up.scale((double)ring * 0.046));
         renderEllipseArc(
            pose, consumer, ringCenter, right, up, 0.105F, 0.05F, 0.003F, 0.0F, 6.2831855F, 48, age, endpointJitter, outerR, outerG, outerB, 0.78F
         );
         renderEllipseArc(
            pose,
            consumer,
            ringCenter,
            right,
            up,
            0.105F,
            0.05F,
            0.0042F,
            phase + (float)ring * 0.46F,
            phase + (float)ring * 0.46F + 1.1F,
            14,
            age,
            endpointJitter,
            coreR,
            coreG,
            coreB,
            0.98F
         );
      }
   }

   private static void renderCenterGlow(Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, boolean golden) {
      float glowR = golden ? 1.0F : 0.12F;
      float glowG = golden ? 0.84F : 0.68F;
      float glowB = golden ? 0.3F : 1.0F;
      renderEllipseArc(pose, consumer, center, right, up, 0.068F, 0.068F, 0.01F, 0.0F, 6.2831855F, 28, 0.0F, 0.0F, glowR, glowG, glowB, 0.14F);
   }

   private static void renderEllipseArc(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 right,
      Vec3 up,
      float horizontalRadius,
      float verticalRadius,
      float halfThickness,
      float startAngle,
      float endAngle,
      int segments,
      float age,
      float endpointJitter,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      int count = Math.max(1, segments);

      for (int segment = 0; segment < count; segment++) {
         float t0 = (float)segment / (float)count;
         float t1 = (float)(segment + 1) / (float)count;
         float angle0 = Mth.lerp(t0, startAngle, endAngle);
         float angle1 = Mth.lerp(t1, startAngle, endAngle);
         Vec3 outer0 = ellipsePoint(center, right, up, angle0, horizontalRadius + halfThickness, verticalRadius + halfThickness, age, endpointJitter);
         Vec3 outer1 = ellipsePoint(center, right, up, angle1, horizontalRadius + halfThickness, verticalRadius + halfThickness, age, endpointJitter);
         Vec3 inner1 = ellipsePoint(
            center,
            right,
            up,
            angle1,
            Math.max(0.001F, horizontalRadius - halfThickness),
            Math.max(0.001F, verticalRadius - halfThickness),
            age,
            endpointJitter
         );
         Vec3 inner0 = ellipsePoint(
            center,
            right,
            up,
            angle0,
            Math.max(0.001F, horizontalRadius - halfThickness),
            Math.max(0.001F, verticalRadius - halfThickness),
            age,
            endpointJitter
         );
         quadDoubleSided(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, alpha);
      }
   }

   private static Vec3 ellipsePoint(
      Vec3 center, Vec3 right, Vec3 up, float angle, float horizontalRadius, float verticalRadius, float age, float endpointJitter
   ) {
      float cosine = Mth.cos(angle);
      float endpointWeight = Mth.clamp((Mth.abs(cosine) - 0.64F) / 0.36F, 0.0F, 1.0F);
      endpointWeight *= endpointWeight;
      float endpointDirection = cosine < 0.0F ? -1.0F : 1.0F;
      float verticalShake = endpointJitter * endpointWeight * endpointDirection * Mth.sin(age * 0.84F);
      return center.add(right.scale((double)(cosine * horizontalRadius)))
         .add(up.scale((double)(Mth.sin(angle) * verticalRadius + verticalShake)));
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }
}
