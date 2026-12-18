package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.Encounters;
import com.blockclover.registry.CloverSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class RevchiEncounterCast {
   private final CloverPerson caster;
   private final long start;
   private final RevchiChainSweep<LivingEntity> sweep;
   private final CloverRevchiScore.Score score;
   private final List<RevchiEncounterCast.SoundTail> tails = new ArrayList<>();
   private int boundId = -1;
   private Map<LivingEntity, RevchiEncounterCast.Sample> previous = Map.of();
   private int previousAge = -1;

   RevchiEncounterCast(CloverPerson caster, String move, long start) {
      this.caster = caster;
      this.start = start;
      this.sweep = new RevchiChainSweep<>(move);
      this.score = CloverRevchiScore.BANK.scores().get(move);
      this.publish();
   }

   void contactSound(LivingEntity target, int beat) {
      if (!this.caster.isSilent()) {
         long now = this.caster.level().getGameTime();

         for (CloverRevchiScore.Cue cue : this.score.cues()) {
            if (cue.contactBeat() != null && cue.contactBeat() == beat) {
               long delay = Math.round(cue.tick() - beat);
               if (delay == 0L) {
                  this.play(target, cue);
               } else {
                  this.tails.add(new RevchiEncounterCast.SoundTail(now + delay, target, cue));
               }
            }
         }
      }
   }

   void soundTick(long now) {
      if (!this.tails.isEmpty()) {
         this.tails
            .removeIf(
               tail -> {
                  if (tail.due() > now) {
                     return false;
                  } else {
                     if (!this.caster.isSilent()
                        && tail.target().isAlive()
                        && tail.target().level() == this.caster.level()
                        && CloverRevchiCombat.isChainBound(tail.target())) {
                        this.play(tail.target(), tail.cue());
                     }

                     return true;
                  }
               }
            );
      }
   }

   private void play(LivingEntity target, CloverRevchiScore.Cue cue) {
      SoundEvent sound = CloverSounds.move(cue.sound());
      if (sound != null && this.caster.level() instanceof ServerLevel level) {
         Vec3 at = target.getBoundingBox().getCenter();
         FightCueOrigin.sound(level, this.caster, at, sound, SoundSource.NEUTRAL, cue.gain(), cue.pitch());
      }
   }

   void lock(CastStartPayload locked) {
      this.sweep.lock(locked);
   }

   void bind(LivingEntity target) {
      this.boundId = target.getId();
      this.publish();
   }

   void spend(int mask) {
      this.sweep.spend(mask);
      this.publish();
   }

   private void publish() {
      this.caster.setRevchiChainState(this.start, this.sweep.spent(), this.boundId);
   }

   static boolean eligible(LivingEntity caster, LivingEntity victim) {
      if (victim != caster && victim.isAlive() && Combat.canHarm(caster, victim) && !caster.isAlliedTo(victim)) {
         UUID owner = Combat.claimOf(caster).owner();
         if (owner == null) {
            return !CloverLotusCombat.ally(caster, victim);
         } else if (victim instanceof Player) {
            return FightGroups.canInteract(caster, victim);
         } else {
            FighterClaim claim = Combat.claimOf(victim);
            return RevchiChainSweep.inParty(owner, victim.getUUID(), false, claim.owner(), claim.kit());
         }
      } else {
         return false;
      }
   }

   List<RevchiChainSweep.Contact<LivingEntity>> contacts(ServerLevel level, int age, @Nullable LivingEntity preferred) {
      AABB bounds = this.sweep.bounds();
      if (bounds != null && this.sweep.active(age)) {
         List<LivingEntity> candidates = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, bounds.inflate(8.0), e -> eligible(this.caster, e)));
         UUID owner = Combat.claimOf(this.caster).owner();
         if (owner != null) {
            for (ServerPlayer member : FightGroups.participants(this.caster)) {
               if (!candidates.contains(member) && eligible(this.caster, member)) {
                  candidates.add(member);
               }
            }

            for (Mob ally : Encounters.companions(owner, this.caster)) {
               if (ally.level() == level && !candidates.contains(ally) && eligible(this.caster, ally)) {
                  candidates.add(ally);
               }
            }
         }

         List<RevchiChainSweep.Body<LivingEntity>> bodies = new ArrayList<>(candidates.size());
         Map<LivingEntity, RevchiEncounterCast.Sample> next = new HashMap<>();

         for (LivingEntity victim : candidates) {
            int revision = ((DiscontinuousMovement)victim).blockclover$movementRevision();
            RevchiEncounterCast.Sample last = this.previousAge == age - 1 ? this.previous.get(victim) : null;
            Vec3 from = last != null && last.revision == revision ? last.at : victim.oldPosition();
            bodies.add(RevchiChainSweep.Body.moved(victim, victim.getId(), victim.getBoundingBox(), victim.position().subtract(from)));
            next.put(victim, new RevchiEncounterCast.Sample(victim.position(), revision));
         }

         this.previous = next;
         this.previousAge = age;
         return this.sweep
            .contacts(
               age, bodies, preferred, (path, to) -> path.obstruction(level, this.caster, to), (fromx, to) -> SpellClip.clear(level, fromx, to, this.caster)
            );
      } else {
         return List.of();
      }
   }

   boolean consume(RevchiChainSweep.Contact<LivingEntity> hit) {
      if (eligible(this.caster, hit.victim()) && this.sweep.consume(hit)) {
         this.publish();
         return CloverNoelleCombat.intercept(this.caster, this.caster.getEyePosition(), hit.victim().getBoundingBox().getCenter(), "spell") == null;
      } else {
         return false;
      }
   }

   private record Sample(Vec3 at, int revision) {
   }

   private record SoundTail(long due, LivingEntity target, CloverRevchiScore.Cue cue) {
   }
}
