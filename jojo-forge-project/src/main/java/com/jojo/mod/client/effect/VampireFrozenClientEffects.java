package com.jojo.mod.client.effect;

import com.jojo.mod.JojoMod;
import com.jojo.mod.network.S2CVampireFrozenVisualPacket;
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
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireFrozenClientEffects {
   public static final ResourceLocation BODY_TINT_TEXTURE = new ResourceLocation("forge", "textures/white.png");
   private static final Map<Integer, VampireFrozenClientEffects.FrozenVisual> FROZEN = new HashMap<>();
   private static final List<VampireFrozenClientEffects.IceShard> SHARDS = new ArrayList<>();
   private static boolean rendererMixinActive;

   private VampireFrozenClientEffects() {
   }

   public static void setFrozen(S2CVampireFrozenVisualPacket packet) {
      JojoMod.LOGGER.debug("[VampireFrozenVisual] entity={} duration={} shatter={}", new Object[]{packet.entityId(), packet.durationTicks(), packet.shatter()});
      if (packet.durationTicks() > 0) {
         FROZEN.put(packet.entityId(), new VampireFrozenClientEffects.FrozenVisual(packet.durationTicks()));
      } else {
         FROZEN.remove(packet.entityId());
      }

      if (packet.shatter()) {
         spawnShatter(packet);
      }
   }

   public static boolean isFrozen(int entityId) {
      return FROZEN.containsKey(entityId) || VampireWeakUltimateClientEffects.isWeakFrozenTarget(entityId);
   }

   public static void spawnWeakShatter(int entityId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         Entity entity = minecraft.level.getEntity(entityId);
         if (entity != null) {
            spawnShatter(
               new S2CVampireFrozenVisualPacket(
                  entityId, 0, true, entity.getX(), entity.getY(), entity.getZ(), entity.getBbWidth(), entity.getBbHeight()
               )
            );
         }
      }
   }

   public static void markRendererMixinActive() {
      rendererMixinActive = true;
   }

   public static boolean shouldRenderLayerFallback() {
      return !rendererMixinActive;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            FROZEN.clear();
            SHARDS.clear();
         } else {
            tickFrozenVisuals(minecraft);
            tickShards();
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && !SHARDS.isEmpty()) {
            RenderType renderType = RenderType.entityCutoutNoCull(BODY_TINT_TEXTURE);
            BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
            VertexConsumer consumer = bufferSource.getBuffer(renderType);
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

            for (VampireFrozenClientEffects.IceShard shard : SHARDS) {
               renderShard(minecraft, pose, normal, consumer, shard, cameraRight, cameraUp, partialTick);
            }

            poseStack.popPose();
            bufferSource.endBatch(renderType);
         }
      }
   }

   private static void tickFrozenVisuals(Minecraft minecraft) {
      if (!FROZEN.isEmpty()) {
         Iterator<Entry<Integer, VampireFrozenClientEffects.FrozenVisual>> iterator = FROZEN.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<Integer, VampireFrozenClientEffects.FrozenVisual> entry = iterator.next();
            Entity entity = minecraft.level.getEntity(entry.getKey());
            VampireFrozenClientEffects.FrozenVisual visual = entry.getValue();
            visual.remainingTicks--;
            if (visual.remainingTicks <= 0 || entity == null || !entity.isAlive()) {
               iterator.remove();
            }
         }
      }
   }

   private static void tickShards() {
      if (!SHARDS.isEmpty()) {
         Iterator<VampireFrozenClientEffects.IceShard> iterator = SHARDS.iterator();

         while (iterator.hasNext()) {
            VampireFrozenClientEffects.IceShard shard = iterator.next();
            shard.tick();
            if (shard.age >= shard.lifetime) {
               iterator.remove();
            }
         }
      }
   }

   private static void spawnShatter(S2CVampireFrozenVisualPacket packet) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         RandomSource random = RandomSource.create((long)packet.entityId() * 918273L + minecraft.level.getGameTime() * 37L);
         float width = Math.max(0.45F, packet.width());
         float height = Math.max(1.0F, packet.height());
         float halfWidth = width * 0.62F;
         int count = Mth.clamp((int)(22.0F + height * 5.0F), 24, 36);

         for (int i = 0; i < count; i++) {
            float y = random.nextFloat() * height;
            float x = randomRange(random, -halfWidth, halfWidth);
            float z = randomRange(random, -halfWidth, halfWidth);
            int side = random.nextInt(4);
            if (side == 0) {
               x = halfWidth;
            } else if (side == 1) {
               x = -halfWidth;
            } else if (side == 2) {
               z = halfWidth;
            } else {
               z = -halfWidth;
            }

            Vec3 position = new Vec3(packet.x() + (double)x, packet.y() + (double)y, packet.z() + (double)z);
            Vec3 outward = new Vec3((double)x, 0.1, (double)z);
            if (outward.lengthSqr() < 1.0E-4) {
               outward = new Vec3((double)randomRange(random, -1.0F, 1.0F), 0.1, (double)randomRange(random, -1.0F, 1.0F));
            }

            outward = outward.normalize();
            Vec3 velocity = outward.scale(0.035 + random.nextDouble() * 0.085)
               .add((double)randomRange(random, -0.025F, 0.025F), 0.065 + random.nextDouble() * 0.1, (double)randomRange(random, -0.025F, 0.025F));
            float size = randomRange(random, 0.085F, 0.22F);
            int lifetime = 18 + random.nextInt(18);
            float roll = random.nextFloat() * 6.2831855F;
            float spin = randomRange(random, -0.35F, 0.35F);
            float white = random.nextFloat();
            float red = Mth.lerp(white, 0.82F, 0.98F);
            float green = Mth.lerp(white, 0.96F, 1.0F);
            float blue = 1.0F;
            SHARDS.add(new VampireFrozenClientEffects.IceShard(position, velocity, size, lifetime, roll, spin, red, green, blue));
         }
      }
   }

   private static void renderShard(
      Minecraft minecraft,
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireFrozenClientEffects.IceShard shard,
      Vector3f cameraRight,
      Vector3f cameraUp,
      float partialTick
   ) {
      Vec3 position = shard.position(partialTick);
      float age = (float)shard.age + partialTick;
      float fade = Mth.clamp(1.0F - age / (float)shard.lifetime, 0.0F, 1.0F);
      if (!(fade <= 0.02F)) {
         float angle = shard.roll + age * shard.spin;
         float cos = Mth.cos(angle);
         float sin = Mth.sin(angle);
         Vector3f axisA = new Vector3f(cameraRight.x * cos + cameraUp.x * sin, cameraRight.y * cos + cameraUp.y * sin, cameraRight.z * cos + cameraUp.z * sin);
         Vector3f axisB = new Vector3f(
            -cameraRight.x * sin + cameraUp.x * cos, -cameraRight.y * sin + cameraUp.y * cos, -cameraRight.z * sin + cameraUp.z * cos
         );
         int light = packedLightAt(minecraft, position);
         float size = shard.size * Mth.clamp(0.2F + fade * 0.8F, 0.0F, 1.0F);
         shardVertex(pose, normal, consumer, position, axisA, axisB, 0.0F, size, shard, light, 0.5F, 0.0F);
         shardVertex(pose, normal, consumer, position, axisA, axisB, -size * 0.92F, -size * 0.62F, shard, light, 0.0F, 1.0F);
         shardVertex(pose, normal, consumer, position, axisA, axisB, size * 0.92F, -size * 0.56F, shard, light, 1.0F, 1.0F);
         shardVertex(pose, normal, consumer, position, axisA, axisB, size * 0.92F, -size * 0.56F, shard, light, 1.0F, 1.0F);
      }
   }

   private static void shardVertex(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vector3f axisA,
      Vector3f axisB,
      float axisAScale,
      float axisBScale,
      VampireFrozenClientEffects.IceShard shard,
      int light,
      float u,
      float v
   ) {
      float x = (float)center.x + axisA.x * axisAScale + axisB.x * axisBScale;
      float y = (float)center.y + axisA.y * axisAScale + axisB.y * axisBScale;
      float z = (float)center.z + axisA.z * axisAScale + axisB.z * axisBScale;
      consumer.vertex(pose, x, y, z)
         .color(shard.red, shard.green, shard.blue, 1.0F)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(light)
         .normal(normal, 0.0F, 1.0F, 0.0F)
         .endVertex();
   }

   private static int packedLightAt(Minecraft minecraft, Vec3 position) {
      BlockPos blockPos = BlockPos.containing(position);
      int blockLight = minecraft.level.getBrightness(LightLayer.BLOCK, blockPos);
      int skyLight = minecraft.level.getBrightness(LightLayer.SKY, blockPos);
      return LightTexture.pack(blockLight, skyLight);
   }

   private static float randomRange(RandomSource random, float min, float max) {
      return min + random.nextFloat() * (max - min);
   }

   private static final class FrozenVisual {
      private int remainingTicks;

      private FrozenVisual(int remainingTicks) {
         this.remainingTicks = Math.max(1, remainingTicks);
      }
   }

   private static final class IceShard {
      private Vec3 previousPosition;
      private Vec3 position;
      private Vec3 velocity;
      private final float size;
      private final int lifetime;
      private final float roll;
      private final float spin;
      private final float red;
      private final float green;
      private final float blue;
      private int age;

      private IceShard(Vec3 position, Vec3 velocity, float size, int lifetime, float roll, float spin, float red, float green, float blue) {
         this.previousPosition = position;
         this.position = position;
         this.velocity = velocity;
         this.size = size;
         this.lifetime = Math.max(1, lifetime);
         this.roll = roll;
         this.spin = spin;
         this.red = red;
         this.green = green;
         this.blue = blue;
      }

      private void tick() {
         this.previousPosition = this.position;
         this.position = this.position.add(this.velocity);
         this.velocity = new Vec3(this.velocity.x * 0.965, this.velocity.y * 0.965 - 0.03, this.velocity.z * 0.965);
         this.age++;
      }

      private Vec3 position(float partialTick) {
         return this.previousPosition.lerp(this.position, (double)Mth.clamp(partialTick, 0.0F, 1.0F));
      }
   }
}
