package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.Strike;
import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.economy.ShopPerfBridge;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.Wallet;
import com.blockclover.encounter.FightGroups;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.ResetStatsPayload;
import com.blockclover.party.FightLoadParties;
import com.blockclover.party.PartyPayloads;
import com.blockclover.party.PartyService;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatusLabels;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeService;
import com.blockclover.worldevent.WorldEventPerfBridge;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Proxy;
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
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class WaveCost300Bench {
   private static final int PLAYERS = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_WAVE_PLAYERS", "300"));
   private static final int WINDOW = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_WAVE_WINDOW", "300"));
   private static final String STAGE_FILTER = System.getenv().getOrDefault("CLOVER_QA_WAVE_STAGES", "");
   private static final Strike TAP = Strike.hand(1.0, 1, 0.0);
   private static final List<String> FOODS = List.copyOf(FarmCatalog.items().keySet());
   private static final String[] SQUADS = new String[]{"none", "black_bulls", "golden_dawn", "crimson_lion", "silver_eagles"};
   private static final String[][] RACES = new String[][]{
      {"human", "commoner"}, {"human", "noble"}, {"human", "royal"}, {"elf", "noble"}, {"witch", "commoner"}, {"devil", "mid"}
   };
   private static final int[][] HUBS = new int[][]{
      {-8, 73, 165},
      {-176, 72, 17},
      {24, 74, -10},
      {83, 75, 35},
      {222, 110, -200},
      {-419, 55, 10},
      {-560, 55, 30},
      {-855, 61, 11},
      {-185, 90, 242},
      {766, 77, 86},
      {1210, 89, -58},
      {1395, 94, 87},
      {1806, 111, 167},
      {2084, 112, 105},
      {2503, 109, -257},
      {2792, 121, -147}
   };
   private final List<WaveCost300Bench.Stage> activeStages = resolveStages();
   private final List<WaveCost300Bench.Actor> actors = new ArrayList<>();
   private final List<List<Vec3>> hubLanes = new ArrayList<>();
   private final List<ChunkPos> preloadTickets = new ArrayList<>();
   private final List<Mob> stageMobs = new ArrayList<>();
   private final List<WaveCost300Bench.TradePair> tradePairs = new ArrayList<>();
   private final List<Map<String, Object>> stageReports = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final long[] times = new long[WINDOW];
   private List<OutfitShop.Item> shopOffers = List.of();
   private CompletableFuture<?> preload;
   private ServerLevel hage;
   private ServerSocketChannel listener;
   private WaveCost300Bench.Phase phase = WaveCost300Bench.Phase.PRELOAD;
   private int stageIdx;
   private int tick;
   private int age;
   private long started;
   private long bytesAtStart;
   private long volunteerBytesAtStart;
   private long bystanderBytesAtStart;
   private long fighter90BytesAtStart;
   private long nonFighter210BytesAtStart;
   private long stageDirectHandlerNanos;
   private boolean partiesFormed;
   private int stageActions;
   private int stageSecondary;
   private int stageRolledBandits;
   private int stagePeakActors;
   private int stageMinActors;
   private int stageEnlistedVolunteers;
   private final List<Vec3> bossAnchors = new ArrayList<>();
   private final int[] bossLastPhase = new int[30];
   private final long[] bossLastPunishUntil = new long[30];
   private final long[] bossLastCastStart = new long[30];
   private final boolean[] bossWarmP3Pushed = new boolean[30];
   private final boolean[] bossMeasureCrossed = new boolean[30];
   private final Set<String> bossMovesSeen = new TreeSet<>();
   private int stageBossPhase2Entered;
   private int stageBossPhase3Entered;
   private int stageBossOpeningsStarted;
   private int stageBossPunishHits;
   private int stageBossCastsStarted;
   private int stageBossStageTick;

   private static List<WaveCost300Bench.Stage> resolveStages() {
      if (STAGE_FILTER != null && !STAGE_FILTER.isBlank()) {
         List<WaveCost300Bench.Stage> picked = new ArrayList<>();

         for (String token : STAGE_FILTER.split(",")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
               for (WaveCost300Bench.Stage s : WaveCost300Bench.Stage.values()) {
                  if (s.name.equalsIgnoreCase(trimmed) || s.name().equalsIgnoreCase(trimmed)) {
                     picked.add(s);
                  }
               }
            }
         }

         if (picked.isEmpty()) {
            throw new IllegalArgumentException("CLOVER_QA_WAVE_STAGES matched no stages: " + STAGE_FILTER);
         } else {
            return List.copyOf(picked);
         }
      } else {
         List<WaveCost300Bench.Stage> defaults = new ArrayList<>();

         for (WaveCost300Bench.Stage sx : WaveCost300Bench.Stage.values()) {
            if (sx != WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM
               && sx != WaveCost300Bench.Stage.CROWD_60_BEFORE
               && sx != WaveCost300Bench.Stage.CROWD_60_AFTER
               && !isFinalBossStage(sx)) {
               defaults.add(sx);
            }
         }

         return List.copyOf(defaults);
      }
   }

   static void register() {
      WaveCost300Bench bench = new WaveCost300Bench();
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, bench::pre);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, bench::post);
   }

   private void pre(Pre event) {
      if (this.phase != WaveCost300Bench.Phase.DONE) {
         MinecraftServer server = event.getServer();
         this.started = System.nanoTime();

         try {
            if (this.hage == null) {
               if (!server.isDedicatedServer()) {
                  throw new IllegalStateException("Dedicated QA only");
               }

               this.hage = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
               this.listener = LoadClientConnection.listen();
               List<CompletableFuture<?>> futures = new ArrayList<>();

               for (int[] hub : HUBS) {
                  ChunkPos cp = ChunkPos.containing(new BlockPos(hub[0], hub[1], hub[2]));
                  this.preloadTickets.add(cp);
                  futures.add(this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, cp, 3));
               }

               ChunkPos eventCp = ChunkPos.containing(BlockPos.containing(WorldEventPerfBridge.firstSiteCenter()));
               this.preloadTickets.add(eventCp);
               futures.add(this.hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_LOADING, eventCp, 3));
               this.preload = CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
               return;
            }

            if (this.phase == WaveCost300Bench.Phase.PRELOAD) {
               if (!this.preload.isDone()) {
                  return;
               }

               this.preload.join();

               for (int[] hub : HUBS) {
                  this.hubLanes.add(this.findLanes(hub[0], hub[1], hub[2]));
               }

               this.phase = WaveCost300Bench.Phase.JOIN;
               return;
            }

            if (this.phase == WaveCost300Bench.Phase.JOIN) {
               int batch = Math.min(6, PLAYERS - this.actors.size());

               for (int i = 0; i < batch; i++) {
                  int idx = this.actors.size();
                  List<Vec3> lanes = this.hubLanes.get(idx % HUBS.length);
                  Vec3 home = lanes.get(idx / HUBS.length % lanes.size());
                  WaveCost300Bench.Actor a = new WaveCost300Bench.Actor(idx, home);
                  this.join(a);
                  this.actors.add(a);
               }

               for (WaveCost300Bench.Actor a : this.actors) {
                  a.link.advance(a.player);
               }

               if (this.actors.size() == PLAYERS) {
                  this.enterStage(server, this.activeStages.get(this.stageIdx));
                  this.phase = WaveCost300Bench.Phase.WARMUP;
                  this.tick = 0;
               }

               return;
            }

            if (this.phase == WaveCost300Bench.Phase.TEARDOWN) {
               return;
            }

            for (WaveCost300Bench.Actor a : this.actors) {
               a.link.advance(a.player);
            }

            if (this.phase == WaveCost300Bench.Phase.WARMUP || this.phase == WaveCost300Bench.Phase.MEASURE) {
               this.stepStage(server, this.activeStages.get(this.stageIdx));
            }

            this.age++;
         } catch (Exception var9) {
            this.fail(server, var9);
         }
      }
   }

   private void post(Post event) {
      long elapsed = System.nanoTime() - this.started;
      if (this.phase != WaveCost300Bench.Phase.DONE && this.phase != WaveCost300Bench.Phase.PRELOAD && this.phase != WaveCost300Bench.Phase.JOIN) {
         MinecraftServer server = event.getServer();

         try {
            if (this.phase == WaveCost300Bench.Phase.TEARDOWN) {
               if (++this.tick >= 30) {
                  for (WaveCost300Bench.Actor a : this.actors) {
                     this.hage.getServer().getPlayerList().remove(a.player);
                     a.link.closePair();
                  }

                  this.releasePreloadTickets();
                  this.listener.close();
                  this.report.put("disconnected_cleanly", server.getPlayerCount() == 0);
                  this.end(server, "passed");
               }

               return;
            }

            WaveCost300Bench.Stage stage = this.activeStages.get(this.stageIdx);
            switch (this.phase) {
               case WARMUP:
                  if (++this.tick >= stage.warmTicks) {
                     this.resetMeasureCounters();
                     this.bytesAtStart = this.totalBytes();
                     this.volunteerBytesAtStart = this.rangeBytes(0, 60);
                     this.bystanderBytesAtStart = this.rangeBytes(60, this.actors.size());
                     this.fighter90BytesAtStart = this.rangeBytes(0, 90);
                     this.nonFighter210BytesAtStart = this.rangeBytes(90, this.actors.size());
                     if (stage == WaveCost300Bench.Stage.FINAL_BOSS_30_SPREAD || stage == WaveCost300Bench.Stage.FINAL_BOSS_30_HALL) {
                        this.snapshotBossBaselineBeforeMeasure();
                     }

                     server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "clover perf on");
                     this.phase = WaveCost300Bench.Phase.MEASURE;
                     this.tick = 0;
                  }
                  break;
               case MEASURE:
                  this.times[this.tick++] = elapsed;
                  if (stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM || stage == WaveCost300Bench.Stage.WORLD_EVENTS_NO_WITCH) {
                     int live = WorldEventPerfBridge.activeActorCount();
                     if (live > this.stagePeakActors) {
                        this.stagePeakActors = live;
                     }

                     if (live < this.stageMinActors) {
                        this.stageMinActors = live;
                     }
                  }

                  if (isFinalBossActiveStage(stage)) {
                     this.observeFinalBosses();
                  }

                  if (this.tick >= WINDOW) {
                     server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "clover perf off");
                     this.recordStage(stage);
                     this.leaveStage(stage);
                     this.phase = WaveCost300Bench.Phase.COOLDOWN;
                     this.tick = 0;
                  }
                  break;
               case COOLDOWN:
                  if (++this.tick >= 45) {
                     if (++this.stageIdx < this.activeStages.size()) {
                        this.enterStage(server, this.activeStages.get(this.stageIdx));
                        this.phase = WaveCost300Bench.Phase.WARMUP;
                        this.tick = 0;
                     } else {
                        this.phase = WaveCost300Bench.Phase.TEARDOWN;
                        this.tick = 0;
                     }
                  }
            }
         } catch (Exception var7) {
            this.fail(server, var7);
         }
      }
   }

   private static boolean isRaidCrowdStage(WaveCost300Bench.Stage stage) {
      return stage == WaveCost300Bench.Stage.CROWD_60_BEFORE
         || stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM
         || stage == WaveCost300Bench.Stage.CROWD_60_AFTER;
   }

   private void placeVolunteerRing(Vec3 center) {
      int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(center.x), (int)Math.floor(center.z));

      for (int i = 0; i < 60; i++) {
         ServerPlayer p = this.actors.get(i).player;
         if (p.distanceToSqr(center) > 625.0) {
            double ang = i * 0.10471975511965977;
            double r = 2.5 + i % 5 * 2.0;
            double px = center.x + Math.cos(ang) * r;
            double pz = center.z + Math.sin(ang) * r;
            int py = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(px), (int)Math.floor(pz));
            movePlayer(p, px, Math.max(y, py), pz);
         }

         p.setInvulnerable(false);
      }
   }

   private static boolean isFinalBossStage(WaveCost300Bench.Stage stage) {
      return stage == WaveCost300Bench.Stage.FINAL_BOSS_CTRL
         || stage == WaveCost300Bench.Stage.FINAL_BOSS_30_SPREAD
         || stage == WaveCost300Bench.Stage.FINAL_BOSS_HALL_CTRL
         || stage == WaveCost300Bench.Stage.FINAL_BOSS_30_HALL;
   }

   private static boolean isFinalBossActiveStage(WaveCost300Bench.Stage stage) {
      return stage == WaveCost300Bench.Stage.FINAL_BOSS_30_SPREAD || stage == WaveCost300Bench.Stage.FINAL_BOSS_30_HALL;
   }

   private Vec3 groundAt(double x, double z, double fallbackY) {
      int gx = (int)Math.floor(x);
      int gz = (int)Math.floor(z);
      if (!this.hage.hasChunk(gx >> 4, gz >> 4)) {
         return new Vec3(x, fallbackY, z);
      } else {
         int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
         return y >= 40 && y <= 220 && !(Math.abs(y - fallbackY) > 12.0) ? new Vec3(x, y, z) : new Vec3(x, fallbackY, z);
      }
   }

   private Vec3 skullHallCenter() {
      Vec3 place = SiteGround.place(this.hage, "skull");
      return place != null ? place : this.hubLanes.get(5).getFirst();
   }

   private void placeFinalBossParties(boolean inHall) {
      this.bossAnchors.clear();
      Vec3 hall = inHall ? this.skullHallCenter() : null;

      for (int g = 0; g < 30; g++) {
         Vec3 anchor;
         if (inHall) {
            double ang = g * (Math.PI / 15);
            double rad = g % 3 * 2.2;
            anchor = this.groundAt(hall.x + Math.cos(ang) * rad, hall.z + Math.sin(ang) * rad, hall.y);
         } else {
            anchor = this.actors.get(g * 3).home;
         }

         this.bossAnchors.add(anchor);
         ServerPlayer m0 = this.actors.get(g * 3).player;
         ServerPlayer m1 = this.actors.get(g * 3 + 1).player;
         ServerPlayer m2 = this.actors.get(g * 3 + 2).player;
         Vec3 p0 = this.groundAt(anchor.x, anchor.z - 2.6, anchor.y);
         Vec3 p1 = this.groundAt(anchor.x + 6.5, anchor.z, anchor.y);
         Vec3 p2 = this.groundAt(anchor.x - 10.5, anchor.z, anchor.y);
         if (m0.distanceToSqr(p0) > 16.0) {
            movePlayer(m0, p0.x, p0.y, p0.z);
         }

         if (m1.distanceToSqr(p1) > 16.0) {
            movePlayer(m1, p1.x, p1.y, p1.z);
         }

         if (m2.distanceToSqr(p2) > 16.0) {
            movePlayer(m2, p2.x, p2.y, p2.z);
         }

         m0.setInvulnerable(false);
         m1.setInvulnerable(false);
         m2.setInvulnerable(false);
         CloverMana.fill(m0);
         CloverMana.fill(m1);
         CloverMana.fill(m2);
      }
   }

   private void snapshotBossBaselineBeforeMeasure() {
      Arrays.fill(this.bossLastPhase, 0);
      Arrays.fill(this.bossLastPunishUntil, 0L);
      Arrays.fill(this.bossLastCastStart, Long.MIN_VALUE);
      Arrays.fill(this.bossMeasureCrossed, false);
      this.bossMovesSeen.clear();
      this.stageBossPhase2Entered = 0;
      this.stageBossPhase3Entered = 0;
      this.stageBossOpeningsStarted = 0;
      this.stageBossPunishHits = 0;
      this.stageBossCastsStarted = 0;

      for (int g = 0; g < this.stageMobs.size() && g < 30; g++) {
         Mob boss = this.stageMobs.get(g);
         FighterPhase fp = FighterPhase.of(boss);
         this.bossLastPhase[g] = fp == null ? 0 : fp.index();
         FighterStance st = (FighterStance)boss.getData(CloverAttachments.FIGHTER_STANCE);
         this.bossLastPunishUntil[g] = st.act() == 4 ? st.punishUntil() : 0L;
         CloverCastService.Running cast = CloverCastService.casting(boss);
         if (cast != null) {
            this.bossLastCastStart[g] = cast.startTick();
            this.bossMovesSeen.add(cast.moveId());
         }
      }
   }

   private void enterStage(MinecraftServer server, WaveCost300Bench.Stage stage) {
      this.resetStageCounters();
      boolean keepCrowd = isRaidCrowdStage(stage);
      boolean keepBossFighters = isFinalBossStage(stage);

      for (WaveCost300Bench.Actor a : this.actors) {
         a.player.setInvulnerable(true);
         a.player.setHealth(a.player.getMaxHealth());
         if ((!keepCrowd || a.index >= 60) && (!keepBossFighters || a.index >= 90)) {
            movePlayer(a.player, a.home.x, a.home.y, a.home.z);
         }
      }

      switch (stage) {
         case BASELINE:
         case TRADING_IDLE:
         default:
            break;
         case TRADING_ACTIVE:
            this.tradePairs.clear();

            for (int ix = 0; ix < 30; ix++) {
               ServerPlayer ax = this.actors.get(ix * 2).player;
               ServerPlayer b = this.actors.get(ix * 2 + 1).player;
               Vec3 spot = this.actors.get(ix * 2).home;
               movePlayer(ax, spot.x, spot.y, spot.z);
               movePlayer(b, spot.x + 2.0, spot.y, spot.z);
               ax.setData(
                  CloverAttachments.ROAD_TRINKETS,
                  new RoadTrinkets.Collection(
                     Map.of(),
                     Map.of(),
                     List.of(new RoadTrinkets.Owned("perf300-a-" + ix, "chapel_bell_ring", "common", false, "perf")),
                     LootRules.Counters.ZERO,
                     Map.of(),
                     List.of()
                  )
               );
               b.setData(
                  CloverAttachments.ROAD_TRINKETS,
                  new RoadTrinkets.Collection(
                     Map.of(),
                     Map.of(),
                     List.of(new RoadTrinkets.Owned("perf300-b-" + ix, "ox_hide_cuff", "common", false, "perf")),
                     LootRules.Counters.ZERO,
                     Map.of(),
                     List.of()
                  )
               );
               ax.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(0), FOODS.get(0))));
               b.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(1), FOODS.get(1))));
               this.tradePairs.add(new WaveCost300Bench.TradePair(ax, b, ix % 20));
            }
            break;
         case STATUS_LABELS_TAB:
            for (int ix = 0; ix < this.actors.size(); ix++) {
               ServerPlayer p = this.actors.get(ix).player;
               String[] r = RACES[ix % RACES.length];
               CloverStats.setRace(p, r[0], r[1]);
               Squads.set(p, SQUADS[ix % SQUADS.length]);
            }
            break;
         case OUTFIT_SHOP:
            this.shopOffers = ShopPerfBridge.activeOffers(server);

            for (int ix = 0; ix < 90; ix++) {
               ServerPlayer p = this.actors.get(ix).player;
               Wallet.grantPremium(server, p.getUUID(), 50000L, "wave300-bench", "w300-" + ix);
            }
            break;
         case STAT_RESET:
            for (int ix = 0; ix < 60; ix++) {
               ServerPlayer p = this.actors.get(ix).player;
               CloverStats.setLevel(p, 10);
               CloverStats.train(p, Stat.BODY, 1);
            }
            break;
         case PARTIES:
            this.ensureParties();
            break;
         case GROUP_SCALING:
            this.ensureParties();
            String[] kits = new String[]{"bandit_leader", "road_hunter", "hage_stronghold_boss"};
            int[] lvls = new int[]{5, 4, 9};

            for (int g = 0; g < 30; g++) {
               ServerPlayer leader = this.actors.get(g * 3).player;
               ServerPlayer m2 = this.actors.get(g * 3 + 1).player;
               ServerPlayer m3 = this.actors.get(g * 3 + 2).player;
               Vec3 spot = this.actors.get(g * 3).home;
               movePlayer(m2, spot.x + 1.8, spot.y, spot.z);
               movePlayer(m3, spot.x - 1.8, spot.y, spot.z);
               leader.setInvulnerable(false);
               m2.setInvulnerable(false);
               m3.setInvulnerable(false);
               Mob mob = Objects.requireNonNull(
                  FighterKits.spawnEncounter(
                     this.hage,
                     kits[g % kits.length],
                     lvls[g % lvls.length],
                     spot.add(0.0, 0.0, 2.2),
                     0.0F,
                     leader.getUUID(),
                     "w300_scale_" + g,
                     null,
                     false,
                     leader
                  )
               );
               this.stageMobs.add(mob);
            }
            break;
         case WORLD_EVENTS_NO_WITCH:
         case WITCH_RAID_FULL_SWARM:
            String kind = stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM ? "witch_raid" : "hold_point";
            long occ = stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM ? 3002L : 3001L;
            Vec3 center = WorldEventPerfBridge.startAuditRally(server, kind, occ);
            this.placeVolunteerRing(center);

            for (int i = 0; i < 60; i++) {
               if (WorldEventPerfBridge.enlist(this.actors.get(i).player) > 0) {
                  this.stageEnlistedVolunteers++;
               }
            }
            break;
         case CROWD_60_BEFORE:
         case CROWD_60_AFTER:
            this.placeVolunteerRing(WorldEventPerfBridge.firstSiteCenter());
            break;
         case FINAL_BOSS_CTRL:
         case FINAL_BOSS_HALL_CTRL:
            this.ensureParties();
            this.placeFinalBossParties(stage == WaveCost300Bench.Stage.FINAL_BOSS_HALL_CTRL);
            break;
         case FINAL_BOSS_30_SPREAD:
         case FINAL_BOSS_30_HALL:
            this.ensureParties();
            this.placeFinalBossParties(stage == WaveCost300Bench.Stage.FINAL_BOSS_30_HALL);
            Arrays.fill(this.bossWarmP3Pushed, false);
            Arrays.fill(this.bossMeasureCrossed, false);
            this.stageBossStageTick = 0;

            for (int g = 0; g < 30; g++) {
               ServerPlayer leader = this.actors.get(g * 3).player;
               Vec3 anchor = this.bossAnchors.get(g);
               Mob boss = Objects.requireNonNull(
                  FighterKits.spawnEncounter(this.hage, "hage_trial_knight", 8, anchor, 0.0F, leader.getUUID(), "final_boss_" + g, null, false, leader)
               );
               FightGroups.claimBoss(boss, leader);
               FighterKits.setHome(boss, anchor);
               this.stageMobs.add(boss);
            }
            break;
         case NPC_GRIMOIRES_SERVER:
            String[] kits = new String[]{"bandit", "bandit_leader", "road_bandit"};
            String[] roles = new String[]{"front", "caster", "caster"};

            for (int g = 0; g < 15; g++) {
               ServerPlayer target = this.actors.get(g * 3).player;
               Vec3 spot = this.actors.get(g * 3).home;
               target.setInvulnerable(false);

               for (int s = 0; s < 3; s++) {
                  Vec3 mobPos = spot.add((s - 1) * 2.2, 0.0, 4.0);
                  Mob mob = Objects.requireNonNull(
                     FighterKits.spawnEncounter(this.hage, kits[s], 5, mobPos, 0.0F, target.getUUID(), roles[s], null, false, target)
                  );
                  if (BanditMagic.roll(mob).present()) {
                     this.stageRolledBandits++;
                  }

                  this.stageMobs.add(mob);
               }
            }
      }
   }

   private void stepStage(MinecraftServer server, WaveCost300Bench.Stage stage) {
      int bgStart = switch (stage) {
         case BASELINE, TRADING_IDLE, STATUS_LABELS_TAB, OUTFIT_SHOP, STAT_RESET, PARTIES -> 0;
         case TRADING_ACTIVE, WORLD_EVENTS_NO_WITCH, CROWD_60_BEFORE, WITCH_RAID_FULL_SWARM, CROWD_60_AFTER -> 60;
         case GROUP_SCALING, FINAL_BOSS_CTRL, FINAL_BOSS_30_SPREAD, FINAL_BOSS_HALL_CTRL, FINAL_BOSS_30_HALL -> 90;
         case NPC_GRIMOIRES_SERVER -> 45;
      };

      for (int i = bgStart; i < this.actors.size(); i++) {
         WaveCost300Bench.Actor a = this.actors.get(i);
         int local = this.age + i * 7;
         double z = a.home.z + 1.4 + 1.4 * Math.sin(local * 0.08);
         a.player.connection.handleMovePlayer(new Pos(a.home.x, a.home.y, z, true, false));
      }

      long t0 = System.nanoTime();
      switch (stage) {
         case BASELINE:
         case TRADING_IDLE:
            this.stageActions++;
            break;
         case TRADING_ACTIVE:
            if (this.age % 5 == 0) {
               ServerPlayer q = this.actors.get(60 + this.age / 5 % 240).player;
               TradeService.receive(q, TradePayloads.ActionPayload.request(TradePayloads.Action.NEARBY, null));
            }

            for (WaveCost300Bench.TradePair pair : this.tradePairs) {
               if (pair.timer > 0) {
                  pair.timer--;
               } else {
                  switch (pair.phase) {
                     case 0:
                        TradeService.receive(pair.a, TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, pair.b.getUUID()));
                        TradeService.receive(pair.b, TradePayloads.ActionPayload.request(TradePayloads.Action.ACCEPT_REQUEST, pair.a.getUUID()));
                        TradePayloads.TradeView va = TradeService.view(pair.a).trade().orElse(null);
                        TradePayloads.TradeView vb = TradeService.view(pair.b).trade().orElse(null);
                        if (va != null && vb != null) {
                           List<RoadTrinkets.Owned> ta = RoadTrinkets.of(pair.a).pieces();
                           List<RoadTrinkets.Owned> tb = RoadTrinkets.of(pair.b).pieces();
                           if (!ta.isEmpty()) {
                              TradeService.receive(pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, va, ta.getFirst().id(), 0L));
                           }

                           va = TradeService.view(pair.a).trade().orElse(va);
                           FarmBasket ba = (FarmBasket)pair.a.getData(CloverAttachments.FARM_BASKET);
                           if (!ba.slots().isEmpty()) {
                              TradeService.receive(
                                 pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, va, ba.slots().getFirst().item(), 1L)
                              );
                           }

                           vb = TradeService.view(pair.b).trade().orElse(vb);
                           if (!tb.isEmpty()) {
                              TradeService.receive(pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, vb, tb.getFirst().id(), 0L));
                           }

                           vb = TradeService.view(pair.b).trade().orElse(vb);
                           FarmBasket bb = (FarmBasket)pair.b.getData(CloverAttachments.FARM_BASKET);
                           if (!bb.slots().isEmpty()) {
                              TradeService.receive(
                                 pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, vb, bb.slots().getFirst().item(), 1L)
                              );
                           }

                           pair.phase = 1;
                           pair.timer = 64;
                           this.stageActions++;
                           break;
                        }

                        pair.timer = 15;
                        break;
                     case 1:
                        TradePayloads.TradeView va = TradeService.view(pair.a).trade().orElse(null);
                        TradePayloads.TradeView vb = TradeService.view(pair.b).trade().orElse(null);
                        if (va != null && vb != null) {
                           TradeService.receive(pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.LOCK, va, "", 0L));
                           vb = TradeService.view(pair.b).trade().orElse(vb);
                           TradeService.receive(pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.LOCK, vb, "", 0L));
                           va = TradeService.view(pair.a).trade().orElse(va);
                           vb = TradeService.view(pair.b).trade().orElse(vb);
                           TradeService.receive(pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.ACCEPT, va, "", 0L));
                           TradeService.receive(pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.ACCEPT, vb, "", 0L));
                           pair.phase = 2;
                           pair.timer = 4;
                           this.stageActions++;
                           break;
                        }

                        pair.phase = 0;
                        pair.timer = 10;
                        break;
                     case 2:
                        if (TradeService.view(pair.a).trade().isEmpty() && TradeService.view(pair.b).trade().isEmpty()) {
                           this.stageSecondary++;
                           pair.phase = 0;
                           pair.timer = 20;
                           break;
                        }

                        pair.timer = 3;
                        break;
                     default:
                        pair.phase = 0;
                  }
               }
            }
            break;
         case STATUS_LABELS_TAB:
            if (this.age % 10 == 0) {
               int idx = this.age / 10 % this.actors.size();
               ServerPlayer px = this.actors.get(idx).player;
               String nextSquad = SQUADS[(idx + this.age / 10) % SQUADS.length];
               if (nextSquad.equals(Squads.squad(px))) {
                  nextSquad = SQUADS[(idx + this.age / 10 + 1) % SQUADS.length];
               }

               Squads.set(px, nextSquad);
               this.stageSecondary++;
            }

            if (this.age % 2 == 0) {
               ServerPlayer px = this.actors.get(this.age / 2 % this.actors.size()).player;
               px.getDisplayName();
               px.getTabListDisplayName();
               StatusLabels.refresh(px);
               this.stageActions++;
            }
            break;
         case OUTFIT_SHOP:
            if (!this.shopOffers.isEmpty()) {
               for (int i = 0; i < 90; i++) {
                  if ((this.age + i) % 12 == 0) {
                     ServerPlayer pxxxx = this.actors.get(i).player;
                     IPayloadContext ctx = payloadContext(pxxxx);
                     if ((this.age + i) / 12 % 2 == 0) {
                        ShopService.request(new ShopPayloads.Request(), ctx);
                        this.stageActions++;
                     } else {
                        OutfitShop.Item offer = this.shopOffers.get((this.age + i) / 24 % this.shopOffers.size());
                        ShopService.buy(new ShopPayloads.Buy(offer.id(), offer.price()), ctx);
                        this.stageSecondary++;
                     }
                  }
               }
            }
            break;
         case STAT_RESET:
            if (this.age % 4 == 0) {
               WaveCost300Bench.Actor a = this.actors.get(this.age / 4 % 60);
               ServerPlayer p = a.player;
               if (CloverStats.stats(p).spent() == 0) {
                  CloverStats.train(p, Stat.BODY, 1);
               }

               ResetStatsPayload.handle(new ResetStatsPayload(++a.resetSeq), payloadContext(p));
               if (CloverStats.stats(p).spent() == 0) {
                  this.stageSecondary++;
               }

               this.stageActions++;
            }
            break;
         case PARTIES:
            for (int i = 0; i < 20; i++) {
               ServerPlayer px = this.actors.get((this.age * 20 + i) % this.actors.size()).player;
               float max = px.getMaxHealth();
               px.setHealth(px.getHealth() < max - 0.5F ? max : Math.max(2.0F, max - 1.0F));
            }

            if (this.age % 3 == 0) {
               ServerPlayer px = this.actors.get(this.age / 3 % this.actors.size()).player;
               PartyService.handle(PartyPayloads.ActionPayload.of(PartyPayloads.Action.ROSTER, px.getUUID()), payloadContext(px));
               this.stageSecondary++;
            }

            if (this.age % 20 == 10) {
               int g = this.age / 20 % 100;
               ServerPlayer leader = this.actors.get(g * 3).player;
               ServerPlayer m2 = this.actors.get(g * 3 + 1).player;
               PartyService.handle(PartyPayloads.ActionPayload.of(PartyPayloads.Action.PROMOTE, m2.getUUID()), payloadContext(leader));
               PartyService.handle(PartyPayloads.ActionPayload.of(PartyPayloads.Action.PROMOTE, leader.getUUID()), payloadContext(m2));
               this.stageActions++;
            }
            break;
         case GROUP_SCALING:
            for (int g = 0; g < this.stageMobs.size(); g++) {
               Mob mob = this.stageMobs.get(g);
               if (mob.isAlive()) {
                  for (int m = 0; m < 3; m++) {
                     ServerPlayer pxxxx = this.actors.get(g * 3 + m).player;
                     if (pxxxx.getHealth() < pxxxx.getMaxHealth()) {
                        pxxxx.setHealth(pxxxx.getMaxHealth());
                     }
                  }

                  if ((this.age + g) % 6 == 0) {
                     ServerPlayer hitter = this.actors.get(g * 3 + this.age / 6 % 3).player;
                     mob.setHealth(mob.getMaxHealth());
                     if (hitter.distanceToSqr(mob) <= 36.0 && Combat.strike(hitter, mob, TAP)) {
                        this.stageActions++;
                     }
                  }
               }
            }
            break;
         case WORLD_EVENTS_NO_WITCH:
         case CROWD_60_BEFORE:
         case WITCH_RAID_FULL_SWARM:
         case CROWD_60_AFTER:
            for (int i = 0; i < 60; i++) {
               ServerPlayer pxxx = this.actors.get(i).player;
               if (pxxx.getHealth() < pxxx.getMaxHealth()) {
                  pxxx.setHealth(pxxx.getMaxHealth());
               }

               if ((this.age + i) % 10 == 0) {
                  double dz = 0.25 * Math.sin((this.age + i) * 0.12);
                  pxxx.connection.handleMovePlayer(new Pos(pxxx.getX(), pxxx.getY(), pxxx.getZ() + dz, true, false));
                  this.stageActions++;
               }
            }
            break;
         case FINAL_BOSS_CTRL:
         case FINAL_BOSS_HALL_CTRL:
            for (int i = 0; i < 90; i++) {
               ServerPlayer pxx = this.actors.get(i).player;
               if (pxx.getHealth() < pxx.getMaxHealth() * 0.5F) {
                  pxx.setHealth(pxx.getMaxHealth());
               }

               if ((this.age + i) % 10 == 0) {
                  double dz = 0.25 * Math.sin((this.age + i) * 0.12);
                  pxx.connection.handleMovePlayer(new Pos(pxx.getX(), pxx.getY(), pxx.getZ() + dz, true, false));
                  this.stageActions++;
               }
            }
            break;
         case FINAL_BOSS_30_SPREAD:
         case FINAL_BOSS_30_HALL:
            this.stageBossStageTick++;
            long now = this.hage.getGameTime();

            for (int g = 0; g < this.stageMobs.size() && g < 30; g++) {
               Mob boss = this.stageMobs.get(g);
               ServerPlayer m0 = this.actors.get(g * 3).player;

               for (int m = 0; m < 3; m++) {
                  ServerPlayer px = this.actors.get(g * 3 + m).player;
                  if (px.getHealth() < px.getMaxHealth() * 0.5F) {
                     px.setHealth(px.getMaxHealth());
                  }

                  if ((this.age + g * 3 + m) % 10 == 0) {
                     double nx = px.getX();
                     double nz = px.getZ() + 0.25 * Math.sin((this.age + g * 3 + m) * 0.12);
                     if (m == 0 && boss.isAlive() && px.distanceToSqr(boss) > 9.0) {
                        Vec3 step = boss.position().subtract(px.position());
                        double hdist = Math.hypot(step.x, step.z);
                        if (hdist > 0.5) {
                           double move = Math.min(1.5, hdist - 2.2);
                           if (move > 0.0) {
                              nx = px.getX() + step.x / hdist * move;
                              nz = px.getZ() + step.z / hdist * move;
                           }
                        }
                     }

                     Vec3 gPos = this.groundAt(nx, nz, px.getY());
                     px.connection.handleMovePlayer(new Pos(gPos.x, gPos.y, gPos.z, true, false));
                     this.stageActions++;
                  }
               }

               if (boss.isAlive()) {
                  float maxHp = boss.getMaxHealth();
                  if (boss.getHealth() < maxHp * 0.12F) {
                     boss.setHealth(maxHp * 0.25F);
                  }

                  if (this.phase == WaveCost300Bench.Phase.WARMUP) {
                     if (g >= 10 && this.stageBossStageTick == 15 + g % 10 * 3) {
                        boss.setHealth(maxHp * 0.64F);
                        Combat.strike(m0, boss, new Strike(10.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null));
                     } else if (g >= 20 && !this.bossWarmP3Pushed[g] && this.stageBossStageTick >= 115 + (g - 20) * 4) {
                        FighterPhase fp = FighterPhase.of(boss);
                        if (fp != null && fp.index() >= 1 && CloverCastService.casting(boss) == null) {
                           boss.setHealth(maxHp * 0.31F);
                           Combat.strike(m0, boss, new Strike(10.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null));
                           this.bossWarmP3Pushed[g] = true;
                        }
                     }
                  } else if (this.phase == WaveCost300Bench.Phase.MEASURE) {
                     if (g < 10 && !this.bossMeasureCrossed[g] && this.tick >= g * 25 + 10) {
                        boss.setHealth(Math.min(boss.getHealth(), maxHp * 0.65F));
                        Combat.strike(m0, boss, new Strike(14.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null));
                        this.bossMeasureCrossed[g] = true;
                     } else if (g >= 10 && g < 20 && !this.bossMeasureCrossed[g] && this.tick >= (g - 10) * 25 + 20) {
                        FighterPhase fp = FighterPhase.of(boss);
                        if (fp != null && fp.index() >= 1) {
                           boss.setHealth(Math.min(boss.getHealth(), maxHp * 0.32F));
                           Combat.strike(m0, boss, new Strike(14.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null));
                           this.bossMeasureCrossed[g] = true;
                        }
                     }

                     FighterStance st = (FighterStance)boss.getData(CloverAttachments.FIGHTER_STANCE);
                     boolean open = st.act() == 4 && st.punishUntil() > now;
                     if (open && (this.age + g) % 6 == 0) {
                        if (Combat.strike(m0, boss, new Strike(14.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null))) {
                           this.stageBossPunishHits++;
                           this.stageSecondary++;
                        }
                     } else if (!open && (this.age + g) % 15 == 0 && Combat.strike(m0, boss, new Strike(10.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null))) {
                        this.stageSecondary++;
                     }
                  }
               }
            }
            break;
         case NPC_GRIMOIRES_SERVER:
            for (int g = 0; g < 15; g++) {
               ServerPlayer target = this.actors.get(g * 3).player;
               if (target.getHealth() < target.getMaxHealth()) {
                  target.setHealth(target.getMaxHealth());
               }

               for (int s = 0; s < 3; s++) {
                  Mob mob = this.stageMobs.get(g * 3 + s);
                  if (mob.isAlive()) {
                     if (mob.getHealth() < mob.getMaxHealth()) {
                        mob.setHealth(mob.getMaxHealth());
                     }

                     if ((this.age + g + s) % 20 == 0 && target.distanceToSqr(mob) <= 49.0 && Combat.strike(target, mob, TAP)) {
                        this.stageActions++;
                     }
                  }
               }
            }
      }

      if (this.phase == WaveCost300Bench.Phase.MEASURE) {
         this.stageDirectHandlerNanos = this.stageDirectHandlerNanos + (System.nanoTime() - t0);
      }
   }

   private void observeFinalBosses() {
      long now = this.hage.getGameTime();

      for (int g = 0; g < this.stageMobs.size() && g < 30; g++) {
         Mob boss = this.stageMobs.get(g);
         if (boss.isAlive()) {
            FighterPhase fp = FighterPhase.of(boss);
            int pIdx = fp == null ? 0 : fp.index();
            if (this.bossLastPhase[g] < 1 && pIdx >= 1) {
               this.stageBossPhase2Entered++;
            }

            if (this.bossLastPhase[g] < 2 && pIdx >= 2) {
               this.stageBossPhase3Entered++;
            }

            this.bossLastPhase[g] = Math.max(this.bossLastPhase[g], pIdx);
            FighterStance st = (FighterStance)boss.getData(CloverAttachments.FIGHTER_STANCE);
            if (st.act() == 4 && st.punishUntil() > now && st.punishUntil() != this.bossLastPunishUntil[g]) {
               this.bossLastPunishUntil[g] = st.punishUntil();
               this.stageBossOpeningsStarted++;
            }

            CloverCastService.Running cast = CloverCastService.casting(boss);
            if (cast != null && cast.startTick() != this.bossLastCastStart[g]) {
               this.bossLastCastStart[g] = cast.startTick();
               this.stageBossCastsStarted++;
               this.bossMovesSeen.add(cast.moveId());
            }
         }
      }
   }

   private void leaveStage(WaveCost300Bench.Stage stage) {
      for (Mob mob : this.stageMobs) {
         if (!mob.isRemoved()) {
            mob.discard();
         }
      }

      this.stageMobs.clear();
      if (stage == WaveCost300Bench.Stage.WORLD_EVENTS_NO_WITCH || stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM) {
         WorldEventPerfBridge.clear();
      }

      if (stage == WaveCost300Bench.Stage.TRADING_ACTIVE) {
         for (WaveCost300Bench.TradePair pair : this.tradePairs) {
            TradePayloads.TradeView va = TradeService.view(pair.a).trade().orElse(null);
            if (va != null) {
               TradeService.receive(pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.CANCEL, va, "", 0L));
            }
         }

         this.tradePairs.clear();
      }
   }

   private void ensureParties() {
      if (!this.partiesFormed) {
         int groups = PLAYERS / 3;

         for (int g = 0; g < groups; g++) {
            FightLoadParties.form(this.actors.get(g * 3).player, this.actors.get(g * 3 + 1).player, this.actors.get(g * 3 + 2).player);
         }

         this.partiesFormed = true;
      }
   }

   private void resetStageCounters() {
      this.resetMeasureCounters();
      this.stageRolledBandits = 0;
      this.stageEnlistedVolunteers = 0;
   }

   private void resetMeasureCounters() {
      this.stageActions = 0;
      this.stageSecondary = 0;
      this.stageDirectHandlerNanos = 0L;
      this.stagePeakActors = 0;
      this.stageMinActors = Integer.MAX_VALUE;
   }

   private void recordStage(WaveCost300Bench.Stage stage) {
      long[] sorted = Arrays.copyOf(this.times, WINDOW);
      Arrays.sort(sorted);
      long bytes = this.totalBytes() - this.bytesAtStart;
      long volBytes = this.rangeBytes(0, 60) - this.volunteerBytesAtStart;
      long bysBytes = this.rangeBytes(60, this.actors.size()) - this.bystanderBytesAtStart;
      double seconds = WINDOW / 20.0;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("stage", stage.name);
      row.put("players", this.actors.size());
      row.put("ticks", WINDOW);
      row.put("avgMs", Arrays.stream(sorted).average().orElseThrow() / 1000000.0);
      row.put("p50Ms", sorted[sorted.length / 2] / 1000000.0);
      row.put("p95Ms", sorted[(int)Math.ceil(sorted.length * 0.95) - 1] / 1000000.0);
      row.put("p99Ms", sorted[(int)Math.ceil(sorted.length * 0.99) - 1] / 1000000.0);
      row.put("maxMs", sorted[sorted.length - 1] / 1000000.0);
      row.put("over50", Arrays.stream(sorted).filter(n -> n > 50000000L).count());
      row.put("directHandlerMsPerTick", this.stageDirectHandlerNanos / (WINDOW * 1000000.0));
      row.put("outboundTcpBytes", bytes);
      row.put("outboundTcpBytesPerPlayerPerSec", bytes / (this.actors.size() * seconds));
      row.put("volunteerCohortTcpBytesPerPlayerPerSec", volBytes / (60.0 * seconds));
      row.put("bystanderCohortTcpBytesPerPlayerPerSec", bysBytes / (Math.max(1, this.actors.size() - 60) * seconds));
      row.put("stageActions", this.stageActions);
      row.put("stageSecondary", this.stageSecondary);
      if (stage == WaveCost300Bench.Stage.NPC_GRIMOIRES_SERVER) {
         row.put("rolledBandits", this.stageRolledBandits);
      }

      if (stage == WaveCost300Bench.Stage.WORLD_EVENTS_NO_WITCH || stage == WaveCost300Bench.Stage.WITCH_RAID_FULL_SWARM) {
         row.put("enlistedVolunteers", this.stageEnlistedVolunteers);
         row.put("peakLiveActors", this.stagePeakActors);
         row.put("minLiveActors", this.stageMinActors == Integer.MAX_VALUE ? 0 : this.stageMinActors);
      }

      if (isFinalBossStage(stage)) {
         long fBytes = this.rangeBytes(0, 90) - this.fighter90BytesAtStart;
         long nfBytes = this.rangeBytes(90, this.actors.size()) - this.nonFighter210BytesAtStart;
         row.put("fighter90CohortTcpBytesPerPlayerPerSec", fBytes / (90.0 * seconds));
         row.put("nonFighter210CohortTcpBytesPerPlayerPerSec", nfBytes / (Math.max(1, this.actors.size() - 90) * seconds));
      }

      if (isFinalBossActiveStage(stage)) {
         int alive = 0;
         int trio = 0;
         int p2End = 0;
         int p3End = 0;
         int arenaSwords = 0;

         for (Mob boss : this.stageMobs) {
            if (boss.isAlive()) {
               alive++;
            }

            if (FightGroups.participants(boss).size() == 3) {
               trio++;
            }

            FighterPhase fp = FighterPhase.of(boss);
            if (fp != null && fp.index() >= 1) {
               p2End++;
            }

            if (fp != null && fp.index() >= 2) {
               p3End++;
            }

            if (fp != null && fp.arena() != null && fp.arena().swords() == 12) {
               arenaSwords++;
            }
         }

         row.put("bossCount", this.stageMobs.size());
         row.put("liveBossesAtEnd", alive);
         row.put("admittedTrioBosses", trio);
         if (!this.stageMobs.isEmpty()) {
            row.put("bossScaleHealth", GroupScaling.forNpc((Entity)this.stageMobs.getFirst()).health());
            row.put("bossMaxHealth", this.stageMobs.getFirst().getMaxHealth());
         }

         row.put("phase2EnteredInWindow", this.stageBossPhase2Entered);
         row.put("phase3EnteredInWindow", this.stageBossPhase3Entered);
         row.put("phase2ActiveAtEnd", p2End);
         row.put("phase3ActiveAtEnd", p3End);
         row.put("phase3ArenaSwordsActive", arenaSwords);
         row.put("openingsStartedInWindow", this.stageBossOpeningsStarted);
         row.put("punishHitsLanded", this.stageBossPunishHits);
         row.put("bossCastsStartedInWindow", this.stageBossCastsStarted);
         row.put("distinctBossMoves", List.copyOf(this.bossMovesSeen));
      }

      this.stageReports.add(row);
      BlockClover.LOGGER.info("Wave 300 bench stage {}", row);
   }

   private List<Vec3> findLanes(int x0, int hintY, int z0) {
      List<Vec3> out = new ArrayList<>();

      for (int x = x0 - 48; x <= x0 + 48 && out.size() < 40; x += 4) {
         for (int z = z0 - 48; z <= z0 + 48 && out.size() < 40; z += 6) {
            if (this.hage.hasChunk(x >> 4, z >> 4) && this.hage.hasChunk(x >> 4, z + 3 >> 4)) {
               int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
               if (y >= 40 && y <= 220 && Math.abs(y - hintY) <= 36) {
                  BlockPos feet = new BlockPos(x, y, z);
                  boolean ok = true;

                  for (int s = 0; s <= 3; s++) {
                     BlockPos at = feet.offset(0, 0, s);
                     if (!this.hage.isEmptyBlock(at)
                        || !this.hage.isEmptyBlock(at.above())
                        || !this.hage.getBlockState(at.below()).isFaceSturdy(this.hage, at.below(), Direction.UP)) {
                        ok = false;
                        break;
                     }
                  }

                  if (ok) {
                     Vec3 start = Vec3.atBottomCenterOf(feet);
                     if (SiteGround.reachableOnFoot(this.hage, start, start.add(0.0, 0.0, 3.0))) {
                        out.add(start);
                     }
                  }
               }
            }
         }
      }

      if (out.isEmpty()) {
         for (int x = x0 - 48; x <= x0 + 48 && out.size() < 24; x += 4) {
            for (int zx = z0 - 48; zx <= z0 + 48 && out.size() < 24; zx += 4) {
               if (this.hage.hasChunk(x >> 4, zx >> 4)) {
                  int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, zx);
                  if (y >= 40 && y <= 220) {
                     BlockPos feet = new BlockPos(x, y, zx);
                     if (this.hage.isEmptyBlock(feet)
                        && this.hage.isEmptyBlock(feet.above())
                        && this.hage.getBlockState(feet.below()).isFaceSturdy(this.hage, feet.below(), Direction.UP)) {
                        out.add(Vec3.atBottomCenterOf(feet));
                     }
                  }
               }
            }
         }
      }

      if (out.isEmpty()) {
         throw new IllegalStateException("No lanes at " + x0 + "," + z0);
      } else {
         return out;
      }
   }

   private void join(WaveCost300Bench.Actor a) throws Exception {
      MinecraftServer server = this.hage.getServer();
      GameProfile profile = new GameProfile(new UUID(6287401409997451264L, a.index + 1L), "Wave300_" + a.index);
      ClientInformation info = ClientInformation.createDefault();
      var p = new ServerPlayer(server, this.hage, profile, info) {
         {
            Objects.requireNonNull(WaveCost300Bench.this);
         }
      };
      EventHooks.firePlayerLoadingEvent(p, server.getPlayerList(), p.getStringUUID());
      p.setData(CloverAttachments.HAGE_PLACED, true);
      p.snapTo(a.home, 0.0F, 0.0F);
      a.link = LoadClientConnection.open(server, this.listener);
      server.getPlayerList().placeNewPlayer(a.link, p, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      p.connection.markClientLoaded();
      a.player = p;
      p.setInvulnerable(true);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 8);
      QuestService.begin(p);
   }

   private static void movePlayer(ServerPlayer p, double x, double y, double z) {
      p.teleportTo(x, y, z);
      if (p.connection != null) {
         p.connection.resetPosition();
      }
   }

   private static IPayloadContext payloadContext(ServerPlayer player) {
      return (IPayloadContext)Proxy.newProxyInstance(
         IPayloadContext.class.getClassLoader(), new Class[]{IPayloadContext.class}, (proxy, method, args) -> "player".equals(method.getName()) ? player : null
      );
   }

   private long totalBytes() {
      return this.rangeBytes(0, this.actors.size());
   }

   private long rangeBytes(int from, int to) {
      long sum = 0L;
      int end = Math.min(to, this.actors.size());

      for (int i = from; i < end; i++) {
         sum += this.actors.get(i).link.receivedBytes();
      }

      return sum;
   }

   private void releasePreloadTickets() {
      for (ChunkPos cp : this.preloadTickets) {
         this.hage.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, cp, 3);
      }

      this.preloadTickets.clear();
   }

   private void fail(MinecraftServer server, Exception error) {
      BlockClover.LOGGER.error("WaveCost300Bench failed", error);
      this.report.put("error", error.toString());

      for (Mob mob : this.stageMobs) {
         try {
            if (!mob.isRemoved()) {
               mob.discard();
            }
         } catch (Exception var9) {
         }
      }

      try {
         WorldEventPerfBridge.clear();
      } catch (Exception var8) {
      }

      for (WaveCost300Bench.Actor a : this.actors) {
         try {
            if (server.getPlayerList().getPlayer(a.player.getUUID()) == a.player) {
               server.getPlayerList().remove(a.player);
            }

            a.link.closePair();
         } catch (Exception var7) {
         }
      }

      this.releasePreloadTickets();

      try {
         if (this.listener != null) {
            this.listener.close();
         }
      } catch (Exception var6) {
      }

      this.end(server, "failed");
   }

   private void end(MinecraftServer server, String status) {
      this.phase = WaveCost300Bench.Phase.DONE;
      this.report.put("status", status);
      this.report.put("dedicated", server.isDedicatedServer());
      this.report.put("players", PLAYERS);
      this.report.put("windowTicks", WINDOW);
      this.report.put("hostCpu", System.getenv().getOrDefault("PROCESSOR_IDENTIFIER", "unknown"));
      this.report.put("hostProcessors", Runtime.getRuntime().availableProcessors());
      this.report.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
      this.report.put("viewDistance", server.getPlayerList().getViewDistance());
      this.report.put("simulationDistance", server.getPlayerList().getSimulationDistance());
      this.report.put("stages", this.stageReports);

      try {
         Path output = Path.of(System.getProperty("blockclover.serverAuditOutput"));
         Files.createDirectories(output.getParent());
         Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
      } catch (Exception var4) {
         BlockClover.LOGGER.error("WaveCost300Bench report could not be saved", var4);
      }

      server.halt(false);
   }

   private static final class Actor {
      final int index;
      final Vec3 home;
      ServerPlayer player;
      LoadClientConnection link;
      int resetSeq;

      Actor(int index, Vec3 home) {
         this.index = index;
         this.home = home;
      }
   }

   private static enum Phase {
      PRELOAD,
      JOIN,
      WARMUP,
      MEASURE,
      COOLDOWN,
      TEARDOWN,
      DONE;
   }

   private static enum Stage {
      BASELINE("baseline_300p", 80),
      TRADING_IDLE("trading_idle_300p", 60),
      TRADING_ACTIVE("trading_active_300p", 80),
      STATUS_LABELS_TAB("status_labels_tab_300p", 60),
      OUTFIT_SHOP("outfit_shop_300p", 60),
      STAT_RESET("stat_reset_300p", 60),
      PARTIES("parties_300p", 80),
      GROUP_SCALING("group_scaling_300p", 80),
      WORLD_EVENTS_NO_WITCH("world_events_hold_point_300p", 140),
      CROWD_60_BEFORE("crowd_60_before_300p", 300),
      WITCH_RAID_FULL_SWARM("witch_raid_300p", 340),
      CROWD_60_AFTER("crowd_60_after_300p", 100),
      FINAL_BOSS_CTRL("final_boss_ctrl_300p", 260),
      FINAL_BOSS_30_SPREAD("final_boss_30p_spread", 220),
      FINAL_BOSS_HALL_CTRL("final_boss_hall_ctrl_300p", 240),
      FINAL_BOSS_30_HALL("final_boss_30p_hall", 220),
      NPC_GRIMOIRES_SERVER("npc_grimoires_server_300p", 80);

      final String name;
      final int warmTicks;

      private Stage(String name, int warmTicks) {
         this.name = name;
         this.warmTicks = warmTicks;
      }
   }

   private static final class TradePair {
      final ServerPlayer a;
      final ServerPlayer b;
      int phase;
      int timer;

      TradePair(ServerPlayer a, ServerPlayer b, int stagger) {
         this.a = a;
         this.b = b;
         this.timer = stagger;
      }
   }
}
