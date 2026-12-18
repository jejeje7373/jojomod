package com.blockclover.combat;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverRaceRoll;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;

public final class CloverDefaultDodge {
   private static final Map<UUID, CloverDefaultDodge.State> STATES = new ConcurrentHashMap<>();
   private static final int LEDGE_HOLD_TICKS = 40;

   private CloverDefaultDodge() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (!STATES.isEmpty()) {
            PlayerList players = e.getServer().getPlayerList();

            for (Entry<UUID, CloverDefaultDodge.State> entry : STATES.entrySet()) {
               ServerPlayer player = players.getPlayer(entry.getKey());
               if (player != null) {
                  CloverDefaultDodge.State s = entry.getValue();
                  step(player, s, player.level().getGameTime());
                  holdLedgeFall(player, s);
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> STATES.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> clearMotion(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> clearMotion(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            clearMotion(player.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
   }

   private static CloverDefaultDodge.State state(ServerPlayer player) {
      return STATES.computeIfAbsent(player.getUUID(), ignored -> new CloverDefaultDodge.State());
   }

   private static void clearMotion(UUID id) {
      CloverDefaultDodge.State s = STATES.get(id);
      if (s != null) {
         s.dodgeEnd = Long.MIN_VALUE;
         s.anyDodgeEnd = Long.MIN_VALUE;
         s.lastDodgeStep = Long.MIN_VALUE;
         s.ledgeAirborne = false;
         s.ledgeTopY = Double.NaN;
      }
   }

   public static void clearCooldown(ServerPlayer player) {
      STATES.remove(player.getUUID());
   }

   public static void markHintSeen(ServerPlayer player) {
      if (!(Boolean)player.getData(CloverAttachments.DODGE_HINT_SEEN)) {
         player.setData(CloverAttachments.DODGE_HINT_SEEN, true);
      }
   }

   public static long sharedReadyAt(ServerPlayer player) {
      CloverDefaultDodge.State s = STATES.get(player.getUUID());
      return s == null ? Long.MIN_VALUE : s.cooldown.readyAt();
   }

   public static boolean sharedReady(ServerPlayer player) {
      return player.level().getGameTime() >= sharedReadyAt(player);
   }

   public static void recordEnhancedDodge(ServerPlayer player, String source, long readyAt, int travelTicks) {
      CloverDefaultDodge.State s = state(player);
      long now = player.level().getGameTime();
      int cd = (int)Math.max(0L, readyAt - now);
      s.cooldown = DefaultDodgeRules.recordCooldown(now, s.cooldown, source, cd);
      s.anyDodgeEnd = Math.max(s.anyDodgeEnd, now + Math.max(1, travelTicks));
      markHintSeen(player);
   }

   public static long onLuckTooSlow(ServerPlayer player, long now, long ownReadyAt, int reducedTicks) {
      CloverDefaultDodge.State s = state(player);
      DefaultDodgeRules.OverrideResult res = DefaultDodgeRules.applySkillCooldownOverride(now, ownReadyAt, s.cooldown, "luck_boots", reducedTicks);
      s.cooldown = res.shared();
      return res.ownReadyAt();
   }

   public static boolean isDodgingAny(LivingEntity entity, long now) {
      if (entity instanceof ServerPlayer player) {
         CloverDefaultDodge.State s = STATES.get(player.getUUID());
         if (s != null && (now < s.dodgeEnd || now < s.anyDodgeEnd)) {
            return true;
         }
      }

      long marsReady = CloverMarsCombat.dodgeReadyAt(entity);
      if (marsReady > -4611686018427387904L) {
         long end = marsReady - CloverMarsKit.DATA.combat().dodgeCooldown() + CloverMarsKit.DATA.combat().dodgeTicks();
         if (now < end) {
            return true;
         }
      }

      long heathReady = CloverHeathCombat.dodgeReadyAt(entity);
      if (heathReady > -4611686018427387904L) {
         long end = heathReady - CloverHeathKit.DATA.walk().dodgeCooldown() + 5L;
         if (now < end) {
            return true;
         }
      }

      return now < CloverLuckCombat.dodgeEndAt(entity);
   }

   public static boolean dodgeHeld(ServerPlayer player) {
      DefaultDodgeRules.GateResult gate = DefaultDodgeRules.canStartDefault(snapshot(player, player.level().getGameTime()));
      return !gate.ok() && gate.held();
   }

   public static boolean dodge(ServerPlayer player, int rawStrafe, int rawForward, float clientYaw) {
      if (Math.abs(rawStrafe) <= 1 && Math.abs(rawForward) <= 1) {
         long now = player.level().getGameTime();
         DefaultDodgeRules.GateInput snap = snapshot(player, now);
         DefaultDodgeRules.GateResult gate = DefaultDodgeRules.canStartDefault(snap);
         if (!gate.ok()) {
            return false;
         } else {
            DefaultDodgeRules.Input dir = DefaultDodgeRules.resolveDefaultInput(rawStrafe, rawForward);
            float yaw = travelYaw(player, clientYaw);
            DefaultDodgeRules.WorldDir wd = DefaultDodgeRules.worldDir(yaw, dir.strafe(), dir.forward());
            double dist = DefaultDodgeRules.effectiveDefaultDistance(
               snap.speedScale(), snap.inWater(), snap.fluidDepth(), (Integer)player.getData(CloverAttachments.FIGHTING_LEVEL)
            );
            if (!(dist > 0.0)) {
               return false;
            } else {
               CloverCastService.dodged(player);
               if (gate.cancelsM1()) {
                  CloverComboService.stop(player);
                  CloverUnrealSword.stopSwing(player);
               }

               CloverDefaultDodge.State s = state(player);
               s.cooldown = DefaultDodgeRules.recordCooldown(now, s.cooldown, "default", 70);
               s.dodgeEnd = now + 5L;
               s.anyDodgeEnd = Math.max(s.anyDodgeEnd, s.dodgeEnd);
               s.lastDodgeStep = Long.MIN_VALUE;
               s.unitX = wd.x();
               s.unitZ = wd.z();
               s.currentStepDist = dist / 5.0;
               s.ledgeAirborne = false;
               s.ledgeTopY = Double.NaN;
               s.startY = player.getY();
               markHintSeen(player);
               Vec3 intendedTravel = new Vec3(wd.x() * dist, 0.0, wd.z() * dist);
               CloverDodgePayload.send(player, now, dir.strafe(), dir.forward(), 5, intendedTravel, yaw);
               step(player, s, now);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public static float travelYaw(ServerPlayer player, float clientYaw) {
      return Float.isFinite(clientYaw) ? Mth.wrapDegrees(clientYaw) : player.getYRot();
   }

   private static DefaultDodgeRules.GateInput snapshot(ServerPlayer player, long now) {
      QuestState story = QuestService.state(player);
      CloverHeathStatus heath = CloverHeathStatus.of(player);
      CloverMarsStatus mars = CloverMarsStatus.of(player);
      CloverNoelleStatus noelle = CloverNoelleStatus.of(player);
      boolean frozenOrLifted = now < heath.frozenEnd() || now < heath.stunEnd() || heath.speed() == 0.0F && heath.castSpeed() > 0.0F;
      boolean crowdControlled = Binds.isBound(player)
         || frozenOrLifted
         || CloverMagnaCombat.isCaged(player)
         || CloverNoelleCombat.cannotCast(player)
         || CloverRevchiCombat.cannotCast(player);
      boolean castingOrBusy = CloverSkills.castOrChannelInProgress(player) || isActivelyDodgingDefault(player, now);
      boolean guarding = CloverSwordGuard.blocksAttack(player) || heath.guarding() || mars.guarding();
      double speedScale = Math.min(heath.speed(), mars.speed());
      if (noelle.slowed()) {
         speedScale = Math.min(speedScale, 0.75);
      }

      boolean activeM1 = CloverComboService.running(player) != null || CloverUnrealSword.start(player).strike() >= 0;
      double fluidDepth = player.isInWater() ? player.getFluidHeight(FluidTags.WATER) : 0.0;
      return new DefaultDodgeRules.GateInput(
         player.isAlive() && !player.isRemoved(),
         player.isSpectator(),
         player.isPassenger(),
         player.isSleeping(),
         player.containerMenu != player.inventoryMenu,
         story != null && story.session != null,
         CloverTaskLock.active(player),
         CloverCeremony.planted(player) || CloverRaceRoll.held(player),
         !HitStun.canAct(player),
         crowdControlled,
         player.isUsingItem(),
         guarding,
         castingOrBusy,
         player.isInLava(),
         player.isSwimming(),
         player.isInWater(),
         fluidDepth,
         player.onGround(),
         speedScale,
         activeM1,
         now,
         sharedReadyAt(player)
      );
   }

   private static void holdLedgeFall(ServerPlayer player, CloverDefaultDodge.State s) {
      if (!Double.isNaN(s.ledgeTopY)) {
         boolean supported = !player.level().noCollision(player, player.getBoundingBox().move(0.0, -0.05, 0.0));
         boolean otherFall = player.isFallFlying()
            || player.onClimbable()
            || player.getAbilities().flying
            || player.hasEffect(MobEffects.SLOW_FALLING)
            || player.hasEffect(MobEffects.LEVITATION)
            || player.level().getBlockStatesIfLoaded(player.getBoundingBox()).anyMatch(b -> b.is(Blocks.COBWEB));
         if (player.isAlive()
            && !player.isInWater()
            && !player.isPassenger()
            && (!player.onGround() || !supported)
            && !otherFall
            && player.level().getGameTime() <= s.dodgeEnd + 40L) {
            player.fallDistance = Math.max(player.fallDistance, s.ledgeTopY - player.getY());
         } else {
            s.ledgeTopY = Double.NaN;
         }
      }
   }

   private static boolean isActivelyDodgingDefault(ServerPlayer player, long now) {
      CloverDefaultDodge.State s = STATES.get(player.getUUID());
      return s != null && now < s.dodgeEnd;
   }

   private static void step(ServerPlayer player, CloverDefaultDodge.State s, long now) {
      if (now < s.dodgeEnd && s.lastDodgeStep != now) {
         if (player.isAlive()
            && !player.isRemoved()
            && !player.isSpectator()
            && !player.isPassenger()
            && HitStun.canAct(player)
            && !Binds.isBound(player)
            && !CloverMagnaCombat.isCaged(player)
            && !CloverNoelleCombat.cannotCast(player)
            && !CloverRevchiCombat.cannotCast(player)
            && !CloverTaskLock.active(player)) {
            s.lastDodgeStep = now;
            if (s.ledgeAirborne) {
               s.currentStepDist *= 0.5;
            }

            double sub = s.currentStepDist / 4.0;
            if (sub < 1.0E-5) {
               s.dodgeEnd = now;
            } else {
               Vec3 arenaCenter = FightGroups.admittedArenaCenter(player);
               double maxArenaRadius = 27.5;
               Vec3 startOfTick = player.position();
               boolean stopped = false;

               for (int k = 0; k < 4; k++) {
                  Vec3 cur = player.position();
                  double dx = s.unitX * sub;
                  double dz = s.unitZ * sub;
                  if (arenaCenter != null) {
                     DefaultDodgeRules.ArenaClamp clamp = DefaultDodgeRules.clampToArena(
                        cur.x, cur.z, cur.x + dx, cur.z + dz, arenaCenter.x, arenaCenter.z, maxArenaRadius
                     );
                     dx = clamp.x() - cur.x;
                     dz = clamp.z() - cur.z;
                     if (dx * dx + dz * dz < 1.0E-10) {
                        stopped = true;
                        break;
                     }
                  }

                  if (!player.level().isLoaded(BlockPos.containing(cur.x + dx, cur.y, cur.z + dz))) {
                     stopped = true;
                     break;
                  }

                  double intended = Math.hypot(dx, dz);
                  player.move(MoverType.SELF, new Vec3(dx, 0.0, dz));
                  Vec3 after = player.position();
                  double movedXZ = Math.hypot(after.x - cur.x, after.z - cur.z);
                  if (movedXZ < intended * 0.25) {
                     stopped = true;
                     break;
                  }

                  if (!player.onGround() && !s.ledgeAirborne) {
                     AABB feetBox = player.getBoundingBox();
                     AABB dropScan = feetBox.expandTowards(0.0, -0.65, 0.0);
                     double dropDy = -0.62;

                     for (VoxelShape shape : player.level().getBlockCollisions(player, dropScan)) {
                        dropDy = shape.collide(Axis.Y, feetBox, dropDy);
                     }

                     if (dropDy > -0.61) {
                        player.move(MoverType.SELF, new Vec3(0.0, dropDy - 0.005, 0.0));
                     } else {
                        s.ledgeAirborne = true;
                        s.ledgeTopY = s.startY;
                        s.currentStepDist *= 0.5;
                        sub = s.currentStepDist / 4.0;
                     }
                  }
               }

               if (stopped) {
                  s.dodgeEnd = now;
               }

               if (s.ledgeAirborne && !player.onGround()) {
                  double vy = Math.min(player.getDeltaMovement().y, 0.0) - 0.08;
                  player.move(MoverType.SELF, new Vec3(0.0, vy, 0.0));
                  player.setDeltaMovement(0.0, player.onGround() ? 0.0 : vy, 0.0);
               }

               if (player.position().distanceToSqr(startOfTick) > 1.0E-7) {
                  double prevFall = player.fallDistance;
                  double syncVy = s.ledgeAirborne ? player.getDeltaMovement().y : Math.min(player.getDeltaMovement().y, 0.0);
                  player.connection
                     .teleport(new PositionMoveRotation(player.position(), new Vec3(0.0, syncVy, 0.0), 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
                  player.connection.resetPosition();
                  if (s.ledgeAirborne && !player.onGround()) {
                     player.fallDistance = Math.max(player.fallDistance, prevFall);
                  }
               }
            }
         } else {
            s.dodgeEnd = now;
         }
      }
   }

   private static final class State {
      DefaultDodgeRules.CooldownState cooldown = DefaultDodgeRules.CooldownState.NONE;
      long anyDodgeEnd = Long.MIN_VALUE;
      long dodgeEnd = Long.MIN_VALUE;
      long lastDodgeStep = Long.MIN_VALUE;
      double unitX;
      double unitZ;
      double currentStepDist;
      boolean ledgeAirborne;
      double ledgeTopY = Double.NaN;
      double startY;
   }
}
