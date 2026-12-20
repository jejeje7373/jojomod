package com.jojo.mod.client.finale;

import com.jojo.mod.cinematic.RaceFinaleSpline;
import com.jojo.mod.cinematic.RaceFinaleTerrainSampler;
import com.jojo.mod.cinematic.RaceFinaleTimeline;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.ModCustomMobs;
import com.jojo.mod.mob.YefriEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Actores visuales puramente client-side (6 caballos + 6 jinetes) movidos a lo largo de
 * la spline Catmull-Rom precalculada por A*, con ground snapping exacto por VoxelShape,
 * yaw tangencial suave y carriles laterales dinamicos anti-colision.
 */
public final class RaceFinaleActorPool {
   public static final int SLOT_COUNT = 6;

   private final Horse[] horses = new Horse[SLOT_COUNT];
   private final LivingEntity[] riders = new LivingEntity[SLOT_COUNT];
   private final RaceFinaleGeckoBridge[] geckoBridges = new RaceFinaleGeckoBridge[SLOT_COUNT];
   private final Vec3[] prevPositions = new Vec3[SLOT_COUNT];
   private final Vec3[] currPositions = new Vec3[SLOT_COUNT];
   private final Vec3[] currVelocities = new Vec3[SLOT_COUNT];
   private final Vec3[] currForwardDirs = new Vec3[SLOT_COUNT];
   private final Vec3[] currRightDirs = new Vec3[SLOT_COUNT];
   private final float[] currYaws = new float[SLOT_COUNT];
   private final double[] smoothLanes = new double[SLOT_COUNT];
   private final float[] currBanks = new float[SLOT_COUNT];
   private final double[] smoothY = new double[SLOT_COUNT];
   private final float[] gallopPhases = new float[SLOT_COUNT];

   private RaceFinaleSpline spline;
   private Vec3 originPos = Vec3.ZERO;
   private Vec3 defaultForward = new Vec3(0.0, 0.0, 1.0);
   private Vec3 defaultRight = new Vec3(-1.0, 0.0, 0.0);
   private int winnerSlot = 0;

   public void init(Minecraft mc, RaceFinaleSpline spline, int winnerSlot, float initialAudioSec) {
      clear();
      ClientLevel level = mc.level;
      if (level == null || mc.player == null || spline == null) {
         return;
      }
      this.spline = spline;
      this.originPos = spline.getStartPos();
      RaceFinaleSpline.Sample s0 = spline.sampleByProgress(0.0);
      this.defaultForward = s0.forwardDir();
      this.defaultRight = s0.rightDir();
      this.winnerSlot = Mth.clamp(winnerSlot, 0, SLOT_COUNT - 1);

      double totalLen = spline.getTotalLength();
      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         double dist = RaceFinaleTimeline.computeSplineDistance(slot, this.winnerSlot, initialAudioSec, totalLen);
         RaceFinaleSpline.Sample center = spline.sampleByDistance(dist);
         double desiredLane = RaceFinaleTimeline.computeLaneOffset(slot, this.winnerSlot, initialAudioSec);
         double refY = RaceFinaleTerrainSampler.snapGroundY(level, center.pos().x, center.pos().z, center.pos().y, 10);
         double safeLane = RaceFinaleTerrainSampler.resolveSafeLateralOffset(level, center.pos(), center.rightDir(), refY, desiredLane);
         this.smoothLanes[slot] = safeLane;

         double x = center.pos().x + center.rightDir().x * safeLane;
         double z = center.pos().z + center.rightDir().z * safeLane;
         double y = RaceFinaleTerrainSampler.snapGroundY(level, x, z, refY, 10);
         this.smoothY[slot] = y;

         Vec3 initPos = new Vec3(x, y, z);
         this.prevPositions[slot] = initPos;
         this.currPositions[slot] = initPos;
         this.currVelocities[slot] = Vec3.ZERO;
         this.currForwardDirs[slot] = center.forwardDir();
         this.currRightDirs[slot] = center.rightDir();
         this.currYaws[slot] = center.yawDeg();
         this.currBanks[slot] = 0.0F;
         this.gallopPhases[slot] = slot * 1.37F;
         this.geckoBridges[slot] = new RaceFinaleGeckoBridge(slot);

         Horse horse = EntityType.HORSE.create(level);
         if (horse != null) {
            horse.setTamed(true);
            horse.equipSaddle(null);
            styleHorse(horse, slot);
            syncEntityTransform(horse, initPos, this.currYaws[slot]);
            this.horses[slot] = horse;
         }

         LivingEntity rider = createClientRider(mc, level, slot, initPos);
         if (rider != null) {
            if (horse != null) {
               rider.startRiding(horse, true);
            }
            syncEntityTransform(rider, initPos.add(0.0, 1.08, 0.0), this.currYaws[slot]);
            this.riders[slot] = rider;
         }
      }
   }

   public void updateFrame(Minecraft mc, float audioElapsedSec, float deltaSec, float deltaTicks) {
      ClientLevel level = mc.level;
      if (level == null || this.spline == null) {
         return;
      }
      float timeScale = RaceFinaleTimeline.getVisualTimeScale(audioElapsedSec);
      boolean effort = RaceFinaleTimeline.isEffortMode(audioElapsedSec);
      double totalLen = this.spline.getTotalLength();

      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         Vec3 prev = this.currPositions[slot] != null ? this.currPositions[slot] : this.originPos;
         this.prevPositions[slot] = prev;
         float prevYaw = this.currYaws[slot];

         double dist = RaceFinaleTimeline.computeSplineDistance(slot, this.winnerSlot, audioElapsedSec, totalLen);
         RaceFinaleSpline.Sample center = this.spline.sampleByDistance(dist);
         RaceFinaleSpline.Sample ahead = this.spline.sampleByDistance(dist + 2.2);

         // Carril lateral dinamico: estrecha hacia el centro cuando hay paredes, arboles, agua o grietas
         double desiredLane = RaceFinaleTimeline.computeLaneOffset(slot, this.winnerSlot, audioElapsedSec);
         double safeLane = RaceFinaleTerrainSampler.resolveSafeLateralOffset(
            level, center.pos(), center.rightDir(), this.smoothY[slot], desiredLane
         );
         boolean narrowing = Math.abs(safeLane) < Math.abs(this.smoothLanes[slot]);
         double laneRate = 1.0 - Math.exp(-deltaSec * (narrowing ? 12.0 : 5.5));
         double oldLane = this.smoothLanes[slot];
         this.smoothLanes[slot] = Mth.lerp(laneRate, oldLane, safeLane);

         double x = center.pos().x + center.rightDir().x * this.smoothLanes[slot];
         double z = center.pos().z + center.rightDir().z * this.smoothLanes[slot];

         // Ground snapping exacto por VoxelShape (+-2 bloques respecto a la Y previa)
         double targetY = RaceFinaleTerrainSampler.snapGroundY(level, x, z, this.smoothY[slot], 2);
         double yAlpha = 1.0 - Math.exp(-deltaSec * (targetY > this.smoothY[slot] ? 14.0 : 10.0));
         this.smoothY[slot] = Mth.lerp(yAlpha, this.smoothY[slot], targetY);

         Vec3 nextPos = new Vec3(x, this.smoothY[slot], z);
         this.currVelocities[slot] = deltaSec > 1.0E-4F
            ? nextPos.subtract(prev).scale(1.0 / (double)deltaSec)
            : Vec3.ZERO;
         this.currPositions[slot] = nextPos;

         // Tangente suave apuntando al punto adelantado de la spline + carril
         double aheadX = ahead.pos().x + ahead.rightDir().x * this.smoothLanes[slot];
         double aheadZ = ahead.pos().z + ahead.rightDir().z * this.smoothLanes[slot];
         Vec3 tangentRaw = new Vec3(aheadX - x, 0.0, aheadZ - z);
         Vec3 targetFwd = tangentRaw.lengthSqr() > 0.05 ? tangentRaw.normalize() : center.forwardDir();
         float targetYaw = (float)(Mth.atan2(targetFwd.z, targetFwd.x) * (180.0 / Math.PI)) - 90.0F;
         float yawAlpha = deltaSec > 1.0E-4F ? (float)(1.0 - Math.exp(-deltaSec * 10.0)) : 1.0F;
         float newYaw = Mth.rotLerp(yawAlpha, prevYaw, targetYaw);
         this.currYaws[slot] = newYaw;

         double yawRad = Math.toRadians(newYaw + 90.0F);
         Vec3 fwd = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad)).normalize();
         this.currForwardDirs[slot] = fwd;
         this.currRightDirs[slot] = new Vec3(-fwd.z, 0.0, fwd.x);

         float laneVel = deltaSec > 1.0E-4F ? (float)((this.smoothLanes[slot] - oldLane) / deltaSec) : 0.0F;
         float yawRate = deltaSec > 1.0E-4F ? Mth.wrapDegrees(newYaw - prevYaw) / deltaSec : 0.0F;
         float targetBank = Mth.clamp(laneVel * 4.5F + yawRate * 0.14F, -12.0F, 12.0F);
         this.currBanks[slot] = Mth.lerp(Math.min(1.0F, deltaSec * 8.0F), this.currBanks[slot], targetBank);

         boolean isWinnerSurging = (slot == this.winnerSlot) && RaceFinaleTimeline.isWinnerSurging(audioElapsedSec);
         float cadence = effort ? (isWinnerSurging ? 0.92F : 0.72F) : 0.60F;
         this.gallopPhases[slot] += deltaTicks * cadence * timeScale;

         if (this.geckoBridges[slot] != null) {
            this.geckoBridges[slot].advance(deltaTicks, audioElapsedSec, slot == this.winnerSlot);
         }

         Horse horse = this.horses[slot];
         if (horse != null) {
            horse.tickCount++;
            syncEntityTransform(horse, nextPos, newYaw);
         }
         LivingEntity rider = this.riders[slot];
         if (rider != null) {
            rider.tickCount++;
            syncEntityTransform(rider, nextPos.add(0.0, 1.08, 0.0), newYaw);
         }

         // Particulas de polvo y tierra bajo los cascos sincronizadas a la velocidad visual
         if (audioElapsedSec < RaceFinaleTimeline.CLOSE_START_SEC && deltaSec > 0.0001F && (Math.random() < (0.58 * timeScale))) {
            spawnHoofDust(level, nextPos, fwd, timeScale, effort);
         }
      }
   }

   public void renderAll(Minecraft mc, PoseStack poseStack, BufferSource buffers, float partialTick) {
      ClientLevel level = mc.level;
      if (level == null) {
         return;
      }
      EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         Horse horse = this.horses[slot];
         LivingEntity rider = this.riders[slot];
         if (horse == null || rider == null) {
            continue;
         }
         Vec3 pos = getInterpolatedPos(slot, partialTick);
         float yaw = this.currYaws[slot];
         float bankDeg = this.currBanks[slot];
         BlockPos bp = BlockPos.containing(pos.x, pos.y + 0.8, pos.z);
         int light = LevelRenderer.getLightColor(level, bp);

         poseStack.pushPose();
         poseStack.translate(pos.x, pos.y, pos.z);
         poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
         poseStack.mulPose(Axis.ZP.rotationDegrees(bankDeg));
         poseStack.mulPose(Axis.YP.rotationDegrees(yaw));

         syncEntityTransform(horse, pos, yaw);
         dispatcher.render(horse, 0.0, 0.0, 0.0, yaw, partialTick, poseStack, buffers, light);

         syncEntityTransform(rider, pos.add(0.0, 1.06, 0.0), yaw);
         dispatcher.render(rider, 0.0, 1.06, 0.0, yaw, partialTick, poseStack, buffers, light);

         poseStack.popPose();
      }
      buffers.endBatch();
   }

   public Vec3 getInterpolatedPos(int slot, float partialTick) {
      int idx = Mth.clamp(slot, 0, SLOT_COUNT - 1);
      return this.currPositions[idx] != null ? this.currPositions[idx] : this.originPos;
   }

   public Vec3 getVelocity(int slot) {
      int idx = Mth.clamp(slot, 0, SLOT_COUNT - 1);
      return this.currVelocities[idx] != null ? this.currVelocities[idx] : Vec3.ZERO;
   }

   public Vec3 getForwardDir(int slot) {
      int idx = Mth.clamp(slot, 0, SLOT_COUNT - 1);
      return this.currForwardDirs[idx] != null ? this.currForwardDirs[idx] : this.defaultForward;
   }

   public Vec3 getRightDir(int slot) {
      int idx = Mth.clamp(slot, 0, SLOT_COUNT - 1);
      return this.currRightDirs[idx] != null ? this.currRightDirs[idx] : this.defaultRight;
   }

   public Vec3 getPackForwardDir() {
      Vec3 sum = Vec3.ZERO;
      for (int i = 0; i < SLOT_COUNT; i++) {
         if (this.currForwardDirs[i] != null) {
            sum = sum.add(this.currForwardDirs[i]);
         }
      }
      return sum.lengthSqr() > 1.0E-5 ? sum.normalize() : this.defaultForward;
   }

   public Vec3 getPackRightDir() {
      Vec3 fwd = getPackForwardDir();
      return new Vec3(-fwd.z, 0.0, fwd.x);
   }

   /** Posicion exacta de los ojos del jinete montado (nunca la posicion base del caballo). */
   public Vec3 getRiderEyePos(int slot, float partialTick) {
      int idx = Mth.clamp(slot, 0, SLOT_COUNT - 1);
      Vec3 horsePos = getInterpolatedPos(idx, partialTick);
      Vec3 fwd = getForwardDir(idx);
      float gallopBounce = -0.024F * Mth.sin(this.gallopPhases[idx]);
      return horsePos.add(fwd.scale(0.18)).add(0.0, 2.45 + (double)gallopBounce, 0.0);
   }

   public Vec3 getPackCenter(float partialTick, int excludeSlot) {
      double sx = 0.0;
      double sy = 0.0;
      double sz = 0.0;
      int n = 0;
      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         if (slot == excludeSlot) {
            continue;
         }
         Vec3 p = getInterpolatedPos(slot, partialTick);
         sx += p.x;
         sy += p.y;
         sz += p.z;
         n++;
      }
      return n > 0 ? new Vec3(sx / n, sy / n, sz / n) : this.originPos;
   }

   public int findActorHorseSlot(Entity entity) {
      if (entity == null) {
         return -1;
      }
      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         if (this.horses[slot] == entity) {
            return slot;
         }
      }
      return -1;
   }

   public int findActorRiderSlot(Entity entity) {
      if (entity == null) {
         return -1;
      }
      for (int slot = 0; slot < SLOT_COUNT; slot++) {
         if (this.riders[slot] == entity) {
            return slot;
         }
      }
      return -1;
   }

   public boolean isActor(Entity entity) {
      return findActorHorseSlot(entity) >= 0 || findActorRiderSlot(entity) >= 0;
   }

   public LivingEntity getRider(int slot) {
      return this.riders[Mth.clamp(slot, 0, SLOT_COUNT - 1)];
   }

   public float getGallopPhase(int slot) {
      return this.gallopPhases[Mth.clamp(slot, 0, SLOT_COUNT - 1)];
   }

   public RaceFinaleGeckoBridge getGeckoBridge(int slot) {
      return this.geckoBridges[Mth.clamp(slot, 0, SLOT_COUNT - 1)];
   }

   public void clear() {
      this.spline = null;
      for (int i = 0; i < SLOT_COUNT; i++) {
         this.horses[i] = null;
         this.riders[i] = null;
         this.geckoBridges[i] = null;
         this.prevPositions[i] = null;
         this.currPositions[i] = null;
         this.currVelocities[i] = null;
         this.currForwardDirs[i] = null;
         this.currRightDirs[i] = null;
         this.currYaws[i] = 0.0F;
         this.smoothLanes[i] = 0.0;
         this.currBanks[i] = 0.0F;
      }
   }

   private LivingEntity createClientRider(Minecraft mc, ClientLevel level, int slot, Vec3 pos) {
      LivingEntity rider;
      switch (slot) {
         case 0 -> {
            RemotePlayer rp = new RemotePlayer(level, mc.player.getGameProfile());
            rp.setCustomName(Component.literal(mc.player.getScoreboardName()));
            rider = rp;
         }
         case 1 -> {
            @SuppressWarnings("unchecked")
            EntityType<GyroZeppeliEntity> t = (EntityType<GyroZeppeliEntity>)ModCustomMobs.GYRO_ZEPPELI.get();
            rider = t.create(level);
         }
         case 2 -> {
            HabitantEntity diego = ModCustomMobs.HABITANT.get().create(level);
            if (diego != null) {
               diego.setDiegoRacer(true);
               diego.setHasStand(false);
            }
            rider = diego;
         }
         case 3 -> {
            @SuppressWarnings("unchecked")
            EntityType<FukoEntity> t = (EntityType<FukoEntity>)ModCustomMobs.FUKO.get();
            rider = t.create(level);
         }
         case 4 -> {
            YefriEntity yefri = ModCustomMobs.YEFRI.get().create(level);
            if (yefri != null) {
               yefri.setViolent(false);
               yefri.setBossBarVisible(false);
            }
            rider = yefri;
         }
         default -> {
            HabitantEntity silas = ModCustomMobs.HABITANT.get().create(level);
            if (silas != null) {
               silas.configureAsSilas(BlockPos.containing(pos));
               silas.setHasStand(false);
            }
            rider = silas;
         }
      }
      return rider;
   }

   private void spawnHoofDust(ClientLevel level, Vec3 horsePos, Vec3 fwd, float timeScale, boolean effort) {
      BlockPos groundBp = BlockPos.containing(horsePos.x, horsePos.y - 0.35, horsePos.z);
      BlockState ground = level.getBlockState(groundBp);
      boolean onWater = RaceFinaleTerrainSampler.isWaterBlock(level, groundBp)
         || RaceFinaleTerrainSampler.isWaterBlock(level, groundBp.above());
      Vec3 dustBase = horsePos.subtract(fwd.scale(0.85)).add(0.0, 0.12, 0.0);
      double speedBack = (effort ? 0.14 : 0.09) * timeScale;
      if (onWater) {
         for (int i = 0; i < 3; i++) {
            level.addParticle(
               ParticleTypes.SPLASH,
               dustBase.x + (Math.random() - 0.5) * 0.55,
               horsePos.y + 0.06,
               dustBase.z + (Math.random() - 0.5) * 0.55,
               -fwd.x * speedBack * 1.4,
               0.09 * timeScale,
               -fwd.z * speedBack * 1.4
            );
         }
         level.addParticle(
            ParticleTypes.CLOUD,
            dustBase.x + (Math.random() - 0.5) * 0.45,
            horsePos.y + 0.08,
            dustBase.z + (Math.random() - 0.5) * 0.45,
            -fwd.x * speedBack,
            0.03 * timeScale,
            -fwd.z * speedBack
         );
         return;
      }
      level.addParticle(
         ParticleTypes.CLOUD,
         dustBase.x + (Math.random() - 0.5) * 0.45,
         dustBase.y + Math.random() * 0.18,
         dustBase.z + (Math.random() - 0.5) * 0.45,
         -fwd.x * speedBack,
         0.025 * timeScale,
         -fwd.z * speedBack
      );
      if (!ground.isAir()) {
         level.addParticle(
            new BlockParticleOption(ParticleTypes.FALLING_DUST, ground),
            dustBase.x + (Math.random() - 0.5) * 0.35,
            dustBase.y + 0.08,
            dustBase.z + (Math.random() - 0.5) * 0.35,
            -fwd.x * speedBack * 1.2,
            0.06 * timeScale,
            -fwd.z * speedBack * 1.2
         );
      }
   }

   private static void styleHorse(Horse horse, int slot) {
      switch (slot) {
         case 0 -> {
            horse.setVariant(Variant.CREAMY);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
         }
         case 1 -> {
            horse.setVariant(Variant.BROWN);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
         }
         case 2 -> {
            horse.setVariant(Variant.WHITE);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.IRON_HORSE_ARMOR));
         }
         case 3 -> {
            horse.setVariant(Variant.CHESTNUT);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.LEATHER_HORSE_ARMOR));
         }
         case 4 -> {
            horse.setVariant(Variant.BLACK);
            horse.inventory.setItem(AbstractHorse.INV_SLOT_ARMOR, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
         }
         default -> horse.setVariant(Variant.DARK_BROWN);
      }
   }

   private static void syncEntityTransform(LivingEntity e, Vec3 pos, float yaw) {
      e.setPosRaw(pos.x, pos.y, pos.z);
      e.xOld = pos.x;
      e.yOld = pos.y;
      e.zOld = pos.z;
      e.xo = pos.x;
      e.yo = pos.y;
      e.zo = pos.z;
      e.setYRot(yaw);
      e.yRotO = yaw;
      e.setYBodyRot(yaw);
      e.yBodyRotO = yaw;
      e.setYHeadRot(yaw);
      e.yHeadRotO = yaw;
      e.setXRot(0.0F);
      e.xRotO = 0.0F;
   }
}
