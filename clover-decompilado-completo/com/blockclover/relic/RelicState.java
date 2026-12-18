package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

public record RelicState(
   String equippedTome,
   Map<String, Integer> ownedTomes,
   long tomeReadyAt,
   String equippedScroll,
   long scrollReadyAt,
   Map<String, RelicState.Lockout> lockouts,
   List<RelicState.PendingPick> picks,
   Set<String> seenScrolls,
   Map<String, Integer> counts
) {
   public static final int SCHEMA = 2;
   public static final int MAX_PICKS = 16;
   public static final RelicState EMPTY = new RelicState("", Map.of(), 0L, "", 0L, Map.of(), List.of(), Set.of(), Map.of());
   public static final Codec<RelicState> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            RelicCodecs.schema(2).optionalFieldOf("schema", 1).forGetter(s -> 2),
            Codec.STRING.optionalFieldOf("tome", "").forGetter(RelicState::equippedTome),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("owned", Map.of()).forGetter(RelicState::ownedTomes),
            Codec.LONG.optionalFieldOf("tomeReadyAt", 0L).forGetter(RelicState::tomeReadyAt),
            Codec.STRING.optionalFieldOf("scroll", "").forGetter(RelicState::equippedScroll),
            Codec.LONG.optionalFieldOf("scrollReadyAt", 0L).forGetter(RelicState::scrollReadyAt),
            Codec.unboundedMap(Codec.STRING, RelicState.Lockout.CODEC).optionalFieldOf("lockouts", Map.of()).forGetter(RelicState::lockouts),
            RelicState.PendingPick.CODEC.listOf().optionalFieldOf("picks", List.of()).forGetter(RelicState::picks),
            Codec.STRING
               .listOf()
               .xmap(l -> new TreeSet(l), s -> List.copyOf(new TreeSet(s)))
               .optionalFieldOf("seenScrolls", Set.of())
               .forGetter(RelicState::seenScrolls),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE)).optionalFieldOf("counts", Map.of()).forGetter(RelicState::counts)
         )
         .apply(
            i,
            (schema, tome, owned, tomeAt, scroll, scrollAt, locks, picks, seen, counts) -> new RelicState(
               tome, owned, tomeAt, scroll, scrollAt, locks, picks, seen, counts
            )
         )
   );

   public RelicState(
      String equippedTome,
      Map<String, Integer> ownedTomes,
      long tomeReadyAt,
      String equippedScroll,
      long scrollReadyAt,
      Map<String, RelicState.Lockout> lockouts,
      List<RelicState.PendingPick> picks,
      Set<String> seenScrolls,
      Map<String, Integer> counts
   ) {
      equippedTome = equippedTome == null ? "" : equippedTome;
      equippedScroll = equippedScroll == null ? "" : equippedScroll;
      ownedTomes = Map.copyOf(ownedTomes);
      lockouts = Map.copyOf(lockouts);
      picks = List.copyOf(picks);
      seenScrolls = seenScrolls == null ? Set.of() : Set.copyOf(seenScrolls);
      if (!counts.keySet().containsAll(ownedTomes.keySet())) {
         HashMap<String, Integer> restored = new HashMap<>(counts);

         for (String id : ownedTomes.keySet()) {
            restored.putIfAbsent(id, 1);
         }

         counts = restored;
      }

      counts = Map.copyOf(counts);
      this.equippedTome = equippedTome;
      this.ownedTomes = ownedTomes;
      this.tomeReadyAt = tomeReadyAt;
      this.equippedScroll = equippedScroll;
      this.scrollReadyAt = scrollReadyAt;
      this.lockouts = lockouts;
      this.picks = picks;
      this.seenScrolls = seenScrolls;
      this.counts = counts;
   }

   public int count(String id) {
      return this.counts.getOrDefault(id, 0);
   }

   public RelicState grant(String id, int amount) {
      if (RelicDefs.snake(id) && amount > 0 && amount <= Integer.MAX_VALUE - this.count(id)) {
         HashMap<String, Integer> next = new HashMap<>(this.counts);
         next.put(id, this.count(id) + amount);
         if (id.startsWith("tome_")) {
            HashMap<String, Integer> owned = new HashMap<>(this.ownedTomes);
            owned.putIfAbsent(id, 1);
            String equipped = this.equippedTome.isEmpty() && !this.owns(id) ? id : this.equippedTome;
            return new RelicState(equipped, owned, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, this.seenScrolls, next);
         } else if (!id.startsWith("scroll_")) {
            return this;
         } else {
            HashSet<String> seen = new HashSet<>(this.seenScrolls);
            seen.add(id);
            return new RelicState(
               this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, seen, next
            );
         }
      } else {
         return this;
      }
   }

   RelicState spendScroll(String id) {
      if (id.startsWith("scroll_") && this.count(id) > 0) {
         HashMap<String, Integer> next = new HashMap<>(this.counts);
         if (this.count(id) == 1) {
            next.remove(id);
         } else {
            next.put(id, this.count(id) - 1);
         }

         return new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, this.seenScrolls, next
         );
      } else {
         return this;
      }
   }

   public RelicState seeScroll(String id) {
      if (id != null && !id.isEmpty() && !this.seenScrolls.contains(id)) {
         HashSet<String> seen = new HashSet<>(this.seenScrolls);
         seen.add(id);
         return new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, seen, this.counts
         );
      } else {
         return this;
      }
   }

   public String equipped(Slot slot) {
      return slot == Slot.TOME ? this.equippedTome : (slot == Slot.SCROLL ? this.equippedScroll : "");
   }

   public RelicState equip(Slot slot, String id) {
      return switch (slot) {
         case TOME -> new RelicState(
            id, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, this.seenScrolls, this.counts
         );
         case SCROLL -> new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, id, this.scrollReadyAt, this.lockouts, this.picks, this.seenScrolls, this.counts
         );
         case GRIMOIRE -> this;
      };
   }

   public boolean owns(String tome) {
      return this.ownedTomes.containsKey(tome);
   }

   public RelicState grantTome(String tome) {
      return this.owns(tome) ? this : this.grant(tome, 1);
   }

   public RelicState startCooldown(Slot slot, long now, int ticks) {
      long at = now + Math.max(0, ticks);

      return switch (slot) {
         case TOME -> new RelicState(
            this.equippedTome, this.ownedTomes, at, this.equippedScroll, this.scrollReadyAt, this.lockouts, this.picks, this.seenScrolls, this.counts
         );
         case SCROLL -> new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, at, this.lockouts, this.picks, this.seenScrolls, this.counts
         );
         case GRIMOIRE -> this;
      };
   }

   public long readyAt(Slot slot) {
      return slot == Slot.TOME ? this.tomeReadyAt : (slot == Slot.SCROLL ? this.scrollReadyAt : 0L);
   }

   public boolean isReady(Slot slot, long now) {
      return now >= this.readyAt(slot);
   }

   public long cooldownLeft(Slot slot, long now) {
      return Math.max(0L, this.readyAt(slot) - now);
   }

   public RelicState lockout(String dungeon, long untilEpochMs, RelicState.Reason reason) {
      RelicState.Lockout old = this.lockouts.get(dungeon);
      if (old != null && old.untilEpochMs() >= untilEpochMs) {
         return this;
      } else {
         HashMap<String, RelicState.Lockout> next = new HashMap<>(this.lockouts);
         next.put(dungeon, new RelicState.Lockout(untilEpochMs, reason));
         return new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, next, this.picks, this.seenScrolls, this.counts
         );
      }
   }

   public Optional<RelicState.Lockout> lockedOut(String dungeon, long nowEpochMs) {
      RelicState.Lockout l = this.lockouts.get(dungeon);
      return l != null && l.untilEpochMs() > nowEpochMs ? Optional.of(l) : Optional.empty();
   }

   public RelicState expireLockouts(long nowEpochMs) {
      if (this.lockouts.values().stream().allMatch(l -> l.untilEpochMs() > nowEpochMs)) {
         return this;
      } else {
         HashMap<String, RelicState.Lockout> next = new HashMap<>(this.lockouts);
         next.values().removeIf(l -> l.untilEpochMs() <= nowEpochMs);
         return new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, next, this.picks, this.seenScrolls, this.counts
         );
      }
   }

   public RelicState addPick(RelicState.PendingPick pick) {
      if (!pick.options().isEmpty() && !this.pick(pick.pickId()).isPresent()) {
         ArrayList<RelicState.PendingPick> next = new ArrayList<>(this.picks);
         next.add(pick);

         while (next.size() > 16) {
            next.removeFirst();
         }

         return new RelicState(
            this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, next, this.seenScrolls, this.counts
         );
      } else {
         return this;
      }
   }

   public Optional<RelicState.PendingPick> pick(String pickId) {
      return this.picks.stream().filter(p -> p.pickId().equals(pickId)).findFirst();
   }

   RelicState withoutPick(String pickId) {
      ArrayList<RelicState.PendingPick> next = new ArrayList<>(this.picks);
      next.removeIf(p -> p.pickId().equals(pickId));
      return new RelicState(
         this.equippedTome, this.ownedTomes, this.tomeReadyAt, this.equippedScroll, this.scrollReadyAt, this.lockouts, next, this.seenScrolls, this.counts
      );
   }

   public record Lockout(long untilEpochMs, RelicState.Reason reason) {
      public static final Codec<RelicState.Lockout> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.LONG.fieldOf("until").forGetter(RelicState.Lockout::untilEpochMs),
               RelicCodecs.enumCodec(RelicState.Reason.class).fieldOf("reason").forGetter(RelicState.Lockout::reason)
            )
            .apply(i, RelicState.Lockout::new)
      );
   }

   public record PendingPick(String pickId, String dungeon, List<String> options) {
      public static final Codec<RelicState.PendingPick> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("id").forGetter(RelicState.PendingPick::pickId),
               Codec.STRING.fieldOf("dungeon").forGetter(RelicState.PendingPick::dungeon),
               Codec.STRING.listOf().fieldOf("options").forGetter(RelicState.PendingPick::options)
            )
            .apply(i, RelicState.PendingPick::new)
      );

      public PendingPick(String pickId, String dungeon, List<String> options) {
         options = List.copyOf(options);
         this.pickId = pickId;
         this.dungeon = dungeon;
         this.options = options;
      }
   }

   public static enum Reason {
      WIN,
      DEATH;
   }
}
