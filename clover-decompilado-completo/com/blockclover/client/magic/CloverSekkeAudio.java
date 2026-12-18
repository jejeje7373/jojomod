package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverSekkeScore;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class CloverSekkeAudio {
   private static final List<CloverSekkeAudio.Pending> pending = new ArrayList<>();
   private static final Map<CloverSekkeAudio.Trigger, Long> heard = new HashMap<>();
   private static final Map<CloverSekkeAudio.SkillKey, Long> heardSkills = new HashMap<>();

   private CloverSekkeAudio() {
   }

   static void start(CastStartPayload cast) {
      queue(cast.moveId(), cast.entityId(), cast.startTick(), cast.startTick(), "cast", -1, -1, cast.origin(), List.of());
   }

   public static void accept(CloverSekkeEventPayload event) {
      String kind = event.event();
      if (kind.equals("cast_stop")) {
         cancel(event.casterId(), event.start());
      } else {
         if (kind.equals("ward_break")) {
            kind = "ward_end";
         }

         String scoreKind = kind.equals("blocked") ? "ground" : kind;
         queue(event.move(), event.casterId(), event.start(), event.tick(), scoreKind, event.index(), event.targetId(), event.pos(), event.path());
         if (kind.equals("hit") || kind.equals("ground") || kind.equals("blocked")) {
            queue(event.move(), event.casterId(), event.start(), event.tick(), "impact", -1, -1, event.pos(), List.of());
         }
      }
   }

   private static void queue(String move, int owner, long start, long tick, String kind, int index, int target, Vec3 pos, List<Vec3> path) {
      ClientLevel level = Minecraft.getInstance().level;
      List<CloverSekkeScore.Cue> score = CloverSekkeScore.SCORES.get(move);
      if (level != null && score != null) {
         if (!score.stream().noneMatch(cuex -> cuex.trigger().equals(kind))) {
            long now = level.getGameTime();
            heard.values().removeIf(expires -> expires < now);
            if (heard.putIfAbsent(new CloverSekkeAudio.Trigger(owner, start, kind, index, target), now + 200L) == null) {
               long anchor = !kind.equals("cast") && now - tick <= 4L ? Math.max(now, tick) : tick;

               for (CloverSekkeScore.Cue cue : score) {
                  if (cue.trigger().equals(kind) && (cue.index() < 0 || cue.index() == index)) {
                     double when = anchor + cue.offset();
                     if (!(when < now - 2L)) {
                        Vec3 at = pos;
                        if (kind.equals("release") && !path.isEmpty()) {
                           int sample = Math.clamp((long)((int)Math.floor(cue.offset())), 0, path.size() - 1);
                           at = path.get(sample).lerp(path.get(Math.min(sample + 1, path.size() - 1)), cue.offset() % 1.0);
                        }

                        pending.add(new CloverSekkeAudio.Pending(owner, start, when, kind.equals("cast"), false, at, cue));
                     }
                  }
               }
            }
         }
      }
   }

   private static void pollSkillCues(ClientLevel level, long nowTick) {
      if (ClientSkills.enabled()) {
         heardSkills.values().removeIf(expires -> expires < nowTick);

         for (AbstractClientPlayer player : level.players()) {
            int casterId = player.getId();
            List<SkillCueState> cues = ClientSkills.cues(casterId);
            if (!cues.isEmpty()) {
               for (SkillCueState cue : cues) {
                  if (!cue.own() || CloverLocalAudio.isLocalPlayerId(casterId)) {
                     scheduleSkillSound(casterId, cue, nowTick, "sound", "soundGain", "soundHeight", "soundDelay");
                     scheduleSkillSound(casterId, cue, nowTick, "sound2", "sound2Gain", "sound2Height", "sound2Delay");
                  }
               }
            }
         }
      }
   }

   private static boolean isPrivateSound(String sound) {
      return "sekke_st_mana_chime".equals(sound);
   }

   private static void scheduleSkillSound(int casterId, SkillCueState cue, long nowTick, String soundKey, String gainKey, String heightKey, String delayKey) {
      String sound = cue.text(soundKey, "");
      if (sound.startsWith("sekke_st_") || sound.startsWith("sekke/")) {
         boolean ownerOnly = cue.own() || isPrivateSound(sound);
         if (!ownerOnly || CloverLocalAudio.isLocalPlayerId(casterId)) {
            CloverSekkeAudio.SkillKey key = new CloverSekkeAudio.SkillKey(casterId, cue.id(), cue.kind(), cue.from(), sound);
            if (heardSkills.putIfAbsent(key, nowTick + 200L) == null) {
               float gain = (float)cue.number(gainKey, 0.6);
               double height = cue.number(heightKey, 1.0);
               double delay = cue.number(delayKey, 0.0);
               long anchor = nowTick - cue.from() <= 4L ? Math.max(nowTick, cue.from()) : cue.from();
               double when = anchor + delay;
               if (!(when < nowTick - 2L)) {
                  Vec3 pos = cue.pos().add(0.0, height, 0.0);
                  pending.add(
                     new CloverSekkeAudio.Pending(
                        casterId, cue.from(), when, false, ownerOnly, pos, new CloverSekkeScore.Cue(sound, cue.kind(), -1, delay, gain, 1.0F)
                     )
                  );
               }
            }
         }
      }
   }

   static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused()) {
         long nowTick = mc.level.getGameTime();
         pollSkillCues(mc.level, nowTick);
         if (!pending.isEmpty()) {
            double now = (float)nowTick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            pending.removeIf(play -> {
               if (play.when() > now) {
                  return false;
               } else {
                  Entity caster = mc.level.getEntity(play.owner());
                  if (play.follow() && caster == null) {
                     return true;
                  } else {
                     Vec3 pos = play.follow() ? caster.position().add(0.0, caster.getBbHeight() * 0.55, 0.0) : play.position();
                     SoundEvent sound = CloverSounds.move(play.cue().sound());
                     if (sound != null) {
                        if (!play.ownerCentered() && (!play.follow() || !CloverLocalAudio.isLocalPlayerId(play.owner()))) {
                           CloverLocalAudio.playFrom(play.owner(), pos, sound, SoundSource.PLAYERS, play.cue().gain(), play.cue().pitch());
                        } else {
                           CloverLocalAudio.play(sound, SoundSource.PLAYERS, play.cue().gain(), play.cue().pitch());
                        }
                     }

                     return true;
                  }
               }
            });
         }
      }
   }

   static void conceal(int owner) {
      pending.removeIf(play -> play.owner() == owner);
   }

   static void cancel(int owner, long start) {
      pending.removeIf(play -> play.owner() == owner && play.start() == start && play.follow());
   }

   static void clear() {
      pending.clear();
      heard.clear();
      heardSkills.clear();
   }

   private record Pending(int owner, long start, double when, boolean follow, boolean ownerCentered, Vec3 position, CloverSekkeScore.Cue cue) {
   }

   private record SkillKey(int casterId, int subjectId, String kind, long from, String sound) {
   }

   private record Trigger(int owner, long start, String kind, int index, int target) {
   }
}
