package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightGroups;
import com.blockclover.performance.PerfTraffic;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class FightGroupLoadAudit {
   private static final int GROUPS = 32;
   private static final int SETTLE = 100;
   private static final int TICKS = 120;
   private static final List<String> PHASES = List.of("public", "road", "boss", "two_sites");
   private static final List<ChunkPos> SITES = List.of(new ChunkPos(0, 0), new ChunkPos(16, 0));
   private final List<FightGroupLoadAudit.Group> groups = new ArrayList<>();
   private final Map<String, Object> windows = new LinkedHashMap<>();
   private final long[] times = new long[120];
   private ServerSocketChannel listener;
   private CompletableFuture<Void> ground;
   private long startTick;
   private long startBytes;
   private int phase;
   private int age;
   private boolean done;

   static void register() {
      FightGroupLoadAudit audit = new FightGroupLoadAudit();
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, e -> audit.startTick = System.nanoTime());
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!audit.done) {
            try {
               audit.tick(e.getServer());
            } catch (Exception var3) {
               audit.finish(e.getServer(), var3.toString());
            }
         }
      });
   }

   private void tick(MinecraftServer server) throws Exception {
      ServerLevel level = server.overworld();
      if (this.listener == null) {
         this.listener = LoadClientConnection.listen();
         this.ground = CompletableFuture.allOf(
            SITES.stream().map(site -> level.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, site, 2)).toArray(CompletableFuture[]::new)
         );
      }

      if (this.ground.isDone()) {
         this.ground.join();
         if (this.groups.size() < 32) {
            this.join(level, this.groups.size());
         } else {
            for (int slot = 0; slot < this.groups.size(); slot++) {
               FightGroupLoadAudit.Group group = this.groups.get(slot);
               group.link.advance(group.viewer);
               double site = this.phase == 3 && slot >= 16 ? 256.0 : 0.0;
               double x = group.start.x + site + 0.2 * Math.sin((this.age + slot) * 0.08);
               float yaw = (this.age * 2 + group.viewer.getId()) % 360;
               group.viewer.connection.handleMovePlayer(new PosRot(x, group.viewer.getY(), group.start.z, yaw, 0.0F, true, false));
               group.viewer.setYBodyRot(group.viewer.getYRot());
               group.npc.setYRot(this.age * 2 % 360);
            }

            if (++this.age == 100) {
               PerfTraffic.start(server);
               PerfTraffic.drain();
               this.startBytes = this.bytes();
            }

            if (this.age > 100) {
               int i = this.age - 100 - 1;
               this.times[i] = System.nanoTime() - this.startTick;
               if (i == 119) {
                  String name = PHASES.get(this.phase);
                  Map<String, PerfTraffic.Traffic> traffic = PerfTraffic.stop();
                  long ghostPackets = traffic.entrySet()
                     .stream()
                     .filter(e -> e.getKey().endsWith("/blockclover:ghost_pose"))
                     .mapToLong(e -> e.getValue().packets())
                     .sum();
                  ChunkMap map = level.getChunkSource().chunkMap;
                  List<Integer> pairings = this.groups.stream().map(gx -> map.getPlayersWatching(gx.npc).size()).toList();
                  int watchers = pairings.stream().mapToInt(Integer::intValue).sum();
                  Arrays.sort(this.times);
                  this.windows
                     .put(
                        name,
                        Map.of(
                           "ticks",
                           120,
                           "tcp_bytes",
                           this.bytes() - this.startBytes,
                           "ghost_packets",
                           ghostPackets,
                           "npc_pairings",
                           watchers,
                           "tick_p50_ms",
                           this.times[60] / 1000000.0,
                           "tick_p95_ms",
                           this.times[114] / 1000000.0
                        )
                     );
                  int expectedGhosts = this.phase < 2 ? 0 : 32 * ((this.phase == 2 ? 32 : 16) - 1) * 120 / 2;
                  if (watchers != (this.phase == 0 ? 1024 : 32) || ghostPackets != expectedGhosts) {
                     throw new IllegalStateException(
                        name
                           + " pairings="
                           + pairings
                           + " ghost packets="
                           + ghostPackets
                           + " viewers at "
                           + this.groups.stream().map(gx -> gx.viewer.blockPosition().toShortString()).toList()
                           + " NPCs at "
                           + this.groups.stream().map(gx -> gx.npc.blockPosition().toShortString()).toList()
                     );
                  } else if (++this.phase == PHASES.size()) {
                     this.finish(server, null);
                  } else {
                     this.age = 0;

                     for (int slot = 0; slot < this.groups.size(); slot++) {
                        FightGroupLoadAudit.Group g = this.groups.get(slot);
                        if (this.phase == 1) {
                           FightGroups.claim(g.npc, g.viewer);
                        }

                        if (this.phase == 2) {
                           FightGroups.claimBoss(g.npc, g.viewer);
                        }

                        if (this.phase == 3 && slot >= 16) {
                           g.npc.discard();
                           Vec3 to = home(level, slot, 256);
                           g.viewer.teleportTo(level, to.x, to.y, to.z, Set.of(), 0.0F, 0.0F, true);
                           Mob next = npc(level, to, g.viewer);
                           this.groups.set(slot, new FightGroupLoadAudit.Group(g.viewer, g.link, next, g.start));
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private long bytes() {
      return this.groups.stream().mapToLong(g -> g.link.receivedBytes()).sum();
   }

   private static Vec3 home(ServerLevel level, int index, int shift) {
      int x = 8 + index % 8 + shift;
      int z = 8 + index / 8;
      return new Vec3(x + 0.5, level.getHeight(Types.MOTION_BLOCKING, x, z), z + 0.5);
   }

   private void join(ServerLevel level, int slot) throws Exception {
      MinecraftServer server = level.getServer();
      GameProfile profile = new GameProfile(new UUID(18978049423143494L, slot + 1), "FightLoad" + slot);
      ClientInformation info = ClientInformation.createDefault();
      var viewer = new ServerPlayer(server, level, profile, info) {
         {
            Objects.requireNonNull(FightGroupLoadAudit.this);
         }
      };
      Vec3 feet = home(level, slot, 0);
      viewer.setData(CloverAttachments.HAGE_PLACED, true);
      viewer.snapTo(feet, 0.0F, 0.0F);
      LoadClientConnection link = LoadClientConnection.open(server, this.listener);
      server.getPlayerList().placeNewPlayer(link, viewer, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      viewer.connection.markClientLoaded();
      CloverStats.setRace(viewer, "human", "commoner");
      this.groups.add(new FightGroupLoadAudit.Group(viewer, link, npc(level, feet, null), feet));
   }

   private static Mob npc(ServerLevel level, Vec3 feet, ServerPlayer owner) {
      Mob npc = (Mob)EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
      if (npc == null) {
         throw new IllegalStateException("Missing QA NPC");
      } else {
         npc.setNoAi(true);
         npc.setPersistenceRequired();
         npc.snapTo(feet.add(0.0, 0.0, 4.0), 0.0F, 0.0F);
         if (owner != null) {
            FightGroups.claimBoss(npc, owner);
         }

         if (!level.addFreshEntity(npc)) {
            throw new IllegalStateException("QA NPC spawn failed");
         } else {
            return npc;
         }
      }
   }

   private void finish(MinecraftServer server, String failure) {
      this.done = true;
      PerfTraffic.stop();
      LinkedHashMap<String, Object> report = new LinkedHashMap<>();
      report.put("status", failure == null ? "passed" : "failed");
      if (failure != null) {
         report.put("error", failure);
      }

      report.put("clients", this.groups.size());
      report.put("windows", this.windows);

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));

         for (FightGroupLoadAudit.Group g : this.groups) {
            g.npc.discard();
            server.getPlayerList().remove(g.viewer);
            g.link.closePair();
         }

         if (this.listener != null) {
            this.listener.close();
         }

         SITES.forEach(site -> server.overworld().getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, site, 2));
      } catch (Exception var9) {
         BlockClover.LOGGER.error("Fight load audit shutdown", var9);
      } finally {
         server.halt(false);
      }
   }

   private record Group(ServerPlayer viewer, LoadClientConnection link, Mob npc, Vec3 start) {
   }
}
