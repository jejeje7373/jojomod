package com.blockclover.farming;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class FoodWheelRules {
   public static final int PAGE = 8;
   public static final double DEAD_ZONE = 30.0;
   public static final long HOLD_MS = 180L;
   public static final int OFFHAND = 40;

   private FoodWheelRules() {
   }

   public static List<FoodWheelRules.Entry> entries(List<String> basket, Map<String, FarmCatalog.Item> catalog, List<FoodWheelRules.Stack> stacks) {
      List<FarmBasket.Slot> singleSlots = new ArrayList<>(basket.size());

      for (String id : basket) {
         singleSlots.add(new FarmBasket.Slot(id, 1));
      }

      return entriesFromSlots(singleSlots, catalog, stacks);
   }

   public static List<FoodWheelRules.Entry> entriesFromSlots(
      List<FarmBasket.Slot> basket, Map<String, FarmCatalog.Item> catalog, List<FoodWheelRules.Stack> stacks
   ) {
      Map<Object, FoodWheelRules.Entry> out = new LinkedHashMap<>();

      for (int slot = 0; slot < basket.size(); slot++) {
         FarmBasket.Slot s = basket.get(slot);
         FarmCatalog.Item item = catalog.get(s.item());
         if (item != null && item.hunger() > 0 && s.count() > 0) {
            FoodWheelRules.Entry had = out.get(s.item());
            out.put(
               s.item(),
               had == null
                  ? new FoodWheelRules.Entry(true, slot, s.item(), s.count(), item.hunger(), item.saturation(), item.healing(), false)
                  : new FoodWheelRules.Entry(true, had.slot(), s.item(), had.count() + s.count(), had.hunger(), had.saturation(), had.healing(), false)
            );
         }
      }

      List<FoodWheelRules.Stack> ordered = new ArrayList<>(stacks);
      ordered.sort(Comparator.comparingInt(sx -> order(sx.slot())));

      for (FoodWheelRules.Stack s : ordered) {
         if (s.count() > 0) {
            Object key = List.of("inventory", (String)s.same());
            FoodWheelRules.Entry had = out.get(key);
            out.put(
               key,
               had == null
                  ? new FoodWheelRules.Entry(false, s.slot(), s.id(), s.count(), s.hunger(), s.saturation(), 0.0F, s.always())
                  : new FoodWheelRules.Entry(false, had.slot(), had.id(), had.count() + s.count(), had.hunger(), had.saturation(), 0.0F, had.always())
            );
         }
      }

      return List.copyOf(out.values());
   }

   static int order(int slot) {
      return slot < 9 ? slot : (slot == 40 ? 9 : slot + 1);
   }

   public static int pages(int n) {
      return Math.max(1, (n + 8 - 1) / 8);
   }

   public static int pageSize(int n, int page) {
      return Math.max(0, Math.min(8, n - page * 8));
   }

   public static double angle(int i, int n) {
      return (Math.PI * 2) * i / n;
   }

   public static int sector(double dx, double dy, int n) {
      if (n > 0 && !(dx * dx + dy * dy < 900.0)) {
         double turn = Math.atan2(dx, -dy) / (Math.PI * 2);
         return Math.floorMod((int)Math.floor(turn * n + 0.5), n);
      } else {
         return -1;
      }
   }

   public static int rotate(int selected, int dir, int n) {
      if (n <= 0) {
         return -1;
      } else {
         return selected < 0 ? (dir > 0 ? 0 : n - 1) : Math.floorMod(selected + dir, n);
      }
   }

   public static int flip(int page, int dir, int n) {
      return Math.floorMod(page + dir, pages(n));
   }

   public static int tapPick(
      List<FoodWheelRules.Entry> entries,
      @Nullable FoodWheelRules.Food last,
      List<FoodWheelRules.Food> order,
      Predicate<FoodWheelRules.Entry> edible,
      Predicate<FoodWheelRules.Entry> risky
   ) {
      int start = -1;

      for (int i = entries.size() - 1; i >= 0; i--) {
         if (entries.get(i).food().equals(last) && (start < 0 || edible.test(entries.get(i)) || !edible.test(entries.get(start)))) {
            start = i;
         }
      }

      if (start >= 0 && edible.test(entries.get(start))) {
         return start;
      } else {
         List<FoodWheelRules.Food> now = entries.stream().map(FoodWheelRules.Entry::food).toList();

         for (int ix = last == null ? 0 : order.indexOf(last) + 1; start < 0 && ix > 0 && ix < order.size(); ix++) {
            start = now.indexOf(order.get(ix));
         }

         for (int k = 0; k < entries.size(); k++) {
            int ix = (Math.max(0, start) + k) % entries.size();
            if (edible.test(entries.get(ix)) && !risky.test(entries.get(ix))) {
               return ix;
            }
         }

         return -1;
      }
   }

   public static FoodWheelRules.Preview preview(FoodWheelRules.Entry e, int food, float saturation, float health, float maxHealth, boolean busy) {
      return preview(e, food, saturation, health, maxHealth, busy, false);
   }

   public static FoodWheelRules.Preview preview(
      FoodWheelRules.Entry e, int food, float saturation, float health, float maxHealth, boolean busy, boolean cooling
   ) {
      int after = Math.min(20, food + e.hunger());
      float heal = Math.max(0.0F, Math.min(e.healing(), maxHealth - health));
      boolean hungry = food < 20;
      FoodWheelRules.Block block = busy
         ? FoodWheelRules.Block.BUSY
         : (
            !hungry && !e.always() && !(heal > 0.0F)
               ? (e.healing() > 0.0F ? FoodWheelRules.Block.RECOVERED : FoodWheelRules.Block.FULL)
               : (cooling ? FoodWheelRules.Block.COOLDOWN : FoodWheelRules.Block.NONE)
         );
      return new FoodWheelRules.Preview(food, after - food, Math.max(0.0F, Math.min((float)after, saturation + e.saturation()) - saturation), heal, block);
   }

   public static enum Block {
      NONE,
      FULL,
      RECOVERED,
      BUSY,
      COOLDOWN;
   }

   public record Entry(boolean basket, int slot, String id, int count, int hunger, float saturation, float healing, boolean always) {
      public FoodWheelRules.Food food() {
         return new FoodWheelRules.Food(this.basket, this.id);
      }
   }

   public record Food(boolean basket, String id) {
   }

   public record Meal(int hand, int from) {
      public static final MapCodec<FoodWheelRules.Meal> CODEC = RecordCodecBuilder.mapCodec(
         i -> i.group(
               Codec.intRange(0, 40).fieldOf("hand").forGetter(FoodWheelRules.Meal::hand),
               Codec.intRange(0, 40).fieldOf("from").forGetter(FoodWheelRules.Meal::from)
            )
            .apply(i, FoodWheelRules.Meal::new)
      );

      public <T> void swap(IntFunction<T> get, BiConsumer<Integer, T> set) {
         if (this.hand != this.from) {
            T held = get.apply(this.hand);
            set.accept(this.hand, get.apply(this.from));
            set.accept(this.from, held);
         }
      }
   }

   public record Preview(int food, int gain, float saturation, float heal, FoodWheelRules.Block block) {
   }

   public record Stack(int slot, String id, Object same, int count, int hunger, float saturation, boolean always) {
   }
}
