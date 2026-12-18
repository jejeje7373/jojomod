package com.blockclover.relic.reward;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record ScrollRewardState(int crateMisses, List<String> pending, List<String> firstClears) {
   public static final ScrollRewardState EMPTY = new ScrollRewardState(0, List.of(), List.of());
   public static final MapCodec<ScrollRewardState> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("crateMisses", 0).forGetter(ScrollRewardState::crateMisses),
            Codec.STRING.listOf().optionalFieldOf("pending", List.of()).forGetter(ScrollRewardState::pending),
            Codec.STRING.listOf().optionalFieldOf("firstClears", List.of()).forGetter(ScrollRewardState::firstClears)
         )
         .apply(i, ScrollRewardState::new)
   );

   public ScrollRewardState(int crateMisses, List<String> pending, List<String> firstClears) {
      pending = List.copyOf(pending);
      firstClears = List.copyOf(firstClears);
      this.crateMisses = crateMisses;
      this.pending = pending;
      this.firstClears = firstClears;
   }

   public ScrollRewardState withMisses(int misses) {
      return new ScrollRewardState(Math.max(0, misses), this.pending, this.firstClears);
   }

   public ScrollRewardState plusPending(String scroll) {
      List<String> next = new ArrayList<>(this.pending);
      next.add(scroll);
      return new ScrollRewardState(this.crateMisses, next, this.firstClears);
   }

   Map<String, Integer> pendingCounts() {
      Map<String, Integer> counts = new LinkedHashMap<>();

      for (String id : this.pending) {
         counts.merge(id, 1, Integer::sum);
      }

      return counts;
   }

   Map<String, Integer> owned(Map<String, Integer> stored) {
      if (this.pending.isEmpty()) {
         return stored;
      } else {
         Map<String, Integer> out = new HashMap<>(stored);
         this.pendingCounts().forEach((id, count) -> out.merge(id, count, (a, b) -> (int)Math.min(2147483647L, (long)a.intValue() + b.intValue())));
         return out;
      }
   }

   ScrollRewardState delivered(Set<String> ids) {
      return new ScrollRewardState(this.crateMisses, this.pending.stream().filter(id -> !ids.contains(id)).toList(), this.firstClears);
   }

   public ScrollRewardState cleared(String encounter) {
      if (this.firstClears.contains(encounter)) {
         return this;
      } else {
         List<String> next = new ArrayList<>(this.firstClears);
         next.add(encounter);
         return new ScrollRewardState(this.crateMisses, this.pending, next);
      }
   }
}
