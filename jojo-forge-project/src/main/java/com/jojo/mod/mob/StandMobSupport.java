package com.jojo.mod.mob;

import com.jojo.mod.client.effect.TheWorldTimeStopVfx;
import com.jojo.mod.client.stand.TheWorldClientData;
import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2CTheWorldTimeStopVfxPacket;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandArrowAcquisition;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.theworld.TheWorldStoppedDamageQueue;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JMarkerExtractorRegistry;
import net.arna.jcraft.api.registry.JMarkerInjectorRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.spec.SpecTypeUtil;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.ReturnToZeroMove;
import net.arna.jcraft.common.attack.moves.mandom.CountdownMove;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.arna.jcraft.common.marker.EntityMarker;
import net.arna.jcraft.common.marker.EntityMarkerType;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.tickable.Timestops;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DimensionData;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.TriConsumer;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

public final class StandMobSupport {
   public static final EntityDataAccessor<Integer> MOB_OWNER_ID = SynchedEntityData.defineId(AbstractStandEntity.class, EntityDataSerializers.INT);
   private static Field standOwnerUuidField;
   private static Field timeStopActiveMapField;
   private static Field activeStopOwnerField;
   private static Field activeStopRemainingField;
   private static Field activeStopTotalField;
   private static Field activeStopHoldField;
   private static Field activeStopReasonField;
   private static Constructor<?> activeStopCtor;
   private static Method releaseFrozenEntitiesMethod;
   private static Field timestopsListField;
   private static boolean reflectionInitDone;
   private static Field vfxActiveField;
   private static Field vfxReleaseStartedField;
   private static Field vfxStoppedDurationField;
   private static Method vfxAgeTicksMethod;
   private static boolean clientVfxReflectionInitDone;
   private static final Map<ResourceKey<Level>, Map<UUID, StandMobSupport.PreTimeStopSnapshot>> PRE_TS_SNAPSHOTS = new ConcurrentHashMap<>();
   private static volatile EntityMarkerType preTsMarkerType;

   private StandMobSupport() {
   }

   public static void defineSynchedData(SynchedEntityData var0) {
      var0.define(MOB_OWNER_ID, -1);
   }

   private static void ensureReflection() {
      if (!reflectionInitDone) {
         reflectionInitDone = true;

         try {
            standOwnerUuidField = AbstractStandEntity.class.getDeclaredField("OWNER_UUID");
            standOwnerUuidField.setAccessible(true);
            timeStopActiveMapField = TheWorldTimeStopManager.class.getDeclaredField("ACTIVE");
            timeStopActiveMapField.setAccessible(true);
            Class var0 = Class.forName("com.jojo.mod.stand.theworld.TheWorldTimeStopManager$ActiveStop");
            activeStopOwnerField = var0.getDeclaredField("owner");
            activeStopOwnerField.setAccessible(true);
            activeStopRemainingField = var0.getDeclaredField("remainingTicks");
            activeStopRemainingField.setAccessible(true);
            activeStopTotalField = var0.getDeclaredField("totalTicks");
            activeStopTotalField.setAccessible(true);
            activeStopHoldField = var0.getDeclaredField("initialCountdownHoldTicks");
            activeStopHoldField.setAccessible(true);
            activeStopReasonField = var0.getDeclaredField("reason");
            activeStopReasonField.setAccessible(true);
            activeStopCtor = var0.getDeclaredConstructor(UUID.class, int.class, int.class, TheWorldTimeStopManager.Reason.class, int.class);
            activeStopCtor.setAccessible(true);
            releaseFrozenEntitiesMethod = TheWorldTimeStopManager.class.getDeclaredMethod("releaseFrozenEntities", ServerLevel.class, var0);
            releaseFrozenEntitiesMethod.setAccessible(true);
            timestopsListField = Timestops.class.getDeclaredField("TIMESTOPS");
            timestopsListField.setAccessible(true);
         } catch (Throwable var1) {
         }
      }
   }

   public static void setMobOwner(AbstractStandEntity var0, LivingEntity var1) {
      if (var0 != null && var1 != null) {
         ensureReflection();
         var0.getEntityData().set(MOB_OWNER_ID, var1.getId());
         if (standOwnerUuidField != null) {
            try {
               EntityDataAccessor var2 = (EntityDataAccessor)standOwnerUuidField.get(null);
               var0.getEntityData().set(var2, Optional.of(var1.getUUID()));
            } catch (Throwable var3) {
            }
         }
      }
   }

   public static LivingEntity getMobOwner(AbstractStandEntity var0) {
      if (var0 != null && var0.getOwnerPlayer() == null) {
         Level var1 = var0.level();
         int var2 = (Integer)var0.getEntityData().get(MOB_OWNER_ID);
         if (var2 >= 0) {
            Entity var3 = var1.getEntity(var2);
            if (var3 instanceof LivingEntity) {
               return (LivingEntity)var3;
            }
         }

         if (var1 instanceof ServerLevel var7) {
            Optional var4 = var0.getOwnerUuid();
            if (var4.isPresent() && var7.getEntity((UUID)var4.get()) instanceof LivingEntity var6) {
               var0.getEntityData().set(MOB_OWNER_ID, var6.getId());
               return var6;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static void tickClientMobOwner(AbstractStandEntity var0) {
      if (var0 != null && var0.getOwnerPlayer() == null) {
         LivingEntity var1 = getMobOwner(var0);
         if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
            positionStandAtOwner(var0, var1);
         }
      }
   }

   public static boolean tickServerMobOwner(AbstractStandEntity var0) {
      if (var0 == null) {
         return false;
      } else {
         LivingEntity var1 = getMobOwner(var0);
         if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
            int var2 = var1.getId();
            if ((Integer)var0.getEntityData().get(MOB_OWNER_ID) != var2) {
               var0.getEntityData().set(MOB_OWNER_ID, var2);
            }

            positionStandAtOwner(var0, var1);
            return true;
         } else {
            return false;
         }
      }
   }

   private static void positionStandAtOwner(AbstractStandEntity var0, LivingEntity var1) {
      float var2 = var1.getYRot();
      float var3 = var2 * 0.017453292F;
      Vec3 var4 = new Vec3((double)(-Mth.sin(var3)), 0.0, (double)Mth.cos(var3));
      Vec3 var5 = new Vec3(-var4.z, 0.0, var4.x);
      Vec3 var6 = new Vec3(var1.getX(), var1.getY() + AbstractStandEntity.ANCHOR_UP, var1.getZ());
      Vec3 var7 = var6.subtract(var4.scale(AbstractStandEntity.ANCHOR_BACK)).subtract(var5.scale(AbstractStandEntity.ANCHOR_LEFT));
      Vec3 var8 = var6.add(var4.scale(AbstractStandEntity.ACTION_FORWARD)).add(0.0, AbstractStandEntity.ACTION_UP, 0.0);
      float var9 = Mth.clamp(var0.getActionAnchorBlend(), 0.0F, 1.0F);
      Vec3 var10 = var7.lerp(var8, (double)var9);
      var0.setPos(var10.x, var10.y, var10.z);
      var0.setYRot(var2);
      var0.yRotO = var2;
      var0.setYBodyRot(var2);
      var0.yBodyRotO = var2;
      var0.setYHeadRot(var1.getYHeadRot());
      var0.yHeadRotO = var1.yHeadRotO;
   }

   public static boolean hurtMobOwner(AbstractStandEntity var0, DamageSource var1, float var2) {
      if (var0 != null && var1 != null && !var0.level().isClientSide()) {
         LivingEntity var3 = getMobOwner(var0);
         if (var3 != null && var3.isAlive() && !var3.isRemoved()) {
            Entity var4 = var1.getEntity();
            if (var4 == var3) {
               return false;
            } else {
               if (var4 instanceof AbstractStandEntity var5 && var5.getOwnerUuid().map(var3.getUUID()::equals).orElse(false)) {
                  return false;
               }

               return var3.hurt(var1, Math.max(0.0F, var2 * 0.75F));
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void playSound(Level var0, Entity var1, SoundEvent var2, float var3, float var4) {
      if (var0 != null && !var0.isClientSide() && var1 != null && var2 != null) {
         var0.playSound(null, var1.getX(), var1.getEyeY(), var1.getZ(), var2, SoundSource.HOSTILE, var3, var4);
      }
   }

   public static boolean startMobTimeStop(LivingEntity var0, AbstractStandEntity var1, int var2) {
      if (var0 == null || !(var0.level() instanceof ServerLevel var3) || var2 <= 0) {
         return false;
      } else if (TuskAct4VTimeStopManager.isActive(var3)) {
         return false;
      } else {
         ensureReflection();
         if (timeStopActiveMapField != null && activeStopCtor != null) {
            try {
               Map var10 = (Map)timeStopActiveMapField.get(null);
               ResourceKey var5 = var3.dimension();
               if (var10.containsKey(var5)) {
                  return false;
               } else {
                  Object var6 = activeStopCtor.newInstance(var0.getUUID(), Math.max(1, var2), Math.max(1, var2), TheWorldTimeStopManager.Reason.NORMAL, 0);
                  recordPreTimeStopSnapshot(var3, var0);
                  var10.put(var5, var6);
                  ModNetwork.sendTimeStopAuthority(var3);
                  int var7 = var1 != null ? var1.getId() : var0.getId();
                  S2CTheWorldTimeStopVfxPacket var8 = new S2CTheWorldTimeStopVfxPacket(
                     var0.getId(), var7, true, var2, var0.getX(), var0.getEyeY(), var0.getZ(), var0.getYRot(), var0.getRandom().nextLong()
                  );
                  ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(() -> var5), var8);
                  playSound(var3, var0, (SoundEvent)ModSounds.THE_WORLD_TIME_STOP.get(), 2.2F, 1.0F);
                  return true;
               }
            } catch (Throwable var9) {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public static boolean handleMobTimeStopTick(ServerLevel var0, UUID var1, Object var2) {
      if (var0 != null && var1 != null && var2 != null) {
         ensureReflection();

         try {
            if (var0.getEntity(var1) instanceof LivingEntity var4 && var4.isAlive() && !var4.isRemoved()) {
               int var5 = activeStopHoldField.getInt(var2);
               if (var5 > 0) {
                  activeStopHoldField.setInt(var2, var5 - 1);
                  return true;
               }

               int var6 = activeStopRemainingField.getInt(var2) - 1;
               activeStopRemainingField.setInt(var2, var6);
               if (var6 > 0 && var6 % 20 == 0) {
                  playSound(var0, var4, (SoundEvent)ModSounds.THE_WORLD_TIME_STOP_CLOCK.get(), 1.4F, 1.0F);
               }

               if (var6 <= 0) {
                  playSound(var0, var4, (SoundEvent)ModSounds.THE_WORLD_TIME_RESUME.get(), 2.0F, 1.0F);
                  return false;
               }

               return true;
            }

            return false;
         } catch (Throwable var7) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void damageEntitiesInCone(LivingEntity var0, double var1, float var3, double var4) {
      if (var0 != null && !var0.level().isClientSide()) {
         Vec3 var6 = new Vec3(var0.getX(), var0.getEyeY(), var0.getZ());
         Vec3 var7 = var0.getLookAngle().normalize();
         AABB var8 = var0.getBoundingBox().inflate(var1);

         for (LivingEntity var11 : var0.level().getEntitiesOfClass(LivingEntity.class, var8)) {
            if (var11 != var0 && !(var11 instanceof AbstractStandEntity) && var11.isAlive()) {
               Vec3 var12 = new Vec3(var11.getX() - var6.x, var11.getEyeY() - var6.y, var11.getZ() - var6.z);
               double var13 = var12.length();
               if (!(var13 > var1 + 0.8)
                  && (!(var13 > 0.2) || !(var12.normalize().dot(var7) < 0.2))
                  && var11.hurt(var0.damageSources().mobAttack(var0), var3)
                  && var4 > 0.0) {
                  Vec3 var15 = var7.scale(var4);
                  var11.push(var15.x, 0.18, var15.z);
               }
            }
         }
      }
   }

   public static void onJCraftBeginTimestop(LivingEntity var0, ServerLevel var1, int var2) {
      if (var0 != null && var1 != null && var2 > 0) {
         recordPreTimeStopSnapshot(var1, var0);

         try {
            int var3 = var0.getId();
            Entity var4 = var0.getFirstPassenger();
            if (var4 != null) {
               var3 = var4.getId();
            }

            S2CTheWorldTimeStopVfxPacket var5 = new S2CTheWorldTimeStopVfxPacket(
               var0.getId(),
               var3,
               true,
               Math.max(2, var2),
               var0.getX(),
               var0.getEyeY(),
               var0.getZ(),
               var0.getYRot(),
               var0.getRandom().nextLong()
            );
            ResourceKey var6 = var1.dimension();
            ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(() -> var6), var5);
            playSound(var1, var0, (SoundEvent)ModSounds.THE_WORLD_TIME_STOP.get(), 2.2F, 1.0F);
         } catch (Throwable var7) {
         }
      }
   }

   public static void onJCraftTimestopTick(LivingEntity var0, int var1) {
      if (var0 != null && var0.level() instanceof ServerLevel var2) {
         try {
            if (var1 > 1 && var1 % 20 == 0) {
               playSound(var2, var0, (SoundEvent)ModSounds.THE_WORLD_TIME_STOP_CLOCK.get(), 1.4F, 1.0F);
            } else if (var1 == 1) {
               playSound(var2, var0, (SoundEvent)ModSounds.THE_WORLD_TIME_RESUME.get(), 2.0F, 1.0F);
            }
         } catch (Throwable var4) {
         }
      }
   }

   public static void onJCraftStopTimestop(Entity var0) {
      if (var0 != null && var0.level() instanceof ServerLevel var1) {
         try {
            playSound(var1, var0, (SoundEvent)ModSounds.THE_WORLD_TIME_RESUME.get(), 2.0F, 1.0F);
            S2CTheWorldTimeStopVfxPacket var5 = new S2CTheWorldTimeStopVfxPacket(
               var0.getId(), var0.getId(), false, 1, var0.getX(), var0.getEyeY(), var0.getZ(), var0.getYRot(), 0L
            );
            ResourceKey var3 = var1.dimension();
            ModNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(() -> var3), var5);
         } catch (Throwable var4) {
         }
      }
   }

   private static void ensureClientVfxReflection() {
      if (!clientVfxReflectionInitDone) {
         clientVfxReflectionInitDone = true;

         try {
            Class var0 = Class.forName("com.jojo.mod.client.effect.TheWorldTimeStopVfx");
            vfxActiveField = var0.getDeclaredField("active");
            vfxActiveField.setAccessible(true);
            Class var1 = Class.forName("com.jojo.mod.client.effect.TheWorldTimeStopVfx$ActiveEffect");
            vfxReleaseStartedField = var1.getDeclaredField("releaseStartedNanos");
            vfxReleaseStartedField.setAccessible(true);
            vfxStoppedDurationField = var1.getDeclaredField("stoppedDurationTicks");
            vfxStoppedDurationField.setAccessible(true);
            vfxAgeTicksMethod = var1.getDeclaredMethod("ageTicks");
            vfxAgeTicksMethod.setAccessible(true);
         } catch (Throwable var2) {
         }
      }
   }

   public static void tickClientTimeStopVfx() {
      ensureClientVfxReflection();
      if (vfxActiveField != null) {
         try {
            Object var0 = vfxActiveField.get(null);
            if (var0 == null) {
               return;
            }

            if (TheWorldClientData.isTimeStopActive()) {
               return;
            }

            long var1 = vfxReleaseStartedField.getLong(var0);
            if (var1 != 0L) {
               return;
            }

            int var3 = vfxStoppedDurationField.getInt(var0);
            if (var3 <= 1) {
               TheWorldTimeStopVfx.finishTimeStop();
               return;
            }

            float var4 = (Float)vfxAgeTicksMethod.invoke(var0);
            int var5 = var3 - (int)var4;
            if (var5 > 0) {
               TheWorldTimeStopVfx.syncRemainingTicks(var5);
            } else {
               TheWorldTimeStopVfx.finishTimeStop();
            }
         } catch (Throwable var6) {
         }
      }
   }

   public static boolean hasJCraftStand(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else {
         try {
            if (JUtils.getStand(var0) != null) {
               return true;
            } else {
               CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(var0);
               return var1 != null && !StandTypeUtil.isNone(var1.getType());
            }
         } catch (Throwable var2) {
            return false;
         }
      }
   }

   public static boolean hasActiveJCraftStand(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else {
         try {
            return JUtils.getStand(var0) != null;
         } catch (Throwable var2) {
            return false;
         }
      }
   }

   public static boolean shouldSuppressSpinPacket(ServerPlayer var0) {
      if (var0 != null && hasJCraftStand(var0)) {
         try {
            return var0.getMainHandItem().getItem() != ModItems.STEEL_BALL.get() && var0.getOffhandItem().getItem() != ModItems.STEEL_BALL.get();
         } catch (Throwable var2) {
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean hasJCraftPower(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else {
         try {
            if (JUtils.getStand(var0) != null) {
               return true;
            } else {
               CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(var0);
               return var1 != null && !StandTypeUtil.isNone(var1.getType()) ? true : JUtils.getSpec(var0) != null;
            }
         } catch (Throwable var2) {
            return false;
         }
      }
   }

   public static boolean toggleJCraftStand(ServerPlayer var0) {
      if (var0 == null) {
         return false;
      } else {
         try {
            CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(var0);
            if (var1 != null && !StandTypeUtil.isNone(var1.getType())) {
               StandEntity var2 = JUtils.getStand(var0);
               if (var2 != null) {
                  var2.desummon();
               } else {
                  JCraft.summon(var0.level(), var0);
                  CombatModeData.setCombatMode(var0, true);
                  ModNetwork.sendVampireSync(var0);
               }

               return true;
            } else {
               return false;
            }
         } catch (Throwable var3) {
            return false;
         }
      }
   }

   public static void setJCraftStandBlocking(ServerPlayer var0, boolean var1) {
      if (var0 != null) {
         try {
            StandEntity var2 = JUtils.getStand(var0);
            if (var2 != null) {
               var2.wantToBlock = var1;
               if (var1) {
                  var2.tryBlock();
               }
            }
         } catch (Throwable var3) {
         }
      }
   }

   public static void clearJCraftStand(ServerPlayer var0) {
      if (var0 != null) {
         try {
            CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(var0);
            if (var1 != null && !StandTypeUtil.isNone(var1.getType())) {
               StandEntity var2 = JUtils.getStand(var0);
               if (var2 != null) {
                  var2.kill();
               }

               var1.setType((StandType)JStandTypeRegistry.NONE.get());
            }
         } catch (Throwable var3) {
         }
      }
   }

   public static void onJCraftStandComponentChanged(Entity var0, StandType var1) {
      if (var0 instanceof ServerPlayer var2 && !StandTypeUtil.isNone(var1)) {
         try {
            if (StandManager.ownsAnyStand(var2)) {
               StandManager.revokeStand(var2);
            }

            CombatModeData.setCombatMode(var2, true);
            ModNetwork.sendVampireSync(var2);
         } catch (Throwable var4) {
         }

         return;
      }
   }

   public static void onJCraftSpecComponentChanged(Entity var0, SpecType var1) {
      if (var0 instanceof ServerPlayer var2 && !SpecTypeUtil.isNone(var1)) {
         try {
            CombatModeData.setCombatMode(var2, true);
            ModNetwork.sendVampireSync(var2);
         } catch (Throwable var4) {
         }

         return;
      }
   }

   public static void resolveCombinedStandAwakening(ServerPlayer var0) {
      if (var0 != null) {
         try {
            CommonStandComponent var1 = JComponentPlatformUtils.getStandComponent(var0);
            boolean var2 = var1 != null && !StandTypeUtil.isNone(var1.getType());
            if (StandManager.ownsAnyStand(var0) || var2) {
               var0.displayClientMessage(Component.translatable("item.jojo.stand_arrow.already_owned").withStyle(ChatFormatting.YELLOW), true);
               return;
            }

            List var3 = StandTypeUtil.streamAllRegular().toList();
            int var4 = var0.getRandom().nextInt(var3.size() + 1);
            if (var4 != 0 && !var3.isEmpty() && var1 != null) {
               StandType var5 = (StandType)var3.get(var4 - 1);
               var1.setType(var5);
               JCraft.summon(var0.level(), var0);
               CombatModeData.setCombatMode(var0, true);
               ModNetwork.sendVampireSync(var0);
               var0.displayClientMessage(Component.translatable("item.jojo.stand_arrow.awakened").withStyle(ChatFormatting.GOLD), true);
            } else {
               StandArrowAcquisition.Result var6 = StandArrowAcquisition.tryAwaken(var0);
               if (var6.status() == StandArrowAcquisition.Status.AWAKENED) {
                  var0.displayClientMessage(Component.translatable("item.jojo.stand_arrow.awakened").withStyle(ChatFormatting.GOLD), true);
               }
            }
         } catch (Throwable var6) {
         }
      }
   }

   private static List<DimensionData> getActiveJCraftTimestops(ServerLevel var0, LivingEntity var1) {
      ArrayList var2 = new ArrayList();
      if (var0 == null) {
         return var2;
      } else {
         ensureReflection();
         if (timestopsListField == null) {
            return var2;
         } else {
            try {
               List var3 = (List)timestopsListField.get(null);
               if (var3 == null) {
                  return var2;
               }

               ResourceKey var4 = var0.dimension();

               for (DimensionData var6 : new ArrayList<DimensionData>(var3)) {
                  if (var6 != null && var4.equals(var6.getWorldKey()) && var6.getUser() != var1) {
                     var2.add(var6);
                  }
               }
            } catch (Throwable var7) {
            }

            return var2;
         }
      }
   }

   private static boolean hasOtherActiveTimeStop(ServerLevel var0, LivingEntity var1) {
      if (var0 != null && var1 != null) {
         UUID var2 = var1.getUUID();
         if (TheWorldTimeStopManager.isActive(var0)) {
            UUID var3 = TheWorldTimeStopManager.getOwner(var0);
            if (var3 == null || !var3.equals(var2)) {
               return true;
            }
         }

         if (TuskAct4VTimeStopManager.isActive(var0)) {
            UUID var4 = TuskAct4VTimeStopManager.getOwner(var0);
            if (var4 == null || !var4.equals(var2)) {
               return true;
            }
         }

         return !getActiveJCraftTimestops(var0, var1).isEmpty();
      } else {
         return false;
      }
   }

   private static void clearJCraftTimeStopTicks(Entity var0) {
      if (var0 != null) {
         try {
            JComponentPlatformUtils.getTimeStopData(var0).ifPresent(var0x -> var0x.setTicks(0));
         } catch (Throwable var2) {
         }
      }
   }

   public static boolean cancelActiveTimeStopsByRtz(ServerLevel var0, LivingEntity var1) {
      if (var0 != null && var1 != null) {
         ensureReflection();
         boolean var2 = false;
         ResourceKey var3 = var0.dimension();
         UUID var4 = var1.getUUID();
         LinkedHashMap var5 = new LinkedHashMap();

         try {
            if (TheWorldTimeStopManager.isActive(var0) && timeStopActiveMapField != null) {
               Map var6 = (Map)timeStopActiveMapField.get(null);
               Object var7 = var6 != null ? var6.get(var3) : null;
               if (var7 != null) {
                  UUID var8 = activeStopOwnerField != null ? (UUID)activeStopOwnerField.get(var7) : null;
                  if (var8 == null || !var8.equals(var4)) {
                     TheWorldStoppedDamageQueue.clearDimension(var0);
                     Entity var9 = var8 != null ? var0.getEntity(var8) : null;
                     if (var9 instanceof ServerPlayer var10) {
                        TheWorldTimeStopManager.finish(var10);
                        var10.displayClientMessage(Component.literal("Return to Zero anulo tu Time Stop.").withStyle(ChatFormatting.GOLD), true);
                     } else {
                        var6.remove(var3);
                        if (releaseFrozenEntitiesMethod != null) {
                           releaseFrozenEntitiesMethod.invoke(null, var0, var7);
                        }

                        ModNetwork.sendTimeStopAuthority(var0);
                        onJCraftStopTimestop((Entity)(var9 != null ? var9 : var1));
                     }

                     if (var9 instanceof LivingEntity var25) {
                        StandEntity var11 = JUtils.getStand(var25);
                        if (var11 != null) {
                           var11.setTsTime(0);
                           var11.cancelMove(true);
                        }
                     }

                     if (var8 != null) {
                        var5.put(var8, var9);
                     }

                     var2 = true;
                  }
               }
            }
         } catch (Throwable var15) {
         }

         try {
            if (TuskAct4VTimeStopManager.isActive(var0)) {
               UUID var16 = TuskAct4VTimeStopManager.getOwner(var0);
               if (var16 == null || !var16.equals(var4)) {
                  ServerPlayer var19 = var16 != null && var0.getPlayerByUUID(var16) instanceof ServerPlayer var21 ? var21 : null;
                  if (var19 != null) {
                     TuskAct4VTimeStopManager.finish(var19);
                     var19.displayClientMessage(Component.literal("Return to Zero anulo tu Time Stop.").withStyle(ChatFormatting.GOLD), true);
                  } else {
                     TuskAct4VTimeStopManager.clearDimension(var0);
                  }

                  if (var16 != null) {
                     var5.put(var16, var19 != null ? var19 : var0.getEntity(var16));
                  }

                  var2 = true;
               }
            }
         } catch (Throwable var14) {
         }

         try {
            for (DimensionData var20 : getActiveJCraftTimestops(var0, var1)) {
               LivingEntity var22 = var20.getUser();
               Vec3 var24 = var20.getPos();
               if (var24 != null) {
                  AABB var26 = new AABB(var24.add(96.0, 96.0, 96.0), var24.subtract(96.0, 96.0, 96.0));

                  for (Entity var12 : var0.getEntities(null, var26)) {
                     clearJCraftTimeStopTicks(var12);
                  }
               }

               if (var22 != null) {
                  JCraft.stopTimestop(var22);
                  clearJCraftTimeStopTicks(var22);
                  StandEntity var27 = JUtils.getStand(var22);
                  if (var27 != null) {
                     var27.setTsTime(0);
                     var27.cancelMove(true);
                     clearJCraftTimeStopTicks(var27);
                  }

                  if (var22 instanceof ServerPlayer var29) {
                     var29.displayClientMessage(Component.literal("Return to Zero anulo tu Time Stop.").withStyle(ChatFormatting.GOLD), true);
                  }

                  var5.put(var22.getUUID(), var22);
               }

               var2 = true;
            }
         } catch (Throwable var13) {
         }

         clearJCraftTimeStopTicks(var1);
         if (var2) {
            applyPreTimeStopRewinds(var0, var1, var5);
            if (var1 instanceof ServerPlayer var18) {
               var18.displayClientMessage(Component.literal("Return to Zero: Time Stop cancelado y retrocedido.").withStyle(ChatFormatting.GOLD), true);
            }
         }

         return var2;
      } else {
         return false;
      }
   }

   private static EntityMarkerType getPreTsMarkerType() {
      EntityMarkerType var0 = preTsMarkerType;
      if (var0 == null) {
         var0 = EntityMarkerType.defaultType(
            CountdownMove.ENTITY_STUFF_TO_SAVE,
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerExtractorRegistry.ALL.get(),
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerInjectorRegistry.ALL.get()
         );
         preTsMarkerType = var0;
      }

      return var0;
   }

   public static void onTheWorldTimeStopStarted(ServerPlayer var0) {
      if (var0 != null) {
         recordPreTimeStopSnapshot(var0.serverLevel(), var0);
      }
   }

   public static void onTuskTimeStopStarted(ServerPlayer var0) {
      if (var0 != null) {
         recordPreTimeStopSnapshot(var0.serverLevel(), var0);
      }
   }

   public static void recordPreTimeStopSnapshot(ServerLevel var0, LivingEntity var1) {
      if (var0 != null && var1 != null) {
         try {
            ResourceKey var2 = var0.dimension();
            long var3 = var0.getGameTime();
            UUID var5 = var1.getUUID();
            Map<UUID, StandMobSupport.PreTimeStopSnapshot> var6 = PRE_TS_SNAPSHOTS.computeIfAbsent(var2, var0x -> new ConcurrentHashMap<>());
            StandMobSupport.PreTimeStopSnapshot var7 = (StandMobSupport.PreTimeStopSnapshot)var6.get(var5);
            if (var7 != null && var7.gameTime == var3) {
               return;
            }

            var6.entrySet().removeIf(var2x -> var3 - ((StandMobSupport.PreTimeStopSnapshot)var2x.getValue()).gameTime > 1200L);
            EntityMarkerType var8 = getPreTsMarkerType();
            ArrayList var9 = new ArrayList();
            LinkedHashMap var10 = new LinkedHashMap();
            HashSet var11 = new HashSet();
            savePreTsEntity(var8, var1, var9, var10, var11);
            StandEntity var12 = JUtils.getStand(var1);
            if (var12 != null) {
               savePreTsEntity(var8, var12, var9, var10, var11);
            }

            Entity var13 = var1.getFirstPassenger();
            if (var13 != null) {
               savePreTsEntity(var8, var13, var9, var10, var11);
            }

            Entity var14 = var1.getVehicle();
            if (var14 != null) {
               savePreTsEntity(var8, var14, var9, var10, var11);
            }

            var6.put(var5, new StandMobSupport.PreTimeStopSnapshot(var5, var3, var1.position(), var9, var10));
         } catch (Throwable var15) {
         }
      }
   }

   private static void savePreTsEntity(EntityMarkerType var0, Entity var1, List<EntityMarker> var2, Map<UUID, Vec3> var3, Set<UUID> var4) {
      if (var1 != null) {
         UUID var5 = var1.getUUID();
         if (var4.add(var5)) {
            if (var0.shouldSave(var5, var1)) {
               var2.add(var0.save(var5, var1));
               var3.put(var5, var1.position());
            }
         }
      }
   }

   private static void applyPreTimeStopRewinds(ServerLevel var0, LivingEntity var1, Map<UUID, Entity> var2) {
      if (var0 != null && var1 != null) {
         try {
            ResourceKey var3 = var0.dimension();
            Map var4 = PRE_TS_SNAPSHOTS.get(var3);
            if (var4 == null || var4.isEmpty()) {
               sendRewindShaderEffect(var0, var1, var1, var1.position());
               return;
            }

            ArrayList<StandMobSupport.PreTimeStopSnapshot> var5 = new ArrayList<>();
            if (var2 != null && !var2.isEmpty()) {
               for (UUID var7 : var2.keySet()) {
                  StandMobSupport.PreTimeStopSnapshot var8 = (StandMobSupport.PreTimeStopSnapshot)var4.remove(var7);
                  if (var8 != null) {
                     var5.add(var8);
                  }
               }
            }

            if (var5.isEmpty()) {
               UUID var15 = var1.getUUID();
               Iterator var17 = var4.entrySet().iterator();

               while (var17.hasNext()) {
                  Entry var19 = (Entry)var17.next();
                  if (!((UUID)var19.getKey()).equals(var15)) {
                     var5.add((StandMobSupport.PreTimeStopSnapshot)var19.getValue());
                     var17.remove();
                  }
               }
            }

            if (var5.isEmpty()) {
               sendRewindShaderEffect(var0, var1, var1, var1.position());
               return;
            }

            EntityMarkerType var16 = getPreTsMarkerType();

            for (StandMobSupport.PreTimeStopSnapshot var20 : var5) {
               Entity var9 = var2 != null ? (Entity)var2.get(var20.casterUuid) : null;
               if (var9 == null) {
                  var9 = var0.getEntity(var20.casterUuid);
               }

               Vec3 var10 = var9 != null ? var9.position() : var20.casterPrePos;

               for (Entry var12 : var20.prePositions.entrySet()) {
                  Entity var13 = var0.getEntity((UUID)var12.getKey());
                  if (var13 != null && var13.isAlive()) {
                     sendRewindTrailFeedback(var0, var1, var13, (Vec3)var12.getValue());
                  }
               }

               for (EntityMarker var23 : var20.markers) {
                  if (var16.shouldLoad(var23, var0)) {
                     var16.load(var23, var0);
                  }
               }

               spawnRewindTrailParticles(var0, var10, var20.casterPrePos);
               sendRewindShaderEffect(var0, var1, var9, var20.casterPrePos);
               if (var9 instanceof LivingEntity var22) {
                  playSound(var0, var22, (SoundEvent)JSoundRegistry.MANDOM_REWIND.get(), 1.6F, 1.0F);
               } else {
                  playSound(var0, var1, (SoundEvent)JSoundRegistry.MANDOM_REWIND.get(), 1.6F, 1.0F);
               }
            }
         } catch (Throwable var14) {
         }
      }
   }

   private static void sendRewindTrailFeedback(ServerLevel var0, LivingEntity var1, Entity var2, Vec3 var3) {
      if (var0 != null && var2 != null && var3 != null) {
         try {
            HashSet var4 = new HashSet();

            for (ServerPlayer var6 : var0.players()) {
               boolean var7 = var6 == var1 || var6 == var2 || var6.distanceToSqr(var3) <= 4096.0 || var6.distanceTo(var2) <= 64.0F;
               if (var7 && var4.add(var6.getUUID())) {
                  FriendlyByteBuf var8 = new FriendlyByteBuf(Unpooled.buffer());
                  var8.writeShort(7);
                  var8.writeInt(var2.getId());
                  var8.writeDouble(var3.x);
                  var8.writeDouble(var3.y);
                  var8.writeDouble(var3.z);
                  ServerChannelFeedbackPacket.send(var6, var8);
               }
            }
         } catch (Throwable var9) {
         }
      }
   }

   private static void sendRewindShaderEffect(ServerLevel var0, LivingEntity var1, Entity var2, Vec3 var3) {
      if (var0 != null) {
         try {
            Vector3f var4 = new Vector3f(1.0F, 0.85F, 0.25F);
            StandEntity var5 = var1 != null ? JUtils.getStand(var1) : null;
            if (var5 != null && var5.getAuraColor() != null) {
               var4 = var5.getAuraColor();
            }

            HashSet var6 = new HashSet();

            for (ServerPlayer var8 : var0.players()) {
               boolean var9 = var8 == var1
                  || var8 == var2
                  || var1 != null && var8.distanceTo(var1) <= 64.0F
                  || var2 != null && var8.distanceTo(var2) <= 64.0F
                  || var3 != null && var8.distanceToSqr(var3) <= 4096.0;
               if (var9 && var6.add(var8.getUUID())) {
                  ShaderActivationPacket.sendMandomRewind(var8, 25, var4);
               }
            }
         } catch (Throwable var10) {
         }
      }
   }

   private static void spawnRewindTrailParticles(ServerLevel var0, Vec3 var1, Vec3 var2) {
      if (var0 != null && var1 != null && var2 != null) {
         try {
            SimpleParticleType var3 = (SimpleParticleType)JParticleTypeRegistry.INVERSION.get();
            SimpleParticleType var4 = (SimpleParticleType)JParticleTypeRegistry.COOLDOWN_CANCEL.get();
            byte var5 = 18;

            for (int var6 = 0; var6 <= var5; var6++) {
               double var7 = (double)var6 / (double)var5;
               double var9 = var1.x + (var2.x - var1.x) * var7;
               double var11 = var1.y + (var2.y - var1.y) * var7 + 1.0;
               double var13 = var1.z + (var2.z - var1.z) * var7;
               var0.sendParticles(var3, var9, var11, var13, 2, 0.2, 0.4, 0.2, 0.02);
               if (var6 % 3 == 0) {
                  var0.sendParticles(var4, var9, var11, var13, 2, 0.15, 0.3, 0.15, 0.01);
               }
            }

            var0.sendParticles(var3, var2.x, var2.y + 1.0, var2.z, 16, 0.45, 0.8, 0.45, 0.05);
         } catch (Throwable var15) {
         }
      }
   }

   public static boolean tryRtzCancelTimeStop(GEREntity var0, ReturnToZeroMove<?> var1) {
      if (var0 != null && var0.level() instanceof ServerLevel var2) {
         LivingEntity var8 = var0.getUser();
         if (var8 != null && hasOtherActiveTimeStop(var2, var8)) {
            try {
               CooldownType var4 = CooldownType.STAND_ULTIMATE;
               if (var1 != null) {
                  MoveMap.Entry var5 = var0.getMoveMap().getEntry((net.arna.jcraft.api.attack.moves.AbstractMove<?, ? super GEREntity>)var1);
                  if (var5 != null && var5.getCooldownType() != null) {
                     var4 = var5.getCooldownType();
                  }

                  if (var1.getCooldown() > 0) {
                     CommonCooldownsComponent var6 = JComponentPlatformUtils.getCooldowns(var8);
                     if (var6.getCooldown(var4) > 0) {
                        return false;
                     }

                     var6.setCooldown(var4, var1.getCooldown());
                  }
               }

               if (var0.getMoveStun() > 0) {
                  var0.cancelMove(false);
               }

               boolean var9 = cancelActiveTimeStopsByRtz(var2, var8);
               clearJCraftTimeStopTicks(var0);
               restoreHealthByRtz(var2, var8, !var9);
               playSound(var2, var8, (SoundEvent)JSoundRegistry.GER_RTZ.get(), 1.5F, 1.0F);
               return true;
            } catch (Throwable var7) {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void onReturnToZeroInitStarted(GEREntity var0) {
      if (var0 != null && var0.level() instanceof ServerLevel var1) {
         LivingEntity var3 = var0.getUser();
         if (var3 != null) {
            restoreHealthByRtz(var1, var3, true);
         }
      }
   }

   public static void onReturnToZeroPrepared(IAttacker<?, ?> var0) {
      if (var0 != null && var0.getEntityWorld() instanceof ServerLevel var1) {
         LivingEntity var3 = var0.getUser();
         if (var3 != null) {
            restoreHealthByRtz(var1, var3, true);
         }
      }
   }

   public static void onReturnToZeroActivated(IAttacker<?, ?> var0) {
      if (var0 != null && var0.getEntityWorld() instanceof ServerLevel var1) {
         LivingEntity var4 = var0.getUser();
         if (var4 != null) {
            boolean var3 = cancelActiveTimeStopsByRtz(var1, var4);
            clearJCraftTimeStopTicks(var4);
            clearJCraftTimeStopTicks(var0.getBaseEntity());
            restoreHealthByRtz(var1, var4, !var3);
         }
      }
   }

   private static boolean restoreHealthByRtz(ServerLevel var0, LivingEntity var1, boolean var2) {
      if (var0 != null && var1 != null && var1.isAlive()) {
         try {
            float var3 = var1.getHealth();
            float var4 = var1.getMaxHealth();
            if (!(var3 >= var4) && !(var4 <= 0.0F)) {
               var1.setHealth(var4);
               Vec3 var5 = var1.position();
               var0.sendParticles(
                  (SimpleParticleType)JParticleTypeRegistry.COOLDOWN_CANCEL.get(), var5.x, var5.y + 1.0, var5.z, 18, 0.45, 0.7, 0.45, 0.04
               );
               var0.sendParticles(
                  (SimpleParticleType)JParticleTypeRegistry.INVERSION.get(), var5.x, var5.y + 1.0, var5.z, 12, 0.35, 0.6, 0.35, 0.02
               );
               if (var2) {
                  playSound(var0, var1, (SoundEvent)JSoundRegistry.MANDOM_REWIND.get(), 1.3F, 1.05F);
                  sendRewindShaderEffect(var0, var1, var1, var5);
               }

               if (var1 instanceof ServerPlayer var6) {
                  var6.displayClientMessage(Component.literal("Return to Zero: vida restaurada.").withStyle(ChatFormatting.GOLD), true);
               }

               return true;
            } else {
               return false;
            }
         } catch (Throwable var7) {
            return false;
         }
      } else {
         return false;
      }
   }

   private static final class PreTimeStopSnapshot {
      final UUID casterUuid;
      final long gameTime;
      final Vec3 casterPrePos;
      final List<EntityMarker> markers;
      final Map<UUID, Vec3> prePositions;

      PreTimeStopSnapshot(UUID var1, long var2, Vec3 var4, List<EntityMarker> var5, Map<UUID, Vec3> var6) {
         this.casterUuid = var1;
         this.gameTime = var2;
         this.casterPrePos = var4;
         this.markers = var5;
         this.prePositions = var6;
      }
   }
}
