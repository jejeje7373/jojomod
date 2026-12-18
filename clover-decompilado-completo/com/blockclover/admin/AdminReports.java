package com.blockclover.admin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;

public final class AdminReports {
   private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
   public static final int WEST = -10240;
   public static final int NORTH = -9472;
   public static final int WIDE = 1536;
   private static final Comparator<AdminSnapshot.Stage> SLOW = Comparator.comparingLong(AdminReports::meanHere).reversed();

   private AdminReports() {
   }

   public static String json(MinecraftServer server, int page, int index, String query, int sort, boolean descending, String uuid, boolean economy) {
      return page == 4 && !economy ? "" : GSON.toJson(project(AdminAnalytics.snapshot(server), page, index, query, sort, descending, uuid, economy));
   }

   public static void export(MinecraftServer server, int page, boolean economy, Consumer<String> callback) {
      AdminCsv.write(server, page, AdminAnalytics.snapshot(server), economy, callback);
   }

   static boolean gameplayCounter(String key) {
      return key.startsWith("reroll.drop.")
         || key.startsWith("scroll.used.")
         || key.startsWith("boss.start.")
         || key.startsWith("boss.win.")
         || key.startsWith("boss.loss.")
         || key.startsWith("dungeon.start.")
         || key.startsWith("dungeon.win.")
         || key.startsWith("dungeon.loss.");
   }

   private static long meanHere(AdminSnapshot.Stage a) {
      return a.here() > 0 ? a.hereActive() / a.here() : 0L;
   }

   private static int pages(int count, int size) {
      return Math.max(1, (count + size - 1) / size);
   }

   private static <T> List<T> part(List<T> all, int index, int size) {
      int start = Math.min(index * size, all.size());
      return List.copyOf(all.subList(start, Math.min(start + size, all.size())));
   }

   private static AdminPage.Summary totals(AdminSnapshot a) {
      int online = 0;
      int afk = 0;
      long sessions = 0L;
      long total = 0L;
      long active = 0L;
      long deaths = 0L;

      for (AdminSnapshot.Player p : a.players()) {
         if (p.online()) {
            online++;
         }

         if (p.online() && p.afk()) {
            afk++;
         }

         sessions += p.sessions();
         total += p.total();
         active += p.active();
         deaths += p.deaths();
      }

      return new AdminPage.Summary(online, afk, a.players().size(), sessions, total, active, deaths);
   }

   private static Comparator<AdminSnapshot.Player> sort(int by, boolean descending) {
      Comparator<AdminSnapshot.Player> c = switch (by) {
         case 1 -> Comparator.comparingInt(AdminSnapshot.Player::level);
         case 2 -> Comparator.comparing(AdminSnapshot.Player::book);
         case 3 -> Comparator.comparingLong(AdminSnapshot.Player::active);
         case 4 -> Comparator.comparingLong(p -> p.total() - p.active());
         case 5 -> Comparator.comparingLong(AdminSnapshot.Player::deaths);
         case 6 -> Comparator.comparingLong(AdminSnapshot.Player::lastSeen);
         case 7 -> Comparator.comparingInt(p -> !p.online() ? 2 : (p.afk() ? 1 : 0));
         default -> Comparator.comparing(AdminSnapshot.Player::name, String.CASE_INSENSITIVE_ORDER);
      };
      return (descending ? c.reversed() : c).thenComparing(AdminSnapshot.Player::name).thenComparing(AdminSnapshot.Player::id);
   }

   private static AdminSnapshot.Player row(AdminSnapshot.Player p) {
      return new AdminSnapshot.Player(
         p.id(),
         p.name(),
         p.online(),
         p.afk(),
         0L,
         p.lastSeen(),
         0L,
         p.total(),
         p.active(),
         p.level(),
         "",
         "",
         p.book(),
         p.step(),
         "",
         "",
         p.deaths(),
         Map.of(),
         Map.of(),
         List.of(),
         List.of(),
         Map.of()
      );
   }

   private static int countKeys(Map<String, Long> map, String prefix) {
      return (int)map.keySet().stream().filter(k -> k.startsWith(prefix)).count();
   }

   public static AdminPage project(AdminSnapshot a, int page, int index, String query, int sort, boolean descending, String uuid, boolean economy) {
      if (!economy && page == 4) {
         throw new IllegalArgumentException("The economy page requires purchase access");
      } else {
         int matches = 0;
         int pages = 1;
         long peak = 0L;
         long slow = 0L;
         List<AdminSnapshot.Player> players = List.of();
         List<AdminSnapshot.Stage> story = List.of();
         List<AdminPage.Level> levels = List.of();
         List<AdminSnapshot.Cell> cells = List.of();
         Map<String, Long> counters = Map.of();
         Map<String, Long> causes = Map.of();
         if (page == 0) {
            story = a.story().stream().filter(s -> s.here() > 0).sorted(SLOW).limit(4L).toList();
            counters = only(a.counters(), "boss.");
         } else if (page == 1) {
            String needle = query.toLowerCase(Locale.ROOT);
            List<AdminSnapshot.Player> all = a.players()
               .stream()
               .filter(p -> p.name().toLowerCase(Locale.ROOT).contains(needle))
               .sorted(sort(sort, descending))
               .toList();
            matches = all.size();
            pages = pages(matches, 10);
            players = part(all, Math.min(index, pages - 1), 10).stream().map(AdminReports::row).toList();
            List<String> keys = players.stream().map(AdminSnapshot.Player::step).toList();
            story = a.story().stream().filter(s -> keys.contains(s.key())).toList();
         } else if (page == 2 && sort == 4) {
            List<AdminPage.Level> all = levels(a.players());
            peak = all.stream().mapToInt(AdminPage.Level::current).max().orElse(0);
            slow = all.stream().mapToLong(AdminPage.Level::average).max().orElse(0L);
            pages = pages(all.size(), 10);
            levels = part(all, Math.min(index, pages - 1), 10);
         } else if (page == 2) {
            Comparator<AdminSnapshot.Stage> by = switch (sort) {
               case 1 -> Comparator.comparingInt(AdminSnapshot.Stage::away).reversed();
               case 2 -> SLOW;
               case 3 -> Comparator.comparingLong(AdminSnapshot.Stage::deaths).reversed();
               default -> Comparator.comparingInt(AdminSnapshot.Stage::order);
            };
            pages = pages(a.story().size(), 8);
            story = part(a.story().stream().sorted(by).toList(), Math.min(index, pages - 1), 8);
         } else if (page == 3) {
            cells = heat(a.cells(), descending);
            causes = top(a.causes(), 120);
            counters = only(a.counters(), "boss.", "dungeon.");
            pages = pages(countKeys(counters, sort == 1 ? "dungeon.start." : "boss.start."), 5);
         } else if (page == 4) {
            counters = only(a.counters(), "essence.", "reroll.", "scroll.");
            pages = pages(countKeys(counters, "scroll.used."), 4);
         } else if (page == 5) {
            AdminSnapshot.Player p = a.players().stream().filter(v -> v.id().toString().equalsIgnoreCase(uuid)).findFirst().orElse(null);
            if (p == null) {
               return project(a, 1, 0, query, 0, false, "", economy);
            }

            if (sort == 2) {
               pages = pages(Math.max(p.levels().size(), p.steps().size()), 10);
               peak = p.levels().values().stream().mapToLong(Long::longValue).max().orElse(0L);
            }

            if (sort == 3) {
               pages = pages(countKeys(p.counters(), "boss.start.") + countKeys(p.counters(), "dungeon.start."), 10);
            }

            AdminSnapshot.Player view = detail(p, sort, Math.min(index, pages - 1), a.story(), economy);
            players = List.of(view);
            story = a.story().stream().filter(st -> st.key().equals(p.step()) || st.key().equals(p.quitStep()) || view.steps().containsKey(st.key())).toList();
         }

         if (!economy) {
            counters = gameplay(counters);
         }

         AdminSnapshot d = new AdminSnapshot(a.now(), players, story, cells, causes, page == 0 ? a.retention() : List.of(), counters);
         return new AdminPage(page, Math.min(index, pages - 1), pages, query, sort, descending, matches, totals(a), levels, peak, slow, d, economy);
      }
   }

   private static Map<String, Long> gameplay(Map<String, Long> counters) {
      Map<String, Long> visible = new TreeMap<>();
      counters.forEach((key, count) -> {
         if (gameplayCounter(key)) {
            visible.put(key, count);
         }
      });
      return visible;
   }

   private static Map<String, Long> only(Map<String, Long> all, String... prefixes) {
      Map<String, Long> selected = new LinkedHashMap<>();

      for (Entry<String, Long> entry : all.entrySet()) {
         for (String prefix : prefixes) {
            if (entry.getKey().startsWith(prefix)) {
               selected.put(entry.getKey(), entry.getValue());
               break;
            }
         }
      }

      return selected;
   }

   private static Map<String, Long> top(Map<String, Long> input, int n) {
      Map<String, Long> out = new LinkedHashMap<>();
      input.entrySet()
         .stream()
         .sorted(Entry.<String, Long>comparingByValue().reversed().thenComparing(Entry.comparingByKey()))
         .limit(n)
         .forEach(e -> out.put(e.getKey(), e.getValue()));
      return out;
   }

   private static AdminSnapshot.Player detail(AdminSnapshot.Player p, int sort, int index, List<AdminSnapshot.Stage> story, boolean economy) {
      Map<Integer, Long> levels = new LinkedHashMap<>();
      Map<String, Long> steps = new LinkedHashMap<>();
      if (sort == 2) {
         p.levels().keySet().stream().sorted(Comparator.reverseOrder()).skip(index * 10L).limit(10L).forEach(k -> levels.put(k, p.levels().get(k)));
         Map<String, Integer> order = new HashMap<>();

         for (AdminSnapshot.Stage stage : story) {
            order.put(stage.key(), stage.order());
         }

         p.steps()
            .keySet()
            .stream()
            .sorted(Comparator.<String>comparingInt(k -> order.getOrDefault(k, -1)).reversed())
            .skip(index * 10L)
            .limit(10L)
            .forEach(k -> steps.put(k, p.steps().get(k)));
      } else if (p.steps().containsKey(p.step())) {
         steps.put(p.step(), p.steps().get(p.step()));
      }

      Map<String, Long> counters = sort != 0 && sort != 3 ? Map.of() : p.counters();
      return new AdminSnapshot.Player(
         p.id(),
         p.name(),
         p.online(),
         p.afk(),
         p.firstSeen(),
         p.lastSeen(),
         p.sessions(),
         p.total(),
         p.active(),
         p.level(),
         p.race(),
         p.status(),
         p.book(),
         p.step(),
         p.quitStep(),
         p.area(),
         p.deaths(),
         levels,
         steps,
         sort == 1 ? p.recentSessions() : List.of(),
         sort == 1 ? p.recentDeaths() : List.of(),
         economy ? counters : gameplay(counters)
      );
   }

   private static List<AdminPage.Level> levels(List<AdminSnapshot.Player> players) {
      Map<Integer, long[]> times = new TreeMap<>();

      for (AdminSnapshot.Player p : players) {
         times.computeIfAbsent(p.level(), k -> new long[3])[0]++;
         p.levels().forEach((level, duration) -> {
            long[] bin = times.computeIfAbsent(level, k -> new long[3]);
            bin[1]++;
            bin[2] += duration;
         });
         if (!p.levels().containsKey(p.level())) {
            times.get(p.level())[1]++;
         }
      }

      List<AdminPage.Level> result = new ArrayList<>();
      times.forEach((key, v) -> result.add(new AdminPage.Level(key, (int)v[0], (int)v[1], v[2] / v[1])));
      return result;
   }

   static List<AdminSnapshot.Cell> heat(List<AdminSnapshot.Cell> input, boolean wide) {
      List<AdminSnapshot.Cell> sorted = input.stream()
         .filter(cx -> !wide || cx.dimension().equals("blockclover:hage") || cx.dimension().equals("hage"))
         .sorted(Comparator.comparingLong(AdminSnapshot.Cell::deaths).reversed())
         .toList();
      if (sorted.isEmpty()) {
         return List.of();
      } else {
         AdminSnapshot.Cell peak = sorted.getFirst();
         int size = wide ? 1536 : 128;
         int width = wide ? 12 : 7;
         int height = wide ? 15 : 5;
         int west = wide ? -10240 : peak.x() - 384;
         int north = wide ? -9472 : peak.z() - 256;
         Map<Integer, AdminSnapshot.Cell> bins = new LinkedHashMap<>();

         for (AdminSnapshot.Cell c : sorted) {
            if (c.dimension().equals(peak.dimension())) {
               int col = Math.floorDiv(c.x() - west, size);
               int row = Math.floorDiv(c.z() - north, size);
               if (col >= 0 && row >= 0 && col < width && row < height) {
                  int key = row * width + col;
                  AdminSnapshot.Cell old = bins.get(key);
                  bins.put(key, new AdminSnapshot.Cell("", col, row, old == null ? c.area() : old.area(), (old == null ? 0L : old.deaths()) + c.deaths()));
               }
            }
         }

         List<AdminSnapshot.Cell> result = new ArrayList<>(sorted.subList(0, Math.min(sorted.size(), 5)));
         result.addAll(bins.values());
         return result;
      }
   }
}
