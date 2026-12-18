package com.blockclover.farming;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record FarmBasket(int schema, List<FarmBasket.Slot> slots, int visits, String pending) {
   public static final FarmBasket EMPTY = new FarmBasket(1, List.of(), 0);
   public static final MapCodec<FarmBasket> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.INT.optionalFieldOf("schema", 1).forGetter(FarmBasket::schema),
            Codec.STRING.listOf().optionalFieldOf("portions", List.of()).forGetter(FarmBasket::slotItems),
            Codec.INT.listOf().optionalFieldOf("counts", List.of()).forGetter(FarmBasket::slotCounts),
            Codec.INT.optionalFieldOf("visits", 0).forGetter(FarmBasket::visits),
            Codec.STRING.optionalFieldOf("pending", "").forGetter(FarmBasket::pending)
         )
         .apply(instance, (schema, portions, counts, visits, pending) -> decode(schema, portions, counts, visits).withPending(pending))
   );

   public FarmBasket(int schema, List<FarmBasket.Slot> slots, int visits, String pending) {
      if (schema == 1) {
         List<FarmBasket.Slot> clean = new ArrayList<>(Math.min(slots.size(), FarmCatalog.CAPACITY));
         int ingredients = 0;

         for (FarmBasket.Slot s : slots) {
            if (clean.size() >= FarmCatalog.CAPACITY) {
               break;
            }

            FarmCatalog.Item item = FarmCatalog.items().get(s.item());
            if (item != null) {
               int occupied = item.ingredient() ? ingredients : clean.size() - ingredients;
               if (occupied < FarmCatalog.SECTION_SLOTS) {
                  if (item.ingredient()) {
                     ingredients++;
                  }

                  clean.add(s.count() <= FarmCatalog.MAX_STACK ? s : new FarmBasket.Slot(s.item(), FarmCatalog.MAX_STACK));
               }
            }
         }

         slots = List.copyOf(clean);
      } else {
         slots = List.copyOf(slots);
      }

      visits = Math.max(0, visits);
      pending = pending != null && !pending.isEmpty() && FarmCatalog.recipes().containsKey(pending) ? pending : "";
      this.schema = schema;
      this.slots = slots;
      this.visits = visits;
      this.pending = pending;
   }

   public FarmBasket(int schema, List<FarmBasket.Slot> slots, int visits) {
      this(schema, slots, visits, "");
   }

   public static FarmBasket ofSingleSlots(int schema, List<String> portions, int visits) {
      return decode(schema, portions, List.of(), visits);
   }

   public static FarmBasket packed(int visits, List<String> portions) {
      FarmBasket basket = new FarmBasket(1, List.of(), visits);

      for (String id : portions) {
         basket = basket.withAdded(id, 1).basket();
      }

      return basket;
   }

   static FarmBasket decode(int schema, List<String> portions, List<Integer> counts, int visits) {
      List<FarmBasket.Slot> out = new ArrayList<>(Math.min(portions.size(), FarmCatalog.CAPACITY));

      for (int i = 0; i < portions.size(); i++) {
         String id = portions.get(i);
         int raw = i < counts.size() ? counts.get(i) : 1;
         out.add(new FarmBasket.Slot(id, Math.max(1, raw)));
      }

      return new FarmBasket(schema, out, visits);
   }

   public List<String> slotItems() {
      return this.slots.stream().map(FarmBasket.Slot::item).toList();
   }

   public List<Integer> slotCounts() {
      return this.slots.stream().map(FarmBasket.Slot::count).toList();
   }

   public List<String> portions() {
      List<String> out = new ArrayList<>(this.totalPortions());

      for (FarmBasket.Slot s : this.slots) {
         for (int i = 0; i < s.count(); i++) {
            out.add(s.item());
         }
      }

      return List.copyOf(out);
   }

   public boolean isEmpty() {
      return this.slots.isEmpty();
   }

   public int totalPortions() {
      int total = 0;

      for (FarmBasket.Slot s : this.slots) {
         total += s.count();
      }

      return total;
   }

   public int countOf(String id) {
      int total = 0;

      for (FarmBasket.Slot s : this.slots) {
         if (s.item().equals(id)) {
            total += s.count();
         }
      }

      return total;
   }

   public boolean isFull() {
      if (this.slots.size() < FarmCatalog.CAPACITY) {
         return false;
      } else {
         for (FarmBasket.Slot s : this.slots) {
            if (s.count() < FarmCatalog.MAX_STACK) {
               return false;
            }
         }

         return true;
      }
   }

   public int[] pockets() {
      int[] result = new int[FarmCatalog.CAPACITY];
      Arrays.fill(result, -1);
      int ingredient = 0;
      int food = FarmCatalog.SECTION_SLOTS;
      if (this.schema == 1) {
         for (int i = 0; i < this.slots.size(); i++) {
            if (FarmCatalog.items().get(this.slots.get(i).item()).ingredient()) {
               result[ingredient++] = i;
            } else {
               result[food++] = i;
            }
         }
      }

      return result;
   }

   private int freeSlots(String id) {
      boolean ingredient = FarmCatalog.items().get(id).ingredient();
      int free = FarmCatalog.SECTION_SLOTS;

      for (FarmBasket.Slot slot : this.slots) {
         if (FarmCatalog.items().get(slot.item()).ingredient() == ingredient) {
            free--;
         }
      }

      return free;
   }

   public int roomFor(String id) {
      return this.roomFor(id, "", 0);
   }

   public int roomFor(String id, String keptCrop, int kept) {
      if (this.schema == 1 && FarmCatalog.items().containsKey(id)) {
         FarmBasket afterReserve = kept > 0 && !keptCrop.isEmpty() ? this.withAdded(keptCrop, kept).basket() : this;
         int partial = 0;

         for (FarmBasket.Slot s : afterReserve.slots) {
            if (s.item().equals(id)) {
               partial += Math.max(0, FarmCatalog.MAX_STACK - s.count());
            }
         }

         return partial + afterReserve.freeSlots(id) * FarmCatalog.MAX_STACK;
      } else {
         return 0;
      }
   }

   public FarmBasket.AddResult withAdded(String id, int amount) {
      if (this.schema == 1 && amount > 0 && FarmCatalog.items().containsKey(id)) {
         List<FarmBasket.Slot> next = new ArrayList<>(this.slots);
         int left = amount;
         int last = -1;

         for (int i = 0; i < next.size() && left > 0; i++) {
            FarmBasket.Slot s = next.get(i);
            if (s.item().equals(id) && s.count() < FarmCatalog.MAX_STACK) {
               int take = Math.min(left, FarmCatalog.MAX_STACK - s.count());
               next.set(i, new FarmBasket.Slot(id, s.count() + take));
               left -= take;
               last = i;
            }
         }

         for (int free = this.freeSlots(id); left > 0 && free > 0; free--) {
            int take = Math.min(left, FarmCatalog.MAX_STACK);
            last = next.size();
            next.add(new FarmBasket.Slot(id, take));
            left -= take;
         }

         return new FarmBasket.AddResult(new FarmBasket(this.schema, next, this.visits, this.pending), amount - left, last);
      } else {
         return new FarmBasket.AddResult(this, 0, -1);
      }
   }

   @Nullable
   public FarmBasket.SpendResult takeOne(int slot, String id) {
      return slot >= 0 && slot < this.slots.size() && this.slots.get(slot).item().equals(id) ? this.takeOneAt(slot) : null;
   }

   public FarmBasket.SpendResult takeOneAt(int slot) {
      List<FarmBasket.Slot> next = new ArrayList<>(this.slots);
      FarmBasket.Slot s = next.get(slot);
      boolean removed;
      if (s.count() > 1) {
         next.set(slot, new FarmBasket.Slot(s.item(), s.count() - 1));
         removed = false;
      } else {
         next.remove(slot);
         removed = true;
      }

      return new FarmBasket.SpendResult(new FarmBasket(this.schema, next, this.visits, this.pending), removed);
   }

   public FarmBasket removeSlot(int slot) {
      List<FarmBasket.Slot> next = new ArrayList<>(this.slots);
      next.remove(slot);
      return new FarmBasket(this.schema, next, this.visits, this.pending);
   }

   public int spendIndex(String id) {
      int best = -1;
      int bestCount = Integer.MAX_VALUE;

      for (int i = 0; i < this.slots.size(); i++) {
         FarmBasket.Slot s = this.slots.get(i);
         if (s.item().equals(id) && s.count() < bestCount) {
            best = i;
            bestCount = s.count();
         }
      }

      return best;
   }

   public FarmBasket takeById(String id, int count) {
      FarmBasket cur = this;

      for (int i = 0; i < count; i++) {
         int idx = cur.spendIndex(id);
         if (idx < 0) {
            break;
         }

         cur = cur.takeOneAt(idx).basket();
      }

      return cur;
   }

   public boolean canCook(String recipeId) {
      FarmCatalog.Recipe recipe = FarmCatalog.recipes().get(recipeId);
      return recipe != null && this.roomFor(recipeId) > 0 && recipe.available(this);
   }

   public boolean hasPending() {
      return !this.pending.isEmpty();
   }

   public FarmBasket withPending(String dish) {
      return new FarmBasket(this.schema, this.slots, this.visits, dish);
   }

   public FarmBasket withDish(String dish) {
      return this.roomFor(dish) > 0 ? this.withAdded(dish, 1).basket() : this.withPending(dish);
   }

   public FarmBasket claimPending() {
      return this.hasPending() && this.roomFor(this.pending) > 0 ? this.withPending("").withAdded(this.pending, 1).basket() : this;
   }

   public FarmBasket withVisits(int nextVisits) {
      return new FarmBasket(this.schema, this.slots, nextVisits, this.pending);
   }

   public FarmBasket.DropPlan dropPlan(int slot, String id, boolean all) {
      if (slot >= 0 && slot < this.slots.size() && this.slots.get(slot).item().equals(id)) {
         if (!all) {
            return new FarmBasket.DropPlan(1, List.of(slot));
         } else {
            List<Integer> matched = new ArrayList<>();
            int total = 0;

            for (int i = this.slots.size() - 1; i >= 0; i--) {
               FarmBasket.Slot s = this.slots.get(i);
               if (s.item().equals(id)) {
                  matched.add(i);
                  total += s.count();
               }
            }

            return new FarmBasket.DropPlan(total, List.copyOf(matched));
         }
      } else {
         return FarmBasket.DropPlan.EMPTY;
      }
   }

   public record AddResult(FarmBasket basket, int added, int lastSlot) {
   }

   public record DropPlan(int totalCount, List<Integer> slots) {
      public static final FarmBasket.DropPlan EMPTY = new FarmBasket.DropPlan(0, List.of());

      public boolean isEmpty() {
         return this.slots.isEmpty() || this.totalCount <= 0;
      }
   }

   public record Slot(String item, int count) {
      public Slot(String item, int count) {
         if (count < 1) {
            throw new IllegalArgumentException("Invalid basket stack count: " + count);
         } else {
            this.item = item;
            this.count = count;
         }
      }
   }

   public record SpendResult(FarmBasket basket, boolean removedSlot) {
   }
}
