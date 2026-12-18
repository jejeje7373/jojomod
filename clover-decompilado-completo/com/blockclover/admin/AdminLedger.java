package com.blockclover.admin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class AdminLedger {
   static final int RECENT = 12;
   static final long AFK = 300000L;
   static final long DAY = 86400000L;
   private static final int[] RETURNS = new int[]{1, 7, 30};
   final Map<UUID, AdminLedger.History> people = new LinkedHashMap<>();
   final Map<AdminLedger.Bin, AdminSnapshot.Cell> cells = new LinkedHashMap<>();
   final Map<String, Long> causes = new HashMap<>();
   final Map<String, Long> stepDeaths = new HashMap<>();

   private static <T> void remember(List<T> history, T entry) {
      history.addFirst(entry);
      if (history.size() > 12) {
         history.removeLast();
      }
   }

   AdminLedger.History join(UUID id, String name, long now) {
      AdminLedger.History h = this.people.computeIfAbsent(id, AdminLedger.History::new);
      h.join(name, now);
      return h;
   }

   boolean count(UUID id, String key, long amount) {
      AdminLedger.History h = this.people.get(id);
      if (h != null && amount > 0L && !key.isBlank()) {
         h.counters.merge(key, amount, Long::sum);
         return true;
      } else {
         return false;
      }
   }

   void death(AdminLedger.History h, AdminSnapshot.Death death) {
      h.deaths++;
      remember(h.recentDeaths, death);
      this.causes.merge(death.cause(), 1L, Long::sum);
      if (!death.step().isEmpty()) {
         this.stepDeaths.merge(death.step(), 1L, Long::sum);
      }

      AdminLedger.Bin bin = new AdminLedger.Bin(death.dimension(), Math.floorDiv(death.x(), 128) * 128, Math.floorDiv(death.z(), 128) * 128);
      AdminSnapshot.Cell old = this.cells.get(bin);
      this.cells.put(bin, new AdminSnapshot.Cell(bin.dimension(), bin.x(), bin.z(), death.area(), old == null ? 1L : old.deaths() + 1L));
   }

   AdminSnapshot snapshot(long now, List<AdminLedger.Objective> order) {
      Map<String, AdminLedger.Funnel> story = new LinkedHashMap<>();

      for (AdminLedger.Objective o : order) {
         story.put(o.key(), new AdminLedger.Funnel(o));
      }

      List<AdminSnapshot.Player> players = new ArrayList<>(this.people.size());
      int[] eligible = new int[RETURNS.length];
      int[] returned = new int[RETURNS.length];
      Map<String, Long> counters = new HashMap<>();

      for (AdminLedger.History h : this.people.values()) {
         players.add(h.view());
         h.counters.forEach((k, v) -> counters.merge(k, v, Long::sum));
         long age = Math.floorDiv(now, 86400000L) - Math.floorDiv(h.firstSeen, 86400000L);

         for (int i = 0; i < RETURNS.length; i++) {
            if (age > RETURNS[i]) {
               eligible[i]++;
               if ((h.returns & 1 << i) != 0) {
                  returned[i]++;
               }
            }
         }

         h.steps.forEach((key, time) -> {
            AdminLedger.Funnel f = story.computeIfAbsent(key, k -> new AdminLedger.Funnel(new AdminLedger.Objective(k, "", "")));
            f.reached++;
            if (h.completed.contains(key)) {
               f.completed++;
               f.completedActive = f.completedActive + time;
            }

            if (key.equals(h.step)) {
               f.here++;
               if (!h.online && now - h.lastSeen >= 86400000L) {
                  f.away++;
               }

               f.hereActive = f.hereActive + time;
            }
         });
      }

      List<AdminSnapshot.Stage> stages = new ArrayList<>(story.size());
      story.forEach((key, f) -> stages.add(f.row(stages.size(), this.stepDeaths.getOrDefault(key, 0L))));
      List<AdminSnapshot.Retention> retention = new ArrayList<>(RETURNS.length);

      for (int ix = 0; ix < RETURNS.length; ix++) {
         retention.add(new AdminSnapshot.Retention(RETURNS[ix], eligible[ix], returned[ix]));
      }

      List<AdminSnapshot.Cell> bins = this.cells.values().stream().sorted(Comparator.comparingLong(AdminSnapshot.Cell::deaths).reversed()).toList();
      return new AdminSnapshot(now, List.copyOf(players), List.copyOf(stages), bins, Map.copyOf(this.causes), List.copyOf(retention), Map.copyOf(counters));
   }

   record Bin(String dimension, int x, int z) {
   }

   private static final class Funnel {
      final AdminLedger.Objective objective;
      int reached;
      int completed;
      int here;
      int away;
      long completedActive;
      long hereActive;

      Funnel(AdminLedger.Objective objective) {
         this.objective = objective;
      }

      AdminSnapshot.Stage row(int index, long deaths) {
         return new AdminSnapshot.Stage(
            this.objective.key(),
            this.objective.title(),
            this.objective.text(),
            index,
            this.reached,
            this.completed,
            this.here,
            this.away,
            this.completedActive,
            this.hereActive,
            deaths
         );
      }
   }

   static final class History {
      final UUID id;
      String name = "";
      String race = "";
      String status = "";
      String book = "";
      String step = "";
      String quitStep = "";
      String area = "";
      int level = 1;
      long firstSeen;
      long lastSeen;
      long sessions;
      long total;
      long active;
      long deaths;
      int returns;
      final Map<Integer, Long> levels = new HashMap<>();
      final Map<String, Long> steps = new HashMap<>();
      final Set<String> completed = new HashSet<>();
      final List<AdminSnapshot.Session> recentSessions = new ArrayList<>();
      final List<AdminSnapshot.Death> recentDeaths = new ArrayList<>();
      final Map<String, Long> counters = new HashMap<>();
      boolean online;
      long lastInput;
      long sessionStart;
      long sessionActive;

      History(UUID id) {
         this.id = id;
      }

      void join(String name, long now) {
         this.name = name;
         if (!this.online) {
            if (this.sessions == 0L) {
               this.firstSeen = now;
            }

            this.sessions++;
            this.online = true;
            this.sessionStart = this.lastSeen = this.lastInput = now;
            this.sessionActive = 0L;
            this.observeDay(now);
         }
      }

      void identify(int level, String race, String status, String book, String area) {
         this.level = level;
         this.race = race;
         this.status = status;
         this.book = book;
         this.area = area;
         this.levels.putIfAbsent(level, 0L);
      }

      void enter(String key) {
         this.step = key;
         if (!key.isEmpty()) {
            this.steps.putIfAbsent(key, 0L);
         }
      }

      void complete(String key) {
         this.steps.putIfAbsent(key, 0L);
         this.completed.add(key);
      }

      private void observeDay(long now) {
         long days = Math.floorDiv(now, 86400000L) - Math.floorDiv(this.firstSeen, 86400000L);

         for (int i = 0; i < AdminLedger.RETURNS.length; i++) {
            if (days == AdminLedger.RETURNS[i]) {
               this.returns |= 1 << i;
            }
         }
      }

      void sample(long now, long action) {
         if (this.online && now >= this.lastSeen) {
            long input = Math.clamp(action, this.lastInput, now);
            long until = Math.clamp(this.lastInput + 300000L, this.lastSeen, now);
            long played = until - this.lastSeen;
            if (input > this.lastInput) {
               played += Math.max(0L, Math.min(now, input + 300000L) - Math.max(until, input));
            }

            this.total = this.total + (now - this.lastSeen);
            this.active += played;
            this.sessionActive += played;
            if (played > 0L) {
               this.levels.merge(this.level, played, Long::sum);
               if (!this.step.isEmpty()) {
                  this.steps.merge(this.step, played, Long::sum);
               }
            }

            this.lastInput = input;
            this.lastSeen = now;
            this.observeDay(now);
         }
      }

      void leave() {
         if (this.online) {
            AdminLedger.remember(this.recentSessions, this.current());
            this.quitStep = this.step;
            this.online = false;
         }
      }

      private AdminSnapshot.Session current() {
         return new AdminSnapshot.Session(this.sessionStart, this.lastSeen, this.sessionActive, this.step);
      }

      List<AdminSnapshot.Session> sessions() {
         if (!this.online) {
            return List.copyOf(this.recentSessions);
         } else {
            List<AdminSnapshot.Session> copy = new ArrayList<>(this.recentSessions);
            AdminLedger.remember(copy, this.current());
            return List.copyOf(copy);
         }
      }

      AdminSnapshot.Player view() {
         return new AdminSnapshot.Player(
            this.id,
            this.name,
            this.online,
            this.online && this.lastSeen - this.lastInput >= 300000L,
            this.firstSeen,
            this.lastSeen,
            this.sessions,
            this.total,
            this.active,
            this.level,
            this.race,
            this.status,
            this.book,
            this.step,
            this.quitStep,
            this.area,
            this.deaths,
            Map.copyOf(this.levels),
            Map.copyOf(this.steps),
            this.sessions(),
            List.copyOf(this.recentDeaths),
            Map.copyOf(this.counters)
         );
      }
   }

   record Objective(String key, String title, String text) {
   }
}
