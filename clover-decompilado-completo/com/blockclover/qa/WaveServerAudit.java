package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.ShopPerfBridge;
import com.blockclover.economy.Wallet;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightWireAudit;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.WorldEventRewardAudit;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.party.Parties;
import com.blockclover.performance.PerfTraffic;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.scaling.PartyLevelRules;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTreeRules;
import com.blockclover.skill.SkillTrees;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatusLabelRules;
import com.blockclover.stats.StatusLabels;
import com.blockclover.trade.TradePayloads;
import com.blockclover.trade.TradeService;
import com.blockclover.worldevent.WorldEventPerfBridge;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class WaveServerAudit {
   private static final List<String> ROLES = List.of("A", "B", "C");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Type MAP_TYPE = (new TypeToken<Map<String, Object>>() {}).getType();
   private static final int COST_TICKS = 200;
   private static final String TCP_PROBE = "blockclover_wave_tcp";
   private static final RoadTrinkets.Owned T_A1 = new RoadTrinkets.Owned("wave_a_ember", "ember_band", "rare", false, "wave_qa");
   private static final RoadTrinkets.Owned T_A2 = new RoadTrinkets.Owned("wave_a_quartz", "quartz_ring", "uncommon", false, "wave_qa");
   private static final RoadTrinkets.Owned T_B1 = new RoadTrinkets.Owned("wave_b_iron", "iron_hearth_ring", "rare", false, "wave_qa");
   private static final RoadTrinkets.Owned T_B2 = new RoadTrinkets.Owned("wave_b_clover", "commoners_lucky_clover", "common", false, "wave_qa");
   private static final RoadTrinkets.Owned T_C1 = new RoadTrinkets.Owned("wave_c_gale", "gale_waystone_ring", "uncommon", false, "wave_qa");
   private static Path coordDir;
   private static boolean requireSolas;
   private static boolean skipVolatile;
   private static boolean secondBoot;
   private static MinecraftServer server;
   private static final List<WaveServerAudit.Step> STEPS = new ArrayList<>();
   private static final Map<String, Object> CHECKS = new LinkedHashMap<>();
   private static final Map<String, String> CHECK_AREAS = new LinkedHashMap<>();
   private static final Map<String, Object> METRICS = new LinkedHashMap<>();
   private static final Map<String, UUID> IDS = new LinkedHashMap<>();
   private static final Set<String> STEP_SENT = new HashSet<>();
   private static int at = -1;
   private static int since;
   private static boolean finished;
   private static String lastDiag = "";
   private static String offlineRel = "";
   private static String offlineShaPre = "";
   private static List<ChunkPos> fixtureChunks = List.of();
   private static boolean dec9UpgradeObserved;
   private static volatile boolean samplingCost;
   private static long tickStartNs;
   private static final long[] costNanos = new long[200];
   private static int costSamples;
   private static final LongAdder tcpOutboundBytes = new LongAdder();
   private static Map<String, Object> idleCost = new LinkedHashMap<>();
   private static Map<String, Object> busyCost = new LinkedHashMap<>();
   private static Mob partyBoss;
   private static Mob soloBoss;
   private static Vec3 lanePos;
   private static PlayerStats savedStatsB;
   private static int expectedSyncLevel;
   private static Map<String, Integer> tradeBaseline = new TreeMap<>();
   private static int idBeforeDisconnect;
   private static String boughtOutfitId = "";
   private static int boughtOutfitPrice;
   private static long expectedWalletAfterBuy;
   private static Mob cosmeticsBoss;
   private static Vec3 cosmeticsArenaPos;
   private static ServerPlayer p3PlayerBeforeDeath;
   private static boolean p3RaceColorsTested;
   private static String p3WitchRaceMark = "";
   private static Mob p4PersonalBoss;
   private static Vec3 eventCenter;
   private static final long EVENT_OCC_1 = 910001L;
   private static final long EVENT_OCC_2 = 910002L;
   private static final long EVENT_OCC_RETRACK = 910003L;
   private static boolean p4BContributed;
   private static boolean p4CContributed;
   private static UUID p4RetrackBossUuid;
   private static Vec3 p4RetrackBossPos;
   private static boolean p4RetrackLeft;
   private static boolean p4RetrackSameInstance;
   private static Mob p5Boar;
   private static int p5ExpectedSync;
   private static int p5ExpectedTrainUnspent;
   private static int p5ExpectedSkillBudget;
   private static List<String> p5PickedNodes = List.of();
   private static String p5SavedRace = "";
   private static String p5SavedCls = "";
   private static String p5RefundBook = "";
   private static String p5RetiredNode = "";
   private static int p5RefundNoticesBefore;
   private static Map<String, Object> restartState = new LinkedHashMap<>();
   private static Mob p8Knight;
   private static boolean p8Phase2Hit;
   private static boolean p8Phase3Hit;
   private static boolean p8BContributed;
   private static boolean p8CContributed;

   private WaveServerAudit() {
   }

   public static void register() {
      coordDir = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
      requireSolas = !"false".equalsIgnoreCase(System.getenv("CLOVER_QA_WAVE_REQUIRE_SOLAS"));
      skipVolatile = Boolean.parseBoolean(System.getenv("CLOVER_QA_WAVE_SKIP_VOLATILE"));
      secondBoot = Files.exists(coordDir.resolve("restart.json"));
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, server);
         server.overworld().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
         ServerLevel hage = hage();
         if (hage != null) {
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
         }

         loadManifest();
         if (secondBoot) {
            loadRestartState();
         }

         buildSteps(secondBoot);
         writeSignal(secondBoot ? "ready2" : "ready", "ok");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Pre.class, e -> {
         if (samplingCost) {
            tickStartNs = System.nanoTime();
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, e -> {
         if (samplingCost && costSamples < 200) {
            costNanos[costSamples++] = System.nanoTime() - tickStartNs;
         }

         if (!finished && server != null) {
            tick();
         }
      });
   }

   private static void tick() {
      if (at < 0) {
         at = 0;
         begin();
      }

      WaveServerAudit.Step s = STEPS.get(at);
      since++;

      boolean ok;
      try {
         ok = since >= s.min && s.ok.getAsBoolean();
      } catch (Exception var4) {
         BlockClover.LOGGER.error("Wave QA step '{}' threw exception at tick {}", new Object[]{s.name, since, var4});
         CHECKS.put(s.name, "FAIL exception: " + var4);
         CHECK_AREAS.put(s.name, s.area);
         finishFinal(false);
         return;
      }

      if (ok || since >= s.max) {
         String extra = lastDiag.isEmpty() ? "" : " [" + lastDiag + "]";
         String result = ok ? "pass" : "FAIL timeout(" + since + "t)" + extra + " " + briefViews();
         CHECKS.put(s.name, result);
         CHECK_AREAS.put(s.name, s.area);
         BlockClover.LOGGER.info("Wave QA [{}] {}: {} ({} ticks)", new Object[]{s.area, s.name, result, since});
         if (ok || !s.name.contains("join") && !s.name.contains("reconnect")) {
            if (++at == STEPS.size()) {
               if (!secondBoot) {
                  haltForRestart();
               } else {
                  finishFinal(true);
               }
            } else if (!finished) {
               begin();
            }
         } else {
            finishFinal(false);
         }
      }
   }

   private static void begin() {
      since = 0;
      lastDiag = "";
      STEP_SENT.clear();
      WaveServerAudit.Step s = STEPS.get(at);

      try {
         s.act.run();
      } catch (Exception var2) {
         BlockClover.LOGGER.error("Wave QA step '{}' act() threw exception", s.name, var2);
         CHECKS.put(s.name, "FAIL act-exception: " + var2);
         CHECK_AREAS.put(s.name, s.area);
         finishFinal(false);
      }
   }

   private static void buildSteps(boolean second) {
      STEPS.clear();
      if (!second) {
         buildPhase0Dec9AndIdle();
         buildPhase1PartyPersonalScalingSync();
         buildPhase2TradeUnderPressure();
         buildPhase3CosmeticsAndGhostParity();
         buildPhase4WorldEventTradeStoryBusyCost();
         buildPhase5ResetsDuringSyncAndLeave();
         buildPhase6PrepareRestart();
      } else {
         buildPhase6PostRestartVerify();
         buildPhase7CostBudgetComparison();
         if (!skipVolatile) {
            buildPhase8VolatileFinalBossAndWitchRaid();
         }
      }
   }

   private static void buildPhase0Dec9AndIdle() {
      String area = "0_dec9_upgrade_and_idle";
      step(
         "p0_three_clients_join_dec9",
         area,
         40,
         42000,
         () -> ROLES.forEach(r -> cmd(r, "connect")),
         () -> {
            for (String r : ROLES) {
               ServerPlayer p = player(r);
               if (p == null || !bool(view(r), "connected")) {
                  return false;
               }

               IDS.put(r, p.getUUID());
            }

            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            if (!dec9UpgradeObserved) {
               PlayerStats aStats = CloverStats.stats(a);
               QuestState qState = QuestService.state(a);
               boolean visitedTower = qState != null && Boolean.TRUE.equals(qState.visited.get("tower_doors"));
               boolean upgradedOk = CloverSkills.enabled()
                  && "human".equals(aStats.race())
                  && "royal".equals(aStats.cls())
                  && "royal".equals(StatusLabels.id(a))
                  && StoryClock.day(a) == 1
                  && Wallet.premium(a) == 0L
                  && Squads.squad(a).isEmpty()
                  && visitedTower;
               CHECKS.put(
                  "p0_dec9_player_and_config_upgrade",
                  upgradedOk
                     ? "pass"
                     : "FAIL skills="
                        + CloverSkills.enabled()
                        + " stats="
                        + aStats
                        + " label="
                        + StatusLabels.id(a)
                        + " day="
                        + StoryClock.day(a)
                        + " wallet="
                        + Wallet.premium(a)
                        + " tower="
                        + visitedTower
               );
               CHECK_AREAS.put("p0_dec9_player_and_config_upgrade", area);
               dec9UpgradeObserved = true;
            }

            for (ServerPlayer p : List.of(a, b, c)) {
               p.setGameMode(GameType.SURVIVAL);
               p.setHealth(p.getMaxHealth());
            }

            if (CloverStats.stats(b).race().isEmpty()) {
               CloverStats.setRace(b, "human", "noble");
            }

            if (CloverStats.stats(c).race().isEmpty()) {
               CloverStats.setRace(c, "human", "commoner");
            }

            return !CloverStats.stats(b).race().isEmpty() && !CloverStats.stats(c).race().isEmpty();
         }
      );
      step("p0_solas_shader_active_on_client_c", area, 10, 200, () -> {}, () -> {
         boolean cShader = bool(view("C"), "shaderPackInUse");
         boolean aPlain = !bool(view("A"), "shaderPackInUse");
         boolean bPlain = !bool(view("B"), "shaderPackInUse");
         METRICS.put("client_c_solas_active", cShader);
         return aPlain && bPlain && (!requireSolas || cShader);
      });
      step("p0_pipeline_health_plain_and_solas", area, 5, 240, () -> {}, () -> {
         Map<String, String> paths = new LinkedHashMap<>();
         boolean allOk = true;

         for (String r : ROLES) {
            Map<String, Object> v = view(r);
            boolean checked = bool(v, "pipelineChecked");
            boolean healthy = bool(v, "pipelineHealthy");
            paths.put(r, str(v, "pipelineBarPath"));
            if (!checked || !healthy) {
               allOk = false;
            }
         }

         lastDiag = "paths=" + paths;
         if (allOk) {
            METRICS.put("pipeline_bar_paths", paths);
         }

         return allOk;
      });
      step(
         "p0_dec9_hage_map_updates",
         area,
         20,
         1200,
         () -> {
            ServerLevel h = hage();

            for (ChunkPos cp : fixtureChunks) {
               h.setChunkForced(cp.x(), cp.z(), true);
               h.getChunk(cp.x(), cp.z());
            }

            Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
            placeAtPos(player("A"), meadow, -2.0, 0.0);
            placeAtPos(player("B"), meadow, 0.0, 0.0);
            placeAtPos(player("C"), meadow, 2.0, 0.0);
         },
         () -> {
            ServerLevel h = hage();
            CloverMapUpdates.Metrics m = CloverMapUpdates.metrics(h);
            if (m.pending() > 0) {
               return false;
            } else {
               for (ChunkPos cp : fixtureChunks) {
                  h.setChunkForced(cp.x(), cp.z(), false);
               }

               Path backupDir = server.getWorldPath(LevelResource.ROOT).resolve("blockclover-map-backups");
               boolean hasBackup = Files.isDirectory(backupDir) && hasAnyFile(backupDir);
               METRICS.put(
                  "dec9_map_updates",
                  Map.of(
                     "changed", m.changed(), "conflicts", m.conflicts(), "failed", m.failed(), "maxSliceUs", m.maxNanos() / 1000L, "backupPresent", hasBackup
                  )
               );
               return m.failed() == 0 && m.changed() > 0L && hasBackup;
            }
         }
      );
      step(
         "p0_dec9_tower_post_release28",
         area,
         10,
         600,
         () -> {
            ServerLevel h = hage();
            h.setChunkForced(11, -13, true);
            h.setChunkForced(12, -13, true);
            h.getChunk(11, -13);
            h.getChunk(12, -13);
         },
         () -> {
            ServerLevel h = hage();
            CloverMapUpdates.Metrics m = CloverMapUpdates.metrics(h);
            if (m.pending() > 0) {
               return false;
            } else {
               String postLo = blockId(h, 187, 107, -196);
               String postHi = blockId(h, 187, 108, -196);
               String lantern = blockId(h, 187, 109, -196);
               String gap = blockId(h, 188, 107, -196);
               String armW = blockId(h, 189, 107, -196);
               String seat1 = blockId(h, 190, 107, -196);
               String seat2 = blockId(h, 191, 107, -196);
               String armE = blockId(h, 192, 107, -196);
               h.setChunkForced(11, -13, false);
               h.setChunkForced(12, -13, false);
               boolean ok = m.failed() == 0
                  && "blockclover:tower_rubble_wall".equals(postLo)
                  && "blockclover:tower_rubble_wall".equals(postHi)
                  && "minecraft:lantern".equals(lantern)
                  && "minecraft:air".equals(gap)
                  && "minecraft:spruce_trapdoor".equals(armW)
                  && "minecraft:spruce_stairs".equals(seat1)
                  && "minecraft:spruce_stairs".equals(seat2)
                  && "minecraft:spruce_trapdoor".equals(armE);
               lastDiag = "post=" + postLo + "/" + postHi + "/" + lantern + " bench=" + gap + "," + armW + "," + seat1 + "," + seat2 + "," + armE;
               METRICS.put("tower_post_release28", Map.of("postLo", postLo, "lantern", lantern, "benchArmW", armW, "benchSeat1", seat1, "failed", m.failed()));
               return ok;
            }
         }
      );
      step("p0_cost_idle_window_200t", area, 205, 400, () -> {
         installTcpProbes();
         tcpOutboundBytes.reset();
         PerfTraffic.start(server);
         costSamples = 0;
         samplingCost = true;
      }, () -> {
         if (costSamples < 200) {
            return false;
         } else {
            samplingCost = false;
            long tcpBytes = tcpOutboundBytes.sum();
            Map<String, PerfTraffic.Traffic> traffic = PerfTraffic.stop();
            idleCost = summarizeCost("idle", costNanos, 200, traffic, tcpBytes, 3);
            METRICS.put("cost_idle", idleCost);
            return true;
         }
      });
   }

   private static void buildPhase1PartyPersonalScalingSync() {
      String area = "1_party_personal_scaling_sync";
      step("p1_party_form_ab_leave_c_solo", area, 10, 200, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         setupCombatKit(a, "asta", 8);
         setupCombatKit(b, "yuno", 40);
         setupCombatKit(c, "noelle", 8);
         savedStatsB = CloverStats.stats(b);
         cmd("A", "party INVITE " + b.getUUID());
      }, () -> list(view("B"), "partyIn").contains("WaveQaA"));
      step(
         "p1_b_accepts_party",
         area,
         10,
         200,
         () -> cmd("B", "party ACCEPT " + player("A").getUUID()),
         () -> Parties.together(player("A"), player("B"))
            && !Parties.together(player("A"), player("C"))
            && list(view("A"), "partyMembers").size() == 2
            && list(view("B"), "partyMembers").size() == 2
            && list(view("C"), "partyMembers").isEmpty()
      );
      step("p1_stage_same_boss_fight_nearby", area, 40, 500, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         PersonalFightServerAudit.stage(List.of(a, b, c), "prelude/m7", 2, "lane");
         CloverStats.setLevel(a, 8);
         CloverStats.setLevel(b, 40);
         CloverStats.setLevel(c, 8);
         savedStatsB = CloverStats.stats(b);
         partyBoss = null;
         soloBoss = null;
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         List<Mob> abFoes = new ArrayList<>();
         abFoes.addAll(Encounters.foes(a).stream().filter(m -> m.isAlive() && !m.isRemoved() && "chain_bandit".equals(Combat.kitOf(m))).toList());

         for (Mob m : Encounters.foes(b)) {
            if (m.isAlive() && !m.isRemoved() && "chain_bandit".equals(Combat.kitOf(m)) && !abFoes.contains(m)) {
               abFoes.add(m);
            }
         }

         List<Mob> cFoes = Encounters.foes(c).stream().filter(mx -> mx.isAlive() && !mx.isRemoved() && "chain_bandit".equals(Combat.kitOf(mx))).toList();
         if (!abFoes.isEmpty() && !cFoes.isEmpty()) {
            partyBoss = abFoes.getFirst();
            soloBoss = cFoes.getFirst();
            if (partyBoss == soloBoss) {
               return false;
            } else {
               partyBoss.setInvulnerable(true);
               soloBoss.setInvulnerable(true);
               Vec3 center = partyBoss.position();
               lanePos = center;
               PersonalFightServerAudit.place(a, center, 0);
               PersonalFightServerAudit.place(b, center, 1);
               PersonalFightServerAudit.place(c, center, 2);
               a.lookAt(Anchor.EYES, partyBoss.getEyePosition());
               b.lookAt(Anchor.EYES, partyBoss.getEyePosition());
               c.lookAt(Anchor.EYES, soloBoss.getEyePosition());
               return true;
            }
         } else {
            return false;
         }
      });
      step(
         "p1_visibility_ghosts_scaling_and_level_sync",
         area,
         30,
         360,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            FightWireAudit.begin();

            for (String r : ROLES) {
               cmd(r, "clear_head_obs");
               cmd(r, "camera FIRST_PERSON");
               cmd(r, "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
            }

            GhostLookPayload lookC = GhostLookPayload.of(c);
            GhostLookPayload lookA = GhostLookPayload.of(a);
            cmd("A", "check_ghost_look " + c.getId() + " " + lookC.look() + " " + lookC.raceScale());
            cmd("B", "check_ghost_look " + c.getId() + " " + lookC.look() + " " + lookC.raceScale());
            cmd("C", "check_ghost_look " + a.getId() + " " + lookA.look() + " " + lookA.raceScale());
            int content = PartyLevel.content(partyBoss);
            expectedSyncLevel = PartyLevelRules.effective(40, content, 8, 2);
            GroupScaling.contact(partyBoss, a);
            GroupScaling.contact(partyBoss, b);
            PartyLevel.engage(a, partyBoss);
            PartyLevel.engage(b, partyBoss);
            GroupScaling.contact(soloBoss, c);
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            PartyLevel.engage(a, partyBoss);
            PartyLevel.engage(b, partyBoss);
            GroupScaling.contact(partyBoss, a);
            GroupScaling.contact(partyBoss, b);
            GroupScaling.contact(soloBoss, c);
            GroupScaling.Scale pScale = GroupScaling.forNpc(partyBoss);
            GroupScaling.Scale sScale = GroupScaling.forNpc(soloBoss);
            List<ServerPlayer> pParts = GroupScaling.participants(partyBoss);
            List<ServerPlayer> sParts = GroupScaling.participants(soloBoss);
            boolean scalingOk = pParts.size() == 2
               && pParts.contains(a)
               && pParts.contains(b)
               && !pParts.contains(c)
               && Math.abs(pScale.health() - 1.75) < 0.02
               && Math.abs(pScale.damage() - 1.02) < 0.005
               && Math.abs(pScale.pace() - 1.035) < 0.005
               && sParts.size() == 1
               && sParts.contains(c)
               && Math.abs(sScale.health() - 1.0) < 0.01;
            int effB = PartyLevel.effective(b);
            Map<String, Object> vA = view("A");
            Map<String, Object> vB = view("B");
            Map<String, Object> vC = view("C");
            String expectedTag = "FIGHTING AS LEVEL " + expectedSyncLevel;
            boolean syncOk = expectedSyncLevel < 40
               && effB == expectedSyncLevel
               && intVal(vB, "fightingLevel") == expectedSyncLevel
               && expectedTag.equals(str(vB, "fightingTagText"))
               && b.getAttribute(Attributes.MAX_HEALTH).getModifier(BlockClover.id("party_level")) != null
               && savedStatsB.equals(CloverStats.stats(b));
            boolean enemyIso = intList(vA, "trackedEntityIds").contains(partyBoss.getId())
               && !intList(vA, "trackedEntityIds").contains(soloBoss.getId())
               && intList(vB, "trackedEntityIds").contains(partyBoss.getId())
               && !intList(vB, "trackedEntityIds").contains(soloBoss.getId())
               && intList(vC, "trackedEntityIds").contains(soloBoss.getId())
               && !intList(vC, "trackedEntityIds").contains(partyBoss.getId());
            boolean ghostsOk = !intList(vA, "trackedEntityIds").contains(c.getId())
               && intList(vA, "ghostIds").contains(c.getId())
               && bool(vA, "ghostLookMatch")
               && !intList(vC, "trackedEntityIds").contains(a.getId())
               && !intList(vC, "trackedEntityIds").contains(b.getId())
               && intList(vC, "ghostIds").contains(a.getId())
               && intList(vC, "ghostIds").contains(b.getId())
               && bool(vC, "ghostLookMatch")
               && bool(vC, "hasArena")
               && bool(vC, "drewGhostAndBarrier")
               && intList(vA, "ghostNameTagsRendered").isEmpty()
               && intList(vB, "ghostNameTagsRendered").isEmpty()
               && intList(vC, "ghostNameTagsRendered").isEmpty();
            boolean framesOk = intVal(vA, "partyFramesBottom") == 0
               && intVal(vB, "partyFramesBottom") == 0
               && bool(vB, "partyFramesHasRect")
               && intVal(vB, "partyFramesCount") == 1;
            boolean noGhostPlates = !intList(vC, "shownPlayerPlateIds").contains(a.getId())
               && !intList(vC, "shownPlayerPlateIds").contains(b.getId())
               && !intList(vA, "shownPlayerPlateIds").contains(c.getId());
            boolean noOutsiderBars = !intList(vC, "shownEnemyBarIds").contains(partyBoss.getId())
               && !intList(vA, "shownEnemyBarIds").contains(soloBoss.getId())
               && !intList(vB, "shownEnemyBarIds").contains(soloBoss.getId());
            lastDiag = String.format(
               Locale.ROOT,
               "scale=%s(p=%.2f/%.3f/%.3f n=%d, s=%.2f n=%d) sync=%s(eff=%d exp=%d) iso=%s gh=%s(cLook=%s cBar=%s) pf=%s gp=%s eb=%s",
               scalingOk,
               pScale.health(),
               pScale.damage(),
               pScale.pace(),
               pParts.size(),
               sScale.health(),
               sParts.size(),
               syncOk,
               effB,
               expectedSyncLevel,
               enemyIso,
               ghostsOk,
               bool(vC, "ghostLookMatch"),
               bool(vC, "drewGhostAndBarrier"),
               framesOk,
               noGhostPlates,
               noOutsiderBars
            );
            if (scalingOk && syncOk && enemyIso && ghostsOk && framesOk && noGhostPlates && noOutsiderBars) {
               partyBoss.setInvulnerable(false);
               boolean outsiderRejected = !Combat.strike(c, partyBoss, Strike.hand(8.0, 1, 0.0));
               boolean teammateHit = Combat.strike(b, partyBoss, Strike.hand(4.0, 1, 0.0));
               partyBoss.setInvulnerable(true);
               long leakAdd = FightWireAudit.count(a, "add_entity", soloBoss.getId(), true)
                  + FightWireAudit.count(b, "add_entity", soloBoss.getId(), true)
                  + FightWireAudit.count(c, "add_entity", partyBoss.getId(), true);
               long leakTell = FightWireAudit.count(a, "tell", soloBoss.getId(), true) + FightWireAudit.count(c, "tell", partyBoss.getId(), true);
               FightWireAudit.end();
               METRICS.put(
                  "phase1_scaling",
                  Map.of(
                     "partyHealthScale",
                     pScale.health(),
                     "partyDamageScale",
                     pScale.damage(),
                     "partyPaceScale",
                     pScale.pace(),
                     "soloHealthScale",
                     sScale.health(),
                     "mentorActualLevel",
                     40,
                     "mentorSyncedLevel",
                     effB,
                     "fightingTag",
                     str(vB, "fightingTagText"),
                     "wireLeakAdd",
                     leakAdd,
                     "wireLeakTell",
                     leakTell
                  )
               );
               return outsiderRejected && teammateHit && leakAdd == 0L && leakTell == 0L;
            } else {
               return false;
            }
         }
      );
      captureStep("A", area, "phase1_A_boss_ghost");
      captureStep("B", area, "phase1_B_sync_ribbon_hud");
      captureStep("C", area, "phase1_C_solas_boss_ghost");
   }

   private static void buildPhase2TradeUnderPressure() {
      String area = "2_trade_under_pressure";
      step("p2_seed_holdings_and_boss_arena_refusal", area, 15, 160, () -> {
         if (soloBoss != null && !soloBoss.isRemoved()) {
            soloBoss.discard();
         }

         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
         placeAtPos(b, meadow, -2.0, 0.0);
         placeAtPos(c, meadow, 2.0, 0.0);
         seedHoldings(a, List.of(T_A1, T_A2), List.of("stewed_tatoes", "stewed_tatoes"));
         seedHoldings(b, List.of(T_B1, T_B2), List.of("hearth_flatbread", "hearth_flatbread"));
         seedHoldings(c, List.of(T_C1), List.of("moguro_juice", "moguro_juice"));
         tradeBaseline = totalAll();
         ROLES.forEach(r -> cmd(r, "trade_dismiss"));
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         a.setHealth(a.getMaxHealth());
         if (!FightGroups.inPrivateArena(b) && !FightGroups.inPrivateArena(c)) {
            clearCombat(b);
            clearCombat(c);
            boolean aInArena = FightGroups.inPrivateArena(a);
            String refBA = TradeService.requestRefusal(b, a.getUUID());
            String refAB = TradeService.requestRefusal(a, b.getUUID());
            String refBC = TradeService.requestRefusal(b, c.getUUID());
            lastDiag = "aInArena=" + aInArena + " refBA=" + refBA + " refAB=" + refAB + " refBC=" + refBC;
            return aInArena && refBA != null && "you_combat".equals(refAB) && refBC == null && totalAll().equals(tradeBaseline);
         } else {
            return false;
         }
      });
      step("p2a_bc_trade_completes_while_a_in_boss_arena", area, 10, 260, () -> cmd("B", "trade_req REQUEST " + player("C").getUUID()), () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         a.setHealth(a.getMaxHealth());
         if (TradeService.view(b).trade().isEmpty()) {
            if (TradeService.view(c).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(b.getUUID()))) {
               cmdOnce("p2a_accept_req", "C", "trade_req ACCEPT_REQUEST " + b.getUUID());
            }

            lastDiag = "refBC=" + TradeService.requestRefusal(b, c.getUUID()) + " cReqs=" + TradeService.view(c).requests().size();
            return false;
         } else {
            return bool(view("B"), "tradeActive") && bool(view("C"), "tradeActive");
         }
      });
      step("p2a_bc_offer_and_yule_refused", area, 10, 260, () -> {}, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         a.setHealth(a.getMaxHealth());
         Optional<TradePayloads.TradeView> tbOpt = TradeService.view(b).trade();
         if (tbOpt.isEmpty()) {
            return false;
         } else {
            TradePayloads.TradeView tb = tbOpt.get();
            int ver = tb.version();
            if (tb.mine().trinkets().isEmpty()) {
               if (intVal(view("B"), "tradeVersion") == ver) {
                  cmdOnce("p2a_b_trink", "B", "trade_act ADD_TRINKET " + T_B1.id() + " 0");
               }

               return false;
            } else if (tb.mine().food().isEmpty()) {
               if (intVal(view("B"), "tradeVersion") == ver) {
                  cmdOnce("p2a_b_food", "B", "trade_act SET_FOOD hearth_flatbread 1");
               }

               return false;
            } else if (!STEP_SENT.contains("p2a_b_yule")) {
               if (intVal(view("B"), "tradeVersion") == ver) {
                  cmdOnce("p2a_b_yule", "B", "trade_act SET_YULE - 50");
               }

               return false;
            } else if (tb.theirs().trinkets().isEmpty()) {
               if (intVal(view("C"), "tradeVersion") == ver) {
                  cmdOnce("p2a_c_trink", "C", "trade_act ADD_TRINKET " + T_C1.id() + " 0");
               }

               return false;
            } else if (tb.theirs().food().isEmpty()) {
               if (intVal(view("C"), "tradeVersion") == ver) {
                  cmdOnce("p2a_c_food", "C", "trade_act SET_FOOD moguro_juice 1");
               }

               return false;
            } else {
               return tb.mine().yule() == 0L;
            }
         }
      });
      step(
         "p2a_bc_wait_cooldown_lock_and_accept",
         area,
         5,
         360,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            Optional<TradePayloads.TradeView> tbOpt = TradeService.view(b).trade();
            if (tbOpt.isPresent()) {
               TradePayloads.TradeView tb = tbOpt.get();
               int ver = tb.version();
               if (tb.cooldownTicks() > 0) {
                  return false;
               } else if (!tb.confirm()) {
                  if (!tb.mine().locked()) {
                     if (intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p2a_lock_b", "B", "trade_act LOCK - 0");
                     }
                  } else if (!tb.theirs().locked() && intVal(view("C"), "tradeVersion") == ver) {
                     cmdOnce("p2a_lock_c", "C", "trade_act LOCK - 0");
                  }

                  return false;
               } else {
                  if (!tb.mine().accepted()) {
                     if (intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p2a_acc_b", "B", "trade_act ACCEPT - 0");
                     }
                  } else if (!tb.theirs().accepted() && intVal(view("C"), "tradeVersion") == ver) {
                     cmdOnce("p2a_acc_c", "C", "trade_act ACCEPT - 0");
                  }

                  return false;
               }
            } else {
               return !TradeService.hasPendingCommits()
                  && "[]".equals(journal())
                  && FightGroups.inPrivateArena(a)
                  && RoadTrinkets.of(b).piece(T_C1.id()) != null
                  && RoadTrinkets.of(c).piece(T_B1.id()) != null
                  && totalAll().equals(tradeBaseline);
            }
         }
      );
      step("p2b_interrupt_by_combat", area, 10, 460, () -> {
         if (partyBoss != null && !partyBoss.isRemoved()) {
            partyBoss.discard();
         }

         for (String r : ROLES) {
            ServerPlayer p = player(r);
            if (p != null) {
               QuestService.state(p).quests.remove("prelude/m7");
               QuestService.saveSiteState(p);
            }
         }

         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (TradeService.view(b).trade().isPresent()) {
            cmd("B", "trade_act CANCEL - 0");
         }

         Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
         placeAtPos(a, meadow, -2.0, 0.0);
         placeAtPos(b, meadow, 2.0, 0.0);
         ROLES.forEach(rx -> cmd(rx, "trade_dismiss"));
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (FightGroups.inPrivateArena(a)) {
            return false;
         } else {
            Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
            if (!taOpt.isEmpty()) {
               TradePayloads.TradeView ta = taOpt.get();
               if (ta.mine().trinkets().isEmpty()) {
                  if (intVal(view("A"), "tradeVersion") == ta.version()) {
                     cmdOnce("p2b_add_a", "A", "trade_act ADD_TRINKET " + T_A1.id() + " 0");
                  }

                  return false;
               } else {
                  CloverStats.recordCombat(a);
                  return false;
               }
            } else if ("cancel".equals(str(view("A"), "tradeOutcomeKind")) && "combat".equals(str(view("A"), "tradeOutcomeReason"))) {
               return !TradeService.hasPendingCommits() && "[]".equals(journal()) && totalAll().equals(tradeBaseline);
            } else {
               clearCombat(a);
               clearCombat(b);
               if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                  cmdOnce("p2b_accept", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
               } else if (TradeService.requestRefusal(a, b.getUUID()) == null) {
                  cmdOnce("p2b_req", "A", "trade_req REQUEST " + b.getUUID());
               }

               return false;
            }
         }
      });
      step(
         "p2c_interrupt_by_death",
         area,
         10,
         320,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            clearCombat(a);
            clearCombat(b);
            ROLES.forEach(r -> cmd(r, "trade_dismiss"));
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
            if (!taOpt.isEmpty()) {
               TradePayloads.TradeView ta = taOpt.get();
               if (ta.mine().trinkets().isEmpty()) {
                  if (intVal(view("A"), "tradeVersion") == ta.version()) {
                     cmdOnce("p2c_add_a", "A", "trade_act ADD_TRINKET " + T_A1.id() + " 0");
                  }

                  return false;
               } else {
                  if (a.isAlive() && STEP_SENT.add("p2c_kill_a")) {
                     a.hurtServer(hage(), hage().damageSources().genericKill(), Float.MAX_VALUE);
                  }

                  return false;
               }
            } else if ("cancel".equals(str(view("B"), "tradeOutcomeKind"))
               && "death".equals(str(view("B"), "tradeOutcomeReason"))
               && a.isAlive()
               && bool(view("A"), "alive")) {
               return !TradeService.hasPendingCommits() && "[]".equals(journal()) && totalAll().equals(tradeBaseline);
            } else {
               if (a.isAlive()) {
                  if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                     cmdOnce("p2c_accept", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
                  } else if (TradeService.view(a).askWaitTicks() == 0 && TradeService.requestRefusal(a, b.getUUID()) == null) {
                     cmdOnce("p2c_req", "A", "trade_req REQUEST " + b.getUUID());
                  }
               }

               return false;
            }
         }
      );
      step("p2d_interrupt_by_party_kick", area, 10, 360, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
         placeAtPos(a, meadow, -25.0, 0.0);
         placeAtPos(b, meadow, 25.0, 0.0);
         clearCombat(a);
         clearCombat(b);
         ROLES.forEach(r -> cmd(r, "trade_dismiss"));
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
         if (!taOpt.isEmpty()) {
            TradePayloads.TradeView ta = taOpt.get();
            if (ta.mine().trinkets().isEmpty()) {
               if (intVal(view("A"), "tradeVersion") == ta.version()) {
                  cmdOnce("p2d_add_a", "A", "trade_act ADD_TRINKET " + T_A1.id() + " 0");
               }

               return false;
            } else {
               if (Parties.together(a, b)) {
                  cmdOnce("p2d_kick_b", "A", "party KICK " + b.getUUID());
               }

               return false;
            }
         } else if (!Parties.together(a, b) && "cancel".equals(str(view("A"), "tradeOutcomeKind")) && "range".equals(str(view("A"), "tradeOutcomeReason"))) {
            return !TradeService.hasPendingCommits() && "[]".equals(journal()) && totalAll().equals(tradeBaseline);
         } else {
            if (Parties.together(a, b)) {
               if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                  cmdOnce("p2d_accept", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
               } else if (TradeService.view(a).askWaitTicks() == 0 && TradeService.requestRefusal(a, b.getUUID()) == null) {
                  cmdOnce("p2d_req", "A", "trade_req REQUEST " + b.getUUID());
               }
            }

            return false;
         }
      });
      step(
         "p2e_interrupt_by_disconnect_pre_accept",
         area,
         10,
         420,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
            placeAtPos(a, meadow, -2.0, 0.0);
            placeAtPos(b, meadow, 2.0, 0.0);
            clearCombat(a);
            clearCombat(b);
            idBeforeDisconnect = b.getId();
            ROLES.forEach(r -> cmd(r, "trade_dismiss"));
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            if (b == null) {
               if ("cancel".equals(str(view("A"), "tradeOutcomeKind")) && "disconnect".equals(str(view("A"), "tradeOutcomeReason"))) {
                  cmdOnce("p2e_reconn_b", "B", "connect");
               }

               return false;
            } else if (b.getId() != idBeforeDisconnect
               && bool(view("B"), "connected")
               && "cancel".equals(str(view("A"), "tradeOutcomeKind"))
               && "disconnect".equals(str(view("A"), "tradeOutcomeReason"))) {
               return !TradeService.hasPendingCommits() && "[]".equals(journal()) && totalAll().equals(tradeBaseline);
            } else {
               Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
               if (taOpt.isEmpty()) {
                  if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                     cmdOnce("p2e_accept", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
                  } else if (TradeService.view(a).askWaitTicks() == 0 && TradeService.requestRefusal(a, b.getUUID()) == null) {
                     cmdOnce("p2e_req", "A", "trade_req REQUEST " + b.getUUID());
                  }

                  return false;
               } else {
                  TradePayloads.TradeView ta = taOpt.get();
                  if (ta.mine().trinkets().isEmpty()) {
                     if (intVal(view("A"), "tradeVersion") == ta.version()) {
                        cmdOnce("p2e_add_a", "A", "trade_act ADD_TRINKET " + T_A1.id() + " 0");
                     }

                     return false;
                  } else {
                     cmdOnce("p2e_disc_b", "B", "disconnect");
                     return false;
                  }
               }
            }
         }
      );
      step(
         "p2f_interrupt_by_disconnect_post_accept",
         area,
         5,
         560,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            clearCombat(a);
            clearCombat(b);
            idBeforeDisconnect = b.getId();
            ROLES.forEach(r -> cmd(r, "trade_dismiss"));
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            if (b == null) {
               if (!TradeService.hasPendingCommits()) {
                  cmdOnce("p2f_reconn_b", "B", "connect");
               }

               return false;
            } else if (b.getId() != idBeforeDisconnect
               && bool(view("B"), "connected")
               && TradeService.view(a).trade().isEmpty()
               && !TradeService.hasPendingCommits()
               && "[]".equals(journal())) {
               METRICS.put("p2f_post_accept_disconnect_outcome", str(view("A"), "tradeOutcomeKind") + ":" + str(view("A"), "tradeOutcomeReason"));
               return totalAll().equals(tradeBaseline);
            } else {
               Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
               if (taOpt.isEmpty()) {
                  if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                     cmdOnce("p2f_accept", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
                  } else if (TradeService.view(a).askWaitTicks() == 0 && TradeService.requestRefusal(a, b.getUUID()) == null) {
                     cmdOnce("p2f_req", "A", "trade_req REQUEST " + b.getUUID());
                  }

                  lastDiag = "askWait=" + TradeService.view(a).askWaitTicks() + " refAB=" + TradeService.requestRefusal(a, b.getUUID());
                  return false;
               } else {
                  TradePayloads.TradeView ta = taOpt.get();
                  int ver = ta.version();
                  if (ta.mine().trinkets().isEmpty()) {
                     if (intVal(view("A"), "tradeVersion") == ver) {
                        cmdOnce("p2f_add_a", "A", "trade_act ADD_TRINKET " + T_A1.id() + " 0");
                     }

                     return false;
                  } else if (ta.theirs().trinkets().isEmpty()) {
                     if (intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p2f_add_b", "B", "trade_act ADD_TRINKET " + T_B2.id() + " 0");
                     }

                     return false;
                  } else if (ta.cooldownTicks() > 0) {
                     return false;
                  } else if (!ta.confirm()) {
                     if (!ta.mine().locked()) {
                        if (intVal(view("A"), "tradeVersion") == ver) {
                           cmdOnce("p2f_lock_a", "A", "trade_act LOCK - 0");
                        }
                     } else if (!ta.theirs().locked() && intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p2f_lock_b", "B", "trade_act LOCK - 0");
                     }

                     return false;
                  } else if (!ta.mine().accepted()) {
                     if (intVal(view("A"), "tradeVersion") == ver) {
                        cmdOnce("p2f_acc_a", "A", "trade_act ACCEPT - 0");
                     }

                     return false;
                  } else {
                     if (!ta.theirs().accepted() && intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p2f_acc_disc_b", "B", "trade_accept_and_disconnect");
                     }

                     return false;
                  }
               }
            }
         }
      );
   }

   private static void buildPhase3CosmeticsAndGhostParity() {
      String area = "3_cosmetics_squad_label_ghost";
      step(
         "p3_buy_shop_outfit_and_set_squad",
         area,
         10,
         320,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
            placeAtPos(a, meadow, 0.0, 0.0);
            placeAtPos(b, meadow, -3.0, 0.0);
            placeAtPos(c, meadow, 3.0, 0.0);
            b.lookAt(Anchor.EYES, a.getEyePosition());
            c.lookAt(Anchor.EYES, a.getEyePosition());
            clearCombat(a);
            clearCombat(b);
            clearCombat(c);
            Wallet.grantPremium(server, a.getUUID(), 2000L, "qa", "wave-cosmetics-grant-1");
            List<OutfitShop.Item> offers = ShopPerfBridge.activeOffers(server);
            boughtOutfitId = offers.getFirst().id();
            boughtOutfitPrice = offers.getFirst().price();
            expectedWalletAfterBuy = 2000L - boughtOutfitPrice;
            cmd("A", "shop_req");
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            if (!Parties.together(a, b)) {
               if (list(view("B"), "partyIn").contains("WaveQaA")) {
                  cmdOnce("p3_accept_party", "B", "party ACCEPT " + a.getUUID());
               } else if (since % 25 == 1) {
                  cmd("A", "party INVITE " + b.getUUID());
               }
            }

            if (intVal(view("A"), "shopStateVersion") < 1) {
               return false;
            } else if (!Wallet.state(a).owned().contains(boughtOutfitId)) {
               cmdOnce("p3_buy", "A", "shop_buy " + boughtOutfitId + " " + boughtOutfitPrice);
               return false;
            } else {
               lastDiag = "party=" + Parties.together(a, b) + " wallet=" + Wallet.premium(a) + " answer=" + str(view("A"), "shopLastAnswer");
               return Parties.together(a, b)
                  && Wallet.premium(a) == expectedWalletAfterBuy
                  && Wallet.state(a).owned().contains(boughtOutfitId)
                  && str(view("A"), "shopLastAnswer").endsWith(":OK");
            }
         }
      );
      step(
         "p3_shop_outfit_suppresses_robe_squad_label_in_tab_chat_head",
         area,
         25,
         260,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            Squads.set(a, "black_bulls");
            Squads.setShowRobe(a, true);
            cmd("A", "equip_outfit " + boughtOutfitId);
            cmd("B", "clear_head_obs");
            cmd("C", "clear_head_obs");
            b.lookAt(Anchor.EYES, a.getEyePosition());
            c.lookAt(Anchor.EYES, a.getEyePosition());
            cmd("A", "chat WAVE_LABEL_CHAT_SHOP");
         },
         () -> {
            ServerPlayer a = player("A");
            String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
            return allClientsSeeCosmetics(a, boughtOutfitId, "none", "black_bulls", hex, true)
               && chatHasGlyph(view("B"), "WAVE_LABEL_CHAT_SHOP", hex)
               && chatHasGlyph(view("C"), "WAVE_LABEL_CHAT_SHOP", hex);
         }
      );
      step(
         "p3_free_outfit_shows_robe_and_ghost_look_parity",
         area,
         25,
         260,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            cmd("A", "equip_outfit commoner");
            cosmeticsArenaPos = a.position();
            cosmeticsBoss = FighterKits.spawnEncounter(
               hage(), "chain_bandit", 8, cosmeticsArenaPos.add(0.0, 0.0, 5.0), 0.0F, a.getUUID(), "boss", null, false, null
            );
            cosmeticsBoss.setInvulnerable(true);
            FightGroups.claimBoss(cosmeticsBoss, a);

            for (String r : ROLES) {
               cmd(r, "clear_head_obs");
               cmd(r, "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
            }

            b.lookAt(Anchor.EYES, a.getEyePosition());
            c.lookAt(Anchor.EYES, a.getEyePosition());
         },
         () -> {
            ServerPlayer a = player("A");
            if (!"commoner".equals(CloverAppearances.stored(a).get("outfit"))) {
               return false;
            } else {
               GhostLookPayload lookA = GhostLookPayload.of(a);
               cmdOnce("p3_ghost_look_" + lookA.look(), "C", "check_ghost_look " + a.getId() + " " + lookA.look() + " " + lookA.raceScale());
               String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
               boolean abSeeRobe = clientSeesCosmetics(view("A"), a, "commoner", "squad_black_bulls", "black_bulls", hex, false)
                  && clientSeesCosmetics(view("B"), a, "commoner", "squad_black_bulls", "black_bulls", hex, true);
               boolean cSeesGhost = !intList(view("C"), "trackedEntityIds").contains(a.getId())
                  && intList(view("C"), "ghostIds").contains(a.getId())
                  && bool(view("C"), "ghostLookMatch")
                  && intList(view("C"), "ghostNameTagsRendered").isEmpty()
                  && hex.equals(mapStr(view("C"), "tabGlyphs", "WaveQaA"));
               return abSeeRobe && cSeesGhost;
            }
         }
      );
      captureStep("B", area, "phase3_B_cosmetics_plain");
      captureStep("C", area, "phase3_C_solas_ghost_parity");
      step(
         "p3_parity_after_relog",
         area,
         25,
         420,
         () -> {
            idBeforeDisconnect = player("A").getId();
            cmd("A", "disconnect");
         },
         () -> {
            ServerPlayer a = player("A");
            if (a == null) {
               if (!bool(view("A"), "connected")) {
                  cmdOnce("p3_reconn_a", "A", "connect");
               }

               return false;
            } else if (a.getId() != idBeforeDisconnect && bool(view("A"), "connected")) {
               ServerPlayer b = player("B");
               ServerPlayer c = player("C");
               b.lookAt(Anchor.EYES, a.getEyePosition());
               c.lookAt(Anchor.EYES, a.getEyePosition());
               cmdOnce("p3_relog_watch", "C", "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
               GhostLookPayload lookA = GhostLookPayload.of(a);
               cmdOnce("p3_relog_look", "C", "check_ghost_look " + a.getId() + " " + lookA.look() + " " + lookA.raceScale());
               String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
               return Wallet.premium(a) == expectedWalletAfterBuy
                  && Wallet.state(a).owned().contains(boughtOutfitId)
                  && clientSeesCosmetics(view("A"), a, "commoner", "squad_black_bulls", "black_bulls", hex, false)
                  && clientSeesCosmetics(view("B"), a, "commoner", "squad_black_bulls", "black_bulls", hex, true)
                  && intList(view("C"), "ghostIds").contains(a.getId())
                  && bool(view("C"), "ghostLookMatch");
            } else {
               return false;
            }
         }
      );
      step(
         "p3_parity_after_death",
         area,
         10,
         360,
         () -> p3PlayerBeforeDeath = player("A"),
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            if (a == p3PlayerBeforeDeath) {
               if (a.isAlive() && a.tickCount > 65 && STEP_SENT.add("p3_kill_a")) {
                  a.hurtServer(hage(), hage().damageSources().genericKill(), Float.MAX_VALUE);
               }

               return false;
            } else if (!a.isAlive() || !bool(view("A"), "alive")) {
               return false;
            } else if (a.level() == hage() && !(a.position().distanceToSqr(cosmeticsArenaPos) > 16.0)) {
               b.lookAt(Anchor.EYES, a.getEyePosition());
               c.lookAt(Anchor.EYES, a.getEyePosition());
               cmdOnce("p3_death_watch", "C", "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
               GhostLookPayload lookA = GhostLookPayload.of(a);
               cmdOnce("p3_death_look", "C", "check_ghost_look " + a.getId() + " " + lookA.look() + " " + lookA.raceScale());
               String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
               return Wallet.premium(a) == expectedWalletAfterBuy
                  && Wallet.state(a).owned().contains(boughtOutfitId)
                  && clientSeesCosmetics(view("A"), a, "commoner", "squad_black_bulls", "black_bulls", hex, false)
                  && clientSeesCosmetics(view("B"), a, "commoner", "squad_black_bulls", "black_bulls", hex, true)
                  && intList(view("C"), "ghostIds").contains(a.getId())
                  && bool(view("C"), "ghostLookMatch");
            } else {
               a.teleportTo(hage(), cosmeticsArenaPos.x, cosmeticsArenaPos.y, cosmeticsArenaPos.z, Set.of(), 0.0F, 0.0F, true);
               return false;
            }
         }
      );
      step(
         "p3_parity_after_dimension_change",
         area,
         25,
         360,
         () -> player("A").teleportTo(server.overworld(), 0.5, 65.0, 0.5, Set.of(), 0.0F, 0.0F, true),
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            if (a.level() == server.overworld()) {
               if (!intList(view("C"), "ghostIds").contains(a.getId())) {
                  a.teleportTo(hage(), cosmeticsArenaPos.x, cosmeticsArenaPos.y, cosmeticsArenaPos.z, Set.of(), 0.0F, 0.0F, true);
               }

               return false;
            } else if (a.level() != hage()) {
               return false;
            } else {
               b.lookAt(Anchor.EYES, a.getEyePosition());
               c.lookAt(Anchor.EYES, a.getEyePosition());
               cmdOnce("p3_dim_watch", "C", "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
               GhostLookPayload lookA = GhostLookPayload.of(a);
               cmdOnce("p3_dim_look", "C", "check_ghost_look " + a.getId() + " " + lookA.look() + " " + lookA.raceScale());
               String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
               boolean ok = Wallet.premium(a) == expectedWalletAfterBuy
                  && Wallet.state(a).owned().contains(boughtOutfitId)
                  && clientSeesCosmetics(view("A"), a, "commoner", "squad_black_bulls", "black_bulls", hex, false)
                  && clientSeesCosmetics(view("B"), a, "commoner", "squad_black_bulls", "black_bulls", hex, true)
                  && intList(view("C"), "ghostIds").contains(a.getId())
                  && bool(view("C"), "ghostLookMatch");
               if (ok && cosmeticsBoss != null && !cosmeticsBoss.isRemoved()) {
                  cosmeticsBoss.discard();
               }

               return ok;
            }
         }
      );
      step("p3_wave2_race_color_and_outfits_btn", area, 10, 260, () -> {
         ServerPlayer c = player("C");
         p3RaceColorsTested = false;
         p3WitchRaceMark = "";
         cmd("A", "open_screen status");
         if (Customization.get().fields().containsKey("hatColor")) {
            CloverStats.setRace(c, "witch", "commoner");
            cmd("C", "set_appearance hatColor crimson");
            p3RaceColorsTested = true;
         } else {
            METRICS.put("point39_race_colors_port", "pending_freeze");
         }
      }, () -> {
         boolean sheetOpened = "status".equals(str(view("A"), "openStatSheetTab"));
         if (!sheetOpened) {
            lastDiag = "openStatSheetTab=" + str(view("A"), "openStatSheetTab");
            return false;
         } else if (!p3RaceColorsTested) {
            cmd("A", "open_screen none");
            return true;
         } else {
            ServerPlayer c = player("C");
            String srvMark = CloverAppearances.effective(c).get("raceMark");
            String srvHat = CloverAppearances.stored(c).get("hatColor");
            if ("crimson".equals(srvHat) && srvMark != null && srvMark.contains("crimson")) {
               boolean syncedAll = true;

               for (String r : ROLES) {
                  String cHat = appearanceField(view(r), c.getUUID(), "hatColor");
                  String cMark = appearanceField(view(r), c.getUUID(), "raceMark");
                  if (!"crimson".equals(cHat) || !srvMark.equals(cMark)) {
                     syncedAll = false;
                  }
               }

               lastDiag = "srvMark=" + srvMark + " syncedAll=" + syncedAll;
               if (!syncedAll) {
                  return false;
               } else {
                  p3WitchRaceMark = srvMark;
                  METRICS.put("point39_race_colors_port", Map.of("hatColor", srvHat, "raceMark", srvMark, "syncedAllClients", true));
                  cmd("A", "open_screen none");
                  return true;
               }
            } else {
               lastDiag = "srvHat=" + srvHat + " srvMark=" + srvMark;
               return false;
            }
         }
      });
   }

   private static void buildPhase4WorldEventTradeStoryBusyCost() {
      String area = "4_event_personal_trade_story_days";
      step(
         "p4_setup_story_days_personal_fight_trade_and_event",
         area,
         10,
         320,
         () -> {
            if (cosmeticsBoss != null && !cosmeticsBoss.isRemoved()) {
               cosmeticsBoss.discard();
            }

            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            if (Parties.together(a, b)) {
               cmd("B", "party LEAVE " + b.getUUID());
            }

            runConsole("time set 24002000");
            server.overworld().getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            hage().getGameRules().set(GameRules.ADVANCE_TIME, false, server);

            for (ServerPlayer p : List.of(a, b, c)) {
               QuestService.begin(p);
            }

            QuestQa.setStoryTime(a, 7, 17940);
            QuestQa.setStoryTime(b, 1, 1000);
            QuestQa.setStoryTime(c, 3, 6000);
            eventCenter = WorldEventPerfBridge.firstSiteCenter();
            if (lanePos != null) {
               placeAtPos(a, lanePos, 0.0, 0.0);
            } else {
               placeAtPos(a, eventCenter, 120.0, 0.0);
            }

            p4PersonalBoss = null;
            placeAtPos(b, eventCenter, -3.0, 0.0);
            placeAtPos(c, eventCenter, 3.0, 0.0);
            clearCombat(b);
            clearCombat(c);
            ROLES.forEach(r -> cmd(r, "trade_dismiss"));
            tradeBaseline = totalAll();
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            if (Parties.together(a, b) || FightGroups.inPrivateArena(b) || FightGroups.inPrivateArena(c)) {
               return false;
            } else if (p4PersonalBoss == null) {
               Vec3 bossPos = SiteGround.near(hage(), a.position().add(0.0, 0.0, 4.0), 4);
               if (bossPos == null) {
                  bossPos = a.position().add(0.0, 0.0, 4.0);
               }

               if (hage().isPositionEntityTicking(BlockPos.containing(a.position())) && hage().isPositionEntityTicking(BlockPos.containing(bossPos))) {
                  p4PersonalBoss = FighterKits.spawnEncounter(hage(), "chain_bandit", 8, bossPos, 0.0F, a.getUUID(), "boss", null, false, null);
                  if (p4PersonalBoss instanceof CloverPerson cp) {
                     cp.setTransientSpawn(false);
                  }

                  p4PersonalBoss.setInvulnerable(true);
                  FightGroups.claimBoss(p4PersonalBoss, a);
                  return false;
               } else {
                  lastDiag = "waiting_entity_ticking aPos=" + a.position() + " bossPos=" + bossPos;
                  return false;
               }
            } else {
               clearCombat(b);
               clearCombat(c);
               Optional<TradePayloads.TradeView> tb = TradeService.view(b).trade();
               if (tb.isEmpty()) {
                  if (TradeService.view(c).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(b.getUUID()))) {
                     cmdOnce("p4_accept_req", "C", "trade_req ACCEPT_REQUEST " + b.getUUID());
                  } else if (TradeService.view(b).askWaitTicks() == 0 && TradeService.requestRefusal(b, c.getUUID()) == null) {
                     cmdOnce("p4_req", "B", "trade_req REQUEST " + c.getUUID());
                  }

                  return false;
               } else {
                  lastDiag = "aInArena="
                     + FightGroups.inPrivateArena(a)
                     + " bossAlive="
                     + (p4PersonalBoss.isAlive() && !p4PersonalBoss.isRemoved())
                     + " bossAdded="
                     + p4PersonalBoss.isAddedToLevel()
                     + " roster="
                     + FightGroups.roster(p4PersonalBoss).size()
                     + " canTrack="
                     + FightGroups.canTrack(a, p4PersonalBoss)
                     + " aPos="
                     + a.position()
                     + " center="
                     + FightGroups.arenaCenter(p4PersonalBoss);
                  return FightGroups.inPrivateArena(a) && bool(view("B"), "tradeActive") && bool(view("C"), "tradeActive");
               }
            }
         }
      );
      step(
         "p4_event_starts_during_trade_and_personal_fight",
         area,
         5,
         360,
         () -> {
            eventCenter = WorldEventPerfBridge.startAuditRally(server, "herd_break", 910001L);
            ServerPlayer a = player("A");
            boolean inArenaBefore = FightGroups.inPrivateArena(a);
            int enlistRes = WorldEventPerfBridge.enlist(a);
            boolean aBlocked = inArenaBefore && enlistRes == 0;
            CHECKS.put(
               "p4_personal_arena_blocks_event_enlist",
               aBlocked
                  ? "pass"
                  : "FAIL enlistRes="
                     + enlistRes
                     + " inArena="
                     + inArenaBefore
                     + " bossAlive="
                     + (p4PersonalBoss != null && p4PersonalBoss.isAlive() && !p4PersonalBoss.isRemoved())
                     + " aPos="
                     + a.position()
                     + " center="
                     + (p4PersonalBoss == null ? "null" : FightGroups.arenaCenter(p4PersonalBoss))
            );
            CHECK_AREAS.put("p4_personal_arena_blocks_event_enlist", area);
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            Optional<TradePayloads.TradeView> tbOpt = TradeService.view(b).trade();
            if (tbOpt.isPresent()) {
               TradePayloads.TradeView tb = tbOpt.get();
               int ver = tb.version();
               if (tb.mine().food().isEmpty()) {
                  if (intVal(view("B"), "tradeVersion") == ver) {
                     cmdOnce("p4_b_food", "B", "trade_act SET_FOOD hearth_flatbread 1");
                  }

                  return false;
               } else if (tb.theirs().food().isEmpty()) {
                  if (intVal(view("C"), "tradeVersion") == ver) {
                     cmdOnce("p4_c_food", "C", "trade_act SET_FOOD moguro_juice 1");
                  }

                  return false;
               } else if (tb.cooldownTicks() > 0) {
                  return false;
               } else if (!tb.confirm()) {
                  if (!tb.mine().locked()) {
                     if (intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p4_lock_b", "B", "trade_act LOCK - 0");
                     }
                  } else if (!tb.theirs().locked() && intVal(view("C"), "tradeVersion") == ver) {
                     cmdOnce("p4_lock_c", "C", "trade_act LOCK - 0");
                  }

                  return false;
               } else {
                  if (!tb.mine().accepted()) {
                     if (intVal(view("B"), "tradeVersion") == ver) {
                        cmdOnce("p4_acc_b", "B", "trade_act ACCEPT - 0");
                     }
                  } else if (!tb.theirs().accepted() && intVal(view("C"), "tradeVersion") == ver) {
                     cmdOnce("p4_acc_c", "C", "trade_act ACCEPT - 0");
                  }

                  return false;
               }
            } else {
               return !TradeService.hasPendingCommits()
                  && "[]".equals(journal())
                  && totalAll().equals(tradeBaseline)
                  && "herd_break".equals(str(view("B"), "eventKind"))
                  && "herd_break".equals(str(view("C"), "eventKind"));
            }
         }
      );
      step("p4_bc_enlist_and_wait_raiders", area, 20, 400, () -> {
         cmd("B", "cmd cloverevent join");
         cmd("C", "cmd cloverevent join");
      }, () -> {
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         player("A").setHealth(player("A").getMaxHealth());
         List<Mob> raiders = liveEventMobs(eventCenter);
         boolean enlisted = "joined".equals(str(view("B"), "eventMember")) && "joined".equals(str(view("C"), "eventMember")) && !raiders.isEmpty();
         boolean eventNoFf = !Parties.together(b, c) && !Combat.canHarm(b, c);
         boolean rallyHidden = !bool(view("B"), "eventRallyPinShown") && !bool(view("C"), "eventRallyPinShown");
         lastDiag = "enlisted=" + enlisted + " eventNoFf=" + eventNoFf + " rallyHidden=" + rallyHidden;
         return enlisted && eventNoFf && rallyHidden;
      });
      step("p4_cost_busy_window_200t", area, 1, 440, () -> {
         installTcpProbes();
         tcpOutboundBytes.reset();
         PerfTraffic.start(server);
         costSamples = 0;
         samplingCost = true;
      }, () -> {
         for (String r : ROLES) {
            ServerPlayer p = player(r);
            if (p != null && p.isAlive()) {
               p.setHealth(p.getMaxHealth());
            }
         }

         for (Mob m : liveEventMobs(eventCenter)) {
            if (m.position().distanceToSqr(eventCenter) < 100.0) {
               Vec3 away = m.position().subtract(eventCenter);
               Vec3 dir = away.horizontalDistanceSqr() > 0.01 ? away.normalize() : new Vec3(1.0, 0.0, 0.0);
               Vec3 outer = eventCenter.add(dir.x * 14.0, 0.0, dir.z * 14.0);
               Vec3 ground = SiteGround.near(hage(), outer, 4);
               if (ground != null) {
                  m.teleportTo(ground.x, ground.y, ground.z);
               }
            }
         }

         if (costSamples < 200) {
            return false;
         } else {
            samplingCost = false;
            long tcpBytes = tcpOutboundBytes.sum();
            Map<String, PerfTraffic.Traffic> traffic = PerfTraffic.stop();
            busyCost = summarizeCost("busy", costNanos, 200, traffic, tcpBytes, 3);
            METRICS.put("cost_busy", busyCost);
            return true;
         }
      });
      step(
         "p4_complete_event_verify_crates_and_story_days",
         area,
         20,
         600,
         () -> {
            p4BContributed = false;
            p4CContributed = false;
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            String token = Long.toString(910001L);
            if (RoadTrinkets.of(b).chests().containsKey(token) && RoadTrinkets.of(c).chests().containsKey(token)) {
               RewardChestEntity chestB = RewardChests.standing(b);
               RewardChestEntity chestC = RewardChests.standing(c);
               if (chestB != null && chestC != null) {
                  int bChestId = chestB.getId();
                  int cChestId = chestC.getId();
                  List<Integer> bTracked = intList(view("B"), "trackedRewardChests");
                  List<Integer> cTracked = intList(view("C"), "trackedRewardChests");
                  if (bTracked.contains(bChestId) && !bTracked.contains(cChestId) && cTracked.contains(cChestId) && !cTracked.contains(bChestId)) {
                     int bChestsBefore = RoadTrinkets.of(b).chests().size();
                     int cChestsBefore = RoadTrinkets.of(c).chests().size();
                     WorldEventRewards.award(server, 910001L, "herd_break", Map.of(a.getUUID(), 8, b.getUUID(), 8, c.getUUID(), 8));
                     boolean idempotent = RoadTrinkets.of(a).chests().isEmpty()
                        && RoadTrinkets.of(b).chests().size() == bChestsBefore
                        && RoadTrinkets.of(c).chests().size() == cChestsBefore;
                     Map<String, Object> crateAudit = WorldEventRewardAudit.check(server, b, c);
                     METRICS.put("phase4_crate_audit", crateAudit);
                     boolean daysOk = StoryClock.day(a) == 8
                        && StoryClock.day(b) == 1
                        && StoryClock.day(c) == 3
                        && intVal(view("A"), "storyDay") == 8
                        && intVal(view("B"), "storyDay") == 1
                        && intVal(view("C"), "storyDay") == 3;
                     METRICS.put(
                        "phase4_story_days",
                        Map.of(
                           "A_server",
                           StoryClock.day(a),
                           "A_client",
                           intVal(view("A"), "storyDay"),
                           "B_server",
                           StoryClock.day(b),
                           "B_client",
                           intVal(view("B"), "storyDay"),
                           "C_server",
                           StoryClock.day(c),
                           "C_client",
                           intVal(view("C"), "storyDay")
                        )
                     );
                     WorldEventPerfBridge.clear();
                     return idempotent && daysOk;
                  } else {
                     lastDiag = "bTracked=" + bTracked + " cTracked=" + cTracked + " bChest=" + bChestId + " cChest=" + cChestId;
                     return false;
                  }
               } else {
                  lastDiag = "standingB=" + (chestB != null) + " standingC=" + (chestC != null);
                  return false;
               }
            } else {
               List<Mob> raiders = liveEventMobs(eventCenter);

               for (int i = 0; i < raiders.size(); i++) {
                  Mob mob = raiders.get(i);
                  mob.invulnerableTime = 0;
                  ServerPlayer hitter = !p4BContributed ? b : (!p4CContributed ? c : (i % 2 == 0 ? b : c));
                  mob.hurtServer(hage(), hage().damageSources().playerAttack(hitter), mob.getMaxHealth() * 8.0F);
                  if (hitter == b) {
                     p4BContributed = true;
                  } else {
                     p4CContributed = true;
                  }
               }

               lastDiag = "bChests="
                  + RoadTrinkets.of(b).chests().keySet()
                  + " cChests="
                  + RoadTrinkets.of(c).chests().keySet()
                  + " raiders="
                  + raiders.size()
                  + " evPhase="
                  + str(view("B"), "eventPhase");
               return false;
            }
         }
      );
      step(
         "p4_boss_leave_tracking_range_and_return",
         area,
         10,
         480,
         () -> {
            ServerPlayer a = player("A");
            p4RetrackBossUuid = p4PersonalBoss != null ? p4PersonalBoss.getUUID() : null;
            p4RetrackBossPos = p4PersonalBoss != null ? p4PersonalBoss.position() : (lanePos != null ? lanePos : a.position());
            p4RetrackLeft = false;
            p4RetrackSameInstance = false;
            placeAtPos(a, eventCenter, -6.0, 0.0);
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            if (p4RetrackBossUuid == null) {
               lastDiag = "no_boss_uuid";
               return false;
            } else if (!p4RetrackLeft) {
               boolean trackingEnded = p4PersonalBoss == null || !p4PersonalBoss.isAddedToLevel();
               boolean arenaCleared = !FightGroups.inPrivateArena(a) && !bool(view("A"), "hasArena");
               lastDiag = "waiting_leave_tracking trackingEnded="
                  + trackingEnded
                  + " arenaCleared="
                  + arenaCleared
                  + " bossRemoved="
                  + (p4PersonalBoss != null && p4PersonalBoss.isRemoved());
               if (trackingEnded && arenaCleared) {
                  p4RetrackSameInstance = p4PersonalBoss != null && !p4PersonalBoss.isRemoved();
                  p4RetrackLeft = true;
                  WorldEventPerfBridge.startAuditRally(server, "herd_break", 910003L);
                  placeAtPos(a, p4RetrackBossPos, 0.0, -4.0);
                  placeAtPos(c, p4RetrackBossPos, 4.0, -4.0);
                  cmd("C", "clear_head_obs");
                  cmd("C", "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
                  return false;
               } else {
                  return false;
               }
            } else {
               Entity live = hage().getEntity(p4RetrackBossUuid);
               if (live instanceof Mob boss && boss.isAlive() && boss.isAddedToLevel()) {
                  p4PersonalBoss = boss;
                  boss.setInvulnerable(true);
                  c.lookAt(Anchor.EYES, a.getEyePosition());
                  boolean arenaOk = FightGroups.inPrivateArena(a) && bool(view("A"), "hasArena");
                  boolean ghostsOk = intList(view("C"), "ghostIds").contains(a.getId())
                     && !intList(view("C"), "trackedEntityIds").contains(a.getId())
                     && !intList(view("C"), "trackedEntityIds").contains(boss.getId())
                     && intList(view("C"), "ghostNameTagsRendered").isEmpty();
                  boolean claimOk = FightGroups.roster(boss).equals(Set.of(a.getUUID()))
                     && FightGroups.arenaCenter(boss).isPresent()
                     && !FightGroups.canInteract(c, boss);
                  lastDiag = "sameInstance="
                     + p4RetrackSameInstance
                     + " arena="
                     + arenaOk
                     + "(srv="
                     + FightGroups.inPrivateArena(a)
                     + ",cli="
                     + bool(view("A"), "hasArena")
                     + ") ghosts="
                     + ghostsOk
                     + "(cGh="
                     + intList(view("C"), "ghostIds")
                     + ") claim="
                     + claimOk
                     + "(roster="
                     + FightGroups.roster(boss).size()
                     + ")";
                  if (arenaOk && ghostsOk && claimOk) {
                     int enlistRes = WorldEventPerfBridge.enlist(a);
                     boss.setInvulnerable(false);
                     boolean outsiderStrikeBlocked = !Combat.strike(c, boss, Strike.hand(8.0, 1, 0.0));
                     boolean ownerStrikeHits = Combat.strike(a, boss, Strike.hand(4.0, 1, 0.0));
                     boss.setInvulnerable(true);
                     METRICS.put(
                        "phase4_boss_retrack",
                        Map.of(
                           "sameInstance",
                           p4RetrackSameInstance,
                           "arenaOk",
                           arenaOk,
                           "ghostsOk",
                           ghostsOk,
                           "claimOk",
                           claimOk,
                           "enlistRes",
                           enlistRes,
                           "outsiderStrikeBlocked",
                           outsiderStrikeBlocked,
                           "ownerStrikeHits",
                           ownerStrikeHits
                        )
                     );
                     boss.discard();
                     WorldEventPerfBridge.clear();
                     return enlistRes == 0 && outsiderStrikeBlocked && ownerStrikeHits;
                  } else {
                     return false;
                  }
               } else {
                  lastDiag = "waiting_boss_retrack live="
                     + (live != null)
                     + " added="
                     + (live != null && live.isAddedToLevel())
                     + " sameInstance="
                     + p4RetrackSameInstance;
                  return false;
               }
            }
         }
      );
   }

   private static void buildPhase5ResetsDuringSyncAndLeave() {
      String area = "5_resets_during_level_sync";
      step(
         "p5_retired_skill_refund_and_notice",
         area,
         10,
         240,
         () -> {
            if (p4PersonalBoss != null && !p4PersonalBoss.isRemoved()) {
               p4PersonalBoss.discard();
            }

            WorldEventPerfBridge.clear();
            ServerPlayer b = player("B");
            clearCombat(b);
            String[] pick = findRetiredSkillTarget();
            p5RefundBook = pick[0];
            p5RetiredNode = pick[1];
            p5RefundNoticesBefore = intVal(view("B"), "skillRefundNoticeCount");
            if (!p5RefundBook.isEmpty()) {
               setupCombatKit(b, p5RefundBook, 40);
               CloverPages.qaOpenAll(b);
               b.setData(CloverSkills.SKILL_SAVE, CloverSkills.saveOf(b).withBook(p5RefundBook, List.of(p5RetiredNode)));
               CloverSkills.onContextChanged(b);
            }
         },
         () -> {
            if (p5RefundBook.isEmpty()) {
               METRICS.put("phase5_retired_skill_refund", "no_retired_trees_loaded");
               return true;
            } else {
               ServerPlayer b = player("B");
               int expectedBudget = SkillTreeRules.pointsAt(40.0, CloverSkills.saveOf(b).bankedPoints());
               boolean stripped = CloverSkills.saveOf(b).nodesOf(p5RefundBook).isEmpty();
               boolean refunded = intVal(view("B"), "skillPointsUnspent") == expectedBudget;
               int noticesNow = intVal(view("B"), "skillRefundNoticeCount");
               boolean noticed = noticesNow > p5RefundNoticesBefore;
               lastDiag = "book="
                  + p5RefundBook
                  + " retired="
                  + p5RetiredNode
                  + " stripped="
                  + stripped
                  + " unspent="
                  + intVal(view("B"), "skillPointsUnspent")
                  + "/"
                  + expectedBudget
                  + " notices="
                  + p5RefundNoticesBefore
                  + "->"
                  + noticesNow;
               if (stripped && refunded && noticed) {
                  METRICS.put(
                     "phase5_retired_skill_refund",
                     Map.of("book", p5RefundBook, "retiredNode", p5RetiredNode, "refundedBudget", expectedBudget, "notices", noticesNow - p5RefundNoticesBefore)
                  );
                  return true;
               } else {
                  return false;
               }
            }
         }
      );
      step(
         "p5_form_party_train_stats_and_learn_skills",
         area,
         15,
         240,
         () -> {
            if (p4PersonalBoss != null && !p4PersonalBoss.isRemoved()) {
               p4PersonalBoss.discard();
            }

            WorldEventPerfBridge.clear();
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
            placeAtPos(a, meadow, -2.0, 0.0);
            placeAtPos(b, meadow, 2.0, 0.0);
            clearCombat(a);
            clearCombat(b);
            setupCombatKit(a, "asta", 8);
            setupCombatKit(b, "yuno", 40);
            CloverPages.qaOpenAll(b);
            b.setData(CloverAttachments.STAT_RESET_TICK, 0L);
            CloverStats.resetPoints(b);
            CloverStats.train(b, Stat.BODY, 5);
            CloverStats.train(b, Stat.POWER, 5);
            CloverStats.train(b, Stat.CONTROL, 5);
            PlayerStats st = CloverStats.stats(b);
            p5SavedRace = st.race();
            p5SavedCls = st.cls();
            p5ExpectedTrainUnspent = StatRules.pointsAvailable(
               CloverStats.table(), st.level(), StatRules.findClass(StatRules.findRace(CloverStats.table(), st.race()), st.cls())
            );
            p5ExpectedSkillBudget = SkillTreeRules.pointsAt(st.level(), CloverSkills.saveOf(b).bankedPoints());
            p5PickedNodes = pickLearnableNodes(b, "yuno", 2);
            cmd("B", "skill_confirm " + String.join(",", p5PickedNodes));
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            if (!Parties.together(a, b)) {
               if (list(view("B"), "partyIn").contains("WaveQaA")) {
                  cmdOnce("p5_accept_party", "B", "party ACCEPT " + a.getUUID());
               } else if (!FightGroups.inPrivateArena(a) && !FightGroups.inPrivateArena(b) && since % 20 == 1) {
                  cmd("A", "party INVITE " + b.getUUID());
               }
            }

            lastDiag = "party="
               + Parties.together(a, b)
               + " aArena="
               + FightGroups.inPrivateArena(a)
               + " spent="
               + CloverStats.stats(b).spent()
               + " nodes="
               + CloverSkills.saveOf(b).nodesOf("yuno").size();
            return Parties.together(a, b)
               && CloverStats.stats(b).spent() == 15
               && CloverSkills.saveOf(b).nodesOf("yuno").size() == p5PickedNodes.size()
               && list(view("B"), "skillNodes").size() == p5PickedNodes.size();
         }
      );
      step(
         "p5_engage_non_arena_sync_and_verify_combat_lock",
         area,
         15,
         240,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            p5Boar = FighterKits.spawnEncounter(hage(), "boar", 8, a.position().add(0.0, 0.0, 3.0), 0.0F, a.getUUID(), "pack", null, false, a);
            p5Boar.setInvulnerable(false);
            FightGroups.claim(p5Boar, a);
            p5ExpectedSync = PartyLevelRules.effective(40, PartyLevel.content(p5Boar), 8, 2);
            PartyLevel.engage(a, p5Boar);
            PartyLevel.engage(b, p5Boar);
            Combat.strike(b, p5Boar, Strike.hand(1.0, 0, 0.0));
            p5Boar.setHealth(p5Boar.getMaxHealth());
            FighterKits.engage(p5Boar, a);
            p5Boar.setTarget(a);
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            p5Boar.setHealth(p5Boar.getMaxHealth());
            if (!a.getUUID().equals(FighterKits.targetId(p5Boar))) {
               FighterKits.engage(p5Boar, a);
            }

            p5Boar.setTarget(a);
            if (p5ExpectedSync < 40 && PartyLevel.effective(b) == p5ExpectedSync && CloverSkills.inCombat(b)) {
               cmdOnce("p5_locked_stat", "B", "stat_reset");
               cmdOnce("p5_locked_skill", "B", "skill_confirm -");
               boolean statBlocked = intVal(view("B"), "statResetLastReq") > 0
                  && intVal(view("B"), "statResetAnswerReq") == intVal(view("B"), "statResetLastReq")
                  && "IN_COMBAT".equals(str(view("B"), "statResetResult"));
               boolean skillBlocked = str(view("B"), "skillRefusal").contains("combat");
               return statBlocked
                  && skillBlocked
                  && CloverStats.stats(b).spent() == 15
                  && CloverSkills.saveOf(b).nodesOf("yuno").size() == p5PickedNodes.size();
            } else {
               return false;
            }
         }
      );
      step(
         "p5_reset_stats_and_skills_during_active_level_sync",
         area,
         5,
         480,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            Vec3 nearA = SiteGround.near(hage(), a.position().add(0.0, 0.0, 3.0), 4);
            if (nearA == null) {
               nearA = a.position().add(0.0, 0.0, 3.0);
            }

            p5Boar.teleportTo(nearA.x, nearA.y, nearA.z);
            p5Boar.setDeltaMovement(Vec3.ZERO);
            FighterKits.engage(p5Boar, a);
            p5Boar.setTarget(a);
            placeAtPos(b, a.position(), 18.0, 0.0);
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            p5Boar.setHealth(p5Boar.getMaxHealth());
            if (!a.getUUID().equals(FighterKits.targetId(p5Boar))) {
               FighterKits.engage(p5Boar, a);
            }

            p5Boar.setTarget(a);
            if (p5Boar.position().distanceToSqr(a.position()) > 36.0) {
               Vec3 nearA = SiteGround.near(hage(), a.position().add(0.0, 0.0, 3.0), 4);
               if (nearA == null) {
                  nearA = a.position().add(0.0, 0.0, 3.0);
               }

               p5Boar.teleportTo(nearA.x, nearA.y, nearA.z);
               p5Boar.setDeltaMovement(Vec3.ZERO);
            }

            double distBoarB = Math.sqrt(p5Boar.position().distanceToSqr(b.position()));
            lastDiag = String.format(
               Locale.ROOT,
               "canRespec=%s inCombat=%s statCombat=%s effB=%d spent=%d nodes=%d targetA=%s distB=%.1f",
               CloverSkills.canRespec(b),
               CloverSkills.inCombat(b),
               CloverStats.recentCombat(b),
               PartyLevel.effective(b),
               CloverStats.stats(b).spent(),
               CloverSkills.saveOf(b).nodesOf("yuno").size(),
               a.getUUID().equals(FighterKits.targetId(p5Boar)),
               distBoarB
            );
            if (CloverSkills.canRespec(b) && !CloverStats.recentCombat(b)) {
               if (PartyLevel.effective(b) != p5ExpectedSync) {
                  return false;
               } else {
                  cmdOnce("p5_reset_stat", "B", "stat_reset");
                  cmdOnce("p5_reset_skill", "B", "skill_confirm -");
                  boolean statsReset = "OK".equals(str(view("B"), "statResetResult"))
                     && CloverStats.stats(b).trained().equals(StatPoints.ZERO)
                     && CloverStats.stats(b).unspent(CloverStats.table()) == p5ExpectedTrainUnspent
                     && p5SavedRace.equals(CloverStats.stats(b).race())
                     && p5SavedCls.equals(CloverStats.stats(b).cls())
                     && PartyLevel.effective(b) == p5ExpectedSync
                     && b.getAttribute(Attributes.MAX_HEALTH).getModifier(BlockClover.id("party_level")) != null;
                  boolean skillsReset = CloverSkills.saveOf(b).nodesOf("yuno").isEmpty()
                     && list(view("B"), "skillNodes").isEmpty()
                     && intVal(view("B"), "skillPointsTotal") == p5ExpectedSkillBudget
                     && intVal(view("B"), "skillPointsUnspent") == p5ExpectedSkillBudget;
                  return statsReset && skillsReset;
               }
            } else {
               return false;
            }
         }
      );
      step(
         "p5_leave_party_mid_fight_freeze_then_restore",
         area,
         15,
         260,
         () -> cmd("B", "party LEAVE " + player("B").getUUID()),
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            if (Parties.together(a, b)) {
               return false;
            } else if (p5Boar != null && p5Boar.isAlive() && !p5Boar.isRemoved()) {
               if (PartyLevel.effective(b) != p5ExpectedSync) {
                  return false;
               } else {
                  CHECKS.put("p5_sync_frozen_on_mid_fight_leave", "pass");
                  CHECK_AREAS.put("p5_sync_frozen_on_mid_fight_leave", area);
                  Combat.strike(a, p5Boar, Strike.hand(50000.0, 1, 0.0));
                  if (p5Boar.isAlive()) {
                     p5Boar.discard();
                  }

                  return false;
               }
            } else {
               return PartyLevel.effective(b) == 40
                  && (Integer)b.getData(CloverAttachments.FIGHTING_LEVEL) == 0
                  && b.getAttribute(Attributes.MAX_HEALTH).getModifier(BlockClover.id("party_level")) == null
                  && Math.abs(b.getMaxHealth() - (float)CloverStats.derived(b).health()) < 0.05F
                  && CloverStats.stats(b).trained().equals(StatPoints.ZERO)
                  && CloverStats.stats(b).unspent(CloverStats.table()) == p5ExpectedTrainUnspent
                  && intVal(view("B"), "skillPointsUnspent") == p5ExpectedSkillBudget;
            }
         }
      );
   }

   private static void buildPhase6PrepareRestart() {
      String area = "6_restart_and_dec9_integrity";
      step("p6_perf_logger_smoke_and_stage_half_done_restart", area, 60, 320, () -> {
         if (p5Boar != null && !p5Boar.isRemoved()) {
            p5Boar.discard();
         }

         runConsole("clover perf on 1");
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         Vec3 meadow = WorldEventPerfBridge.firstSiteCenter();
         placeAtPos(a, meadow, -2.0, 0.0);
         placeAtPos(b, meadow, 2.0, 0.0);
         placeAtPos(c, meadow, 6.0, 0.0);
         clearCombat(a);
         clearCombat(b);
         clearCombat(c);
         ROLES.forEach(r -> cmd(r, "trade_dismiss"));
         cmd("A", "equip_outfit " + boughtOutfitId);
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         ServerPlayer c = player("C");
         if (!Parties.together(a, b)) {
            if (list(view("B"), "partyIn").contains("WaveQaA")) {
               cmdOnce("p6_acc_party", "B", "party ACCEPT " + a.getUUID());
            } else if (since % 20 == 1) {
               cmd("A", "party INVITE " + b.getUUID());
            }

            return false;
         } else if (!list(view("C"), "partyIn").contains("WaveQaA")) {
            cmdOnce("p6_inv_c", "A", "party INVITE " + c.getUUID());
            return false;
         } else {
            Optional<TradePayloads.TradeView> taOpt = TradeService.view(a).trade();
            if (taOpt.isEmpty()) {
               if (TradeService.view(b).requests().stream().anyMatch(r -> r.incoming() && r.player().equals(a.getUUID()))) {
                  cmdOnce("p6_acc_trade", "B", "trade_req ACCEPT_REQUEST " + a.getUUID());
               } else if (TradeService.view(a).askWaitTicks() == 0 && TradeService.requestRefusal(a, b.getUUID()) == null) {
                  cmdOnce("p6_req_trade", "A", "trade_req REQUEST " + b.getUUID());
               }

               return false;
            } else {
               TradePayloads.TradeView ta = taOpt.get();
               int ver = ta.version();
               if (ta.mine().trinkets().isEmpty()) {
                  if (intVal(view("A"), "tradeVersion") == ver) {
                     String aPiece = RoadTrinkets.of(a).pieces().getFirst().id();
                     cmdOnce("p6_add_a", "A", "trade_act ADD_TRINKET " + aPiece + " 0");
                  }

                  return false;
               } else if (ta.theirs().trinkets().isEmpty()) {
                  if (intVal(view("B"), "tradeVersion") == ver) {
                     String bPiece = RoadTrinkets.of(b).pieces().getFirst().id();
                     cmdOnce("p6_add_b", "B", "trade_act ADD_TRINKET " + bPiece + " 0");
                  }

                  return false;
               } else if (boughtOutfitId.equals(CloverAppearances.stored(a).get("outfit")) && list(view("C"), "partyIn").contains("WaveQaA")) {
                  runConsole("clover perf off 1");
                  return true;
               } else {
                  return false;
               }
            }
         }
      });
   }

   private static void buildPhase6PostRestartVerify() {
      String area = "6_restart_and_dec9_integrity";
      step("p6_three_clients_reconnect_after_restart", area, 40, 6000, () -> ROLES.forEach(r -> cmd(r, "connect")), () -> {
         for (String r : ROLES) {
            ServerPlayer p = player(r);
            if (p == null || !bool(view(r), "connected")) {
               return false;
            }

            IDS.put(r, p.getUUID());
         }

         return true;
      });
      step(
         "p6_verify_all_persisted_state_and_dec9_offline_player",
         area,
         25,
         240,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            boolean partyPersisted = Parties.together(a, b) && !Parties.together(a, c) && list(view("C"), "partyIn").isEmpty();
            boolean tradeClean = TradeService.view(a).trade().isEmpty()
               && !TradeService.hasPendingCommits()
               && "[]".equals(journal())
               && totalAll().equals(restartTotalAll());
            String hex = Integer.toHexString(StatusLabelRules.codePoint("black_bulls"));
            boolean cosmeticsPersisted = Wallet.premium(a) == expectedWalletAfterBuy
               && Wallet.state(a).owned().contains(boughtOutfitId)
               && boughtOutfitId.equals(CloverAppearances.stored(a).get("outfit"))
               && "black_bulls".equals(Squads.squad(a))
               && "black_bulls".equals(StatusLabels.id(a))
               && hex.equals(mapStr(view("B"), "tabGlyphs", "WaveQaA"))
               && hex.equals(mapStr(view("C"), "tabGlyphs", "WaveQaA"))
               && "royal:black_bulls".equals(mapStr(view("B"), "tabListStatuses", "WaveQaA"))
               && "royal:black_bulls".equals(mapStr(view("C"), "tabListStatuses", "WaveQaA"));
            boolean raceColorsPersisted = !p3RaceColorsTested
               || "crimson".equals(CloverAppearances.stored(c).get("hatColor"))
                  && p3WitchRaceMark.equals(CloverAppearances.effective(c).get("raceMark"))
                  && p3WitchRaceMark.equals(appearanceField(view("A"), c.getUUID(), "raceMark"))
                  && p3WitchRaceMark.equals(appearanceField(view("B"), c.getUUID(), "raceMark"))
                  && p3WitchRaceMark.equals(appearanceField(view("C"), c.getUUID(), "raceMark"));
            boolean resetPersisted = CloverStats.stats(b).trained().equals(StatPoints.ZERO)
               && CloverStats.stats(b).unspent(CloverStats.table()) == p5ExpectedTrainUnspent
               && CloverSkills.saveOf(b).nodesOf("yuno").isEmpty()
               && intVal(view("B"), "skillPointsUnspent") == p5ExpectedSkillBudget
               && (p5RefundBook.isEmpty() || CloverSkills.saveOf(b).nodesOf(p5RefundBook).isEmpty() && intVal(view("B"), "skillRefundNoticeCount") == 0);
            String occ1Token = Long.toString(910001L);
            boolean cratePersisted = RoadTrinkets.of(c).chests().containsKey(occ1Token);
            boolean daysPersisted = StoryClock.day(a) >= 8
               && StoryClock.day(b) >= 1
               && StoryClock.day(c) >= 3
               && intVal(view("A"), "storyDay") >= 8
               && intVal(view("B"), "storyDay") >= 1
               && intVal(view("C"), "storyDay") >= 3;
            Path offlineFile = server.getWorldPath(LevelResource.ROOT).resolve(offlineRel);
            String offlineShaPost = sha256(offlineFile);
            boolean offlineUntouched = !offlineShaPre.isEmpty() && offlineShaPre.equals(offlineShaPost);
            boolean mapOk = CloverMapUpdates.metrics(hage()).failed() == 0
               && Files.isDirectory(server.getWorldPath(LevelResource.ROOT).resolve("blockclover-map-backups"));
            lastDiag = "party="
               + partyPersisted
               + " trade="
               + tradeClean
               + " cosm="
               + cosmeticsPersisted
               + " raceCol="
               + raceColorsPersisted
               + " reset="
               + resetPersisted
               + " crate="
               + cratePersisted
               + " days="
               + daysPersisted
               + " offlineSha="
               + offlineUntouched
               + " map="
               + mapOk;
            METRICS.put(
               "post_restart_checks",
               Map.of(
                  "partyPersisted",
                  partyPersisted,
                  "tradeClean",
                  tradeClean,
                  "cosmeticsPersisted",
                  cosmeticsPersisted,
                  "raceColorsPersisted",
                  raceColorsPersisted,
                  "resetPersisted",
                  resetPersisted,
                  "cratePersisted",
                  cratePersisted,
                  "daysPersisted",
                  daysPersisted,
                  "offlineDec9PlayerShaMatch",
                  offlineUntouched,
                  "mapUpdatesClean",
                  mapOk
               )
            );
            return partyPersisted
               && tradeClean
               && cosmeticsPersisted
               && raceColorsPersisted
               && resetPersisted
               && cratePersisted
               && daysPersisted
               && offlineUntouched
               && mapOk;
         }
      );
   }

   private static void buildPhase7CostBudgetComparison() {
      String area = "7_cost_vs_budget";
      step("p7_compare_cost_against_server_hosting_budget", area, 5, 60, () -> {}, () -> {
         double idleMean = dbl(idleCost, "tickMeanMs");
         double busyMean = dbl(busyCost, "tickMeanMs");
         double busyP95 = dbl(busyCost, "tickP95Ms");
         double busyWaypointKBps = dbl(busyCost, "waypointKBpsPerPlayer");
         long incompleteChunks = readLatestIncompleteChunkFutures();
         Map<String, Object> budget = new LinkedHashMap<>();
         budget.put("idleMeanMs", idleMean);
         budget.put("idleGateMs", 15.0);
         budget.put("busyMeanMs", busyMean);
         budget.put("busyGateMs", 25.0);
         budget.put("busyP95Ms", busyP95);
         budget.put("busyP95GateMs", 45.0);
         budget.put("busyWaypointKBpsPerPlayer", busyWaypointKBps);
         budget.put("waypointGateKBpsPerPlayer", 2.0);
         budget.put("incompleteChunkFutures", incompleteChunks);
         budget.put("hostingGuideRef20pMs", "3.29-4.12");
         budget.put("hostingGuideRef100pSpreadMs", "13.1-14.4");
         METRICS.put("cost_vs_budget", budget);
         return idleMean < 15.0 && busyMean < 25.0 && busyP95 < 45.0 && busyWaypointKBps < 2.0 && incompleteChunks == 0L;
      });
   }

   private static void buildPhase8VolatileFinalBossAndWitchRaid() {
      String area = "8_volatile_final_boss_and_witch_raid";
      step(
         "p8a_final_boss_party_scaling_and_solas_ghost",
         area,
         30,
         500,
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            setupCombatKit(a, "asta", 8);
            setupCombatKit(b, "yuno", 8);
            setupCombatKit(c, "noelle", 8);
            PersonalFightServerAudit.stage(List.of(a, b), "prelude/sep_final_trial", 2, "skull");
            a.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("asta")));
            b.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("yuno")));
            CloverModeService.keyToggle(a);
            QuestQa.goTo(c, "skull");
            PersonalFightServerAudit.place(c, a.position(), 2);
            cmd("C", "watch_peers " + a.getId() + "," + b.getId() + "," + c.getId());
            p8Knight = null;
            p8Phase2Hit = false;
            p8Phase3Hit = false;
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            if (p8Knight == null) {
               p8Knight = Spars.rival(a);
               if (p8Knight == null) {
                  p8Knight = Spars.rival(b);
               }

               if (p8Knight == null || !FightGroups.participants(p8Knight).containsAll(List.of(a, b))) {
                  lastDiag = "knight=" + (p8Knight != null);
                  return false;
               }

               c.lookAt(Anchor.EYES, p8Knight.getEyePosition());
            }

            GroupScaling.Scale scale = GroupScaling.forNpc(p8Knight);
            if (scale.health() < 1.5) {
               GroupScaling.contact(p8Knight, a);
               GroupScaling.contact(p8Knight, b);
               lastDiag = "knightScale=" + scale.health();
               return false;
            } else {
               boolean ghostsReady = intList(view("C"), "ghostIds").contains(a.getId())
                  && intList(view("C"), "ghostIds").contains(b.getId())
                  && intList(view("C"), "ghostNameTagsRendered").isEmpty();
               boolean arenasReady = bool(view("A"), "hasArena") && bool(view("B"), "hasArena") && !bool(view("C"), "hasArena");
               if (!ghostsReady || !arenasReady) {
                  lastDiag = "cGhosts="
                     + intList(view("C"), "ghostIds")
                     + " aArena="
                     + bool(view("A"), "hasArena")
                     + " bArena="
                     + bool(view("B"), "hasArena")
                     + " cArena="
                     + bool(view("C"), "hasArena");
                  return false;
               } else if (!p8Phase2Hit) {
                  boolean outsiderBlocked = !Combat.strike(c, p8Knight, Strike.hand(15.0, 1, 0.0));
                  boolean memberHit = Combat.strike(b, p8Knight, Strike.hand(6.0, 1, 0.0));
                  if (outsiderBlocked && memberHit) {
                     p8Knight.setHealth(p8Knight.getMaxHealth() * 0.64F);
                     p8Phase2Hit = true;
                     return false;
                  } else {
                     lastDiag = "outBlocked=" + outsiderBlocked + " memHit=" + memberHit;
                     return false;
                  }
               } else if (p8Phase3Hit) {
                  boolean ok = FightGroups.roster(p8Knight).equals(Set.of(a.getUUID(), b.getUUID()))
                     && !FightGroups.canInteract(c, p8Knight)
                     && !intList(view("C"), "trackedEntityIds").contains(p8Knight.getId())
                     && p8Knight.isAlive();
                  METRICS.put(
                     "phase8_final_boss",
                     Map.of(
                        "healthScale",
                        scale.health(),
                        "damageScale",
                        scale.damage(),
                        "paceScale",
                        scale.pace(),
                        "cGhosts",
                        intList(view("C"), "ghostIds"),
                        "aHasArena",
                        bool(view("A"), "hasArena"),
                        "bHasArena",
                        bool(view("B"), "hasArena"),
                        "cHasArena",
                        bool(view("C"), "hasArena")
                     )
                  );
                  return ok;
               } else if (since < 60) {
                  return false;
               } else {
                  p8Knight.setHealth(p8Knight.getMaxHealth() * 0.31F);
                  p8Phase3Hit = true;
                  return false;
               }
            }
         }
      );
      captureStep("C", area, "phase8_C_solas_final_boss_ghost");
      step(
         "p8b_witch_raid_spawn_and_solas",
         area,
         10,
         460,
         () -> {
            if (p8Knight != null && !p8Knight.isRemoved()) {
               p8Knight.discard();
            }

            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");

            for (ServerPlayer p : List.of(a, b)) {
               QuestService.state(p).quests.remove("prelude/sep_final_trial");
               QuestService.saveSiteState(p);
            }

            eventCenter = WorldEventPerfBridge.startAuditRally(server, "witch_raid", 910002L);
            placeAtPos(a, eventCenter, 120.0, 0.0);
            placeAtPos(b, eventCenter, -3.0, 0.0);
            placeAtPos(c, eventCenter, 3.0, 0.0);
            clearCombat(b);
            clearCombat(c);
            p8BContributed = false;
            p8CContributed = false;
         },
         () -> {
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            b.setHealth(b.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            if (!Spars.hasActive(b) && !FightGroups.inPrivateArena(b) && !"joined".equals(str(view("B"), "eventMember"))) {
               cmdOnce("p8b_join_b", "B", "cmd cloverevent join");
            }

            if (!Spars.hasActive(c) && !FightGroups.inPrivateArena(c) && !"joined".equals(str(view("C"), "eventMember"))) {
               cmdOnce("p8b_join_c", "C", "cmd cloverevent join");
            }

            List<Mob> witches = liveEventMobs(eventCenter);
            if (witches.isEmpty()) {
               lastDiag = "bSpar="
                  + Spars.hasActive(b)
                  + " bArena="
                  + FightGroups.inPrivateArena(b)
                  + " evB="
                  + str(view("B"), "eventMember")
                  + " evC="
                  + str(view("C"), "eventMember")
                  + " evKind="
                  + str(view("C"), "eventKind");
               return false;
            } else {
               boolean allTransient = witches.stream().noneMatch(Entity::shouldBeSaved);
               c.lookAt(Anchor.EYES, witches.getFirst().getEyePosition());
               return allTransient
                  && "witch_raid".equals(str(view("C"), "eventKind"))
                  && "joined".equals(str(view("B"), "eventMember"))
                  && "joined".equals(str(view("C"), "eventMember"));
            }
         }
      );
      captureStep("C", area, "phase8_C_solas_witch_raid");
      step(
         "p8b_witch_raid_complete_and_private_crates",
         area,
         20,
         600,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            ServerPlayer c = player("C");
            b.setHealth(b.getMaxHealth());
            c.setHealth(c.getMaxHealth());
            String token = Long.toString(910002L);
            if (RoadTrinkets.of(b).chests().containsKey(token) && RoadTrinkets.of(c).chests().containsKey(token)) {
               WorldEventPerfBridge.clear();
               return RoadTrinkets.of(b).chests().containsKey(token)
                  && RoadTrinkets.of(c).chests().containsKey(token)
                  && !RoadTrinkets.of(a).chests().containsKey(token);
            } else {
               List<Mob> witches = liveEventMobs(eventCenter);

               for (int i = 0; i < witches.size(); i++) {
                  Mob w = witches.get(i);
                  w.invulnerableTime = 0;
                  ServerPlayer hitter = !p8BContributed ? b : (!p8CContributed ? c : (i % 2 == 0 ? b : c));
                  w.hurtServer(hage(), hage().damageSources().playerAttack(hitter), w.getMaxHealth() * 8.0F);
                  if (hitter == b) {
                     p8BContributed = true;
                  } else {
                     p8CContributed = true;
                  }
               }

               return false;
            }
         }
      );
   }

   private static void haltForRestart() {
      finished = true;
      Map<String, Object> snap = new LinkedHashMap<>();
      snap.put("checks", CHECKS);
      snap.put("checkAreas", CHECK_AREAS);
      snap.put("metrics", METRICS);
      snap.put("idleCost", idleCost);
      snap.put("busyCost", busyCost);
      snap.put("boughtOutfitId", boughtOutfitId);
      snap.put("expectedWalletAfterBuy", expectedWalletAfterBuy);
      snap.put("p3RaceColorsTested", p3RaceColorsTested);
      snap.put("p3WitchRaceMark", p3WitchRaceMark);
      snap.put("p5ExpectedTrainUnspent", p5ExpectedTrainUnspent);
      snap.put("p5ExpectedSkillBudget", p5ExpectedSkillBudget);
      snap.put("p5RefundBook", p5RefundBook);
      snap.put("preRestartTotalAll", totalAll());
      snap.put("offlineRel", offlineRel);
      snap.put("offlineShaPre", offlineShaPre);
      writeJson(coordDir.resolve("restart.json"), snap);
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", allPassed() ? "passed" : "failed");
      report.put("phase", "before_restart");
      report.put("passed", countPassed());
      report.put("total", CHECKS.size());
      report.put("checks", CHECKS);
      writeServerReport(report);
      server.halt(false);
   }

   private static void finishFinal(boolean normal) {
      finished = true;
      writeSignal("done", "ok");
      boolean passed = normal && allPassed();
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", passed ? "passed" : "failed");
      report.put("passed", countPassed());
      report.put("total", CHECKS.size());
      report.put("checks", CHECKS);
      report.put("areas", CHECK_AREAS);
      report.put("metrics", METRICS);
      writeServerReport(report);
      writeMarkdownReport(passed);
      server.halt(false);
   }

   private static void writeServerReport(Map<String, Object> report) {
      String outProp = System.getProperty("blockclover.serverAuditOutput", "audit/server-audit.json");
      writeJson(Path.of(outProp), report);
   }

   private static void writeMarkdownReport(boolean passed) {
      StringBuilder sb = new StringBuilder();
      sb.append("# December 10 Wave 2 Combined Multiplayer Test Report (`runWaveQa`)\n\n");
      sb.append("- **Overall Status:** ")
         .append(passed ? "**PASSED**" : "**FAILED**")
         .append(" (")
         .append(countPassed())
         .append("/")
         .append(CHECKS.size())
         .append(" checks passed)\n");
      sb.append("- **Clients:** `WaveQaA` (plain), `WaveQaB` (plain), `WaveQaC` (Solas active: ")
         .append(METRICS.getOrDefault("client_c_solas_active", false))
         .append(")\n\n");
      sb.append("## Pass Table\n\n");
      sb.append("| Area | Check | Result |\n|---|---|---|\n");

      for (Entry<String, Object> e : CHECKS.entrySet()) {
         sb.append("| `")
            .append(CHECK_AREAS.getOrDefault(e.getKey(), ""))
            .append("` | `")
            .append(e.getKey())
            .append("` | ")
            .append(e.getValue())
            .append(" |\n");
      }

      sb.append("\n## Cost vs `docs/dev/SERVER_HOSTING.md`\n\n");
      sb.append(
         "| Window | Tick Mean (ms) | p95 (ms) | p99 (ms) | Max (ms) | >50 ms | Encoded KB/s/p | `blockclover:*` KB/s/p | Waypoint KB/s/p | Netty TCP KB/s/p |\n"
      );
      sb.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
      appendCostRow(sb, "Idle (3 clients)", idleCost);
      appendCostRow(sb, "Busy (3 clients)", busyCost);
      sb.append(
         "\nReference baselines (`SERVER_HOSTING.md` / `SERVER_PERFORMANCE_2026-12-10.md`): 20p Sweep 2 = `3.29–4.12 ms/tick` (0 > 50 ms), 100p spread = `13.1–14.4 ms/tick`, Block Clover mod own total `<= 1.5 ms/tick` at 50–100p, `incompleteChunkFutures = 0`.\n"
      );

      try {
         Files.writeString(coordDir.resolve("WAVE_REPORT.md"), sb.toString());
      } catch (IOException var4) {
         throw new UncheckedIOException(var4);
      }
   }

   private static void appendCostRow(StringBuilder sb, String label, Map<String, Object> c) {
      if (c != null && !c.isEmpty()) {
         sb.append(
            String.format(
               Locale.ROOT,
               "| %s | %.2f | %.2f | %.2f | %.2f | %d | %.2f | %.2f | %.3f | %.2f |\n",
               label,
               dbl(c, "tickMeanMs"),
               dbl(c, "tickP95Ms"),
               dbl(c, "tickP99Ms"),
               dbl(c, "tickMaxMs"),
               (int)dbl(c, "ticksOver50Ms"),
               dbl(c, "encodedKBpsPerPlayer"),
               dbl(c, "modKBpsPerPlayer"),
               dbl(c, "waypointKBpsPerPlayer"),
               dbl(c, "tcpKBpsPerPlayer")
            )
         );
      }
   }

   private static void installTcpProbes() {
      for (String role : ROLES) {
         ServerPlayer p = player(role);
         if (p != null && p.connection != null) {
            Channel channel = p.connection.getConnection().channel();
            if (channel != null && channel.pipeline().get("blockclover_wave_tcp") == null) {
               channel.pipeline().addFirst("blockclover_wave_tcp", new ChannelOutboundHandlerAdapter() {
                  public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                     if (WaveServerAudit.samplingCost && msg instanceof ByteBuf buf) {
                        WaveServerAudit.tcpOutboundBytes.add(buf.readableBytes());
                     }

                     ctx.write(msg, promise);
                  }
               });
            }
         }
      }
   }

   private static void loadManifest() {
      Path p = coordDir.resolve("dec9-manifest.json");
      if (Files.exists(p)) {
         try {
            Map<String, Object> m = (Map<String, Object>)GSON.fromJson(Files.readString(p), MAP_TYPE);
            offlineRel = String.valueOf(m.getOrDefault("offline_player_rel", ""));
            offlineShaPre = String.valueOf(m.getOrDefault("offline_player_sha256", ""));
            List<ChunkPos> chunks = new ArrayList<>();
            Object raw = m.get("hage_fixture_chunks");
            if (raw instanceof List) {
               for (Object item : (List)raw) {
                  if (item instanceof List<?> pair && pair.size() == 2) {
                     chunks.add(new ChunkPos(((Number)pair.get(0)).intValue(), ((Number)pair.get(1)).intValue()));
                  }
               }
            }

            fixtureChunks = List.copyOf(chunks);
         } catch (IOException var8) {
            throw new UncheckedIOException(var8);
         }
      }
   }

   private static void loadRestartState() {
      try {
         restartState = (Map<String, Object>)GSON.fromJson(Files.readString(coordDir.resolve("restart.json")), MAP_TYPE);
         if (restartState.get("checks") instanceof Map<?, ?> m) {
            m.forEach((k, v) -> CHECKS.put(String.valueOf(k), v));
         }

         if (restartState.get("checkAreas") instanceof Map<?, ?> m) {
            m.forEach((k, v) -> CHECK_AREAS.put(String.valueOf(k), String.valueOf(v)));
         }

         if (restartState.get("metrics") instanceof Map<?, ?> m) {
            m.forEach((k, v) -> METRICS.put(String.valueOf(k), v));
         }

         if (restartState.get("idleCost") instanceof Map<?, ?> m) {
            idleCost = (Map<String, Object>)m;
         }

         if (restartState.get("busyCost") instanceof Map<?, ?> m) {
            busyCost = (Map<String, Object>)m;
         }

         boughtOutfitId = String.valueOf(restartState.getOrDefault("boughtOutfitId", ""));
         expectedWalletAfterBuy = ((Number)restartState.getOrDefault("expectedWalletAfterBuy", 0)).longValue();
         p3RaceColorsTested = Boolean.TRUE.equals(restartState.get("p3RaceColorsTested"));
         p3WitchRaceMark = String.valueOf(restartState.getOrDefault("p3WitchRaceMark", ""));
         p5ExpectedTrainUnspent = ((Number)restartState.getOrDefault("p5ExpectedTrainUnspent", 0)).intValue();
         p5ExpectedSkillBudget = ((Number)restartState.getOrDefault("p5ExpectedSkillBudget", 0)).intValue();
         p5RefundBook = String.valueOf(restartState.getOrDefault("p5RefundBook", ""));
         offlineRel = String.valueOf(restartState.getOrDefault("offlineRel", offlineRel));
         offlineShaPre = String.valueOf(restartState.getOrDefault("offlineShaPre", offlineShaPre));
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static Map<String, Integer> restartTotalAll() {
      Map<String, Integer> out = new TreeMap<>();
      if (restartState.get("preRestartTotalAll") instanceof Map<?, ?> m) {
         m.forEach((k, v) -> out.put(String.valueOf(k), ((Number)v).intValue()));
      }

      return out;
   }

   private static Map<String, Object> summarizeCost(
      String name, long[] rawNanos, int count, Map<String, PerfTraffic.Traffic> traffic, long tcpBytes, int players
   ) {
      long[] sorted = Arrays.copyOf(rawNanos, count);
      Arrays.sort(sorted);
      double meanMs = Arrays.stream(sorted).average().orElse(0.0) / 1000000.0;
      double p95Ms = sorted[Math.min(count - 1, (int)Math.ceil(count * 0.95) - 1)] / 1000000.0;
      double p99Ms = sorted[Math.min(count - 1, (int)Math.ceil(count * 0.99) - 1)] / 1000000.0;
      double maxMs = sorted[count - 1] / 1000000.0;
      int over50 = 0;

      for (long ns : sorted) {
         if (ns > 50000000L) {
            over50++;
         }
      }

      double seconds = count / 20.0;
      long totalBytes = 0L;
      long totalPackets = 0L;
      long modBytes = 0L;
      long waypointBytes = 0L;

      for (Entry<String, PerfTraffic.Traffic> e : traffic.entrySet()) {
         String k = e.getKey();
         long b = e.getValue().encodedBytes();
         long pk = e.getValue().packets();
         totalBytes += b;
         totalPackets += pk;
         if (k.contains("blockclover")) {
            modBytes += b;
         }

         if (k.contains("waypoint")) {
            waypointBytes += b;
         }
      }

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("window", name);
      out.put("ticks", count);
      out.put("players", players);
      out.put("tickMeanMs", round2(meanMs));
      out.put("tickP95Ms", round2(p95Ms));
      out.put("tickP99Ms", round2(p99Ms));
      out.put("tickMaxMs", round2(maxMs));
      out.put("ticksOver50Ms", over50);
      out.put("totalPackets", totalPackets);
      out.put("totalEncodedBytes", totalBytes);
      out.put("modEncodedBytes", modBytes);
      out.put("waypointEncodedBytes", waypointBytes);
      out.put("encodedKBpsPerPlayer", round2(totalBytes / 1024.0 / seconds / players));
      out.put("modKBpsPerPlayer", round2(modBytes / 1024.0 / seconds / players));
      out.put("waypointKBpsPerPlayer", round3(waypointBytes / 1024.0 / seconds / players));
      out.put("tcpOutboundBytes", tcpBytes);
      out.put("tcpKBpsPerPlayer", round2(tcpBytes / 1024.0 / seconds / players));
      return out;
   }

   private static long readLatestIncompleteChunkFutures() {
      Path perfDir = Path.of("logs/blockclover-perf");
      if (!Files.isDirectory(perfDir)) {
         return 0L;
      } else {
         try {
            long var11;
            try (Stream<Path> stream = Files.list(perfDir)) {
               Path newest = stream.filter(p -> p.getFileName().toString().endsWith(".json")).max((a, b) -> {
                  try {
                     return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b));
                  } catch (IOException var3x) {
                     return 0;
                  }
               }).orElse(null);
               if (newest == null) {
                  return 0L;
               }

               Map<String, Object> doc = (Map<String, Object>)GSON.fromJson(Files.readString(newest), MAP_TYPE);
               var11 = doc.get("incompleteChunkFutures") instanceof Number n ? n.longValue() : 0L;
            }

            return var11;
         } catch (IOException var9) {
            return 0L;
         }
      }
   }

   private static List<String> pickLearnableNodes(ServerPlayer player, String book, int count) {
      SkillTreeDef.Tree tree = SkillTrees.get(book);
      if (tree == null) {
         throw new IllegalStateException("Missing skill tree for book: " + book);
      } else {
         SkillTreeRules.BuildContext ctx = CloverSkills.contextOf(player, book, CloverSkills.saveOf(player).bankedPoints());
         SkillTreeRules.BuildState build = SkillTreeRules.emptyBuild(ctx);
         List<String> picked = new ArrayList<>();

         for (int pass = 0; pass < count; pass++) {
            String next = null;

            for (SkillTreeDef.Node node : tree.nodes()) {
               if (!picked.contains(node.id()) && SkillTreeRules.canAllocate(tree, build, node.id()).ok()) {
                  next = node.id();
                  break;
               }
            }

            if (next == null) {
               throw new IllegalStateException("Could not find " + count + " learnable nodes in " + book + "; got " + picked);
            }

            picked.add(next);
            build = new SkillTreeRules.BuildState(build.level(), build.milestones(), build.pages(), build.banked(), List.copyOf(picked));
         }

         return picked;
      }
   }

   private static void setupCombatKit(ServerPlayer p, String book, int level) {
      CloverGrimoires.Book grimoire = CloverGrimoires.book(book);
      CloverPlayerGrimoire.acquire(p, grimoire);
      CloverPlayerGrimoire.bind(p, grimoire);
      CloverStats.setLevel(p, level);
      p.setHealth(p.getMaxHealth());
   }

   private static void seedHoldings(ServerPlayer p, List<RoadTrinkets.Owned> trinkets, List<String> food) {
      p.setData(
         CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(Map.of(), Map.of(), List.copyOf(trinkets), LootRules.Counters.ZERO, Map.of(), List.of())
      );
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, food));
      CloverFarming.basketChanged(p);
   }

   private static Map<String, Integer> totalAll() {
      Map<String, Integer> out = new TreeMap<>();

      for (String role : ROLES) {
         ServerPlayer p = player(role);
         if (p != null) {
            Set<String> seenIds = new HashSet<>();

            for (RoadTrinkets.Owned o : RoadTrinkets.of(p).pieces()) {
               if (!seenIds.add(o.id())) {
                  out.merge("DUPLICATE:" + o.id(), 1, Integer::sum);
               }

               out.merge(o.id() + "/" + o.base() + "/" + o.rarity() + "/" + o.bound(), 1, Integer::sum);
            }

            ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions().forEach(item -> out.merge("food:" + item, 1, Integer::sum));
            TradeService.state(p).owed().forEach(f -> out.merge("food:" + f.item(), f.count(), Integer::sum));
         }
      }

      return out;
   }

   private static boolean allClientsSeeCosmetics(ServerPlayer subject, String outfit, String robe, String squad, String glyphHex, boolean checkHeadOnBC) {
      return clientSeesCosmetics(view("A"), subject, outfit, robe, squad, glyphHex, false)
         && clientSeesCosmetics(view("B"), subject, outfit, robe, squad, glyphHex, checkHeadOnBC)
         && clientSeesCosmetics(view("C"), subject, outfit, robe, squad, glyphHex, checkHeadOnBC);
   }

   private static boolean clientSeesCosmetics(
      Map<String, Object> v, ServerPlayer subject, String outfit, String robe, String squad, String glyphHex, boolean checkHead
   ) {
      String u = subject.getUUID().toString();
      if (v.get("appearances") instanceof Map<?, ?> apps && apps.get(u) instanceof Map<?, ?> row) {
         boolean appOk = outfit.equals(String.valueOf(row.get("outfit")))
            && robe.equals(String.valueOf(row.get("squadRobe")))
            && squad.equals(String.valueOf(row.get("squad")));
         boolean tabOk = glyphHex.equals(mapStr(v, "tabGlyphs", subject.getPlainTextName()))
            && ("royal:" + squad).equals(mapStr(v, "tabListStatuses", subject.getPlainTextName()));
         boolean headOk = !checkHead || glyphHex.equals(mapStr(v, "headGlyphs", Integer.toString(subject.getId())));
         return appOk && tabOk && headOk;
      } else {
         return false;
      }
   }

   private static String blockId(ServerLevel level, int x, int y, int z) {
      return BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).toString();
   }

   private static String appearanceField(Map<String, Object> v, UUID playerId, String field) {
      if (v.get("appearances") instanceof Map<?, ?> apps && apps.get(playerId.toString()) instanceof Map<?, ?> row) {
         Object val = row.get(field);
         return val == null ? "" : String.valueOf(val);
      } else {
         return "";
      }
   }

   private static String[] findRetiredSkillTarget() {
      SkillTreeDef.Tree luck = SkillTrees.get("luck");
      if (luck != null && !luck.retired().isEmpty()) {
         return luck.retired("brake_step") != null ? new String[]{"luck", "brake_step"} : new String[]{"luck", luck.retired().getFirst().id()};
      } else {
         for (String book : SkillTrees.BOOKS) {
            SkillTreeDef.Tree tree = SkillTrees.get(book);
            if (tree != null && !tree.retired().isEmpty()) {
               return new String[]{book, tree.retired().getFirst().id()};
            }
         }

         return new String[]{"", ""};
      }
   }

   private static boolean chatHasGlyph(Map<String, Object> v, String marker, String hex) {
      for (String entry : list(v, "waveChatGlyphs")) {
         if (entry.contains(marker) && entry.endsWith("|" + hex)) {
            return true;
         }
      }

      return false;
   }

   private static List<Mob> liveEventMobs(Vec3 center) {
      if (center == null) {
         return List.of();
      } else {
         AABB box = AABB.ofSize(center, 112.0, 64.0, 112.0);
         return hage().getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && !m.isRemoved() && !m.shouldBeSaved() && FightGroups.isPublic(m));
      }
   }

   private static void placeAtPos(ServerPlayer p, Vec3 base, double dx, double dz) {
      Vec3 target = base.add(dx, 0.0, dz);
      Vec3 ground = SiteGround.near(hage(), target, 4);
      if (ground == null) {
         ground = target;
      }

      p.teleportTo(hage(), ground.x, ground.y, ground.z, Set.of(), 0.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static void clearCombat(ServerPlayer p) {
      p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
   }

   private static void runConsole(String cmdLine) {
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmdLine);
   }

   private static ServerLevel hage() {
      return server.getLevel(HageWorld.LEVEL);
   }

   private static ServerPlayer player(String role) {
      return server.getPlayerList().getPlayerByName("WaveQa" + role);
   }

   private static void captureStep(String role, String area, String name) {
      step("capture_" + name, area, 5, 240, () -> cmd(role, "capture " + name), () -> list(view(role), "captures").contains(name));
   }

   private static void step(String name, String area, int min, int max, Runnable act, BooleanSupplier ok) {
      STEPS.add(new WaveServerAudit.Step(name, area, min, max, act, ok));
   }

   private static void cmdOnce(String tag, String role, String line) {
      if (STEP_SENT.add(tag)) {
         cmd(role, line);
      }
   }

   private static void cmd(String role, String line) {
      try {
         Files.writeString(coordDir.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static Map<String, Object> view(String role) {
      Path f = coordDir.resolve("view_" + role + ".json");
      if (!Files.exists(f)) {
         return Map.of();
      } else {
         try {
            Map<String, Object> m = (Map<String, Object>)GSON.fromJson(Files.readString(f), MAP_TYPE);
            return m == null ? Map.of() : m;
         } catch (Exception var3) {
            return Map.of();
         }
      }
   }

   private static String briefViews() {
      StringBuilder sb = new StringBuilder();

      for (String r : ROLES) {
         Map<String, Object> v = view(r);
         sb.append(r)
            .append("{conn=")
            .append(v.get("connected"))
            .append(",fl=")
            .append(v.get("fightingLevel"))
            .append(",tag=")
            .append(v.get("fightingTagText"))
            .append(",gh=")
            .append(v.get("ghostIds"))
            .append(",ev=")
            .append(v.get("eventKind"))
            .append("/")
            .append(v.get("eventMember"))
            .append(",tr=")
            .append(v.get("tradeOutcomeKind"))
            .append(":")
            .append(v.get("tradeOutcomeReason"))
            .append(",day=")
            .append(v.get("storyDay"))
            .append(",sk=")
            .append(v.get("skillNodes"))
            .append("/")
            .append(v.get("skillRefusal"))
            .append(",sr=")
            .append(v.get("statResetResult"))
            .append("} ");
      }

      return sb.toString().trim();
   }

   private static String journal() {
      Path f = server.getWorldPath(LevelResource.ROOT).resolve("blockclover/trades/journal.json");
      if (!Files.exists(f)) {
         return "[]";
      } else {
         try {
            return Files.readString(f).trim();
         } catch (IOException var2) {
            throw new UncheckedIOException(var2);
         }
      }
   }

   private static void writeSignal(String name, String value) {
      try {
         Files.writeString(coordDir.resolve(name), value);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void writeJson(Path path, Object value) {
      try {
         Files.createDirectories(path.getParent());
         Files.writeString(path, GSON.toJson(value) + "\n");
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static boolean hasAnyFile(Path dir) {
      try {
         boolean var2;
         try (Stream<Path> s = Files.walk(dir)) {
            var2 = s.anyMatch(x$0 -> Files.isRegularFile(x$0));
         }

         return var2;
      } catch (IOException var6) {
         return false;
      }
   }

   private static String sha256(Path file) {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
         return HexFormat.of().formatHex(digest);
      } catch (Exception var2) {
         return "";
      }
   }

   private static boolean allPassed() {
      return !CHECKS.isEmpty() && CHECKS.values().stream().allMatch("pass"::equals);
   }

   private static long countPassed() {
      return CHECKS.values().stream().filter("pass"::equals).count();
   }

   private static boolean bool(Map<String, Object> m, String key) {
      return Boolean.TRUE.equals(m.get(key));
   }

   private static int intVal(Map<String, Object> m, String key) {
      return m.get(key) instanceof Number n ? n.intValue() : 0;
   }

   private static double dbl(Map<String, Object> m, String key) {
      return m.get(key) instanceof Number n ? n.doubleValue() : 0.0;
   }

   private static String str(Map<String, Object> m, String key) {
      Object v = m.get(key);
      return v == null ? "" : String.valueOf(v);
   }

   private static String mapStr(Map<String, Object> m, String mapKey, String entryKey) {
      if (m.get(mapKey) instanceof Map<?, ?> sub) {
         Object v = sub.get(entryKey);
         return v == null ? "" : String.valueOf(v);
      } else {
         return "";
      }
   }

   private static List<String> list(Map<String, Object> m, String key) {
      if (!(m.get(key) instanceof List<?> items)) {
         return List.of();
      } else {
         ArrayList out = new ArrayList(items.size());

         for (Object o : items) {
            out.add(String.valueOf(o));
         }

         return out;
      }
   }

   private static List<Integer> intList(Map<String, Object> m, String key) {
      if (m.get(key) instanceof List<?> items) {
         ArrayList out = new ArrayList(items.size());

         for (Object o : items) {
            if (o instanceof Number n) {
               out.add(n.intValue());
            }
         }

         return out;
      } else {
         return List.of();
      }
   }

   private static double round2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static double round3(double v) {
      return Math.round(v * 1000.0) / 1000.0;
   }

   private record Step(String name, String area, int min, int max, Runnable act, BooleanSupplier ok) {
   }
}
