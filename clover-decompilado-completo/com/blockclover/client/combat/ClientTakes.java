package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.anim.CloverHeathPose;
import com.blockclover.client.magic.anim.CloverMarsPose;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.combat.BanditSpellMotion;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterPoseRules;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.magic.CloverYunoPose;
import com.blockclover.magic.CloverYunoShowerStride;
import com.blockclover.magic.motion.BanditStepMotion;
import com.blockclover.magic.motion.LotusLeafMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.registry.CloverAttachments;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ClientTakes {
   static final String CLIP = "move:";
   private static final String[] WIND_DIRECTIONS = new String[]{"f_0", "f_r_45", "f_r_90", "b_r_45", "b_180", "b_l_45", "f_l_90", "f_l_45"};

   private ClientTakes() {
   }

   @Nullable
   public static CloverUnrealMove.Sample windSample(CloverCastRigCore rig, String move, double tick, ClientModes.Mode mode, long castStart, double now) {
      boolean dismiss = "yuno_spirit_dive".equals(move);
      if (dismiss ? !Double.isNaN(mode.e(now)) : "yuno_wind_blades_shower".equals(move) && mode.phase(castStart) == ClientModes.Phase.HELD) {
         CloverCastRigCore source = CloverPlayerAnimations.rig("yuno_spirit_dive");
         if (source == null) {
            return null;
         } else {
            long age = (dismiss ? mode.state().endTick() : castStart) - mode.state().startTick();
            return CloverYunoPose.transition(rig.takes(1), tick, (int)rig.end(), source.takes(1), mode.def().mode(), age, dismiss);
         }
      } else {
         return null;
      }
   }

   public static ComboOneMotion.Pose coughOverlay(ComboOneMotion.Pose base, LivingEntity entity, double now) {
      LotusLeafMotion.HumanoidCoughSample sample = ClientLotusEffects.humanoidCoughPose(entity, now);
      if (sample.weight() <= 1.0E-4) {
         return base;
      } else if (CloverUnrealMove.class.getResourceAsStream("/assets/blockclover/animations/unreal/ue_npc_sneeze.json") == null) {
         return base;
      } else {
         ComboOneMotion.Pose sneeze = ComboOneMotion.take(CloverUnrealMove.fighterPose("ue_npc_sneeze", sample.takeSeconds()), false);
         float w = (float)Math.clamp(sample.weight(), 0.0, 1.0);
         ComboOneMotion.Pose out = ComboOneMotion.writable();
         out.setBlend(base, base, 0.0F);
         int headIdx = CloverUnrealMove.BONES.indexOf("bipedHead");
         if (ClientLotusEffects.coughHeadOnly(entity, now)) {
            out.boneRotation(headIdx).set(base.boneRotation(headIdx)).slerp(sneeze.boneRotation(headIdx), w);
            return out;
         } else {
            float[] heights = ComboOneMotion.spineHeights();
            int chest = heights.length - 2;
            int bodyIdx = CloverUnrealMove.BONES.indexOf("bipedBody");
            int rightArm = CloverUnrealMove.BONES.indexOf("bipedRightArm");
            int leftArm = CloverUnrealMove.BONES.indexOf("bipedLeftArm");

            for (int i = 1; i < heights.length; i++) {
               float sw = i <= chest ? w * ((float)i / chest) : w;
               out.spineRotation(i).set(base.spineRotation(i)).slerp(sneeze.spineRotation(i), sw);
               Vector3f disp = base.spineOffset(i).sub(base.spineOffset(i - 1), new Vector3f());
               base.spineRotation(i - 1).transformInverse(disp);
               out.spineRotation(i - 1).transform(disp);
               out.spineOffset(i).set(out.spineOffset(i - 1)).add(disp);
            }

            out.boneRotation(bodyIdx).set(out.spineRotation(chest));
            out.boneOffset(bodyIdx).set(out.spineOffset(chest + 1)).sub(0.0F, 24.0F, 0.0F);
            out.boneOffset(headIdx).set(out.boneOffset(bodyIdx));

            for (int joint : new int[]{headIdx, rightArm, leftArm}) {
               out.boneRotation(joint).set(base.boneRotation(joint)).slerp(sneeze.boneRotation(joint), w);
               if (joint != headIdx) {
                  float x = joint == rightArm ? 5.0F : -5.0F;
                  int hi = 1;

                  while (hi < heights.length - 1 && heights[hi] < 22.0F) {
                     hi++;
                  }

                  int lo = hi - 1;
                  Vector3f lower = new Vector3f(x, 22.0F - heights[lo], 0.0F).rotate(out.spineRotation(lo)).add(out.spineOffset(lo));
                  Vector3f upper = new Vector3f(x, 22.0F - heights[hi], 0.0F).rotate(out.spineRotation(hi)).add(out.spineOffset(hi));
                  lower.lerp(upper, (22.0F - heights[lo]) / (heights[hi] - heights[lo]));
                  out.boneOffset(joint).set(lower).sub(x, 22.0F, 0.0F);
                  out.boneRotation(joint + 1).set(base.boneRotation(joint + 1)).slerp(sneeze.boneRotation(joint + 1), w);
               }
            }

            return out;
         }
      }
   }

   @Nullable
   public static ClientTakes.Play of(LivingEntity entity, double at) {
      ClientTakes.Play cast = cast(entity, at);
      return cast != null ? cast : mode(entity, at);
   }

   @Nullable
   static ClientTakes.Play cast(LivingEntity entity, double at) {
      if (entity.isAlive() && !entity.isSpectator()) {
         CastStartPayload cast = ClientCasts.active(entity.getId(), (long)Math.floor(at));
         CloverLotusStatus status = CloverLotusStatus.of(entity);
         boolean bound = status.bindUntil() > at;
         if (bound || status.riding() && (cast == null || !"lotus_bustling_lazy_vehicle".equals(cast.moveId()))) {
            String move = bound ? "lotus_smoke_binding_cross_prison" : "lotus_bustling_lazy_vehicle";
            CloverLotusEventPayload event = ClientLotusEffects.forTarget(entity.getId(), bound ? "bind" : "board");
            CloverActiveCasts.Cast source = event == null ? null : CloverActiveCasts.get(event.casterId(), event.start(), move);
            float yaw = source == null ? entity.yBodyRot : source.yaw();
            Entity captor = bound && event != null ? entity.level().getEntity(event.casterId()) : null;
            if (captor != null && captor.position().subtract(entity.position()).horizontalDistanceSqr() > 1.0E-8) {
               yaw = (float)Math.toDegrees(Math.atan2(entity.getX() - captor.getX(), captor.getZ() - entity.getZ()));
            }

            double age = Math.max(0.0, event == null ? 8.0 : at - event.tick());
            double seatAge = event == null ? 0.0 : at - event.start() + event.value() * 3;
            CloverCastRigCore poseRig = CloverPlayerAnimations.rig(move);
            if (poseRig != null) {
               return new ClientTakes.Play(
                  move + ":target@" + (event == null ? 0L : event.start()), move, bound ? age : 62.0 + seatAge % 12.0, yaw, poseRig, null, bound
               );
            }
         }

         if (cast == null) {
            return ClientHiltWindup.pending(entity, at);
         } else {
            CloverCastRigCore rig = CloverPlayerAnimations.rig(cast);
            if (rig != null && rig.hasTakes() && entity.isAlive() && !entity.isSpectator() && !finished(entity, cast, rig, at)) {
               double tick = ClientCasts.poseTick(cast, Math.max(0.0, at - cast.startTick()));
               return authoredCast(entity, at, cast, rig, tick);
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   static ClientSwordLocomotion.Frame recoverySleeves(
      LivingEntity entity, double at, CastStartPayload cast, CloverCastRigCore rig, ClientSwordLocomotion.Frame gait
   ) {
      double tick = ClientCasts.poseTick(cast, at - cast.startTick());
      if (rig.hasTakes()
         && !rig.firstPersonArm()
         && rig.sword() == null
         && !(tick < 0.0)
         && !(tick >= Math.min(rig.end(), rig.takes(CloverSwordAbility.side(cast.seed())).end()))) {
         ClientTakes.Play play = authoredCast(entity, at, cast, rig, tick);
         return play == null ? gait : play.frame(entity, at);
      } else {
         return gait;
      }
   }

   private static ClientTakes.Play authoredCast(LivingEntity entity, double at, CastStartPayload cast, CloverCastRigCore rig, double tick) {
      CloverSwordAbility sword = rig.sword();
      double turn = sword == null ? 0.0 : sword.bodyYaw(tick, CloverSwordAbility.side(cast.seed()));
      if (CloverLotusKit.isPage(cast.moveId())) {
         for (CloverLotusEventPayload event : ClientLotusEffects.events(cast.entityId(), cast.startTick())) {
            boolean exit = event.event().equals("endField")
               || event.event().equals("free")
               || event.event().equals("reveal") && event.targetId() == cast.entityId()
               || event.event().equals("releaseCart");
            if (exit) {
               tick = rig.beatForExit(event.event().equals("releaseCart")) + at - event.tick();
            }
         }

         if (tick > rig.end()) {
            return null;
         }
      }

      float yaw = cast.yaw() - (float)Math.toDegrees(turn);
      if ("yuno_wind_blades_shower".equals(cast.moveId())) {
         yaw = ClientCasts.showerFacing(entity, cast, at, rig.end());
      }

      if ("heath_ice_block".equals(cast.moveId())) {
         Vec3 origin = entity.getPosition((float)(at - Math.floor(at)));

         for (CloverHeathEventPayload eventx : ClientHeathEffects.events(cast.entityId(), cast.startTick())) {
            if (eventx.event().equals("release")) {
               origin = eventx.origin();
            }
         }

         Vec3 aim = cast.aim().subtract(origin);
         if (aim.horizontalDistanceSqr() > 1.0E-8) {
            yaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
         }
      }

      ClientTakes.Play play = new ClientTakes.Play(cast.moveId() + "@" + cast.startTick(), cast.moveId(), tick, yaw, rig, cast, false);
      return "asta_hilt_check".equals(cast.moveId()) ? ClientHiltWindup.confirmed(entity, play, at) : play;
   }

   static boolean casting(LivingEntity entity, double at) {
      CastStartPayload cast = ClientCasts.active(entity.getId(), (long)Math.floor(at));
      if (cast == null) {
         return false;
      } else {
         CloverCastRigCore rig = CloverPlayerAnimations.rig(cast);
         return rig != null && !finished(entity, cast, rig, at);
      }
   }

   private static boolean finished(LivingEntity entity, CastStartPayload cast, CloverCastRigCore rig, double at) {
      if (entity instanceof AbstractClientPlayer) {
         return CloverPlayerAnimations.recovered(entity, cast, at);
      } else if (CloverHeathKit.isPage(cast.moveId())) {
         return CloverHeathPose.finished(entity, cast, at - cast.startTick(), rig.takes(1).end());
      } else {
         double age = ClientCasts.poseTick(cast, at - cast.startTick());
         CloverGrimoires.Move move = CloverGrimoires.move(cast.moveId());
         double bodyEnd = move == null
            ? rig.end()
            : FighterPoseRules.castBodyEndTick(cast.moveId(), move.launchTick(), move.impactTick(), move.endTick(), rig.end());
         return age >= bodyEnd;
      }
   }

   @Nullable
   static ClientTakes.Play mode(LivingEntity entity, double at) {
      ClientModes.Mode mode = ClientModes.get(entity.getId(), at);
      CloverCastRigCore rig = mode == null ? null : CloverPlayerAnimations.rig(mode.state().moveId());
      if (rig != null
         && rig.hasTakes()
         && !casting(entity, at)
         && ClientCombos.current(entity.getId(), at) == null
         && entity.isAlive()
         && !entity.isSpectator()
         && !entity.isPassenger()
         && !entity.isSleeping()
         && !entity.isFallFlying()
         && !entity.isVisuallySwimming()) {
         float partial = (float)(at - Math.floor(at));
         return new ClientTakes.Play(
            mode.key(at), mode.state().moveId(), mode.poseTick(at), Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot), rig, null, false
         );
      } else {
         return null;
      }
   }

   static boolean playing(AbstractClientPlayer player, double at) {
      return of(player, at) != null;
   }

   public record Play(String key, String moveId, double tick, float yaw, CloverCastRigCore rig, @Nullable CastStartPayload cast, boolean captive) {
      private int side() {
         return this.cast == null ? 1 : CloverSwordAbility.side(this.cast.seed());
      }

      public CloverUnrealMove.Pose posed() {
         return this.cast == null
            ? this.rig.takePose(this.tick, new CloverCastRigCore.Situation(6.0, 0.0, null, 0.0, 0.0))
            : CloverCastRig.takePose(this.rig, this.cast, this.tick);
      }

      public CloverUnrealMove.Pose posed(LivingEntity entity, double now) {
         if (BanditSpellMotion.isStep(this.moveId)) {
            boolean lightning = this.moveId.equals("bandit_lightning_step");
            double shift = (lightning ? 6 : 5) * BanditStepMotion.progress(this.tick, lightning);
            double lift = lightning ? 0.0 : 0.3 * Math.sin(Math.PI * Math.clamp((this.tick - 2.0) / 8.0, 0.0, 1.0));
            CloverUnrealMove.Pose pose = this.posed();
            pose.subtractTravel(0.0, lift * 16.0, shift * 16.0);
            return pose;
         } else if (ClientMarsEffects.known(this.moveId) || ClientLuckEffects.known(this.moveId)) {
            CloverUnrealMove.Pose pose = this.posed();
            boolean blitzDash = "luck_lightning_blitz".equals(this.moveId) && this.tick >= 6.0 && this.tick <= 14.0;
            if (!blitzDash) {
               pose.removeAuthoredWalk();
            }

            if (!this.moveId.equals("mars_heavy_armored_titan") && !blitzDash && entity.onGround()) {
               double dx = entity.getX() - entity.xo;
               double dz = entity.getZ() - entity.zo;
               double speed = Math.hypot(dx, dz);
               if (speed >= 0.005) {
                  double a = Math.toRadians(this.yaw);
                  double c = Math.cos(a);
                  double s = Math.sin(a);
                  int dir = Math.floorMod((int)Math.round(Math.atan2(-c * dx - s * dz, -s * dx + c * dz) / (Math.PI / 4)), 8);
                  String gait = "ue_melee_s2_" + (speed > 0.23 ? "run_" : "walk_") + ClientTakes.WIND_DIRECTIONS[dir] + "_loop_ip";
                  pose.walkingLegs(CloverUnrealMove.loopedPose(gait, now / 20.0), Math.min(1.0, speed / 0.09));
               }
            }

            return pose;
         } else if (!CloverYunoPose.articulated(this.moveId)) {
            CloverUnrealMove.Pose posex = this.posed();
            if ("scroll_skyward_gale".equals(this.moveId)) {
               posex.subtractTravel(0.0, this.rig.takes(this.side()).lift(this.tick) * 16.0, 0.0);
            }

            double recoilWeight = this.cast != null && "sekke_mana_blast".equals(this.moveId)
               ? ClientSekkeEffects.recoilBlendWeight(entity.getId(), this.cast.startTick(), this.tick)
               : 0.0;
            if (recoilWeight > 0.0) {
               posex.recoilLegs(CloverUnrealMove.fighterPose("mv_sekke_mana_blast_recoil", Math.max(0.0, this.tick / 20.0)), recoilWeight);
            } else if (!this.captive
               && entity.onGround()
               && !"sekke_shooting_star".equals(this.moveId)
               && !CloverHeathKit.isPage(this.moveId)
               && this.rig.sword() == null
               && (entity instanceof AbstractClientPlayer || !entity.hasData(CloverAttachments.FIGHTER_STANCE))) {
               double dx = entity.getX() - entity.xo;
               double dz = entity.getZ() - entity.zo;
               double speed = Math.hypot(dx, dz);
               if (speed >= 0.025) {
                  double angle = Math.toRadians(this.yaw);
                  double c = Math.cos(angle);
                  double s = Math.sin(angle);
                  int direction = Math.floorMod((int)Math.round(Math.atan2(-c * dx - s * dz, -s * dx + c * dz) / (Math.PI / 4)), 8);
                  String gait = "ue_melee_s2_" + (speed > 0.23 ? "run_" : "walk_") + ClientTakes.WIND_DIRECTIONS[direction] + "_loop_ip";
                  posex.walkingLegs(CloverUnrealMove.loopedPose(gait, now / 20.0), Math.min(1.0, speed / 0.09));
               }
            }

            return posex;
         } else {
            ClientModes.Mode mode = ClientModes.get(entity.getId(), now);
            boolean spirit = mode != null && "yuno_spirit_dive".equals(mode.state().moveId());
            CloverUnrealMove.Sample sample = spirit
               ? ClientTakes.windSample(this.rig, this.moveId, this.tick, mode, this.cast == null ? 0L : this.cast.startTick(), now)
               : null;
            CloverUnrealMove.Pose posexx = this.cast == null
               ? this.rig.takePose(this.tick, new CloverCastRigCore.Situation(6.0, 0.0, null, 0.0, 0.0), sample)
               : CloverCastRig.takePose(this.rig, this.cast, this.tick, sample);
            if ("yuno_swift_white_hawk".equals(this.moveId)) {
               posexx.subtractTravel(0.0, this.rig.takes(this.side()).lift(this.tick) * 16.0, 0.0);
            }

            if (this.cast != null
               && "yuno_wind_blades_shower".equals(this.moveId)
               && entity.onGround()
               && "mv_yuno_wind_blades_shower_007".equals(this.rig.takes(this.side()).spec().clips().getFirst().id())) {
               CloverYunoShowerStride.Stage stage = ClientCasts.showerSteps(entity, this.cast, now);
               if (stage != null) {
                  CloverUnrealMove.Timeline timeline = this.rig.takes(this.side());
                  CloverYunoShowerStride.apply(
                     posexx,
                     k -> timeline.pose(k, null, 0.0, spirit ? ClientTakes.windSample(this.rig, this.moveId, k, mode, this.cast.startTick(), now) : null),
                     stage,
                     this.tick,
                     spirit ? mode.s(now) : this.tick,
                     sample == null ? 1.0 : sample.weight()
                  );
                  return posexx;
               }
            }

            if (entity.onGround()) {
               double dx = entity.getX() - entity.xo;
               double dz = entity.getZ() - entity.zo;
               double speed = Math.hypot(dx, dz);
               if (speed >= 0.001 && CloverYunoKit.speed(this.moveId, this.tick) > 0.0) {
                  double angle = Math.toRadians(this.yaw);
                  double c = Math.cos(angle);
                  double s = Math.sin(angle);
                  int direction = Math.floorMod((int)Math.round(Math.atan2(-c * dx - s * dz, -s * dx + c * dz) / (Math.PI / 4)), 8);
                  String gait = "ue_melee_s2_" + (speed > 0.23 ? "run_" : "walk_") + ClientTakes.WIND_DIRECTIONS[direction] + "_loop_ip";
                  double clock = spirit ? mode.s(now) : this.tick;
                  posexx.walkingLegs(CloverUnrealMove.loopedPose(gait, Math.max(0.0, clock) / 20.0), Math.min(1.0, speed / 0.09));
               }
            }

            return posexx;
         }
      }

      public ComboOneMotion.Pose body(LivingEntity entity, double now) {
         CloverUnrealMove.Timeline timeline = this.rig.takes(this.side());
         float travelled = "sekke_shooting_star".equals(this.moveId) ? (float)(16.0 * CloverSekkeKit.page(this.moveId).ride().distance(this.tick, 0)) : 0.0F;
         ComboOneMotion.Pose base = ComboOneMotion.take(this.posed(entity, now), timeline.spec().swordShown(this.tick), travelled);
         if ("mars_harpe".equals(this.moveId)) {
            double pitch = ClientMarsEffects.harpePitch(entity, now, (float)(now - Math.floor(now)));
            base = CloverMarsPose.pitchHarpe(base, pitch, this.tick);
         }

         return this.cast != null && CloverHeathKit.isPage(this.moveId) ? CloverHeathPose.pose(base, entity, this.cast, this.tick, now, timeline) : base;
      }

      ClientSwordLocomotion.Frame frame(LivingEntity entity, double now) {
         if (this.captive) {
            ComboOneMotion.Pose idle = ComboOneMotion.take(CloverUnrealMove.loopedPose("ue_idle_01", this.tick / 20.0), false);
            return new ClientSwordLocomotion.Frame(
               "move:" + this.moveId, this.tick / 20.0, this.yaw, ComboOneMotion.crossBound(idle, (float)Math.clamp((this.tick + 1.0) / 8.0, 0.0, 1.0))
            );
         } else {
            return new ClientSwordLocomotion.Frame("move:" + this.moveId, this.tick / 20.0, this.yaw, this.body(entity, now));
         }
      }
   }
}
