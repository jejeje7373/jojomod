package com.blockclover.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record LootLedger(Set<String> cleared, List<LootLedger.Earned> earned, Map<String, Integer> rolled) {
   public static final LootLedger NONE = new LootLedger(Set.of(), List.of(), Map.of());
   public static final MapCodec<LootLedger> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("cleared").forGetter(LootLedger::cleared),
            LootLedger.Earned.CODEC.listOf().fieldOf("earned").forGetter(LootLedger::earned),
            Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("rolled").forGetter(LootLedger::rolled)
         )
         .apply(i, LootLedger::new)
   );

   public LootLedger(Set<String> cleared, List<LootLedger.Earned> earned, Map<String, Integer> rolled) {
      cleared = Set.copyOf(cleared);
      earned = List.copyOf(earned);
      rolled = Map.copyOf(rolled);
      this.cleared = cleared;
      this.earned = earned;
      this.rolled = rolled;
   }

   public LootLedger.Result complete(LootSlot slot, int day, double roll) {
      if (!this.cleared.contains(slot.source())) {
         Set<String> c = new HashSet<>(this.cleared);
         c.add(slot.source());
         LootLedger.Earned piece = slot.firstClear() == null ? null : new LootLedger.Earned(slot.source(), false, day, false);
         return new LootLedger.Result(new LootLedger(c, piece == null ? this.earned : this.with(piece), this.rolled), piece);
      } else if (!(slot.repeatChance() <= 0.0) && !Integer.valueOf(day).equals(this.rolled.get(slot.source()))) {
         Map<String, Integer> r = new HashMap<>(this.rolled);
         r.put(slot.source(), day);
         LootLedger.Earned piece = roll < slot.repeatChance() ? new LootLedger.Earned(slot.source(), true, day, false) : null;
         return new LootLedger.Result(new LootLedger(this.cleared, piece == null ? this.earned : this.with(piece), r), piece);
      } else {
         return new LootLedger.Result(this, null);
      }
   }

   public LootLedger allGranted() {
      return new LootLedger(this.cleared, this.earned.stream().map(e -> new LootLedger.Earned(e.source(), e.repeat(), e.day(), true)).toList(), this.rolled);
   }

   private List<LootLedger.Earned> with(LootLedger.Earned piece) {
      List<LootLedger.Earned> e = new ArrayList<>(this.earned);
      e.add(piece);
      return e;
   }

   public record Earned(String source, boolean repeat, int day, boolean granted) {
      static final Codec<LootLedger.Earned> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("source").forGetter(LootLedger.Earned::source),
               Codec.BOOL.fieldOf("repeat").forGetter(LootLedger.Earned::repeat),
               Codec.INT.fieldOf("day").forGetter(LootLedger.Earned::day),
               Codec.BOOL.fieldOf("granted").forGetter(LootLedger.Earned::granted)
            )
            .apply(i, LootLedger.Earned::new)
      );
   }

   public record Result(LootLedger ledger, @Nullable LootLedger.Earned piece) {
   }
}
