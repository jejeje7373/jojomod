package com.blockclover.client.combat;

import com.blockclover.client.character.PlayerContextPose;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.CrouchStride;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverLocomotion;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPosePlayer;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverYunoShowerStride;
import com.blockclover.network.BookBattlePayload;
import com.blockclover.network.CastStartPayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMeleeLocomotion {
   private static final Map<AbstractClientPlayer, ClientSwordLocomotion.State> STATES = new WeakHashMap<>();
   private static final Map<AbstractClientPlayer, ClientMeleeLocomotion.Crouch> CROUCH = new WeakHashMap<>();
   private static boolean requestedBattle;

   private ClientMeleeLocomotion() {
   }

   private static float crouchWeight(CloverLocomotion.Frame frame) {
      return !frame.clip().equals("crouch_entry") ? 1.0F : (float)(frame.tick() / CloverPlayerAnimations.clip("crouch_entry").length());
   }

   public static float crouchWeight(AbstractClientPlayer player, float partial) {
      CloverLocomotion.Frame frame = CloverPlayerAnimations.crouchMotion(player, partial);
      return frame == null ? 0.0F : crouchWeight(frame);
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(event -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.isPaused()) {
            sample(mc.player, 0.0F, false);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         STATES.clear();
         CROUCH.clear();
         requestedBattle = false;
      });
   }

   public static void bookBattle(boolean active) {
      if (active != requestedBattle && Minecraft.getInstance().getConnection() != null) {
         requestedBattle = active;
         ClientPacketDistributor.sendToServer(new BookBattlePayload(active), new CustomPacketPayload[0]);
      }
   }

   public static boolean eligible(AbstractClientPlayer player) {
      long now = player.level().getGameTime();
      return CloverMeleeCombo.supported(player)
         && !ClientTakes.casting(player, now)
         && ClientModes.get(player.getId(), now) == null
         && ClientCombos.current(player.getId(), now) == null;
   }

   private static ClientSwordLocomotion.State state(AbstractClientPlayer player) {
      return STATES.computeIfAbsent(player, p -> new ClientSwordLocomotion.State(p, p.level().getGameTime(), 0, true));
   }

   static ClientSwordLocomotion.Frame castBase(AbstractClientPlayer player, double at) {
      return state(player).meleeGround(player, at, MeleeComboChain.State.NONE, true);
   }

   @Nullable
   static ClientSwordLocomotion.Clock footsteps(AbstractClientPlayer player, double at) {
      ClientTakes.Play play = ClientTakes.of(player, at);
      if (play != null && !ClientMarsEffects.known(play.moveId()) && !ClientLuckEffects.known(play.moveId())
         || !ClientMarsEffects.guarding(player, at) && !ClientLuckEffects.guarding(player, at)) {
         boolean caster = play != null;
         if (play != null) {
            String id = play.moveId();
            if (play.rig().sword() != null
               || play.captive()
               || "mars_heavy_armored_titan".equals(id)
               || play.cast() == null && !"yuno_spirit_dive".equals(id) && !"mimosa_princess_healing_flower_robe".equals(id)
               || !ClientSwordLocomotion.mobile(player, id, play.tick(), at)) {
               return null;
            }

            if ("yuno_wind_blades_shower".equals(id)) {
               return showerSteps(player, at, play);
            }

            if (play.rig().takes(1).lift(play.tick()) != 0.0) {
               return null;
            }
         } else if (ClientTakes.casting(player, at)) {
            CastStartPayload cast = ClientCasts.active(player.getId(), (long)Math.floor(at));
            CloverCastRigCore rig = cast == null ? null : CloverPlayerAnimations.rig(cast);
            if (rig == null
               || !CloverPlayerAnimations.nativeKeyedCast(player, rig)
               || !ClientSwordLocomotion.mobile(player, cast.moveId(), ClientCasts.poseTick(cast, at - cast.startTick()), at)) {
               return null;
            }

            caster = true;
         } else if (ClientCombos.current(player.getId(), at) != null) {
            return null;
         }

         if (!caster
            || !(player.walkAnimation.speed((float)(at - Math.floor(at))) <= 0.001F)
            || play != null && "lotus_hermits_thick_smoke".equals(play.moveId()) && play.tick() >= 36.0 && play.tick() < 110.0) {
            ClientSwordLocomotion.State walk = state(player);
            MeleeComboChain.State stroke = caster ? MeleeComboChain.State.NONE : ClientMeleeCombo.displayState(player, at);
            if (!caster) {
               ClientSwordLocomotion.fromTake(player, walk);
            }

            walk.meleeGround(player, at, stroke, false);
            return stroke.active(at) ? null : walk.sourceClock(at);
         } else {
            return null;
         }
      } else if (Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) <= 0.015) {
         return null;
      } else {
         String clip = "ue_melee_s2_walk_f_0_loop_ip";
         return new ClientSwordLocomotion.Clock(clip, at / 20.0 % ComboOneMotion.locomotionDuration(clip));
      }
   }

   @Nullable
   private static ClientSwordLocomotion.Clock showerSteps(AbstractClientPlayer player, double at, ClientTakes.Play play) {
      if (play.cast() == null) {
         return null;
      } else {
         CloverYunoShowerStride.Stage stage = ClientCasts.showerSteps(player, play.cast(), at);
         if (stage == null) {
            return null;
         } else {
            ClientModes.Mode mode = ClientModes.get(player.getId(), at);
            boolean spirit = mode != null && "yuno_spirit_dive".equals(mode.state().moveId());
            CloverUnrealMove.Sample sample = spirit ? ClientTakes.windSample(play.rig(), play.moveId(), play.tick(), mode, play.cast().startTick(), at) : null;
            CloverYunoShowerStride.Stride stride = CloverYunoShowerStride.stride(stage, play.tick(), sample == null ? 1.0 : sample.weight());
            if (stride.speed() < 0.001) {
               return null;
            } else {
               double seconds = Math.max(0.0, spirit ? mode.s(at) : play.tick()) / 20.0;
               return stride.spell() > 0.0
                  ? new ClientSwordLocomotion.Clock("mv_yuno_wind_blades_shower_007/terrain_plants", seconds % 0.5)
                  : new ClientSwordLocomotion.Clock(stride.clip(), seconds % ComboOneMotion.locomotionDuration(stride.clip()));
            }
         }
      }
   }

   @Nullable
   public static ClientSwordLocomotion.Frame observedGait(AbstractClientPlayer player, double at) {
      ClientSwordLocomotion.State state = STATES.get(player);
      return state == null ? null : state.drawnAt(at);
   }

   @Nullable
   public static ClientSwordLocomotion.Frame sampleForRender(AbstractClientPlayer player, float partial) {
      return sample(player, partial, true);
   }

   @Nullable
   public static ClientSwordLocomotion.Frame ordinaryFrame(AbstractClientPlayer player, float partial) {
      if (!walkingPosture(player, true)) {
         return ClientClimbPose.apply(player, partial, null);
      } else {
         double at = (double)player.level().getGameTime() + partial;
         ClientSwordLocomotion.State walk = state(player);
         ClientSwordLocomotion.fromTake(player, walk);
         ClientSwordLocomotion.Frame frame = walk.meleeGround(player, at, MeleeComboChain.State.NONE, true);
         if (frame == null) {
            return null;
         } else {
            float head = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
            float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
            ComboOneMotion.Pose pose = frame.pose().aimHead(Mth.wrapDegrees(head - frame.bodyYaw()), pitch, 1.0F, 1.0F);
            ClientSwordLocomotion.Frame result = ClientClimbPose.apply(
               player, partial, crouchFrame(player, partial, new ClientSwordLocomotion.Frame(frame.clipId(), frame.seconds(), frame.bodyYaw(), pose))
            );
            walk.rememberDrawn(at, result);
            return result;
         }
      }
   }

   private static ClientSwordLocomotion.Frame crouchFrame(AbstractClientPlayer player, float partial, ClientSwordLocomotion.Frame gait) {
      CloverLocomotion.Frame motion = CloverPlayerAnimations.crouchMotion(player, partial);
      if (motion == null) {
         CROUCH.remove(player);
         return gait;
      } else {
         double at = (double)player.level().getGameTime() + partial;
         CloverClipCore.BodyClip clip = CloverPlayerAnimations.clip(motion.clip());
         ClientMeleeLocomotion.Crouch sneak = CROUCH.computeIfAbsent(player, ignored -> new ClientMeleeLocomotion.Crouch());
         Map<String, CloverClipCore.BonePose> keyed = sneak.keyed.posed(motion.clip(), clip.sampleTick(motion.tick()), at);
         ComboOneMotion.Pose crouch = PlayerContextPose.fromKeyed(keyed, motion.tick());
         sneak.fit(player, partial, gait.bodyYaw(), motion, crouch);
         float head = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
         float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
         crouch = crouch.aimHead(Mth.wrapDegrees(head - gait.bodyYaw()), pitch, 1.0F, 1.0F);
         float weight = crouchWeight(motion);
         ComboOneMotion.Pose pose = ComboOneMotion.blend(gait.pose(), crouch, weight * weight * (3.0F - 2.0F * weight));
         PlayerContextPose.groundSneak(pose, weight);
         return new ClientSwordLocomotion.Frame("player/" + motion.clip(), motion.tick() / 20.0, gait.bodyYaw(), pose);
      }
   }

   private static boolean walkingPosture(AbstractClientPlayer player) {
      return walkingPosture(player, false);
   }

   private static boolean walkingPosture(AbstractClientPlayer player, boolean climbing) {
      return player.isAlive()
         && !player.isPassenger()
         && !player.isSleeping()
         && !player.getAbilities().flying
         && !player.isInWater()
         && !player.isInLava()
         && !player.isSwimming()
         && !player.isVisuallyCrawling()
         && !player.isFallFlying()
         && (climbing || !player.onClimbable())
         && !player.isAutoSpinAttack();
   }

   @Nullable
   private static ClientSwordLocomotion.Frame sample(AbstractClientPlayer player, float partial, boolean render) {
      if (!eligible(player)) {
         if (!walkingPosture(player) && ClientTakes.of(player, player.level().getGameTime()) == null) {
            STATES.remove(player);
         }

         return null;
      } else {
         double at = (double)player.level().getGameTime() + partial;
         if (ClientLuckEffects.meleeActive(player, at)) {
            return null;
         } else {
            ClientSwordLocomotion.State state = state(player);
            ClientSwordLocomotion.fromTake(player, state);
            ClientSwordLocomotion.Frame frame = state.meleeGround(player, at, ClientMeleeCombo.displayState(player, at), render);
            if (frame != null && CloverMeleeCombo.bookBattle(player)) {
               frame = state.aimHead(player, partial, frame);
            }

            if (frame != null) {
               frame = crouchFrame(player, partial, frame);
            }

            frame = ClientClimbPose.apply(player, partial, frame);
            if (frame != null) {
               state.rememberDrawn(at, frame);
               ClientSwordLocomotion.shown(player, at, frame);
            }

            return frame;
         }
      }
   }

   public static ClientSwordLocomotion.Frame attackFrame(
      AbstractClientPlayer player, float partial, String id, double seconds, float yaw, ComboOneMotion.Pose raw
   ) {
      double at = (double)player.level().getGameTime() + partial;
      return state(player).meleeAttack(player, partial, id, seconds, yaw, raw, ClientMeleeCombo.displayState(player, at));
   }

   @Nullable
   public static ClientSwordLocomotion.Frame lastPose(AbstractClientPlayer player, double at, double maxAgeTicks) {
      ClientSwordLocomotion.State state = STATES.get(player);
      ClientSwordLocomotion.Frame drawn = state == null ? null : state.lastDrawn(at, maxAgeTicks);
      double drawnAt = drawn == null ? Double.NEGATIVE_INFINITY : state.lastDrawnAt();
      ClientSwordLocomotion.Frame seen = ClientSwordLocomotion.recentFrame(player, at, maxAgeTicks, drawnAt);
      return seen != null ? seen : drawn;
   }

   public static void recordExternalAttack(
      AbstractClientPlayer player, double at, float yaw, ComboOneMotion.Pose pose, ClientSwordLocomotion.Frame frame, double exitBlendTicks
   ) {
      state(player).recordExternalAttack(at, yaw, pose, exitBlendTicks);
      ClientSwordLocomotion.shown(player, at, frame);
   }

   private static final class Crouch {
      final CloverPosePlayer keyed = new CloverPosePlayer();
      CrouchStride.Direction previous = CrouchStride.Direction.FORWARD;
      CrouchStride.Direction current = this.previous;
      int observed = Integer.MIN_VALUE;
      double lastStep;

      void fit(AbstractClientPlayer player, float partial, float yaw, CloverLocomotion.Frame motion, ComboOneMotion.Pose pose) {
         boolean walking = motion.clip().equals("crouch_walk");
         if (player.tickCount != this.observed) {
            this.previous = this.current;
            this.current = this.previous.advance(player.getX() - player.xo, player.getZ() - player.zo, Math.toRadians(yaw), walking);
            this.observed = player.tickCount;
         }

         if (walking) {
            this.lastStep = motion.tick();
         }

         if (this.current.weight() > 0.0 || this.previous.weight() > 0.0) {
            CrouchStride.fit(pose, this.lastStep, this.previous.interpolate(this.current, partial), CloverPlayerAnimations.clip("crouch_walk").speed());
         }
      }
   }
}
