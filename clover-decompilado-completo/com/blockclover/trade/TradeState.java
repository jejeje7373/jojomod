package com.blockclover.trade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public record TradeState(List<String> applied, List<TradeRules.Food> owed) {
   public static final TradeState EMPTY = new TradeState(List.of(), List.of());
   static final int KEPT = 16;
   static final Codec<TradeRules.Food> FOOD = RecordCodecBuilder.create(
      i -> i.group(Codec.STRING.fieldOf("item").forGetter(TradeRules.Food::item), Codec.INT.fieldOf("count").forGetter(TradeRules.Food::count))
         .apply(i, TradeRules.Food::new)
   );
   public static final MapCodec<TradeState> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("applied", List.of()).forGetter(TradeState::applied),
            FOOD.listOf().optionalFieldOf("owed", List.of()).forGetter(TradeState::owed)
         )
         .apply(i, TradeState::new)
   );

   public TradeState(List<String> applied, List<TradeRules.Food> owed) {
      applied = List.copyOf(applied);
      owed = List.copyOf(owed);
      this.applied = applied;
      this.owed = owed;
   }

   TradeState with(String trade, Set<String> pending, List<TradeRules.Food> owed) {
      List<String> next = new ArrayList<>();

      for (int i = 0; i < this.applied.size(); i++) {
         if (i >= this.applied.size() - 16 || pending.contains(this.applied.get(i))) {
            next.add(this.applied.get(i));
         }
      }

      next.add(trade);
      return new TradeState(next, owed);
   }
}
