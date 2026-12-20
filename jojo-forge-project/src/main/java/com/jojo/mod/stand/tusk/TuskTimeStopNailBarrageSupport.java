package com.jojo.mod.stand.tusk;

import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.DimensionData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3f;

public final class TuskTimeStopNailBarrageSupport {
   private static final Map<UUID, Boolean> FIRED_IN_TIME_STOP = new ConcurrentHashMap<>();
   private static volatile Field jcraftTimestopsField;
   private static volatile boolean jcraftFieldChecked;
   private static volatile Method beginAct4VHitSequenceMethod;
   private static volatile boolean beginAct4VHitSequenceChecked;

   private TuskTimeStopNailBarrageSupport() {
   }

   public static boolean isAnyTimeStopActive(ServerLevel var0) {
      return var0 == null ? false : TheWorldTimeStopManager.isActive(var0) || TuskAct4VTimeStopManager.isActive(var0) || isJCraftTimeStopActive(var0);
   }

   private static boolean isJCraftTimeStopActive(ServerLevel var0) {
      if (var0 == null) {
         return false;
      } else {
         if (!jcraftFieldChecked) {
            try {
               Field var1 = Timestops.class.getDeclaredField("TIMESTOPS");
               var1.setAccessible(true);
               jcraftTimestopsField = var1;
            } catch (Throwable var6) {
            }

            jcraftFieldChecked = true;
         }

         Field var8 = jcraftTimestopsField;
         if (var8 == null) {
            return false;
         } else {
            try {
               List var2 = (List)var8.get(null);
               if (var2 == null || var2.isEmpty()) {
                  return false;
               }

               ResourceKey var3 = var0.dimension();

               for (DimensionData var5 : new ArrayList<DimensionData>(var2)) {
                  if (var5 != null && var5.getTimer() > 0 && var3.equals(var5.getWorldKey()) && var5.getUser() != null && var5.getUser().isAlive()) {
                     return true;
                  }
               }
            } catch (Throwable var7) {
            }

            return false;
         }
      }
   }

   public static void onRemoteRushNailFired(ServerPlayer var0, boolean var1) {
      if (var0 != null) {
         if (var1 && isAnyTimeStopActive(var0.serverLevel())) {
            FIRED_IN_TIME_STOP.put(var0.getUUID(), Boolean.TRUE);
         } else {
            FIRED_IN_TIME_STOP.remove(var0.getUUID());
         }
      }
   }

   public static void clearRemoteRushTimeStopFlag(ServerPlayer var0) {
      if (var0 != null) {
         FIRED_IN_TIME_STOP.remove(var0.getUUID());
      }
   }

   public static boolean consumeTimeStopChumimin(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else {
         boolean var1 = FIRED_IN_TIME_STOP.remove(var0.getUUID()) != null;
         return var1 || isAnyTimeStopActive(var0.serverLevel());
      }
   }

   private static boolean isResistantOwnerPlayer(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else if (TuskTimeStopResistance.isGoldenAct4User(var0)) {
         return true;
      } else if (Boolean.TRUE.equals(FIRED_IN_TIME_STOP.get(var0.getUUID()))) {
         return true;
      } else {
         TuskRuntime.State var1 = TuskRuntime.state(var0);
         return var1 != null && var1.act4VHitSequenceActive;
      }
   }

   private static boolean isAct4TimeStopResistantEntityServer(Entity var0) {
      if (var0 != null && !var0.level().isClientSide()) {
         if (var0 instanceof ServerPlayer var1 && isResistantOwnerPlayer(var1)) {
            return true;
         }

         if (var0 instanceof TuskStandEntity var6 && var6.getOwnerPlayer() instanceof ServerPlayer var2 && isResistantOwnerPlayer(var2)) {
            return true;
         }

         if (var0 instanceof TuskNailProjectile var7 && var7.getOwner() instanceof ServerPlayer var13 && isResistantOwnerPlayer(var13)) {
            return true;
         }

         if (var0 instanceof TuskRotationHoleEntity var8) {
            if (var8.isAct4VRushMarker()) {
               return true;
            }

            if (var8.getOwnerLivingEntity() instanceof ServerPlayer var11 && isResistantOwnerPlayer(var11)) {
               return true;
            }
         }

         for (Entity var12 : var0.getIndirectPassengers()) {
            if (var12 instanceof ServerPlayer var15 && isResistantOwnerPlayer(var15)) {
               return true;
            }

            if (var12 instanceof TuskStandEntity var16 && var16.getOwnerPlayer() instanceof ServerPlayer var4 && isResistantOwnerPlayer(var4)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static boolean tryTriggerImmediateAct4TimeStopHit(ServerPlayer var0, TuskRuntime.State var1) {
      if (var0 != null && var1 != null) {
         ServerLevel var2 = var0.serverLevel();
         if (!isAnyTimeStopActive(var2)) {
            return false;
         } else if (TuskData.getTotalNails(var0) <= 0) {
            return false;
         } else if (StandManager.findOwnedStand(var0) instanceof TuskStandEntity var4) {
            LivingEntity var5 = findImmediateTimeStopTarget(var0, var2);
            if (var5 == null) {
               return false;
            } else {
               StandManager.setBlocking(var0, false);
               var4.cancelCombatActions();
               FIRED_IN_TIME_STOP.put(var0.getUUID(), Boolean.TRUE);
               boolean var6 = invokeBeginAct4VHitSequence(var0, var5);
               if (!var6) {
                  FIRED_IN_TIME_STOP.remove(var0.getUUID());
                  return false;
               } else {
                  TuskData.consumeNail(var0);
                  var1.act4RemoteRushCooldownTicks = Math.max(var1.act4RemoteRushCooldownTicks, 90);
                  return true;
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean invokeBeginAct4VHitSequence(ServerPlayer var0, LivingEntity var1) {
      if (!beginAct4VHitSequenceChecked) {
         try {
            Method var2 = TuskCombatHandler.class
               .getDeclaredMethod("beginAct4VHitSequence", ServerPlayer.class, LivingEntity.class, TuskRotationHoleEntity.class);
            var2.setAccessible(true);
            beginAct4VHitSequenceMethod = var2;
         } catch (Throwable var5) {
            var5.printStackTrace();
         }

         beginAct4VHitSequenceChecked = true;
      }

      Method var6 = beginAct4VHitSequenceMethod;
      if (var6 == null) {
         return false;
      } else {
         try {
            Object var3 = var6.invoke(null, var0, var1, null);
            return Boolean.TRUE.equals(var3);
         } catch (Throwable var4) {
            var4.printStackTrace();
            return false;
         }
      }
   }

   private static LivingEntity findTimeStopUserTarget(ServerPlayer var0, ServerLevel var1) {
      if (var0 != null && var1 != null) {
         UUID var2 = TheWorldTimeStopManager.getOwner(var1);
         if (var2 != null) {
            LivingEntity var3 = unwrapStandUser(var1, var1.getEntity(var2));
            if (isValidImmediateTarget(var0, var3)) {
               return var3;
            }
         }

         if (!jcraftFieldChecked) {
            try {
               Field var11 = Timestops.class.getDeclaredField("TIMESTOPS");
               var11.setAccessible(true);
               jcraftTimestopsField = var11;
            } catch (Throwable var9) {
            }

            jcraftFieldChecked = true;
         }

         Field var12 = jcraftTimestopsField;
         if (var12 != null) {
            try {
               List var4 = (List)var12.get(null);
               if (var4 != null && !var4.isEmpty()) {
                  ResourceKey var5 = var1.dimension();

                  for (DimensionData var7 : new ArrayList<DimensionData>(var4)) {
                     if (var7 != null && var7.getTimer() > 0 && var5.equals(var7.getWorldKey())) {
                        LivingEntity var8 = unwrapStandUser(var1, var7.getUser());
                        if (isValidImmediateTarget(var0, var8)) {
                           return var8;
                        }
                     }
                  }
               }
            } catch (Throwable var10) {
            }
         }

         UUID var13 = TuskAct4VTimeStopManager.getOwner(var1);
         if (var13 != null) {
            LivingEntity var14 = unwrapStandUser(var1, var1.getEntity(var13));
            if (isValidImmediateTarget(var0, var14)) {
               return var14;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static LivingEntity unwrapStandUser(ServerLevel var0, Entity var1) {
      if (var1 == null) {
         return null;
      } else if (var1 instanceof AbstractStandEntity var8) {
         Player var9 = var8.getOwnerPlayer();
         if (var9 != null) {
            return var9;
         } else {
            Integer var4 = (Integer)var8.getEntityData().get(StandMobSupport.MOB_OWNER_ID);
            return var4 != null && var4 >= 0 && var0.getEntity(var4) instanceof LivingEntity var6 && !(var6 instanceof AbstractStandEntity) ? var6 : null;
         }
      } else {
         if (var1 instanceof StandEntity var2) {
            LivingEntity var3 = var2.getUser();
            if (var3 != null) {
               return var3;
            }
         }

         return var1 instanceof LivingEntity var7 ? var7 : null;
      }
   }

   private static LivingEntity findImmediateTimeStopTarget(ServerPlayer var0, ServerLevel var1) {
      LivingEntity var2 = findTimeStopUserTarget(var0, var1);
      if (var2 != null) {
         return var2;
      } else {
         Vec3 var3 = var0.getEyePosition();
         Vec3 var4 = var0.getViewVector(1.0F).normalize();
         double var5 = 48.0;
         Vec3 var7 = var3.add(var4.scale(var5));
         BlockHitResult var8 = var1.clip(new ClipContext(var3, var7, Block.COLLIDER, Fluid.NONE, var0));
         boolean var9 = var8.getType() == Type.BLOCK;
         Vec3 var10 = var9 ? var8.getLocation() : var7;
         Vec3 var11 = var10.add(var4.scale(1.25));
         AABB var12 = new AABB(
               Math.min(var3.x, var11.x),
               Math.min(var3.y, var11.y),
               Math.min(var3.z, var11.z),
               Math.max(var3.x, var11.x),
               Math.max(var3.y, var11.y),
               Math.max(var3.z, var11.z)
            )
            .inflate(1.75);
         LivingEntity var13 = null;
         double var14 = 1.7976931348623157E308;

         for (LivingEntity var17 : var1.getEntitiesOfClass(LivingEntity.class, var12, var1x -> isValidImmediateTarget(var0, var1x))) {
            AABB var18 = var17.getBoundingBox().inflate(0.65);
            Optional var19 = var18.clip(var3, var11);
            if (var19.isPresent()) {
               double var20 = distSq(var3, (Vec3)var19.get());
               if (var20 < var14) {
                  var14 = var20;
                  var13 = var17;
               }
            }
         }

         if (var13 != null) {
            return var13;
         } else {
            if (var9) {
               Vec3 var32 = var8.getLocation();
               AABB var34 = new AABB(
                  var32.x - 18.0, var32.y - 3.0, var32.z - 18.0, var32.x + 18.0, var32.y + 3.0, var32.z + 18.0
               );
               LivingEntity var36 = null;
               double var38 = 1200.0;

               for (LivingEntity var22 : var1.getEntitiesOfClass(LivingEntity.class, var34, var1x -> isValidImmediateTarget(var0, var1x))) {
                  double var23 = distSq(var32, var22.getBoundingBox().getCenter());
                  if (var23 < var38) {
                     var38 = var23;
                     var36 = var22;
                  }
               }

               if (var36 != null) {
                  return var36;
               }
            }

            AABB var33 = var0.getBoundingBox().inflate(24.0);
            LivingEntity var35 = null;
            double var37 = 1200.0;

            for (LivingEntity var40 : var1.getEntitiesOfClass(LivingEntity.class, var33, var1x -> isValidImmediateTarget(var0, var1x))) {
               Vec3 var41 = var40.getBoundingBox().getCenter();
               double var42 = distSq(var3, var41);
               Vec3 var25 = var41.subtract(var3);
               double var26 = var25.x * var25.x + var25.y * var25.y + var25.z * var25.z;
               double var28 = var26 > 1.0E-6 ? var4.dot(var25.scale(1.0 / Math.sqrt(var26))) : 0.0;
               double var30 = var28 > 0.2 ? var42 * 0.55 : var42;
               if (var30 < var37) {
                  var37 = var30;
                  var35 = var40;
               }
            }

            return var35;
         }
      }
   }

   private static boolean isValidImmediateTarget(ServerPlayer var0, LivingEntity var1) {
      if (var1 == null || var1 == var0 || !var1.isAlive() || var1.isSpectator()) {
         return false;
      } else if (var1 == var0.getVehicle()) {
         return false;
      } else if (!(var1 instanceof AbstractStandEntity) && !(var1 instanceof StandEntity)) {
         if (var1 instanceof AbstractHorse var2 && var2.isTamed()) {
            return false;
         }

         if (var1 instanceof TamableAnimal var3 && var3.isTame()) {
            return false;
         }

         return !var0.isAlliedTo(var1) && !var1.isAlliedTo(var0) ? CombatTargetRules.canReceiveJojoAttack(var0, var1) : false;
      } else {
         return false;
      }
   }

   private static double distSq(Vec3 var0, Vec3 var1) {
      double var2 = var0.x - var1.x;
      double var4 = var0.y - var1.y;
      double var6 = var0.z - var1.z;
      return var2 * var2 + var4 * var4 * 9.0 + Math.max(0.0, var4 - 2.5) * 10000.0 + var6 * var6;
   }

   public static void destroyAllActiveTimeStops(ServerPlayer var0) {
      ServerLevel var1 = var0.serverLevel();
      TheWorldTimeStopManager.clearDimension(var1);
      TuskAct4VTimeStopManager.clearDimension(var1);
      Timestops.clearDimensionTimeStops(var1);
      clearRemoteRushTimeStopFlag(var0);
   }

   public static void onSequenceTick(ServerPlayer var0, TuskStandEntity var1, LivingEntity var2, int var3) {
      int emergenceBase = TuskCombatHandler.ACT4_V_HIT_EMERGENCE_START_TICK;
      if (var3 == emergenceBase + 12) {
         TuskSoundManager.playSummonOnly(var0, 4);
      }

      if (var3 == emergenceBase + 28 && var0 != null) {
         Vec3 var4 = var1 != null ? var1.position() : var0.position();
         TuskSoundManager.playWormholeOpen(var0, var4);
      }

      if (var3 == TuskCombatHandler.ACT4_V_HIT_STEP_IN_PLANT_TICK - 1 && var0 != null) {
         Vec3 stepPos = var1 != null ? var1.position() : var0.position();
         var0.serverLevel().playSound(null, stepPos.x, stepPos.y, stepPos.z, net.minecraft.sounds.SoundEvents.IRON_GOLEM_STEP, net.minecraft.sounds.SoundSource.PLAYERS, 0.95F, 0.72F);
      }

      if (var3 == TuskCombatHandler.ACT4_V_HIT_NANI_START_TICK && var0 != null) {
         Vec3 shockPos = var2 != null ? var2.getEyePosition() : var0.position();
         var0.serverLevel().playSound(null, shockPos.x, shockPos.y, shockPos.z, net.minecraft.sounds.SoundEvents.TRIDENT_RETURN, net.minecraft.sounds.SoundSource.HOSTILE, 0.42F, 1.65F);
      }

      if (var3 == TuskCombatHandler.ACT4_V_HIT_BARRAGE_START_TICK && var0 != null) {
         Vec3 var5 = var2 != null ? var2.position().add(0.0, 1.1, 0.0) : (var1 != null ? var1.position() : var0.position());
         TuskSoundManager.playWormholeOpen(var0, var5);
         TuskSoundManager.playNailHit(var0, var5);
         ModNetwork.sendPlayerAnimationToTracking(var0, "tusk_act4_shoot");
      }

      if (var3 == TuskCombatHandler.ACT4_V_HIT_PLAYER_CAMERA_TICK && var0 != null) {
         ModNetwork.sendPlayerAnimationToTracking(var0, "tusk_act_4_last");
      }

      if (var3 == TuskCombatHandler.ACT4_V_HIT_PLAYER_CAMERA_TICK + 180 && var0 != null) {
         ShaderActivationPacket.sendMandomRewind(var0, 4, new Vector3f(-1.0F, 1.0F, 1.0F));
      }
   }

   public static boolean isAct4TimeStopResistantEntity(Entity var0) {
      if (var0 == null) {
         return false;
      } else {
         return !var0.level().isClientSide()
            ? isAct4TimeStopResistantEntityServer(var0)
            : TuskTimeStopHitClientSupport.shouldExemptClientEntity(var0) || var0 instanceof TuskStandEntity && ((TuskStandEntity)var0).getAct() >= 4;
      }
   }
}
