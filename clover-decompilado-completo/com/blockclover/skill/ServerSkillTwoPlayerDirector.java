package com.blockclover.skill;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverYunoCombat;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ConfigurationTask.Type;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import org.jspecify.annotations.Nullable;

public final class ServerSkillTwoPlayerDirector {
   private static final String USER_A = "CloverQaA";
   private static final String USER_B = "CloverQaB";
   private static final String ALLY_TEAM = "clover_2p_allies";
   private static final double ARENA_X = 16.5;
   private static final double ARENA_Y = -60.0;
   private static final double ARENA_Z = 16.5;
   private static final long MAX_WALL_NS = 720000000000L;
   private static final boolean SOLAS_PASS = "true".equalsIgnoreCase(System.getenv("CLOVER_QA_SOLAS_PASS"));
   private static final Path COORD_DIR = Path.of(
      System.getProperty("blockclover.qa.coordDir", System.getenv("CLOVER_QA_COORD_DIR") != null ? System.getenv("CLOVER_QA_COORD_DIR") : "coord")
   );
   private static final List<String> BOOKS = parseBooks(
      System.getProperty(
         "blockclover.qa.books", System.getenv("CLOVER_QA_BOOKS") != null ? System.getenv("CLOVER_QA_BOOKS") : "lotus,mimosa,noelle,heath,asta,mars"
      )
   );
   private static final boolean YUNO_ONLY = !SOLAS_PASS && BOOKS.equals(List.of("yuno"));
   private static final long STARTED_NS = System.nanoTime();
   private static final Map<String, Boolean> CHECKS = new LinkedHashMap<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();
   private static List<String> phases = List.of();
   private static int phaseIndex = -1;
   private static long phaseStartTick;
   private static boolean phaseEntered;
   private static boolean finished;
   private static boolean bLaunchSignaled;
   private static int dummyId = -1;
   private static int allyTickCounter;
   private static float allyStartHp;
   private static boolean guardObservedUp;
   private static float dodgeStartHp;
   private static float controlStartHp;
   private static boolean dodgeArrowFired;
   private static long luckPvpDodgeTick = -1L;
   private static long luckShowcaseDodgeTick = -1L;
   private static float luckPvpBHp;
   private static boolean luckPvpChecked;
   private static int revchiPvpStep;
   private static float revchiPvpBHp;
   private static Vec3 dodgeStartPos = Vec3.ZERO;
   private static boolean respecCombatLockTested;
   private static boolean respecResetTested;
   private static boolean respecRefusalChecked;
   private static long respecLearnedTick;
   private static boolean dimMovedToHage;
   private static boolean dimReturned;
   private static boolean reconnectSawLeave;
   private static boolean reconnectSawReturn;
   private static volatile boolean observerAtJoinGate;
   private static volatile boolean observerWardReady;
   private static float previousTickRate;
   private static final String COOLDOWN_PROBE = "magna_cinder_step";
   private static long cooldownProbeUntil;
   private static long probeCastTick;
   private static boolean respawnKilled;
   private static boolean respawnBack;
   public static final Map<String, ServerSkillTwoPlayerDirector.Showcase> SHOWCASES = Map.ofEntries(
      Map.entry("lotus", new ServerSkillTwoPlayerDirector.Showcase("twisted_stem", "lotus_smoke_garden")),
      Map.entry("sekke", new ServerSkillTwoPlayerDirector.Showcase("true_bore", "sekke_mana_blast")),
      Map.entry("noelle", new ServerSkillTwoPlayerDirector.Showcase("distant_bead", "noelle_sea_dragons_waterball")),
      Map.entry("heath", new ServerSkillTwoPlayerDirector.Showcase("rime_dial", "heath_rime_dial")),
      Map.entry("asta", new ServerSkillTwoPlayerDirector.Showcase("hilt_check", "asta_hilt_check")),
      Map.entry("mars", new ServerSkillTwoPlayerDirector.Showcase("set_the_edge", "mars_harpe")),
      Map.entry("mimosa", new ServerSkillTwoPlayerDirector.Showcase("seed_scratch", "mimosa_flowerbud_shot")),
      Map.entry("magna", new ServerSkillTwoPlayerDirector.Showcase("outer_seam", "magna_exploding_fireball")),
      Map.entry("revchi", new ServerSkillTwoPlayerDirector.Showcase("second_link", "revchi_iron_chain_binding")),
      Map.entry("luck", new ServerSkillTwoPlayerDirector.Showcase("dancing_heel", "luck_thunder_god_boots")),
      Map.entry("yuno", new ServerSkillTwoPlayerDirector.Showcase("shepherds_wind", "yuno_towering_tornado"))
   );
   private static boolean yunoCastAttempted;
   private static boolean yunoTransitionStarted;
   private static boolean yunoLogoutObserved;
   private static boolean yunoTransitionCleaned;
   private static boolean yunoSwapEquipped;
   private static ServerPlayer yunoKilledPlayer;
   private static int relayTargetId = -1;
   private static long castSignalTick = -1L;
   private static boolean castAccepted;
   private static String castRefusal = "";

   private ServerSkillTwoPlayerDirector() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerSkillTwoPlayerDirector::onServerStarted);
      NeoForge.EVENT_BUS.addListener(ServerSkillTwoPlayerDirector::onPlayerLogin);
      NeoForge.EVENT_BUS.addListener(ServerSkillTwoPlayerDirector::onPlayerLogout);
      NeoForge.EVENT_BUS.addListener(ServerSkillTwoPlayerDirector::onServerTick);
      NeoForge.EVENT_BUS.addListener(ServerSkillTwoPlayerDirector::onStartTracking);
   }

   static void configureObserverJoin(RegisterConfigurationTasksEvent event) {
      if (!SOLAS_PASS
         && currentPhase().equals("late_join_setup")
         && event.getListener() instanceof ServerConfigurationPacketListenerImpl listener
         && "CloverQaB".equals(listener.getOwner().name())) {
         event.register(new ConfigurationTask() {
            private final Type type = new Type(BlockClover.id("qa_wait_for_ward"));
            private int waited;

            public Type type() {
               return this.type;
            }

            public void start(Consumer<Packet<?>> send) {
               ServerSkillTwoPlayerDirector.observerAtJoinGate = true;
            }

            public boolean tick() {
               return ServerSkillTwoPlayerDirector.observerWardReady || ++this.waited > 120;
            }
         });
      }
   }

   private static List<String> parseBooks(String raw) {
      List<String> out = new ArrayList<>();

      for (String part : raw.split(",")) {
         String trimmed = part.trim().toLowerCase(Locale.ROOT);
         if (!trimmed.isEmpty() && SkillTrees.BOOKS.contains(trimmed)) {
            out.add(trimmed);
         }
      }

      return out.isEmpty() ? List.of("lotus", "mimosa", "noelle", "heath", "asta", "mars") : List.copyOf(out);
   }

   private static void onServerStarted(ServerStartedEvent event) {
      MinecraftServer server = event.getServer();
      CloverSkills.setRuntimeOverride(Boolean.TRUE);
      CloverSkills.syncAllOnline(server);
      Path pdata = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);

      for (String user : List.of("CloverQaA", "CloverQaB")) {
         for (String ext : List.of(".dat", ".dat_old")) {
            try {
               Files.deleteIfExists(pdata.resolve(UUIDUtil.createOfflinePlayerUUID(user) + ext));
            } catch (IOException var9) {
            }
         }
      }

      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule spawn_mobs false");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule immediate_respawn true");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule advance_time false");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule advance_weather false");
      ServerLevel arena = server.overworld();

      for (int dx = -9; dx <= 9; dx++) {
         for (int dz = -9; dz <= 18; dz++) {
            BlockPos floor = BlockPos.containing(16.5 + dx, -61.0, 16.5 + dz);
            arena.setBlockAndUpdate(floor, Blocks.GRASS_BLOCK.defaultBlockState());
         }
      }

      List<String> seq = new ArrayList<>();
      if (YUNO_ONLY) {
         seq.addAll(List.of("yuno_setup", "book_yuno", "yuno_book_swap", "yuno_transition_death", "yuno_transition_relog", "yuno_transition_dimension"));
      } else if (SOLAS_PASS) {
         seq.add("solas_setup");

         for (String book : BOOKS) {
            seq.add("solas_idle_" + book);
            seq.add("book_" + book);
         }
      } else {
         seq.add("late_join_setup");
         seq.add("late_join_verify");
         seq.add("visibility_filter");
         seq.add("combat_guard");
         seq.add("combat_dodge");
         seq.add("ally_heal_shield");
         seq.add("respec_between_two");
         seq.add("dim_change_mid_effect");
         seq.add("respawn_cooldown");
         seq.add("reconnect_mid_effect");

         for (String book : BOOKS) {
            seq.add("book_" + book);
            if ("magna".equals(book)) {
               seq.add("magna_flash_hit");
            }

            if ("luck".equals(book)) {
               seq.add("luck_pvp_dodge");
            }

            if ("revchi".equals(book)) {
               seq.add("revchi_pvp_reach");
            }

            if (Set.of("lotus", "heath", "asta", "mars").contains(book)) {
               seq.add("recast_" + book);
            }
         }
      }

      seq.add("done");
      phases = List.copyOf(seq);
      phaseIndex = 0;
      phaseEntered = false;

      try {
         Files.createDirectories(COORD_DIR);
         Files.writeString(COORD_DIR.resolve("server_ready.txt"), "ready\n");
      } catch (IOException var8) {
         FAILURES.add("coord_dir_init: " + var8);
      }

      log("ServerSkillTwoPlayerDirector ready (grimoireSkillTrees=" + CloverSkills.enabled() + ", solasPass=" + SOLAS_PASS + ", books=" + BOOKS + ")");
   }

   private static void onPlayerLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         String name = player.getPlainTextName();
         log("Player logged in: " + name + " (id=" + player.getId() + ", dim=" + player.level().dimension().identifier() + ")");
         if ("CloverQaA".equals(name) || "CloverQaB".equals(name)) {
            if (!"CloverQaB".equals(name) || !reconnectSawLeave) {
               stagePlayerAllProgress(player);
            }

            if ("CloverQaB".equals(name) && reconnectSawLeave) {
               reconnectSawReturn = true;
               checkCooldownProbe(player, "reconnect");
               ServerLevel overworld = player.level().getServer().overworld();
               teleport(player, overworld, 16.5, -60.0, 22.0, 180.0F, 5.0F);
               log("Client B reconnected mid-effect");
            }
         }
      }
   }

   private static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer tracker
         && event.getTarget() instanceof ServerPlayer target
         && "CloverQaB".equals(tracker.getPlainTextName())
         && "CloverQaA".equals(target.getPlainTextName())) {
         log(
            "B started tracking A at "
               + target.level().getGameTime()
               + ": cues="
               + CloverSkills.cuesVisibleTo(target, tracker).stream().map(SkillCueState::kind).toList()
         );
      }
   }

   private static void onPlayerLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         String name = player.getPlainTextName();
         log("Player logged out: " + name);
         if ("CloverQaB".equals(name) && currentPhase().equals("reconnect_mid_effect")) {
            reconnectSawLeave = true;
         }
      }
   }

   private static void onServerTick(Post event) {
      if (!finished && phaseIndex >= 0 && phaseIndex < phases.size()) {
         MinecraftServer server = event.getServer();
         ServerLevel overworld = server.overworld();
         long now = overworld.getGameTime();
         if (System.nanoTime() - STARTED_NS > 720000000000L) {
            FAILURES.add("server_timeout in phase " + currentPhase());
            writeReportAndHalt(server);
         } else {
            if (now % 200L == 0L) {
               server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
               server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "kill @e[type=minecraft:slime]");
            }

            ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
            ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
            String phase = currentPhase();
            if ("done".equals(phase)) {
               if (!phaseEntered) {
                  phaseEntered = true;
                  phaseStartTick = now;
                  writePhase("done");
               }

               if (hasAck("A", "done") && hasAck("B", "done") || now - phaseStartTick > 120L) {
                  writeReportAndHalt(server);
               }
            } else if ("yuno_setup".equals(phase)) {
               if (a != null) {
                  signalLaunchB();
                  if (hasSignal("b_at_title.txt")) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        writePhase(phase);
                     }

                     if (!hasSignal("connect_b.txt")) {
                        writeSignal("connect_b.txt");
                     }

                     if (b != null) {
                        advancePhase();
                     }
                  }
               }
            } else if ("late_join_setup".equals(phase)) {
               if (a != null) {
                  signalLaunchB();
                  if (hasSignal("b_at_title.txt")) {
                     if (!hasSignal("connect_b.txt")) {
                        writeSignal("connect_b.txt");
                     }

                     if (observerAtJoinGate) {
                        if (!phaseEntered) {
                           phaseEntered = true;
                           phaseStartTick = now;
                           previousTickRate = server.tickRateManager().tickrate();
                           String captureRate = System.getenv("CLOVER_QA_LATE_JOIN_CAPTURE_TPS");
                           if (captureRate != null) {
                              server.tickRateManager().setTickRate(Math.min(Float.parseFloat(captureRate), previousTickRate));
                           }

                           log("Late-join capture TPS=" + server.tickRateManager().tickrate() + " normal=" + previousTickRate);
                           teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 25.0F);
                           equipAndApplyNodes(a, "heath", List.of("biting_rime", "heel_prints", "clean_break", "rime_dial"));
                           CloverMana.fill(a);
                           clearCooldowns(a);
                           boolean castOk = CloverSkills.tryCastSkillMove(a, "heath_rime_dial");
                           check("late_join_a_staged_effect", castOk, "castOk=" + castOk);
                           writePhase("late_join_setup");
                        }

                        if (!observerWardReady) {
                           observerWardReady = CloverSkills.cuesVisibleTo(a, a).stream().anyMatch(cue -> "dial_ground".equals(cue.kind()));
                        }

                        if (b != null) {
                           advancePhase();
                        }
                     }
                  }
               }
            } else if ("solas_setup".equals(phase)) {
               if (a != null) {
                  if (!bLaunchSignaled) {
                     teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                     signalLaunchB();
                     writeSignal("connect_b.txt");
                  }

                  if (b != null) {
                     teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                     teleport(b, overworld, 20.3, -60.0, 19.3, 122.0F, 6.0F);
                     advancePhase();
                  }
               }
            } else {
               if ("yuno_transition_relog".equals(phase) && yunoTransitionStarted && b == null) {
                  yunoLogoutObserved = true;
               }

               if (a != null && (b != null || "reconnect_mid_effect".equals(phase))) {
                  if (phase.startsWith("solas_idle_")) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        runBookShowcaseEnter(overworld, a, b, phase.substring("solas_idle_".length()));
                        writePhase(phase);
                     }

                     if (bothAcked(phase) || now - phaseStartTick > 300L) {
                        advancePhase();
                     }
                  } else if ("late_join_verify".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                        teleport(b, overworld, 16.5, -60.0, 22.0, 180.0F, 5.0F);
                        check(
                           "server_late_join_party_filter",
                           CloverSkills.cuesVisibleTo(a, b).stream().anyMatch(c -> "dial_ground".equals(c.kind()))
                              && CloverSkills.cuesVisibleTo(a, b).stream().noneMatch(c -> "dial_friendly".equals(c.kind())),
                           "cuesToB=" + CloverSkills.cuesVisibleTo(a, b).stream().map(c -> c.kind() + "@" + c.until()).toList() + " now=" + now
                        );
                        writePhase("late_join_verify");
                     }

                     if (bothAcked("late_join_verify") || now - phaseStartTick > 400L) {
                        server.tickRateManager().setTickRate(previousTickRate);
                        check(
                           "normal_tick_rate_restored", server.tickRateManager().tickrate() == previousTickRate, "TPS=" + server.tickRateManager().tickrate()
                        );
                        advancePhase();
                     }
                  } else if (phase.startsWith("yuno_transition_") || "yuno_book_swap".equals(phase)) {
                     tickYunoLifecycle(phase, now, server, overworld, a, b);
                  } else if (phase.startsWith("recast_")) {
                     String book = phase.substring(7);
                     String move = SHOWCASES.get(book).move();
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        castSignalTick = -1L;
                        writePhase(phase);
                     }

                     if (now - phaseStartTick >= 35L && !hasSignal("ready_" + phase + ".txt")) {
                        boolean pageReady = switch (book) {
                           case "lotus" -> CloverLotusKit.cooldownLeft(a, move, 0.0F) <= 0.0F;
                           case "mars" -> CloverMarsKit.cooldownLeft(a, move, 0.0F) <= 0.0F;
                           default -> true;
                        };
                        if (pageReady && !CloverSkills.onCooldown(a, move) && CloverPages.free(a) && !CloverSkills.castOrChannelInProgress(a)) {
                           writeSignal("ready_" + phase + ".txt");
                        }
                     }

                     if (bothAcked(phase) || now - phaseStartTick > 800L) {
                        if (castSignalTick < 0L) {
                           check("server_" + phase, false, "no second request received");
                        }

                        advancePhase();
                     }
                  } else if ("magna_flash_hit".equals(phase)) {
                     if (!phaseEntered) {
                        if (CloverSkills.castOrChannelInProgress(a) || now < CloverCastService.readyAt(a.getUUID())) {
                           return;
                        }

                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                        teleport(b, overworld, 16.5, -60.0, 24.0, 180.0F, 0.0F);
                        CloverMana.fill(a);
                        phaseEntered = true;
                        phaseStartTick = now;
                        writePhase(phase);
                     }

                     if (now - phaseStartTick == 16L) {
                        check("magna_flash_cast_at_player", castPageById(a, "magna", "magna_exploding_fireball"), "Player B on the flight path");
                     }

                     if (bothAcked(phase) || now - phaseStartTick > 230L) {
                        check("magna_flash_player_struck", b.getHealth() < b.getMaxHealth(), "B health=" + b.getHealth());
                        advancePhase();
                     }
                  } else if ("luck_pvp_dodge".equals(phase)) {
                     if (!phaseEntered) {
                        if (CloverSkills.castOrChannelInProgress(a) || now < CloverCastService.readyAt(a.getUUID())) {
                           return;
                        }

                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                        teleport(b, overworld, 16.5, -60.0, 19.0, 180.0F, 4.0F);
                        b.setYHeadRot(180.0F);
                        equipAndApplyNodes(a, "luck", List.of("too_slow", "lightning_riposte"));
                        CloverMana.fill(a);
                        luckPvpDodgeTick = -1L;
                        luckPvpChecked = false;
                        castPageById(a, "luck", "luck_thunder_god_boots");
                        phaseEntered = true;
                        phaseStartTick = now;
                        writePhase(phase);
                     }

                     if (luckPvpDodgeTick < 0L && CloverLuckCombat.qaSnapshot(a).boots() && now - phaseStartTick >= 10L && CloverLuckCombat.defend(a, 2, 1, 0)) {
                        luckPvpDodgeTick = now;
                        luckPvpBHp = b.getHealth();
                     }

                     if (luckPvpDodgeTick >= 0L && now - luckPvpDodgeTick >= 1L && now - luckPvpDodgeTick <= 4L) {
                        b.swing(InteractionHand.MAIN_HAND);
                     }

                     if (luckPvpDodgeTick >= 0L && !luckPvpChecked && now - luckPvpDodgeTick == 8L) {
                        long readyLeft = CloverLuckCombat.dodgeReadyAt(a) - luckPvpDodgeTick;
                        check("luck_pvp_too_slow", readyLeft <= 16L, "dodge ready " + readyLeft + "t after the dodge (26 without Too Slow)");
                     }

                     if (luckPvpDodgeTick >= 0L && !luckPvpChecked && now - luckPvpDodgeTick >= 20L) {
                        luckPvpChecked = true;
                        float lost = luckPvpBHp - b.getHealth();
                        check("luck_pvp_lightning_riposte", lost >= 1.4F, "B lost " + lost + " HP (1.5 expected)");
                     }

                     if (luckPvpChecked && bothAcked(phase) || now - phaseStartTick > 300L) {
                        if (!luckPvpChecked) {
                           check("luck_pvp_dodge_ran", false, "boots=" + CloverLuckCombat.qaSnapshot(a).boots() + " dodgeTick=" + luckPvpDodgeTick);
                        }

                        advancePhase();
                     }
                  } else if ("revchi_pvp_reach".equals(phase)) {
                     if (!phaseEntered) {
                        if (CloverSkills.castOrChannelInProgress(a) || now < CloverCastService.readyAt(a.getUUID())) {
                           return;
                        }

                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                        teleport(b, overworld, 16.5, -60.0, 33.5, 180.0F, 0.0F);
                        equipAndApplyNodes(a, "revchi", List.of("long_shackle", "parting_cut"));
                        CloverMana.fill(a);
                        revchiPvpStep = 0;
                        castPageById(a, "revchi", "revchi_iron_chain_binding");
                        phaseEntered = true;
                        phaseStartTick = now;
                        writePhase(phase);
                     }

                     long age = now - phaseStartTick;
                     int impact = CloverRevchiKit.binding().impact();
                     if (revchiPvpStep == 0 && age == impact + 2) {
                        revchiPvpStep = 1;
                        check(
                           "revchi_pvp_long_shackle_binds_at_17", CloverRevchiCombat.qaIsBound(b), "B 17 blocks out, bound=" + CloverRevchiCombat.qaIsBound(b)
                        );
                     }

                     if (revchiPvpStep == 1 && age >= impact + 14) {
                        revchiPvpStep = 2;
                        teleport(a, overworld, 16.5, -60.0, 27.5, 0.0F, 4.0F);
                        revchiPvpBHp = b.getHealth();
                        check("revchi_pvp_ransom_cast", CloverSkills.tryCastSkillMove(a, "revchi_loose_end"), "Ransom on bound B");
                     }

                     if (revchiPvpStep == 2 && age >= impact + 24) {
                        revchiPvpStep = 3;
                        float lost = revchiPvpBHp - b.getHealth();
                        check(
                           "revchi_pvp_parting_cut",
                           lost >= 2.9F && CloverRevchiCombat.qaRendStacks(b) >= 1 && !CloverRevchiCombat.qaIsBound(b),
                           "B lost " + lost + " HP (3 expected), rend=" + CloverRevchiCombat.qaRendStacks(b)
                        );
                     }

                     if (revchiPvpStep == 3 && bothAcked(phase) || now - phaseStartTick > 300L) {
                        if (revchiPvpStep < 3) {
                           check("revchi_pvp_reach_ran", false, "step=" + revchiPvpStep);
                        }

                        advancePhase();
                     }
                  } else if (phase.startsWith("book_")) {
                     String bookx = phase.substring("book_".length());
                     if (!phaseEntered) {
                        if (CloverSkills.castOrChannelInProgress(a) || now < CloverCastService.readyAt(a.getUUID())) {
                           return;
                        }

                        phaseEntered = true;
                        phaseStartTick = now;
                        if (!SOLAS_PASS) {
                           runBookShowcaseEnter(overworld, a, b, bookx);
                        }

                        writePhase(phase);
                     }

                     if (!hasSignal("server_ready_" + phase + ".txt")
                        && now - phaseStartTick >= 4L
                        && CloverPages.free(a)
                        && !CloverSkills.castOrChannelInProgress(a)
                        && ("asta".equals(bookx) || !CloverModeService.active(a.getUUID()))
                        && now >= CloverCastService.readyAt(a.getUUID())) {
                        writeSignal("server_ready_" + phase + ".txt");
                     }

                     if ("luck".equals(bookx)
                        && castAccepted
                        && !hasSignal("luck_contact.txt")
                        && now - castSignalTick >= 3L
                        && CloverLuckCombat.qaSnapshot(a).boots()
                        && overworld.getEntity(dummyId) instanceof Husk attacker) {
                        if (luckShowcaseDodgeTick < 0L) {
                           if (CloverLuckCombat.defend(a, 2, 0, -1)) {
                              luckShowcaseDodgeTick = now;
                           }
                        } else if (now - luckShowcaseDodgeTick >= 2L) {
                           attacker.swing(InteractionHand.MAIN_HAND);
                           writeSignal("luck_contact.txt");
                        }
                     }

                     if (bothAcked(phase) || now - phaseStartTick > 450L) {
                        if ("magna".equals(bookx)) {
                           Entity rim = overworld.getEntity(relayTargetId);
                           check(
                              "magna_expanded_rim_hit",
                              rim instanceof Husk hx && hx.getHealth() < hx.getMaxHealth(),
                              "rim HP=" + (rim instanceof Husk h ? h.getHealth() : "missing")
                           );
                        }

                        if (castSignalTick < 0L) {
                           check("server_cast_" + bookx, false, castRefusal);
                        }

                        advancePhase();
                     }
                  } else if ("visibility_filter".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        resetCombatActors(overworld, a, b, false);
                        equipAndApplyNodes(a, "noelle", List.of("royal_promise"));
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 5.0F);
                        teleport(b, overworld, 20.7, -60.0, 18.0, 94.0F, 7.0F);
                        Vec3 mark = a.position().add(0.0, 0.0, 4.0);
                        CloverSkills.cue(
                           a, "reservoir", a, new SkillCue(200, mark, 0.0F, true, Map.of("move", "noelle_sea_dragons_waterball", "visibleTo", "owner"))
                        );
                        CloverSkills.cue(
                           a, "tell_royal", a, new SkillCue(200, mark, 0.0F, false, Map.of("move", "noelle_water_shield", "visibleTo", "observers"))
                        );
                        writePhase(phase);
                     }

                     if (bothAcked(phase) || now - phaseStartTick > 250L) {
                        advancePhase();
                     }
                  } else if ("combat_guard".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 0.0F);
                        teleport(b, overworld, 16.5, -60.0, 19.3, 180.0F, 0.0F);
                        equipAndApplyNodes(a, "noelle", List.of("distant_bead", "swift_current"));
                        equipAndApplyNodes(b, "mars", List.of("stone_heel", "diamond_skin"));
                        CloverMana.fill(a);
                        CloverMana.fill(b);
                        b.setHealth(b.getMaxHealth());
                        guardObservedUp = false;
                        writePhase("combat_guard");
                     } else if (!guardObservedUp && CloverMarsStatus.of(b).guarding()) {
                        guardObservedUp = true;
                        float hpBefore = b.getHealth();
                        b.hurtServer(overworld, b.damageSources().playerAttack(a), 8.0F);
                        float taken = hpBefore - b.getHealth();
                        check(
                           "server_guard_blocked_a_strike",
                           guardObservedUp && taken > 0.0F && taken < 6.0F,
                           "guarding=" + guardObservedUp + " taken=" + taken + " hp=" + b.getHealth()
                        );
                        writeSignal("guard_struck.txt");
                     }

                     if (bothAcked("combat_guard") || now - phaseStartTick > 300L) {
                        if (!guardObservedUp) {
                           check("server_guard_blocked_a_strike", false, "guard never raised");
                        }

                        advancePhase();
                     }
                  } else if ("combat_dodge".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        resetCombatActors(overworld, a, b, true);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 0.0F);
                        teleport(b, overworld, 16.5, -60.0, 19.7, 180.0F, 0.0F);
                        equipAndApplyNodes(a, "noelle", List.of("distant_bead"));
                        equipAndApplyNodes(b, "mars", List.of("stone_heel"));
                        CloverMana.fill(a);
                        CloverMana.fill(b);
                        dodgeStartPos = b.position();
                        dodgeStartHp = b.getHealth();
                        dodgeArrowFired = false;
                        controlStartHp = ((Husk)overworld.getEntity(dummyId)).getHealth();
                        writePhase("combat_dodge");
                     } else if (!dodgeArrowFired && hasSignal("dodge_lane_ready.txt")) {
                        dodgeArrowFired = true;
                        Arrow arrow = new Arrow(overworld, a, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                        arrow.setPos(a.position().add(0.0, 1.0, 0.0));
                        arrow.setNoGravity(true);
                        arrow.setDeltaMovement(0.0, 0.0, 0.32);
                        overworld.addFreshEntity(arrow);
                        writeSignal("dodge_arrow_live.txt");
                     }

                     if (bothAcked(phase) && now - phaseStartTick > 45L || now - phaseStartTick > 300L) {
                        double moved = b.position().distanceTo(dodgeStartPos);
                        boolean controlHit = overworld.getEntity(dummyId) instanceof Husk h && h.getHealth() < controlStartHp;
                        check(
                           "server_dodge_avoided_a_arrow",
                           dodgeArrowFired && moved > 0.5 && b.getHealth() >= dodgeStartHp && controlHit,
                           "displacement=" + moved + " hp=" + dodgeStartHp + "->" + b.getHealth() + " control hit=" + controlHit
                        );
                        advancePhase();
                     }
                  } else if ("ally_heal_shield".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        allyTickCounter = 0;
                        resetCombatActors(overworld, a, b, false);
                        setAllied(server, a, b, true);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 6.0F);
                        teleport(b, overworld, 16.5, -60.0, 19.1, 180.0F, 4.0F);
                        b.setHealth(12.0F);
                        allyStartHp = b.getHealth();
                        equipAndApplyNodes(a, "mimosa", List.of("first_petal", "walk_beside_me", "six_petals"));
                        CloverMana.fill(a);
                        clearCooldowns(a);
                        castPageById(a, "mimosa", "mimosa_flowerbud_shot");
                        CloverSkills.cue(
                           a,
                           "walk_beside_me",
                           b,
                           new SkillCue(140, b.position(), 0.0F, false, Map.of("move", "mimosa_flowerbud_shot", "visibility", "party", "friendly", "true"))
                        );
                        writePhase("ally_heal_shield");
                     } else {
                        allyTickCounter++;
                        if (allyTickCounter == 45) {
                           boolean healed = b.getHealth() > allyStartHp + 0.25F;
                           boolean partyCueVisible = CloverSkills.cuesVisibleTo(a, b).stream().anyMatch(c -> "walk_beside_me".equals(c.kind()));
                           check(
                              "server_ally_mimosa_heal", healed && partyCueVisible, "hp=" + allyStartHp + "->" + b.getHealth() + " partyCue=" + partyCueVisible
                           );
                           equipAndApplyNodes(a, "noelle", List.of("stand_behind_me", "wading_step", "sheltering_spray", "still_waters"));
                           CloverMana.fill(a);
                           clearCooldowns(a);
                           castPageById(a, "noelle", "noelle_water_shield");
                           CloverSkills.cue(a, "still_waters", b, new SkillCue(120, b.position(), 0.0F, false, Map.of("move", "noelle_water_shield")));
                        } else if (allyTickCounter == 45 + CloverNoelleKit.page("noelle_water_shield").lands() + 10) {
                           float shield = CloverNoelleStatus.of(b).shieldPool();
                           check("server_ally_noelle_shield", shield > 0.0F, "shield=" + shield);
                        }
                     }

                     if (bothAcked("ally_heal_shield") && CHECKS.containsKey("server_ally_noelle_shield") || now - phaseStartTick > 380L) {
                        setAllied(server, a, b, false);
                        advancePhase();
                     }
                  } else if ("respec_between_two".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        respecCombatLockTested = false;
                        respecResetTested = false;
                        respecRefusalChecked = false;
                        respecLearnedTick = -1L;
                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 0.0F);
                        teleport(b, overworld, 16.5, -60.0, 21.0, 180.0F, 0.0F);
                        equipAndApplyNodes(a, "magna", List.of());
                        CloverSkills.syncOwner(a, List.of(), "");
                        CloverSkills.syncTrackers(a);
                        writePhase("respec_between_two");
                     } else {
                        if (respecLearnedTick < 0L && CloverSkills.of(a).active("hot_stitch") && CloverSkills.of(a).active("loose_laces")) {
                           respecLearnedTick = now;
                        }

                        if (!respecCombatLockTested && respecLearnedTick >= 0L && now - respecLearnedTick >= 5L) {
                           respecCombatLockTested = true;
                           CloverSkills.markCombatForAudit(a);
                           writeSignal("respec_combat_locked.txt");
                        }

                        if (respecCombatLockTested && !respecRefusalChecked && hasSignal("respec_refusal_seen.txt")) {
                           respecRefusalChecked = true;
                           check(
                              "server_respec_refused_in_combat",
                              CloverSkills.inCombat(a) && CloverSkills.of(a).active("hot_stitch") && CloverSkills.of(a).active("loose_laces"),
                              "inCombat=" + CloverSkills.inCombat(a) + " nodes=" + CloverSkills.of(a).nodes()
                           );
                        }

                        if (respecRefusalChecked && !respecResetTested && CloverSkills.canRespec(a)) {
                           respecResetTested = true;
                           log("A out of combat after " + (now - phaseStartTick) + " ticks; respec allowed");
                           writeSignal("respec_combat_cleared.txt");
                        } else if (respecRefusalChecked && !respecResetTested && (now - phaseStartTick) % 40L == 0L) {
                           log("respec wait: inCombat=" + CloverSkills.inCombat(a) + " castInProgress=" + CloverSkills.castOrChannelInProgress(a));
                        }
                     }

                     if (bothAcked("respec_between_two") || now - phaseStartTick > 700L) {
                        check(
                           "server_respec_between_two",
                           respecCombatLockTested && respecResetTested && CloverSkills.of(a).isEmpty(),
                           "combatLock=" + respecCombatLockTested + " reset=" + respecResetTested + " nodes=" + CloverSkills.of(a).nodes()
                        );
                        advancePhase();
                     }
                  } else if ("dim_change_mid_effect".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        dimMovedToHage = false;
                        dimReturned = false;
                        resetCombatActors(overworld, a, b, false);
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 4.0F);
                        teleport(b, overworld, 16.5, -60.0, 22.0, 180.0F, 5.0F);
                        equipAndApplyNodes(a, "heath", List.of("biting_rime", "heel_prints", "clean_break", "rime_dial"));
                        CloverSkills.cue(
                           a,
                           "dial_ground",
                           null,
                           new SkillCue(400, a.position().add(0.0, 0.0, 2.5), 0.0F, false, Map.of("move", "heath_rime_dial", "fixed", "true"))
                        );
                        startCooldownProbe(b);
                        writePhase("dim_change_mid_effect");
                     } else {
                        if (!dimMovedToHage && now - phaseStartTick >= 12L && hasSignal("dim_b_ready_to_leave.txt")) {
                           cooldownProbeUntil = now + CloverSkills.cooldownLeft(b, "magna_cinder_step");
                           dimMovedToHage = true;
                           ServerLevel hage = server.getLevel(HageWorld.LEVEL);
                           if (hage != null) {
                              teleport(b, hage, 196.5, 108.0, -200.5, 0.0F, 0.0F);
                              log("Moved Client B to blockclover:hage mid-effect");
                           }
                        }

                        if (dimMovedToHage && !dimReturned && hasSignal("dim_b_in_hage_ok.txt")) {
                           dimReturned = true;
                           teleport(b, overworld, 16.5, -60.0, 22.0, 180.0F, 5.0F);
                           checkCooldownProbe(b, "dim_change");
                           log("Returned Client B to overworld mid-effect");
                        }
                     }

                     if (bothAcked("dim_change_mid_effect") || now - phaseStartTick > 500L) {
                        check("server_dim_change_round_trip", dimMovedToHage && dimReturned, "moved=" + dimMovedToHage + " returned=" + dimReturned);
                        advancePhase();
                     }
                  } else if ("reconnect_mid_effect".equals(phase)) {
                     if (!phaseEntered) {
                        phaseEntered = true;
                        phaseStartTick = now;
                        reconnectSawLeave = false;
                        reconnectSawReturn = false;
                        teleport(a, overworld, 16.5, -60.0, 16.5, 0.0F, 25.0F);
                        equipAndApplyNodes(a, "heath", List.of("biting_rime", "heel_prints", "clean_break", "rime_dial"));
                        CloverSkills.cue(
                           a,
                           "dial_ground",
                           null,
                           new SkillCue(600, a.position().add(0.0, 0.0, 2.5), 0.0F, false, Map.of("move", "heath_rime_dial", "fixed", "true"))
                        );
                        CloverSkills.cue(
                           a,
                           "dial_friendly",
                           null,
                           new SkillCue(
                              600, a.position().add(0.0, 0.0, 2.5), 0.0F, false, Map.of("move", "heath_rime_dial", "fixed", "true", "friendly", "true")
                           )
                        );
                        writePhase("reconnect_mid_effect");
                     }

                     if (b != null && !reconnectSawLeave && !hasSignal("reconnect_cooldown_ready.txt") && prepareLifecycleProbe(b, now, 120)) {
                        writeSignal("reconnect_cooldown_ready.txt");
                     }

                     if (bothAcked("reconnect_mid_effect") || now - phaseStartTick > 600L) {
                        check(
                           "server_reconnect_mid_effect",
                           reconnectSawLeave && reconnectSawReturn,
                           "left=" + reconnectSawLeave + " returned=" + reconnectSawReturn
                        );
                        advancePhase();
                     }
                  } else {
                     if ("respawn_cooldown".equals(phase)) {
                        if (!phaseEntered) {
                           phaseEntered = true;
                           phaseStartTick = now;
                           respawnKilled = false;
                           respawnBack = false;
                           writePhase(phase);
                        } else if (!respawnKilled && now - phaseStartTick >= 10L && prepareLifecycleProbe(b, now, 30)) {
                           respawnKilled = true;
                           b.kill(b.level());
                           log("Killed Client B to test cooldown across respawn");
                        } else if (respawnKilled && !respawnBack && b.isAlive() && b.getHealth() > 0.0F) {
                           respawnBack = true;
                           teleport(b, overworld, 16.5, -60.0, 22.0, 180.0F, 5.0F);
                           checkCooldownProbe(b, "respawn");
                           writeSignal("respawn_back.txt");
                        }

                        if (bothAcked(phase) || now - phaseStartTick > 300L) {
                           check("server_respawn_round_trip", respawnKilled && respawnBack, "killed=" + respawnKilled + " back=" + respawnBack);
                           advancePhase();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void startCooldownProbe(ServerPlayer b) {
      equipAndApplyNodes(b, "magna", List.of("cinder_step"));
      CloverMana.fill(b);
      boolean cast = CloverSkills.tryCastSkillMove(b, "magna_cinder_step");
      check(
         "native_flame_dash_starts_cooldown",
         cast && CloverSkills.cooldownLeft(b, "magna_cinder_step") > 0,
         "accepted=" + cast + " initialTicks=" + CloverSkills.cooldownLeft(b, "magna_cinder_step")
      );
      probeCastTick = b.level().getGameTime();
      cooldownProbeUntil = 0L;
   }

   private static boolean prepareLifecycleProbe(ServerPlayer b, long now, int reserveTicks) {
      int left = CloverSkills.cooldownLeft(b, "magna_cinder_step");
      if (left >= reserveTicks && now - probeCastTick >= 12L) {
         cooldownProbeUntil = now + left;
         return true;
      } else {
         if (left == 0 && now - probeCastTick >= 20L) {
            CloverMana.fill(b);
            boolean cast = CloverSkills.tryCastSkillMove(b, "magna_cinder_step");
            probeCastTick = now;
            log("Lifecycle dash after natural cooldown: accepted=" + cast + " tick=" + now);
         }

         return false;
      }
   }

   private static void checkCooldownProbe(@Nullable ServerPlayer b, String when) {
      if (b == null) {
         check("server_cooldown_survives_" + when, false, "B offline");
      } else {
         int left = CloverSkills.cooldownLeft(b, "magna_cinder_step");
         long expected = cooldownProbeUntil - b.level().getServer().overworld().getGameTime();
         check("server_cooldown_survives_" + when, left > 0 && Math.abs(left - expected) <= 2L, "left=" + left + " expected=" + expected);
      }
   }

   private static void tickYunoLifecycle(String phase, long now, MinecraftServer server, ServerLevel overworld, ServerPlayer a, ServerPlayer b) {
      if (phase.startsWith("yuno_transition_")) {
         if (!phaseEntered) {
            phaseEntered = true;
            phaseStartTick = now;
            yunoTransitionCleaned = false;
            yunoLogoutObserved = false;
            yunoTransitionStarted = false;
            yunoCastAttempted = false;
            yunoKilledPlayer = null;
            resetCombatActors(overworld, a, b, true);
            Entity victim = overworld.getEntity(dummyId);
            if (victim != null) {
               victim.snapTo(16.5, -60.0, 24.5, 180.0F, 0.0F);
            }

            teleport(a, overworld, 20.5, -60.0, 17.5, 30.0F, 7.0F);
            teleport(b, overworld, 16.5, -60.0, 16.5, 0.0F, 5.0F);
            equipAndApplyNodes(b, "yuno", List.of("hunted_prey"));
            CloverMana.fill(b);
            if (victim instanceof LivingEntity enemy) {
               AttributeInstance max = enemy.getAttribute(Attributes.MAX_HEALTH);
               if (max != null) {
                  max.setBaseValue(200.0);
               }

               enemy.setHealth(enemy.getMaxHealth());
            }

            writePhase(phase);
         }

         Entity victimx = overworld.getEntity(dummyId);
         if (!yunoTransitionStarted && victimx != null && b.isAlive()) {
            CloverAimServer.update(b, victimx.getBoundingBox().getCenter(), b.getEyePosition());
            if (!yunoCastAttempted
               && hasSignal(phase + "_observer_ready.txt")
               && hasSignal(phase + "_owner_ready.txt")
               && now - phaseStartTick >= 55L
               && now >= CloverCastService.readyAt(b.getUUID())) {
               yunoCastAttempted = true;
               castPageById(b, "yuno", "yuno_swift_white_hawk");
            }
         }

         if (!yunoTransitionStarted && hasAck("A", phase) && hasSignal(phase + "_owner_saw.txt")) {
            yunoTransitionStarted = true;
            CloverYunoCombat.QaMetrics metrics = CloverYunoCombat.qaMetrics(b, a);
            check(
               phase + "_live",
               metrics.huntedMarks() > 0
                  && CloverSkills.cuesVisibleTo(b, b).stream().anyMatch(c -> "hunted_prey".equals(c.kind()))
                  && CloverSkills.cuesVisibleTo(b, a).stream().anyMatch(c -> "hunted_prey".equals(c.kind())),
               "caster marks=" + metrics.huntedMarks() + " caster world=" + b.level().dimension().identifier()
            );
            if (phase.endsWith("dimension")) {
               ServerLevel hage = server.getLevel(HageWorld.LEVEL);
               if (hage != null) {
                  teleport(b, hage, 196.5, 108.0, -200.5, 0.0F, 0.0F);
               }
            } else if (phase.endsWith("death")) {
               yunoKilledPlayer = b;
               b.kill(b.level());
               check(phase + "_killed", b.isDeadOrDying(), "old entity id=" + b.getId() + " hp=" + b.getHealth());
            } else {
               writeSignal("yuno_relog_disconnect.txt");
            }
         } else if (yunoTransitionStarted && !yunoTransitionCleaned) {
            boolean after = phase.endsWith("dimension")
               ? b.level().dimension() == HageWorld.LEVEL && hasSignal("yuno_hage_seen.txt")
               : (phase.endsWith("death") ? b != yunoKilledPlayer && b.isAlive() && b.getHealth() > 0.0F : yunoLogoutObserved && hasSignal("yuno_rejoined.txt"));
            if (after) {
               CloverYunoCombat.QaMetrics metrics = CloverYunoCombat.qaMetrics(b, a);
               check(
                  phase + "_cleared",
                  metrics.huntedMarks() == 0 && CloverSkills.cuesVisibleTo(b, b).stream().noneMatch(c -> "hunted_prey".equals(c.kind())),
                  "remaining=" + metrics.huntedMarks() + " world=" + b.level().dimension().identifier() + " logoutObserved=" + yunoLogoutObserved
               );
               if (phase.endsWith("dimension")) {
                  teleport(b, overworld, 16.5, -60.0, 16.5, 0.0F, 0.0F);
               }

               yunoTransitionCleaned = true;
               writeSignal(phase + "_returned.txt");
            }
         }

         if (bothAcked(phase) || now - phaseStartTick > 900L) {
            check(
               phase + "_complete",
               yunoCastAttempted && yunoTransitionStarted && yunoTransitionCleaned,
               "ownerReady="
                  + hasSignal(phase + "_owner_ready.txt")
                  + " observerReady="
                  + hasSignal(phase + "_observer_ready.txt")
                  + " observerAck="
                  + hasAck("A", phase)
                  + " cast="
                  + yunoCastAttempted
                  + " triggered="
                  + yunoTransitionStarted
                  + " cleaned="
                  + yunoTransitionCleaned
            );
            advancePhase();
         }
      } else if ("yuno_book_swap".equals(phase)) {
         if (!phaseEntered) {
            phaseEntered = true;
            phaseStartTick = now;
            yunoSwapEquipped = false;
            yunoCastAttempted = false;
            CloverMana.fill(a);
            writePhase(phase);
         }

         if (!yunoSwapEquipped) {
            Entity victimxx = overworld.getEntity(dummyId);
            if (victimxx != null) {
               CloverAimServer.update(a, victimxx.getBoundingBox().getCenter(), a.getEyePosition());
            }

            if (!yunoCastAttempted && now >= CloverCastService.readyAt(a.getUUID())) {
               yunoCastAttempted = true;
               castPageById(a, "yuno", "yuno_swift_white_hawk");
            }

            boolean live = CloverYunoCombat.qaMetrics(a, b).huntedMarks() > 0;
            if (!live && now - phaseStartTick <= 160L) {
               return;
            }

            check("yuno_mark_live_at_book_swap", live, "mark present before equip=" + live + " cast=" + yunoCastAttempted);
            equipAndApplyNodes(a, "noelle", List.of());
            yunoSwapEquipped = true;
            phaseStartTick = now;
         }

         if (bothAcked(phase) || now - phaseStartTick > 100L) {
            check(
               "yuno_no_marks_after_book_swap",
               CloverYunoCombat.qaMetrics(a, b).huntedMarks() == 0 && CloverSkills.cuesVisibleTo(a, a).stream().noneMatch(c -> "hunted_prey".equals(c.kind())),
               "remaining marks=" + CloverYunoCombat.qaMetrics(a, b).huntedMarks()
            );
            advancePhase();
         }
      }
   }

   public static void recordCastRequest(ServerPlayer player, String move, int requestId, boolean accepted) {
      String phase = currentPhase();
      boolean recast = phase.startsWith("recast_");
      if ((recast || phase.startsWith("book_")) && "CloverQaA".equals(player.getPlainTextName())) {
         String book = phase.substring(recast ? 7 : 5);
         ServerSkillTwoPlayerDirector.Showcase expected = SHOWCASES.get(book);
         if (expected != null) {
            castSignalTick = player.level().getGameTime();
            castAccepted = accepted && expected.move().equals(move);
            castRefusal = "request="
               + requestId
               + " move="
               + move
               + " accepted="
               + accepted
               + " expected="
               + expected.move()
               + " alive="
               + player.isAlive()
               + " free="
               + CloverPages.free(player)
               + " busy="
               + CloverSkills.castOrChannelInProgress(player)
               + " mode="
               + CloverModeService.active(player.getUUID())
               + " nextCastTick="
               + CloverCastService.readyAt(player.getUUID())
               + " now="
               + player.level().getGameTime()
               + " cooldown="
               + CloverSkills.cooldownLeft(player, move)
               + " mana="
               + (int)CloverMana.current(player)
               + " book="
               + CloverSkills.equippedBookId(player)
               + " build="
               + CloverSkills.of(player).nodes();
            check((recast ? "server_recast_" : "server_cast_") + book, castAccepted, castRefusal);
            if (recast) {
               writeSignal("response_" + phase + ".txt");
            }
         }
      }
   }

   private static void runBookShowcaseEnter(ServerLevel level, ServerPlayer a, ServerPlayer b, String book) {
      castSignalTick = -1L;
      castAccepted = false;
      castRefusal = "no cast request from A";
      luckShowcaseDodgeTick = -1L;
      resetCombatActors(level, a, b, true);

      double distance = switch (book) {
         case "noelle" -> 10.0;
         case "magna" -> 7.5;
         case "mars" -> 9.2;
         case "asta" -> 2.0;
         case "luck" -> 2.5;
         default -> 5.0;
      };
      Entity target = level.getEntity(dummyId);
      if (target != null) {
         target.snapTo(16.5, -60.0, 16.5 + distance, 180.0F, 0.0F);
      }

      if ("luck".equals(book) && target instanceof Husk husk) {
         husk.setYHeadRot(180.0F);
      }

      if ("mars".equals(book) && target instanceof Husk husk) {
         AttributeInstance health = husk.getAttribute(Attributes.MAX_HEALTH);
         AttributeInstance resistance = husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (health != null) {
            health.setBaseValue(200.0);
         }

         if (resistance != null) {
            resistance.setBaseValue(1.0);
         }

         husk.setHealth(husk.getMaxHealth());
      }

      float pitch = "heath".equals(book) ? 25.0F : 4.0F;
      teleport(a, level, 16.5, -60.0, 16.5, 0.0F, pitch);
      double focusDistance = "heath".equals(book) ? 0.8 : distance;
      float viewYaw = (float)Math.toDegrees(Math.atan2(4.2, focusDistance - 1.5));
      teleport(b, level, 20.7, -60.0, 18.0, viewYaw, "heath".equals(book) ? 13.0F : 7.0F);
      ServerSkillTwoPlayerDirector.Showcase sample = SHOWCASES.get(book);
      equipAndApplyNodes(a, book, "yuno".equals(book) ? List.of("hunted_prey", sample.node()) : List.of(sample.node()));
      check("learned_" + sample.node(), CloverSkills.of(a).active(sample.node()), CloverSkills.of(a).nodes().toString());
      CloverMana.fill(a);
      if ("asta".equals(book) && !CloverModeService.demonSlayerDrawn(a)) {
         CloverModeService.keyToggle(a);
      }

      if ("revchi".equals(book) || "magna".equals(book)) {
         Husk second = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
         if (second != null) {
            second.setNoAi(true);
            second.snapTo(16.5 + ("magna".equals(book) ? 3.85 : 1.5), -60.0, 16.5 + distance, 180.0F, 0.0F);
            level.addFreshEntity(second);
            relayTargetId = second.getId();
         }
      }

      CloverSkills.syncTrackers(a);
   }

   private static void resetCombatActors(ServerLevel level, ServerPlayer a, ServerPlayer b, boolean spawnDummy) {
      if (CloverModeService.active(a.getUUID())) {
         CloverModeService.keyToggle(a);
      }

      Combat.forgetKits(a);
      Combat.forgetKits(b);
      CloverSkills.handleChangedDimension(a);
      CloverSkills.handleChangedDimension(b);
      clearCooldowns(a);
      clearCooldowns(b);
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      Entity relayTarget = level.getEntity(relayTargetId);
      if (relayTarget != null) {
         relayTarget.discard();
      }

      relayTargetId = -1;
      Entity old = level.getEntity(dummyId);
      if (old != null) {
         old.discard();
      }

      dummyId = -1;
      if (spawnDummy) {
         Husk h = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
         if (h != null) {
            h.setNoAi(true);
            h.setPersistenceRequired();
            h.snapTo(16.5, -60.0, 21.5, 180.0F, 0.0F);
            level.addFreshEntity(h);
            dummyId = h.getId();
         }
      }
   }

   public static void stagePlayerAllProgress(ServerPlayer player) {
      player.setGameMode(GameType.SURVIVAL);
      if (SOLAS_PASS && "CloverQaA".equals(player.getPlainTextName())) {
         CloverAppearance look = CloverAppearanceRules.defaults().with("hairStyle", "spiky").with("hairColor", "ash").with("outfit", "asta_black_bulls");
         CloverAppearances.set(player, look);
      }

      QuestState story = QuestService.state(player);
      if (story == null) {
         story = new QuestState();
      }

      story.schema = 12;
      story.level = 10;

      for (String quest : SkillTreeRules.MILESTONE_QUESTS.values()) {
         story.flags.put(QuestRules.doneFlag(quest), true);
      }

      for (String book : SkillTrees.BOOKS) {
         for (GrimoirePathRules.Step step : GrimoirePathRules.steps(book)) {
            if (step.quest() != null && !step.quest().isEmpty()) {
               story.flags.put(QuestRules.doneFlag(step.quest()), true);
            }
         }
      }

      player.setData(CloverQuests.QUEST_SAVE, new QuestSave(story.toJson()));
      QuestService.saveSiteState(player);
      CloverStats.setLevel(player, 10);

      for (String book : SkillTrees.BOOKS) {
         CloverGrimoires.Book def = CloverGrimoires.book(book);
         if (def != null) {
            CloverPlayerGrimoire.acquire(player, def);
         }
      }

      CloverPages.refresh(player);
      CloverMana.fill(player);
   }

   public static void equipAndApplyNodes(ServerPlayer player, String book, List<String> nodes) {
      CloverGrimoires.Book def = CloverGrimoires.book(book);
      if (def != null) {
         CloverPlayerGrimoire.bind(player, def);
      }

      CloverPages.refresh(player);
      SkillSave save = CloverSkills.saveOf(player);
      SkillTreeDef.Tree tree = SkillTrees.get(book);
      List<String> legal = List.of();
      if (tree != null && !nodes.isEmpty()) {
         SkillTreeRules.BuildContext ctx = CloverSkills.contextOf(player, book, save.bankedPoints());
         SkillTreeRules.BuildState st = SkillTreeRules.emptyBuild(ctx);

         for (String target : nodes) {
            st = allocateWithParents(tree, st, target);
         }

         legal = st.selected();
      }

      player.setData(CloverSkills.SKILL_SAVE, save.withBook(book, legal));
      CloverSkills.onContextChanged(player);
   }

   private static SkillTreeRules.BuildState allocateWithParents(SkillTreeDef.Tree tree, SkillTreeRules.BuildState state, String id) {
      if (state.selected().contains(id)) {
         return state;
      } else {
         SkillTreeDef.Node node = tree.node(id);
         if (node == null) {
            return state;
         } else {
            for (String parent : node.requires()) {
               state = allocateWithParents(tree, state, parent);
            }

            return SkillTreeRules.canAllocate(tree, state, id).ok() ? SkillTreeRules.allocate(tree, state, id) : state;
         }
      }
   }

   private static boolean castPageById(ServerPlayer player, String bookId, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book(bookId);
      if (book == null) {
         return false;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if (moveId.equals(moves.get(i).id())) {
               boolean accepted = CloverPages.cast(player, i);
               check(currentPhase() + "_cast_" + moveId, accepted, "page=" + i);
               return accepted;
            }
         }

         check(currentPhase() + "_missing_move", false, moveId);
         return false;
      }
   }

   public static void clearCooldowns(ServerPlayer player) {
      for (String book : SkillTrees.BOOKS) {
         CloverGrimoires.Book def = CloverGrimoires.book(book);
         if (def != null) {
            for (CloverGrimoires.Move m : def.moves()) {
               player.getCooldowns().removeCooldown(BlockClover.id(m.id()));
            }
         }
      }

      for (String cd : List.of("asta_hilt_check", "magna_cinder_step", "heath_rime_dial", "revchi_loose_end")) {
         CloverSkills.reduceCooldown(player, cd, 20000);
         player.getCooldowns().removeCooldown(BlockClover.id(cd));
      }

      CloverDefaultDodge.clearCooldown(player);
   }

   private static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
      player.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
   }

   private static void setAllied(MinecraftServer server, ServerPlayer a, ServerPlayer b, boolean allied) {
      ServerScoreboard sb = server.getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("clover_2p_allies");
      if (allied) {
         if (team == null) {
            team = sb.addPlayerTeam("clover_2p_allies");
         }

         team.setAllowFriendlyFire(false);
         sb.addPlayerToTeam(a.getScoreboardName(), team);
         sb.addPlayerToTeam(b.getScoreboardName(), team);
      } else if (team != null) {
         sb.removePlayerTeam(team);
      }
   }

   private static String currentPhase() {
      return phaseIndex >= 0 && phaseIndex < phases.size() ? phases.get(phaseIndex) : "done";
   }

   private static void advancePhase() {
      if (!currentPhase().endsWith("_setup")) {
         check("both_clients_" + currentPhase(), bothAcked(currentPhase()), "A=" + hasAck("A", currentPhase()) + " B=" + hasAck("B", currentPhase()));
      }

      log("Completed phase: " + currentPhase());
      phaseIndex++;
      phaseEntered = false;
   }

   private static void writePhase(String phase) {
      try {
         Files.writeString(COORD_DIR.resolve("phase.txt"), phase + "\n");
         log("Entered phase: " + phase);
      } catch (IOException var2) {
         FAILURES.add("write_phase " + phase + ": " + var2);
      }
   }

   private static void signalLaunchB() {
      if (!bLaunchSignaled) {
         bLaunchSignaled = true;
         writeSignal("launch_b.txt");
      }
   }

   private static void writeSignal(String file) {
      try {
         Files.writeString(COORD_DIR.resolve(file), "ok\n");
      } catch (IOException var2) {
         FAILURES.add("write_signal " + file + ": " + var2);
      }
   }

   private static boolean hasSignal(String file) {
      return Files.isRegularFile(COORD_DIR.resolve(file));
   }

   private static boolean hasAck(String role, String phase) {
      return Files.isRegularFile(COORD_DIR.resolve("ack_" + role + "_" + phase + ".txt"));
   }

   private static boolean bothAcked(String phase) {
      return hasAck("A", phase) && hasAck("B", phase);
   }

   private static void check(String name, boolean ok, String detail) {
      CHECKS.put(name, ok);
      log("check " + name + " " + (ok ? "PASS" : "FAIL") + " " + detail);
      if (!ok) {
         FAILURES.add(name + ": " + detail);
      }
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("TwoPlayerQA[Server]: {}", msg);
   }

   private static void writeReportAndHalt(MinecraftServer server) {
      if (!finished) {
         finished = true;
         Map<String, Object> report = new LinkedHashMap<>();
         report.put("dedicated", server.isDedicatedServer());
         report.put("skill_trees_enabled", CloverSkills.enabled());
         report.put("solas_pass", SOLAS_PASS);
         report.put("books", BOOKS);
         check("native_cues_within_wire_limits", SkillCuePayload.reportedOverflows().isEmpty(), SkillCuePayload.reportedOverflows().toString());
         report.put("checks", CHECKS);
         report.put("failures", FAILURES);
         report.put("log", LOG);
         report.put("status", FAILURES.isEmpty() ? "passed" : "failed");

         try {
            Path output = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
            if (output.getParent() != null) {
               Files.createDirectories(output.getParent());
            }

            Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(report));
         } catch (IOException var3) {
            BlockClover.LOGGER.error("TwoPlayerQA[Server] could not write report", var3);
         }

         server.halt(false);
      }
   }

   public record Showcase(String node, String move) {
   }
}
