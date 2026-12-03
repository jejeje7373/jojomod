package com.jojo.mod.client.stand;

import com.jojo.mod.client.sound.TuskAct4VSoundIsolation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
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
public final class TuskAct4VClientTimeStopFreeze {
   private static final Map<Integer, TuskAct4VClientTimeStopFreeze.FrozenTransform> FROZEN_TRANSFORMS = new HashMap<>();
   private static boolean cameraRotationFrozen;
   private static float frozenYaw;
   private static float frozenPitch;
   private static boolean renderClockFrozen;
   private static float frozenWorldRenderPartialTick;

   private TuskAct4VClientTimeStopFreeze() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (event.phase == Phase.START) {
         synchronizeFrozenTransforms(minecraft);
      } else {
         boolean shouldIsolateSound = minecraft.level != null && TuskAct4VTimeStopClientData.isLocalFrozen();
         TuskAct4VSoundIsolation.update(shouldIsolateSound, minecraft.isPaused());
         boolean shouldFreezeCamera = minecraft.player != null && TuskAct4VTimeStopClientData.isLocalFrozen();
         if (shouldFreezeCamera) {
            if (!cameraRotationFrozen) {
               frozenYaw = minecraft.player.getYRot();
               frozenPitch = minecraft.player.getXRot();
               cameraRotationFrozen = true;
            }

            minecraft.player.setYRot(frozenYaw);
            minecraft.player.setYHeadRot(frozenYaw);
            minecraft.player.setYBodyRot(frozenYaw);
            minecraft.player.setXRot(frozenPitch);
         } else {
            cameraRotationFrozen = false;
         }

         synchronizeFrozenTransforms(minecraft);
      }
   }

   private static void synchronizeFrozenTransforms(Minecraft minecraft) {
      if (minecraft != null && minecraft.level != null && TuskAct4VTimeStopClientData.isActive()) {
         if (!renderClockFrozen) {
            frozenWorldRenderPartialTick = Mth.clamp(minecraft.getFrameTime(), 0.0F, 1.0F);
            renderClockFrozen = true;
         }

         Set<Integer> seen = new HashSet<>();

         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (TuskAct4VTimeStopClientData.shouldFreezeEntity(entity)) {
               seen.add(entity.getId());
               TuskAct4VClientTimeStopFreeze.FrozenTransform transform = FROZEN_TRANSFORMS.computeIfAbsent(
                  entity.getId(), ignored -> TuskAct4VClientTimeStopFreeze.FrozenTransform.capture(entity, frozenWorldRenderPartialTick)
               );
               transform.enforce(entity);
            }
         }

         Iterator<Entry<Integer, TuskAct4VClientTimeStopFreeze.FrozenTransform>> iterator = FROZEN_TRANSFORMS.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<Integer, TuskAct4VClientTimeStopFreeze.FrozenTransform> entry = iterator.next();
            if (!seen.contains(entry.getKey())) {
               Entity entityx = minecraft.level.getEntity(entry.getKey());
               if (entityx != null) {
                  entry.getValue().release(entityx);
               }

               iterator.remove();
            }
         }
      } else {
         releaseFrozenTransforms(minecraft);
      }
   }

   private static void releaseFrozenTransforms(Minecraft minecraft) {
      renderClockFrozen = false;
      frozenWorldRenderPartialTick = 0.0F;
      if (!FROZEN_TRANSFORMS.isEmpty()) {
         if (minecraft != null && minecraft.level != null) {
            for (Entry<Integer, TuskAct4VClientTimeStopFreeze.FrozenTransform> entry : FROZEN_TRANSFORMS.entrySet()) {
               Entity entity = minecraft.level.getEntity(entry.getKey());
               if (entity != null) {
                  entry.getValue().release(entity);
               }
            }
         }

         FROZEN_TRANSFORMS.clear();
      }
   }

   public static float getFrozenRenderPartialTick(Entity entity, float livePartialTick) {
      float live = Mth.clamp(livePartialTick, 0.0F, 1.0F);
      if (entity != null && TuskAct4VTimeStopClientData.shouldFreezeEntity(entity)) {
         TuskAct4VClientTimeStopFreeze.FrozenTransform transform = FROZEN_TRANSFORMS.get(entity.getId());
         if (transform != null) {
            return transform.renderPartialTick;
         } else {
            return renderClockFrozen ? frozenWorldRenderPartialTick : live;
         }
      } else {
         return live;
      }
   }

   public static float getFrozenWorldRenderPartialTick(float livePartialTick) {
      float live = Mth.clamp(livePartialTick, 0.0F, 1.0F);
      return TuskAct4VTimeStopClientData.isActive() && renderClockFrozen ? frozenWorldRenderPartialTick : live;
   }

   public static float getFrozenLocalRenderPartialTick(float livePartialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && TuskAct4VTimeStopClientData.isLocalFrozen()
         ? getFrozenRenderPartialTick(minecraft.player, livePartialTick)
         : Mth.clamp(livePartialTick, 0.0F, 1.0F);
   }

   @SubscribeEvent
   public static void onCameraAngles(ComputeCameraAngles event) {
      if (cameraRotationFrozen) {
         event.setYaw(frozenYaw);
         event.setPitch(frozenPitch);
         event.setRoll(0.0F);
      }
   }

   private static record FrozenTransform(
      double x,
      double y,
      double z,
      double logicalX,
      double logicalY,
      double logicalZ,
      float yaw,
      float pitch,
      float bodyYaw,
      float headYaw,
      Vec3 originalMotion,
      float renderPartialTick
   ) {
      private static TuskAct4VClientTimeStopFreeze.FrozenTransform capture(Entity entity, float partialTick) {
         float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
         float yaw = Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
         float pitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
         float body = entity instanceof LivingEntity living ? Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) : yaw;
         float head = entity instanceof LivingEntity livingx ? Mth.rotLerp(partial, livingx.yHeadRotO, livingx.yHeadRot) : yaw;
         return new TuskAct4VClientTimeStopFreeze.FrozenTransform(
            Mth.lerp((double)partial, entity.xOld, entity.getX()),
            Mth.lerp((double)partial, entity.yOld, entity.getY()),
            Mth.lerp((double)partial, entity.zOld, entity.getZ()),
            entity.getX(),
            entity.getY(),
            entity.getZ(),
            yaw,
            pitch,
            body,
            head,
            entity.getDeltaMovement(),
            partial
         );
      }

      private void enforce(Entity entity) {
         entity.setPos(this.x, this.y, this.z);
         entity.xo = this.x;
         entity.yo = this.y;
         entity.zo = this.z;
         entity.xOld = this.x;
         entity.yOld = this.y;
         entity.zOld = this.z;
         entity.setYRot(this.yaw);
         entity.setXRot(this.pitch);
         entity.yRotO = this.yaw;
         entity.xRotO = this.pitch;
         entity.setDeltaMovement(Vec3.ZERO);
         if (entity instanceof LivingEntity living) {
            living.yBodyRot = this.bodyYaw;
            living.yBodyRotO = this.bodyYaw;
            living.yHeadRot = this.headYaw;
            living.yHeadRotO = this.headYaw;
         }
      }

      private void release(Entity entity) {
         boolean discardMotion = TuskAct4VTimeStopClientData.shouldDiscardReleasedMotion(entity);
         if (discardMotion) {
            entity.setPos(this.logicalX, this.logicalY, this.logicalZ);
         }

         entity.setDeltaMovement(discardMotion ? Vec3.ZERO : this.originalMotion);
         entity.xo = entity.getX();
         entity.yo = entity.getY();
         entity.zo = entity.getZ();
         entity.xOld = entity.getX();
         entity.yOld = entity.getY();
         entity.zOld = entity.getZ();
         entity.yRotO = entity.getYRot();
         entity.xRotO = entity.getXRot();
      }
   }
}
