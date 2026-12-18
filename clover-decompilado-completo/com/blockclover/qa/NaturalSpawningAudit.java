package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.FighterKits;
import com.blockclover.performance.NaturalSpawningOptimization;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.nio.channels.ServerSocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class NaturalSpawningAudit {
   private static final int OVERWORLD_BENCH_PLAYERS = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_OVERWORLD_PLAYERS", "0"));
   private static final int OVERWORLD_BENCH_TICKS = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_OVERWORLD_TICKS", "240"));
   private static final int PARITY_WINDOW_TICKS = 600;
   private static final int GRID_PLAYERS = 24;
   private final List<NaturalSpawningAudit.SimPlayer> activePlayers = new ArrayList<>();
   private final List<ChunkPos> overworldTickets = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<String> failures = new ArrayList<>();
   private ServerLevel overworld;
   private ServerLevel hage;
   private ServerSocketChannel listener;
   private CompletableFuture<?> preload;
   private NaturalSpawningAudit.Phase phase = NaturalSpawningAudit.Phase.PRELOAD;
   private Vec3 overworldBase;
   private int phaseTick;
   private int vanillaMonstersPeak;
   private int vanillaMonstersEnd;
   private int vanillaCreaturesSpawned;
   private int vanillaMaxMonstersCap;
   private int vanillaMaxCreaturesCap;
   private int slicedMonstersPeak;
   private int slicedMonstersEnd;
   private int slicedCreaturesSpawned;
   private int slicedMaxMonstersCap;
   private int slicedMaxCreaturesCap;
   private boolean slicedObservedStride4;
   private boolean slicedObservedGrid;
   private long tickStartedNanos;
   private long[] benchVanillaTimes;
   private long[] benchOptimizedTimes;
   private List<Vec3> overworldBenchHubs = List.of();
   private Mob hageTestNpc;
   private long lastAppliedTime = -1L;

   static void register() {
      NaturalSpawningAudit audit = new NaturalSpawningAudit();
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, audit::pre);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, audit::post);
   }

   private void pre(Pre event) {
      if (this.phase != NaturalSpawningAudit.Phase.DONE) {
         MinecraftServer server = event.getServer();
         this.tickStartedNanos = System.nanoTime();

         try {
            if (this.overworld == null) {
               if (!server.isDedicatedServer()) {
                  throw new IllegalStateException("Dedicated QA only");
               }

               this.overworld = Objects.requireNonNull(server.overworld());
               this.hage = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
               this.listener = LoadClientConnection.listen();
               server.getGameRules().set(GameRules.SPAWN_MOBS, true, server);
               server.getGameRules().set(GameRules.SPAWN_MONSTERS, true, server);
               server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
               ChunkPos baseChunk = new ChunkPos(0, 0);
               this.overworldTickets.add(baseChunk);
               this.preload = CompletableFuture.allOf(
                  this.overworld.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, baseChunk, 6),
                  this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(0, 0), 2),
                  this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(35, 35), 1)
               );
            }

            for (NaturalSpawningAudit.SimPlayer sim : this.activePlayers) {
               sim.link().advance(sim.player());
            }

            if (this.phase == NaturalSpawningAudit.Phase.VANILLA_PARITY || this.phase == NaturalSpawningAudit.Phase.SLICED_PARITY) {
               long mod400 = Math.floorMod(this.overworld.getGameTime(), 400L);
               this.setTimeOfDay(server, mod400 < 24L ? 6000L : 18000L);
            }
         } catch (Exception var5) {
            this.fail(server, var5);
         }
      }
   }

   private void post(Post event) {
      long elapsed = System.nanoTime() - this.tickStartedNanos;
      if (this.phase != NaturalSpawningAudit.Phase.DONE) {
         MinecraftServer server = event.getServer();

         try {
            switch (this.phase) {
               case PRELOAD:
                  if (this.preload != null && this.preload.isDone()) {
                     this.preload.join();
                     this.overworldBase = prepareGrassSpawningArena(this.overworld, 0, 0);
                     NaturalSpawningAudit.SimPlayer solo = this.joinPlayer(server, this.overworld, 0, this.overworldBase, GameType.SURVIVAL);
                     this.activePlayers.add(solo);
                     releaseTickets(this.overworld, this.overworldTickets);
                     NaturalSpawningOptimization.setQaOverride(null);
                     this.phase = NaturalSpawningAudit.Phase.SMALL_SERVER_CHECK;
                     this.phaseTick = 0;
                     break;
                  }

                  return;
               case SMALL_SERVER_CHECK:
                  if (++this.phaseTick < 10) {
                     return;
                  }

                  NaturalSpawningOptimization.SpawningStats statsx = (NaturalSpawningOptimization.SpawningStats)this.overworld.getChunkSource();
                  int stride = statsx.blockclover$lastSpawningStride();
                  boolean grid = statsx.blockclover$lastSpatialGridActive();
                  int candidateChunks = this.overworld.getChunkSource().getLastSpawnState() != null
                     ? this.overworld.getChunkSource().getLastSpawnState().getSpawnableChunkCount()
                     : -1;
                  Map<String, Object> small = new LinkedHashMap<>();
                  small.put("players", this.overworld.players().size());
                  small.put("spawnableChunks", candidateChunks);
                  small.put("stride", stride);
                  small.put("spatialGridActive", grid);
                  this.report.put("small_server_parity", small);
                  if (stride != 1) {
                     this.failures.add("Small server stride was " + stride + " (expected 1)");
                  }

                  if (grid) {
                     this.failures.add("Small server spatial grid was active for 1 player (expected false)");
                  }

                  clearNaturalMobs(this.overworld);
                  NaturalSpawningOptimization.setQaOverride(new NaturalSpawningOptimization.QaOverride(false, 1, 600, 8));
                  this.phase = NaturalSpawningAudit.Phase.VANILLA_PARITY;
                  this.phaseTick = 0;
                  break;
               case VANILLA_PARITY:
                  this.phaseTick++;
                  int monstersx = countNaturalMobs(this.overworld, MobCategory.MONSTER);
                  int creaturesx = countNaturalMobs(this.overworld, MobCategory.CREATURE);
                  if (monstersx > this.vanillaMonstersPeak) {
                     this.vanillaMonstersPeak = monstersx;
                  }

                  if (creaturesx > this.vanillaCreaturesSpawned) {
                     this.vanillaCreaturesSpawned = creaturesx;
                  }

                  SpawnState stx = this.overworld.getChunkSource().getLastSpawnState();
                  if (stx != null) {
                     this.vanillaMaxMonstersCap = Math.max(
                        this.vanillaMaxMonstersCap, MobCategory.MONSTER.getMaxInstancesPerChunk() * stx.getSpawnableChunkCount() / 289
                     );
                     this.vanillaMaxCreaturesCap = Math.max(
                        this.vanillaMaxCreaturesCap, MobCategory.CREATURE.getMaxInstancesPerChunk() * stx.getSpawnableChunkCount() / 289
                     );
                  }

                  if (this.phaseTick < 600) {
                     return;
                  }

                  this.vanillaMonstersEnd = monstersx;
                  clearNaturalMobs(this.overworld);
                  NaturalSpawningOptimization.setQaOverride(new NaturalSpawningOptimization.QaOverride(true, 4, 1, 0));
                  this.phase = NaturalSpawningAudit.Phase.SLICED_PARITY;
                  this.phaseTick = 0;
                  break;
               case SLICED_PARITY:
                  this.phaseTick++;
                  NaturalSpawningOptimization.SpawningStats stats = (NaturalSpawningOptimization.SpawningStats)this.overworld.getChunkSource();
                  if (stats.blockclover$lastSpawningStride() == 4) {
                     this.slicedObservedStride4 = true;
                  }

                  if (stats.blockclover$lastSpatialGridActive()) {
                     this.slicedObservedGrid = true;
                  }

                  int monsters = countNaturalMobs(this.overworld, MobCategory.MONSTER);
                  int creatures = countNaturalMobs(this.overworld, MobCategory.CREATURE);
                  if (monsters > this.slicedMonstersPeak) {
                     this.slicedMonstersPeak = monsters;
                  }

                  if (creatures > this.slicedCreaturesSpawned) {
                     this.slicedCreaturesSpawned = creatures;
                  }

                  SpawnState st = this.overworld.getChunkSource().getLastSpawnState();
                  if (st != null) {
                     this.slicedMaxMonstersCap = Math.max(
                        this.slicedMaxMonstersCap, MobCategory.MONSTER.getMaxInstancesPerChunk() * st.getSpawnableChunkCount() / 289
                     );
                     this.slicedMaxCreaturesCap = Math.max(
                        this.slicedMaxCreaturesCap, MobCategory.CREATURE.getMaxInstancesPerChunk() * st.getSpawnableChunkCount() / 289
                     );
                  }

                  if (this.phaseTick < 600) {
                     return;
                  }

                  this.slicedMonstersEnd = monsters;
                  Map<String, Object> parity = new LinkedHashMap<>();
                  parity.put("windowTicks", 600);
                  parity.put("vanillaMonstersPeak", this.vanillaMonstersPeak);
                  parity.put("vanillaMonstersEnd", this.vanillaMonstersEnd);
                  parity.put("vanillaCreaturesPeak", this.vanillaCreaturesSpawned);
                  parity.put("vanillaMonstersCap", this.vanillaMaxMonstersCap);
                  parity.put("vanillaCreaturesCap", this.vanillaMaxCreaturesCap);
                  parity.put("slicedMonstersPeak", this.slicedMonstersPeak);
                  parity.put("slicedMonstersEnd", this.slicedMonstersEnd);
                  parity.put("slicedCreaturesPeak", this.slicedCreaturesSpawned);
                  parity.put("slicedMonstersCap", this.slicedMaxMonstersCap);
                  parity.put("slicedCreaturesCap", this.slicedMaxCreaturesCap);
                  parity.put("slicedObservedStride4", this.slicedObservedStride4);
                  parity.put("slicedObservedSpatialGrid", this.slicedObservedGrid);
                  this.report.put("overworld_mob_parity", parity);
                  if (!this.slicedObservedStride4) {
                     this.failures.add("Sliced parity did not observe stride 4");
                  }

                  if (!this.slicedObservedGrid) {
                     this.failures.add("Sliced parity did not observe spatial grid active");
                  }

                  if (this.vanillaMonstersPeak <= 0) {
                     this.failures.add("Vanilla baseline spawned 0 monsters");
                  }

                  if (this.slicedMonstersPeak <= 0) {
                     this.failures.add("Sliced mode spawned 0 monsters");
                  }

                  if (this.vanillaMonstersPeak > 10 && this.slicedMonstersPeak < this.vanillaMonstersPeak * 0.5) {
                     this.failures.add("Sliced monster peak " + this.slicedMonstersPeak + " too low vs vanilla " + this.vanillaMonstersPeak);
                  }

                  if (this.slicedMonstersPeak > this.slicedMaxMonstersCap + 12) {
                     this.failures.add("Sliced monsters " + this.slicedMonstersPeak + " exceeded cap " + this.slicedMaxMonstersCap);
                  }

                  if (this.vanillaCreaturesSpawned > 0 && this.slicedCreaturesSpawned <= 0) {
                     this.failures.add("Sliced mode spawned 0 animals while vanilla spawned " + this.vanillaCreaturesSpawned);
                  }

                  if (this.slicedCreaturesSpawned > this.slicedMaxCreaturesCap + 8) {
                     this.failures.add("Sliced animals " + this.slicedCreaturesSpawned + " exceeded cap " + this.slicedMaxCreaturesCap);
                  }

                  NaturalSpawningOptimization.setQaOverride(null);
                  this.phase = NaturalSpawningAudit.Phase.GRID_SETUP;
                  this.phaseTick = 0;
                  break;
               case GRID_SETUP:
                  if (this.activePlayers.size() < 24) {
                     int idx = this.activePlayers.size();
                     double angle = idx * 2.0 * Math.PI / 24.0;
                     double radius = idx % 4 * 95.0;
                     double x = Math.round(Math.cos(angle) * radius) + 0.5;
                     double z = Math.round(Math.sin(angle) * radius) + 0.5;
                     GameType mode = idx != 23 && idx != 22 ? GameType.SURVIVAL : GameType.SPECTATOR;
                     Vec3 pos = new Vec3(x, this.overworldBase.y + 8.0, z);
                     this.activePlayers.add(this.joinPlayer(server, this.overworld, idx, pos, mode));
                     return;
                  }

                  this.phase = NaturalSpawningAudit.Phase.GRID_CHECK;
                  this.phaseTick = 0;
                  break;
               case GRID_CHECK:
                  if (++this.phaseTick < 3) {
                     return;
                  }

                  this.verifySpatialGridEquivalence(this.overworld);
                  this.phase = NaturalSpawningAudit.Phase.HAGE_NPC_CHECK;
                  this.phaseTick = 0;
                  break;
               case HAGE_NPC_CHECK:
                  this.verifyHageAndBlockCloverSpawning();
                  if (OVERWORLD_BENCH_PLAYERS > 0) {
                     this.teardownPlayers(server);
                     this.overworldBenchHubs = buildOverworldBenchHubs();
                     List<CompletableFuture<?>> loads = new ArrayList<>();

                     for (Vec3 hub : this.overworldBenchHubs) {
                        ChunkPos cp = ChunkPos.containing(BlockPos.containing(hub));
                        this.overworldTickets.add(cp);
                        loads.add(this.overworld.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, cp, 4));
                     }

                     this.preload = CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new));
                     this.phase = NaturalSpawningAudit.Phase.OW_BENCH_PRELOAD;
                     this.phaseTick = 0;
                  } else {
                     this.phase = NaturalSpawningAudit.Phase.TEARDOWN;
                     this.phaseTick = 0;
                  }
                  break;
               case OW_BENCH_PRELOAD:
                  if (!this.preload.isDone()) {
                     return;
                  }

                  this.preload.join();
                  this.setTimeOfDay(server, 18000L);
                  this.phase = NaturalSpawningAudit.Phase.OW_BENCH_SETUP;
                  this.phaseTick = 0;
                  break;
               case OW_BENCH_SETUP:
                  for (int batch = 0; this.activePlayers.size() < OVERWORLD_BENCH_PLAYERS && batch < 8; batch++) {
                     int idx = this.activePlayers.size();
                     Vec3 hub = this.overworldBenchHubs.get(idx % this.overworldBenchHubs.size());
                     double ox = (idx / this.overworldBenchHubs.size() % 5 - 2) * 5.0;
                     double oz = (idx / (this.overworldBenchHubs.size() * 5) % 5 - 2) * 5.0;
                     int bx = (int)Math.floor(hub.x + ox);
                     int bz = (int)Math.floor(hub.z + oz);
                     int by = Math.max(64, this.overworld.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) + 2);
                     this.activePlayers.add(this.joinPlayer(server, this.overworld, 1000 + idx, new Vec3(bx + 0.5, by, bz + 0.5), GameType.SURVIVAL));
                  }

                  if (this.activePlayers.size() < OVERWORLD_BENCH_PLAYERS) {
                     return;
                  }

                  releaseTickets(this.overworld, this.overworldTickets);
                  if (++this.phaseTick < 60) {
                     return;
                  }

                  NaturalSpawningOptimization.setQaOverride(new NaturalSpawningOptimization.QaOverride(false, 1, 600, 8));
                  this.benchVanillaTimes = new long[OVERWORLD_BENCH_TICKS];
                  this.phase = NaturalSpawningAudit.Phase.OW_BENCH_VANILLA;
                  this.phaseTick = 0;
                  break;
               case OW_BENCH_VANILLA:
                  this.benchVanillaTimes[this.phaseTick++] = elapsed;
                  if (this.phaseTick < OVERWORLD_BENCH_TICKS) {
                     return;
                  }

                  NaturalSpawningOptimization.setQaOverride(null);
                  this.benchOptimizedTimes = new long[OVERWORLD_BENCH_TICKS];
                  this.phase = NaturalSpawningAudit.Phase.OW_BENCH_OPTIMIZED;
                  this.phaseTick = 0;
                  break;
               case OW_BENCH_OPTIMIZED:
                  this.benchOptimizedTimes[this.phaseTick++] = elapsed;
                  if (this.phaseTick < OVERWORLD_BENCH_TICKS) {
                     return;
                  }

                  NaturalSpawningOptimization.SpawningStats stats = (NaturalSpawningOptimization.SpawningStats)this.overworld.getChunkSource();
                  Map<String, Object> bench = new LinkedHashMap<>();
                  bench.put("players", OVERWORLD_BENCH_PLAYERS);
                  bench.put("ticksPerPhase", OVERWORLD_BENCH_TICKS);
                  bench.put("loadedChunks", this.overworld.getChunkSource().getLoadedChunksCount());
                  bench.put("monstersAlive", countNaturalMobs(this.overworld, MobCategory.MONSTER));
                  bench.put("creaturesAlive", countNaturalMobs(this.overworld, MobCategory.CREATURE));
                  bench.put("optimizedStride", stats.blockclover$lastSpawningStride());
                  bench.put("optimizedSpatialGrid", stats.blockclover$lastSpatialGridActive());
                  bench.put("vanilla", summarizeTimes(this.benchVanillaTimes));
                  bench.put("optimized", summarizeTimes(this.benchOptimizedTimes));
                  this.report.put("overworld_active_mob_benchmark", bench);
                  this.phase = NaturalSpawningAudit.Phase.TEARDOWN;
                  this.phaseTick = 0;
                  break;
               case TEARDOWN:
                  NaturalSpawningOptimization.setQaOverride(null);
                  if (this.hageTestNpc != null) {
                     this.hageTestNpc.discard();
                     this.hageTestNpc = null;
                  }

                  this.teardownPlayers(server);
                  if (this.listener != null) {
                     this.listener.close();
                     this.listener = null;
                  }

                  this.report.put("disconnected_cleanly", server.getPlayerCount() == 0);
                  this.report.put("failures", this.failures);
                  if (server.getPlayerCount() != 0) {
                     this.failures.add("Players left connected after teardown: " + server.getPlayerCount());
                  }

                  this.end(server, this.failures.isEmpty() ? "passed" : "failed");
               case DONE:
            }
         } catch (Exception var16) {
            this.fail(server, var16);
         }
      }
   }

   private void verifySpatialGridEquivalence(ServerLevel level) {
      ServerChunkCache cache = level.getChunkSource();
      ChunkMap chunkMap = cache.chunkMap;
      NaturalSpawningOptimization.SpawningStats stats = (NaturalSpawningOptimization.SpawningStats)cache;
      if (!stats.blockclover$lastSpatialGridActive()) {
         this.failures.add("Expected spatial grid active with " + level.players().size() + " players");
      }

      NaturalSpawningOptimization.SpawningPlayerLookup lookup = (NaturalSpawningOptimization.SpawningPlayerLookup)chunkMap;
      List<ChunkPos> probeChunks = new ArrayList<>();

      for (int cx = -24; cx <= 24; cx += 4) {
         for (int cz = -24; cz <= 24; cz += 4) {
            probeChunks.add(new ChunkPos(cx, cz));
         }
      }

      lookup.blockclover$endSpawningTick();
      boolean[] vanillaAny = new boolean[probeChunks.size()];
      List<Set<UUID>> vanillaClose = new ArrayList<>(probeChunks.size());

      for (int i = 0; i < probeChunks.size(); i++) {
         ChunkPos pos = probeChunks.get(i);
         vanillaAny[i] = chunkMap.anyPlayerCloseEnoughForSpawning(pos);
         Set<UUID> ids = new HashSet<>();

         for (ServerPlayer p : chunkMap.getPlayersCloseForSpawning(pos)) {
            ids.add(p.getUUID());
         }

         vanillaClose.add(ids);
      }

      boolean started = lookup.blockclover$beginSpawningTick(level);
      if (!started) {
         this.failures.add("beginSpawningTick returned false for " + level.players().size() + " players");
      } else {
         try {
            Random rng = new Random(991122L);
            int anyMismatches = 0;
            int closeMismatches = 0;
            int nearestMismatches = 0;

            for (int i = 0; i < probeChunks.size(); i++) {
               ChunkPos pos = probeChunks.get(i);
               if (chunkMap.anyPlayerCloseEnoughForSpawning(pos) != vanillaAny[i]) {
                  anyMismatches++;
               }

               Set<UUID> actualSet = new HashSet<>();

               for (ServerPlayer p : chunkMap.getPlayersCloseForSpawning(pos)) {
                  actualSet.add(p.getUUID());
               }

               if (!actualSet.equals(vanillaClose.get(i))) {
                  closeMismatches++;
               }
            }

            int pointChecks = 200;

            for (int i = 0; i < pointChecks; i++) {
               double qx = (rng.nextDouble() - 0.5) * 900.0;
               double qy = 40.0 + rng.nextDouble() * 80.0;
               double qz = (rng.nextDouble() - 0.5) * 900.0;
               Player vanillaNearest = level.getNearestPlayer(qx, qy, qz, -1.0, false);
               ServerPlayer fast = lookup.blockclover$findNearestSpawningPlayer(qx, qy, qz);
               Player combined = (Player)(fast != null ? fast : vanillaNearest);
               if (vanillaNearest == null) {
                  if (combined != null) {
                     nearestMismatches++;
                  }
               } else if (combined == null) {
                  nearestMismatches++;
               } else {
                  double dVanilla = vanillaNearest.distanceToSqr(qx, qy, qz);
                  double dCombined = combined.distanceToSqr(qx, qy, qz);
                  if (Math.abs(dVanilla - dCombined) > 1.0E-6) {
                     nearestMismatches++;
                  }
               }
            }

            int totalMismatches = anyMismatches + closeMismatches + nearestMismatches;
            Map<String, Object> gridReport = new LinkedHashMap<>();
            gridReport.put("players", level.players().size());
            gridReport.put("chunkChecks", probeChunks.size());
            gridReport.put("pointChecks", pointChecks);
            gridReport.put("anyMismatches", anyMismatches);
            gridReport.put("closeMismatches", closeMismatches);
            gridReport.put("nearestMismatches", nearestMismatches);
            gridReport.put("mismatches", totalMismatches);
            this.report.put("spatial_grid_equivalence", gridReport);
            if (totalMismatches > 0) {
               this.failures
                  .add(
                     "Spatial grid equivalence had "
                        + totalMismatches
                        + " mismatches (any="
                        + anyMismatches
                        + ", close="
                        + closeMismatches
                        + ", nearest="
                        + nearestMismatches
                        + ")"
                  );
            }
         } finally {
            lookup.blockclover$endSpawningTick();
         }
      }
   }

   private void verifyHageAndBlockCloverSpawning() {
      LevelChunk hageOrigin = this.hage.getChunk(0, 0);
      int hageOriginMask = ((NaturalSpawningOptimization.SpawnMaskCache)hageOrigin).blockclover$spawnableCategoryMask(this.hage, this.hage.getGameTime());
      LevelChunk hageFresh = this.hage.getChunk(35, 35);
      int hageFreshMask = ((NaturalSpawningOptimization.SpawnMaskCache)hageFresh).blockclover$spawnableCategoryMask(this.hage, this.hage.getGameTime());
      LevelChunk owChunk = this.overworld.getChunk(0, 0);
      int owMask = ((NaturalSpawningOptimization.SpawnMaskCache)owChunk).blockclover$spawnableCategoryMask(this.overworld, this.overworld.getGameTime());
      int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
      Vec3 spawnPos = new Vec3(0.5, Math.max(64, y), 0.5);
      ServerPlayer owner = this.activePlayers.get(0).player();
      NaturalSpawningOptimization.setQaOverride(new NaturalSpawningOptimization.QaOverride(true, 4, 1, 0));

      try {
         this.hageTestNpc = FighterKits.spawnEncounter(this.hage, "bandit", 1, spawnPos, 0.0F, owner.getUUID(), "spawning_audit_npc", null, false, owner);
      } finally {
         NaturalSpawningOptimization.setQaOverride(null);
      }

      boolean npcSpawned = this.hageTestNpc != null && this.hageTestNpc.isAlive() && !this.hageTestNpc.isRemoved();
      Map<String, Object> hageCheck = new LinkedHashMap<>();
      hageCheck.put("hageOriginChunkMask", hageOriginMask);
      hageCheck.put("hageOriginBiomes", collectBiomeIds(hageOrigin));
      hageCheck.put("hageFreshChunkMask", hageFreshMask);
      hageCheck.put("hageFreshBiomes", collectBiomeIds(hageFresh));
      hageCheck.put("overworldChunkCategoryMask", owMask);
      hageCheck.put("blockCloverEncounterSpawned", npcSpawned);
      this.report.put("hage_and_blockclover_spawning", hageCheck);
      if (hageOriginMask != 0) {
         this.failures.add("Expected Hage origin chunk (0,0) empty-spawner mask 0, got " + hageOriginMask);
      }

      if (hageFreshMask != 0) {
         this.failures.add("Expected fresh Hage chunk (35,35) empty-spawner mask 0, got " + hageFreshMask);
      }

      if (owMask == 0) {
         this.failures.add("Expected Overworld chunk mask to be non-zero, got 0");
      }

      if (!npcSpawned) {
         this.failures.add("Block Clover encounter NPC failed to spawn under natural-spawning optimization");
      }
   }

   private static List<String> collectBiomeIds(LevelChunk chunk) {
      Set<String> ids = new HashSet<>();

      for (LevelChunkSection section : chunk.getSections()) {
         if (section != null) {
            section.getBiomes().getAll(holder -> ids.add(holder.getRegisteredName()));
         }
      }

      return ids.stream().sorted().toList();
   }

   private static Vec3 prepareGrassSpawningArena(ServerLevel level, int centerX, int centerZ) {
      int baseY = Math.max(70, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ) + 4);
      MutableBlockPos pos = new MutableBlockPos();

      for (int dx = -56; dx <= 56; dx++) {
         for (int dz = -56; dz <= 56; dz++) {
            int r2 = dx * dx + dz * dz;
            if (r2 >= 784 && r2 <= 2916) {
               int x = centerX + dx;
               int z = centerZ + dz;
               pos.set(x, baseY, z);
               level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);

               for (int dy = 1; dy <= 3; dy++) {
                  pos.set(x, baseY + dy, z);
                  if (!level.getBlockState(pos).isAir()) {
                     level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                  }
               }
            }
         }
      }

      for (int dx = -1; dx <= 1; dx++) {
         for (int dzx = -1; dzx <= 1; dzx++) {
            level.setBlock(new BlockPos(centerX + dx, baseY, centerZ + dzx), Blocks.STONE.defaultBlockState(), 2);
         }
      }

      return new Vec3(centerX + 0.5, baseY + 1.0, centerZ + 0.5);
   }

   private static List<Vec3> buildOverworldBenchHubs() {
      List<Vec3> hubs = new ArrayList<>();
      int[][] coords = new int[][]{{0, 0}, {512, 0}, {-512, 0}, {0, 512}, {0, -512}, {512, 512}, {-512, 512}, {512, -512}};

      for (int[] c : coords) {
         hubs.add(new Vec3(c[0] + 0.5, 90.0, c[1] + 0.5));
      }

      return hubs;
   }

   private NaturalSpawningAudit.SimPlayer joinPlayer(MinecraftServer server, ServerLevel level, int idx, Vec3 pos, GameType mode) throws Exception {
      GameProfile profile = new GameProfile(new UUID(6003370146515735876L, idx + 1L), "SpawnAudit" + idx);
      ClientInformation info = ClientInformation.createDefault();
      ServerPlayer p = new ServerPlayer(server, level, profile, info) {
         {
            Objects.requireNonNull(NaturalSpawningAudit.this);
         }
      };
      EventHooks.firePlayerLoadingEvent(p, server.getPlayerList(), p.getStringUUID());
      p.setData(CloverAttachments.HAGE_PLACED, true);
      p.snapTo(pos, 0.0F, 0.0F);
      LoadClientConnection link = LoadClientConnection.open(server, this.listener);
      server.getPlayerList().placeNewPlayer(link, p, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      p.connection.markClientLoaded();
      p.setGameMode(mode);
      p.setInvulnerable(true);
      CloverStats.setRace(p, "human", "commoner");
      return new NaturalSpawningAudit.SimPlayer(p, link, level);
   }

   private void teardownPlayers(MinecraftServer server) {
      for (NaturalSpawningAudit.SimPlayer sim : this.activePlayers) {
         server.getPlayerList().remove(sim.player());
         sim.link().closePair();
      }

      this.activePlayers.clear();
   }

   private static void clearNaturalMobs(ServerLevel level) {
      List<Entity> toDiscard = new ArrayList<>();

      for (Entity entity : level.getAllEntities()) {
         if (entity instanceof Mob mob && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence()) {
            MobCategory cat = entity.getClassification(true);
            if (cat != MobCategory.MISC) {
               toDiscard.add(entity);
            }
         }
      }

      for (Entity entityx : toDiscard) {
         entityx.discard();
      }
   }

   private static int countNaturalMobs(ServerLevel level, MobCategory category) {
      SpawnState state = level.getChunkSource().getLastSpawnState();
      if (state != null) {
         Object2IntMap<MobCategory> counts = state.getMobCategoryCounts();
         return counts.getInt(category);
      } else {
         int total = 0;

         for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Mob mob && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence() && entity.getClassification(true) == category) {
               total++;
            }
         }

         return total;
      }
   }

   private static void releaseTickets(ServerLevel level, List<ChunkPos> tickets) {
      for (ChunkPos cp : tickets) {
         level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, cp, 6);
         level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, cp, 4);
      }

      tickets.clear();
   }

   private static Map<String, Object> summarizeTimes(long[] nanos) {
      long[] sorted = Arrays.copyOf(nanos, nanos.length);
      Arrays.sort(sorted);
      long sum = 0L;
      int over50 = 0;

      for (long v : nanos) {
         sum += v;
         if (v > 50000000L) {
            over50++;
         }
      }

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("avgMs", round3((double)sum / nanos.length / 1000000.0));
      out.put("p50Ms", round3(sorted[sorted.length / 2] / 1000000.0));
      out.put("p95Ms", round3(sorted[(int)(sorted.length * 0.95)] / 1000000.0));
      out.put("p99Ms", round3(sorted[(int)(sorted.length * 0.99)] / 1000000.0));
      out.put("maxMs", round3(sorted[sorted.length - 1] / 1000000.0));
      out.put("over50", over50);
      return out;
   }

   private static double round3(double v) {
      return Math.round(v * 1000.0) / 1000.0;
   }

   private void setTimeOfDay(MinecraftServer server, long ticks) {
      if (this.lastAppliedTime != ticks) {
         this.lastAppliedTime = ticks;
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + ticks);
      }
   }

   private void fail(MinecraftServer server, Exception e) {
      NaturalSpawningOptimization.setQaOverride(null);
      BlockClover.LOGGER.error("NaturalSpawningAudit failed", e);
      this.report.put("error", e.toString());
      this.end(server, "failed");
   }

   private void end(MinecraftServer server, String status) {
      this.phase = NaturalSpawningAudit.Phase.DONE;
      NaturalSpawningOptimization.setQaOverride(null);
      this.report.put("status", status);

      try {
         Path out = Path.of(Objects.requireNonNull(System.getProperty("blockclover.serverAuditOutput")));
         Files.createDirectories(out.getParent());
         Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
      } catch (Exception var4) {
         BlockClover.LOGGER.error("Failed writing NaturalSpawningAudit report", var4);
      }

      server.halt(false);
   }

   private static enum Phase {
      PRELOAD,
      SMALL_SERVER_CHECK,
      VANILLA_PARITY,
      SLICED_PARITY,
      GRID_SETUP,
      GRID_CHECK,
      HAGE_NPC_CHECK,
      OW_BENCH_PRELOAD,
      OW_BENCH_SETUP,
      OW_BENCH_VANILLA,
      OW_BENCH_OPTIMIZED,
      TEARDOWN,
      DONE;
   }

   private record SimPlayer(ServerPlayer player, LoadClientConnection link, ServerLevel level) {
   }
}
