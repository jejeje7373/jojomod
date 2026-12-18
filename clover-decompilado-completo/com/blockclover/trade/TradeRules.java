package com.blockclover.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

public final class TradeRules {
   public static final int MAX_TRINKETS = 8;
   public static final int MAX_FOOD = 6;
   public static final int CHANGED_KEYS = 32;
   public static final int COOLDOWN_TICKS = 60;
   public static final int RANGE = 24;
   public static final int PARTY_RANGE = 96;
   public static final int LEAVE_RANGE = 32;
   public static final int PARTY_LEAVE_RANGE = 128;
   public static final int REQUEST_TICKS = 600;
   public static final int REQUESTS_PER_MINUTE = 5;
   public static final int IDLE_TICKS = 3600;
   public static final int ACTION_BURST = 20;
   public static final int ACTIONS_PER_SECOND = 10;

   private TradeRules() {
   }

   public static int reach(boolean party, boolean trading) {
      if (trading) {
         return party ? 128 : 32;
      } else {
         return party ? 96 : 24;
      }
   }

   public static TradeRules.State newTrade(String id, String playerA, String playerB) {
      return new TradeRules.State(id, 1, false, 0L, newSide(playerA), newSide(playerB));
   }

   private static TradeRules.Side newSide(String player) {
      return new TradeRules.Side(player, List.of(), List.of(), 0L, false, false, List.of());
   }

   private static TradeRules.Result fail(TradeRules.State state, String error) {
      return new TradeRules.Result(state, error);
   }

   @Nullable
   private static String refuseChange(TradeRules.State state, int side, int version) {
      if (version != state.version) {
         return "stale";
      } else {
         return state.side(side).locked ? "locked" : null;
      }
   }

   private static TradeRules.State changed(
      TradeRules.State state, int side, List<String> trinkets, List<TradeRules.Food> food, long yule, List<String> keys, long now
   ) {
      TradeRules.Side s = state.side(side);
      List<String> marks = new ArrayList<>(s.changed);
      marks.removeAll(keys);
      marks.addAll(keys);
      TradeRules.Side mine = new TradeRules.Side(s.player, trinkets, food, yule, false, false, marks.subList(Math.max(0, marks.size() - 32), marks.size()));
      TradeRules.Side o = state.side(1 - side);
      TradeRules.Side other = new TradeRules.Side(o.player, o.trinkets, o.food, o.yule, false, false, o.changed);
      return new TradeRules.State(state.id, state.version + 1, false, now + 60L, side == 0 ? mine : other, side == 0 ? other : mine);
   }

   public static TradeRules.Result addTrinket(TradeRules.State state, int side, int version, String id, TradeRules.Holdings holdings, long now) {
      String no = refuseChange(state, side, version);
      if (no != null) {
         return fail(state, no);
      } else {
         TradeRules.Side s = state.side(side);
         if (s.trinkets.contains(id)) {
            return fail(state, "already_offered");
         } else if (!holdings.trinkets.contains(id)) {
            return fail(state, "not_tradeable");
         } else if (s.trinkets.size() >= 8) {
            return fail(state, "trinkets_full");
         } else {
            List<String> next = new ArrayList<>(s.trinkets);
            next.add(id);
            return new TradeRules.Result(changed(state, side, next, s.food, s.yule, List.of("t:" + id), now), null);
         }
      }
   }

   public static TradeRules.Result removeTrinket(TradeRules.State state, int side, int version, String id, long now) {
      String no = refuseChange(state, side, version);
      if (no != null) {
         return fail(state, no);
      } else {
         TradeRules.Side s = state.side(side);
         return !s.trinkets.contains(id)
            ? fail(state, "not_offered")
            : new TradeRules.Result(
               changed(state, side, s.trinkets.stream().filter(t -> !t.equals(id)).toList(), s.food, s.yule, List.of("t:" + id), now), null
            );
      }
   }

   public static TradeRules.Result setFood(TradeRules.State state, int side, int version, String item, int count, TradeRules.Holdings holdings, long now) {
      String no = refuseChange(state, side, version);
      if (no != null) {
         return fail(state, no);
      } else if (count < 0) {
         return fail(state, "bad_amount");
      } else {
         TradeRules.Side s = state.side(side);
         int at = -1;

         for (int i = 0; i < s.food.size(); i++) {
            if (s.food.get(i).item.equals(item)) {
               at = i;
            }
         }

         if (count == (at < 0 ? 0 : s.food.get(at).count)) {
            return new TradeRules.Result(state, null);
         } else if (count > holdings.food.getOrDefault(item, 0)) {
            return fail(state, "not_held");
         } else if (at < 0 && s.food.size() >= 6) {
            return fail(state, "food_full");
         } else {
            List<TradeRules.Food> next = new ArrayList<>(s.food);
            if (at < 0) {
               next.add(new TradeRules.Food(item, count));
            } else if (count == 0) {
               next.remove(at);
            } else {
               next.set(at, new TradeRules.Food(item, count));
            }

            return new TradeRules.Result(changed(state, side, s.trinkets, next, s.yule, List.of("f:" + item), now), null);
         }
      }
   }

   public static TradeRules.Result setYule(TradeRules.State state, int side, int version, long amount, TradeRules.Holdings holdings, long now) {
      String no = refuseChange(state, side, version);
      if (no != null) {
         return fail(state, no);
      } else if (amount < 0L) {
         return fail(state, "bad_amount");
      } else {
         TradeRules.Side s = state.side(side);
         if (amount == s.yule) {
            return new TradeRules.Result(state, null);
         } else {
            return amount > holdings.yule
               ? fail(state, "not_held")
               : new TradeRules.Result(changed(state, side, s.trinkets, s.food, amount, List.of("y"), now), null);
         }
      }
   }

   private static TradeRules.State next(
      TradeRules.State state, int side, boolean bump, UnaryOperator<TradeRules.Side> mine, UnaryOperator<TradeRules.Side> other
   ) {
      TradeRules.Side a = (side == 0 ? mine : other).apply(state.a);
      TradeRules.Side b = (side == 1 ? mine : other).apply(state.b);
      return new TradeRules.State(state.id, state.version + (bump ? 1 : 0), a.locked && b.locked, state.cooldownUntil, a, b);
   }

   private static TradeRules.Side marks(TradeRules.Side s, boolean locked, boolean accepted, List<String> changed) {
      return new TradeRules.Side(s.player, s.trinkets, s.food, s.yule, locked, accepted, changed);
   }

   public static TradeRules.Result lock(TradeRules.State state, int side, int version, long now) {
      if (version != state.version) {
         return fail(state, "stale");
      } else if (state.side(side).locked) {
         return fail(state, "locked");
      } else if (now < state.cooldownUntil) {
         return fail(state, "cooldown");
      } else {
         return state.a.isEmpty() && state.b.isEmpty()
            ? fail(state, "empty")
            : new TradeRules.Result(next(state, side, true, s -> marks(s, true, false, s.changed), s -> marks(s, s.locked, false, List.of())), null);
      }
   }

   public static TradeRules.Result unlock(TradeRules.State state, int side, int version) {
      if (version != state.version) {
         return fail(state, "stale");
      } else {
         return !state.side(side).locked
            ? fail(state, "not_locked")
            : new TradeRules.Result(next(state, side, true, s -> marks(s, false, false, s.changed), s -> marks(s, s.locked, false, s.changed)), null);
      }
   }

   public static TradeRules.Result accept(TradeRules.State state, int side, int version) {
      if (version != state.version) {
         return fail(state, "stale");
      } else if (!state.confirm) {
         return fail(state, "not_locked");
      } else {
         return state.side(side).accepted
            ? new TradeRules.Result(state, null)
            : new TradeRules.Result(next(state, side, false, s -> marks(s, true, true, s.changed), s -> s), null);
      }
   }

   public static TradeRules.State reconcile(TradeRules.State state, int side, TradeRules.Holdings holdings, long now) {
      TradeRules.Side s = state.side(side);
      List<String> keys = new ArrayList<>();
      List<String> trinkets = new ArrayList<>();

      for (String id : s.trinkets) {
         (holdings.trinkets.contains(id) ? trinkets : keys).add(id);
      }

      keys.replaceAll(id -> "t:" + id);
      List<TradeRules.Food> food = new ArrayList<>();

      for (TradeRules.Food f : s.food) {
         int count = Math.min(f.count, holdings.food.getOrDefault(f.item, 0));
         if (count > 0) {
            food.add(new TradeRules.Food(f.item, count));
         }

         if (count != f.count) {
            keys.add("f:" + f.item);
         }
      }

      long yule = Math.min(s.yule, holdings.yule);
      if (yule != s.yule) {
         keys.add("y");
      }

      return keys.isEmpty() ? state : changed(state, side, trinkets, food, yule, keys, now);
   }

   public static TradeRules.State reopen(TradeRules.State state, long now) {
      return changed(state, 0, state.a.trinkets, state.a.food, state.a.yule, List.of(), now);
   }

   public static boolean canCommit(TradeRules.State state) {
      return state.confirm && state.a.locked && state.b.locked && state.a.accepted && state.b.accepted;
   }

   public record Food(String item, int count) {
   }

   public record Holdings(Set<String> trinkets, Map<String, Integer> food, long yule) {
   }

   public record Result(TradeRules.State state, @Nullable String error) {
   }

   public record Side(String player, List<String> trinkets, List<TradeRules.Food> food, long yule, boolean locked, boolean accepted, List<String> changed) {
      public Side(String player, List<String> trinkets, List<TradeRules.Food> food, long yule, boolean locked, boolean accepted, List<String> changed) {
         trinkets = List.copyOf(trinkets);
         food = List.copyOf(food);
         changed = List.copyOf(changed);
         this.player = player;
         this.trinkets = trinkets;
         this.food = food;
         this.yule = yule;
         this.locked = locked;
         this.accepted = accepted;
         this.changed = changed;
      }

      boolean isEmpty() {
         return this.trinkets.isEmpty() && this.food.isEmpty() && this.yule == 0L;
      }
   }

   public record State(String id, int version, boolean confirm, long cooldownUntil, TradeRules.Side a, TradeRules.Side b) {
      public TradeRules.Side side(int i) {
         return i == 0 ? this.a : this.b;
      }
   }
}
