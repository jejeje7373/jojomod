package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.GhostPosePayload;
import com.blockclover.quest.site.Spars;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class LuckModesMultiServerAudit {
   private static final String USER_A = "CloverQaA";
   private static final String USER_B = "CloverQaB";
   private static final String USER_C = "CloverQaC";
   private static final double AX = 16.5;
   private static final double AZ = 16.5;
   private static final double BX = 16.5;
   private static final double BZ = 19.0;
   private static final double CX_NEAR = 18.7;
   private static final double CZ_NEAR = 18.5;
   private static final double CX_FAR = 520.5;
   private static final double CZ_FAR = 520.5;
   private static final double AX_FAR = 340.5;
   private static final double AZ_FAR = 340.5;
   private static final Path COORD = Path.of(
      System.getProperty("blockclover.qa.coordDir", System.getenv("CLOVER_QA_COORD_DIR") != null ? System.getenv("CLOVER_QA_COORD_DIR") : "coord")
   );
   private static final boolean DIAGNOSTIC = "true".equalsIgnoreCase(System.getenv("CLOVER_QA_DIAGNOSTIC"));
   private static final List<String> PHASES = List.of(
      "p9_gloves_other",
      "p14_boots_toggle",
      "p14_boots_mana_out",
      "p14_boots_death_respawn",
      "p14_boots_logout_relogin",
      "p14_boots_dimension",
      "p14_boots_leave_off_return",
      "p14_boots_leave_return_toggle",
      "p14_boots_fightgroup_ghost",
      "p14_boots_spar_reset",
      "p14_boots_stat_skill_reset",
      "p14_boots_book_switch",
      "p14_gloves_leave_off_return",
      "p14_gloves_death_respawn",
      "p14_mars_armor_leave_off_return",
      "p14_mars_titan_leave_off_return",
      "p14_asta_death_and_dim"
   );
   private static final Map<String, Object> RESULTS = new LinkedHashMap<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();
   private static int phaseIndex = -1;
   private static int subStep;
   private static long stepTick;
   private static boolean finished;
   private static long startNs = System.nanoTime();
   private static int aLastEntityId = -1;
   private static boolean sawALogout;

   private LuckModesMultiServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(LuckModesMultiServerAudit::onStarted);
      NeoForge.EVENT_BUS.addListener(LuckModesMultiServerAudit::onLogin);
      NeoForge.EVENT_BUS.addListener(LuckModesMultiServerAudit::onLogout);
      NeoForge.EVENT_BUS.addListener(LuckModesMultiServerAudit::onTick);
   }

   private static void onStarted(ServerStartedEvent e) {
      try {
         Files.createDirectories(COORD);
         Files.writeString(COORD.resolve("server_ready.txt"), "ready\n");
      } catch (IOException var2) {
         throw new IllegalStateException(var2);
      }

      MinecraftServer srv = e.getServer();
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), "gamerule doMobSpawning false");
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), "gamerule doDaylightCycle false");
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), "time set noon");
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack(), "kill @e[type=minecraft:slime]");
      log("Server ready for 3-client Luck/Modes audit (diagnostic=" + DIAGNOSTIC + ")");
   }

   private static void onLogin(PlayerLoggedInEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         CloverStats.rollIfNeeded(p);
         CloverStats.setLevel(p, 25);
         CloverStats.setRace(p, "human", "commoner");
         CloverRaceRoll.customized(p);
         ServerLevel ow = p.level().getServer().overworld();
         int y = groundY(ow, 16.5, 16.5);
         if ("CloverQaA".equals(p.getPlainTextName())) {
            p.setGameMode(GameType.SURVIVAL);
            aLastEntityId = p.getId();
            p.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
            equipBook(p, "luck");
         } else if ("CloverQaB".equals(p.getPlainTextName())) {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setInvulnerable(true);
            p.teleportTo(ow, 16.5, y, 19.0, Set.of(), 180.0F, 0.0F, true);
         } else if ("CloverQaC".equals(p.getPlainTextName())) {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setInvulnerable(true);
            int cy = groundY(ow, 520.5, 520.5);
            p.teleportTo(ow, 520.5, cy, 520.5, Set.of(), 180.0F, 0.0F, true);
         }

         log("Login " + p.getPlainTextName() + " entityId=" + p.getId());
      }
   }

   private static void onLogout(PlayerLoggedOutEvent e) {
      if (e.getEntity() instanceof ServerPlayer p && "CloverQaA".equals(p.getPlainTextName())) {
         sawALogout = true;
         log("Logout CloverQaA entityId=" + p.getId());
      }
   }

   private static void onTick(Post e) {
      if (!finished) {
         MinecraftServer srv = e.getServer();
         if (System.nanoTime() - startNs > 600000000000L) {
            FAILURES.add("Timeout after 600s at phase=" + (phaseIndex >= 0 && phaseIndex < PHASES.size() ? PHASES.get(phaseIndex) : "init"));
            finish(srv);
         } else {
            ServerPlayer a = srv.getPlayerList().getPlayerByName("CloverQaA");
            ServerPlayer b = srv.getPlayerList().getPlayerByName("CloverQaB");
            ServerPlayer c = srv.getPlayerList().getPlayerByName("CloverQaC");
            long now = srv.overworld().getGameTime();
            if (phaseIndex < 0) {
               if (a != null && b != null && c != null && hasAck("A", "ready") && hasAck("B", "ready") && hasAck("C", "ready")) {
                  startPhase(0, now);
               }
            } else if (phaseIndex < PHASES.size()) {
               String phase = PHASES.get(phaseIndex);
               if (b != null && c != null) {
                  if (a != null || "p14_boots_logout_relogin".equals(phase)) {
                     if (a != null) {
                        a.getFoodData().setFoodLevel(20);
                        if (!"p14_boots_death_respawn".equals(phase) && !"p14_gloves_death_respawn".equals(phase) && !"p14_asta_death_and_dim".equals(phase)) {
                           a.setHealth(a.getMaxHealth());
                        }
                     }

                     runPhase(srv, phase, a, b, c, now);
                  }
               }
            } else {
               writePhase("done");
               if (hasAck("A", "done") && hasAck("B", "done") && hasAck("C", "done") || now - stepTick > 100L) {
                  finish(srv);
               }
            }
         }
      }
   }

   private static void startPhase(int idx, long now) {
      phaseIndex = idx;
      subStep = 0;
      stepTick = now;
      if (idx < PHASES.size()) {
         log("=== Starting phase " + PHASES.get(idx) + " at tick " + now + " ===");
      }
   }

   private static void runPhase(MinecraftServer srv, String phase, @Nullable ServerPlayer a, ServerPlayer b, ServerPlayer c, long now) {
      ServerLevel ow = srv.overworld();
      int y = groundY(ow, 16.5, 16.5);
      switch (phase) {
         case "p9_gloves_other":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverAppearances.set(a, CloverAppearances.stored(a).with("outfit", "commoner").with("squadRobe", "squad_aqua_deer"));
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_gloves");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase("p9_gloves_other_observe_b");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", "p9_gloves_other_observe_b") && now - stepTick <= 100L) {
               if (subStep == 3 && now - stepTick >= 15L) {
                  writePhase("p9_gloves_other_observe_c");
                  subStep = 4;
                  stepTick = now;
               } else if (subStep == 4 && (hasAck("C", "p9_gloves_other_observe_c") || now - stepTick > 100L)) {
                  collectPhaseResult(phase, "B", "p9_gloves_other_observe_b");
                  collectPhaseResult(phase + "_late_c", "C", "p9_gloves_other_observe_c");
                  CloverLuckCombat.resetForQa(a);
                  parkC(ow, c);
                  startPhase(phaseIndex + 1, now);
               }
            } else {
               bringCNear(ow, c, y);
               stepTick = now;
               subStep = 3;
            }
            break;
         case "p14_boots_toggle":
            runBootsEnding(srv, phase, a, b, c, now, () -> CloverLuckCombat.cast(a, "luck_thunder_god_boots"), 34);
            break;
         case "p14_boots_mana_out":
            runBootsEnding(srv, phase, a, b, c, now, () -> CloverMana.set(a, 0.01), 40);
            break;
         case "p14_boots_death_respawn":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 20L && a.isAlive()) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 12L) {
                  writePhase(phase + "_check_b");
                  subStep = 5;
                  stepTick = now;
               } else if (subStep != 5 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 6 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 7;
                     stepTick = now;
                  } else if (subStep == 7 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 6;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               a.kill(ow);
               writePhase(phase + "_respawn_a");
               subStep = 3;
               stepTick = now;
            }
            break;
         case "p14_boots_logout_relogin":
            if (subStep == 0 && a != null) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               sawALogout = false;
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && sawALogout && a == null && now - stepTick >= 15L) {
                  writePhase(phase + "_reconnect_a");
                  subStep = 4;
                  stepTick = now;
               } else if (subStep == 4 && a != null && now - stepTick >= 20L) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 5;
               } else if (subStep == 5 && now - stepTick >= 15L) {
                  writePhase(phase + "_check_b");
                  subStep = 6;
                  stepTick = now;
               } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 7 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 8;
                     stepTick = now;
                  } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 7;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               writePhase(phase + "_disconnect_a");
               subStep = 3;
               stepTick = now;
            }
            break;
         case "p14_boots_dimension":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 20L) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 15L) {
                  writePhase(phase + "_check_b");
                  subStep = 5;
                  stepTick = now;
               } else if (subStep != 5 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 6 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 7;
                     stepTick = now;
                  } else if (subStep == 7 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 6;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               ServerLevel hage = srv.getLevel(HageWorld.LEVEL);
               if (hage != null) {
                  a.teleportTo(hage, 8.5, 90.0, 8.5, Set.of(), 0.0F, 0.0F, true);
               }

               stepTick = now;
               subStep = 3;
            }
            break;
         case "p14_boots_leave_off_return":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 20L) {
                  CloverLuckCombat.cast(a, "luck_thunder_god_boots");
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 35L) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 5;
               } else if (subStep == 5 && now - stepTick >= 15L) {
                  writePhase(phase + "_check_b");
                  subStep = 6;
                  stepTick = now;
               } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 7 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 8;
                     stepTick = now;
                  } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 7;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               a.teleportTo(ow, 340.5, groundY(ow, 340.5, 340.5), 340.5, Set.of(), 0.0F, 0.0F, true);
               stepTick = now;
               subStep = 3;
            }
            break;
         case "p14_boots_leave_return_toggle":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 20L) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 15L) {
                  CloverLuckCombat.cast(a, "luck_thunder_god_boots");
                  stepTick = now;
                  subStep = 5;
               } else if (subStep == 5 && now - stepTick >= 35L) {
                  writePhase(phase + "_check_b");
                  subStep = 6;
                  stepTick = now;
               } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 7 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 8;
                     stepTick = now;
                  } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 7;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               a.teleportTo(ow, 340.5, groundY(ow, 340.5, 340.5), 340.5, Set.of(), 0.0F, 0.0F, true);
               stepTick = now;
               subStep = 3;
            }
            break;
         case "p14_boots_fightgroup_ghost":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 10L) {
                  CloverLuckCombat.cast(a, "luck_thunder_god_boots");
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 35L) {
                  PacketDistributor.sendToPlayer(b, GhostPosePayload.removal(a.getId()), new CustomPacketPayload[0]);
                  stepTick = now;
                  subStep = 5;
               } else if (subStep == 5 && now - stepTick >= 15L) {
                  writePhase(phase + "_check_b");
                  subStep = 6;
                  stepTick = now;
               } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 7 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 8;
                     stepTick = now;
                  } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 7;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               PacketDistributor.sendToPlayer(b, new GhostPosePayload(a.getId(), a.position(), a.getYRot(), false, false, false), new CustomPacketPayload[0]);
               stepTick = now;
               subStep = 3;
            }
            break;
         case "p14_boots_spar_reset":
            runBootsEnding(srv, phase, a, b, c, now, () -> {
               try {
                  Method m = Spars.class.getDeclaredMethod("refreshParticipant", ServerPlayer.class);
                  m.setAccessible(true);
                  m.invoke(null, a);
                  Method endM = Spars.class.getDeclaredMethod("end", ServerPlayer.class);
                  endM.setAccessible(true);
                  endM.invoke(null, a);
               } catch (ReflectiveOperationException var3x) {
               }

               CloverLuckCombat.clearCooldowns(a);
            }, 34);
            break;
         case "p14_boots_stat_skill_reset":
            runBootsEnding(srv, phase, a, b, c, now, () -> {
               CloverStats.resetPoints(a);
               CloverSkills.onContextChanged(a);
            }, 34);
            break;
         case "p14_boots_book_switch":
            runBootsEnding(srv, phase, a, b, c, now, () -> equipBook(a, "mars"), 34);
            break;
         case "p14_gloves_leave_off_return":
            runEquipmentLeaveOffReturn(srv, phase, a, b, c, now, "luck", "luck_thunder_god_gloves");
            break;
         case "p14_gloves_death_respawn":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "luck");
               CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_gloves");
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 15L) {
               writePhase(phase + "_confirm_on");
               subStep = 2;
               stepTick = now;
            } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 3 && now - stepTick >= 20L && a.isAlive()) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 4;
               } else if (subStep == 4 && now - stepTick >= 12L) {
                  writePhase(phase + "_check_b");
                  subStep = 5;
                  stepTick = now;
               } else if (subStep == 5 && (hasAck("B", phase + "_check_b") || now - stepTick > 100L)) {
                  collectPhaseResult(phase, "B", phase + "_check_b");
                  startPhase(phaseIndex + 1, now);
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               a.kill(ow);
               writePhase(phase + "_respawn_a");
               subStep = 3;
               stepTick = now;
            }
            break;
         case "p14_mars_armor_leave_off_return":
            runMarsLeaveOffReturn(srv, phase, a, b, c, now, "mars_nemean_armor");
            break;
         case "p14_mars_titan_leave_off_return":
            runMarsLeaveOffReturn(srv, phase, a, b, c, now, "mars_heavy_armored_titan");
            break;
         case "p14_asta_death_and_dim":
            if (subStep == 0) {
               parkC(ow, c);
               stageActor(ow, a, b, "asta");
               a.setHealth(Math.max(2.0F, a.getMaxHealth() * 0.2F));
               CloverModeService.keyToggle(a, true);
               stepTick = now;
               subStep = 1;
            } else if (subStep == 1 && now - stepTick >= 28L) {
               CloverDemonSlayerRpg.refreshHeld(a);
               stepTick = now;
               subStep = 2;
            } else if (subStep == 2 && now - stepTick >= 8L) {
               writePhase(phase + "_confirm_on");
               subStep = 3;
               stepTick = now;
            } else if (subStep != 3 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
               if (subStep == 4 && now - stepTick >= 20L && a.isAlive()) {
                  a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
                  stepTick = now;
                  subStep = 5;
               } else if (subStep == 5 && now - stepTick >= 15L) {
                  writePhase(phase + "_check_b");
                  subStep = 6;
                  stepTick = now;
               } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
                  if (subStep == 7 && now - stepTick >= 12L) {
                     writePhase(phase + "_check_c");
                     subStep = 8;
                     stepTick = now;
                  } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
                     collectPhaseResult(phase, "B", phase + "_check_b");
                     collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
                     parkC(ow, c);
                     startPhase(phaseIndex + 1, now);
                  }
               } else {
                  bringCNear(ow, c, y);
                  stepTick = now;
                  subStep = 7;
               }
            } else {
               collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
               a.kill(ow);
               writePhase(phase + "_respawn_a");
               subStep = 4;
               stepTick = now;
            }
            break;
         default:
            startPhase(phaseIndex + 1, now);
      }
   }

   private static void runBootsEnding(
      MinecraftServer srv, String phase, ServerPlayer a, ServerPlayer b, ServerPlayer c, long now, Runnable triggerEnd, int waitTicks
   ) {
      ServerLevel ow = srv.overworld();
      int y = groundY(ow, 16.5, 16.5);
      if (subStep == 0) {
         parkC(ow, c);
         stageActor(ow, a, b, "luck");
         CloverLuckCombat.qaPreEquip(a, "luck_thunder_god_boots");
         stepTick = now;
         subStep = 1;
      } else if (subStep == 1 && now - stepTick >= 15L) {
         writePhase(phase + "_confirm_on");
         subStep = 2;
         stepTick = now;
      } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
         if (subStep == 3 && now - stepTick >= waitTicks) {
            writePhase(phase + "_check_b");
            subStep = 4;
            stepTick = now;
         } else if (subStep != 4 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
            if (subStep == 5 && now - stepTick >= 12L) {
               writePhase(phase + "_check_c");
               subStep = 6;
               stepTick = now;
            } else if (subStep == 6 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
               collectPhaseResult(phase, "B", phase + "_check_b");
               collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
               CloverLuckCombat.resetForQa(a);
               parkC(ow, c);
               startPhase(phaseIndex + 1, now);
            }
         } else {
            bringCNear(ow, c, y);
            stepTick = now;
            subStep = 5;
         }
      } else {
         collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
         triggerEnd.run();
         stepTick = now;
         subStep = 3;
      }
   }

   private static void runEquipmentLeaveOffReturn(
      MinecraftServer srv, String phase, ServerPlayer a, ServerPlayer b, ServerPlayer c, long now, String book, String move
   ) {
      ServerLevel ow = srv.overworld();
      int y = groundY(ow, 16.5, 16.5);
      if (subStep == 0) {
         parkC(ow, c);
         stageActor(ow, a, b, book);
         CloverLuckCombat.qaPreEquip(a, move);
         stepTick = now;
         subStep = 1;
      } else if (subStep == 1 && now - stepTick >= 15L) {
         writePhase(phase + "_confirm_on");
         subStep = 2;
         stepTick = now;
      } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
         if (subStep == 3 && now - stepTick >= 20L) {
            CloverLuckCombat.cast(a, move);
            stepTick = now;
            subStep = 4;
         } else if (subStep == 4 && now - stepTick >= 35L) {
            a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
            stepTick = now;
            subStep = 5;
         } else if (subStep == 5 && now - stepTick >= 15L) {
            writePhase(phase + "_check_b");
            subStep = 6;
            stepTick = now;
         } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
            if (subStep == 7 && now - stepTick >= 12L) {
               writePhase(phase + "_check_c");
               subStep = 8;
               stepTick = now;
            } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
               collectPhaseResult(phase, "B", phase + "_check_b");
               collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
               CloverLuckCombat.resetForQa(a);
               parkC(ow, c);
               startPhase(phaseIndex + 1, now);
            }
         } else {
            bringCNear(ow, c, y);
            stepTick = now;
            subStep = 7;
         }
      } else {
         collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
         a.teleportTo(ow, 340.5, groundY(ow, 340.5, 340.5), 340.5, Set.of(), 0.0F, 0.0F, true);
         stepTick = now;
         subStep = 3;
      }
   }

   private static void runMarsLeaveOffReturn(MinecraftServer srv, String phase, ServerPlayer a, ServerPlayer b, ServerPlayer c, long now, String move) {
      ServerLevel ow = srv.overworld();
      int y = groundY(ow, 16.5, 16.5);
      if (subStep == 0) {
         parkC(ow, c);
         stageActor(ow, a, b, "mars");
         CloverMarsCombat.setFacetsForQa(a, 5);
         CloverMarsCombat.cast(a, move);
         stepTick = now;
         subStep = 1;
      } else if (subStep == 1 && now - stepTick >= 55L) {
         writePhase(phase + "_confirm_on");
         subStep = 2;
         stepTick = now;
      } else if (subStep != 2 || !hasAck("B", phase + "_confirm_on") && now - stepTick <= 80L) {
         if (subStep == 3 && now - stepTick >= 20L) {
            if ("mars_heavy_armored_titan".equals(move)) {
               CloverMarsCombat.toggle(a);
            } else {
               CloverMarsCombat.forget(a);
            }

            stepTick = now;
            subStep = 4;
         } else if (subStep == 4 && now - stepTick >= 60L) {
            a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
            stepTick = now;
            subStep = 5;
         } else if (subStep == 5 && now - stepTick >= 15L) {
            writePhase(phase + "_check_b");
            subStep = 6;
            stepTick = now;
         } else if (subStep != 6 || !hasAck("B", phase + "_check_b") && now - stepTick <= 100L) {
            if (subStep == 7 && now - stepTick >= 12L) {
               writePhase(phase + "_check_c");
               subStep = 8;
               stepTick = now;
            } else if (subStep == 8 && (hasAck("C", phase + "_check_c") || now - stepTick > 100L)) {
               collectPhaseResult(phase, "B", phase + "_check_b");
               collectPhaseResult(phase + "_late_c", "C", phase + "_check_c");
               CloverMarsCombat.forget(a);
               parkC(ow, c);
               startPhase(phaseIndex + 1, now);
            }
         } else {
            bringCNear(ow, c, y);
            stepTick = now;
            subStep = 7;
         }
      } else {
         collectPhaseResult(phase + "_on", "B", phase + "_confirm_on");
         a.teleportTo(ow, 340.5, groundY(ow, 340.5, 340.5), 340.5, Set.of(), 0.0F, 0.0F, true);
         stepTick = now;
         subStep = 3;
      }
   }

   private static void stageActor(ServerLevel ow, ServerPlayer a, ServerPlayer b, String bookId) {
      int y = groundY(ow, 16.5, 16.5);
      CloverLuckCombat.resetForQa(a);
      CloverMarsCombat.forget(a);
      a.setGameMode(GameType.SURVIVAL);
      a.setHealth(a.getMaxHealth());
      a.teleportTo(ow, 16.5, y, 16.5, Set.of(), 0.0F, 0.0F, true);
      b.teleportTo(ow, 16.5, y, 19.0, Set.of(), 180.0F, 0.0F, true);
      equipBook(a, bookId);
      CloverMana.fillFresh(a);
   }

   private static void equipBook(ServerPlayer p, String bookId) {
      CloverGrimoires.Book book = CloverGrimoires.book(bookId);
      if (book != null) {
         CloverPlayerGrimoire.bind(p, book);
         CloverPages.qaOpenAll(p);
         Item item = (Item)BuiltInRegistries.ITEM.getValue(BlockClover.id(bookId + "_grimoire"));
         p.getInventory().setSelectedSlot(0);
         p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
         CloverPages.refresh(p);
      }
   }

   private static void parkC(ServerLevel ow, ServerPlayer c) {
      int cy = groundY(ow, 520.5, 520.5);
      c.teleportTo(ow, 520.5, cy, 520.5, Set.of(), 180.0F, 0.0F, true);
   }

   private static void bringCNear(ServerLevel ow, ServerPlayer c, int y) {
      c.teleportTo(ow, 18.7, y, 18.5, Set.of(), 135.0F, 0.0F, true);
   }

   private static int groundY(ServerLevel level, double x, double z) {
      int ix = (int)Math.floor(x);
      int iz = (int)Math.floor(z);
      return level.getChunk(ix >> 4, iz >> 4).getHeight(Types.MOTION_BLOCKING, ix, iz) + 1;
   }

   private static void writePhase(String phase) {
      try {
         Files.writeString(COORD.resolve("phase.txt"), phase);
      } catch (IOException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static boolean hasAck(String role, String phase) {
      return Files.isRegularFile(COORD.resolve("ack_" + role + "_" + phase + ".json"));
   }

   private static void collectPhaseResult(String key, String role, String phase) {
      Path p = COORD.resolve("ack_" + role + "_" + phase + ".json");

      try {
         if (!Files.isRegularFile(p)) {
            RESULTS.put(key, Map.of("ok", false, "error", "missing ack"));
            FAILURES.add(key + ": missing ack");
            return;
         }

         JsonObject json = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
         boolean ok = json.has("ok") && json.get("ok").getAsBoolean();
         RESULTS.put(key, json);
         log("RESULT " + key + " ok=" + ok + " " + json);
         if (!ok) {
            FAILURES.add(key + ": " + json);
         }
      } catch (Exception var6) {
         FAILURES.add(key + ": " + var6);
      }
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[LuckModesMultiServer] {}", msg);
   }

   private static void finish(MinecraftServer srv) {
      finished = true;
      writePhase("done");
      boolean passed = DIAGNOSTIC || FAILURES.isEmpty();
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", passed ? "passed" : "failed");
      report.put("diagnostic", DIAGNOSTIC);
      report.put("failureCount", FAILURES.size());
      report.put("failures", FAILURES);
      report.put("results", RESULTS);
      report.put("log", LOG);

      try {
         Path auditDir = srv.getServerDirectory().resolve("audit");
         Files.createDirectories(auditDir);
         String text = new GsonBuilder().setPrettyPrinting().create().toJson(report);
         Files.writeString(auditDir.resolve("server-audit.json"), text);
         Files.writeString(COORD.resolve("luck-modes-multi-audit.json"), text);
      } catch (IOException var5) {
         BlockClover.LOGGER.error("Failed writing server-audit.json", var5);
      }

      srv.halt(false);
   }
}
