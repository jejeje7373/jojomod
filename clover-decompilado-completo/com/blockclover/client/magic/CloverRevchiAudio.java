package com.blockclover.client.magic;

import com.blockclover.BlockClover;
import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.RevchiBindingAimRules;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.magic.RevchiRelayPositions;
import com.blockclover.magic.RevchiSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverRevchiAudio {
   private static final List<CloverRevchiAudio.Pending> pending = new ArrayList<>();
   private static final Set<CloverRevchiAudio.SeenCue> seenCues = new HashSet<>();
   private static final List<CloverRevchiScore.Cue> BINDING_ENDING_CUES = collectBindingEndingCues();
   private static final double BINDING_DISSIPATE = bindingDissipateTick();
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static int playedCount;
   private static String lastPlayed = "";

   private CloverRevchiAudio() {
   }

   private static List<CloverRevchiScore.Cue> collectBindingEndingCues() {
      CloverRevchiScore.Score score = CloverRevchiScore.BANK.scores().get("revchi_iron_chain_binding");
      if (score == null) {
         return List.of();
      } else {
         List<CloverRevchiScore.Cue> out = new ArrayList<>();

         for (CloverRevchiScore.Cue cue : score.cues()) {
            if (RevchiSkillRules.isBindingEndingSound(cue.sound())) {
               out.add(cue);
            }
         }

         return List.copyOf(out);
      }
   }

   private static double bindingDissipateTick() {
      CloverRevchiScore.Score score = CloverRevchiScore.BANK.scores().get("revchi_iron_chain_binding");
      return score == null ? 64.0 : score.dissipate();
   }

   static void start(CastStartPayload cast) {
      ClientLevel level = Minecraft.getInstance().level;
      CloverRevchiScore.Score score = CloverRevchiScore.BANK.scores().get(cast.moveId());
      if (level != null && score != null) {
         double now = level.getGameTime();
         boolean encounter = level.getEntity(cast.entityId()) instanceof CloverPerson;
         boolean playerBinding = !encounter && "revchi_iron_chain_binding".equals(cast.moveId());
         boolean playerBindingWithSkillTree = playerBinding && ClientSkills.enabled();
         CloverRevchiKit.MoveSpec bindingSpec = CloverRevchiKit.binding();
         pending.removeIf(p -> p.owner == cast.entityId() && p.start == cast.startTick());

         for (CloverRevchiScore.Cue cue : score.cues()) {
            if ((!encounter || cue.contactBeat() == null) && (!playerBindingWithSkillTree || !RevchiSkillRules.isBindingEndingSound(cue.sound()))) {
               double cueTick = playerBinding
                  ? RevchiBindingAimRules.playerBindingAudioTick(
                     cue.tick(), bindingSpec.encounterCommit(), score.impact(), bindingSpec.beat("travel"), bindingSpec.impact()
                  )
                  : cue.tick();
               double when = cast.startTick() + cueTick;
               if (!(when < now - 2.0)) {
                  boolean atCaster = cueTick < (playerBinding ? bindingSpec.impact() : score.impact());
                  pending.add(
                     new CloverRevchiAudio.Pending(
                        cast.entityId(), cast.startTick(), when, atCaster, encounter, false, cast.aim(), cue.sound(), cue.gain(), cue.pitch()
                     )
                  );
               }
            }
         }
      }
   }

   static void lockAim(int owner, long start, Vec3 aim) {
      for (CloverRevchiAudio.Pending play : pending) {
         if (play.owner == owner && play.start == start) {
            play.targetPos = aim;
         }
      }
   }

   static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused()) {
         double now = (float)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         observeSkillCues(mc, now);
         if (!pending.isEmpty()) {
            pending.removeIf(
               play -> {
                  if (play.when > now) {
                     return false;
                  } else {
                     Entity caster = mc.level.getEntity(play.owner);
                     if (play.atCaster && caster == null) {
                        return true;
                     } else {
                        Vec3 pos = play.atCaster ? caster.position().add(0.0, caster.getBbHeight() * 0.55, 0.0) : play.targetPos;
                        SoundEvent sound = resolveSound(play.soundKey);
                        if (sound != null) {
                           SoundSource source = caster instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
                           if (!play.localOnly && (!play.atCaster || !CloverLocalAudio.isLocalPlayerId(play.owner))) {
                              CloverLocalAudio.playFrom(play.owner, pos, sound, source, play.gain, play.pitch);
                           } else {
                              CloverLocalAudio.play(sound, SoundSource.PLAYERS, play.gain, play.pitch);
                           }

                           playedCount++;
                           lastPlayed = play.soundKey;
                           if (AUDIT && !play.encounter && RevchiSkillRules.isBindingEndingSound(play.soundKey)) {
                              BlockClover.LOGGER
                                 .info(
                                    "Binding release playback cast={} clip={} scheduled={} played={}",
                                    new Object[]{play.start, play.soundKey, play.when - play.start, now - play.start}
                                 );
                           }
                        }

                        return true;
                     }
                  }
               }
            );
         }
      }
   }

   private static void observeSkillCues(Minecraft mc, double now) {
      if (ClientSkills.enabled() && mc.level != null) {
         if (seenCues.size() > 512) {
            seenCues.clear();
         }

         for (AbstractClientPlayer player : mc.level.players()) {
            int casterId = player.getId();
            List<SkillCueState> cues = ClientSkills.cues(casterId);
            if (!cues.isEmpty()) {
               for (SkillCueState cue : cues) {
                  if (!(now - cue.from() > 12.0)) {
                     CloverRevchiAudio.SeenCue key = new CloverRevchiAudio.SeenCue(casterId, cue.id(), cue.kind(), cue.from());
                     if (seenCues.add(key)) {
                        scheduleCueSounds(mc, player, cue, now);
                     }
                  }
               }
            }
         }
      }
   }

   private static void scheduleCueSounds(Minecraft mc, AbstractClientPlayer caster, SkillCueState cue, double now) {
      String kind = cue.kind();
      if (!"revchi_primary_bind_end".equals(kind)) {
         switch (kind) {
            case "second_link": {
               double[] point = RevchiRelayPositions.of(cue).origin();
               Vec3 origin = (point == null ? cue.pos() : new Vec3(point[0], point[1], point[2])).add(0.0, 0.16, 0.0);
               enqueueSkill(caster.getId(), cue.from(), origin, "relay_depart", 0.69F, false);
               break;
            }
            case "relay_held": {
               double[] point = RevchiRelayPositions.of(cue).ring();
               Vec3 pos = (point == null ? cue.pos() : new Vec3(point[0], point[1], point[2])).add(0.0, 0.54, 0.0);
               enqueueSkill(caster.getId(), cue.from(), pos, "cuff_seat", 0.66F, false);
               break;
            }
            case "relay_broken": {
               double[] point = RevchiRelayPositions.of(cue).end();
               Vec3 pos = (point == null ? cue.pos() : new Vec3(point[0], point[1], point[2])).add(0.0, 0.54, 0.0);
               enqueueSkill(caster.getId(), cue.from(), pos, "link_snap", 0.49F, false);
               break;
            }
            case "loose_release":
               Vec3 casterPos = new Vec3(
                  cue.number("casterX", caster.getX()), cue.number("casterY", caster.getY()) + 1.25, cue.number("casterZ", caster.getZ())
               );
               enqueueSkill(caster.getId(), cue.from(), casterPos, "loose_tail", 0.68F, false);
               Vec3 wristPos = cue.pos().add(0.0, 0.35, 0.0);
               enqueueSkill(caster.getId(), cue.from() + 2.0, wristPos, "wrist_drop", 0.68F, false);
               break;
            case "last_account":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.6), "rend_tear", 0.81F, false);
               break;
            case "vipers_due":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.35), "viper_bite", 0.74F, false);
               break;
            case "iron_knuckle":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.2), "iron_knock", 0.83F, false);
               break;
            case "festering_rend":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.3), "revchi/rev_u_viper_final_clink", 0.7F, false);
               break;
            case "collecting_interest":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.2), "revchi/rev_u_bind_seal_pulse", 0.62F, false);
               break;
            case "parting_cut":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.1), "revchi/rev_u_bind_slack_slide", 0.7F, false);
               break;
            case "paid_in_full":
               enqueueSkill(caster.getId(), cue.from(), subjectPos(mc, cue, 1.2), "revchi/rev_u_viper_converge_hit", 0.78F, false);
               break;
            case "taut_wire":
               enqueueSkill(caster.getId(), cue.from(), caster.position().add(0.0, 0.9, 0.0), "wire_twang", 0.73F, false);
               break;
            case "close_accounts_refund":
            case "careful_measure_refund":
            case "spare_loop_refund":
            case "loose_end_refund":
               enqueueSkill(caster.getId(), cue.from() + 1.0, caster.position().add(0.0, 1.05, 0.0), "refund_clink", 0.67F, false);
         }
      } else {
         if (AUDIT) {
            long start = Math.round(cue.number("castStart", cue.from()));
            BlockClover.LOGGER
               .info(
                  "Binding release event cast={} tick={} reason={} stock={}",
                  new Object[]{start, cue.from() - start, cue.text("reason", ""), cue.text("playEndingAudio", "0")}
               );
         }

         if ("1".equals(cue.text("playEndingAudio", "0"))) {
            Vec3 pos = cue.pos();
            long castStart = Math.round(cue.number("castStart", cue.from()));

            for (CloverRevchiScore.Cue ending : BINDING_ENDING_CUES) {
               double delay = ending.tick() - BINDING_DISSIPATE;
               double when = cue.from() + delay;
               pending.add(
                  new CloverRevchiAudio.Pending(caster.getId(), castStart, when, false, false, false, pos, ending.sound(), ending.gain(), ending.pitch())
               );
            }
         }
      }
   }

   private static Vec3 subjectPos(Minecraft mc, SkillCueState cue, double height) {
      if (mc.level != null) {
         Entity subject = mc.level.getEntity(cue.id());
         if (subject != null) {
            return subject.position().add(0.0, height, 0.0);
         }
      }

      return cue.pos().add(0.0, height, 0.0);
   }

   private static void enqueueSkill(int casterId, double when, Vec3 pos, String take, float gain, boolean localOnly) {
      pending.add(new CloverRevchiAudio.Pending(casterId, -1L, when, false, false, localOnly, pos, take, gain, 1.0F));
   }

   @Nullable
   private static SoundEvent resolveSound(String key) {
      SoundEvent exact = CloverSounds.move(key);
      if (exact != null) {
         return exact;
      } else {
         SoundEvent prefixed = CloverSounds.move("revchi_skill_" + key);
         if (prefixed != null) {
            return prefixed;
         } else {
            SoundEvent revchi = CloverSounds.move("revchi_" + key);
            return revchi != null ? revchi : CloverSounds.move("revchi/skill_tree/" + key);
         }
      }
   }

   static void conceal(int owner) {
      pending.removeIf(play -> play.owner == owner);
   }

   static void cancel(int owner, long start) {
      pending.removeIf(play -> play.owner == owner && play.start == start);
   }

   static void clear() {
      pending.clear();
      seenCues.clear();
   }

   public static void resetQa() {
      playedCount = 0;
      lastPlayed = "";
   }

   public static int playedCount() {
      return playedCount;
   }

   public static String lastPlayed() {
      return lastPlayed;
   }

   private static final class Pending {
      final int owner;
      final long start;
      final double when;
      final boolean atCaster;
      final boolean encounter;
      final boolean localOnly;
      final String soundKey;
      final float gain;
      final float pitch;
      Vec3 targetPos;

      Pending(
         int owner, long start, double when, boolean atCaster, boolean encounter, boolean localOnly, Vec3 targetPos, String soundKey, float gain, float pitch
      ) {
         this.owner = owner;
         this.start = start;
         this.when = when;
         this.atCaster = atCaster;
         this.encounter = encounter;
         this.localOnly = localOnly;
         this.targetPos = targetPos;
         this.soundKey = soundKey;
         this.gain = gain;
         this.pitch = pitch;
      }
   }

   private record SeenCue(int casterId, int subjectId, String kind, long from) {
   }
}
