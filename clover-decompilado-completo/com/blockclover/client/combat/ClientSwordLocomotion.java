package com.blockclover.client.combat;

import com.blockclover.client.camera.CloverFacing;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterPoseRules;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.StrikeExitBlend;
import com.blockclover.combat.SwordContactRules;
import com.blockclover.magic.CloverCastMobility;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.CloverYunoPose;
import com.blockclover.network.CastStartPayload;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.DoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ClientSwordLocomotion {
   private static final String KEYED_CAST = "player/keyed_cast";
   private static final String PREFIX = "ue_great_sword_s2_";
   private static final String[] DIRECTIONS = new String[]{"f_0", "f_r_45", "f_r_90", "b_r_45", "b_0", "b_l_45", "f_l_90", "f_l_45", "b_r_90", "b_l_90"};
   private static final Map<AbstractClientPlayer, ClientSwordLocomotion.State> STATES = new WeakHashMap<>();
   private static final ClientSwordLocomotion.Gait[][][] GAITS = gaitNames(false);
   private static final Map<AbstractClientPlayer, ClientSwordLocomotion.Seen> SEEN = new WeakHashMap<>();
   private static final Map<AbstractClientPlayer, ClientSwordLocomotion.TakeEntry> TAKES = new WeakHashMap<>();
   private static final double TAKE_BLEND = 3.0;

   private ClientSwordLocomotion() {
   }

   private static CloverUnrealSword.Stance stanceOf(LivingEntity entity) {
      return entity instanceof Player player ? CloverUnrealSword.stance(player) : FighterPoses.swordStance(entity);
   }

   private static float aimedBody(LivingEntity entity, float fallback) {
      return entity instanceof AbstractClientPlayer player ? CloverFacing.swordBodyYaw(player, fallback) : fallback;
   }

   private static String clipId(boolean melee, String role) {
      return melee ? ComboOneMotion.meleeTake(role) : "ue_great_sword_s2_" + role;
   }

   private static ClientSwordLocomotion.Gait[][][] gaitNames(boolean melee) {
      ClientSwordLocomotion.Gait[][][] result = new ClientSwordLocomotion.Gait[2][3][DIRECTIONS.length];

      for (int stance = 0; stance < 2; stance++) {
         String variant = stance == 1 ? "_combat" : "";

         for (ClientSwordLocomotion.Speed speed : ClientSwordLocomotion.Speed.values()) {
            String family = switch (speed) {
               case WALK -> "walk";
               case RUN -> "run";
               case FAST -> "run_fast";
            };
            String stem = family + variant;

            for (int sector = 0; sector < DIRECTIONS.length; sector++) {
               String suffix = DIRECTIONS[sector];
               if (speed == ClientSwordLocomotion.Speed.RUN && stance == 0 && sector == 4) {
                  suffix = "b_180";
               }

               suffix = speed == ClientSwordLocomotion.Speed.FAST ? "" : "_" + suffix;
               result[stance][speed.ordinal()][sector] = new ClientSwordLocomotion.Gait(
                  speed, clipId(melee, stem + "_start" + suffix), clipId(melee, stem + "_loop" + suffix), clipId(melee, stem + "_stop" + suffix)
               );
            }
         }
      }

      return result;
   }

   public static void register() {
      ClientSwordGuard.register();
      FighterPoses.register();
      ClientMeleeLocomotion.register();
      ClientMagnaDash.register();
      NeoForge.EVENT_BUS.addListener(event -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.isPaused() && CloverUnrealSword.held(mc.player)) {
            long tick = mc.player.level().getGameTime();
            CloverUnrealSword.Start start = ClientComboOne.displayed(mc.player, tick);
            if (start.strike() >= 0 && tick < attackEnd(start)) {
               remember(mc.player, tick, start);
            } else {
               advance(mc.player, tick);
            }
         } else if (mc.player != null && !CloverUnrealSword.held(mc.player)) {
            STATES.remove(mc.player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         STATES.clear();
         SEEN.clear();
         TAKES.clear();
      });
   }

   private static boolean supported(AbstractClientPlayer player) {
      return CloverUnrealSword.held(player) && ordinaryPosture(player);
   }

   static boolean ordinaryPosture(AbstractClientPlayer player) {
      return player.isAlive()
         && !player.isSpectator()
         && !player.isPassenger()
         && !player.isSleeping()
         && !player.getAbilities().flying
         && !player.isInWater()
         && !player.isFallFlying()
         && !player.isShiftKeyDown()
         && !ClientTakes.casting(player, player.level().getGameTime());
   }

   public static boolean owns(AbstractClientPlayer player) {
      long tick = player.level().getGameTime();
      return ClientComboOne.phase(player, tick) != null
         || supported(player)
         || ClientTakes.playing(player, tick)
         || ClientMarsEffects.guarding(player, tick)
         || ClientLuckEffects.guarding(player, tick)
         || CloverLuckStatus.of(player).meleeStep() >= 0
         || ClientMagnaDash.active(player.getId(), tick) != null;
   }

   public static boolean playingJump(AbstractClientPlayer player) {
      ClientSwordLocomotion.State state = STATES.get(player);
      return state != null && state.jump.active();
   }

   private static boolean standsOnBlock(LivingEntity player) {
      double vy = player.getDeltaMovement().y();
      if (!(vy > 0.025) && !(vy < -0.1) && !(player instanceof LocalPlayer local && local.input.keyPresses.jump())) {
         AABB box = player.getBoundingBox();
         AABB soles = new AABB(box.minX + 0.001, box.minY - 0.03, box.minZ + 0.001, box.maxX - 0.001, box.minY + 0.001, box.maxZ - 0.001);
         return player.level().getBlockCollisions(player, soles).iterator().hasNext();
      } else {
         return false;
      }
   }

   public static ComboOneMotion.Pose attackPose(AbstractClientPlayer player, float partialTick, ComboOneChain.Phase phase, float bodyYaw) {
      long tick = player.level().getGameTime();
      double at = (double)tick + partialTick;
      ClientSwordLocomotion.State state = remember(player, tick, ClientComboOne.displayed(player, at));
      ComboOneMotion.Pose pose = ComboOneMotion.sampleInPlace(phase);
      ClientSwordLocomotion.Frame prior = state.drawnFrame;
      if (prior != null && phase.previousStrike() < 0) {
         double age = phase.localSeconds() * 20.0;
         double lastMovementTick = state.stroke.strokeAt(at).sourceAge(state.drawnAt);
         float weight = ComboOneChain.windupWeight(phase.strike(), age, lastMovementTick);
         if (weight < 1.0F) {
            if (state.windup == null) {
               ComboOneMotion.Pose from = ComboOneMotion.rebaseYaw(prior.pose(), Mth.wrapDegrees(prior.bodyYaw() - bodyYaw));
               ComboOneChain.Phase cut = ComboOneChain.phaseAt(phase.strike(), Math.max(0.0, lastMovementTick) / 20.0);
               state.windup = new ComboOneMotion.Windup(from, ComboOneMotion.sampleInPlace(cut));
            }

            pose = state.windup.sample(pose, weight);
         }
      }

      pose = chaseStep(player, partialTick, phase, bodyYaw, state.stroke, pose);
      state.attack = new ClientSwordLocomotion.Attack(at, bodyYaw, pose);
      return pose;
   }

   private static ComboOneMotion.Pose chaseStep(
      AbstractClientPlayer player, float partialTick, ComboOneChain.Phase phase, float bodyYaw, CloverUnrealSword.Start stroke, ComboOneMotion.Pose pose
   ) {
      double frame = phase.localSeconds() * 60.0;
      if (phase.strike() == 0 && stroke.strike() == 0 && stroke.targetId() >= 0 && !(frame >= 14.0)) {
         double yaw = Math.toRadians(stroke.yaw());
         double scale = 0.9375 * player.getScale();
         Vec3 feet = player.getPosition(partialTick);
         Vector3f travel = ComboOneMotion.strikeTravel(0, phase.localSeconds(), new Vector3f());
         double spent = (stroke.x() - feet.x) * Math.sin(yaw) + (feet.z - stroke.z()) * Math.cos(yaw) + travel.z * scale;
         if (spent < 0.01) {
            return pose;
         } else {
            double[] held = SwordContactRules.chaseFeet(frame, Math.min(spent, 1.0 * player.getScale()), player.getScale());
            double turn = Math.toRadians(bodyYaw - stroke.yaw());
            double px = 16.0 / scale;
            float x = (float)(Math.sin(turn) * px);
            float z = (float)(Math.cos(turn) * px);
            return pose.stepFeet(
               new Vector3f(x * (float)held[0], (float)(held[1] * px), z * (float)held[0]), new Vector3f(x * (float)held[2], 0.0F, z * (float)held[2])
            );
         }
      } else {
         return pose;
      }
   }

   private static ClientSwordLocomotion.State remember(AbstractClientPlayer player, long tick, CloverUnrealSword.Start start) {
      ClientSwordLocomotion.State state = equippedState(player, tick);
      state.stroke = start;
      return state;
   }

   private static ClientSwordLocomotion.State equippedState(AbstractClientPlayer player, long tick) {
      int equipment = player instanceof LocalPlayer local ? ClientComboOne.equipmentEpoch(local) : 0;
      ClientSwordLocomotion.State state = STATES.get(player);
      if (state == null || state.equipment != equipment) {
         state = new ClientSwordLocomotion.State(player, tick, equipment, false);
         STATES.put(player, state);
      } else if (tick < state.tick) {
         state.rebaseClock(tick);
      }

      return state;
   }

   private static long attackEnd(CloverUnrealSword.Start start) {
      return start.queued() ? start.handoffTick() + start.bufferedAt(0.0, 0.0).durationTicks() : start.strikeTick() + start.durationTicks();
   }

   private static ClientSwordLocomotion.Frame runningStrike(AbstractClientPlayer player, CloverUnrealSword.Start start, long tick, double at) {
      ClientSwordLocomotion.State state = remember(player, tick, start);
      double local = Math.clamp(start.sourceAge(at) / 20.0, 0.0, GreatswordTravel.duration("ue_great_sword_s2_run_attack_02"));
      ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", local);
      if (state.runEntryTick != start.strikeTick()) {
         state.runEntryTick = start.strikeTick();
         state.runEntry = null;
         if (state.drawnFrame != null && state.drawnAt >= start.strikeTick() - 4L) {
            state.runCut = Math.max(0.0, start.sourceAge(state.drawnAt) / 20.0);
            ComboOneMotion.Pose from = ComboOneMotion.rebaseYaw(state.drawnFrame.pose(), state.drawnFrame.bodyYaw() - start.yaw());
            state.runEntry = new ComboOneMotion.Windup(from, ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", state.runCut));
         }
      }

      if (state.runEntry != null && local < state.runCut + 0.2) {
         float t = (float)Math.clamp((local - state.runCut) / 0.2, 0.0, 1.0);
         pose = state.runEntry.sample(pose, smooth(t));
      }

      state.attack = new ClientSwordLocomotion.Attack(at, start.yaw(), pose);
      return new ClientSwordLocomotion.Frame("ue_great_sword_s2_run_attack_02", local, start.yaw(), pose);
   }

   @Nullable
   public static ClientSwordLocomotion.Frame sample(AbstractClientPlayer player, float partialTick) {
      ClientSwordLocomotion.Frame base = actionFrame(player, partialTick);
      return ClientDodgePose.sample(player, partialTick, base);
   }

   @Nullable
   private static ClientSwordLocomotion.Frame actionFrame(AbstractClientPlayer player, float partialTick) {
      long tick = player.level().getGameTime();
      CloverUnrealSword.Start start = ClientComboOne.displayed(player, (double)tick + partialTick);
      if (start.playingRunAttack(tick) && CloverUnrealSword.held(player) && player.isAlive() && !player.isSpectator()) {
         return runningStrike(player, start, tick, (double)tick + partialTick);
      } else {
         double at = (double)tick + partialTick;
         if (ClientComboOne.phase(player, at) != null) {
            return null;
         } else {
            ClientSwordLocomotion.Frame luckMelee = ClientLuckEffects.meleeFrame(player, partialTick);
            if (luckMelee != null) {
               return luckMelee;
            } else {
               ClientSwordLocomotion.Frame shove = ClientLuckEffects.shoveFrame(player, at);
               if (shove != null) {
                  return shove;
               } else {
                  ComboOneMotion.Pose dashPose = ClientMagnaDash.pose(player, at);
                  if (dashPose != null) {
                     ClientMagnaDash.Run dashRun = ClientMagnaDash.active(player.getId(), at);
                     float dashYaw = ClientMagnaDash.bodyYaw(player, at, Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
                     ClientSwordLocomotion.Frame dashFrame = new ClientSwordLocomotion.Frame(
                        "move:magna_cinder_step", dashRun == null ? 0.0 : Math.max(0.0, (at - dashRun.startTick) / 20.0), dashYaw, dashPose
                     );
                     SEEN.put(player, new ClientSwordLocomotion.Seen(at, dashFrame));
                     return dashFrame;
                  } else {
                     ClientTakes.Play cast = ClientTakes.cast(player, at);
                     if ((cast == null || ClientMarsEffects.known(cast.moveId()) || ClientLuckEffects.known(cast.moveId()))
                        && (ClientMarsEffects.guarding(player, at) || ClientLuckEffects.guarding(player, at))) {
                        String id = "ue_melee_s2_block_idle";
                        CloverUnrealMove.Pose guard = CloverUnrealMove.loopedPose(id, at / 20.0);
                        double speed = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
                        if (speed > 0.015) {
                           guard.walkingLegs(CloverUnrealMove.loopedPose("ue_melee_s2_walk_f_0_loop_ip", at / 20.0), Math.min(1.0, speed / 0.09));
                        }

                        ClientSwordLocomotion.Frame guardFrame = new ClientSwordLocomotion.Frame(
                           id, guard.seconds(), Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot), ComboOneMotion.take(guard, false)
                        );
                        SEEN.put(player, new ClientSwordLocomotion.Seen(at, guardFrame));
                        return guardFrame;
                     } else if (cast != null) {
                        return takeFrame(player, at, cast);
                     } else {
                        ClientSwordLocomotion.State state = advance(player, tick);
                        if (state == null) {
                           ClientTakes.Play mode = ClientTakes.mode(player, at);
                           return mode == null ? null : takeFrame(player, at, mode);
                        } else {
                           ClientSwordLocomotion.Frame frame = ClientSwordGuard.sample(player, partialTick, state.frame(at));
                           if (frame != null) {
                              SEEN.put(player, new ClientSwordLocomotion.Seen(at, frame));
                           }

                           return frame;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static ComboOneMotion.Pose mobileCast(AbstractClientPlayer player, double at, ClientTakes.Play play, ComboOneMotion.Pose pose) {
      String id = play.moveId();
      if (play.rig().sword() != null || play.captive() || "mars_heavy_armored_titan".equals(id)) {
         return pose;
      } else if (play.cast() == null && !"yuno_spirit_dive".equals(id) && !"mimosa_princess_healing_flower_robe".equals(id)) {
         return pose;
      } else {
         boolean authoredFeet = "yuno_wind_blades_shower".equals(id) || play.rig().takes(1).lift(play.tick()) != 0.0;
         return mobilePose(player, at, id, play.tick(), play.yaw(), pose, authoredFeet);
      }
   }

   public static ClientSwordLocomotion.Frame keyedCastFrame(AbstractClientPlayer player, CastStartPayload cast, float partial, ComboOneMotion.Pose hands) {
      double at = (double)player.level().getGameTime() + partial;
      double tick = ClientCasts.poseTick(cast, at - cast.startTick());
      ComboOneMotion.Pose pose = mobilePose(player, at, cast.moveId(), tick, cast.yaw(), hands, false);
      ClientSwordLocomotion.Frame frame = new ClientSwordLocomotion.Frame("player/keyed_cast", tick / 20.0, cast.yaw(), pose);
      shown(player, at, frame);
      return frame;
   }

   private static ComboOneMotion.Pose mobilePose(
      AbstractClientPlayer player, double at, String id, double tick, float castYaw, ComboOneMotion.Pose pose, boolean authoredFeet
   ) {
      if (!mobile(player, id, tick, at)) {
         return pose;
      } else {
         float partial = (float)(at - Math.floor(at));
         ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.castBase(player, at);
         if (!authoredFeet && gait != null) {
            float stride = player.onGround() ? Math.clamp(player.walkAnimation.speed(partial) * 5.0F, 0.0F, 1.0F) : 1.0F;
            if ("lotus_hermits_thick_smoke".equals(id) && tick >= 36.0 && tick < 110.0) {
               stride = 1.0F;
            }

            pose = ComboOneMotion.walkingCast(pose, gait.pose(), stride, Mth.wrapDegrees(gait.bodyYaw() - castYaw));
         }

         CloverFacing.Aim aim = CloverFacing.swordAim(player, partial);
         float head = aim == null ? Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) : aim.headYaw();
         float pitch = aim == null ? Mth.lerp(partial, player.xRotO, player.getXRot()) : aim.pitch();
         float relative = Math.clamp(Mth.wrapDegrees(head - castYaw), -80.0F, 80.0F);
         return pose.aimHead(relative, pitch, 1.0F, 1.0F);
      }
   }

   static boolean mobile(AbstractClientPlayer player, String id, double tick, double at) {
      return CloverCastMobility.speed(id, tick) > 0.0
         && !player.isPassenger()
         && (!"lotus_bustling_lazy_vehicle".equals(id) || !CloverLotusStatus.of(player).riding())
         && (!"mimosa_dream_healing_flower_basket".equals(id) || CloverMimosaStatus.of(player).castSpeed() != 0.0F)
         && (!"sekke_shooting_star".equals(id) || !(tick >= CloverSekkeKit.page(id).ride().launch()))
         && CloverHeathStatus.of(player).stunEnd() <= at;
   }

   static ClientSwordLocomotion.Frame takeFrame(AbstractClientPlayer player, double at, ClientTakes.Play play) {
      ClientSwordLocomotion.Frame raw = play.frame(player, at);
      ComboOneMotion.Pose pose = mobileCast(player, at, play, raw.pose());
      if (!CloverYunoPose.articulated(play.moveId()) && !CloverHeathKit.isPage(play.moveId())) {
         ClientSwordLocomotion.TakeEntry entry = TAKES.get(player);
         ClientSwordLocomotion.State state = STATES.get(player);
         if (entry == null || !entry.key.equals(play.key())) {
            ClientSwordLocomotion.Seen seen = SEEN.get(player);
            ClientSwordLocomotion.Attack from = seen == null ? null : new ClientSwordLocomotion.Attack(seen.at, seen.frame.bodyYaw(), seen.frame.pose());
            if (state != null && state.attack != null && (from == null || state.attack.time > from.time)) {
               from = state.attack;
            }

            boolean hilt = "asta_hilt_check".equals(play.moveId());
            double start = hilt ? ClientHiltWindup.blendStart(player, play) : at;
            ComboOneMotion.Windup blend = null;
            if (from != null && Math.abs(at - from.time) <= 4.0 && at < start + 3.0) {
               ComboOneMotion.Pose opening = hilt
                  ? new ClientTakes.Play(play.key(), play.moveId(), 0.0, play.yaw(), play.rig(), play.cast(), false).body(player, start)
                  : pose;
               blend = new ComboOneMotion.Windup(ComboOneMotion.rebaseYaw(from.pose, Mth.wrapDegrees(from.yaw - play.yaw())), opening);
            }

            entry = new ClientSwordLocomotion.TakeEntry(play.key(), start, blend);
            TAKES.put(player, entry);
            if (state != null) {
               state.jump.clear();
               state.stroke = null;
            }
         }

         if (entry.blend != null && at < entry.at + 3.0) {
            pose = entry.blend.sample(pose, smooth((float)Math.clamp((at - entry.at) / 3.0, 0.0, 1.0)));
         }

         ClientSwordLocomotion.Frame frame = new ClientSwordLocomotion.Frame(raw.clipId(), raw.seconds(), raw.bodyYaw(), pose);
         SEEN.put(player, new ClientSwordLocomotion.Seen(at, frame));
         return frame;
      } else {
         ClientSwordLocomotion.Frame frame = new ClientSwordLocomotion.Frame(raw.clipId(), raw.seconds(), raw.bodyYaw(), pose);
         SEEN.put(player, new ClientSwordLocomotion.Seen(at, frame));
         return frame;
      }
   }

   static void shown(AbstractClientPlayer player, double at, ClientSwordLocomotion.Frame frame) {
      SEEN.put(player, new ClientSwordLocomotion.Seen(at, frame));
   }

   @Nullable
   static ClientSwordLocomotion.Frame recentFrame(AbstractClientPlayer player, double at, double maxAgeTicks, double minAt) {
      ClientSwordLocomotion.Seen seen = SEEN.get(player);
      return seen != null && Math.abs(at - seen.at) <= maxAgeTicks && seen.at >= minAt ? seen.frame : null;
   }

   @Nullable
   private static ClientSwordLocomotion.Attack releasedTake(AbstractClientPlayer player, double at) {
      ClientSwordLocomotion.Seen seen = SEEN.get(player);
      if (seen != null && (seen.frame.clipId().startsWith("move:") || seen.frame.clipId().equals("player/keyed_cast"))) {
         SEEN.remove(player);
         TAKES.remove(player);
         return Math.abs(at - seen.at) > 4.0 ? null : new ClientSwordLocomotion.Attack(seen.at, seen.frame.bodyYaw(), seen.frame.pose());
      } else {
         return null;
      }
   }

   static void fromTake(AbstractClientPlayer player, ClientSwordLocomotion.State state) {
      long tick = player.level().getGameTime();
      ClientSwordLocomotion.Attack last = releasedTake(player, tick);
      if (last != null) {
         if (state.tick != tick) {
            state.update(player, tick);
         }

         state.outgoing = new ClientSwordLocomotion.Outgoing(last.pose, last.yaw, state.facing((double)tick), null, 0.0, false, tick, 3);
         state.cacheValid = false;
      }
   }

   @Nullable
   public static ClientSwordLocomotion.Frame attachmentFrame(AbstractClientPlayer player, float partialTick) {
      ClientSwordLocomotion.State state = STATES.get(player);
      double time = (double)player.level().getGameTime() + partialTick;
      return state != null && state.drawnAt == time && state.drawnFrame != null ? state.drawnFrame : sample(player, partialTick);
   }

   @Nullable
   public static ClientSwordLocomotion.Frame sampleForRender(AbstractClientPlayer player, float partialTick) {
      long tick = player.level().getGameTime();
      double at = (double)tick + partialTick;
      ClientSwordLocomotion.State state = STATES.get(player);
      if (state != null && state.tick == tick) {
         state.capturePendingPivot(player, at);
      }

      ClientSwordLocomotion.Frame frame = sample(player, partialTick);
      if (frame != null && !CloverUnrealSword.held(player)) {
         return frame;
      } else {
         if (frame != null) {
            state = equippedState(player, tick);
            state.drawnGuard = frame.clipId().contains("block") ? frame : null;
            if (!frame.clipId().equals("ue_great_sword_s2_run_attack_02") && !frame.clipId().startsWith("move:")) {
               frame = state.aimHead(player, partialTick, frame);
            }

            state.drawnAt = at;
            state.drawnFrame = frame;
            state.windup = null;
            state.drawnHeading = state.facing(at);
         } else if (state != null) {
            state.drawnFrame = null;
            state.drawnGuard = null;
         }

         return frame;
      }
   }

   @Nullable
   private static ClientSwordLocomotion.State advance(AbstractClientPlayer player, long tick) {
      if (!supported(player)) {
         if (!CloverUnrealSword.held(player) || !player.isAlive()) {
            STATES.remove(player);
         } else if (STATES.containsKey(player)) {
            STATES.get(player).jump.clear();
         }

         return null;
      } else {
         ClientSwordLocomotion.State state = equippedState(player, tick);
         ClientSwordLocomotion.Attack take = releasedTake(player, tick);
         if (take != null && (state.attack == null || state.attack.time < take.time)) {
            state.attack = take;
         }

         boolean recentlyDrawn = state.attack != null && Math.abs(tick - state.attack.time) <= 4.0;
         CloverUnrealSword.Start stroke = state.stroke;
         long end = stroke != null && stroke.strike() >= 0 ? attackEnd(stroke) : Long.MIN_VALUE;
         boolean naturalExit = end != Long.MIN_VALUE && tick >= end - 4L && tick <= end + 6L;
         boolean recentAttack = recentlyDrawn || naturalExit;
         if (recentAttack || stroke != null && stroke.strike() >= 0) {
            ClientSwordLocomotion.Attack attack = state.attack;
            if (naturalExit && stroke.runAttack()) {
               attack = new ClientSwordLocomotion.Attack(
                  (double)tick,
                  stroke.yaw(),
                  ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", GreatswordTravel.duration("ue_great_sword_s2_run_attack_02"))
               );
            } else if (naturalExit) {
               double lastSample = Math.min((double)tick, Math.nextDown((double)end));
               ComboOneChain.Phase phase = stroke.phase(lastSample);
               if (phase != null) {
                  attack = new ClientSwordLocomotion.Attack((double)tick, stroke.bodyYaw(lastSample), ComboOneMotion.sampleInPlace(phase));
               }
            } else if (attack == null && stroke != null) {
               double at = Math.min((double)tick, Math.nextDown((double)end));
               if (stroke.runAttack()) {
                  attack = new ClientSwordLocomotion.Attack(
                     at, stroke.yaw(), ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", Math.max(0.0, stroke.sourceAge(at)) / 20.0)
                  );
               } else {
                  ComboOneChain.Phase phase = stroke.phase(at);
                  if (phase != null) {
                     attack = new ClientSwordLocomotion.Attack(at, stroke.bodyYaw(at), ComboOneMotion.sampleInPlace(phase));
                  }
               }
            }

            if (attack != null) {
               state.afterAttack(player, tick, naturalExit ? end : tick, attack, strikeSource(stroke, end));
            }
         }

         state.stroke = null;
         state.attack = null;
         if (tick != state.tick) {
            state.update(player, tick);
         }

         return state;
      }
   }

   @Nullable
   private static DoubleFunction<ComboOneMotion.Pose> strikeSource(@Nullable CloverUnrealSword.Start stroke, long end) {
      if (stroke == null || stroke.strike() < 0) {
         return null;
      } else if (stroke.runAttack()) {
         double duration = GreatswordTravel.duration("ue_great_sword_s2_run_attack_02");
         return at -> ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", Math.clamp(stroke.sourceAge(at) / 20.0, 0.0, duration));
      } else {
         return at -> {
            ComboOneChain.Phase phase = stroke.phase(Math.min(at, Math.nextDown((double)end)));
            return phase == null ? null : ComboOneMotion.sampleInPlace(phase);
         };
      }
   }

   private static int sign(float value) {
      return value < 0.0F ? -1 : 1;
   }

   private static float smooth(float t) {
      return t * t * (3.0F - 2.0F * t);
   }

   static int movementSector(int previous, float angle) {
      float relative = Mth.wrapDegrees(angle);
      int radial = previous == 8 ? 2 : (previous == 9 ? 6 : previous);
      if (radial < 0 || Math.abs(Mth.wrapDegrees(relative - 45.0F * radial)) > 28.0F) {
         radial = Math.floorMod((int)Math.floor((relative + 22.5) / 45.0), 8);
      }

      if (radial != 2 && radial != 6) {
         return radial;
      } else {
         float offset = Math.abs(relative) - 90.0F;
         boolean fromBehind = previous >= 3 && previous <= 5 || previous >= 8;
         boolean rear = offset > 6.0F || offset >= -6.0F && fromBehind;
         return rear ? (radial == 2 ? 8 : 9) : radial;
      }
   }

   private static boolean looping(ClientSwordLocomotion.Action action) {
      return action == ClientSwordLocomotion.Action.IDLE || action == ClientSwordLocomotion.Action.LOOP || action == ClientSwordLocomotion.Action.JUMP_AIR;
   }

   private static double clock(String clip, double seconds, boolean loop) {
      double duration = ComboOneMotion.locomotionDuration(clip);
      return loop ? Math.max(0.0, seconds) % duration : Math.clamp(seconds, 0.0, duration);
   }

   static double landingStride(ComboOneMotion.Pose landing, String loop) {
      Vector3f left = sole(landing, false, new Vector3f());
      Vector3f right = sole(landing, true, new Vector3f());
      Vector3f point = new Vector3f();
      double length = ComboOneMotion.locomotionDuration(loop);
      double bestTime = 0.0;
      double bestDistance = Double.POSITIVE_INFINITY;

      for (int i = 0; i < 16; i++) {
         double t = i * length / 16.0;
         ComboOneMotion.Pose sample = ComboOneMotion.sampleLocomotion(loop, t, true);
         double distance = left.distanceSquared(sole(sample, false, point)) + right.distanceSquared(sole(sample, true, point));
         if (distance < bestDistance) {
            bestDistance = distance;
            bestTime = t;
         }
      }

      return bestTime;
   }

   private static Vector3f sole(ComboOneMotion.Pose pose, boolean right, Vector3f point) {
      point.set(right ? 2.0F : -2.0F, 0.0F, 0.0F);
      pose.transform(right ? "bipedRightShin" : "bipedLeftShin", point, new Vector3f());
      return point;
   }

   private static enum Action {
      IDLE,
      START,
      LOOP,
      STOP,
      TURN,
      FAST_TURN,
      STANCE,
      MOVING_STANCE,
      JUMP_START,
      JUMP_AIR,
      JUMP_APPROACH,
      JUMP_LAND;
   }

   private record Attack(double time, float yaw, ComboOneMotion.Pose pose) {
   }

   record Clock(String clip, double seconds) {
   }

   public record Frame(String clipId, double seconds, float bodyYaw, ComboOneMotion.Pose pose) {
   }

   private record Gait(ClientSwordLocomotion.Speed speed, String start, String loop, String stop) {
   }

   private static final class MeleeGaits {
      private static final ClientSwordLocomotion.Gait[][][] GAITS = ClientSwordLocomotion.gaitNames(true);
   }

   private record Outgoing(
      ComboOneMotion.Pose initial, float yaw, float headingAtCut, @Nullable String clip, double seconds, boolean loop, long start, int duration
   ) {
      private ComboOneMotion.Pose sample(double at, float intoYaw, float heading) {
         double elapsed = Math.max(0.0, at - this.start) / 20.0;
         ComboOneMotion.Pose pose = this.clip != null && elapsed != 0.0
            ? ComboOneMotion.sampleLocomotion(this.clip, ClientSwordLocomotion.clock(this.clip, this.seconds + elapsed, this.loop), this.loop)
            : this.initial;
         return ComboOneMotion.rebaseYaw(pose, Mth.wrapDegrees(this.yaw + heading - this.headingAtCut - intoYaw));
      }
   }

   private record Seen(double at, ClientSwordLocomotion.Frame frame) {
   }

   private static enum Speed {
      WALK,
      RUN,
      FAST;
   }

   static final class State {
      private final boolean melee;
      private final SwordJumpMotion jump;
      private ClientSwordLocomotion.Action action = ClientSwordLocomotion.Action.IDLE;
      private String clip;
      @Nullable
      private ClientSwordLocomotion.Gait gait;
      private boolean walkingAtTakeoff;
      private boolean movingAttackExit;
      private double combatUntil = Double.NEGATIVE_INFINITY;
      private long settlePaceUntil = Long.MIN_VALUE;
      private double start;
      private long idleEpoch;
      private final int equipment;
      private long tick;
      private long stanceTick;
      private long steerAfter = Long.MIN_VALUE;
      private boolean combat;
      private float yaw0;
      private float yaw1;
      private float previousLook;
      private float steering;
      private float turnStartFace;
      private float turnEndFace;
      private final Vector3f referencePoint = new Vector3f();
      private final Vector3f referenceNormal = new Vector3f();
      private int nativeTurn;
      private int sector = -1;
      private int slowTicks;
      private float lastMotionAngle;
      private double drawnAt = Double.NEGATIVE_INFINITY;
      private double headResume = Double.NEGATIVE_INFINITY;
      @Nullable
      private ClientSwordLocomotion.Frame drawnFrame;
      @Nullable
      private ClientSwordLocomotion.Frame drawnGuard;
      private long runEntryTick = Long.MIN_VALUE;
      private double runCut;
      @Nullable
      private ComboOneMotion.Windup runEntry;
      @Nullable
      private ComboOneMotion.Windup windup;
      private float drawnHeading;
      private float sprintTarget;
      private float sprintInput;
      private float pendingTarget;
      private float pendingInput;
      private float stopFraction = 1.0F;
      private long observedBrake = -1L;
      private boolean sprintAimed;
      private boolean pendingPivot;
      @Nullable
      private ClientSwordLocomotion.Outgoing outgoing;
      @Nullable
      private ClientSwordLocomotion.StrikeExit exit;
      @Nullable
      private ClientSwordLocomotion.Attack attack;
      private int attackExitBlend = 5;
      @Nullable
      private CloverUnrealSword.Start stroke;
      private MeleeComboChain.State meleeStroke = MeleeComboChain.State.NONE;
      private double meleeWindupStart;
      private double meleeWindupSpan = 2.4;
      @Nullable
      private ClientSwordLocomotion.Frame cached;
      private double cachedAt = Double.NaN;
      private boolean cacheValid;

      @Nullable
      ClientSwordLocomotion.Frame drawnAt(double at) {
         return this.drawnAt == at ? this.drawnFrame : null;
      }

      double lastDrawnAt() {
         return this.drawnAt;
      }

      @Nullable
      ClientSwordLocomotion.Frame lastDrawn(double at, double maxAgeTicks) {
         return this.drawnFrame != null && Math.abs(at - this.drawnAt) <= maxAgeTicks ? this.drawnFrame : null;
      }

      void rememberDrawn(double at, ClientSwordLocomotion.Frame frame) {
         this.drawnAt = at;
         this.drawnFrame = frame;
      }

      void recordExternalAttack(double at, float yaw, ComboOneMotion.Pose pose, double exitBlendTicks) {
         this.attack = new ClientSwordLocomotion.Attack(at, yaw, pose);
         this.windup = null;
         this.meleeStroke = MeleeComboChain.State.NONE;
         this.attackExitBlend = Math.max(1, (int)Math.round(exitBlendTicks));
      }

      boolean isBlending(double at) {
         return this.outgoing != null
            && FighterPoseRules.canHandoverFrom(this.outgoing.start, at, this.outgoing.duration)
            && at - this.outgoing.start < this.outgoing.duration;
      }

      State(LivingEntity player, long time, int equipment, boolean melee) {
         this.melee = melee;
         this.jump = new SwordJumpMotion(melee);
         this.equipment = equipment;
         CloverUnrealSword.Stance stance = ClientSwordLocomotion.stanceOf(player);
         this.combat = melee ? player instanceof Player p && CloverMeleeCombo.bookBattle(p) : stance.combat();
         this.stanceTick = stance.animate() && time - stance.tick() < 20L ? Long.MIN_VALUE : stance.tick();
         this.clip = this.idle(this.combat);
         this.idleEpoch = time;
         this.start = time;
         this.tick = time - 1L;
         this.yaw0 = this.yaw1 = this.previousLook = player.getYRot();
      }

      void holdCombat(double until) {
         this.combatUntil = Math.max(this.combatUntil, until);
      }

      private String id(String role) {
         return ClientSwordLocomotion.clipId(this.melee, role);
      }

      private String idle(boolean fighting) {
         return this.id(fighting ? "idle_combat" : "idle");
      }

      ClientSwordLocomotion.Frame aimHead(AbstractClientPlayer player, float partial, ClientSwordLocomotion.Frame frame) {
         double at = (double)player.level().getGameTime() + partial;
         float recovery = ClientSwordLocomotion.smooth((float)Math.clamp((at - this.headResume) / 5.0, 0.0, 1.0));
         ComboOneMotion.Pose pose = CloverFacing.swordHead(player, partial, frame.bodyYaw(), frame.pose(), recovery);
         return pose == frame.pose() ? frame : new ClientSwordLocomotion.Frame(frame.clipId(), frame.seconds(), frame.bodyYaw(), pose);
      }

      @Nullable
      ClientSwordLocomotion.Frame meleeGround(LivingEntity player, double at, MeleeComboChain.State strokeNow, boolean render) {
         long now = player.level().getGameTime();
         if (now < this.tick) {
            this.rebaseClock(now);
         }

         if (strokeNow.active(at)) {
            this.meleeStroke = strokeNow;
            return null;
         } else {
            if (this.meleeStroke.step() >= 0 || this.attack != null) {
               ClientSwordLocomotion.Attack last = this.attack;
               double release = at;
               if (this.meleeStroke.step() >= 0) {
                  release = Math.min(at, this.meleeStroke.endFrame() / 3.0);
                  double local = this.meleeStroke.localFrames(release) / 60.0;
                  last = new ClientSwordLocomotion.Attack(
                     release, this.meleeStroke.bodyYaw(release), ComboOneMotion.sampleLocomotion(MeleeComboChain.clip(this.meleeStroke.step()), local)
                  );
               }

               double idleHold = 20.0 * ComboOneMotion.locomotionDuration(this.idle(true));
               this.combatUntil = release + (this.melee ? idleHold : Math.min(60.0, idleHold));
               this.afterAttack(player, now, (long)Math.ceil(release), last, null);
               this.meleeStroke = MeleeComboChain.State.NONE;
               this.attack = null;
               this.windup = null;
            }

            if (this.tick != now) {
               this.update(player, now);
            }

            if (!render) {
               return null;
            } else {
               this.capturePendingPivot(player, at);
               ClientSwordLocomotion.Frame result = this.frame(at);
               this.drawnHeading = this.facing(at);
               this.drawnAt = at;
               this.drawnFrame = result;
               return result;
            }
         }
      }

      ClientSwordLocomotion.Frame meleeAttack(
         LivingEntity player, float partial, String id, double seconds, float yaw, ComboOneMotion.Pose raw, MeleeComboChain.State strokeNow
      ) {
         double at = (double)player.level().getGameTime() + partial;
         boolean entering = this.attack == null;
         if (strokeNow.step() >= 0) {
            this.meleeStroke = strokeNow;
         }

         ClientSwordLocomotion.Attack take = entering && seconds < 0.12 && player instanceof AbstractClientPlayer avatar
            ? ClientSwordLocomotion.releasedTake(avatar, at)
            : null;
         if (take == null || this.drawnFrame != null && !(this.drawnAt < take.time())) {
            if (entering && seconds < 0.12 && this.drawnFrame != null && Math.abs(at - this.drawnAt) < 4.0) {
               ComboOneMotion.Pose from = ComboOneMotion.rebaseYaw(this.drawnFrame.pose(), Mth.wrapDegrees(this.drawnFrame.bodyYaw() - yaw));
               this.windup = new ComboOneMotion.Windup(from, raw);
               this.meleeWindupStart = at;
               this.meleeWindupSpan = windupSpan(at, strokeNow);
            }
         } else {
            this.windup = new ComboOneMotion.Windup(ComboOneMotion.rebaseYaw(take.pose(), Mth.wrapDegrees(take.yaw() - yaw)), raw);
            this.meleeWindupStart = at;
            this.meleeWindupSpan = windupSpan(at, strokeNow);
         }

         if (this.windup != null) {
            float weight = (float)Math.clamp((at - this.meleeWindupStart) / this.meleeWindupSpan, 0.0, 1.0);
            if (weight < 1.0F) {
               raw = this.windup.sample(raw, ClientSwordLocomotion.smooth(weight));
            } else {
               this.windup = null;
            }
         }

         this.attack = new ClientSwordLocomotion.Attack(at, yaw, raw);
         return new ClientSwordLocomotion.Frame(id, seconds, yaw, raw);
      }

      private static double windupSpan(double at, MeleeComboChain.State stroke) {
         if (stroke.step() < 0) {
            return 2.4;
         } else {
            double beforeContact = (stroke.startFrame() + MeleeComboChain.playerFrames(MeleeComboChain.contactFrame(stroke.step()) - 1)) / 3.0 - at;
            return Math.clamp(beforeContact, 0.6, 2.4);
         }
      }

      private void rebaseClock(long now) {
         long shift = now - this.tick;
         this.jump.shift(shift);
         this.idleEpoch += shift;
         this.start += shift;
         this.cachedAt += shift;
         this.drawnAt += shift;
         this.headResume += shift;
         if (this.outgoing != null) {
            this.outgoing = new ClientSwordLocomotion.Outgoing(
               this.outgoing.initial,
               this.outgoing.yaw,
               this.outgoing.headingAtCut,
               this.outgoing.clip,
               this.outgoing.seconds,
               this.outgoing.loop,
               this.outgoing.start + shift,
               this.outgoing.duration
            );
         }

         if (this.exit != null) {
            this.exit = new ClientSwordLocomotion.StrikeExit(this.exit.live, this.exit.last, this.exit.start + shift, this.exit.gait, this.exit.arcs);
         }

         this.cacheValid = false;
         this.tick = now - 1L;
      }

      private double age(double at) {
         return Math.max(0.0, (at - this.start) / 20.0);
      }

      private double duration() {
         return ComboOneMotion.locomotionDuration(this.clip);
      }

      private boolean ended(long at) {
         return this.age(at) >= this.duration() - 1.0E-7;
      }

      private void afterAttack(
         LivingEntity player, long at, long strokeEnd, ClientSwordLocomotion.Attack last, @Nullable DoubleFunction<ComboOneMotion.Pose> live
      ) {
         this.exit = live == null ? null : new ClientSwordLocomotion.StrikeExit(live, last.pose, at, -1);
         this.jump.clear();
         this.settlePaceUntil = Long.MIN_VALUE;
         this.walkingAtTakeoff = false;
         CloverUnrealSword.Stance stance = ClientSwordLocomotion.stanceOf(player);
         this.combat = this.melee || stance.combat() || !(player instanceof Player) && at < this.combatUntil;
         this.stanceTick = !this.melee && player instanceof Player ? stance.tick() : at;
         this.action = ClientSwordLocomotion.Action.IDLE;
         this.clip = this.idle(this.combat);
         this.gait = null;
         this.sector = -1;
         this.nativeTurn = this.slowTicks = 0;
         this.start = this.idleEpoch;
         this.tick = at - 1L;
         this.yaw0 = this.yaw1 = last.yaw;
         this.sprintAimed = this.pendingPivot = false;
         this.stopFraction = 1.0F;
         this.previousLook = player.getYRot();
         this.steering = 0.0F;
         this.outgoing = new ClientSwordLocomotion.Outgoing(last.pose, last.yaw, last.yaw, null, 0.0, false, at, this.attackExitBlend);
         this.attackExitBlend = 5;
         this.headResume = at;
         this.movingAttackExit = true;
         this.steerAfter = Math.max(at + 1L, strokeEnd);
         this.cacheValid = false;
      }

      private float facing(double at) {
         return this.yaw0 + (this.yaw1 - this.yaw0) * (float)Math.clamp(at - this.tick, 0.0, (double)this.stopFraction);
      }

      private void capturePendingPivot(LivingEntity player, double at) {
         if (this.sprintAimed && this.gait != null && this.gait.speed == ClientSwordLocomotion.Speed.FAST && !(at - this.drawnAt > 1.25)) {
            float input = ClientSwordLocomotion.aimedBody(player, player.getYRot() + this.lastMotionAngle);
            if (!(Math.abs(Mth.wrapDegrees(input - this.sprintInput)) < 0.001F)
               && (!this.pendingPivot || !(Math.abs(Mth.wrapDegrees(input - this.pendingInput)) < 0.001F))) {
               this.pendingInput = input;
               this.pendingTarget = this.drawnHeading + Mth.wrapDegrees(input - this.drawnHeading);
               this.pendingPivot = true;
               if ((this.pendingTarget - this.drawnHeading) * (this.yaw1 - this.yaw0) < 0.0F && Math.abs(this.pendingTarget - this.drawnHeading) >= 62.0F) {
                  this.stopFraction = Math.min(this.stopFraction, (float)Math.clamp(this.drawnAt - this.tick, 0.0, 1.0));
                  this.cacheValid = false;
               }
            }
         }
      }

      private float headYaw(ComboOneMotion.Pose pose) {
         pose.transform("bipedHead", this.referencePoint.set(0.0F, 24.0F, 0.0F), this.referenceNormal.set(0.0F, 0.0F, -1.0F));
         return (float)Math.toDegrees(Math.atan2(this.referenceNormal.x, -this.referenceNormal.z));
      }

      ClientSwordLocomotion.Clock sourceClock(double at) {
         String shown = this.clip;
         double elapsed = this.age(at);
         double local = ClientSwordLocomotion.clock(this.clip, elapsed, ClientSwordLocomotion.looping(this.action));
         if (this.action == ClientSwordLocomotion.Action.START && this.gait != null && elapsed >= this.duration()) {
            shown = this.gait.loop;
            local = ClientSwordLocomotion.clock(shown, elapsed - this.duration(), true);
         } else if (this.action == ClientSwordLocomotion.Action.JUMP_START && elapsed >= this.duration()) {
            shown = this.jump.air(this.combat);
            local = ClientSwordLocomotion.clock(shown, elapsed - this.duration(), true);
         }

         return new ClientSwordLocomotion.Clock(shown, local);
      }

      private ClientSwordLocomotion.Frame frame(double at) {
         if (this.cacheValid && at == this.cachedAt && this.cached != null) {
            return this.cached;
         } else {
            ClientSwordLocomotion.Clock source = this.sourceClock(at);
            String shown = source.clip();
            double local = source.seconds();
            float heading = this.facing(at);
            float yaw = heading;
            ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(shown, local, ClientSwordLocomotion.looping(this.action) || !shown.equals(this.clip));
            if (this.nativeTurn != 0 && shown.equals(this.clip)) {
               float progress = (float)Math.clamp(this.age(at) / this.duration(), 0.0, 1.0);
               float reference = Mth.lerp(progress, this.turnStartFace, this.turnEndFace);
               yaw = heading + Mth.wrapDegrees(reference - this.headYaw(pose));
            }

            if (this.outgoing != null) {
               float t = (float)Math.clamp((at - this.outgoing.start) / this.outgoing.duration, 0.0, 1.0);
               if (t < 1.0F) {
                  pose = ComboOneMotion.blend(this.outgoing.sample(at, yaw, heading), pose, ClientSwordLocomotion.smooth(t));
               }
            }

            if (this.exit != null && this.exit.gait >= 0 && !StrikeExitBlend.done(this.exit.gait, at - this.exit.start)) {
               pose = StrikeExitBlend.sample(this.exit.sample(at, yaw, heading), pose, this.exit.gait, Math.max(0.0, at - this.exit.start), this.exit.arcs);
            }

            this.cachedAt = at;
            this.cacheValid = true;
            return this.cached = new ClientSwordLocomotion.Frame(shown, local, yaw, pose);
         }
      }

      private void play(String id, ClientSwordLocomotion.Action next, float yaw, double local, int blendTicks) {
         if (blendTicks > 0) {
            ClientSwordLocomotion.Frame old = this.frame(this.tick);
            boolean continueOld = this.outgoing == null && this.nativeTurn == 0;
            this.outgoing = new ClientSwordLocomotion.Outgoing(
               old.pose(),
               old.bodyYaw(),
               this.facing(this.tick),
               continueOld ? old.clipId() : null,
               old.seconds(),
               ClientSwordLocomotion.looping(this.action) || !old.clipId().equals(this.clip),
               this.tick,
               blendTicks
            );
         } else {
            this.outgoing = null;
         }

         this.exit = null;
         this.clip = id;
         this.action = next;
         this.yaw0 = this.yaw1 = yaw;
         this.start = next == ClientSwordLocomotion.Action.IDLE ? this.idleEpoch : this.tick - local * 20.0;
         this.nativeTurn = 0;
         this.cacheValid = false;
      }

      private void turn(String id, ClientSwordLocomotion.Action next, int degrees, @Nullable ClientSwordLocomotion.Gait into) {
         this.play(id, next, this.facing(this.tick), 0.0, 4);
         this.nativeTurn = degrees;
         this.turnStartFace = this.headYaw(ComboOneMotion.sampleLocomotion(id, 0.0));
         String endpoint = into == null ? this.idle(this.combat) : into.loop;
         this.turnEndFace = this.headYaw(ComboOneMotion.sampleLocomotion(endpoint, 0.0));
      }

      private void steer(float target, float velocity) {
         float error = target - this.yaw0;
         float desired = Math.clamp(error * 0.6F, -27.0F, 27.0F);
         float step = Math.clamp(desired, velocity - 14.0F, velocity + 14.0F);
         if (step * error < 0.0F) {
            step = 0.0F;
         }

         this.yaw1 = this.yaw0 + Math.copySign(Math.min(Math.abs(error), Math.abs(step)), error);
      }

      private void update(LivingEntity player, long now) {
         float velocity = this.stopFraction < 1.0F ? 0.0F : this.yaw1 - this.yaw0;
         float formerStart = this.yaw0;
         this.yaw0 = this.yaw1 = this.facing(this.tick + 1.0);
         this.stopFraction = 1.0F;
         this.tick = now;
         this.cacheValid = false;
         if (this.outgoing != null && this.tick - this.outgoing.start >= this.outgoing.duration) {
            this.outgoing = null;
         }

         CloverUnrealSword.Stance stance = ClientSwordLocomotion.stanceOf(player);
         boolean changeStance;
         if (!this.melee && player instanceof Player) {
            changeStance = this.stanceTick != stance.tick() && stance.animate();
            this.stanceTick = stance.tick();
            this.combat = stance.combat();
         } else {
            boolean nextCombat = now < this.combatUntil || (this.melee ? player instanceof Player p && CloverMeleeCombo.bookBattle(p) : stance.combat());
            changeStance = this.combat != nextCombat;
            if (changeStance) {
               this.stanceTick = now;
            }

            this.combat = nextCombat;
         }

         float look = player.getYRot();
         float lookStep = Mth.wrapDegrees(look - this.previousLook);
         float aimedBody = ClientSwordLocomotion.aimedBody(player, look);
         this.previousLook = look;
         this.steering = 0.6F * this.steering + 0.4F * Math.clamp(lookStep, -18.0F, 18.0F);
         double dx = player.getX() - player.xo;
         double dz = player.getZ() - player.zo;
         double speed = Math.hypot(dx, dz);
         float angle = Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-dx, dz)) - look);
         double minSpeed = player.isUsingItem() && player.isCrouching() ? 0.007 : 0.014;
         boolean displacement = speed > minSpeed && speed < 1.5;
         boolean walking = displacement;
         if (displacement && player instanceof LocalPlayer local) {
            Input keys = local.input.keyPresses;
            walking = keys.forward() != keys.backward() || keys.left() != keys.right();
         }

         SwordJumpMotion.Cue air = this.jump
            .update(player, this.tick, player.onGround() || ClientSwordLocomotion.standsOnBlock(player), this.combat, angle, speed, walking);
         if (air != null) {
            if (!this.clip.equals(air.clip())
               || air.stage() == SwordJumpMotion.Stage.APPROACH && this.action != ClientSwordLocomotion.Action.JUMP_APPROACH
               || air.stage() == SwordJumpMotion.Stage.LAND && this.action != ClientSwordLocomotion.Action.JUMP_LAND) {
               ClientSwordLocomotion.Action next = switch (air.stage()) {
                  case START -> ClientSwordLocomotion.Action.JUMP_START;
                  case AIR -> ClientSwordLocomotion.Action.JUMP_AIR;
                  case APPROACH -> ClientSwordLocomotion.Action.JUMP_APPROACH;
                  case LAND -> ClientSwordLocomotion.Action.JUMP_LAND;
               };
               boolean natural = this.action == ClientSwordLocomotion.Action.JUMP_START
                  && next == ClientSwordLocomotion.Action.JUMP_AIR
                  && this.ended(this.tick);
               if (next == ClientSwordLocomotion.Action.JUMP_START
                  || next == ClientSwordLocomotion.Action.JUMP_AIR
                     && this.action != ClientSwordLocomotion.Action.JUMP_START
                     && this.action != ClientSwordLocomotion.Action.JUMP_APPROACH) {
                  this.walkingAtTakeoff = this.gait != null
                     && this.gait.speed == ClientSwordLocomotion.Speed.WALK
                     && this.action != ClientSwordLocomotion.Action.STOP;
                  this.settlePaceUntil = Long.MIN_VALUE;
               }

               int blend = natural
                  ? 0
                  : (next != ClientSwordLocomotion.Action.JUMP_APPROACH && this.action != ClientSwordLocomotion.Action.JUMP_APPROACH ? 3 : 1);
               this.play(air.clip(), next, this.facing(this.tick), air.seconds(), blend);
               if ((next == ClientSwordLocomotion.Action.JUMP_START || next == ClientSwordLocomotion.Action.JUMP_AIR)
                  && this.drawnGuard != null
                  && this.tick - this.drawnAt <= 2.0) {
                  this.outgoing = new ClientSwordLocomotion.Outgoing(
                     this.drawnGuard.pose(), this.drawnGuard.bodyYaw(), this.facing(this.tick), null, 0.0, false, this.tick, 3
                  );
               }

               this.gait = null;
               this.sector = -1;
               this.sprintAimed = this.pendingPivot = false;
            }

            this.steer(this.yaw0 + Mth.wrapDegrees(aimedBody - this.yaw0), velocity);
         } else {
            this.slowTicks = displacement ? 0 : Math.min(this.slowTicks + 1, 3);
            boolean continuing = (
                  this.action == ClientSwordLocomotion.Action.START
                     || this.action == ClientSwordLocomotion.Action.LOOP
                     || this.action == ClientSwordLocomotion.Action.FAST_TURN
                     || this.action == ClientSwordLocomotion.Action.MOVING_STANCE
               )
               && speed < 1.5
               && this.slowTicks < 3;
            boolean moving = displacement || continuing || this.movingAttackExit && player instanceof LocalPlayer && !player.horizontalCollision;
            if (!displacement) {
               angle = this.lastMotionAngle;
            }

            if (player instanceof LocalPlayer local) {
               Input keys = local.input.keyPresses;
               int forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
               int right = (keys.right() ? 1 : 0) - (keys.left() ? 1 : 0);
               moving = moving && (forward != 0 || right != 0);
               if (moving) {
                  angle = (float)Math.toDegrees(Math.atan2(right, forward));
               }
            } else if (!this.melee && player instanceof Player braking && CloverSwordBrake.startTick(braking) >= 0L) {
               long brakeTick = CloverSwordBrake.startTick(braking);
               moving = false;
               if (this.observedBrake != brakeTick && this.tick - brakeTick < 24L) {
                  this.observedBrake = brakeTick;
                  this.gait = ClientSwordLocomotion.GAITS[this.combat ? 1 : 0][ClientSwordLocomotion.Speed.FAST.ordinal()][0];
                  this.play(this.gait.stop, ClientSwordLocomotion.Action.STOP, this.facing(this.tick), Math.max(0L, this.tick - brakeTick) / 20.0, 4);
               }
            } else if (player.isSprinting()
               && this.gait != null
               && this.gait.speed == ClientSwordLocomotion.Speed.FAST
               && (this.action == ClientSwordLocomotion.Action.FAST_TURN || Math.abs(Mth.wrapDegrees(look - this.facing(this.tick))) >= 125.0F)) {
               angle = 0.0F;
            }

            float var36;
            if (moving && player.isSprinting() && Math.abs(angle) <= 55.0F) {
               float input = ClientSwordLocomotion.aimedBody(player, look + angle);
               if (!this.sprintAimed || Math.abs(Mth.wrapDegrees(input - this.sprintInput)) >= 0.001F) {
                  boolean recent = now - this.drawnAt <= 1.25;
                  float reference = recent ? this.drawnHeading : 0.5F * (formerStart + this.yaw0);
                  if (this.pendingPivot && Math.abs(Mth.wrapDegrees(this.pendingInput - input)) < 0.001F) {
                     this.sprintTarget = this.pendingTarget;
                  } else {
                     this.sprintTarget = reference + Mth.wrapDegrees(input - reference);
                  }

                  float arc = this.sprintTarget - reference;
                  if (recent && this.nativeTurn != 0 && arc * velocity < 0.0F && Math.abs(arc) >= 62.0F) {
                     this.yaw0 = this.yaw1 = reference;
                     velocity = 0.0F;
                  }

                  this.sprintInput = input;
                  this.sprintAimed = true;
               }

               var36 = this.sprintTarget;
            } else {
               var36 = this.yaw0 + Mth.wrapDegrees(aimedBody - this.yaw0);
               this.sprintAimed = false;
            }

            this.pendingPivot = false;
            if (moving) {
               this.lastMotionAngle = angle;
               this.move(var36, Mth.wrapDegrees(look + angle - aimedBody), speed, player.isSprinting(), changeStance);
            } else {
               this.stand(aimedBody, changeStance);
            }

            if (this.tick >= this.steerAfter) {
               this.steer(var36, velocity);
            }
         }
      }

      private void move(float desired, float angle, double speed, boolean sprint, boolean changeStance) {
         this.sector = ClientSwordLocomotion.movementSector(this.sector, angle);
         double runThreshold = this.gait != null && this.gait.speed == ClientSwordLocomotion.Speed.RUN ? 0.235 : 0.265;
         ClientSwordLocomotion.Speed kind = sprint && Math.abs(angle) <= 55.0F
            ? ClientSwordLocomotion.Speed.FAST
            : (!sprint && !(speed > runThreshold) ? ClientSwordLocomotion.Speed.WALK : ClientSwordLocomotion.Speed.RUN);
         if (this.action == ClientSwordLocomotion.Action.JUMP_LAND && this.walkingAtTakeoff) {
            this.settlePaceUntil = this.tick + 3L;
         }

         if (!sprint && this.tick < this.settlePaceUntil) {
            kind = ClientSwordLocomotion.Speed.WALK;
         }

         ClientSwordLocomotion.Gait next = (this.melee ? ClientSwordLocomotion.MeleeGaits.GAITS : ClientSwordLocomotion.GAITS)[this.combat ? 1 : 0][kind.ordinal()][kind
               == ClientSwordLocomotion.Speed.FAST
            ? 0
            : this.sector];
         String suffix = this.combat ? "_combat" : "";
         if (this.action != ClientSwordLocomotion.Action.JUMP_LAND && !this.movingAttackExit) {
            if (!changeStance && (this.action != ClientSwordLocomotion.Action.STANCE || this.ended(this.tick))) {
               if (this.action == ClientSwordLocomotion.Action.MOVING_STANCE && !this.ended(this.tick)) {
                  this.gait = next;
               } else if (this.action != ClientSwordLocomotion.Action.IDLE
                  && this.action != ClientSwordLocomotion.Action.STOP
                  && this.action != ClientSwordLocomotion.Action.STANCE
                  && this.action != ClientSwordLocomotion.Action.TURN
                  && this.gait != null) {
                  if (this.gait.speed == next.speed
                     || this.action != ClientSwordLocomotion.Action.START
                        && this.action != ClientSwordLocomotion.Action.LOOP
                        && this.action != ClientSwordLocomotion.Action.FAST_TURN) {
                     float delta = desired - this.facing(this.tick);
                     if (this.nativeTurn != 0 && !this.ended(this.tick)) {
                        if (this.age(this.tick) >= 0.1
                           && Math.abs(delta) >= 62.0F
                           && ClientSwordLocomotion.sign(delta) != ClientSwordLocomotion.sign((float)this.nativeTurn)) {
                           this.turn(
                              this.id("run_fast" + suffix + (delta < 0.0F ? "_turn_l" : "_turn_r")),
                              ClientSwordLocomotion.Action.FAST_TURN,
                              ClientSwordLocomotion.sign(delta) * 180,
                              next
                           );
                        }
                     } else if (next.speed != ClientSwordLocomotion.Speed.FAST
                        || !(Math.abs(delta) >= 125.0F)
                        || this.action != ClientSwordLocomotion.Action.LOOP && this.action != ClientSwordLocomotion.Action.START) {
                        if (this.action != ClientSwordLocomotion.Action.START || this.ended(this.tick) || this.gait != next) {
                           String id = next.loop;
                           if (kind == ClientSwordLocomotion.Speed.FAST) {
                              float lean = Math.abs(angle) > 20.0F ? angle / 5.0F : this.steering;
                              float threshold = this.clip.contains("_lean_") ? 1.4F : 3.0F;
                              if (Math.abs(lean) >= threshold) {
                                 id = this.id("run_fast" + suffix + (lean < 0.0F ? "_lean_l_loop" : "_lean_r_loop"));
                              }
                           }

                           if (!this.clip.equals(id)) {
                              boolean finished = this.action != ClientSwordLocomotion.Action.LOOP && this.ended(this.tick);
                              double phase = this.action == ClientSwordLocomotion.Action.LOOP
                                 ? ClientSwordLocomotion.clock(this.clip, this.age(this.tick), true) / this.duration()
                                 : 0.0;
                              double local = finished ? Math.max(0.0, this.age(this.tick) - this.duration()) : phase * ComboOneMotion.locomotionDuration(id);
                              boolean exact = finished && this.action == ClientSwordLocomotion.Action.START && this.gait == next && id.equals(next.loop);
                              this.play(id, ClientSwordLocomotion.Action.LOOP, this.facing(this.tick), local, exact ? 0 : 4);
                           }

                           this.gait = next;
                        }
                     } else {
                        this.turn(
                           this.id("run_fast" + suffix + (delta < 0.0F ? "_turn_l" : "_turn_r")),
                           ClientSwordLocomotion.Action.FAST_TURN,
                           ClientSwordLocomotion.sign(delta) * 180,
                           next
                        );
                        this.gait = next;
                     }
                  } else {
                     if (next.speed == ClientSwordLocomotion.Speed.FAST) {
                        this.beginMovement(next, desired, suffix);
                     } else {
                        double phase = this.action == ClientSwordLocomotion.Action.LOOP
                           ? ClientSwordLocomotion.clock(this.clip, this.age(this.tick), true) / this.duration()
                           : 0.0;
                        this.play(next.loop, ClientSwordLocomotion.Action.LOOP, this.facing(this.tick), phase * ComboOneMotion.locomotionDuration(next.loop), 5);
                        this.gait = next;
                     }
                  }
               } else {
                  this.beginMovement(next, desired, suffix);
               }
            } else if (this.melee) {
               if (!this.clip.equals(next.loop)) {
                  double entry = ClientSwordLocomotion.landingStride(this.frame(this.tick).pose(), next.loop);
                  this.play(next.loop, ClientSwordLocomotion.Action.LOOP, this.facing(this.tick), entry, 4);
               }

               this.gait = next;
            } else {
               String family = kind == ClientSwordLocomotion.Speed.WALK ? "walk" : "run";
               String idx = "ue_great_sword_s2_" + (this.combat ? family + "_to_" + family + "_combat" : family + "_combat_to_" + family);
               this.play(idx, ClientSwordLocomotion.Action.MOVING_STANCE, this.facing(this.tick), this.stanceEntry(idx, changeStance), 4);
               this.gait = next;
            }
         } else {
            this.movingAttackExit = false;
            double local = ClientSwordLocomotion.landingStride(this.frame(this.tick).pose(), next.loop);
            ClientSwordLocomotion.StrikeExit leaving = this.exit;
            this.play(next.loop, ClientSwordLocomotion.Action.LOOP, this.facing(this.tick), local, leaving == null ? 3 : 0);
            if (leaving != null) {
               this.exit = new ClientSwordLocomotion.StrikeExit(leaving.live, leaving.last, leaving.start, kind.ordinal());
            }

            this.gait = next;
         }
      }

      private void beginMovement(ClientSwordLocomotion.Gait next, float desired, String suffix) {
         float current = this.facing(this.tick);
         float delta = desired - current;
         if (next.speed == ClientSwordLocomotion.Speed.FAST && Math.abs(delta) >= 55.0F) {
            int nominal = Math.abs(delta) >= 135.0F ? 180 : 90;
            String rotated = this.id("run_start_fast" + suffix + (nominal == 180 ? "_b" : "") + (delta < 0.0F ? "_l" : "_r"));
            this.turn(rotated, ClientSwordLocomotion.Action.START, ClientSwordLocomotion.sign(delta) * nominal, next);
         } else {
            this.play(next.start, ClientSwordLocomotion.Action.START, current, 0.0, 4);
         }

         this.gait = next;
      }

      private double stanceEntry(String next, boolean changed) {
         if (this.action != ClientSwordLocomotion.Action.STANCE && this.action != ClientSwordLocomotion.Action.MOVING_STANCE) {
            return Math.max(0L, this.tick - this.stanceTick) / 20.0;
         } else {
            double progress = Math.clamp(this.age(this.tick) / this.duration(), 0.0, 1.0);
            return (changed ? 1.0 - progress : progress) * ComboOneMotion.locomotionDuration(next);
         }
      }

      private void stand(float look, boolean changeStance) {
         if (this.tick > this.steerAfter + 1L) {
            this.movingAttackExit = false;
         }

         if (!changeStance && (this.action != ClientSwordLocomotion.Action.MOVING_STANCE || this.ended(this.tick))) {
            if (this.action != ClientSwordLocomotion.Action.STANCE || this.ended(this.tick)) {
               if (this.gait != null && this.action != ClientSwordLocomotion.Action.STOP) {
                  this.play(this.gait.stop, ClientSwordLocomotion.Action.STOP, this.facing(this.tick), 0.0, 5);
               } else {
                  if (this.action == ClientSwordLocomotion.Action.TURN) {
                     if (!this.ended(this.tick)) {
                        float delta = Mth.wrapDegrees(look - this.facing(this.tick));
                        if (this.age(this.tick) >= 0.1
                              && Math.abs(delta) >= 46.0F
                              && ClientSwordLocomotion.sign(delta) != ClientSwordLocomotion.sign((float)this.nativeTurn)
                           || Math.abs(this.nativeTurn) == 90 && this.age(this.tick) < 0.3 && Math.abs(delta) >= 135.0F) {
                           this.stationaryTurn(look);
                        }

                        return;
                     }

                     if (Math.abs(Mth.wrapDegrees(look - this.facing(this.tick))) >= 54.0F) {
                        this.stationaryTurn(look);
                        return;
                     }

                     this.play(
                        this.idle(this.combat),
                        ClientSwordLocomotion.Action.IDLE,
                        this.facing(this.tick),
                        Math.max(0.0, this.age(this.tick) - this.duration()),
                        3
                     );
                  } else if (this.action == ClientSwordLocomotion.Action.STOP && !this.ended(this.tick)) {
                     if (this.age(this.tick) < 0.3) {
                        return;
                     }
                  } else if (this.action != ClientSwordLocomotion.Action.IDLE || !this.clip.equals(this.idle(this.combat))) {
                     this.play(
                        this.idle(this.combat),
                        ClientSwordLocomotion.Action.IDLE,
                        this.facing(this.tick),
                        Math.max(0.0, this.age(this.tick) - this.duration()),
                        3
                     );
                     this.gait = null;
                  }

                  float delta = Mth.wrapDegrees(look - this.facing(this.tick));
                  if (Math.abs(delta) >= 54.0F) {
                     this.stationaryTurn(look);
                  }
               }
            }
         } else {
            String id = this.id(this.combat ? "idle_to_idle_combat" : "idle_combat_to_idle");
            this.play(id, ClientSwordLocomotion.Action.STANCE, this.facing(this.tick), this.stanceEntry(id, changeStance), 4);
            this.gait = null;
         }
      }

      private void stationaryTurn(float look) {
         float delta = Mth.wrapDegrees(look - this.facing(this.tick));
         int nominal = Math.abs(delta) >= 135.0F ? 180 : 90;
         String id = this.id((this.combat ? "turn_combat_" : "turn_") + nominal + (delta < 0.0F ? "_l" : "_r"));
         this.turn(id, ClientSwordLocomotion.Action.TURN, ClientSwordLocomotion.sign(delta) * nominal, null);
         this.gait = null;
      }
   }

   private record StrikeExit(DoubleFunction<ComboOneMotion.Pose> live, ComboOneMotion.Pose last, long start, int gait, ComboOneMotion.Arcs arcs) {
      StrikeExit(DoubleFunction<ComboOneMotion.Pose> live, ComboOneMotion.Pose last, long start, int gait) {
         this(live, last, start, gait, ComboOneMotion.arcMemory());
      }

      private ComboOneMotion.Pose sample(double at, float intoYaw, float heading) {
         ComboOneMotion.Pose pose = this.live.apply(at);
         return ComboOneMotion.rebaseYaw(pose == null ? this.last : pose, Mth.wrapDegrees(heading - intoYaw));
      }
   }

   private record TakeEntry(String key, double at, @Nullable ComboOneMotion.Windup blend) {
   }
}
