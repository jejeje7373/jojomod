package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.HitFeelPairAudit;
import com.blockclover.combat.MagnaDashPvpAudit;
import com.blockclover.combat.clash.ClashLoadAudit;
import com.blockclover.cutscene.SceneCameraAudit;
import com.blockclover.economy.OutfitHeadwearPairAudit;
import com.blockclover.encounter.LocatorPolicyAudit;
import com.blockclover.encounter.LocatorPolicyBench;
import com.blockclover.farming.StoveGhostsAudit;
import com.blockclover.party.PartyServerAudit;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.skill.SkillPerfServerBench;
import com.blockclover.skill.SkillSaveAndSwitchServerAudit;
import com.blockclover.skill.SkillTwoPlayerServerAudit;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.WitchRaidPairAudit;
import com.blockclover.worldevent.WorldEventServerAudit;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class ServerSmokeAudit {
   private static final boolean JOIN = Boolean.parseBoolean(System.getenv("CLOVER_SERVER_QA_JOIN"));
   private static final int JOIN_TICKS = 24000;
   private static final List<String> JOIN_LOG = new ArrayList<>();
   private static boolean joinedHeld;
   private static boolean leftRolled;
   private static final boolean ENABLED = Boolean.getBoolean("blockclover.serverAudit");
   private static final int TICKS = 100;
   private static final long START = System.nanoTime();
   private static int ticks = -1;
   private static boolean finished;
   private static BossBarPartyAudit bossBars;

   private ServerSmokeAudit() {
   }

   public static void register() {
      if (!MapUpdateAudit.registerIfRequested()) {
         if (ENABLED) {
            if (Boolean.parseBoolean(System.getenv("CLOVER_QA_WAVE"))) {
               WaveServerAudit.register();
            } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_STATUS_LABELS"))) {
               StatusLabelServerAudit.register();
            } else if (!MapFormerVoidAudit.registerIfRequested()) {
               if (Boolean.parseBoolean(System.getenv("CLOVER_QA_EVENT_POPULATION"))) {
                  EventPopulationAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SCROLL_REWARDS"))) {
                  ScrollRewardAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_WILD_MOB_PVP"))) {
                  WildMobPvpAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_PERSONAL_FIGHTS"))) {
                  PersonalFightServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_FIGHT_LOAD"))) {
                  FightGroupLoadAudit.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_SERVER_LOAD"))) {
                  MixedServerLoad.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_SPREAD_LOAD"))) {
                  SpreadServerLoad.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_WAVE_BENCH"))) {
                  WaveFeatureBench.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_WAVE_300"))) {
                  WaveCost300Bench.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_SPAWNING_AUDIT"))) {
                  NaturalSpawningAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_PUBLIC_EVENTS"))) {
                  if (Boolean.parseBoolean(System.getenv("CLOVER_QA_WITCH_RAID_FULL"))) {
                     WitchRaidPairAudit.register();
                  } else {
                     WorldEventServerAudit.register();
                  }
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SCALING_COHORTS"))) {
                  GroupScalingCohortAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_GROUP_SCALING"))) {
                  GroupScalingServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SCENE_CAMERA"))) {
                  SceneCameraAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_STOVE_GHOSTS"))) {
                  StoveGhostsAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_PARTIES"))) {
                  PartyServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_TRADE"))) {
                  TradeServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_TRADE_TWO"))) {
                  TradeTwoClientServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_STORY_DAYS"))) {
                  StoryDaysServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_QUEST_COUNTS_WAYPOINTS"))) {
                  QuestCountsWaypointsServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_MARS_HARPE_AIR"))) {
                  MarsHarpeAirServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_WARNING_GLIDE"))) {
                  WarningGlideServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_LOTUS_CROSS_PVP"))) {
                  LotusCrossPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_HEATH_FANG_PVP"))) {
                  HeathFangPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_DEFAULT_DODGE_PVP"))) {
                  DefaultDodgePvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_REGEN_MELEE_PVP"))) {
                  RegenMeleePvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_KAMA_PVP"))) {
                  KamaitachiPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SEKKE_LIZARD_PVP"))) {
                  SekkeLizardPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_HEALTH_BARS_MULTI"))) {
                  HealthBarsMultiServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SOCIAL_UI_WAVE2"))) {
                  SocialUiWave2ServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_LUCK_MODES_MULTI"))) {
                  LuckModesMultiServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_ASTA_WAVE2_PVP"))) {
                  AstaWave2PvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_REVCHI_BINDING_PVP"))) {
                  RevchiBindingPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_FLOWERFIELD_PVP"))) {
                  MimosaFlowerfieldPvpServerAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_MAGNA_DASH_PVP"))) {
                  MagnaDashPvpAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_GRIMOIRE_DEDICATED"))) {
                  GrimoireDedicatedAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_OUTFIT_HEADWEAR"))) {
                  OutfitHeadwearPairAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_HIT_FEEL_PAIR"))) {
                  HitFeelPairAudit.register();
               } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_RELIC_PARTY"))) {
                  RelicPartyServerAudit.register();
               } else if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_TWO_PLAYER"))) {
                  ServerSkillTwoPlayerDirector.register();
               } else {
                  if (Boolean.parseBoolean(System.getenv("CLOVER_QA_BOSS_BARS"))) {
                     bossBars = new BossBarPartyAudit();
                  }

                  PerfCommandAudit.register();
                  NeoForge.EVENT_BUS.addListener(ServerSmokeAudit::onServerStarted);
                  NeoForge.EVENT_BUS.addListener(ServerSmokeAudit::onServerTick);
                  if (JOIN) {
                     NeoForge.EVENT_BUS.addListener(PlayerLoggedInEvent.class, e -> {
                        joinedHeld = e.getEntity() instanceof ServerPlayer p && CloverRaceRoll.held(p);
                        JOIN_LOG.add("tick " + ticks + " joined, held " + joinedHeld + ", " + CloverStats.stats(e.getEntity()));
                     });
                     NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> {
                        leftRolled = joinedHeld && CloverStats.rollDone(e.getEntity());
                        JOIN_LOG.add("tick " + ticks + " left in " + e.getEntity().level().dimension().identifier() + ", " + CloverStats.stats(e.getEntity()));
                     });
                  }
               }
            }
         }
      }
   }

   private static void onServerStarted(ServerStartedEvent event) {
      ticks = 0;
      if (JOIN) {
         Path data = event.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR);

         for (String file : List.of(".dat", ".dat_old")) {
            try {
               Files.deleteIfExists(data.resolve(UUIDUtil.createOfflinePlayerUUID("CloverQa") + file));
            } catch (IOException var5) {
               throw new UncheckedIOException(var5);
            }
         }
      }

      BlockClover.LOGGER.info("Server QA: started, waiting {} ticks", 100);
   }

   private static void onServerTick(Post event) {
      if (ticks >= 0 && !finished) {
         boolean barsDone = bossBars == null || bossBars.tick(event.getServer().overworld());
         if (++ticks >= 100 && barsDone && (!JOIN || leftRolled || ticks >= 24000)) {
            finished = true;
            MinecraftServer server = event.getServer();
            Map<String, Object> report = new LinkedHashMap<>();
            boolean passed = !JOIN || leftRolled;
            if (bossBars != null) {
               report.put("boss_bars", bossBars.report());
               passed &= bossBars.passed();
            }

            report.put("join", JOIN_LOG);
            report.put("dedicated", server.isDedicatedServer());
            report.put("keep_inventory", server.getGameRules().get(GameRules.KEEP_INVENTORY));
            report.put("ticks", ticks);
            report.put("seconds_since_mod_load", Math.round((System.nanoTime() - START) / 1.0E9));
            report.put(
               "mod_version",
               ModList.get()
                  .getMods()
                  .stream()
                  .filter(mod -> mod.getModId().equals("blockclover"))
                  .findFirst()
                  .map(mod -> mod.getVersion().toString())
                  .orElse("absent")
            );
            List<String> levels = new ArrayList<>();

            for (ServerLevel level : server.getAllLevels()) {
               levels.add(level.dimension().identifier().toString());
            }

            report.put("levels", levels);
            if (Boolean.parseBoolean(System.getenv("CLOVER_QA_PERF_COMMAND"))) {
               report.put("perf_operator_gate", PerfCommandAudit.operatorGate(server));
               report.put("locator_policy", LocatorPolicyAudit.run(server));
               report.put("locator_optimization", LocatorOptimizationAudit.run(server));
            }

            if (Boolean.parseBoolean(System.getenv("CLOVER_QA_LOCATOR_PROFILE"))) {
               report.put("locator_profile", LocatorPolicyBench.run(server));
            }

            if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_CLASH_PROFILE"))) {
               report.put("clash_profile", ClashLoadAudit.run(server));
            }

            if (CloverSkills.enabled()) {
               Map<String, Object> skillAudit = SkillTwoPlayerServerAudit.run(server);
               report.put("two_player_skills", skillAudit);
               if (!"passed".equals(skillAudit.get("status"))) {
                  passed = false;
               }
            }

            if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_SKILL_PERF"))) {
               Map<String, Object> perf = SkillPerfServerBench.run(server);
               report.put("skill_perf_bench", perf);
               if (!"passed".equals(perf.get("status"))) {
                  passed = false;
               }
            }

            if ("true".equalsIgnoreCase(System.getenv("CLOVER_QA_SKILL_SAVES"))) {
               Map<String, Object> saves = SkillSaveAndSwitchServerAudit.run(server);
               report.put("skill_saves_and_switch", saves);
               if (!"passed".equals(saves.get("status"))) {
                  passed = false;
               }
            }

            report.put("status", passed ? "passed" : "failed");

            try {
               Path output = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
               if (output.getParent() != null) {
                  Files.createDirectories(output.getParent());
               }

               Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
            } catch (Exception var8) {
               BlockClover.LOGGER.error("Server QA report", var8);
            }

            BlockClover.LOGGER.info("Server QA: {}, halting", report.get("status"));
            server.halt(false);
         }
      }
   }
}
