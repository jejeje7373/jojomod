package com.jojo.mod.client.effect;

import com.jojo.mod.client.camera.VampireFreezerHandAnchor;
import com.jojo.mod.network.S2CVampireFreezerHandEffectPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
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
public final class VampireFreezerHandClientEffects {
   private static final ResourceLocation MIST_TEXTURE = new ResourceLocation("jojo", "textures/effect/vampire_freezer_mist.png");
   private static final int MAX_MIST_PARTICLES = 520;
   private static final Map<Integer, VampireFreezerHandClientEffects.ActiveEffect> ACTIVE = new HashMap<>();
   private static final List<VampireFreezerHandClientEffects.MistParticle> PARTICLES = new ArrayList<>();

   private VampireFreezerHandClientEffects() {
   }

   public static void start(S2CVampireFreezerHandEffectPacket packet) {
      if (packet.durationTicks() <= 0) {
         ACTIVE.remove(packet.casterId());
      } else {
         ACTIVE.put(packet.casterId(), new VampireFreezerHandClientEffects.ActiveEffect(packet.targetId(), packet.durationTicks()));
      }
   }

   public static boolean isActiveFor(Player player) {
      return player != null && ACTIVE.containsKey(player.getId());
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
            PARTICLES.clear();
         } else {
            tickActiveEffects(minecraft);
            tickParticles();
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && (!ACTIVE.isEmpty() || !PARTICLES.isEmpty())) {
            PoseStack poseStack = event.getPoseStack();
            Camera camera = minecraft.gameRenderer.getMainCamera();
            Vec3 cameraPosition = camera.getPosition();
            float partialTick = event.getPartialTick();
            Vector3f cameraRight = new Vector3f(1.0F, 0.0F, 0.0F);
            cameraRight.rotate(camera.rotation());
            Vector3f cameraUp = new Vector3f(0.0F, 1.0F, 0.0F);
            cameraUp.rotate(camera.rotation());
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
            Matrix4f pose = poseStack.last().pose();
            Matrix3f normal = poseStack.last().normal();
            BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
            VertexConsumer mistConsumer = bufferSource.getBuffer(RenderType.entityTranslucent(MIST_TEXTURE));
            renderActiveHandMist(minecraft, pose, normal, mistConsumer, cameraRight, cameraUp, partialTick);
            renderMistParticles(pose, normal, mistConsumer, cameraRight, cameraUp, partialTick);
            bufferSource.endBatch(RenderType.entityTranslucent(MIST_TEXTURE));
            poseStack.popPose();
         }
      }
   }

   private static void tickActiveEffects(Minecraft minecraft) {
      Iterator<Entry<Integer, VampireFreezerHandClientEffects.ActiveEffect>> iterator = ACTIVE.entrySet().iterator();

      while (iterator.hasNext()) {
         Entry<Integer, VampireFreezerHandClientEffects.ActiveEffect> entry = iterator.next();
         Entity caster = minecraft.level.getEntity(entry.getKey());
         VampireFreezerHandClientEffects.ActiveEffect effect = entry.getValue();
         effect.age++;
         if (effect.age <= effect.durationTicks && caster != null && caster.isAlive()) {
            Vec3 target = resolveTargetPosition(minecraft, effect.targetId, caster, 1.0F);
            Vec3 rightHand = handPosition(caster, 1.0, 1.0F, (float)effect.age);
            spawnHandMist(effect, rightHand, target, 1.0);
            if (effect.age % 2 == 0) {
               spawnMistStream(effect, rightHand, target, 1.0);
            }
         } else {
            iterator.remove();
         }
      }
   }

   private static void tickParticles() {
      Iterator<VampireFreezerHandClientEffects.MistParticle> iterator = PARTICLES.iterator();

      while (iterator.hasNext()) {
         VampireFreezerHandClientEffects.MistParticle particle = iterator.next();
         particle.tick();
         if (particle.age >= particle.lifetime) {
            iterator.remove();
         }
      }
   }

   private static void spawnHandMist(VampireFreezerHandClientEffects.ActiveEffect effect, Vec3 hand, Vec3 target, double sideSign) {
      RandomSource random = effect.random;
      Vec3 toTarget = safeDirection(target.subtract(hand));
      Vec3 lateral = perpendicular(toTarget);
      double breathe = (double)Mth.sin((float)effect.age * 0.38F + (float)sideSign) * 0.02;

      for (int i = 0; i < 3; i++) {
         Vec3 offset = randomVector(random, 0.09, 0.07, 0.09).add(lateral.scale(sideSign * (double)randomRange(random, 0.005F, 0.035F)));
         Vec3 velocity = offset.scale(0.03)
            .add(toTarget.scale((double)randomRange(random, 0.01F, 0.028F)))
            .add(0.0, (double)randomRange(random, 0.01F, 0.03F) + breathe, 0.0);
         addParticle(
            new VampireFreezerHandClientEffects.MistParticle(
               hand.add(offset),
               velocity,
               randomRange(random, 0.12F, 0.22F),
               18 + random.nextInt(14),
               random.nextFloat() * 6.2831855F,
               randomRange(random, -0.055F, 0.055F),
               randomRange(random, 0.3F, 0.5F)
            )
         );
      }
   }

   private static void spawnMistStream(VampireFreezerHandClientEffects.ActiveEffect effect, Vec3 hand, Vec3 target, double sideSign) {
      RandomSource random = effect.random;
      Vec3 delta = target.subtract(hand);
      double length = delta.length();
      if (!(length < 0.35)) {
         Vec3 direction = delta.scale(1.0 / length);
         Vec3 lateral = perpendicular(direction).scale(sideSign * (double)randomRange(random, 0.02F, 0.11F));
         double travel = (double)randomRange(random, 0.08F, 0.65F) * Math.min(length, 3.0);
         Vec3 position = hand.add(direction.scale(travel)).add(lateral).add(0.0, (double)randomRange(random, -0.045F, 0.07F), 0.0);
         Vec3 velocity = direction.scale((double)randomRange(random, 0.03F, 0.07F))
            .add(lateral.scale(0.045))
            .add(0.0, (double)randomRange(random, 0.0F, 0.018F), 0.0);
         addParticle(
            new VampireFreezerHandClientEffects.MistParticle(
               position,
               velocity,
               randomRange(random, 0.07F, 0.15F),
               12 + random.nextInt(10),
               random.nextFloat() * 6.2831855F,
               randomRange(random, -0.07F, 0.07F),
               randomRange(random, 0.22F, 0.4F)
            )
         );
      }
   }

   private static void addParticle(VampireFreezerHandClientEffects.MistParticle particle) {
      PARTICLES.add(particle);

      while (PARTICLES.size() > 520) {
         PARTICLES.remove(0);
      }
   }

   private static void renderActiveHandMist(
      Minecraft minecraft, Matrix4f pose, Matrix3f normal, VertexConsumer consumer, Vector3f cameraRight, Vector3f cameraUp, float partialTick
   ) {
      for (Entry<Integer, VampireFreezerHandClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
         Entity caster = minecraft.level.getEntity(entry.getKey());
         if (caster != null && caster.isAlive()) {
            VampireFreezerHandClientEffects.ActiveEffect effect = entry.getValue();
            float age = (float)effect.age + partialTick;
            float pulse = 0.5F + 0.5F * Mth.sin(age * 0.44F);
            Vec3 right = handPosition(caster, 1.0, partialTick, age);
            renderMistBillboard(pose, normal, consumer, right, cameraRight, cameraUp, 0.35F + pulse * 0.055F, 0.44F + pulse * 0.08F, -age * 0.035F);
         }
      }
   }

   private static void renderMistParticles(Matrix4f pose, Matrix3f normal, VertexConsumer consumer, Vector3f cameraRight, Vector3f cameraUp, float partialTick) {
      for (VampireFreezerHandClientEffects.MistParticle particle : PARTICLES) {
         float age = (float)particle.age + partialTick;
         float life = Mth.clamp(age / (float)particle.lifetime, 0.0F, 1.0F);
         float fadeIn = Mth.clamp(age / 3.0F, 0.0F, 1.0F);
         float fadeOut = (float)Math.pow((double)(1.0F - life), 1.35);
         float alpha = particle.alpha * fadeIn * fadeOut;
         if (!(alpha <= 0.015F)) {
            Vec3 position = particle.position(partialTick);
            float size = particle.size * (0.65F + life * 1.18F);
            renderMistBillboard(pose, normal, consumer, position, cameraRight, cameraUp, size, alpha, particle.roll + age * particle.spin);
         }
      }
   }

   private static void renderMistBillboard(
      Matrix4f pose, Matrix3f normal, VertexConsumer consumer, Vec3 center, Vector3f cameraRight, Vector3f cameraUp, float size, float alpha, float roll
   ) {
      float cos = Mth.cos(roll);
      float sin = Mth.sin(roll);
      Vector3f axisA = new Vector3f(cameraRight.x * cos + cameraUp.x * sin, cameraRight.y * cos + cameraUp.y * sin, cameraRight.z * cos + cameraUp.z * sin);
      Vector3f axisB = new Vector3f(-cameraRight.x * sin + cameraUp.x * cos, -cameraRight.y * sin + cameraUp.y * cos, -cameraRight.z * sin + cameraUp.z * cos);
      float red = 0.74F;
      float green = 0.96F;
      float blue = 1.0F;
      int light = 15728880;
      vertex(pose, normal, consumer, center, axisA, axisB, -size, -size, red, green, blue, alpha, 0.0F, 1.0F, light);
      vertex(pose, normal, consumer, center, axisA, axisB, size, -size, red, green, blue, alpha, 1.0F, 1.0F, light);
      vertex(pose, normal, consumer, center, axisA, axisB, size, size, red, green, blue, alpha, 1.0F, 0.0F, light);
      vertex(pose, normal, consumer, center, axisA, axisB, -size, size, red, green, blue, alpha, 0.0F, 0.0F, light);
   }

   private static void vertex(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vector3f axisA,
      Vector3f axisB,
      float axisAScale,
      float axisBScale,
      float red,
      float green,
      float blue,
      float alpha,
      float u,
      float v,
      int light
   ) {
      float x = (float)center.x + axisA.x * axisAScale + axisB.x * axisBScale;
      float y = (float)center.y + axisA.y * axisAScale + axisB.y * axisBScale;
      float z = (float)center.z + axisA.z * axisAScale + axisB.z * axisBScale;
      consumer.vertex(pose, x, y, z)
         .color(red, green, blue, alpha)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(light)
         .normal(normal, 0.0F, 1.0F, 0.0F)
         .endVertex();
   }

   private static Vec3 handPosition(Entity entity, double sideSign, float partialTick, float age) {
      if (sideSign > 0.0 && entity instanceof Player player) {
         Vec3 capturedRightHand = VampireFreezerHandAnchor.getFreshRightHandGrip(player);
         if (capturedRightHand != null) {
            return capturedRightHand;
         }
      }

      Vec3 position = interpolatedPosition(entity, partialTick);
      float yaw = entity.getYRot();
      if (entity instanceof LivingEntity living) {
         yaw = Mth.lerp(partialTick, living.yBodyRotO, living.yBodyRot);
      }

      if (entity instanceof Player playerx) {
         yaw = VampireFreezerPoseLockClientEffects.getRenderYaw(playerx, yaw);
      }

      Vec3 forward = yawToForward(yaw);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      double widthScale = (double)Mth.clamp(entity.getBbWidth() / 0.6F, 0.7F, 1.75F);
      double heightScale = (double)Mth.clamp(entity.getBbHeight() / 1.8F, 0.72F, 1.6F);
      double shoulderY = (double)Mth.clamp(entity.getBbHeight() * 0.7F, 0.88F, 1.42F);
      double shoulderSide = 0.36 * widthScale * sideSign;
      double shoulderFront = 0.055 * widthScale;
      float animationSeconds = Mth.clamp(age / 20.0F, 0.0F, 2.0F);
      VampireFreezerHandClientEffects.ArmPose pose = freezerArmPose(sideSign, animationSeconds);
      Vec3 pixelOffset = new Vec3(
         (double)pose.positionX * 0.0625 * widthScale, (double)(-pose.positionY) * 0.0625 * heightScale, (double)(-pose.positionZ) * 0.0625 * widthScale
      );
      Vec3 handDrop = rotateLocal(new Vec3(0.0, -0.58 * heightScale, -0.035 * widthScale), pose.rotationX, pose.rotationY, pose.rotationZ);
      double breathe = (double)Mth.sin(age * 0.22F + (float)sideSign * 0.9F) * 0.01;
      Vec3 local = new Vec3(shoulderSide, shoulderY + breathe, shoulderFront).add(pixelOffset).add(handDrop);
      return position.add(right.scale(local.x)).add(up.scale(local.y)).add(forward.scale(local.z));
   }

   private static VampireFreezerHandClientEffects.ArmPose freezerArmPose(double sideSign, float seconds) {
      if (sideSign < 0.0) {
         return new VampireFreezerHandClientEffects.ArmPose(-38.275F, 59.8098F, 32.8166F, 0.0F, 0.0F, -3.0F);
      } else {
         float[] t = new float[]{0.0F, 0.3333F, 0.625F, 0.875F, 2.0F};
         float[] rx = new float[]{-30.488F, -48.31F, -121.6825F, -84.6909F, -84.6909F};
         float[] ry = new float[]{-75.4535F, -63.29F, 24.6046F, 57.7342F, 57.7342F};
         float[] rz = new float[]{-58.6895F, -47.62F, -25.8907F, 1.9141F, 1.9141F};
         float[] px = new float[]{0.0F, 0.0F, 0.0F, -3.0F, -3.0F};
         float[] py = new float[]{0.0F, 0.0F, 0.0F, 0.0F, 0.0F};
         float[] pz = new float[]{-3.0F, -3.43F, -4.2F, -5.0F, -5.0F};
         return new VampireFreezerHandClientEffects.ArmPose(
            sampleCurve(t, rx, seconds),
            sampleCurve(t, ry, seconds),
            sampleCurve(t, rz, seconds),
            sampleCurve(t, px, seconds),
            sampleCurve(t, py, seconds),
            sampleCurve(t, pz, seconds)
         );
      }
   }

   private static float sampleCurve(float[] times, float[] values, float time) {
      if (time <= times[0]) {
         return values[0];
      } else {
         for (int i = 0; i < times.length - 1; i++) {
            float t0 = times[i];
            float t1 = times[i + 1];
            if (time <= t1) {
               float x = Mth.clamp((time - t0) / Math.max(1.0E-4F, t1 - t0), 0.0F, 1.0F);
               x = x * x * (3.0F - 2.0F * x);
               return Mth.lerp(x, values[i], values[i + 1]);
            }
         }

         return values[values.length - 1];
      }
   }

   private static Vec3 rotateLocal(Vec3 vector, float xDegrees, float yDegrees, float zDegrees) {
      double x = vector.x;
      double y = vector.y;
      double z = vector.z;
      double xr = (double)(xDegrees * 0.017453292F);
      double yr = (double)(yDegrees * 0.017453292F);
      double zr = (double)(zDegrees * 0.017453292F);
      double cosX = Math.cos(xr);
      double sinX = Math.sin(xr);
      double y1 = y * cosX - z * sinX;
      double z1 = y * sinX + z * cosX;
      double cosY = Math.cos(yr);
      double sinY = Math.sin(yr);
      double x1 = x * cosY + z1 * sinY;
      double z2 = -x * sinY + z1 * cosY;
      double cosZ = Math.cos(zr);
      double sinZ = Math.sin(zr);
      double x2 = x1 * cosZ - y1 * sinZ;
      double y2 = x1 * sinZ + y1 * cosZ;
      return new Vec3(x2, y2, z2);
   }

   private static Vec3 resolveTargetPosition(Minecraft minecraft, int targetId, Entity caster, float partialTick) {
      Entity target = targetId > 0 && minecraft.level != null ? minecraft.level.getEntity(targetId) : null;
      if (target != null && target.isAlive()) {
         return interpolatedPosition(target, partialTick).add(0.0, (double)target.getBbHeight() * 0.55, 0.0);
      } else {
         float yaw = caster.getYRot();
         if (caster instanceof LivingEntity living) {
            yaw = living.yBodyRot;
         }

         if (caster instanceof Player player) {
            yaw = VampireFreezerPoseLockClientEffects.getRenderYaw(player, yaw);
         }

         return interpolatedPosition(caster, partialTick).add(yawToForward(yaw).scale(2.4)).add(0.0, (double)caster.getBbHeight() * 0.55, 0.0);
      }
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      return new Vec3(
         Mth.lerp((double)partialTick, entity.xOld, entity.getX()),
         Mth.lerp((double)partialTick, entity.yOld, entity.getY()),
         Mth.lerp((double)partialTick, entity.zOld, entity.getZ())
      );
   }

   private static Vec3 yawToForward(float yawDegrees) {
      float radians = yawDegrees * 0.017453292F;
      return new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
   }

   private static Vec3 safeDirection(Vec3 vector) {
      return vector.lengthSqr() < 1.0E-5 ? new Vec3(0.0, 0.0, 1.0) : vector.normalize();
   }

   private static Vec3 perpendicular(Vec3 direction) {
      Vec3 cross = direction.cross(new Vec3(0.0, 1.0, 0.0));
      return cross.lengthSqr() < 1.0E-5 ? new Vec3(1.0, 0.0, 0.0) : cross.normalize();
   }

   private static Vec3 randomVector(RandomSource random, double xz, double y, double z) {
      return new Vec3(
         (double)randomRange(random, (float)(-xz), (float)xz),
         (double)randomRange(random, (float)(-y), (float)y),
         (double)randomRange(random, (float)(-z), (float)z)
      );
   }

   private static float randomRange(RandomSource random, float min, float max) {
      return min + random.nextFloat() * (max - min);
   }

   private static final class ActiveEffect {
      private final int targetId;
      private final int durationTicks;
      private final RandomSource random;
      private int age;

      private ActiveEffect(int targetId, int durationTicks) {
         this.targetId = targetId;
         this.durationTicks = Math.max(1, durationTicks);
         this.random = RandomSource.create((long)targetId * 918273L + (long)durationTicks * 37L + System.nanoTime());
      }
   }

   private static record ArmPose(float rotationX, float rotationY, float rotationZ, float positionX, float positionY, float positionZ) {
   }

   private static final class MistParticle {
      private Vec3 previousPosition;
      private Vec3 position;
      private Vec3 velocity;
      private final float size;
      private final int lifetime;
      private final float roll;
      private final float spin;
      private final float alpha;
      private int age;

      private MistParticle(Vec3 position, Vec3 velocity, float size, int lifetime, float roll, float spin, float alpha) {
         this.previousPosition = position;
         this.position = position;
         this.velocity = velocity;
         this.size = size;
         this.lifetime = Math.max(1, lifetime);
         this.roll = roll;
         this.spin = spin;
         this.alpha = alpha;
      }

      private void tick() {
         this.previousPosition = this.position;
         this.position = this.position.add(this.velocity);
         this.velocity = this.velocity.scale(0.925).add(0.0, 0.002, 0.0);
         this.age++;
      }

      private Vec3 position(float partialTick) {
         return this.previousPosition.lerp(this.position, (double)Mth.clamp(partialTick, 0.0F, 1.0F));
      }
   }
}
