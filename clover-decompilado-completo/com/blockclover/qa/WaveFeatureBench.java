package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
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
import com.blockclover.party.FightLoadParties;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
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

final class WaveFeatureBench {
   private static final int PLAYERS = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_WAVE_PLAYERS", "200"));
   private static final int WINDOW = Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_WAVE_WINDOW", "400"));
   private static final Strike TAP = Strike.hand(1.0, 1, 0.0);
   private static final List<String> FOODS = List.copyOf(FarmCatalog.items().keySet());
   private static final int[][] HUBS = new int[][]{
      {-8, 73, 165}, {-176, 72, 17}, {24, 74, -10}, {83, 75, 35}, {-419, 55, 10}, {-560, 55, 30}, {-185, 90, 242}, {766, 77, 86}
   };
   private final List<WaveFeatureBench.Actor> actors = new ArrayList<>();
   private final List<List<Vec3>> hubLanes = new ArrayList<>();
   private final List<ChunkPos> preloadTickets = new ArrayList<>();
   private final List<Mob> stageMobs = new ArrayList<>();
   private final List<WaveFeatureBench.TradePair> tradePairs = new ArrayList<>();
   private final List<Map<String, Object>> stageReports = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final long[] times = new long[WINDOW];
   private List<OutfitShop.Item> shopOffers = List.of();
   private CompletableFuture<?> preload;
   private ServerLevel hage;
   private ServerSocketChannel listener;
   private WaveFeatureBench.Phase phase = WaveFeatureBench.Phase.PRELOAD;
   private int stageIdx;
   private int tick;
   private int age;
   private long started;
   private long bytesAtStart;
   private boolean partiesFormed;
   private int stageActions;
   private int stageCompletedTrades;
   private int stageShopRequests;
   private int stageShopBuys;
   private int stageBossHits;
   private int stageEventVolunteers;

   static void register() {
      WaveFeatureBench bench = new WaveFeatureBench();
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, bench::pre);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, bench::post);
   }

   private void pre(Pre event) {
      if (this.phase != WaveFeatureBench.Phase.DONE) {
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

            if (this.phase == WaveFeatureBench.Phase.PRELOAD) {
               if (!this.preload.isDone()) {
                  return;
               }

               this.preload.join();

               for (int[] hub : HUBS) {
                  this.hubLanes.add(this.findLanes(hub[0], hub[1], hub[2]));
               }

               this.phase = WaveFeatureBench.Phase.JOIN;
               return;
            }

            if (this.phase == WaveFeatureBench.Phase.JOIN) {
               int batch = Math.min(4, PLAYERS - this.actors.size());

               for (int i = 0; i < batch; i++) {
                  int idx = this.actors.size();
                  List<Vec3> lanes = this.hubLanes.get(idx % HUBS.length);
                  Vec3 home = lanes.get(idx / HUBS.length % lanes.size());
                  WaveFeatureBench.Actor a = new WaveFeatureBench.Actor(idx, home);
                  this.join(a);
                  this.actors.add(a);
               }

               for (WaveFeatureBench.Actor a : this.actors) {
                  a.link.advance(a.player);
               }

               if (this.actors.size() == PLAYERS) {
                  this.enterStage(server, WaveFeatureBench.Stage.values()[this.stageIdx]);
                  this.phase = WaveFeatureBench.Phase.WARMUP;
                  this.tick = 0;
               }

               return;
            }

            if (this.phase == WaveFeatureBench.Phase.TEARDOWN) {
               return;
            }

            for (WaveFeatureBench.Actor a : this.actors) {
               a.link.advance(a.player);
            }

            if (this.phase == WaveFeatureBench.Phase.WARMUP || this.phase == WaveFeatureBench.Phase.MEASURE) {
               this.stepStage(server, WaveFeatureBench.Stage.values()[this.stageIdx]);
            }

            this.age++;
         } catch (Exception var9) {
            this.fail(server, var9);
         }
      }
   }

   private void post(Post event) {
      long elapsed = System.nanoTime() - this.started;
      if (this.phase != WaveFeatureBench.Phase.DONE && this.phase != WaveFeatureBench.Phase.PRELOAD && this.phase != WaveFeatureBench.Phase.JOIN) {
         MinecraftServer server = event.getServer();

         try {
            if (this.phase == WaveFeatureBench.Phase.TEARDOWN) {
               if (++this.tick >= 30) {
                  for (WaveFeatureBench.Actor a : this.actors) {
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

            WaveFeatureBench.Stage stage = WaveFeatureBench.Stage.values()[this.stageIdx];
            switch (this.phase) {
               case WARMUP:
                  if (++this.tick >= stage.warmTicks) {
                     this.resetMeasureCounters();
                     this.bytesAtStart = this.totalBytes();
                     server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "clover perf on");
                     this.phase = WaveFeatureBench.Phase.MEASURE;
                     this.tick = 0;
                  }
                  break;
               case MEASURE:
                  this.times[this.tick++] = elapsed;
                  if (this.tick >= WINDOW) {
                     server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "clover perf off");
                     this.recordStage(stage);
                     this.leaveStage(stage);
                     this.phase = WaveFeatureBench.Phase.COOLDOWN;
                     this.tick = 0;
                  }
                  break;
               case COOLDOWN:
                  if (++this.tick >= 40) {
                     if (++this.stageIdx < WaveFeatureBench.Stage.values().length) {
                        this.enterStage(server, WaveFeatureBench.Stage.values()[this.stageIdx]);
                        this.phase = WaveFeatureBench.Phase.WARMUP;
                        this.tick = 0;
                     } else {
                        this.phase = WaveFeatureBench.Phase.TEARDOWN;
                        this.tick = 0;
                     }
                  }
            }
         } catch (Exception var7) {
            this.fail(server, var7);
         }
      }
   }

   private void enterStage(MinecraftServer server, WaveFeatureBench.Stage stage) {
      this.resetStageCounters();

      for (WaveFeatureBench.Actor a : this.actors) {
         a.player.setInvulnerable(true);
         a.player.setHealth(a.player.getMaxHealth());
         movePlayer(a.player, a.home.x, a.home.y, a.home.z);
      }

      switch (stage) {
         case BASELINE:
         default:
            break;
         case PERSONAL_FIGHTS:
            this.ensureParties();

            for (int g = 0; g < 20; g++) {
               ServerPlayer leader = this.actors.get(g * 3).player;
               ServerPlayer m2 = this.actors.get(g * 3 + 1).player;
               ServerPlayer m3 = this.actors.get(g * 3 + 2).player;
               Vec3 spot = this.actors.get(g * 3).home;
               movePlayer(m2, spot.x + 1.5, spot.y, spot.z);
               movePlayer(m3, spot.x - 1.5, spot.y, spot.z);
               leader.setInvulnerable(false);
               boolean boss = g >= 15;
               String kit = boss ? "chain_bandit" : "bandit";
               Mob mob = Objects.requireNonNull(
                  FighterKits.spawnEncounter(this.hage, kit, boss ? 5 : 2, spot.add(0.0, 0.0, 2.0), 0.0F, leader.getUUID(), "wave_pf_" + g, null, false, leader)
               );
               if (boss) {
                  FightGroups.claimBoss(mob, leader);

                  for (int k = 0; k < 3; k++) {
                     int outIdx = 60 + (g - 15) * 3 + k;
                     movePlayer(this.actors.get(outIdx).player, spot.x + 6.0 + k * 2, spot.y, spot.z + 4.0);
                  }
               }

               this.stageMobs.add(mob);
            }
            break;
         case WORLD_EVENTS:
            Vec3 center = WorldEventPerfBridge.startAuditRally(server, "witch_raid", 1001L);
            int y = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(center.x), (int)Math.floor(center.z));

            for (int i = 0; i < 40; i++) {
               ServerPlayer p = this.actors.get(i).player;
               double ang = i * (Math.PI / 20);
               double r = 3.0 + i % 4 * 2.0;
               double px = center.x + Math.cos(ang) * r;
               double pz = center.z + Math.sin(ang) * r;
               int py = this.hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(px), (int)Math.floor(pz));
               movePlayer(p, px, Math.max(y, py), pz);
               p.setInvulnerable(false);
               if (WorldEventPerfBridge.enlist(p) > 0) {
                  this.stageEventVolunteers++;
               }
            }
            break;
         case TRADING:
            this.tradePairs.clear();

            for (int i = 0; i < 25; i++) {
               ServerPlayer a = this.actors.get(i * 2).player;
               ServerPlayer b = this.actors.get(i * 2 + 1).player;
               Vec3 spot = this.actors.get(i * 2).home;
               movePlayer(a, spot.x, spot.y, spot.z);
               movePlayer(b, spot.x + 2.0, spot.y, spot.z);
               a.setData(
                  CloverAttachments.ROAD_TRINKETS,
                  new RoadTrinkets.Collection(
                     Map.of(),
                     Map.of(),
                     List.of(new RoadTrinkets.Owned("perf-a-" + i, "chapel_bell_ring", "common", false, "perf")),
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
                     List.of(new RoadTrinkets.Owned("perf-b-" + i, "ox_hide_cuff", "common", false, "perf")),
                     LootRules.Counters.ZERO,
                     Map.of(),
                     List.of()
                  )
               );
               a.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(0), FOODS.get(0))));
               b.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of(FOODS.get(1), FOODS.get(1))));
               this.tradePairs.add(new WaveFeatureBench.TradePair(a, b, i % 20));
            }
            break;
         case OUTFIT_SHOP:
            this.shopOffers = ShopPerfBridge.activeOffers(server);

            for (int i = 0; i < 60; i++) {
               ServerPlayer p = this.actors.get(i).player;
               Wallet.grantPremium(server, p.getUUID(), 50000L, "wave-bench", "wb-" + i);
            }
            break;
         case BOSS_ENCOUNTERS:
            this.ensureParties();
            String[] bossKits = new String[]{"hage_trial_knight", "chain_bandit", "hage_stronghold_boss"};
            int[] levels = new int[]{8, 5, 9};

            for (int g = 0; g < 10; g++) {
               ServerPlayer leader = this.actors.get(g * 3).player;
               ServerPlayer m2 = this.actors.get(g * 3 + 1).player;
               ServerPlayer m3 = this.actors.get(g * 3 + 2).player;
               Vec3 spot = this.actors.get(g * 3).home;
               movePlayer(m2, spot.x + 2.0, spot.y, spot.z);
               movePlayer(m3, spot.x - 2.0, spot.y, spot.z);
               leader.setInvulnerable(false);
               m2.setInvulnerable(false);
               m3.setInvulnerable(false);
               int kIdx = g % bossKits.length;
               Mob boss = Objects.requireNonNull(
                  FighterKits.spawnEncounter(
                     this.hage, bossKits[kIdx], levels[kIdx], spot.add(0.0, 0.0, 2.5), 0.0F, leader.getUUID(), "wave_boss_" + g, null, false, leader
                  )
               );
               FightGroups.claimBoss(boss, leader);
               this.stageMobs.add(boss);
            }
      }
   }

   private void stepStage(MinecraftServer server, WaveFeatureBench.Stage stage) {
      int bgStart = switch (stage) {
         case BASELINE -> 0;
         case PERSONAL_FIGHTS -> 75;
         case WORLD_EVENTS -> 40;
         case TRADING -> 50;
         case OUTFIT_SHOP -> 60;
         case BOSS_ENCOUNTERS -> 30;
      };

      for (int i = bgStart; i < this.actors.size(); i++) {
         WaveFeatureBench.Actor a = this.actors.get(i);
         int local = this.age + i * 7;
         double z = a.home.z + 1.4 + 1.4 * Math.sin(local * 0.08);
         a.player.connection.handleMovePlayer(new Pos(a.home.x, a.home.y, z, true, false));
      }

      switch (stage) {
         case BASELINE:
            this.stageActions++;
            break;
         case PERSONAL_FIGHTS:
            for (int k = 0; k < 15; k++) {
               ServerPlayer out = this.actors.get(60 + k).player;
               double ox = out.getX();
               double oz = out.getZ() + 0.12 * Math.sin((this.age + k * 5) * 0.15);
               out.connection.handleMovePlayer(new Pos(ox, out.getY(), oz, true, false));
            }

            for (int gx = 0; gx < this.stageMobs.size(); gx++) {
               Mob mob = this.stageMobs.get(gx);
               if (mob.isAlive()) {
                  ServerPlayer leader = this.actors.get(gx * 3).player;
                  if ((this.age + gx) % 12 == 0) {
                     leader.setHealth(leader.getMaxHealth());
                     mob.setHealth(mob.getMaxHealth());
                     if (leader.distanceToSqr(mob) <= 25.0 && Combat.strike(leader, mob, TAP)) {
                        this.stageActions++;
                     }
                  }
               }
            }
            break;
         case WORLD_EVENTS:
            for (int ix = 0; ix < 40; ix++) {
               ServerPlayer p = this.actors.get(ix).player;
               if (p.getHealth() < p.getMaxHealth()) {
                  p.setHealth(p.getMaxHealth());
               }

               if ((this.age + ix) % 10 == 0) {
                  double dz = 0.25 * Math.sin((this.age + ix) * 0.12);
                  p.connection.handleMovePlayer(new Pos(p.getX(), p.getY(), p.getZ() + dz, true, false));
                  this.stageActions++;
               }
            }
            break;
         case TRADING:
            for (WaveFeatureBench.TradePair pair : this.tradePairs) {
               if (pair.timer > 0) {
                  pair.timer--;
               } else {
                  switch (pair.phase) {
                     case 0:
                        TradeService.receive(pair.a, TradePayloads.ActionPayload.request(TradePayloads.Action.REQUEST, pair.b.getUUID()));
                        TradeService.receive(pair.b, TradePayloads.ActionPayload.request(TradePayloads.Action.ACCEPT_REQUEST, pair.a.getUUID()));
                        TradePayloads.TradeView vax = TradeService.view(pair.a).trade().orElse(null);
                        TradePayloads.TradeView vbx = TradeService.view(pair.b).trade().orElse(null);
                        if (vax != null && vbx != null) {
                           List<RoadTrinkets.Owned> ta = RoadTrinkets.of(pair.a).pieces();
                           List<RoadTrinkets.Owned> tb = RoadTrinkets.of(pair.b).pieces();
                           if (!ta.isEmpty()) {
                              TradeService.receive(pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, vax, ta.getFirst().id(), 0L));
                           }

                           vax = TradeService.view(pair.a).trade().orElse(vax);
                           FarmBasket ba = (FarmBasket)pair.a.getData(CloverAttachments.FARM_BASKET);
                           if (!ba.slots().isEmpty()) {
                              TradeService.receive(
                                 pair.a, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, vax, ba.slots().getFirst().item(), 1L)
                              );
                           }

                           vbx = TradeService.view(pair.b).trade().orElse(vbx);
                           if (!tb.isEmpty()) {
                              TradeService.receive(pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.ADD_TRINKET, vbx, tb.getFirst().id(), 0L));
                           }

                           vbx = TradeService.view(pair.b).trade().orElse(vbx);
                           FarmBasket bb = (FarmBasket)pair.b.getData(CloverAttachments.FARM_BASKET);
                           if (!bb.slots().isEmpty()) {
                              TradeService.receive(
                                 pair.b, TradePayloads.ActionPayload.trade(TradePayloads.Action.SET_FOOD, vbx, bb.slots().getFirst().item(), 1L)
                              );
                           }

                           pair.phase = 1;
                           pair.timer = 64;
                           this.stageActions++;
                        } else {
                           pair.timer = 15;
                        }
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
                        } else {
                           pair.phase = 0;
                           pair.timer = 10;
                        }
                        break;
                     case 2:
                        if (TradeService.view(pair.a).trade().isEmpty() && TradeService.view(pair.b).trade().isEmpty()) {
                           this.stageCompletedTrades++;
                           pair.phase = 0;
                           pair.timer = 25;
                        } else {
                           pair.timer = 3;
                        }
                        break;
                     default:
                        pair.phase = 0;
                  }
               }
            }
            break;
         case OUTFIT_SHOP:
            if (this.shopOffers.isEmpty()) {
               return;
            }

            for (int i = 0; i < 60; i++) {
               if ((this.age + i) % 12 == 0) {
                  ServerPlayer p = this.actors.get(i).player;
                  IPayloadContext ctx = payloadContext(p);
                  if ((this.age + i) / 12 % 2 == 0) {
                     ShopService.request(new ShopPayloads.Request(), ctx);
                     this.stageShopRequests++;
                  } else {
                     OutfitShop.Item offer = this.shopOffers.get((this.age + i) / 24 % this.shopOffers.size());
                     ShopService.buy(new ShopPayloads.Buy(offer.id(), offer.price()), ctx);
                     this.stageShopBuys++;
                  }

                  this.stageActions++;
               }
            }
            break;
         case BOSS_ENCOUNTERS:
            for (int g = 0; g < this.stageMobs.size(); g++) {
               Mob boss = this.stageMobs.get(g);
               if (boss.isAlive()) {
                  for (int m = 0; m < 3; m++) {
                     ServerPlayer p = this.actors.get(g * 3 + m).player;
                     if (p.getHealth() < p.getMaxHealth()) {
                        p.setHealth(p.getMaxHealth());
                     }
                  }

                  if ((this.age + g) % 10 == 0) {
                     ServerPlayer hitter = this.actors.get(g * 3 + this.age / 10 % 3).player;
                     boss.setHealth(boss.getMaxHealth());
                     if (hitter.distanceToSqr(boss) <= 36.0 && Combat.strike(hitter, boss, TAP)) {
                        this.stageBossHits++;
                        this.stageActions++;
                     }
                  }
               }
            }
      }
   }

   private void leaveStage(WaveFeatureBench.Stage stage) {
      for (Mob mob : this.stageMobs) {
         if (!mob.isRemoved()) {
            mob.discard();
         }
      }

      this.stageMobs.clear();
      if (stage == WaveFeatureBench.Stage.WORLD_EVENTS) {
         WorldEventPerfBridge.clear();
      }

      if (stage == WaveFeatureBench.Stage.TRADING) {
         for (WaveFeatureBench.TradePair pair : this.tradePairs) {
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
         for (int g = 0; g < 20; g++) {
            FightLoadParties.form(this.actors.get(g * 3).player, this.actors.get(g * 3 + 1).player, this.actors.get(g * 3 + 2).player);
         }

         this.partiesFormed = true;
      }
   }

   private void resetStageCounters() {
      this.resetMeasureCounters();
      this.stageEventVolunteers = 0;
   }

   private void resetMeasureCounters() {
      this.stageActions = 0;
      this.stageCompletedTrades = 0;
      this.stageShopRequests = 0;
      this.stageShopBuys = 0;
      this.stageBossHits = 0;
   }

   private void recordStage(WaveFeatureBench.Stage stage) {
      long[] sorted = Arrays.copyOf(this.times, WINDOW);
      Arrays.sort(sorted);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("stage", stage.name);
      row.put("players", this.actors.size());
      row.put("ticks", WINDOW);
      row.put("avgMs", Arrays.stream(sorted).average().orElseThrow() / 1000000.0);
      row.put("p95Ms", sorted[(int)Math.ceil(sorted.length * 0.95) - 1] / 1000000.0);
      row.put("p99Ms", sorted[(int)Math.ceil(sorted.length * 0.99) - 1] / 1000000.0);
      row.put("maxMs", sorted[sorted.length - 1] / 1000000.0);
      row.put("over50", Arrays.stream(sorted).filter(n -> n > 50000000L).count());
      row.put("outboundTcpBytesReceived", this.totalBytes() - this.bytesAtStart);
      row.put("stageActions", this.stageActions);
      if (stage == WaveFeatureBench.Stage.TRADING) {
         row.put("completedTrades", this.stageCompletedTrades);
      }

      if (stage == WaveFeatureBench.Stage.OUTFIT_SHOP) {
         row.put("shopRequests", this.stageShopRequests);
         row.put("shopBuys", this.stageShopBuys);
         row.put("activeOffers", this.shopOffers.size());
      }

      if (stage == WaveFeatureBench.Stage.BOSS_ENCOUNTERS) {
         row.put("bossHits", this.stageBossHits);
         row.put("bossCount", this.stageMobs.size());
         row.put("finalBossStatus", "Measured the September quest examiner (hage_trial_knight), chain_bandit and hage_stronghold_boss");
      }

      if (stage == WaveFeatureBench.Stage.WORLD_EVENTS) {
         row.put("eventVolunteers", this.stageEventVolunteers);
      }

      this.stageReports.add(row);
      BlockClover.LOGGER.info("Wave feature bench stage {}", row);
   }

   private List<Vec3> findLanes(int x0, int hintY, int z0) {
      List<Vec3> out = new ArrayList<>();

      for (int x = x0 - 44; x <= x0 + 44 && out.size() < 40; x += 4) {
         for (int z = z0 - 44; z <= z0 + 44 && out.size() < 40; z += 6) {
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
         throw new IllegalStateException("No lanes at " + x0 + "," + z0);
      } else {
         return out;
      }
   }

   private void join(WaveFeatureBench.Actor a) throws Exception {
      MinecraftServer server = this.hage.getServer();
      GameProfile profile = new GameProfile(new UUID(6287401410250493507L, a.index + 1L), "WaveBench" + a.index);
      ClientInformation info = ClientInformation.createDefault();
      var p = new ServerPlayer(server, this.hage, profile, info) {
         {
            Objects.requireNonNull(WaveFeatureBench.this);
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
      CloverStats.setLevel(p, 6);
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
      long sum = 0L;

      for (WaveFeatureBench.Actor a : this.actors) {
         sum += a.link.receivedBytes();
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
      BlockClover.LOGGER.error("Wave feature bench failed", error);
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

      for (WaveFeatureBench.Actor a : this.actors) {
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
      this.phase = WaveFeatureBench.Phase.DONE;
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
         BlockClover.LOGGER.error("Wave feature report could not be saved", var4);
      }

      server.halt(false);
   }

   private static final class Actor {
      final int index;
      final Vec3 home;
      ServerPlayer player;
      LoadClientConnection link;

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
      BASELINE("baseline_200p", 80),
      PERSONAL_FIGHTS("personal_fights_200p", 80),
      WORLD_EVENTS("world_events_200p", 150),
      TRADING("trading_200p", 80),
      OUTFIT_SHOP("outfit_shop_200p", 80),
      BOSS_ENCOUNTERS("boss_encounters_200p", 80);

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
