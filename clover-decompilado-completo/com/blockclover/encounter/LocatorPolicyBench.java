package com.blockclover.encounter;

import com.blockclover.combat.Combat;
import com.mojang.authlib.GameProfile;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class LocatorPolicyBench {
   private static final int SIZE = 200;
   private static final int ROUNDS = 17;
   private static final int PASSES = 12;
   private static final ThreadMXBean CLOCK = ManagementFactory.getThreadMXBean();

   private LocatorPolicyBench() {
   }

   public static Map<String, Object> run(MinecraftServer server) {
      return run(server, 200, FightGroups::canReceive, "complete encounter policy");
   }

   public static Map<String, Object> comparePlayerCache(MinecraftServer server) {
      return run(
         server,
         300,
         (viewer, peer) -> !viewer.hasData(FightGroups.CLAIM)
               && !peer.hasData(FightGroups.CLAIM)
               && Combat.claimOf(viewer).owner() == null
               && Combat.claimOf(peer).owner() == null
            ? !FightGroups.shouldGhost(viewer, peer)
            : FightGroups.canReceive(viewer, peer),
         "previous per-pair attachment checks"
      );
   }

   private static Map<String, Object> run(MinecraftServer server, int size, BiPredicate<ServerPlayer, ServerPlayer> baseline, String baselineName) {
      boolean reverse = Boolean.parseBoolean(System.getenv("CLOVER_QA_LOCATOR_REVERSE"));
      if (!CLOCK.isCurrentThreadCpuTimeSupported()) {
         throw new IllegalStateException("Server CPU clock unavailable");
      } else {
         if (!CLOCK.isThreadCpuTimeEnabled()) {
            CLOCK.setThreadCpuTimeEnabled(true);
         }

         ServerLevel level = server.overworld();
         ServerGamePacketListenerImpl noSync = (new FakePlayer(level, profile(size))).connection;
         ServerPlayer[] players = new ServerPlayer[size];

         for (int i = 0; i < size; i++) {
            GameProfile profile = profile(i);
            players[i] = (i & 1) == 0
               ? new ServerPlayer(server, level, profile, ClientInformation.createDefault())
               : new ServerPlayer(server, level, profile, ClientInformation.createDefault()) {};
            players[i].connection = noSync;
            players[i].setPos(i % 20, 100.0, i / 20);
         }

         Map<String, Object> result = new LinkedHashMap<>();
         result.put("units", "elapsed and current server thread CPU ns for twelve sweeps of all ordered player pairs");
         result.put("players", size);
         result.put("baseline", baselineName);
         result.put("callsPerSample", size * (size - 1) * 12);
         result.put("specializedFirstInRoundZero", reverse);
         result.put("ordinary", compare(players, reverse, baseline));

         for (int i = 0; i < size; i += 10) {
            claim(players, i, i / 10);
         }

         result.put("tenPercentClaimed", compare(players, !reverse, baseline));

         for (int i = 0; i < size; i++) {
            if (i % 10 != 0) {
               claim(players, i, i);
            }
         }

         result.put("allClaimed", compare(players, reverse, baseline));
         return result;
      }
   }

   private static GameProfile profile(int index) {
      return new GameProfile(new UUID(5507730139513844300L, index), "Locator" + index);
   }

   private static void claim(ServerPlayer[] players, int index, int kind) {
      ServerPlayer player = players[index];
      UUID owner = players[(index + 1) % players.length].getUUID();
      Combat.claim(player, "boar", 2, owner, false);
      switch (kind % 3) {
         case 1:
            player.setData(FightGroups.CLAIM, FightClaim.PUBLIC);
            break;
         case 2:
            player.setData(FightGroups.CLAIM, new FightClaim(Optional.of(owner), Optional.of(new Vec3(8.0, 100.0, 0.0))));
      }
   }

   private static Map<String, Object> compare(ServerPlayer[] players, boolean reverse, BiPredicate<ServerPlayer, ServerPlayer> baseline) {
      int visible = 0;

      for (ServerPlayer viewer : players) {
         for (ServerPlayer peer : players) {
            if (peer != viewer) {
               boolean complete = FightGroups.canReceive(viewer, peer);
               if (FightGroups.canTrack(viewer, peer) != complete) {
                  throw new IllegalStateException("Locator parity");
               }

               if (complete) {
                  visible++;
               }
            }
         }
      }

      long[] completeCpu = new long[17];
      long[] specializedCpu = new long[17];
      long[] completeWall = new long[17];
      long[] specializedWall = new long[17];

      for (int round = -12; round < 17; round++) {
         boolean first = (round & 1) == 1 ^ reverse;
         LocatorPolicyBench.Duration firstTime = measure(players, first ? FightGroups::canTrack : baseline, visible);
         LocatorPolicyBench.Duration secondTime = measure(players, first ? baseline : FightGroups::canTrack, visible);
         if (round >= 0) {
            LocatorPolicyBench.Duration completex = first ? secondTime : firstTime;
            LocatorPolicyBench.Duration specialized = first ? firstTime : secondTime;
            completeCpu[round] = completex.cpu();
            specializedCpu[round] = specialized.cpu();
            completeWall[round] = completex.elapsed();
            specializedWall[round] = specialized.elapsed();
         }
      }

      return Map.of(
         "visibleOrderedPairs",
         visible,
         "pairsCompared",
         players.length * (players.length - 1),
         "completeCpuNs",
         completeCpu,
         "specializedCpuNs",
         specializedCpu,
         "completeWallNs",
         completeWall,
         "specializedWallNs",
         specializedWall
      );
   }

   private static LocatorPolicyBench.Duration measure(ServerPlayer[] players, BiPredicate<ServerPlayer, ServerPlayer> policy, int expected) {
      int visible = 0;
      long start = CLOCK.getCurrentThreadCpuTime();
      long wallStart = System.nanoTime();

      for (int pass = 0; pass < 12; pass++) {
         for (ServerPlayer viewer : players) {
            for (ServerPlayer peer : players) {
               if (viewer != peer && policy.test(viewer, peer)) {
                  visible++;
               }
            }
         }
      }

      long elapsed = System.nanoTime() - wallStart;
      long ns = CLOCK.getCurrentThreadCpuTime() - start;
      if (visible != expected * 12) {
         throw new IllegalStateException("Locator parity during measurement");
      } else {
         return new LocatorPolicyBench.Duration(ns, elapsed);
      }
   }

   private record Duration(long cpu, long elapsed) {
   }
}
