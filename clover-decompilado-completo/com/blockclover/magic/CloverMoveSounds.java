package com.blockclover.magic;

import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterLooks;
import com.blockclover.network.DashContactPayload;
import com.blockclover.registry.CloverSounds;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class CloverMoveSounds {
   private static long timedCues;

   private CloverMoveSounds() {
   }

   public static List<String> knightSoundEvents() {
      return MoveSoundTimeline.soundEvents("knight_");
   }

   public static long timedCueCount() {
      return timedCues;
   }

   public static void strainActivated(Player player) {
      SoundEvent sound = CloverSounds.move("asta_im_not_done");
      if (sound != null && player.level() instanceof ServerLevel level) {
         CloverPlayerSounds.play(level, player, player.position().add(0.0, 1.0, 0.0), sound, SoundSource.PLAYERS, 0.8F, 1.0F);
      }
   }

   @Nullable
   public static CloverMoveSounds.HitSound brawlHit(int step) {
      return brawlCue(step, MoveSoundTimeline.Trigger.CONTACT);
   }

   @Nullable
   public static CloverMoveSounds.HitSound brawlSwing(int step) {
      return brawlCue(step, MoveSoundTimeline.Trigger.TICK);
   }

   @Nullable
   private static CloverMoveSounds.HitSound brawlCue(int step, MoveSoundTimeline.Trigger trigger) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of("combo_basic_brawl_" + (step + 1))) {
         if (cue.trigger() == trigger) {
            return new CloverMoveSounds.HitSound(cue.sound(), cue.gain(), cue.pitch());
         }
      }

      return null;
   }

   @Nullable
   public static CloverMoveSounds.CastMaster castMaster(String move) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(move)) {
         if (cue.trigger() == MoveSoundTimeline.Trigger.CAST) {
            SoundEvent sound = CloverSounds.move(cue.sound());
            if (sound != null) {
               return new CloverMoveSounds.CastMaster(sound, cue.gain(), cue.pitch());
            }
         }
      }

      return null;
   }

   static void timed(LivingEntity caster, String move, long previous, long now) {
      timed(caster, move, previous, now, caster.yBodyRot);
   }

   static void timed(LivingEntity caster, String move, long previous, long now, float facing) {
      if (move.equals("scroll_steel_bulwark")) {
         now = Math.min(now, 20L);
      }

      if (move.equals("tome_confinement") || move.equals("tome_binding") || move.equals("tome_reversal")) {
         now = Math.min(now, 18L);
      }

      if (move.equals("scroll_skyward_gale")) {
         now = Math.min(now, 33L);
      }

      if (move.equals("scroll_mirror_masquerade")) {
         now = Math.min(now, 33L);
      }

      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(encounterScore(caster, move))) {
         if (cue.crossed(previous, now)) {
            if (cue.trigger() == MoveSoundTimeline.Trigger.TICK) {
               play(caster, caster.position().add(0.0, 1.0, 0.0), cue);
            } else if (cue.trigger() == MoveSoundTimeline.Trigger.FLOOR) {
               double yaw = Math.toRadians(facing);
               Vec3 point = caster.position()
                  .add(-Math.sin(yaw) * cue.forward() - Math.cos(yaw) * cue.right(), 0.0, Math.cos(yaw) * cue.forward() - Math.sin(yaw) * cue.right());
               BlockHitResult floor = caster.level()
                  .clip(new ClipContext(point.add(0.0, 0.45, 0.0), point.add(0.0, -0.35, 0.0), Block.COLLIDER, Fluid.NONE, caster));
               if (floor.getType() == Type.BLOCK) {
                  play(caster, floor.getLocation(), cue);
               }
            }
         }
      }
   }

   private static String encounterScore(LivingEntity caster, String move) {
      return usesBanditScore(caster, move) ? "road/" + move : move;
   }

   public static boolean usesBanditScore(LivingEntity caster, String move) {
      if (!move.equals("hage_three_leaf_mana_bolt") && !move.equals("bandit_mana_lash")) {
         return false;
      } else {
         String kit = Combat.claimOf(caster).kit();
         return kit.equals("bandit") || kit.equals("bandit_leader") || FighterLooks.road(kit);
      }
   }

   public static void contact(LivingEntity caster, String move, Vec3 point) {
      triggered(caster, encounterScore(caster, move), MoveSoundTimeline.Trigger.CONTACT, point);
      if ("asta_demon_slayer_dash_slash".equals(move)) {
         DashContactPayload.send(caster, point);
      }
   }

   public static void gustPush(LivingEntity caster, Vec3 point, boolean touchdown) {
      String sound = touchdown ? "road/mage_gust_push_land" : "road/mage_gust_push_shove";

      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of("mage_gust_push")) {
         if (sound.equals(cue.sound())) {
            play(caster, point, cue);
         }
      }
   }

   static void comboContact(LivingEntity fighter, String step, int hitTick, Vec3 at) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(step)) {
         if (cue.trigger() == MoveSoundTimeline.Trigger.CONTACT && cue.tick() == hitTick) {
            play(fighter, at, cue);
         }
      }
   }

   static void landed(LivingEntity caster, String move) {
      triggered(caster, move, MoveSoundTimeline.Trigger.LANDING, caster.position());
   }

   private static void triggered(LivingEntity caster, String move, MoveSoundTimeline.Trigger trigger, Vec3 point) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(move)) {
         if (cue.trigger() == trigger) {
            play(caster, point, cue);
         }
      }
   }

   public static void timedAt(LivingEntity caster, String move, Vec3 point, double previous, double now, Predicate<String> keep) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(move)) {
         if (cue.trigger() == MoveSoundTimeline.Trigger.TICK && cue.tick() > previous && cue.tick() <= now && keep.test(cue.sound())) {
            play(caster, point, cue);
         }
      }
   }

   public static void cueAt(LivingEntity caster, String move, String sound, Vec3 point) {
      for (MoveSoundTimeline.Cue cue : MoveSoundTimeline.of(move)) {
         if (cue.sound().equals(sound)) {
            play(caster, point, cue);
            return;
         }
      }
   }

   private static void play(LivingEntity caster, Vec3 point, MoveSoundTimeline.Cue cue) {
      SoundEvent sound = CloverSounds.move(cue.sound());
      if (sound != null && caster.level() instanceof ServerLevel level) {
         timedCues++;
         CloverPlayerSounds.play(level, caster, point, sound, caster instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL, cue.gain(), cue.pitch());
      }
   }

   public record CastMaster(SoundEvent sound, float gain, float pitch) {
   }

   public record HitSound(String key, float gain, float pitch) {
   }
}
