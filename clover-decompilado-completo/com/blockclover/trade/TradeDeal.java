package com.blockclover.trade;

import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.RoadTrinkets;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

public record TradeDeal(String id, long time, TradeDeal.Half a, TradeDeal.Half b) {
   static final Codec<TradeDeal> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(TradeDeal::id),
            Codec.LONG.fieldOf("time").forGetter(TradeDeal::time),
            TradeDeal.Half.CODEC.fieldOf("a").forGetter(TradeDeal::a),
            TradeDeal.Half.CODEC.fieldOf("b").forGetter(TradeDeal::b)
         )
         .apply(i, TradeDeal::new)
   );

   boolean involves(UUID player) {
      return this.a.player.equals(player) || this.b.player.equals(player);
   }

   private TradeDeal.Half given(UUID player) {
      return this.a.player.equals(player) ? this.a : this.b;
   }

   private TradeDeal.Half taken(UUID player) {
      return this.a.player.equals(player) ? this.b : this.a;
   }

   public List<RoadTrinkets.Owned> receives(UUID player) {
      TradeDeal.Half from = this.taken(player);
      List<RoadTrinkets.Owned> out = new ArrayList<>();

      for (int i = 0; i < from.trinkets.size(); i++) {
         RoadTrinkets.Owned o = from.trinkets.get(i);
         out.add(
            o.id().startsWith("road:")
               ? new RoadTrinkets.Owned("t:" + this.id + ":" + (from == this.a ? "a" : "b") + i, o.base(), o.rarity(), o.bound(), o.source())
               : o
         );
      }

      return out;
   }

   public List<TradeRules.Food> receivesFood(UUID player) {
      return this.taken(player).food;
   }

   FarmBasket afterGiving(UUID player, FarmBasket basket) {
      for (TradeRules.Food f : this.given(player).food) {
         basket = basket.takeById(f.item(), f.count());
      }

      return basket;
   }

   int withoutRoom(UUID player, FarmBasket basket) {
      int left = 0;

      for (TradeRules.Food f : this.taken(player).food) {
         FarmBasket.AddResult added = basket.withAdded(f.item(), f.count());
         left += f.count() - added.added();
         basket = added.basket();
      }

      return left;
   }

   TradeDeal.Holder apply(UUID player, TradeDeal.Holder was, Set<String> pending) {
      if (was.state.applied().contains(this.id)) {
         return was;
      } else {
         RoadTrinkets.Collection trinkets = was.trinkets;

         for (RoadTrinkets.Owned o : this.given(player).trinkets) {
            trinkets = trinkets.without(o.id());
         }

         for (RoadTrinkets.Owned o : this.receives(player)) {
            if (trinkets.piece(o.id()) == null) {
               trinkets = trinkets.plus(o);
            }
         }

         FarmBasket basket = this.afterGiving(player, was.basket);
         List<TradeRules.Food> owed = new ArrayList<>(was.state.owed());

         for (TradeRules.Food f : this.taken(player).food) {
            FarmBasket.AddResult added = basket.withAdded(f.item(), f.count());
            basket = added.basket();
            if (added.added() < f.count()) {
               owed.add(new TradeRules.Food(f.item(), f.count() - added.added()));
            }
         }

         return new TradeDeal.Holder(trinkets, basket, was.state.with(this.id, pending, owed));
      }
   }

   static TradeDeal.Holder deliver(TradeDeal.Holder was) {
      FarmBasket basket = was.basket;
      List<TradeRules.Food> left = new ArrayList<>();

      for (TradeRules.Food f : was.state.owed()) {
         FarmBasket.AddResult added = basket.withAdded(f.item(), f.count());
         basket = added.basket();
         if (added.added() < f.count()) {
            left.add(new TradeRules.Food(f.item(), f.count() - added.added()));
         }
      }

      return left.equals(was.state.owed()) ? was : new TradeDeal.Holder(was.trinkets, basket, new TradeState(was.state.applied(), left));
   }

   public record Half(UUID player, String name, List<RoadTrinkets.Owned> trinkets, List<TradeRules.Food> food) {
      static final Codec<TradeDeal.Half> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(TradeDeal.Half::player),
               Codec.STRING.fieldOf("name").forGetter(TradeDeal.Half::name),
               RoadTrinkets.Owned.CODEC.listOf().fieldOf("trinkets").forGetter(TradeDeal.Half::trinkets),
               TradeState.FOOD.listOf().fieldOf("food").forGetter(TradeDeal.Half::food)
            )
            .apply(i, TradeDeal.Half::new)
      );

      public Half(UUID player, String name, List<RoadTrinkets.Owned> trinkets, List<TradeRules.Food> food) {
         trinkets = List.copyOf(trinkets);
         food = List.copyOf(food);
         this.player = player;
         this.name = name;
         this.trinkets = trinkets;
         this.food = food;
      }
   }

   public record Holder(RoadTrinkets.Collection trinkets, FarmBasket basket, TradeState state) {
   }
}
