package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.party.FightLoadParties;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class SpreadServerLoad {
   private static final int[] SIZES = Arrays.stream(System.getenv().getOrDefault("CLOVER_QA_LOAD_COUNTS", "50,100,200,300").split(","))
      .mapToInt(Integer::parseInt)
      .toArray();
   private static final int WARM = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_LOAD_WARM", "200"));
   private static final int WINDOW = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_LOAD_WINDOW", "400"));
   private static final Strike TAP = Strike.hand(1.0, 1, 0.0);
   private static final List<SpreadServerLoad.HubSpec> HUBS = List.of(
      new SpreadServerLoad.HubSpec("f_s1", -8, 73, 165, "f_s1", false, false),
      new SpreadServerLoad.HubSpec("f_w1", -176, 72, 17, "f_w1", false, false),
      new SpreadServerLoad.HubSpec("square", 24, 74, -10, null, false, true),
      new SpreadServerLoad.HubSpec("church", 83, 75, 35, null, false, true),
      new SpreadServerLoad.HubSpec("tower", 222, 110, -200, null, false, false),
      new SpreadServerLoad.HubSpec("skull", -419, 55, 10, null, true, false),
      new SpreadServerLoad.HubSpec("rib_forest", -560, 55, 30, null, true, false),
      new SpreadServerLoad.HubSpec("rib_spine_overlook", -855, 61, 11, null, false, false),
      new SpreadServerLoad.HubSpec("hill_stronghold", -185, 90, 242, null, true, false),
      new SpreadServerLoad.HubSpec("east_gate", 766, 77, 86, null, false, true),
      new SpreadServerLoad.HubSpec("road_washout_clearing", 1210, 89, -58, null, true, false),
      new SpreadServerLoad.HubSpec("road_mill_village", 1395, 94, 87, null, false, true),
      new SpreadServerLoad.HubSpec("road_portal_exit", 1806, 111, 167, null, true, false),
      new SpreadServerLoad.HubSpec("road_temple_mouth", 2084, 112, 105, null, true, false),
      new SpreadServerLoad.HubSpec("road_escort_bobcats", 2503, 109, -257, null, false, true),
      new SpreadServerLoad.HubSpec("road_gate_gate", 2792, 121, -147, null, false, true)
   );
   private final List<SpreadServerLoad.Actor> actors = new ArrayList<>();
   private final List<Map<String, Object>> windows = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final long[] times = new long[WINDOW];
   private SpreadServerLoad.Counters actions = new SpreadServerLoad.Counters();
   private final List<ChunkPos> preloadTickets = new ArrayList<>();
   private CompletableFuture<?> preload;
   private final List<List<Vec3>> hubLanes = new ArrayList<>();
   private final List<BlockPos> placedBlocks = new ArrayList<>();
   private ServerLevel hage;
   private ServerSocketChannel listener;
   private int cohort;
   private int tick;
   private int round;
   private int age;
   private int cursor;
   private int partiesFormed;
   private int storyStarts;
   private long started;
   private long bytesAtStart;
   private long closedBytes;
   private SpreadServerLoad.Phase phase = SpreadServerLoad.Phase.SETUP;

   static void register() {
      SpreadServerLoad bench = new SpreadServerLoad();
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, bench::pre);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, bench::post);
   }

   private void pre(Pre event) {
      if (this.phase != SpreadServerLoad.Phase.DONE) {
         MinecraftServer server = event.getServer();
         this.started = System.nanoTime();

         try {
            if (this.hage == null) {
               if (!server.isDedicatedServer()) {
                  throw new IllegalStateException("Dedicated QA only");
               }

               this.hage = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
               this.listener = LoadClientConnection.listen();
               List<CompletableFuture<?>> loading = new ArrayList<>();

               for (SpreadServerLoad.HubSpec hub : HUBS) {
                  ChunkPos chunk = ChunkPos.containing(new BlockPos(hub.x(), hub.hintY(), hub.z()));
                  this.preloadTickets.add(chunk);
                  loading.add(this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, chunk, 4));
               }

               this.preload = CompletableFuture.allOf(loading.toArray(CompletableFuture[]::new));
            }

            if (this.hubLanes.isEmpty()) {
               if (!this.preload.isDone()) {
                  return;
               }

               this.preload.join();

               for (SpreadServerLoad.HubSpec hub : HUBS) {
                  this.prepareHubLanes(hub);
               }

               this.report.put("hubCount", HUBS.size());
               this.report.put("lanesPerHub", this.hubLanes.stream().map(List::size).toList());
            }

            if (this.phase == SpreadServerLoad.Phase.WRITE) {
               return;
            }

            if (this.phase == SpreadServerLoad.Phase.SETUP && this.actors.size() < SIZES[this.cohort]) {
               SpreadServerLoad.Actor actor = new SpreadServerLoad.Actor(this.actors.size(), this.hubLanes, this.hage);
               this.join(actor, false);
               this.actors.add(actor);
               if (actor.index % 8 == 2) {
                  FightLoadParties.form(this.actors.get(actor.index - 2).player, this.actors.get(actor.index - 1).player, actor.player);
                  this.partiesFormed++;
               }
            }

            for (SpreadServerLoad.Actor actor : this.actors) {
               this.act(actor);
            }

            if ((this.phase == SpreadServerLoad.Phase.OFF || this.phase == SpreadServerLoad.Phase.ON) && this.tick % 100 == 25) {
               SpreadServerLoad.Actor a = null;

               for (int tries = 0; tries < this.actors.size(); tries++) {
                  SpreadServerLoad.Actor cand = this.actors.get(this.cursor++ % this.actors.size());
                  if (cand.role == SpreadServerLoad.Role.WALKER && !cand.partyMember) {
                     a = cand;
                     break;
                  }
               }

               if (a != null) {
                  this.leave(a);
                  this.join(a, true);
               }
            }

            this.age++;
         } catch (Exception var7) {
            this.fail(server, var7);
         }
      }
   }

   private void prepareHubLanes(SpreadServerLoad.HubSpec hub) {
      List<Vec3> choices = new ArrayList<>();
      int x0 = hub.x();
      int z0 = hub.z();

      for (int x = x0 - 54; x <= x0 + 54; x += 4) {
         for (int z = z0 - 54; z <= z0 + 54; z += 6) {
            if ((hub.farmSite() == null || Math.abs(x - x0) >= 8 || Math.abs(z - z0) >= 10)
               && this.hage.hasChunk(x >> 4, z >> 4)
               && this.hage.hasChunk(x >> 4, z + 3 >> 4)) {
               int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
               if (y >= 40 && y <= 220 && Math.abs(y - hub.hintY()) <= 36) {
                  BlockPos feet = new BlockPos(x, y, z);
                  boolean passable = true;

                  for (int step = 0; step <= 3; step++) {
                     BlockPos at = feet.offset(0, 0, step);
                     if (!this.hage.isEmptyBlock(at)
                        || !this.hage.isEmptyBlock(at.above())
                        || !this.hage.getBlockState(at.below()).isFaceSturdy(this.hage, at.below(), Direction.UP)) {
                        passable = false;
                        break;
                     }
                  }

                  if (passable) {
                     Vec3 start = Vec3.atBottomCenterOf(feet);
                     if (SiteGround.reachableOnFoot(this.hage, start, start.add(0.0, 0.0, 3.0))) {
                        choices.add(start);
                        if (choices.size() >= 48) {
                           break;
                        }
                     }
                  }
               }
            }
         }

         if (choices.size() >= 48) {
            break;
         }
      }

      if (choices.size() < 8) {
         for (int x = x0 - 54; x <= x0 + 54 && choices.size() < 24; x += 4) {
            for (int zx = z0 - 54; zx <= z0 + 54 && choices.size() < 24; zx += 4) {
               if (this.hage.hasChunk(x >> 4, zx >> 4)) {
                  int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, zx);
                  if (y >= 40 && y <= 220) {
                     BlockPos feet = new BlockPos(x, y, zx);
                     if (this.hage.isEmptyBlock(feet)
                        && this.hage.isEmptyBlock(feet.above())
                        && this.hage.getBlockState(feet.below()).isFaceSturdy(this.hage, feet.below(), Direction.UP)) {
                        choices.add(Vec3.atBottomCenterOf(feet));
                     }
                  }
               }
            }
         }
      }

      if (choices.isEmpty()) {
         throw new IllegalStateException("No walkable ground found at hub " + hub.name());
      } else {
         this.hubLanes.add(choices);
      }
   }

   private void join(SpreadServerLoad.Actor a, boolean returning) throws Exception {
      MinecraftServer server = this.hage.getServer();
      GameProfile profile = new GameProfile(new UUID(6003388760686067712L, a.index + 1L), "SpreadLoad" + a.index);
      ClientInformation info = ClientInformation.createDefault();
      var p = new ServerPlayer(server, this.hage, profile, info) {
         {
            Objects.requireNonNull(SpreadServerLoad.this);
         }
      };
      if (returning) {
         CompoundTag tag = (CompoundTag)server.getPlayerList().loadPlayerData(p.nameAndId()).orElseThrow();
         p.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
         if (!CloverStats.rollDone(p)) {
            throw new IllegalStateException("Lost saved character on rejoin");
         }
      }

      EventHooks.firePlayerLoadingEvent(p, server.getPlayerList(), p.getStringUUID());
      p.setData(CloverAttachments.HAGE_PLACED, true);
      p.snapTo(a.home, 0.0F, 0.0F);
      a.link = LoadClientConnection.open(server, this.listener);
      server.getPlayerList().placeNewPlayer(a.link, p, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      p.connection.markClientLoaded();
      a.player = p;
      if (a.role != SpreadServerLoad.Role.FIGHTER) {
         p.setInvulnerable(true);
      }

      if (!returning) {
         CloverStats.setRace(p, "human", "commoner");
      }

      boolean startedStory = QuestService.begin(p);
      if (startedStory || !returning && QuestService.state(p) != null && QuestService.state(p).started) {
         this.storyStarts++;
      }

      if (a.role == SpreadServerLoad.Role.FIGHTER) {
         a.rival = Objects.requireNonNull(
            FighterKits.spawnEncounter(this.hage, "bandit", 1, a.home.add(0.0, 0.0, 1.2), 0.0F, p.getUUID(), "spread_spar", null, false, p)
         );
      }

      this.actions.logins++;
   }

   private void act(SpreadServerLoad.Actor a) {
      ServerPlayer p = a.player;
      a.link.advance(p);
      int local = this.age + a.index * 7;
      switch (a.role) {
         case WALKER:
            Vec3 before = p.position();
            double z = a.home.z + 1.5 + 1.5 * Math.sin(local * 0.08);
            p.connection.handleMovePlayer(new Pos(a.home.x, a.home.y, z, true, false));
            if (p.position().distanceToSqr(before) > 1.0E-6) {
               this.actions.moved++;
            }
            break;
         case FARMER:
            if (local % 8 == 0) {
               FarmMotionPayload motion = CloverFarming.motion(p);
               if (motion.startTick() < 0L) {
                  boolean ripe = "harvest".equals(motion.task());
                  Vec3 aim = (ripe ? a.row.ripe() : a.row.work()).get(1).add(0.0, ripe ? 0.42 : 0.15, 0.0).subtract(p.getEyePosition());
                  p.setYRot((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
                  p.setXRot((float)(-Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z)))));
                  if (CloverFarming.use(p, null) && CloverFarming.motion(p).startTick() >= 0L) {
                     this.actions.farmStarted++;
                  }
               }

               int visits = ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).visits();
               this.actions.harvested = this.actions.harvested + (visits - a.harvests);
               a.harvests = visits;
            }
            break;
         case FIGHTER:
            if (local % 15 == 0 && a.rival != null && a.rival.isAlive()) {
               if (p.getHealth() < p.getMaxHealth()) {
                  this.actions.npcReplies++;
               }

               p.setHealth(p.getMaxHealth());
               a.rival.setHealth(a.rival.getMaxHealth());
               if (p.distanceToSqr(a.rival) <= 16.0 && Combat.strike(p, a.rival, TAP)) {
                  this.actions.landed++;
               }
            }
            break;
         case BUILDER:
            Vec3 beforex = p.position();
            double zx = a.home.z + 1.2 + 1.2 * Math.sin(local * 0.06);
            p.connection.handleMovePlayer(new Pos(a.home.x, a.home.y, zx, true, false));
            if (p.position().distanceToSqr(beforex) > 1.0E-6) {
               this.actions.moved++;
            }

            if (a.buildPos != null && local % 12 == 0) {
               BlockState nextState = a.blockPlaced ? Blocks.AIR.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
               if (this.hage.setBlock(a.buildPos, nextState, 3)) {
                  a.blockPlaced = !a.blockPlaced;
                  if (a.blockPlaced) {
                     this.placedBlocks.add(a.buildPos);
                  }

                  this.actions.blocksChanged++;
               }
            }
      }

      if (local % 100 == 0 && QuestService.event(p, "open_journal", null) && QuestService.state(p).journalOpened) {
         this.actions.journals++;
      }
   }

   private void leave(SpreadServerLoad.Actor a) {
      if (a.blockPlaced && a.buildPos != null) {
         this.hage.setBlock(a.buildPos, Blocks.AIR.defaultBlockState(), 3);
         a.blockPlaced = false;
      }

      this.hage.getServer().getPlayerList().remove(a.player);
      if (a.rival != null) {
         a.rival.discard();
      }

      this.closedBytes = this.closedBytes + a.link.receivedBytes();
      a.link.closePair();
      this.actions.logouts++;
   }

   private void post(Post event) {
      long elapsed = System.nanoTime() - this.started;
      if (this.phase != SpreadServerLoad.Phase.DONE) {
         MinecraftServer server = event.getServer();

         try {
            switch (this.phase) {
               case SETUP:
                  if (this.actors.size() == SIZES[this.cohort]) {
                     this.releasePreloadTickets();
                     this.phase = SpreadServerLoad.Phase.WARMUP;
                     this.tick = 0;
                  }
                  break;
               case WARMUP:
                  if (++this.tick < WARM) {
                     return;
                  }

                  this.phase = SpreadServerLoad.Phase.OFF;
                  this.resetWindow();
                  break;
               case OFF:
               case ON:
                  this.times[this.tick++] = elapsed;
                  if (this.tick < WINDOW) {
                     return;
                  }

                  this.finishWindow(server);
                  if (this.phase == SpreadServerLoad.Phase.OFF) {
                     this.command(server, "on");
                     this.phase = SpreadServerLoad.Phase.ON;
                     this.round = 0;
                  } else if (++this.round == 2) {
                     this.command(server, "off");
                     if (++this.cohort == SIZES.length) {
                        this.phase = SpreadServerLoad.Phase.WRITE;
                     } else {
                        this.phase = SpreadServerLoad.Phase.SETUP;
                     }
                  }

                  this.resetWindow();
                  break;
               case WRITE:
                  if (++this.tick >= 40) {
                     for (SpreadServerLoad.Actor actor : this.actors) {
                        this.leave(actor);
                     }

                     for (BlockPos pos : this.placedBlocks) {
                        if (this.hage.getBlockState(pos).is(Blocks.COBBLESTONE)) {
                           this.hage.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        }
                     }

                     this.listener.close();
                     this.report.put("disconnected_cleanly", server.getPlayerCount() == 0);
                     this.report.put("partiesFormed", this.partiesFormed);
                     if (server.getPlayerCount() != 0) {
                        throw new IllegalStateException("Players left after teardown");
                     }

                     this.end(server, "passed");
                  }
            }
         } catch (Exception var7) {
            this.fail(server, var7);
         }
      }
   }

   private void command(MinecraftServer server, String action) {
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "clover perf " + action);
   }

   private long bytes() {
      long total = this.closedBytes;

      for (SpreadServerLoad.Actor a : this.actors) {
         total += a.link.receivedBytes();
      }

      return total;
   }

   private void resetWindow() {
      this.tick = 0;
      this.actions = new SpreadServerLoad.Counters();
      this.bytesAtStart = this.bytes();
      CloverAutoDoors.costReport();
   }

   private void finishWindow(MinecraftServer server) {
      long[] sorted = Arrays.copyOf(this.times, WINDOW);
      Arrays.sort(sorted);
      int totalChunks = 0;

      for (ServerLevel lvl : server.getAllLevels()) {
         totalChunks += lvl.getChunkSource().getLoadedChunksCount();
      }

      Map<String, Object> row = new LinkedHashMap<>();
      row.put("online", this.actors.size());
      row.put("logging", this.phase == SpreadServerLoad.Phase.ON);
      row.put("round", this.phase == SpreadServerLoad.Phase.OFF ? 0 : this.round + 1);
      row.put("ticks", sorted.length);
      row.put("avgMs", Arrays.stream(sorted).average().orElseThrow() / 1000000.0);
      row.put("p95Ms", sorted[(int)Math.ceil(sorted.length * 0.95) - 1] / 1000000.0);
      row.put("p99Ms", sorted[(int)Math.ceil(sorted.length * 0.99) - 1] / 1000000.0);
      row.put("maxMs", sorted[sorted.length - 1] / 1000000.0);
      row.put("over50", Arrays.stream(sorted).filter(n -> n > 50000000L).count());
      row.put("hageLoadedChunks", this.hage.getChunkSource().getLoadedChunksCount());
      row.put("totalLoadedChunks", totalChunks);
      row.put("outboundTcpBytesReceived", this.bytes() - this.bytesAtStart);
      row.put("doorMeasurement", CloverAutoDoors.costReport());
      row.put("actions", this.actions);
      this.windows.add(row);
      BlockClover.LOGGER.info("Spread load window {}", row);
      if (this.actions.moved == 0
         || this.actions.landed == 0
         || this.actions.blocksChanged == 0
         || this.actions.journals == 0
         || this.actions.logins != this.actions.logouts
         || WINDOW >= 100 && this.actions.logins == 0) {
         throw new IllegalStateException("Spread workload did not exercise required actions: " + row);
      }
   }

   private void releasePreloadTickets() {
      for (ChunkPos chunk : this.preloadTickets) {
         this.hage.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, chunk, 4);
      }

      this.preloadTickets.clear();
   }

   private void fail(MinecraftServer server, Exception error) {
      this.releasePreloadTickets();
      BlockClover.LOGGER.error("Spread load workload failed", error);
      this.report.put("error", error.toString());

      for (SpreadServerLoad.Actor a : this.actors) {
         try {
            if (server.getPlayerList().getPlayer(a.player.getUUID()) == a.player) {
               this.leave(a);
            }
         } catch (Exception var7) {
         }
      }

      try {
         if (this.listener != null) {
            this.listener.close();
         }
      } catch (Exception var6) {
      }

      this.end(server, "failed");
   }

   private void end(MinecraftServer server, String status) {
      this.phase = SpreadServerLoad.Phase.DONE;
      this.report.put("status", status);
      this.report.put("dedicated", server.isDedicatedServer());
      this.report.put("spreadScenario", true);
      this.report.put("hostCpu", System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "unknown"));
      this.report.put("hostProcessors", Runtime.getRuntime().availableProcessors());
      this.report.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
      this.report.put("simulationDistance", server.getPlayerList().getSimulationDistance());
      this.report.put("viewDistance", server.getPlayerList().getViewDistance());
      this.report.put("warmupTicks", WARM);
      this.report.put("windows", this.windows);

      try {
         Path output = Path.of(System.getProperty("blockclover.serverAuditOutput"));
         Files.createDirectories(output.getParent());
         Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
      } catch (Exception var4) {
         BlockClover.LOGGER.error("Spread load report could not be saved", var4);
      }

      server.halt(false);
   }

   private static final class Actor {
      final int index;
      final int hubIndex;
      final SpreadServerLoad.Role role;
      final boolean partyMember;
      final FarmSites.Row row;
      final Vec3 home;
      final BlockPos buildPos;
      ServerPlayer player;
      LoadClientConnection link;
      Mob rival;
      int harvests;
      boolean blockPlaced;

      Actor(int index, List<List<Vec3>> hubLanes, ServerLevel hage) {
         this.index = index;
         this.partyMember = index % 8 < 3;
         int mod = index % 20;
         if (mod == 0 || mod == 10) {
            this.role = SpreadServerLoad.Role.FARMER;
            this.hubIndex = index / 10 % 2;
         } else if (mod == 3 || mod == 9 || mod == 15) {
            this.role = SpreadServerLoad.Role.FIGHTER;
            int[] combatHubs = new int[]{5, 6, 8, 10, 12, 13};
            this.hubIndex = combatHubs[index / 6 % combatHubs.length];
         } else if (mod != 4 && mod != 12 && mod != 18) {
            this.role = SpreadServerLoad.Role.WALKER;
            this.hubIndex = index % SpreadServerLoad.HUBS.size();
         } else {
            this.role = SpreadServerLoad.Role.BUILDER;
            int[] buildHubs = new int[]{2, 3, 9, 11, 14, 15};
            this.hubIndex = buildHubs[index / 6 % buildHubs.length];
         }

         SpreadServerLoad.HubSpec spec = SpreadServerLoad.HUBS.get(this.hubIndex);
         List<Vec3> choices = hubLanes.get(this.hubIndex);
         int berth = index / SpreadServerLoad.HUBS.size();
         if (this.role == SpreadServerLoad.Role.FARMER) {
            this.row = Objects.requireNonNull(FarmSites.row(spec.farmSite(), "tato"));
            Vec3 field = this.row.work().get(1);
            this.home = field.add((berth % 3 - 1) * 0.14, 0.08, -2.45);
            this.buildPos = null;
         } else {
            this.row = null;
            this.home = choices.get(Math.floorMod(index * 7 + berth, choices.size()));
            if (this.role == SpreadServerLoad.Role.BUILDER) {
               BlockPos base = BlockPos.containing(this.home).offset(1, 0, 1);
               this.buildPos = hage.isEmptyBlock(base) && hage.getBlockState(base.below()).isFaceSturdy(hage, base.below(), Direction.UP) ? base : null;
            } else {
               this.buildPos = null;
            }
         }
      }
   }

   private static final class Counters {
      int moved;
      int landed;
      int farmStarted;
      int harvested;
      int blocksChanged;
      int journals;
      int npcReplies;
      int logins;
      int logouts;
   }

   private record HubSpec(String name, int x, int hintY, int z, String farmSite, boolean combat, boolean build) {
   }

   private static enum Phase {
      SETUP,
      WARMUP,
      OFF,
      ON,
      WRITE,
      DONE;
   }

   private static enum Role {
      WALKER,
      FARMER,
      FIGHTER,
      BUILDER;
   }
}
