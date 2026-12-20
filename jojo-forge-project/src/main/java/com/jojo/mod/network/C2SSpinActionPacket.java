package com.jojo.mod.network;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinAnimationNames;
import com.jojo.mod.spin.SpinBalance;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskRuntime;
import com.jojo.mod.stand.tusk.TuskTimeStopNailBarrageSupport;
import net.minecraft.ChatFormatting;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SSpinActionPacket {
   public static final byte CHARGE_START = 0;
   public static final byte CHARGE_RELEASE = 1;
   public static final byte THROW = 2;
   public static final byte PRECISION_START = 3;
   public static final byte PRECISION_STOP = 4;
   public static final byte GOLDEN_START = 5;
   public static final byte GOLDEN_STOP = 6;
   public static final byte RECALL = 7;
   private static final double MAX_AIM_START_DISTANCE = 6.0;
   private static final double STEEL_BALL_AIM_RANGE = 72.0;
   private final byte action;
   private final boolean hasAimRay;
   private final Vec3 aimStart;
   private final Vec3 aimDirection;

   public C2SSpinActionPacket(byte action) {
      this(action, false, Vec3.ZERO, Vec3.ZERO);
   }

   public C2SSpinActionPacket(byte action, Vec3 aimStart, Vec3 aimDirection) {
      this(action, true, aimStart, aimDirection);
   }

   private C2SSpinActionPacket(byte action, boolean hasAimRay, Vec3 aimStart, Vec3 aimDirection) {
      this.action = action;
      this.hasAimRay = hasAimRay;
      this.aimStart = aimStart == null ? Vec3.ZERO : aimStart;
      this.aimDirection = aimDirection == null ? Vec3.ZERO : aimDirection;
   }

   public static void encode(C2SSpinActionPacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.action);
      buffer.writeBoolean(packet.hasAimRay);
      if (packet.hasAimRay) {
         buffer.writeDouble(packet.aimStart.x);
         buffer.writeDouble(packet.aimStart.y);
         buffer.writeDouble(packet.aimStart.z);
         buffer.writeDouble(packet.aimDirection.x);
         buffer.writeDouble(packet.aimDirection.y);
         buffer.writeDouble(packet.aimDirection.z);
      }
   }

   public static C2SSpinActionPacket decode(FriendlyByteBuf buffer) {
      byte action = buffer.readByte();
      boolean hasAimRay = buffer.readBoolean();
      return !hasAimRay
         ? new C2SSpinActionPacket(action)
         : new C2SSpinActionPacket(
            action,
            true,
            new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
            new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())
         );
   }

   public static void handle(C2SSpinActionPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null && SpinData.isSpinUser(player)) {
            if (!StandMobSupport.shouldSuppressSpinPacket(player)) {
               SpinRuntime.State state = SpinRuntime.state(player);
               switch (packet.action) {
                  case 0:
                     if (!SpinData.hasStartedBook(player) && !SpinData.hasCompletedLesson(player, 1)) {
                        showFailure(player, "message.jojo.spin.lesson_locked");
                     } else if (!hasSteelBallEquipped(player)) {
                        showFailure(player, "message.jojo.spin.requires_steel_ball");
                     } else {
                        if (!state.isCharging()) {
                           if (!findActiveSteelBalls(player, state).isEmpty()) {
                              showFailure(player, "message.jojo.spin.ball_already_active");
                              break;
                           }

                           state.beginCharge();
                        }

                        sendChargeAnimation(player);
                     }
                     break;
                  case 1:
                     releaseCharge(player, state);
                     break;
                  case 2:
                     throwSteelBall(player, state, packet.hasAimRay ? packet.aimStart : null, packet.hasAimRay ? packet.aimDirection : null);
                     break;
                  case 3:
                     boolean lessonTwoTraining = SpinData.getCompletedLessons(player) == 1 && SpinData.getCompanionHorseUuid(player).isPresent();
                     if (!SpinData.hasCompletedLesson(player, 2) && !lessonTwoTraining) {
                        showFailure(player, "message.jojo.spin.lesson_locked");
                     } else {
                        state.setPrecisionMode(true);
                     }
                     break;
                  case 4:
                     state.setPrecisionMode(false);
                     break;
                  case 5:
                     beginGoldenRectangle(player, state);
                     break;
                  case 6:
                     releaseGoldenRectangle(player, state);
                     break;
                  case 7:
                     recallSteelBall(player, state);
               }
            }
         }
      });
      context.setPacketHandled(true);
   }

   private static void releaseCharge(ServerPlayer player, SpinRuntime.State state) {
      if (state.isCharging()) {
         int chargeTicks = state.releaseCharge();
         if (!state.isGoldenRectangleCharging()) {
            ModNetwork.sendPlayerAnimationToTracking(player, "__jojo_stop_player_animation__");
         }

         if (!SpinData.hasCompletedLesson(player, 1) && SpinBalance.chargeBand(chargeTicks) == SpinBalance.ChargeBand.OPTIMAL) {
            SpinManager.completeLesson(player, 1);
         }

         ModNetwork.sendSpinSync(player);
      }
   }

   private static void sendChargeAnimation(ServerPlayer player) {
      ModNetwork.sendPlayerAnimationToTracking(
         player,
         playerHasTusk(player) && !(player.getVehicle() instanceof Horse)
            ? SpinAnimationNames.forTuskArms("spin_steel_ball_charge_right")
            : "spin_steel_ball_charge_right"
      );
   }

   private static void throwSteelBall(ServerPlayer player, SpinRuntime.State state, Vec3 requestedAimStart, Vec3 requestedAimDirection) {
      if (TuskData.getCurrentAct(player) != 4 || !TuskTimeStopNailBarrageSupport.tryTriggerImmediateAct4TimeStopHit(player, TuskRuntime.state(player))) {
         if (!SpinData.hasCompletedLesson(player, 1)) {
            showFailure(player, "message.jojo.spin.lesson_locked");
         } else if (!hasSteelBallEquipped(player)) {
            showFailure(player, "message.jojo.spin.requires_steel_ball");
         } else {
            if (state.isCharging()) {
               releaseCharge(player, state);
            }

            ServerLevel level = player.serverLevel();
            List<SteelBallProjectile> activeBalls = findActiveSteelBalls(player, state);
            if (!activeBalls.isEmpty()) {
               for (SteelBallProjectile activeBall : activeBalls) {
                  if (activeBall.requestImmediateReturn()) {
                     playReturnSound(activeBall);
                  }
               }
            } else {
               SpinManager.PreparedSpin preparedSpin = SpinManager.preparedSpin(player);
               boolean goldenRectangle = preparedSpin.goldenRectangleComplete();
               if (goldenRectangle
                  && player.getVehicle() instanceof Horse mountedHorse
                  && mountedHorse.getControllingPassenger() == player
                  && StandManager.getStandType(player).orElse(null) == StandType.TUSK
                  && TuskData.getUnlockedAct(player) < 2
                  && !RaceCinematicManager.isInCinematic(player)) {
                  boolean horseMoving = mountedHorse.getDeltaMovement().horizontalDistanceSqr() > 0.0012
                     || Math.abs(state.getSmoothedHorseSpeed()) > 0.04
                     || SpinHorseController.isNaturalSpinSprintActive(player);
                  boolean cluesReady = SpinData.hasCompletedLesson(player, 4)
                     || SpinData.getCompletedLessons(player) >= 2 && SpinData.hasObservedSunflower(player) && SpinData.hasObservedNautilus(player);
                  if (cluesReady && horseMoving) {
                     if (!SpinData.hasCompletedLesson(player, 4)) {
                        SpinManager.completeLesson(player, 4);
                     }
                     RaceCinematicManager.startTuskAct2EvolutionCinematic(player, false);
                     return;
                  }
               }

               int chargeTicks = state.consumePreparedCharge();
               SpinBalance.ChargeBand band = SpinBalance.chargeBand(chargeTicks);
               boolean completeGoldenRotation = preparedSpin.completeGoldenRotation();
               boolean precision = state.isPrecisionMode();
               float var10000;
               if (precision) {
                  var10000 = 0.0F;
               } else {
                  switch (band) {
                     case WEAK:
                        var10000 = 2.0F;
                        break;
                     case OPTIMAL:
                        var10000 = 6.0F;
                        break;
                     case OVERCHARGED:
                        var10000 = 4.0F;
                        break;
                     default:
                        throw new IncompatibleClassChangeError();
                  }
               }

               float damage = var10000;
               if (goldenRectangle && !precision) {
                  damage = Math.max(damage, 10.0F);
               }

               if (completeGoldenRotation && !precision) {
                  damage = 20.0F;
               }

               float velocity = SpinBalance.ballSpeed(band);
               float inaccuracy = SpinBalance.ballInaccuracy(band);
               int returnAfterTicks = SpinBalance.ballReturnAfterTicks(band);
               if (precision) {
                  velocity *= 0.68F;
                  inaccuracy = 0.0F;
               }

               if (goldenRectangle || completeGoldenRotation) {
                  velocity = Math.max(velocity, 2.05F);
                  inaccuracy = 0.0F;
                  returnAfterTicks = Math.max(returnAfterTicks, 38);
               }

               SteelBallProjectile projectile = new SteelBallProjectile(level, player);
               SpinBalance.ChargeBand trajectoryBand = !precision && !goldenRectangle && !completeGoldenRotation ? band : SpinBalance.ChargeBand.OPTIMAL;
               int precisionAttachmentTicks = precision && band == SpinBalance.ChargeBand.OPTIMAL ? 200 : 100;
               projectile.configure(
                  damage,
                  precision,
                  goldenRectangle,
                  completeGoldenRotation,
                  returnAfterTicks,
                  trajectoryBand,
                  precisionAttachmentTicks,
                  preparedSpin.impactSpinDurationTicks(),
                  preparedSpin.hasInfiniteImpactSpin()
               );
               Vec3 spawn = computeCurvedRightOrigin(player);
               projectile.setPos(spawn.x, spawn.y, spawn.z);
               C2SSpinActionPacket.CrosshairAim aim;
               if (precision && player.getVehicle() instanceof Horse riddenHorse && SpinManager.isOwnedHorse(player, riddenHorse)) {
                  aim = resolveMountedCompanionHorseAim(riddenHorse, spawn);
               } else {
                  double var10004 = 72.0;
                  aim = resolveCrosshairAim(player, requestedAimStart, requestedAimDirection, spawn, 64.0);
               }

               projectile.setIntendedImpact(aim.livingTarget(), aim.target());
               projectile.setFallbackAimPoint(aim.target());
               float launchSpeed = Mth.clamp(velocity, 1.55F, 2.65F);
               launchCurvedSpinBall(player, projectile, spawn, aim.target(), launchSpeed);
               if (level.addFreshEntity(projectile)) {
                  state.setActiveBallUuid(projectile.getUUID());
                  if (preparedSpin.gauge() > 0 || state.isGoldenRectangleCharging()) {
                     SpinManager.consumePreparedSpin(player);
                  }

                  if (goldenRectangle && !(player.getVehicle() instanceof Horse)) {
                     int completedLessons = SpinData.getCompletedLessons(player);
                     if (completedLessons >= 2 && completedLessons <= 3) {
                        SpinManager.completeLesson(player, 4);
                     }
                  }

                  state.beginThrowAnimation();
                  String throwAnimation = player.getVehicle() instanceof Horse ? "spin_steel_ball_throw_right_mounted" : "spin_steel_ball_throw_right";
                  if (playerHasTusk(player) && !(player.getVehicle() instanceof Horse)) {
                     throwAnimation = SpinAnimationNames.forTuskArms(throwAnimation);
                  }

                  ModNetwork.sendPlayerAnimationToTracking(player, throwAnimation);
                  level.playSound(
                     null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.65F, precision ? 1.55F : 1.15F
                  );
               }
            }
         }
      }
   }

   private static void recallSteelBall(ServerPlayer player, SpinRuntime.State state) {
      for (SteelBallProjectile activeBall : findActiveSteelBalls(player, state)) {
         if (activeBall.requestImmediateReturn()) {
            playReturnSound(activeBall);
         }
      }
   }

   private static void playReturnSound(SteelBallProjectile ball) {
      if (ball.level() instanceof ServerLevel ballLevel) {
         ballLevel.playSound(null, ball.getX(), ball.getY(), ball.getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.7F, 1.35F);
      }
   }

   private static C2SSpinActionPacket.CrosshairAim resolveCrosshairAim(
      ServerPlayer player, Vec3 requestedAimStart, Vec3 requestedAimDirection, Vec3 projectileSpawn, double range
   ) {
      Vec3 fallbackDirection = player.getViewVector(1.0F).normalize();
      Vec3 aimStart = sanitizeAimStart(player, requestedAimStart);
      Vec3 aimDirection = sanitizeAimDirection(requestedAimDirection, fallbackDirection);
      Vec3 end = aimStart.add(aimDirection.scale(range));
      BlockHitResult blockHit = player.level().clip(new ClipContext(aimStart, end, Block.COLLIDER, Fluid.NONE, player));
      Vec3 target = blockHit.getType() == Type.MISS ? end : blockHit.getLocation();
      LivingEntity livingTarget = null;
      double blockDistanceSqr = aimStart.distanceToSqr(target);
      EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
         player, aimStart, end, new AABB(aimStart, end).inflate(1.0), entity -> isValidCrosshairTarget(player, entity), blockDistanceSqr
      );
      if (entityHit != null && entityHit.getEntity() instanceof LivingEntity living && aimStart.distanceToSqr(entityHit.getLocation()) < blockDistanceSqr) {
         target = entityHit.getLocation();
         livingTarget = living;
      }

      Vec3 centered = target.subtract(projectileSpawn);
      return !(centered.lengthSqr() < 0.0625) && !(centered.dot(aimDirection) <= 0.05)
         ? new C2SSpinActionPacket.CrosshairAim(target, centered.normalize(), livingTarget)
         : new C2SSpinActionPacket.CrosshairAim(target, aimDirection, livingTarget);
   }

   private static C2SSpinActionPacket.CrosshairAim resolveMountedCompanionHorseAim(Horse horse, Vec3 projectileSpawn) {
      double yaw = (double)(horse.yBodyRot * 0.017453292F);
      Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
      Vec3 right = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
      Vec3 target = horse.position()
         .add(0.0, (double)horse.getBbHeight() * 0.62, 0.0)
         .add(right.scale((double)horse.getBbWidth() * 0.48))
         .add(forward.scale(0.08));
      Vec3 delta = target.subtract(projectileSpawn);
      Vec3 direction = delta.lengthSqr() < 1.0E-6 ? new Vec3(0.0, -1.0, 0.0) : delta.normalize();
      return new C2SSpinActionPacket.CrosshairAim(target, direction, horse);
   }

   private static Vec3 resolveRightHandThrowOrigin(ServerPlayer player, Vec3 requestedAimDirection) {
      Vec3 fallback = player.getViewVector(1.0F).normalize();
      Vec3 aim = sanitizeAimDirection(requestedAimDirection, fallback);
      Vec3 horizontal = new Vec3(aim.x, 0.0, aim.z);
      if (horizontal.lengthSqr() < 1.0E-6) {
         horizontal = new Vec3(fallback.x, 0.0, fallback.z);
      }

      if (horizontal.lengthSqr() < 1.0E-6) {
         horizontal = new Vec3(0.0, 0.0, 1.0);
      } else {
         horizontal = horizontal.normalize();
      }

      Vec3 right = new Vec3(-horizontal.z, 0.0, horizontal.x);
      return player.getEyePosition().add(0.0, -0.48, 0.0).add(right.scale(0.36)).add(horizontal.scale(0.18));
   }

   private static boolean isValidCrosshairTarget(ServerPlayer player, Entity entity) {
      if (entity == player
         || entity == player.getVehicle()
         || entity.isPassengerOfSameVehicle(player)
         || !entity.isAlive()
         || !entity.isPickable()
         || !(entity instanceof LivingEntity)) {
         return false;
      } else {
         return entity instanceof AbstractStandEntity stand ? stand.getOwnerUuid().map(uuid -> !uuid.equals(player.getUUID())).orElse(true) : true;
      }
   }

   private static List<SteelBallProjectile> findActiveSteelBalls(ServerPlayer player, SpinRuntime.State state) {
      List<SteelBallProjectile> found = new ArrayList<>();
      UUID activeUuid = state.getActiveBallUuid();

      for (ServerLevel level : player.getServer().getAllLevels()) {
         if (activeUuid != null
            && level.getEntity(activeUuid) instanceof SteelBallProjectile ball
            && ball.isAlive()
            && !ball.isRemoved()
            && ball.isOwnedBy(player)) {
            found.add(ball);
         }

         for (Entity entity : level.getAllEntities()) {
            if (entity instanceof SteelBallProjectile) {
               SteelBallProjectile ball = (SteelBallProjectile)entity;
               if (ball.isAlive()
                  && !ball.isRemoved()
                  && ball.isOwnedBy(player)
                  && found.stream().noneMatch(existing -> existing.getUUID().equals(ball.getUUID()))) {
                  found.add(ball);
               }
            }
         }
      }

      state.setActiveBallUuid(found.isEmpty() ? null : found.get(0).getUUID());
      return found;
   }

   private static Vec3 sanitizeAimStart(ServerPlayer player, Vec3 requested) {
      Vec3 fallback = player.getEyePosition();
      return isFinite(requested) && !(requested.distanceToSqr(fallback) > 36.0) ? requested : fallback;
   }

   private static Vec3 sanitizeAimDirection(Vec3 requested, Vec3 fallback) {
      return isFinite(requested) && !(requested.lengthSqr() < 1.0E-6) ? requested.normalize() : fallback;
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static void beginGoldenRectangle(ServerPlayer var0, SpinRuntime.State var1) {
      if (!SpinManager.beginGoldenRectangle(var0)) {
         showFailure(var0, "message.jojo.spin.golden_conditions_missing");
      } else if (!var1.isCharging() && hasSteelBallEquipped(var0)) {
         sendChargeAnimation(var0);
      }
   }

   private static void releaseGoldenRectangle(ServerPlayer var0, SpinRuntime.State var1) {
      if (SpinManager.releaseGoldenRectangle(var0) && !var1.isCharging()) {
         ModNetwork.sendPlayerAnimationToTracking(var0, "__jojo_stop_player_animation__");
      }
   }

   private static boolean hasSteelBallEquipped(ServerPlayer player) {
      return player.getMainHandItem().is((Item)ModItems.STEEL_BALL.get());
   }

   private static boolean playerHasTusk(ServerPlayer player) {
      return TuskData.getUnlockedAct(player) > 0;
   }

   private static void showFailure(ServerPlayer player, String translationKey) {
      player.displayClientMessage(Component.translatable(translationKey), true);
   }

   private static Vec3 computeCurvedRightOrigin(ServerPlayer var0) {
      Vec3 var1 = var0.getLookAngle().normalize();
      Vec3 var2 = new Vec3(-var1.z, 0.0, var1.x);
      if (var2.lengthSqr() > 1.0E-6) {
         var2 = var2.normalize();
      }

      Vec3 eye = var0.getEyePosition();
      double safeY = Math.max(var0.getY() + 0.90, eye.y - 0.12);
      Vec3 centerOrigin = new Vec3(eye.x, safeY, eye.z).add(var1.scale(0.16));
      Vec3 candidate = centerOrigin.add(var2.scale(0.26));
      return var0.level().clip(new ClipContext(eye, candidate, Block.COLLIDER, Fluid.NONE, var0)).getType() == Type.MISS
         ? candidate
         : centerOrigin;
   }

   private static void launchCurvedSpinBall(ServerPlayer var0, SteelBallProjectile var1, Vec3 var2, Vec3 var3, float var4) {
      Vec3 delta = var3.subtract(var2);
      double distance = delta.length();
      Vec3 var5 = distance < 1.0E-6 ? var0.getLookAngle().normalize() : delta.scale(1.0 / distance);
      Vec3 var6 = new Vec3(-var5.z, 0.0, var5.x);
      if (var6.lengthSqr() > 1.0E-6) {
         var6 = var6.normalize();
      } else {
         var6 = new Vec3(1.0, 0.0, 0.0);
      }

      Vec3 var7 = var6.cross(var5).normalize();
      double curveFactor = Mth.clamp((distance - 3.0) / 10.0, 0.0, 1.0);
      Vec3 var8 = var5.add(var6.scale(0.18 * curveFactor)).add(var7.scale(0.05 * curveFactor)).normalize();
      var1.setDeltaMovement(var8.scale((double)var4));
   }

   private static record CrosshairAim(Vec3 target, Vec3 launchDirection, LivingEntity livingTarget) {
   }
}
