package com.blockclover.qa;

import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.StoryClock;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class StoryDaysServerAudit {
   private static final Path COORD = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private static final Map<String, Boolean> checks = new LinkedHashMap<>();
   private static final List<String> observations = new ArrayList<>();
   private static final String A = "CloverQaA";
   private static final String B = "CloverQaB";
   private static final long FAR = 24000000L;
   private static long started;
   private static long aBefore;
   private static long bBefore;
   private static long logoutTime;
   private static long offlineStart;
   private static int phase;
   private static boolean finished;

   private StoryDaysServerAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(StoryDaysServerAudit::start);
      NeoForge.EVENT_BUS.addListener(StoryDaysServerAudit::login);
      NeoForge.EVENT_BUS.addListener(StoryDaysServerAudit::logout);
      NeoForge.EVENT_BUS.addListener(StoryDaysServerAudit::tick);
   }

   private static void start(ServerStartedEvent event) {
      MinecraftServer server = event.getServer();
      command(server, "gamerule advance_time false");
      command(server, "time set 24002000");
      started = System.nanoTime();
      signal("server_ready");
   }

   private static long personal(ServerPlayer p) {
      return (StoryClock.day(p) - 1L) * 24000L + Math.floorMod(StoryClock.timeOfDay(p) + 6000, 24000);
   }

   private static void login(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer p) {
         String var5 = p.getGameProfile().name();
         if (List.of("CloverQaA", "CloverQaB").contains(var5)) {
            if (phase == 4 && "CloverQaB".equals(var5)) {
               long elapsed = personal(p) - logoutTime;
               check("B_offline_time_did_not_count", elapsed >= 0L && elapsed <= 2L, "personal delta at login " + elapsed);
               phase = 5;
            } else {
               check(
                  var5 + "_starts_personal_day_1_at_dawn",
                  StoryClock.day(p) == 1 && StoryClock.timeOfDay(p) <= 2,
                  "realm " + p.level().getDefaultClockTime() + ", date " + StoryClock.day(p) + ", solar " + StoryClock.timeOfDay(p)
               );
            }

            QuestQa.goTo(p, "orphanage");
            QuestService.begin(p);
            if ("CloverQaA".equals(var5)) {
               signal("launch_b");
            }
         }
      }
   }

   private static void logout(PlayerLoggedOutEvent event) {
      if (phase == 3 && event.getEntity() instanceof ServerPlayer p && "CloverQaB".equals(p.getGameProfile().name())) {
         logoutTime = personal(p);
         offlineStart = p.level().getServer().getTickCount();
         command(p.level().getServer(), "time add 720000");
         phase = 4;
      }
   }

   private static void tick(Post event) {
      MinecraftServer server = event.getServer();
      if (!finished) {
         if (System.nanoTime() - started > 560000000000L) {
            check("completed_before_timeout", false, "phase " + phase);
            finish(server);
         } else if (phase == 6) {
            if (has("done_A") && has("done_B")) {
               finish(server);
            }
         } else {
            ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
            ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
            if (a != null) {
               switch (phase) {
                  case 0:
                     if (b == null || !has("joined_A") || !has("joined_B")) {
                        return;
                     }

                     long realm = a.level().getDefaultClockTime();
                     check("realm_at_least_1000_days_old", realm >= 24000000L, "realm solar ticks " + realm);
                     QuestQa.setStoryTime(a, 7, 17960);
                     bBefore = personal(b);
                     check(
                        "own_fixture_leaves_shared_sky_and_peer",
                        realm == a.level().getDefaultClockTime() && StoryClock.day(b) == 1,
                        "shared sky " + realm + ", B date " + StoryClock.day(b)
                     );
                     aBefore = server.getTickCount();
                     phase = 1;
                     break;
                  case 1:
                     if (b == null || server.getTickCount() - aBefore < 80L) {
                        return;
                     }

                     long observed = personal(b) - bBefore;
                     check("A_crosses_natural_personal_midnight", StoryClock.day(a) == 8, "A date " + StoryClock.day(a) + ", solar " + StoryClock.timeOfDay(a));
                     check(
                        "B_gains_only_own_connected_ticks",
                        StoryClock.day(b) == 1 && observed == server.getTickCount() - aBefore,
                        "B connected " + observed + " ticks; realm " + b.level().getDefaultClockTime()
                     );
                     signal("journals");
                     phase = 2;
                     break;
                  case 2:
                     if (!has("journal_A") || !has("journal_B")) {
                        return;
                     }

                     signal("disconnect_b");
                     phase = 3;
                  case 3:
                  default:
                     break;
                  case 4:
                     if (b != null || server.getTickCount() - offlineStart < 120L) {
                        return;
                     }

                     check(
                        "realm_jump_does_not_jump_online_A",
                        StoryClock.day(a) == 8 && a.level().getDefaultClockTime() >= 24720000L,
                        "A day " + StoryClock.day(a) + ", realm ticks " + a.level().getDefaultClockTime()
                     );
                     signal("rejoin_b");
                     break;
                  case 5:
                     if (b == null || !has("rejoined_B")) {
                        return;
                     }

                     check(
                        "separate_owner_dates_after_rejoin",
                        StoryClock.day(a) == 8
                           && StoryClock.day(b) == 1
                           && a.level().dimension() == HageWorld.LEVEL
                           && b.level().dimension() == HageWorld.LEVEL,
                        "A day " + StoryClock.day(a) + ", B day " + StoryClock.day(b)
                     );
                     signal("done");
                     phase = 6;
               }
            }
         }
      }
   }

   private static void command(MinecraftServer server, String cmd) {
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
   }

   private static boolean has(String name) {
      return Files.isRegularFile(COORD.resolve(name + ".txt"));
   }

   private static void signal(String name) {
      try {
         if (!has(name)) {
            Files.writeString(COORD.resolve(name + ".txt"), name);
         }
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static void check(String name, boolean ok, String observation) {
      checks.put(name, ok);
      observations.add(name + " " + observation);
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      Map<String, Object> report = Map.of(
         "scenario",
         "story_days_two_player",
         "dedicated",
         server.isDedicatedServer(),
         "checks",
         checks,
         "observations",
         observations,
         "status",
         checks.containsValue(false) ? "failed" : "passed"
      );

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }

      server.halt(false);
   }
}
