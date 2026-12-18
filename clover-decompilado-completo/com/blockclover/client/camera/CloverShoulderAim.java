package com.blockclover.client.camera;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientPageCast;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.WorldInteractRules;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverMeleeTarget;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.AimPointPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class CloverShoulderAim {
   private static final double BLOCK_RANGE = 256.0;
   private static final double ENTITY_RANGE = 64.0;
   private static final double TARGET_MIN_DISTANCE = 0.5;
   private static final double TARGET_MIN_DOT = 0.1;
   private static final double LOOK_BEHIND = 2.5;
   private static final int USE_TICKS = 30;
   private static final int HEARTBEAT_TICKS = 10;
   private static final float FOCUS_TURN_UNLOCK_DEG = 3.0F;
   private static int cachedTick = Integer.MIN_VALUE;
   @Nullable
   private static float[] cachedRotation;
   private static int lookTick = Integer.MIN_VALUE;
   private static float lookPartial = Float.NaN;
   private static float lookCameraYaw;
   private static float lookCameraPitch;
   private static Vec3 lookCameraPosition = Vec3.ZERO;
   @Nullable
   private static Vec3 lookTarget;
   private static Vec3 lookRayStart = Vec3.ZERO;
   private static int targetEntity = -1;
   private static int lookEntity = -1;
   private static boolean targetHit;
   private static boolean lookHit;
   private static long seenFocusHitTick = Long.MIN_VALUE;
   private static int seenFocusTarget = -1;
   private static float focusHitYaw;
   private static float focusHitPitch;
   private static int usedTick = Integer.MIN_VALUE;
   private static Vec3 rayStart = Vec3.ZERO;
   @Nullable
   private static Vec3 sentPoint;
   private static Vec3 sentRayOffset = Vec3.ZERO;
   private static boolean sentActive;
   private static int sentTick;

   private CloverShoulderAim() {
   }

   public static boolean active(@Nullable Entity entity) {
      Minecraft minecraft = Minecraft.getInstance();
      if (entity instanceof LocalPlayer player
         && player == minecraft.player
         && !player.isSpectator()
         && CloverShoulderCamera.applies(player)
         && !CloverFollowCamera.previewing()) {
         Camera camera = minecraft.gameRenderer.mainCamera();
         return camera.isInitialized() && camera.entity() == player && CloverFollowCamera.owns(camera);
      } else {
         return false;
      }
   }

   @Nullable
   public static Vec3 target(Entity entity, float partialTicks) {
      return target(entity, partialTicks, false);
   }

   @Nullable
   private static Vec3 target(Entity entity, float partialTicks, boolean outline) {
      targetHit = false;
      if (!active(entity)) {
         return null;
      } else {
         Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
         Vector3fc f = camera.forwardVector();
         Vec3 forward = new Vec3(f.x(), f.y(), f.z());
         if (forward.lengthSqr() < 1.0E-6) {
            return null;
         } else {
            forward = forward.normalize();
            Vec3 eye = entity.getEyePosition(partialTicks);
            Vec3 start = CloverAimMath.rayStart(camera.position(), forward, eye);
            rayStart = start;
            Vec3 end = start.add(forward.scale(256.0));
            BlockHitResult block = outline
               ? entity.level().clip(new ClipContext(start, end, Block.OUTLINE, Fluid.NONE, entity))
               : SpellClip.clip(entity.level(), start, end, entity);
            Vec3 target = block.getType() == Type.MISS ? end : block.getLocation();
            double reach = Math.min(target.distanceTo(start), 64.0);
            Vec3 entityEnd = start.add(forward.scale(reach));
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(
               entity,
               start,
               entityEnd,
               new AABB(start, entityEnd).inflate(1.0),
               e -> EntitySelector.CAN_BE_PICKED.test(e) && e != entity && !entity.isPassengerOfSameVehicle(e),
               reach * reach
            );
            if (hit != null) {
               target = hit.getLocation();
            }

            targetEntity = hit == null ? -1 : hit.getEntity().getId();
            Vec3 toTarget = target.subtract(eye);
            if (toTarget.lengthSqr() < 0.25) {
               return null;
            } else if (toTarget.normalize().dot(forward) < 0.1) {
               return null;
            } else {
               targetHit = hit != null || block.getType() != Type.MISS;
               return target;
            }
         }
      }
   }

   @Nullable
   static Vec3 blockBehind(LocalPlayer player) {
      if (!active(player)) {
         return null;
      } else {
         Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
         Vector3fc f = camera.forwardVector();
         Vec3 forward = new Vec3(f.x(), f.y(), f.z());
         Vec3 eye = player.getEyePosition();
         Vec3 start = CloverAimMath.rayStart(camera.position(), forward, eye);
         double back = Math.min(2.5, start.distanceTo(camera.position()));
         BlockHitResult hit = player.level().clip(new ClipContext(start.subtract(forward.scale(back)), start, Block.COLLIDER, Fluid.NONE, player));
         return hit.getType() != Type.MISS && !(hit.getLocation().distanceToSqr(eye) < 0.25) ? hit.getLocation() : null;
      }
   }

   @Nullable
   public static Vec3 direction(Entity entity, float partialTicks) {
      Vec3 target = entity instanceof LocalPlayer player ? frameTarget(player, partialTicks) : null;
      return target == null ? null : target.subtract(entity.getEyePosition(partialTicks)).normalize();
   }

   @Nullable
   public static Vec3 pickDirection(Entity entity, float partialTicks) {
      Vec3 target = target(entity, partialTicks, true);
      return target == null ? null : target.subtract(entity.getEyePosition(partialTicks)).normalize();
   }

   @Nullable
   public static HitResult pick(Entity cameraEntity, double blockRange, double entityRange, float partialTicks) {
      if (!active(cameraEntity)) {
         return null;
      } else {
         Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
         Vector3fc f = camera.forwardVector();
         Vec3 forward = new Vec3(f.x(), f.y(), f.z());
         if (forward.lengthSqr() < 1.0E-6) {
            return null;
         } else {
            forward = forward.normalize();
            Vec3 eye = cameraEntity.getEyePosition(partialTicks);
            Vec3 camPos = camera.position();
            Vec3 start = CloverAimMath.rayStart(camPos, forward, eye);
            HitResult near = nearPick(cameraEntity, camPos, start, forward, eye, blockRange, entityRange);
            if (near != null) {
               return near;
            } else {
               double maxRange = Math.max(blockRange, entityRange);
               double reach = maxRange + start.distanceTo(eye) + 1.0;
               Vec3 end = start.add(forward.scale(reach));
               BlockHitResult block = cameraEntity.level().clip(new ClipContext(start, end, Block.OUTLINE, Fluid.NONE, cameraEntity));
               double blockDistSq = block.getType() == Type.MISS ? reach * reach : block.getLocation().distanceToSqr(start);
               Vec3 entityEnd = block.getType() == Type.MISS ? end : block.getLocation();
               EntityHitResult entity = ProjectileUtil.getEntityHitResult(
                  cameraEntity,
                  start,
                  entityEnd,
                  new AABB(start, entityEnd).inflate(1.0),
                  e -> EntitySelector.CAN_BE_PICKED.test(e) && e != cameraEntity && !cameraEntity.isPassengerOfSameVehicle(e),
                  blockDistSq
               );
               return entity != null && entity.getLocation().distanceToSqr(start) < blockDistSq
                  ? filterPick(entity, eye, entityRange)
                  : filterPick(block, eye, blockRange);
            }
         }
      }
   }

   @Nullable
   private static HitResult nearPick(Entity cameraEntity, Vec3 camPos, Vec3 start, Vec3 forward, Vec3 eye, double blockRange, double entityRange) {
      double back = Math.min(0.65, start.distanceTo(camPos));
      if (back <= 1.0E-4) {
         return null;
      } else {
         Vec3 nearStart = start.subtract(forward.scale(back));
         double maxDistSq = back * back;
         BlockHitResult block = cameraEntity.level().clip(new ClipContext(nearStart, start, Block.OUTLINE, Fluid.NONE, cameraEntity));
         boolean blockOk = block.getType() == Type.BLOCK
            && WorldInteractRules.acceptNearShoulderHit(
               false, ClientWorldInteract.isInteractableBlock(cameraEntity.level(), block.getBlockPos()), block.getLocation().distanceToSqr(eye), blockRange
            );
         double blockDistSq = block.getType() == Type.BLOCK ? block.getLocation().distanceToSqr(nearStart) : maxDistSq;
         Vec3 entityEnd = block.getType() == Type.BLOCK ? block.getLocation() : start;
         EntityHitResult entity = ProjectileUtil.getEntityHitResult(
            cameraEntity,
            nearStart,
            entityEnd,
            new AABB(nearStart, entityEnd).inflate(1.0),
            e -> EntitySelector.CAN_BE_PICKED.test(e) && e != cameraEntity && !cameraEntity.isPassengerOfSameVehicle(e),
            blockDistSq
         );
         boolean entityOk = entity != null && WorldInteractRules.acceptNearShoulderHit(true, false, entity.getLocation().distanceToSqr(eye), entityRange);
         if (!entityOk || blockOk && !(entity.getLocation().distanceToSqr(nearStart) < blockDistSq)) {
            return blockOk ? block : null;
         } else {
            return entity;
         }
      }
   }

   private static HitResult filterPick(HitResult hit, Vec3 eye, double maxRange) {
      Vec3 location = hit.getLocation();
      if (location.closerThan(eye, maxRange)) {
         return hit;
      } else {
         Direction direction = Direction.getApproximateNearest(location.x - eye.x, location.y - eye.y, location.z - eye.z);
         return BlockHitResult.miss(location, direction, BlockPos.containing(location));
      }
   }

   public static float[] useRotation(LocalPlayer player) {
      Vec3 dir = pickDirection(player, 1.0F);
      if (dir == null) {
         return new float[]{player.getYRot(), player.getXRot()};
      } else {
         float[] rotation = CloverAimMath.rotation(dir);
         return new float[]{player.getYRot() + Mth.wrapDegrees(rotation[0] - player.getYRot()), rotation[1]};
      }
   }

   @Nullable
   public static Vec3 frameTarget(LocalPlayer player, float partialTicks) {
      if (!active(player)) {
         lookHit = false;
         lookEntity = -1;
         lookTarget = null;
         lookTick = Integer.MIN_VALUE;
         return null;
      } else {
         Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
         if (lookTick != player.tickCount
            || lookPartial != partialTicks
            || camera.yRot() != lookCameraYaw
            || camera.xRot() != lookCameraPitch
            || !camera.position().equals(lookCameraPosition)) {
            lookTick = player.tickCount;
            lookPartial = partialTicks;
            lookCameraYaw = camera.yRot();
            lookCameraPitch = camera.xRot();
            lookCameraPosition = camera.position();
            lookTarget = target(player, partialTicks);
            lookRayStart = rayStart;
            lookEntity = lookTarget == null ? -1 : targetEntity;
            lookHit = targetHit;
         }

         return lookTarget;
      }
   }

   static boolean frameHit() {
      return lookHit;
   }

   private static void observeMeleeFocus(LocalPlayer player) {
      CloverMeleeFocus.State focus = CloverMeleeFocus.of(player);
      if (focus.hitTick() != seenFocusHitTick || focus.targetId() != seenFocusTarget) {
         seenFocusHitTick = focus.hitTick();
         seenFocusTarget = focus.targetId();
         focusHitYaw = player.getYRot();
         focusHitPitch = player.getXRot();
         if (focus.targetId() >= 0) {
            CloverFacing.onConfirmedMeleeHit(player, focus.targetId());
            EnemyBars.onConfirmedMeleeHit(focus.targetId());
         }
      }
   }

   private static boolean cameraMovedSinceHit(LocalPlayer player) {
      return Math.abs(Mth.wrapDegrees(player.getYRot() - focusHitYaw)) >= 3.0F || Math.abs(player.getXRot() - focusHitPitch) >= 3.0F;
   }

   @Nullable
   private static Entity confirmedFocusEntity(LocalPlayer player, boolean sword, long now, long startTick, long startKey, int chainPrevious) {
      CloverMeleeFocus.State focus = CloverMeleeFocus.of(player);
      int previous = CloverMeleeFocus.effectivePrevious(focus, sword, now, startTick, startKey, chainPrevious);
      if (!CloverMeleeFocus.isConfirmedTarget(focus, previous, sword, now, startKey)) {
         return null;
      } else {
         Entity target = CloverMeleeTarget.continueTarget(player, previous, sword);
         if (target == null) {
            return null;
         } else {
            float camYaw = player.getYRot();
            float camPitch = active(player) ? Minecraft.getInstance().gameRenderer.mainCamera().xRot() : player.getXRot();
            float clickedYaw = cameraMovedSinceHit(player) ? camYaw : CloverMeleeTarget.yaw(player, target, camYaw);
            return CloverMeleeTarget.select(player, clickedYaw, -1, previous, sword, camYaw, camPitch);
         }
      }
   }

   @Nullable
   private static Entity confirmedFocusEntity(LocalPlayer player, boolean sword, long now) {
      long startTick;
      long startKey;
      int chainPrevious;
      if (sword) {
         CloverUnrealSword.Start strike = CloverUnrealSword.start(player);
         if (strike.bufferOccupied(now)) {
            return null;
         }

         startTick = strike.strike() >= 0 ? strike.strikeTick() : -1L;
         startKey = strike.strike() >= 0 ? strike.strikeTick() : Long.MIN_VALUE;
         chainPrevious = strike.previousTargetForPress(now);
      } else {
         MeleeComboChain.State strike = CloverMeleeCombo.state(player);
         if (strike.bufferOccupied(now * 3L)) {
            return null;
         }

         startTick = strike.step() >= 0 ? strike.startTick() : -1L;
         startKey = strike.step() >= 0 ? strike.startFrame() : Long.MIN_VALUE;
         chainPrevious = strike.previousTargetForPress(now * 3L);
      }

      return confirmedFocusEntity(player, sword, now, startTick, startKey, chainPrevious);
   }

   public static CloverShoulderAim.StrikeAim strikeAim(LocalPlayer player) {
      observeMeleeFocus(player);
      float raw = player.getYRot();
      Minecraft mc = Minecraft.getInstance();
      boolean sword = CloverUnrealSword.held(player);
      long now = player.level().getGameTime();
      CloverMeleeFocus.State focus = CloverMeleeFocus.of(player);
      EntityHitResult picked = mc.hitResult instanceof EntityHitResult hit ? hit : null;
      if (!active(player)) {
         int id;
         if (picked != null) {
            id = picked.getEntity().getId();
         } else {
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getLookAngle().scale(6.0 * Math.max(1.0F, player.getScale())));
            BlockHitResult block = player.level().clip(new ClipContext(eye, end, Block.COLLIDER, Fluid.NONE, player));
            end = block.getType() == Type.MISS ? end : block.getLocation();
            EntityHitResult hitx = ProjectileUtil.getEntityHitResult(
               player,
               eye,
               end,
               new AABB(eye, end).inflate(1.0),
               e -> EntitySelector.CAN_BE_PICKED.test(e) && !player.isPassengerOfSameVehicle(e),
               eye.distanceToSqr(end)
            );
            id = hitx == null ? -1 : hitx.getEntity().getId();
         }

         if (CloverMeleeFocus.holdsOverStationaryReplaced(focus, id, sword, now, cameraMovedSinceHit(player))) {
            id = -1;
         }

         if (id < 0) {
            Entity confirmed = confirmedFocusEntity(player, sword, now);
            if (confirmed != null) {
               float targetYaw = CloverMeleeTarget.yaw(player, confirmed, raw);
               return new CloverShoulderAim.StrikeAim(raw + Mth.wrapDegrees(targetYaw - raw), -1);
            }
         }

         return new CloverShoulderAim.StrikeAim(raw, id);
      } else {
         float partial = mc.gameRenderer.mainCamera().getCameraEntityPartialTicks(mc.getDeltaTracker());
         Vec3 point = frameTarget(player, partial);
         int idx = point != null && lookHit ? lookEntity : -1;
         if (!lookHit) {
            point = null;
         }

         boolean nearPick = false;
         if (picked != null && picked.getEntity().getId() != idx) {
            AABB pickedBounds = picked.getEntity().getBoundingBox();
            Camera camera = mc.gameRenderer.mainCamera();
            nearPick = idx < 0
               || pickedBounds.clip(camera.position(), lookRayStart).isPresent()
               || CloverMeleeTarget.continueTarget(player, idx, sword) == null;
         }

         if (nearPick) {
            idx = picked.getEntity().getId();
            point = picked.getLocation();
         }

         if (CloverMeleeFocus.holdsOverStationaryReplaced(focus, idx, sword, now, cameraMovedSinceHit(player))) {
            idx = -1;
            point = null;
         }

         if (idx < 0) {
            Vec3 retained = retainedAim(player);
            if (retained != null) {
               point = retained;
            } else {
               Entity confirmed = confirmedFocusEntity(player, sword, now);
               if (confirmed != null) {
                  point = confirmed.getBoundingBox().getCenter();
               }
            }
         }

         if (point == null) {
            return new CloverShoulderAim.StrikeAim(raw, idx);
         } else {
            Vec3 to = point.subtract(player.getEyePosition(partial));
            float yaw = to.horizontalDistanceSqr() < 1.0E-8 ? raw : raw + Mth.wrapDegrees(CloverAimMath.rotation(to)[0] - raw);
            return new CloverShoulderAim.StrikeAim(yaw, idx);
         }
      }
   }

   public static float strikeYaw(LocalPlayer player) {
      return strikeAim(player).yaw();
   }

   @Nullable
   public static Entity meleeIndicatorTarget(LocalPlayer player) {
      observeMeleeFocus(player);
      Minecraft mc = Minecraft.getInstance();
      long now = player.level().getGameTime();
      if (mc.player == player
         && mc.getCameraEntity() == player
         && mc.gui.screen() == null
         && player.isAlive()
         && !player.isSpectator()
         && !player.isPassenger()
         && !player.isSleeping()
         && !player.isUsingItem()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !CloverFollowCamera.previewing()
         && !ClientControlLock.locked()
         && !CloverMimosaStatus.of(player).sheltered()
         && ClientPageCast.pendingMove(player) == null
         && ClientCasts.active(player.getId(), now) == null) {
         boolean sword = CloverUnrealSword.held(player);
         if (sword ? !CloverSwordGuard.blocksAttack(player) : CloverMeleeCombo.supported(player) && ClientModes.get(player.getId(), now) == null) {
            long startTick;
            long startKey;
            int chainPrevious;
            if (sword) {
               CloverUnrealSword.Start strike = CloverUnrealSword.start(player);
               if (strike.bufferOccupied(now)) {
                  int queued = CloverMeleeFocus.bufferedTarget(player, true, strike.strikeTick(), strike.queuedTargetId());
                  return CloverMeleeTarget.continueTarget(player, queued, true);
               }

               if (strike.playingRunAttack(now)) {
                  int runTarget = CloverMeleeFocus.activeContactTarget(player, true, strike.strikeTick(), strike.targetId());
                  return CloverMeleeTarget.continueTarget(player, runTarget, true);
               }

               startTick = strike.strike() >= 0 ? strike.strikeTick() : -1L;
               startKey = strike.strike() >= 0 ? strike.strikeTick() : Long.MIN_VALUE;
               chainPrevious = strike.previousTargetForPress(now);
            } else {
               MeleeComboChain.State strikex = CloverMeleeCombo.state(player);
               if (strikex.bufferOccupied(now * 3L)) {
                  int queued = CloverMeleeFocus.bufferedTarget(player, false, strikex.startFrame(), strikex.queuedTargetId());
                  return CloverMeleeTarget.continueTarget(player, queued, false);
               }

               startTick = strikex.step() >= 0 ? strikex.startTick() : -1L;
               startKey = strikex.step() >= 0 ? strikex.startFrame() : Long.MIN_VALUE;
               chainPrevious = strikex.previousTargetForPress(now * 3L);
            }

            int previous = CloverMeleeFocus.previousTarget(player, sword, now, startTick, startKey, chainPrevious);
            CloverShoulderAim.StrikeAim aim = strikeAim(player);
            if (aim.targetId() < 0 && previous < 0) {
               return null;
            } else if (!active(player)) {
               return CloverMeleeTarget.select(player, aim.yaw(), aim.targetId(), previous, sword);
            } else {
               Vec3 point = meleeFocus(player);
               if (point == null && aim.targetId() < 0) {
                  Entity confirmed = confirmedFocusEntity(player, sword, now, startTick, startKey, chainPrevious);
                  if (confirmed != null) {
                     point = confirmed.getBoundingBox().getCenter();
                  }
               }

               if (point == null) {
                  point = lookTarget;
               }

               if (point == null) {
                  return CloverMeleeTarget.select(player, aim.yaw(), aim.targetId(), previous, sword);
               } else {
                  float[] look = CloverAimMath.rotation(point.subtract(player.getEyePosition()));
                  return CloverMeleeTarget.select(player, aim.yaw(), aim.targetId(), previous, sword, look[0], look[1]);
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   static Entity targetEntity() {
      Minecraft minecraft = Minecraft.getInstance();
      return lookEntity >= 0 && minecraft.level != null ? minecraft.level.getEntity(lookEntity) : null;
   }

   public static Vec3 look(Entity entity, float partialTicks) {
      if (entity instanceof LocalPlayer player && active(player)) {
         Vec3 target = frameTarget(player, partialTicks);
         if (target != null) {
            Vec3 to = target.subtract(player.getEyePosition(partialTicks));
            if (to.lengthSqr() > 1.0E-6) {
               return to.normalize();
            }
         }
      }

      return entity.getViewVector(partialTicks);
   }

   @Nullable
   public static Vec3 castTarget(LocalPlayer player, float partialTicks, double range) {
      Vec3 target = frameTarget(player, partialTicks);
      return target == null ? null : CloverAimMath.onCrosshair(lookRayStart, target, player.getEyePosition(partialTicks), range);
   }

   @Nullable
   public static Vec3 shotTarget(LocalPlayer player, float partialTicks, double range) {
      Vec3 point = castTarget(player, partialTicks, range);
      if (point == null) {
         return null;
      } else {
         CloverAimMath.Under under = targetEntity() instanceof LivingEntity ? CloverAimMath.Under.TARGET : CloverAimMath.Under.NOTHING;
         return CloverAimMath.shotGoal(player.getEyePosition(partialTicks), lookRayStart, point, range, under);
      }
   }

   @Nullable
   public static float[] serverRotation(LocalPlayer player) {
      if (CloverFollowCamera.previewing()) {
         return null;
      } else if (cachedTick == player.tickCount) {
         return cachedRotation;
      } else {
         cachedTick = player.tickCount;
         Vec3 dir = direction(player, 1.0F);
         if (dir == null) {
            cachedRotation = null;
            return null;
         } else {
            float[] rotation = CloverAimMath.rotation(dir);
            cachedRotation = new float[]{player.getYRot() + Mth.wrapDegrees(rotation[0] - player.getYRot()), rotation[1]};
            return cachedRotation;
         }
      }
   }

   public static float serverYRot(LocalPlayer player) {
      float[] rotation = serverRotation(player);
      return rotation == null ? player.getYRot() : rotation[0];
   }

   public static float serverXRot(LocalPlayer player) {
      float[] rotation = serverRotation(player);
      return rotation == null ? player.getXRot() : rotation[1];
   }

   @Nullable
   private static Vec3 meleeFocus(LocalPlayer player) {
      return !CloverFollowCamera.previewing() && CloverFacing.focus() != null ? retainedAim(player) : null;
   }

   @Nullable
   private static Vec3 retainedAim(LocalPlayer player) {
      int since = player.tickCount - usedTick;
      return (since < 0 || since >= 30)
            && !player.isUsingItem()
            && ClientCasts.active(player.getId(), player.level().getGameTime()) == null
            && !ClientMimosaEffects.ownsLive(player, "mimosa_flowerbud_shot")
         ? CloverFacing.focus(player)
         : null;
   }

   @Nullable
   public static Vec3[] ray(LocalPlayer player) {
      Vec3 target = frameTarget(player, 1.0F);
      return target == null ? null : new Vec3[]{lookRayStart, target};
   }

   public static void used(LocalPlayer player) {
      usedTick = player.tickCount;
   }

   public static float[] moveRotation(LocalPlayer player) {
      Vec3 focus = meleeFocus(player);
      if (focus == null) {
         return new float[]{serverYRot(player), serverXRot(player)};
      } else {
         float[] rotation = CloverAimMath.rotation(focus.subtract(player.getEyePosition()));
         return new float[]{player.getYRot() + Mth.wrapDegrees(rotation[0] - player.getYRot()), rotation[1]};
      }
   }

   static void reset() {
      invalidateFrame();
      usedTick = Integer.MIN_VALUE;
      sentPoint = null;
      sentActive = false;
      seenFocusHitTick = Long.MIN_VALUE;
      seenFocusTarget = -1;
   }

   public static void invalidateFrame() {
      lookTick = Integer.MIN_VALUE;
      cachedTick = Integer.MIN_VALUE;
      cachedRotation = null;
      lookTarget = null;
      lookEntity = -1;
      targetHit = false;
      lookHit = false;
      lookRayStart = Vec3.ZERO;
   }

   public static void resend(LocalPlayer player) {
      if (player.connection != null) {
         float[] rotation = serverRotation(player);
         float yaw = rotation == null ? player.getYRot() : rotation[0];
         float pitch = rotation == null ? player.getXRot() : rotation[1];
         player.connection.send(new Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
         if (rotation != null) {
            sentActive = false;
         }

         sync(player);
      }
   }

   public static void sync(LocalPlayer player) {
      if (player.connection != null) {
         Vec3 point = meleeFocus(player) == null && serverRotation(player) != null ? frameTarget(player, 1.0F) : null;
         if (point == null) {
            if (sentActive) {
               ClientPacketDistributor.sendToServer(new AimPointPayload(false, Vec3.ZERO, Vec3.ZERO), new CustomPacketPayload[0]);
               sentActive = false;
               sentPoint = null;
            }
         } else {
            int since = player.tickCount - sentTick;
            Vec3 eye = player.getEyePosition(1.0F);
            Vec3 offset = lookRayStart.subtract(eye);
            if (!sentActive || since < 0 || CloverAimMath.shouldResend(sentPoint, point, eye, sentRayOffset, offset, since, 10)) {
               ClientPacketDistributor.sendToServer(new AimPointPayload(true, point, lookRayStart), new CustomPacketPayload[0]);
               sentActive = true;
               sentPoint = point;
               sentRayOffset = offset;
               sentTick = player.tickCount;
            }
         }
      }
   }

   public record StrikeAim(float yaw, int targetId) {
   }
}
