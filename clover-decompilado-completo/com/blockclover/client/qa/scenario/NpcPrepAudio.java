package com.blockclover.client.qa.scenario;

import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.npc.CloverFighter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition;

final class NpcPrepAudio {
   static NpcPrepAudio.Dispatch emitted(AtPosition e, Mob m) {
      if (e.getLevel() instanceof ServerLevel
         && e.getSound() != null
         && m.level() == e.getLevel()
         && m instanceof CloverFighter f
         && f.brain() instanceof McBrain b) {
         Identifier sound = BuiltInRegistries.SOUND_EVENT.getKey((SoundEvent)e.getSound().value());
         if (sound.getNamespace().equals("blockclover") && !(m.distanceToSqr(e.getPosition()) > 64.0)) {
            KitBrain.View v = b.kit().view();
            return new NpcPrepAudio.Dispatch(
               m.level().getGameTime(),
               m.getId(),
               m.position(),
               v.option(),
               String.valueOf(v.phase()),
               v.phaseTick(),
               sound.getPath(),
               e.getSource().name(),
               e.getPosition()
            );
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   static List<NpcAudioTrials.Trial> trials() {
      List<NpcAudioTrials.Trial> rows = new ArrayList<>();

      for (String kit : List.of("bandit", "bandit_leader")) {
         for (String option : List.of(kit.equals("bandit") ? "jab" : "string_long", "string", "rush_hit", "lunge", "counter")) {
            rows.add(trial(kit, option, "hit"));
         }
      }

      rows.add(trial("chain_bandit", "kick", "hit"));

      for (String option : List.of("swings", "swing_one", "swings_rush", "cut", "lunge")) {
         rows.add(trial("asta", option, "hit"));
      }

      for (String option : List.of("swings", "swing_rush")) {
         rows.add(trial("asta_ally", option, "hit"));
      }

      rows.add(trial("yuno", "push_off", "hit"));

      for (String mode : List.of("miss", "interrupt")) {
         rows.add(trial("bandit", "lunge", mode));
         rows.add(trial("bandit_leader", "counter", mode));
         rows.add(trial("chain_bandit", "kick", mode));
         rows.add(trial("asta", "swing_one", mode));
      }

      return rows;
   }

   static NpcAudioTrials.Trial trial(String kit, String option, String mode) {
      String air = "brawl_swing,melee_air_";
      String contact = "melee_punch_,brawl_kick_hit";
      if (kit.equals("hage_trial_knight")) {
         air = switch (option) {
            case "lunge" -> "/thrust_";
            case "sweep" -> "/blade_";
            case "cleave" -> "/heavy_1,/heavy_2";
            case "counter" -> "melee_air_sweep";
            default -> throw new IllegalArgumentException(option);
         };

         contact = switch (option) {
            case "lunge" -> "/pierce_";
            case "sweep" -> "/cut_";
            case "cleave" -> "/heavy_cut_";
            default -> "brawl_kick_hit";
         };
      } else if (kit.startsWith("asta") || kit.equals("hage_may_asta")) {
         air = option.equals("lunge") ? "/thrust_" : "greatsword/whoosh";
         contact = option.equals("lunge") ? "/heavy_cut_" : "greatsword/hit";
      } else if (option.equals("lunge")) {
         air = "melee_air_short";
         contact = "melee_punch_body";
      } else if (option.equals("counter") || option.equals("kick")) {
         air = "melee_air_sweep";
         contact = option.equals("counter") ? "brawl_kick_hit" : "melee_punch_heavy";
      }

      return new NpcAudioTrials.Trial(kit, option, mode, option.equals("lunge") ? 3.3 : 1.45, 76, air, contact);
   }

   static List<NpcAudioTrials.Trial> seasonalTrials() {
      List<NpcAudioTrials.Trial> rows = new ArrayList<>();

      for (String option : List.of("swings", "swing_one", "swings_rush", "cut", "lunge")) {
         rows.add(trial("hage_may_asta", option, "hit"));
      }

      for (String option : List.of("lunge", "sweep", "cleave", "counter")) {
         rows.add(trial("hage_trial_knight", option, "hit"));
      }

      rows.add(new NpcAudioTrials.Trial("hage_trial_knight", "guard", "guard", 1.45, 45, "/armor_rattle", ""));

      for (String mode : List.of("miss", "interrupt")) {
         rows.add(trial("hage_may_asta", "swing_one", mode));
         rows.add(trial("hage_trial_knight", "cleave", mode));
      }

      return rows;
   }

   static boolean seasonalImpact(String kit, String option, String sound) {
      return kit.equals("hage_trial_knight") && !List.of("lunge", "sweep", "cleave", "counter").contains(option)
         ? false
         : trial(kit, option, "hit").impact(sound);
   }

   static boolean preparation(NpcAudioTrials.Trial t, String sound) {
      String var2 = t.kit();

      return switch (var2) {
         case "bandit", "bandit_leader" -> {
            String var6 = t.option();
            switch (var6) {
               case "lunge":
                  yield sound.matches("road/man_effort_[23]");
               case "counter":
                  yield sound.matches("road/boot_walk_[34]");
               default:
                  yield sound.matches("road/man_effort_[14]");
            }
         }
         case "chain_bandit" -> sound.equals("road/stagger_rattle");
         case "asta", "asta_ally", "hage_may_asta" -> t.option().equals("lunge") ? sound.matches("road/boot_run_[12]") : sound.matches("road/man_effort_[13]");
         case "hage_trial_knight" -> {
            String var4 = t.option();
            switch (var4) {
               case "lunge":
                  yield sound.matches("road/boot_run_[12]");
               case "cleave":
                  yield sound.matches("road/man_effort_[23]");
               case "guard":
                  yield sound.equals("road/armor_rattle");
               default:
                  yield sound.matches("road/boot_walk_[34]");
            }
         }
         case "yuno" -> sound.equals("road/man_effort_2");
         default -> false;
      };
   }

   static boolean complete(
      NpcAudioTrials.Trial trial, List<NpcPrepAudio.Dispatch> emitted, List<NpcAttackAudioScenario.Voice> channels, List<NpcAttackAudioScenario.Hit> hits
   ) {
      List<NpcPrepAudio.Dispatch> prep = emitted.stream().filter(s -> s.option.equals(trial.option()) && preparation(trial, s.sound)).toList();
      if (prep.size() != 1) {
         return false;
      } else {
         NpcPrepAudio.Dispatch p = prep.getFirst();
         String clientPreps = trial.kit();

         String bus = switch (clientPreps) {
            case "asta", "asta_ally", "yuno", "hage_may_asta", "hage_trial_knight" -> "NEUTRAL";
            default -> "HOSTILE";
         };
         if (p.phase.equals("WINDUP") && p.phaseTick == 0 && p.bus.equals(bus) && !(p.at.distanceToSqr(p.actorFeet) > 0.01)) {
            long clientPreps = channels.stream().filter(c -> decoded(p, c)).count();
            if (clientPreps != 1L) {
               return false;
            } else if (trial.mode().equals("guard")) {
               return hits.isEmpty() && emitted.stream().filter(s -> s.option.equals(trial.option())).allMatch(s -> s.sound.equals("road/armor_rattle"));
            } else {
               List<NpcPrepAudio.Dispatch> airs = emitted.stream().filter(s -> trial.motion(s.sound)).toList();
               List<NpcPrepAudio.Dispatch> impacts = emitted.stream().filter(s -> trial.impact(s.sound)).toList();
               if (airs.stream().anyMatch(s -> channels.stream().noneMatch(c -> decoded(s, c)))
                  || impacts.stream().anyMatch(s -> channels.stream().noneMatch(c -> decoded(s, c)))) {
                  return false;
               } else if (trial.mode().equals("interrupt")) {
                  return airs.isEmpty() && impacts.isEmpty() && hits.isEmpty();
               } else if (airs.isEmpty() || airs.stream().anyMatch(s -> s.tick <= p.tick)) {
                  return false;
               } else {
                  return trial.mode().equals("miss")
                     ? impacts.isEmpty() && hits.isEmpty()
                     : !hits.isEmpty()
                        && impacts.size() == hits.size()
                        && impacts.stream().allMatch(s -> hits.stream().anyMatch(h -> h.tick() == s.tick && h.attacker() == p.actor));
               }
            }
         } else {
            return false;
         }
      }
   }

   static boolean decoded(NpcPrepAudio.Dispatch s, NpcAttackAudioScenario.Voice c) {
      return c.sound().equals(s.sound)
         && c.bus().equals(s.bus)
         && !c.relative()
         && c.gain() > 0.0F
         && c.attenuation().equals("LINEAR")
         && Math.abs(c.tick() - s.tick) <= 8L
         && c.at().distanceToSqr(s.at) < 0.1;
   }

   private NpcPrepAudio() {
   }

   record Dispatch(long tick, int actor, Vec3 actorFeet, String option, String phase, int phaseTick, String sound, String bus, Vec3 at) {
   }
}
