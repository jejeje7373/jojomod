package com.blockclover.combat.clash;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class ClashLoadAudit {
   private static final String[] MOVES = new String[]{
      "magna_exploding_fireball", "noelle_sea_dragons_waterball", "heath_ice_funeral", "luck_thunderclap_crumbling_orb"
   };
   private static final int WARMUP = 30;
   private static final int SAMPLES = 100;

   private ClashLoadAudit() {
   }

   public static Map<String, Object> run(MinecraftServer server) {
      List<FakePlayer> owners = new ArrayList<>();

      for (int i = 0; i < 300; i++) {
         owners.add(new FakePlayer(server.overworld(), new GameProfile(new UUID(42026L, i), "ClashQa" + i)) {
            public boolean canHarmPlayer(Player other) {
               return true;
            }
         });
      }

      Map<String, Object> report = new LinkedHashMap<>();

      try {
         report.put("contact_resolution", verifyContacts(server, owners));

         for (int size : new int[]{20, 100, 200, 300}) {
            for (ClashLoadAudit.Layout layout : ClashLoadAudit.Layout.values()) {
               List<ClashLoadAudit.Flight> flights = new ArrayList<>();

               for (int i = 0; i < size; i++) {
                  int group = i / 4;
                  double pitch = layout == ClashLoadAudit.Layout.SPREAD ? 96.0 : 3.0;
                  Vec3 start = new Vec3(group % 10 * pitch + i % 2 * 1.5, 100.0, group / 10 * pitch + i / 2 % 2 * 1.5);
                  String move = MOVES[i % MOVES.length];
                  if (layout == ClashLoadAudit.Layout.COINCIDENT) {
                     start = new Vec3(0.0, 100.0, 0.0);
                     move = MOVES[0];
                  }

                  flights.add(new ClashLoadAudit.Flight(owners.get(i), move, start));
               }

               Collections.shuffle(flights, new Random(1000L + size));
               flights.forEach(ClashIndex::add);

               for (int i = 0; i < 30; i++) {
                  ClashIndex.tick(false);
                  ClashIndex.tick(true);
               }

               long[] before = new long[100];
               long[] after = new long[100];

               for (int i = 0; i < 100; i++) {
                  if ((i & 1) == 0) {
                     before[i] = timed(false);
                     after[i] = timed(true);
                  } else {
                     after[i] = timed(true);
                     before[i] = timed(false);
                  }
               }

               for (ClashLoadAudit.Flight flight : flights) {
                  if (flight.steps != 260) {
                     throw new IllegalStateException("Skipped live flight");
                  }

                  flight.finished = true;
               }

               ClashIndex.tick();
               report.put(layout.name().toLowerCase(Locale.ROOT) + "_" + size, Map.of("exhaustive", summary(before), "indexed", summary(after)));
            }
         }

         report.put("status", "passed");
      } finally {
         ClashIndex.clear();
      }

      return report;
   }

   private static long timed(boolean indexed) {
      long start = System.nanoTime();
      ClashIndex.tick(indexed);
      return System.nanoTime() - start;
   }

   private static Map<String, Object> summary(long[] nanos) {
      Arrays.sort(nanos);
      return Map.of(
         "samples",
         100,
         "mean_ms",
         Arrays.stream(nanos).average().orElseThrow() / 1000000.0,
         "median_ms",
         nanos[49] / 1000000.0,
         "p95_ms",
         nanos[94] / 1000000.0,
         "p99_ms",
         nanos[98] / 1000000.0,
         "max_ms",
         nanos[99] / 1000000.0
      );
   }

   private static Map<String, Object> verifyContacts(MinecraftServer server, List<FakePlayer> owners) {
      ServerScoreboard board = server.getScoreboard();
      String teamName = "clash" + Long.toUnsignedString(System.nanoTime(), 36);
      PlayerTeam team = board.addPlayerTeam(teamName);

      Object var18;
      try {
         board.addPlayerToTeam(owners.get(3).getScoreboardName(), team);
         board.addPlayerToTeam(owners.get(4).getScoreboardName(), team);
         Map<String, Object> results = new LinkedHashMap<>();

         for (boolean indexed : new boolean[]{false, true}) {
            Vec3 center = new Vec3(0.0, 100.0, 0.0);
            Vec3 far = center.add(0.0, 0.0, 1000.0);
            List<ClashLoadAudit.Flight> flights = new ArrayList<>();
            flights.add(new ClashLoadAudit.Flight(owners.get(0), MOVES[0], center, center, 1.5));
            flights.add(new ClashLoadAudit.Flight(owners.get(1), MOVES[1], center.add(-400.0, 0.0, 0.0), center.add(400.0, 0.0, 0.0), 1.0));
            flights.add(new ClashLoadAudit.Flight(owners.get(2), MOVES[1], center.add(0.0, 0.0, -400.0), center.add(0.0, 0.0, 400.0), 1.0));
            flights.add(new ClashLoadAudit.Flight(owners.get(3), MOVES[0], far, far, 1.0));
            Vec3 edge = far.add(ClashTraits.get().tuning().unionReach(), 0.0, 0.0);
            flights.add(new ClashLoadAudit.Flight(owners.get(4), MOVES[3], edge, edge, 1.0));

            for (int i = flights.size(); i < 20; i++) {
               flights.add(new ClashLoadAudit.Flight(owners.get(i), MOVES[0], far.add(i * 10, 0.0, 0.0)));
            }

            flights.forEach(ClashIndex::add);
            ClashIndex.tick(indexed);
            if (!flights.get(0).ended
               || !flights.get(1).ended
               || flights.get(2).ended
               || !center.equals(flights.get(0).stoppedAt)
               || !center.equals(flights.get(1).stoppedAt)
               || !flights.get(3).united
               || flights.get(3).ended
               || !flights.get(4).ended) {
               throw new IllegalStateException("Tie, contact order or Union failed (indexed=" + indexed + ")");
            }

            results.put(indexed ? "indexed" : "exhaustive", Map.of("tie_stopped", List.of(0, 1), "simultaneous_survivor", 2, "union_host", 3, "spent_bolt", 4));
            ClashIndex.clear();
         }

         var18 = results;
      } finally {
         board.removePlayerTeam(team);
      }

      return (Map<String, Object>)var18;
   }

   private static final class Flight extends ClashIndex.Piece {
      final Vec3[] sweep;
      int steps;
      boolean finished;
      boolean contactFixture;
      Vec3 stoppedAt;

      Flight(FakePlayer owner, String move, Vec3 start) {
         super(owner, move, 1L, 0, 1.0);
         this.sweep = new Vec3[]{start, start.add(0.0, 0.0, 0.3)};
      }

      Flight(FakePlayer owner, String move, Vec3 start, Vec3 end, double power) {
         super(owner, move, 1L, 0, power);
         this.sweep = new Vec3[]{start, end};
         this.contactFixture = true;
      }

      @Override
      protected Vec3[] segment(long tick) {
         this.steps++;
         return this.sweep;
      }

      @Override
      protected boolean gone(long tick) {
         return this.finished;
      }

      @Override
      protected void stop(Vec3 at) {
         if (!this.contactFixture) {
            throw new IllegalStateException("Non-contacting QA pieces touched");
         } else {
            this.stoppedAt = at;
         }
      }

      @Override
      protected boolean union(ClashIndex.Piece bolt, ClashRules.Union union) {
         return this.contactFixture;
      }
   }

   private static enum Layout {
      SPREAD,
      CLUSTER,
      COINCIDENT;
   }
}
