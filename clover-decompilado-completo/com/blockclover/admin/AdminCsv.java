package com.blockclover.admin;

import com.blockclover.BlockClover;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;

final class AdminCsv {
   private static final Path REPORTS = Path.of("blockclover-reports");
   private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(
      0, 1, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2), r -> Thread.ofPlatform().daemon().name("blockclover-admin-csv").unstarted(r)
   );

   private AdminCsv() {
   }

   static void write(MinecraftServer server, int page, AdminSnapshot a, boolean economy, Consumer<String> callback) {
      try {
         WRITER.execute(() -> {
            String result;
            try {
               result = save(REPORTS, page, a, economy).toString().replace('\\', '/');
            } catch (RuntimeException | IOException var7) {
               BlockClover.LOGGER.warn("Could not export Kingdom Records", var7);
               result = "";
            }

            String reply = response(result);
            server.execute(() -> callback.accept(reply));
         });
      } catch (RejectedExecutionException var6) {
         server.execute(() -> callback.accept(response("")));
      }
   }

   private static String response(String path) {
      return "{\"export\":true,\"path\":\"" + path + "\"}";
   }

   static Path save(Path directory, int page, AdminSnapshot a, boolean economy) throws IOException {
      String prefix = switch (page) {
         case 6 -> "players";
         case 7 -> "story";
         default -> throw new IllegalArgumentException("Unknown export page");
      };
      Files.createDirectories(directory);
      Path target = directory.resolve(prefix + "-" + a.now() + "-" + UUID.randomUUID() + ".csv");

      try (Writer out = Files.newBufferedWriter(target, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
         if (page == 6) {
            players(out, a.players(), economy);
         } else {
            story(out, a.story());
         }
      }

      return target;
   }

   private static void players(Writer out, List<AdminSnapshot.Player> players, boolean economy) throws IOException {
      TreeSet<String> keys = new TreeSet<>();

      for (String source : economy ? List.of("drop", "bought", "pack", "admin", "refund") : List.of("drop")) {
         for (String kind : List.of("grimoire", "race", "status")) {
            keys.add("reroll." + source + "." + kind);
         }
      }

      for (AdminSnapshot.Player player : players) {
         for (String key : player.counters().keySet()) {
            if (economy || AdminReports.gameplayCounter(key)) {
               keys.add(key);
            }
         }
      }

      out.write(
         "uuid,name,online,afk,first_seen_utc,last_seen_utc,sessions,play_ms,active_ms,afk_ms,level,level_active_ms,race,status,grimoire,story_step,step_active_ms,quit_step,area,deaths"
      );
      if (economy) {
         out.write(",essence_in,essence_out");
      }

      out.write(",boss_starts,boss_wins,boss_losses,dungeon_starts,dungeon_wins,dungeon_losses,scroll_uses");

      for (String keyx : keys) {
         out.write(44);
         field(out, keyx);
      }

      out.write("\r\n");

      for (AdminSnapshot.Player p : players) {
         Map<String, Long> c = p.counters();
         values(
            out,
            p.id(),
            p.name(),
            p.online(),
            p.afk(),
            Instant.ofEpochMilli(p.firstSeen()),
            Instant.ofEpochMilli(p.lastSeen()),
            p.sessions(),
            p.total(),
            p.active(),
            p.total() - p.active(),
            p.level(),
            p.levels().getOrDefault(p.level(), 0L),
            p.race(),
            p.status(),
            p.book(),
            p.step(),
            p.steps().getOrDefault(p.step(), 0L),
            p.quitStep(),
            p.area(),
            p.deaths()
         );
         if (economy) {
            out.write(44);
            values(out, sum(c, "essence.in."), sum(c, "essence.out."));
         }

         out.write(44);
         values(
            out,
            sum(c, "boss.start."),
            sum(c, "boss.win."),
            sum(c, "boss.loss."),
            sum(c, "dungeon.start."),
            sum(c, "dungeon.win."),
            sum(c, "dungeon.loss."),
            sum(c, "scroll.used.")
         );

         for (String keyx : keys) {
            out.write(44);
            out.write(Long.toString(c.getOrDefault(keyx, 0L)));
         }

         out.write("\r\n");
      }
   }

   private static long sum(Map<String, Long> c, String prefix) {
      long n = 0L;

      for (Entry<String, Long> e : c.entrySet()) {
         if (e.getKey().startsWith(prefix)) {
            n += e.getValue();
         }
      }

      return n;
   }

   private static void story(Writer out, List<AdminSnapshot.Stage> stages) throws IOException {
      out.write(
         "step,quest,step_id,title_key,objective_key,order,reached,completed,here,away_24h,completed_active_ms,here_active_ms,mean_completed_ms,mean_here_ms,deaths\r\n"
      );

      for (AdminSnapshot.Stage s : stages) {
         int i = s.key().indexOf(35);
         values(
            out,
            s.key(),
            i < 0 ? "" : s.key().substring(0, i),
            s.key().substring(i + 1),
            s.title(),
            s.objective(),
            s.order() + 1,
            s.reached(),
            s.completed(),
            s.here(),
            s.away(),
            s.completedActive(),
            s.hereActive(),
            s.completed() == 0 ? "" : s.completedActive() / s.completed(),
            s.here() == 0 ? "" : s.hereActive() / s.here(),
            s.deaths()
         );
         out.write("\r\n");
      }
   }

   private static void values(Writer out, Object... values) throws IOException {
      for (int i = 0; i < values.length; i++) {
         if (i != 0) {
            out.write(44);
         }

         field(out, String.valueOf(values[i]));
      }
   }

   private static void field(Writer out, String value) throws IOException {
      int i;
      for (i = 0; i < value.length(); i++) {
         char c = value.charAt(i);
         if (!Character.isSpaceChar(c) && !Character.isISOControl(c) && Character.getType(c) != 16) {
            break;
         }
      }

      if (i < value.length() && "=+-@＝＋－＠".indexOf(value.charAt(i)) >= 0) {
         value = "'" + value;
      }

      if (value.indexOf(44) < 0 && value.indexOf(34) < 0 && value.indexOf(13) < 0 && value.indexOf(10) < 0) {
         out.write(value);
      } else {
         out.write(34);
         out.write(value.replace("\"", "\"\""));
         out.write(34);
      }
   }
}
