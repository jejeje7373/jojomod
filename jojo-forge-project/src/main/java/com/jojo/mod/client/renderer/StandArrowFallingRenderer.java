package com.jojo.mod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StandArrowFallingRenderer {
   private static final double INITIAL_VERTICAL_VELOCITY = 0.105;
   private static final double GRAVITY_PER_TICK_SQUARED = 0.038;
   private static final double START_HEIGHT = 1.28;
   private static final double GROUND_HEIGHT = 0.12;
   private static final int GROUND_REMAIN_TICKS = 200;
   private static boolean active;
   private static ItemStack arrowStack = ItemStack.EMPTY;
   private static Vec3 lockedFeetPosition = Vec3.ZERO;
   private static float lockedYaw;
   private static int ageTicks;
   private static double impactAgeTicks;

   private StandArrowFallingRenderer() {
   }

   public static void spawn(ItemStack sourceStack, Vec3 feetPosition, float playerYaw) {
      if (sourceStack != null && !sourceStack.isEmpty() && feetPosition != null) {
         arrowStack = sourceStack.copy();
         arrowStack.setCount(1);
         lockedFeetPosition = feetPosition;
         lockedYaw = playerYaw;
         ageTicks = 0;
         impactAgeTicks = solveImpactAge(1.1600000000000001);
         active = true;
      }
   }

   public static boolean isActive() {
      return active && !arrowStack.isEmpty();
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END && active) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            ageTicks++;
            int finalAge = Mth.ceil(impactAgeTicks) + 200;
            if (ageTicks > finalAge) {
               clear();
            }
         } else {
            clear();
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES && isActive()) {
         Minecraft minecraft = Minecraft.getInstance();
         Player player = minecraft.player;
         if (minecraft.level != null && player != null) {
            renderFallingArrow(event, player, arrowStack, (float)ageTicks + event.getPartialTick());
         }
      }
   }

   private static void renderFallingArrow(RenderLevelStageEvent event, Player player, ItemStack stack, float age) {
      Minecraft minecraft = Minecraft.getInstance();
      float yawRadians = lockedYaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians)).normalize();
      Vec3 right = new Vec3((double)(-Mth.cos(yawRadians)), 0.0, (double)(-Mth.sin(yawRadians))).normalize();
      Vec3 start = lockedFeetPosition.add(forward.scale(0.28)).add(right.scale(0.42)).add(0.0, 1.28, 0.0);
      Vec3 horizontalVelocity = forward.scale(0.03).add(right.scale(0.12));
      double groundY = lockedFeetPosition.y + 0.12;
      Vec3 position;
      float impactBlend;
      if ((double)age <= impactAgeTicks) {
         double airAge = (double)age;
         position = start.add(horizontalVelocity.scale(airAge)).add(0.0, 0.105 * airAge - 0.019 * airAge * airAge, 0.0);
         impactBlend = 0.0F;
      } else {
         double postImpact = (double)age - impactAgeTicks;
         Vec3 impactPosition = start.add(horizontalVelocity.scale(impactAgeTicks)).with(Axis.Y, groundY);
         double slideDistance = (1.0 - Math.exp(-0.3 * postImpact)) / 0.3;
         Vec3 slide = horizontalVelocity.scale(0.26 * slideDistance);
         double bounce = Math.abs(Math.sin(postImpact * 0.88)) * 0.115 * Math.exp(-0.3 * postImpact);
         position = impactPosition.add(slide).add(0.0, bounce, 0.0);
         impactBlend = smoothStep((float)Mth.clamp(postImpact / 8.0, 0.0, 1.0));
      }

      Camera camera = event.getCamera();
      Vec3 cameraPosition = camera.getPosition();
      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(position.x - cameraPosition.x, position.y - cameraPosition.y, position.z - cameraPosition.z);
      float airSpin = age * 43.0F;
      float settleSpin = Mth.lerp(impactBlend, airSpin, airSpin * 0.35F + 112.0F);
      float roll = Mth.lerp(impactBlend, 18.0F + age * 13.0F, 88.0F);
      float pitch = Mth.lerp(impactBlend, -lockedYaw + 90.0F, 18.0F);
      poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-lockedYaw + 180.0F));
      poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(roll));
      poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(pitch));
      poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(settleSpin));
      BufferSource buffers = minecraft.renderBuffers().bufferSource();
      int packedLight = getPackedLight(player, position);
      minecraft.getItemRenderer()
         .renderStatic(stack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffers, player.level(), player.getId());
      buffers.endBatch();
      poseStack.popPose();
   }

   private static double solveImpactAge(double height) {
      double discriminant = 0.011024999999999998 + 0.076 * Math.max(0.0, height);
      return (0.105 + Math.sqrt(discriminant)) / 0.038;
   }

   private static int getPackedLight(Player player, Vec3 position) {
      BlockPos blockPos = BlockPos.containing(position);
      int block = player.level().getBrightness(LightLayer.BLOCK, blockPos);
      int sky = player.level().getBrightness(LightLayer.SKY, blockPos);
      return LightTexture.pack(Mth.clamp(block + 3, 0, 15), sky);
   }

   private static float smoothStep(float value) {
      float clamped = Mth.clamp(value, 0.0F, 1.0F);
      return clamped * clamped * (3.0F - 2.0F * clamped);
   }

   private static void clear() {
      active = false;
      arrowStack = ItemStack.EMPTY;
      lockedFeetPosition = Vec3.ZERO;
      lockedYaw = 0.0F;
      ageTicks = 0;
      impactAgeTicks = 0.0;
   }
}
