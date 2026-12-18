package com.blockclover.trade;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class TradeRequests {
   static final int TRADES_PER_MINUTE = 3;
   static final int COMMIT_COOLDOWN_TICKS = 300;
   static final int ABORT_THROTTLE_TICKS = 100;
   static final int MAX_COMMITS_PER_TICK = 1;
   private final Map<UUID, TradeRequests.Request> bySender = new LinkedHashMap<>();
   private final Map<UUID, ArrayDeque<Long>> asked = new HashMap<>();
   private final Map<UUID, ArrayDeque<Long>> committed = new HashMap<>();
   private final Map<UUID, Long> abortUntil = new HashMap<>();

   @Nullable
   String ask(UUID from, UUID to, boolean hidden, long now) {
      this.prune(now);
      if (from.equals(to)) {
         return "self";
      } else if (this.bySender.containsKey(from)) {
         return "request_waiting";
      } else {
         ArrayDeque<Long> times = this.asked.computeIfAbsent(from, k -> new ArrayDeque<>());

         while (!times.isEmpty() && times.peek() <= now - 1200L) {
            times.poll();
         }

         if (times.size() >= 5) {
            return "too_many_requests";
         } else {
            times.add(now);
            this.bySender.put(from, new TradeRequests.Request(from, to, now + 600L, hidden));
            return null;
         }
      }
   }

   @Nullable
   String commitRefusal(UUID player, long now) {
      Long until = this.abortUntil.get(player);
      if (until != null) {
         if (now < until) {
            return "trade_cooldown";
         }

         this.abortUntil.remove(player);
      }

      ArrayDeque<Long> times = this.committed.get(player);
      if (times == null) {
         return null;
      } else {
         while (!times.isEmpty() && times.peek() <= now - 1200L) {
            times.poll();
         }

         if (times.isEmpty()) {
            return null;
         } else if (now - times.peekLast() < 300L) {
            return "trade_cooldown";
         } else {
            return times.size() >= 3 ? "too_many_trades" : null;
         }
      }
   }

   void recordAbortThrottle(UUID player, long now) {
      this.abortUntil.put(player, now + 100L);
   }

   void recordCommit(UUID a, UUID b, long now) {
      this.recordOneCommit(a, now);
      this.recordOneCommit(b, now);
   }

   private void recordOneCommit(UUID player, long now) {
      ArrayDeque<Long> times = this.committed.computeIfAbsent(player, k -> new ArrayDeque<>());

      while (!times.isEmpty() && times.peek() <= now - 1200L) {
         times.poll();
      }

      times.add(now);
   }

   int waitTicks(UUID from, long now) {
      ArrayDeque<Long> times = this.asked.get(from);
      if (times == null) {
         return 0;
      } else {
         long recent = times.stream().filter(t -> t > now - 1200L).count();
         return recent < 5L ? 0 : (int)(times.stream().filter(t -> t > now - 1200L).findFirst().orElse(now) + 1200L - now);
      }
   }

   boolean take(UUID from, UUID to, long now) {
      TradeRequests.Request r = this.bySender.get(from);
      if (r != null && !r.hidden && r.to.equals(to) && r.expires > now) {
         this.bySender.remove(from);
         return true;
      } else {
         return false;
      }
   }

   @Nullable
   TradeRequests.Request outgoing(UUID from) {
      return this.bySender.get(from);
   }

   @Nullable
   TradeRequests.Request withdraw(UUID from) {
      return this.bySender.remove(from);
   }

   List<TradeRequests.Request> incoming(UUID to) {
      return this.bySender.values().stream().filter(r -> !r.hidden && r.to.equals(to)).toList();
   }

   boolean isEmpty() {
      return this.bySender.isEmpty();
   }

   List<TradeRequests.Request> prune(long now) {
      List<TradeRequests.Request> gone = new ArrayList<>();
      this.bySender.values().removeIf(r -> r.expires <= now && gone.add(r));
      return gone;
   }

   List<TradeRequests.Request> drop(UUID player) {
      List<TradeRequests.Request> gone = new ArrayList<>();
      this.bySender.values().removeIf(r -> (r.from.equals(player) || r.to.equals(player)) && gone.add(r));
      return gone;
   }

   List<TradeRequests.Request> dropBetween(UUID a, UUID b) {
      List<TradeRequests.Request> gone = new ArrayList<>();
      this.bySender.values().removeIf(r -> (r.from.equals(a) && r.to.equals(b) || r.from.equals(b) && r.to.equals(a)) && gone.add(r));
      return gone;
   }

   void forget(long now) {
      this.asked.values().removeIf(times -> times.isEmpty() || times.peekLast() <= now - 1200L);
      this.committed.values().removeIf(times -> times.isEmpty() || times.peekLast() <= now - 1200L);
      this.abortUntil.values().removeIf(until -> until <= now);
   }

   record Request(UUID from, UUID to, long expires, boolean hidden) {
   }
}
