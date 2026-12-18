package com.blockclover.stats;

import com.blockclover.scaling.PartyLevelRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import net.minecraft.core.UUIDUtil;

public final class FightLedger {
   private final Map<FightLedger.Affiliation, FightLedger.Contribution> contributors = new HashMap<>();
   private final Map<UUID, FightLedger.Mentor> mentors = new HashMap<>();
   boolean groupEncounter;
   float healthBeforeHit;
   boolean hitPending;
   boolean killingHitCounted;
   boolean paid;
   public static final MapCodec<FightLedger> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            FightLedger.Contribution.CODEC.listOf().optionalFieldOf("contributions", List.of()).forGetter(l -> List.copyOf(l.contributors.values())),
            FightLedger.Mentor.CODEC.listOf().optionalFieldOf("mentors", List.of()).forGetter(l -> List.copyOf(l.mentors.values())),
            Codec.BOOL.optionalFieldOf("paid", false).forGetter(l -> l.paid)
         )
         .apply(i, FightLedger::load)
   );

   private static FightLedger load(List<FightLedger.Contribution> contributions, List<FightLedger.Mentor> mentors, boolean paid) {
      FightLedger ledger = new FightLedger();

      for (FightLedger.Contribution c : contributions) {
         ledger.contributors.put(new FightLedger.Affiliation(c.player, c.group), c);
         ledger.groupEncounter = ledger.groupEncounter | !c.player.equals(c.group);
      }

      for (FightLedger.Mentor mentor : mentors) {
         ledger.mentors.put(mentor.player, mentor);
         ledger.groupEncounter = true;
      }

      ledger.paid = paid;
      return ledger;
   }

   public boolean hasReceipt() {
      return this.paid || !this.contributors.isEmpty() || !this.mentors.isEmpty();
   }

   FightLedger.Contribution contribution(UUID player, UUID group) {
      this.groupEncounter = this.groupEncounter | !player.equals(group);
      return this.contributors.computeIfAbsent(new FightLedger.Affiliation(player, group), id -> new FightLedger.Contribution(player, group, 0.0, 0.0, 0.0));
   }

   public boolean wasMentor(UUID player) {
      return this.mentors.containsKey(player);
   }

   public FightLedger.Mentor mentor(UUID player) {
      return this.mentors.get(player);
   }

   public void mentor(UUID player, int level) {
      this.groupEncounter = true;
      FightLedger.Mentor previous = this.mentors.computeIfAbsent(player, id -> new FightLedger.Mentor(player, level, 0.0, Long.MIN_VALUE));
      previous.effective = Math.min(previous.effective, level);
   }

   boolean qualifies(UUID player) {
      return this.contributors.values().stream().anyMatch(c -> c.player.equals(player) && c.qualifies());
   }

   static boolean storyCredit(boolean publicFight, boolean soloOwner, boolean grouped, boolean qualified) {
      return qualified || !publicFight && soloOwner && !grouped;
   }

   Set<UUID> contributors() {
      return this.contributors.values().stream().map(c -> c.player).collect(Collectors.toSet());
   }

   Map<UUID, Double> shares(Set<UUID> eligible, double minimum, double assist) {
      Map<UUID, Double> byGroup = new HashMap<>();
      Map<UUID, Double> personal = new HashMap<>();
      Map<UUID, Double> result = new HashMap<>();

      for (FightLedger.Contribution entry : this.contributors.values()) {
         byGroup.merge(entry.group, entry.dealt, Double::sum);
         personal.merge(entry.player, entry.dealt, Double::sum);
      }

      UUID winner = byGroup.entrySet()
         .stream()
         .filter(e -> e.getValue() + 1.0E-6 >= minimum)
         .max(Entry.<UUID, Double>comparingByValue().thenComparing(Entry.comparingByKey()))
         .map(Entry::getKey)
         .orElse(null);
      if (winner != null) {
         List<FightLedger.Contribution> group = this.contributors.values().stream().filter(cx -> cx.group.equals(winner)).toList();
         FightLedger.Contribution earner = group.stream()
            .filter(cx -> !this.wasMentor(cx.player) && cx.qualifies() && eligible.contains(cx.player))
            .max(Comparator.<FightLedger.Contribution>comparingDouble(cx -> cx.dealt).thenComparing(cx -> cx.player))
            .orElse(null);

         for (FightLedger.Contribution c : group) {
            if (eligible.contains(c.player) && c.qualifies()) {
               result.put(c.player, this.wasMentor(c.player) ? PartyLevelRules.TERMS.helperShare() : (earner == c ? 1.0 : assist));
            }
         }
      }

      personal.forEach((id, dealt) -> {
         if (eligible.contains(id) && dealt + 1.0E-6 >= minimum) {
            result.put(id, this.wasMentor(id) ? PartyLevelRules.TERMS.helperShare() : 1.0);
         }
      });
      return result;
   }

   double takenBy(UUID player) {
      return this.contributors.values().stream().filter(c -> c.player.equals(player)).mapToDouble(c -> c.takenHp).sum();
   }

   private record Affiliation(UUID player, UUID group) {
   }

   static final class Contribution {
      final UUID player;
      final UUID group;
      double dealt;
      double defended;
      double takenHp;
      private static final Codec<FightLedger.Contribution> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               UUIDUtil.CODEC.fieldOf("player").forGetter(c -> c.player),
               UUIDUtil.CODEC.fieldOf("party").forGetter(c -> c.group),
               Codec.DOUBLE.fieldOf("dealt").forGetter(c -> c.dealt),
               Codec.DOUBLE.fieldOf("defended").forGetter(c -> c.defended),
               Codec.DOUBLE.fieldOf("taken_hp").forGetter(c -> c.takenHp)
            )
            .apply(i, FightLedger.Contribution::new)
      );

      Contribution(UUID player, UUID group, double dealt, double defended, double takenHp) {
         this.player = player;
         this.group = group;
         this.dealt = dealt;
         this.defended = defended;
         this.takenHp = takenHp;
      }

      boolean qualifies() {
         return Math.max(this.dealt, this.defended) >= PartyLevelRules.TERMS.minimumContribution();
      }
   }

   public static final class Mentor {
      final UUID player;
      public int effective;
      public final PartyLevelRules.Budget budget;
      private static final Codec<FightLedger.Mentor> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               UUIDUtil.CODEC.fieldOf("player").forGetter(m -> m.player),
               Codec.INT.fieldOf("level").forGetter(m -> m.effective),
               Codec.DOUBLE.fieldOf("remaining").forGetter(m -> m.budget.remaining()),
               Codec.LONG.fieldOf("world_tick").forGetter(m -> m.budget.lastTick())
            )
            .apply(i, FightLedger.Mentor::new)
      );

      Mentor(UUID player, int effective, double remaining, long worldTick) {
         this.player = player;
         this.effective = effective;
         this.budget = new PartyLevelRules.Budget(remaining, worldTick);
      }
   }
}
