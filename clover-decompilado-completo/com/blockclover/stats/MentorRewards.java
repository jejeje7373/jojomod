package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;

public record MentorRewards(List<Long> ticks) {
   public static final MentorRewards EMPTY = new MentorRewards(List.of());
   public static final MapCodec<MentorRewards> CODEC = Codec.LONG.listOf().optionalFieldOf("ticks", List.of()).xmap(MentorRewards::new, MentorRewards::ticks);

   public MentorRewards(List<Long> ticks) {
      ticks = List.copyOf(ticks);
      this.ticks = ticks;
   }

   MentorRewards claim(long now, long window, int maximum) {
      ArrayList<Long> recent = new ArrayList<>();

      for (long tick : this.ticks) {
         if (now - tick >= 0L && now - tick <= window) {
            recent.add(tick);
         }
      }

      if (recent.size() >= maximum) {
         return this;
      } else {
         recent.add(now);
         return new MentorRewards(recent);
      }
   }
}
