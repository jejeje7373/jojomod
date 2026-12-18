package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterPoseRules;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.CloverYunoPose;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class FighterPoses {
   public static final ContextKey<ClientSwordLocomotion.Frame> WALKING = new ContextKey(BlockClover.id("fighter_walking"));
   private static final String MELEE = "ue_melee_s2_";
   private static final String BLOCK_START = "ue_melee_s2_block_start";
   private static final String BLOCK_HIT = "ue_melee_s2_block_hit";
   private static final String BLOCK_END = "ue_melee_s2_block_end";
   private static final String PARRY = "ue_melee_s2_parry_r";
   private static final String DEATH = "ue_melee_s2_hit_death";
   private static final double HANDOVER = 4.0;
   private static final double HOP_TAIL = 6.0;
   private static final double MOVING = 0.1;
   @Nullable
   private static Consumer<FighterPoses.TraceSample> traceListener;
   private static final Map<Integer, FighterPoses.Fighter> FIGHTERS = new HashMap<>();
   private static final Map<Integer, FighterPoses.Shown> SHOWN = new HashMap<>();

   public static void setTraceListener(@Nullable Consumer<FighterPoses.TraceSample> listener) {
      traceListener = listener;
   }

   private FighterPoses() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            FIGHTERS.remove(e.getEntity().getId());
            SHOWN.remove(e.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         FIGHTERS.clear();
         SHOWN.clear();
      });
   }

   @Nullable
   public static FighterPoses.Shown shown(int entityId) {
      return SHOWN.get(entityId);
   }

   public static boolean ownsSword(int entityId) {
      FighterPoses.Fighter f = FIGHTERS.get(entityId);
      return f != null && f.sword;
   }

   static CloverUnrealSword.Stance swordStance(LivingEntity entity) {
      return new CloverUnrealSword.Stance(swordHeld(entity, entity.level().getGameTime()), 0L, false);
   }

   private static boolean swordHeld(LivingEntity entity, double now) {
      ClientModes.Mode mode = ClientModes.get(entity.getId(), now);
      return mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId()) && mode.phase(now) == ClientModes.Phase.HELD;
   }

   public static boolean extract(LivingEntity person, AvatarRenderState state, float partialTick) {
      if (!(person instanceof Player) && person.level() != null) {
         int id = person.getId();
         FighterStance stance = (FighterStance)person.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
         FighterPoses.Fighter f = FIGHTERS.get(id);
         long tick = person.level().getGameTime();
         double now = (double)tick + partialTick;
         CloverPlayerAnimations.PoseFrame keyed = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
         if (stance != null || f != null && person.isDeadOrDying()) {
            if (f == null) {
               FIGHTERS.put(id, f = new FighterPoses.Fighter());
            }

            if (stance == null) {
               stance = FighterStance.IDLE;
            }

            RoadFighterPresentation.extract(state, stance, now);
            ClientModes.Mode mode = ClientModes.get(id, now);
            ClientTakes.Play play = ClientTakes.cast(person, now);
            boolean mantle = mode != null && "knight_light_mantle".equals(mode.state().moveId());
            if (play == null && !mantle && !swordHeld(person, now)) {
               play = ClientTakes.mode(person, now);
            }

            FighterPhase fighterPhase = FighterPhase.of(person);
            boolean oneHand = fighterPhase != null && "one_hand".equals(fighterPhase.stance());
            f.sword = RoadFighterPresentation.fixedGreatsword(stance) && !oneHand
               || swordHeld(person, now)
               || play != null && mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId());
            if (stance.act() != f.act) {
               f.endedAct = f.act;
               f.actEnded = now;
               f.act = stance.act();
            }

            f.actSince = stance.since();
            f.actWay = stance.way();
            if (person.hurtTime > 0 && person.hurtDuration > 0) {
               long hit = tick - (person.hurtDuration - person.hurtTime);
               if (hit > f.hitTick + 2L) {
                  f.hitTick = hit;
                  f.hitClip = f.act == 1 ? "ue_melee_s2_block_hit" : (f.act == 2 ? "ue_melee_s2_parry_r" : hitFrom(person));
               }
            }

            if (f.ground == null || f.groundSword != f.sword) {
               f.ground = new ClientSwordLocomotion.State(person, tick, 0, !f.sword);
               f.legs = new ClientSwordLocomotion.State(person, tick, 0, !f.sword);
               f.groundSword = f.sword;
               FighterPoses.Shown last = SHOWN.get(id);
               if (last != null && FighterPoseRules.canHandoverFrom(last.gameTick(), now, 4.0)) {
                  f.ground.recordExternalAttack(now, last.bodyYaw(), last.pose(), 4.0);
               }
            }

            if (stance.engaged()) {
               f.ground.holdCombat(now + 20.0);
               if (f.legs != null) {
                  f.legs.holdCombat(now + 20.0);
               }
            }

            float bodyYaw = Mth.rotLerp(partialTick, person.yBodyRotO, person.yBodyRot);
            double speed = Math.hypot(person.getX() - person.xo, person.getZ() - person.zo);
            float walkAnim = person.walkAnimation.speed(partialTick);
            float stride = !person.onGround() || !(speed >= 0.02) && !(walkAnim >= 0.06F)
               ? 0.0F
               : Math.clamp((float)Math.max(speed / 0.09, walkAnim * 3.5), 0.0F, 1.0F);
            String clip = null;
            String sourceKey = null;
            double seconds = 0.0;
            float yaw = bodyYaw;
            ComboOneMotion.Pose pose = null;
            boolean blendLegs = false;
            ClientCombos.Run run = ClientCombos.current(id, now);
            CloverComboDef.Native take = run == null ? null : run.step.take();
            CastStartPayload activeCast = ClientCasts.active(id, tick);
            String activeCastKey = activeCast == null ? "" : activeCast.moveId() + "@" + activeCast.startTick();
            boolean punishing = f.act == 4 && now < stance.punishUntil();
            if (activeCast != null && (RoadFighterPresentation.hasOptionTake(stance) || take != null || f.act == 3 || punishing)) {
               f.supersededCast = activeCastKey;
            }

            boolean castSuperseded = FighterPoseRules.castSuperseded(activeCastKey, f.supersededCast);
            CloverCastRigCore activeCastRig = activeCast == null ? null : CloverPlayerAnimations.rig(activeCast);
            boolean castHasTakeRig = activeCastRig != null && activeCastRig.hasTakes();
            boolean keyedCastReleased = false;
            if (activeCast != null) {
               if (castHasTakeRig || activeCastKey.equals(f.releasedKeyedCast)) {
                  keyedCastReleased = true;
               } else if (castReleased(activeCast, now)) {
                  f.releasedKeyedCast = activeCastKey;
                  keyedCastReleased = true;
               }
            }

            RoadFighterPresentation.Frame optionTake = RoadFighterPresentation.frame(stance, now);
            if (optionTake != null && !activeCastKey.isEmpty()) {
               f.supersededCast = activeCastKey;
               castSuperseded = true;
            }

            boolean playAllowed = play != null && (play.cast() == null || !castSuperseded);
            boolean usedPlay = false;
            if (person.isDeadOrDying()) {
               clip = f.sword ? "ue_great_sword_s2_hit_combat_death" : "ue_melee_s2_hit_death";
               seconds = Math.min((person.deathTime + partialTick) / 20.0, CloverUnrealMove.takeSeconds(clip));
               if (f.sword) {
                  pose = ComboOneMotion.sampleFighterTake(clip, seconds);
               }

               sourceKey = "death";
               state.deathTime = 0.0F;
            } else if (punishing) {
               clip = "ue_great_sword_s2_hit_combat_large_f";
               seconds = FighterPoseRules.punishPoseSeconds(now, stance.since(), stance.punishUntil());
               pose = ComboOneMotion.sampleFighterTake(clip, seconds);
               sourceKey = "punish@" + stance.since();
               f.lastAbilityTick = tick;
            } else if (optionTake != null) {
               clip = optionTake.clip();
               seconds = optionTake.seconds();
               pose = optionTake.pose();
               sourceKey = stance.option() + "@" + stance.optionSince();
               blendLegs = stride > 0.08F && !clip.contains("hover");
               f.lastAbilityTick = tick;
            } else if (take != null) {
               yaw = run.start.yaw();
               double local = run.local(now);
               int lastHit = run.step.hits().length == 0 ? 0 : run.step.hits()[run.step.hits().length - 1];
               sourceKey = run.key + "#" + run.start.step();
               if (take.sword() && take.strike() < ComboOneChain.COUNT) {
                  FighterPoses.Run before = previous(id, run);
                  ComboOneChain.Phase phase = before == null
                     ? ComboOneChain.phaseAt(take.strike(), local / 20.0)
                     : ComboOneChain.phaseAt(take.strike(), local / 20.0, before.strike, before.cut);
                  pose = ComboOneMotion.sampleInPlace(phase);
                  clip = "ue_great_sword_s2_combo_attack_01_all";
                  seconds = phase.sourceSeconds();
                  sourceKey = run.key;
                  ComboOneTrailRenderer.extract(state, chainStart(run), run.start.startTick(), take.strike() + 1, now);
               } else if (take.sword()) {
                  clip = "ue_great_sword_s2_run_attack_02";
                  seconds = Math.min(local / 20.0, GreatswordTravel.duration(clip));
               } else {
                  clip = take.clip();
                  seconds = Math.min((take.sourceStart() + local * 3.0) / 60.0, ComboOneMotion.locomotionDuration(clip));
               }

               if (local > lastHit + 2 && stride > 0.08F) {
                  yaw = bodyYaw;
                  blendLegs = true;
               }

               f.lastAbilityTick = tick;
            } else if (playAllowed) {
               ClientSwordLocomotion.Frame posed = play.frame(person, now);
               clip = posed.clipId();
               seconds = posed.seconds();
               yaw = posed.bodyYaw();
               pose = posed.pose();
               sourceKey = play.key();
               usedPlay = true;
               blendLegs = stride > 0.08F
                  && !play.captive()
                  && !CloverYunoPose.articulated(play.moveId())
                  && !CloverHeathKit.isPage(play.moveId())
                  && !ClientMarsEffects.known(play.moveId())
                  && !ClientLuckEffects.known(play.moveId())
                  && !"sekke_shooting_star".equals(play.moveId());
               f.lastAbilityTick = tick;
            } else {
               if (keyed != null && keyed.cast() && !f.sword && !castSuperseded && !keyedCastReleased) {
                  f.lastAbilityTick = tick;
                  if (run == null && person instanceof CloverPerson npc) {
                     blendCastFootwork(npc, state, f, tick, now, stride, activeCastKey);
                  }

                  return true;
               }

               if (!FighterPoseRules.hitSuperseded(f.hitTick, f.lastAbilityTick) && hitActive(f, speed, now)) {
                  clip = f.hitClip;
                  seconds = (now - f.hitTick) / 20.0;
                  sourceKey = "hit@" + f.hitTick;
                  blendLegs = stride > 0.08F;
               } else if (f.act == 1 || f.act == 2) {
                  clip = RoadFighterPresentation.guardClip(stance);
                  seconds = Math.min((now - f.actSince) / 20.0, ComboOneMotion.locomotionDuration(clip));
                  sourceKey = "guard@" + f.actSince;
                  blendLegs = stride > 0.08F;
                  f.lastAbilityTick = tick;
               } else if (f.act != 3 && (f.endedAct != 3 || !(now - f.actEnded < 6.0))) {
                  if ((f.endedAct == 1 || f.endedAct == 2)
                     && speed < 0.1
                     && now - f.actEnded < 20.0 * ComboOneMotion.locomotionDuration("ue_melee_s2_block_end")) {
                     clip = "ue_melee_s2_block_end";
                     seconds = (now - f.actEnded) / 20.0;
                     sourceKey = "lower@" + (long)f.actEnded;
                  }
               } else {
                  clip = hop(f.actWay);
                  seconds = (now - f.actSince) / 20.0;
                  if (seconds < ComboOneMotion.locomotionDuration(clip)) {
                     sourceKey = "hop@" + f.actSince;
                     f.lastAbilityTick = tick;
                  }
               }
            }

            if ((f.endedAct == 1 || f.endedAct == 2) && (speed >= 0.1 || sourceKey != null && !sourceKey.startsWith("lower@"))) {
               f.endedAct = 0;
            }

            boolean legsMoving = false;
            boolean blending = false;
            ClientSwordLocomotion.Frame frame;
            if (sourceKey == null) {
               frame = f.ground.meleeGround(person, now, MeleeComboChain.State.NONE, true);
               if (frame == null) {
                  return false;
               }

               blending = f.ground.isBlending(now);
               if (f.legs != null) {
                  f.legs.meleeGround(person, now, MeleeComboChain.State.NONE, false);
               }

               state.setRenderData(WALKING, frame);
               float head = Mth.wrapDegrees(Mth.rotLerp(partialTick, person.yHeadRotO, person.yHeadRot) - frame.bodyYaw());
               pose = frame.pose().aimHead(Math.clamp(head, -70.0F, 70.0F), person.getXRot(partialTick), 0.8F, 1.0F);
               frame = new ClientSwordLocomotion.Frame(frame.clipId(), frame.seconds(), frame.bodyYaw(), pose);
               f.source = "";
               legsMoving = stride > 0.08F;
            } else {
               if (pose == null) {
                  pose = ComboOneMotion.sampleLocomotion(clip, seconds);
               }

               if (!sourceKey.equals(f.source)) {
                  FighterPoses.Shown last = SHOWN.get(id);
                  f.from = last != null && FighterPoseRules.canHandoverFrom(last.gameTick, now, 4.0) ? last.pose : null;
                  f.fromYaw = last == null ? yaw : last.bodyYaw;
                  f.fromAt = now;
                  f.source = sourceKey;
               }

               if (f.from != null && now < f.fromAt && f.fromAt - now <= 2.0) {
                  f.fromAt = now;
               }

               if (f.from != null && now - f.fromAt < 4.0) {
                  float u = (float)Math.clamp((now - f.fromAt) / 4.0, 0.0, 1.0);
                  pose = ComboOneMotion.blend(ComboOneMotion.rebaseYaw(f.from, Mth.wrapDegrees(f.fromYaw - yaw)), pose, u * u * (3.0F - 2.0F * u));
                  blending = true;
               }

               frame = new ClientSwordLocomotion.Frame(clip, seconds, yaw, pose);
               if (blendLegs && f.legs != null) {
                  ClientSwordLocomotion.Frame gait = f.legs.meleeGround(person, now, MeleeComboChain.State.NONE, true);
                  if (gait != null) {
                     ComboOneMotion.Pose blended = ComboOneMotion.walkingCast(
                        frame.pose(), gait.pose(), stride, Mth.wrapDegrees(gait.bodyYaw() - frame.bodyYaw())
                     );
                     frame = new ClientSwordLocomotion.Frame(frame.clipId(), frame.seconds(), frame.bodyYaw(), blended);
                     state.setRenderData(WALKING, gait);
                     legsMoving = true;
                  }
               } else {
                  if (f.legs != null) {
                     f.legs.meleeGround(person, now, MeleeComboChain.State.NONE, false);
                  }

                  if (usedPlay && play != null && (CloverYunoPose.articulated(play.moveId()) || CloverHeathKit.isPage(play.moveId()))) {
                     legsMoving = stride > 0.08F;
                  }
               }

               f.ground.recordExternalAttack(now, frame.bodyYaw(), frame.pose(), 4.0);
            }

            CharacterRenderer.poseArticulated(state, frame.pose(), frame.clipId());
            state.bodyRot = frame.bodyYaw();
            state.isCrouching = false;
            state.getMainHandItemState().clear();
            state.leftHandItemState.clear();
            state.rightHandItemState.clear();
            SHOWN.put(id, new FighterPoses.Shown(frame.pose(), frame.bodyYaw(), now, frame.clipId(), legsMoving));
            Consumer<FighterPoses.TraceSample> trace = traceListener;
            if (trace != null) {
               trace.accept(
                  new FighterPoses.TraceSample(tick, now, id, sourceKey == null ? "ground" : sourceKey, frame.clipId(), frame.bodyYaw(), legsMoving, blending)
               );
            }

            return true;
         } else {
            FIGHTERS.remove(id);
            ClientTakes.Play playx = ClientTakes.cast(person, now);
            if (playx == null && ClientModes.get(id, now) != null) {
               playx = ClientTakes.mode(person, now);
            }

            if (playx != null) {
               ClientSwordLocomotion.Frame framex = playx.frame(person, now);
               state.bodyRot = framex.bodyYaw();
               CharacterRenderer.poseArticulated(state, framex.pose(), framex.clipId());
               return true;
            } else {
               return keyed != null && keyed.cast();
            }
         }
      } else {
         return false;
      }
   }

   private static boolean castReleased(CastStartPayload cast, double now) {
      CloverGrimoires.Move move = CloverGrimoires.move(cast.moveId());
      if (move == null) {
         return false;
      } else {
         double age = now - cast.startTick();
         double end = FighterPoseRules.castBodyEndTick(move.id(), move.launchTick(), move.impactTick(), move.endTick(), move.endTick());
         return end < move.endTick() && age >= end;
      }
   }

   private static void blendCastFootwork(
      CloverPerson person, AvatarRenderState state, FighterPoses.Fighter fighter, long tick, double now, float stride, String castKey
   ) {
      CastStartPayload cast = ClientCasts.active(person.getId(), tick);
      if (cast != null) {
         ClientSwordLocomotion.State gaitState = fighter.legs != null ? fighter.legs : fighter.ground;
         if (gaitState != null) {
            ClientSwordLocomotion.Frame gait = gaitState.meleeGround(person, now, MeleeComboChain.State.NONE, true);
            CharacterRenderer.finishContext(state);
            ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
            if (gait != null && pose != null) {
               String keyedSource = "keyed:" + castKey;
               if (!keyedSource.equals(fighter.source)) {
                  FighterPoses.Shown last = SHOWN.get(person.getId());
                  fighter.from = last != null && FighterPoseRules.canHandoverFrom(last.gameTick, now, 4.0) ? last.pose : null;
                  fighter.fromYaw = last == null ? state.bodyRot : last.bodyYaw;
                  fighter.fromAt = now;
                  fighter.source = keyedSource;
               }

               if (fighter.from != null && now < fighter.fromAt && fighter.fromAt - now <= 2.0) {
                  fighter.fromAt = now;
               }

               boolean blending = false;
               if (fighter.from != null && now - fighter.fromAt < 4.0) {
                  float u = (float)Math.clamp((now - fighter.fromAt) / 4.0, 0.0, 1.0);
                  pose = ComboOneMotion.blend(
                     ComboOneMotion.rebaseYaw(fighter.from, Mth.wrapDegrees(fighter.fromYaw - state.bodyRot)), pose, u * u * (3.0F - 2.0F * u)
                  );
                  blending = true;
               }

               boolean allowWalk = true;
               if (CloverRevchiKit.isPage(cast.moveId())) {
                  double age = ClientCasts.poseTick(cast, now - cast.startTick());
                  allowWalk = CloverRevchiKit.speed(cast.moveId(), age) > 0.0;
               }

               boolean legsMoving = false;
               if (stride > 0.08F && person.onGround() && allowWalk) {
                  pose = ComboOneMotion.walkingCast(pose, gait.pose(), stride, Mth.wrapDegrees(gait.bodyYaw() - state.bodyRot));
                  state.setRenderData(WALKING, gait);
                  legsMoving = true;
               }

               state.setRenderData(CharacterRenderer.COMBO_ONE, pose);
               fighter.ground.recordExternalAttack(now, state.bodyRot, pose, 4.0);
               String clipId = CharacterRenderer.articulatedClip(state);
               SHOWN.put(person.getId(), new FighterPoses.Shown(pose, state.bodyRot, now, clipId, legsMoving));
               Consumer<FighterPoses.TraceSample> trace = traceListener;
               if (trace != null) {
                  trace.accept(new FighterPoses.TraceSample(tick, now, person.getId(), keyedSource, clipId, state.bodyRot, legsMoving, blending));
               }
            }
         }
      }
   }

   private static boolean hitActive(FighterPoses.Fighter f, double speed, double now) {
      if (!f.hitClip.isEmpty() && f.hitTick != Long.MIN_VALUE) {
         double age = now - f.hitTick;
         double full = 20.0 * ComboOneMotion.locomotionDuration(f.hitClip);
         if (!(age >= full) && (!(speed > 0.1) || !(age > 8.0))) {
            return true;
         } else {
            f.hitClip = "";
            return false;
         }
      } else {
         return false;
      }
   }

   private static String hitFrom(LivingEntity person) {
      Player by = person.level().getNearestPlayer(person, 8.0);
      if (by == null) {
         return "ue_melee_s2_hit_f";
      } else {
         float bearing = (float)Math.toDegrees(Math.atan2(-(by.getX() - person.getX()), by.getZ() - person.getZ()));
         float side = Mth.wrapDegrees(bearing - person.yBodyRot);
         return "ue_melee_s2_" + (Math.abs(side) <= 45.0F ? "hit_f" : (Math.abs(side) >= 135.0F ? "hit_b" : (side > 0.0F ? "hit_r" : "hit_l")));
      }
   }

   private static String hop(float way) {
      return "ue_melee_s2_" + (Math.abs(way) >= 120.0F ? "dodge_back" : (way > 0.0F ? "dodge_r" : "dodge_l"));
   }

   @Nullable
   private static FighterPoses.Run previous(int id, ClientCombos.Run run) {
      List<ClientCombos.Run> runs = ClientCombos.all().get(id);
      int at = runs == null ? -1 : runs.indexOf(run);
      if (at <= 0) {
         return null;
      } else {
         ClientCombos.Run before = runs.get(at - 1);
         long gap = run.start.startTick() - before.start.startTick();
         return before.combo == run.combo && gap < before.step.length() ? new FighterPoses.Run(before.start.step(), gap / 20.0) : null;
      }
   }

   private static long chainStart(ClientCombos.Run run) {
      return Long.parseLong(run.key.substring(run.key.lastIndexOf(64) + 1));
   }

   private static final class Fighter {
      @Nullable
      ClientSwordLocomotion.State ground;
      @Nullable
      ClientSwordLocomotion.State legs;
      boolean groundSword;
      boolean sword;
      String source = "";
      @Nullable
      ComboOneMotion.Pose from;
      float fromYaw;
      double fromAt = Double.NEGATIVE_INFINITY;
      long hitTick = Long.MIN_VALUE;
      long lastAbilityTick = Long.MIN_VALUE;
      String hitClip = "";
      String supersededCast = "";
      String releasedKeyedCast = "";
      int act;
      int endedAct;
      long actSince;
      float actWay;
      double actEnded = Double.NEGATIVE_INFINITY;
   }

   private record Run(int strike, double cut) {
   }

   public record Shown(ComboOneMotion.Pose pose, float bodyYaw, double gameTick, String clip, boolean legsMoving) {
      public Shown(ComboOneMotion.Pose pose, float bodyYaw, double gameTick, String clip) {
         this(pose, bodyYaw, gameTick, clip, false);
      }
   }

   public record TraceSample(long tick, double now, int entityId, String source, String clip, float bodyYaw, boolean legsMoving, boolean blending) {
   }
}
