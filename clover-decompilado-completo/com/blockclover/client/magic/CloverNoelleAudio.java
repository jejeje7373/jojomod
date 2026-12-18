package com.blockclover.client.magic;

import com.blockclover.client.audio.CloverLocalAudio;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveCoreVfxSource;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverNoelleScore;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class CloverNoelleAudio {
   private static final List<CloverNoelleAudio.Pending> pending = new ArrayList<>();
   private static final Set<CloverNoelleEventPayload> recent = new HashSet<>();

   private CloverNoelleAudio() {
   }

   static void start(CastStartPayload cast) {
      queue(cast.moveId(), "cast", cast.entityId(), cast.startTick(), cast.startTick(), cast.entityId(), cast.origin());
   }

   public static void accept(CloverNoelleEventPayload event) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         long now = level.getGameTime();
         recent.removeIf(heard -> now - heard.tick() > 60L);
         if (recent.add(event)) {
            if (!acceptSkillAudio(event, now)) {
               String move = event.kind();

               String trigger = switch (move) {
                  case "drown_windup" -> "shield_windup";
                  case "drown_hold" -> "shield_hold";
                  case "drown_burst" -> "shield_burst";
                  default -> event.kind();
               };

               move = switch (trigger) {
                  case "shield_windup", "shield_hold", "shield_burst" -> "noelle_water_shield";
                  case "nest_burst" -> "noelle_sea_dragons_nest";
                  case "waterball_impact" -> "noelle_sea_dragons_waterball";
                  default -> null;
               };
               if (move != null) {
                  if (trigger.equals("waterball_impact") || trigger.endsWith("_burst")) {
                     cancel(event.ownerId(), event.startTick());
                  }

                  int follow = trigger.equals("shield_hold") ? event.targetId() : -1;
                  queue(move, trigger, event.ownerId(), event.startTick(), event.tick(), follow, event.at());
               }
            }
         }
      }
   }

   private static boolean acceptSkillAudio(CloverNoelleEventPayload event, long now) {
      String privateLocal = event.kind();

      NoelleSkillRules.SkillSound sound = switch (privateLocal) {
         case "skill_shield_hit" -> NoelleSkillRules.soundForAbsorbed(0.5);
         case "skill_shield_worn" -> NoelleSkillRules.soundForAbsorbed(0.0);
         case "skill_spray_hit" -> NoelleSkillRules.soundForSprayAbsorbed();
         case "skill_stand_behind" -> NoelleSkillRules.soundForStandBehindMe();
         case "skill_shelter" -> NoelleSkillRules.soundForShelteringSpray(false);
         case "skill_shelter_merciful" -> NoelleSkillRules.soundForShelteringSpray(true);
         case "skill_purify" -> NoelleSkillRules.soundForPurifyingSpray();
         case "skill_still_waters" -> NoelleSkillRules.soundForStillWaters();
         case "skill_royal_reservoir" -> NoelleSkillRules.soundForRoyalReservoir();
         default -> null;
      };
      if (sound == null) {
         return false;
      } else {
         boolean privateLocal = false;
         if ("owner".equals(sound.audience())) {
            if (!CloverLocalAudio.isLocalPlayerId(event.ownerId())) {
               return true;
            }

            privateLocal = true;
         } else if ("wearer".equals(sound.audience())) {
            if (!CloverLocalAudio.isLocalPlayerId(event.targetId())) {
               return true;
            }

            privateLocal = true;
         }

         long anchor = now - event.tick() <= 5L ? Math.max(event.tick(), now) : event.tick();
         double when = anchor + sound.offsetTicks();
         if (when < now - 2L) {
            return true;
         } else {
            int follow = !event.kind().startsWith("skill_shield_")
                  && !event.kind().equals("skill_spray_hit")
                  && !event.kind().startsWith("skill_shelter")
                  && !event.kind().equals("skill_purify")
                  && !event.kind().equals("skill_still_waters")
                  && !event.kind().equals("skill_stand_behind")
               ? (event.kind().equals("skill_royal_reservoir") ? event.ownerId() : -1)
               : event.targetId();
            CloverNoelleScore.Cue cue = new CloverNoelleScore.Cue(sound.sound(), event.kind(), sound.offsetTicks(), sound.gain(), sound.pitch(), "");
            pending.add(
               new CloverNoelleAudio.Pending(event.ownerId(), event.startTick(), "noelle_sea_dragons_waterball", follow, event.at(), when, cue, privateLocal)
            );
            return true;
         }
      }
   }

   private static void queue(String move, String trigger, int owner, long start, long tick, int follow, Vec3 at) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         long now = level.getGameTime();
         boolean liveContact = !trigger.equals("cast") && !trigger.equals("shield_windup") && now - tick <= 5L;
         long anchor = liveContact ? Math.max(tick, now) : tick;

         for (CloverNoelleScore.Cue cue : CloverNoelleScore.SCORES.get(move)) {
            double when = anchor + cue.offset();
            if (cue.trigger().equals(trigger) && when >= now - 2L) {
               pending.add(new CloverNoelleAudio.Pending(owner, start, move, follow, at, when, cue, false));
            }
         }
      }
   }

   static void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (!pending.isEmpty() && mc.level != null && !mc.isPaused()) {
         ClientLevel level = mc.level;
         double now = (float)level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         pending.removeIf(play -> {
            if (now < play.when) {
               return false;
            } else {
               SoundEvent sound = CloverSounds.move(play.cue.sound());
               if (sound != null) {
                  Entity entity = play.follow == -1 ? null : level.getEntity(play.follow);
                  if (entity == null && play.cue.trigger().equals("cast")) {
                     return true;
                  }

                  Vec3 pos = entity == null ? play.at : entity.position().add(0.0, entity.getBbHeight() * 0.55, 0.0);
                  if (play.move.equals("noelle_sea_dragons_waterball") && play.cue.trigger().equals("cast")) {
                     pos = waterballPosition(play, pos);
                  }

                  if (!play.privateLocal && !CloverLocalAudio.isLocalPlayerId(play.owner)) {
                     CloverLocalAudio.playFrom(play.owner, pos, sound, SoundSource.PLAYERS, play.cue.gain(), play.cue.pitch());
                  } else {
                     CloverLocalAudio.play(sound, SoundSource.PLAYERS, play.cue.gain(), play.cue.pitch());
                  }
               }

               return true;
            }
         });
      }
   }

   private static Vec3 waterballPosition(CloverNoelleAudio.Pending play, Vec3 fallback) {
      CloverActiveCasts.Cast visual = CloverActiveCasts.get(play.owner, play.start, play.move);
      if (visual != null && visual.source() instanceof CloverMoveCoreVfxSource source) {
         if (source.env() instanceof CloverCastRig rig) {
            rig.beginFrame();
         }

         for (CloverMoveDef.Layer layer : source.move().layers()) {
            if (layer.id().equals("core")) {
               double[] local = CloverMoveCore.positionAt(source.move(), layer, play.cue.offset(), source.env(), source.motion());
               if (local == null) {
                  return fallback;
               }

               CastStartPayload aim = ClientCasts.current(play.owner, play.start, play.move);
               CloverMoveSpace space = aim == null
                  ? new CloverMoveSpace(visual.x(), visual.groundY(), visual.z(), visual.yaw())
                  : new CloverMoveSpace(aim.origin().x, aim.groundY(), aim.origin().z, aim.yaw());
               double[] world = space.toWorld(local);
               return new Vec3(world[0], world[1], world[2]);
            }
         }

         return fallback;
      } else {
         return fallback;
      }
   }

   static void conceal(int owner) {
      pending.removeIf(play -> play.owner() == owner);
   }

   static void cancel(int owner, long start) {
      pending.removeIf(
         play -> play.owner == owner
            && play.start == start
            && (play.cue.trigger().equals("cast") || play.cue.trigger().equals("shield_hold") || play.cue.trigger().equals("shield_windup"))
      );
   }

   static void clear() {
      pending.clear();
      recent.clear();
   }

   private record Pending(int owner, long start, String move, int follow, Vec3 at, double when, CloverNoelleScore.Cue cue, boolean privateLocal) {
   }
}
