package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Errands;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.WorldEventGuideQaHelper;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

final class QuestCountsWaypointsServerAudit {
   private static final Path COORD = Path.of(
      System.getProperty("blockclover.qa.coordDir", System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "runs/quest-counts-waypoints"))
   );
   private static final String A = "QuestQaA";
   private static final String B = "QuestQaB";
   private static final Map<String, Object> CHECKS = new LinkedHashMap<>();
   private static final Map<String, Object> TIMINGS = new LinkedHashMap<>();
   private static final List<String> NOTES = new ArrayList<>();
   private static int phase;
   private static long startedNanos;
   private static long phaseStartTick;
   private static boolean finished;
   private static boolean aInitialised;
   private static boolean bInitialised;
   private static boolean aDeathRequested;
   private static boolean aRespawnedForMission;
   private static boolean weDeathRequested;
   private static boolean weRespawned;
   private static boolean bReconnectPhase;
   private static Vec3 siteFsv = Vec3.ZERO;
   private static Vec3 eventCenter = Vec3.ZERO;
   private static boolean watchPickupA;
   private static boolean watchPickupB;
   private static int pickupStepCountA;
   private static int pickupStepCountB;
   private static int dropSpawnTickA;
   private static int dropSpawnTickB;
   private static int droppedTuskCountA;
   private static int droppedTuskCountB;

   private QuestCountsWaypointsServerAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(QuestCountsWaypointsServerAudit::onStarted);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, QuestCountsWaypointsServerAudit::onLogin);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, QuestCountsWaypointsServerAudit::onRespawn);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, QuestCountsWaypointsServerAudit::onPickupPost);
      NeoForge.EVENT_BUS.addListener(QuestCountsWaypointsServerAudit::onTick);
   }

   private static void onStarted(ServerStartedEvent e) {
      MinecraftServer srv = e.getServer();
      srv.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
      srv.overworld().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, srv);
      srv.overworld().getGameRules().set(GameRules.KEEP_INVENTORY, true, srv);
      ServerLevel hage = srv.getLevel(HageWorld.LEVEL);
      if (hage != null) {
         hage.getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
         hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, srv);
         hage.getGameRules().set(GameRules.KEEP_INVENTORY, true, srv);
      }

      startedNanos = System.nanoTime();
      phaseStartTick = srv.getTickCount();
      signal("server_ready");
   }

   private static void onLogin(PlayerLoggedInEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         String var4 = p.getGameProfile().name();
         if ("QuestQaA".equals(var4) || "QuestQaB".equals(var4)) {
            ServerLevel hage = p.level().getServer().getLevel(HageWorld.LEVEL);
            if (!CloverStats.rollDone(p)) {
               CloverStats.setRace(p, "human", "commoner");
            }

            CloverStats.setLevel(p, 6);
            p.setGameMode(GameType.SURVIVAL);
            if ("QuestQaB".equals(var4) && bReconnectPhase && hage != null) {
               tpFlat(p, hage, siteFsv.x + 23.0, siteFsv.z);
               signal("b_reconnected_server");
            } else {
               if ("QuestQaA".equals(var4) && !aInitialised) {
                  aInitialised = true;
                  if (hage != null) {
                     QuestQa.goTo(p, "orphanage");
                  }

                  QuestService.begin(p);
                  signal("launch_b");
               } else if ("QuestQaB".equals(var4) && !bInitialised) {
                  bInitialised = true;
                  if (hage != null) {
                     QuestQa.goTo(p, "orphanage");
                  }

                  QuestService.begin(p);
               }
            }
         }
      }
   }

   private static void onRespawn(PlayerRespawnEvent e) {
      if (e.getEntity() instanceof ServerPlayer p && "QuestQaA".equals(p.getGameProfile().name())) {
         ServerLevel hage = p.level().getServer().getLevel(HageWorld.LEVEL);
         if (hage != null) {
            if (aDeathRequested) {
               aDeathRequested = false;
               aRespawnedForMission = true;
               tpFlat(p, hage, siteFsv.x + 23.0, siteFsv.z);
               signal("a_after_death");
            } else if (weDeathRequested) {
               weDeathRequested = false;
               weRespawned = true;
               tpFlat(p, hage, eventCenter.x + 60.0, eventCenter.z);
               signal("we_after_death");
            }
         }
      }
   }

   private static void onPickupPost(Post e) {
      if (e.getPlayer() instanceof ServerPlayer p) {
         Item tusk = Errands.item("boar_tusk");
         if (tusk != null && e.getOriginalStack().is(tusk)) {
            String name = p.getGameProfile().name();
            QuestState st = QuestService.state(p);
            QuestData.Step cur = QuestService.currentStep(p, "prelude/er_tusks");
            int held = st == null ? -1 : st.basket.getOrDefault("boar_tusk", 0);
            int tick = p.level().getServer().getTickCount();
            long wallMs = System.currentTimeMillis();
            if (watchPickupA && "QuestQaA".equals(name)) {
               pickupStepCountA++;
               if (pickupStepCountA == 1) {
                  check(
                     "A_pickup_1_exact_tick",
                     held == 1 && cur != null && "s2".equals(cur.id),
                     "tick=" + tick + " held=" + held + " step=" + (cur == null ? "null" : cur.id)
                  );
               } else if (pickupStepCountA == 2) {
                  check(
                     "A_pickup_2_exact_tick",
                     held == 2 && cur != null && "s2".equals(cur.id),
                     "tick=" + tick + " held=" + held + " step=" + (cur == null ? "null" : cur.id)
                  );
               } else if (pickupStepCountA == 3) {
                  watchPickupA = false;
                  boolean ok = held == 3 && cur != null && "s3".equals(cur.id);
                  check(
                     "A_pickup_3_exact_tick_advances_to_s3", ok, "tick=" + tick + " held=" + held + " step=" + (cur == null ? "null" : cur.id) + " lagTicks=0"
                  );
                  TIMINGS.put("A_tusk3_server_lag_ticks", 0);
                  TIMINGS.put("A_tusk3_pickup_wall_ms", wallMs);
                  writeText("a_tusk3_at", Long.toString(wallMs));
               }
            } else if (watchPickupB && "QuestQaB".equals(name)) {
               pickupStepCountB++;
               if (pickupStepCountB == 3) {
                  watchPickupB = false;
                  boolean ok = held == 3 && cur != null && "s3".equals(cur.id);
                  check(
                     "B_pickup_3_exact_tick_advances_to_s3", ok, "tick=" + tick + " held=" + held + " step=" + (cur == null ? "null" : cur.id) + " lagTicks=0"
                  );
                  TIMINGS.put("B_tusk3_server_lag_ticks", 0);
                  TIMINGS.put("B_tusk3_pickup_wall_ms", wallMs);
                  writeText("b_tusk3_at", Long.toString(wallMs));
               }
            }
         }
      }
   }

   private static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
      if (!finished) {
         MinecraftServer srv = e.getServer();
         long tick = srv.getTickCount();
         if (System.nanoTime() - startedNanos > 420000000000L) {
            check("completed_before_timeout", false, "timed out at phase " + phase);
            finish(srv);
         } else if (phase == 99) {
            if (has("done_A") && has("done_B")) {
               finish(srv);
            }
         } else {
            ServerLevel hage = srv.getLevel(HageWorld.LEVEL);
            ServerPlayer a = srv.getPlayerList().getPlayerByName("QuestQaA");
            ServerPlayer b = srv.getPlayerList().getPlayerByName("QuestQaB");
            if (hage != null && a != null) {
               if (phase != 5 && phase != 16) {
                  if (a.isAlive() && a.getHealth() < a.getMaxHealth()) {
                     a.setHealth(a.getMaxHealth());
                  }

                  if (b != null && b.isAlive() && b.getHealth() < b.getMaxHealth()) {
                     b.setHealth(b.getMaxHealth());
                  }
               }

               switch (phase) {
                  case 0:
                     if (b == null || !has("joined_A") || !has("joined_B")) {
                        return;
                     }

                     QuestLoader.Site site = QuestLoader.sites().get("f_sv");
                     siteFsv = site != null ? new Vec3(site.x(), site.y(), site.z()) : new Vec3(0.0, 64.0, 0.0);

                     for (ServerPlayer p : List.of(a, b)) {
                        for (String prereq : List.of("prelude/m1", "prelude/m2", "prelude/m3", "prelude/m4")) {
                           QuestQa.complete(p, prereq);
                        }

                        p.getInventory().clearContent();
                        p.containerMenu.broadcastChanges();
                     }

                     Item tusk = Errands.item("boar_tusk");
                     b.getInventory().add(new ItemStack(tusk, 3));
                     b.containerMenu.broadcastChanges();
                     QuestQa.start(b, "prelude/er_tusks");
                     QuestQa.step(b, "prelude/er_tusks");
                     pinQuest(b, "prelude/er_tusks");
                     QuestData.Step bStep = QuestService.currentStep(b, "prelude/er_tusks");
                     QuestState bSt = QuestService.state(b);
                     check(
                        "B_already_in_bag_advances_on_start_tick",
                        bStep != null && "s3".equals(bStep.id) && bSt != null && bSt.basket.getOrDefault("boar_tusk", 0) == 3,
                        "step=" + (bStep == null ? "null" : bStep.id) + " held=" + (bSt == null ? -1 : bSt.basket.getOrDefault("boar_tusk", 0))
                     );
                     signal("b_preheld_ready");
                     QuestQa.start(a, "prelude/er_tusks");
                     QuestQa.step(a, "prelude/er_tusks");
                     pinQuest(a, "prelude/er_tusks");
                     tpFlat(a, hage, siteFsv.x + 45.0, siteFsv.z);
                     signal("a_approach");
                     nextPhase(1, tick);
                     break;
                  case 1:
                     if (!has("a_approach_A") || !has("b_preheld_B")) {
                        return;
                     }

                     tpFlat(a, hage, siteFsv.x + 8.0, siteFsv.z);
                     signal("a_inside");
                     nextPhase(2, tick);
                     break;
                  case 2:
                     if (!has("a_inside_A")) {
                        return;
                     }

                     tpFlat(a, hage, siteFsv.x + 23.0, siteFsv.z);
                     signal("a_hysteresis");
                     nextPhase(3, tick);
                     break;
                  case 3:
                     if (!has("a_hysteresis_A")) {
                        return;
                     }

                     tpFlat(a, hage, siteFsv.x + 36.0, siteFsv.z);
                     signal("a_left");
                     nextPhase(4, tick);
                     break;
                  case 4:
                     if (!has("a_left_A")) {
                        return;
                     }

                     tpFlat(a, hage, siteFsv.x + 8.0, siteFsv.z);
                     signal("a_reenter_for_death");
                     nextPhase(5, tick);
                     break;
                  case 5:
                     if (!has("a_reenter_for_death_A")) {
                        return;
                     }

                     aDeathRequested = true;
                     a.kill(hage);
                     nextPhase(6, tick);
                     break;
                  case 6:
                     if (!aRespawnedForMission || !has("a_after_death_A")) {
                        return;
                     }

                     tpFlat(a, hage, siteFsv.x + 8.0, siteFsv.z);
                     signal("a_ready_for_tusks");
                     nextPhase(7, tick);
                     break;
                  case 7:
                     if (!has("a_ready_for_tusks_A")) {
                        return;
                     }

                     if (!watchPickupA && droppedTuskCountA == 0) {
                        watchPickupA = true;
                        pickupStepCountA = 0;
                        droppedTuskCountA = 1;
                        dropSpawnTickA = (int)tick;
                        spawnTuskAt(hage, a);
                     } else if (droppedTuskCountA == 1 && pickupStepCountA >= 1 && tick - dropSpawnTickA >= 6L) {
                        droppedTuskCountA = 2;
                        dropSpawnTickA = (int)tick;
                        spawnTuskAt(hage, a);
                     } else if (droppedTuskCountA == 2 && pickupStepCountA >= 2 && tick - dropSpawnTickA >= 6L) {
                        droppedTuskCountA = 3;
                        dropSpawnTickA = (int)tick;
                        spawnTuskAt(hage, a);
                     } else if (pickupStepCountA >= 3 && has("a_tusk3_A")) {
                        int tuskSlot = findTuskSlot(a);
                        check("A_has_tusk_in_inventory", tuskSlot >= 0, "slot=" + tuskSlot);
                        if (tuskSlot >= 0) {
                           a.getInventory().setSelectedSlot(tuskSlot < 9 ? tuskSlot : 0);
                           if (tuskSlot >= 9) {
                              ItemStack s = a.getInventory().removeItemNoUpdate(tuskSlot);
                              a.getInventory().setItem(0, s);
                              a.containerMenu.broadcastChanges();
                           }

                           a.drop(false);
                           QuestData.Step afterDrop = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterDrop = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_q_drop_reverts_s3_to_s2_exact_tick",
                              afterDrop != null && "s2".equals(afterDrop.id) && heldAfterDrop == 2,
                              "step=" + (afterDrop == null ? "null" : afterDrop.id) + " held=" + heldAfterDrop
                           );

                           for (ItemEntity tossed : hage.getEntitiesOfClass(ItemEntity.class, a.getBoundingBox().inflate(6.0))) {
                              if (tossed.getItem().is(Errands.item("boar_tusk"))) {
                                 tossed.discard();
                              }
                           }

                           a.containerMenu.broadcastChanges();
                           a.getInventory().add(new ItemStack(Errands.item("boar_tusk"), 1));
                           a.containerMenu.broadcastChanges();
                           QuestData.Step afterMoveIn = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterMoveIn = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_container_slot_add_without_setChanged_advances_exact_tick",
                              afterMoveIn != null && "s3".equals(afterMoveIn.id) && heldAfterMoveIn == 3,
                              "step=" + (afterMoveIn == null ? "null" : afterMoveIn.id) + " held=" + heldAfterMoveIn
                           );
                           int slotNow = findTuskSlot(a);
                           a.getInventory().removeItem(slotNow, 1);
                           a.containerMenu.broadcastChanges();
                           QuestData.Step afterMoveOut = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterMoveOut = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_container_slot_remove_without_setChanged_reverts_exact_tick",
                              afterMoveOut != null && "s2".equals(afterMoveOut.id) && heldAfterMoveOut == 2,
                              "step=" + (afterMoveOut == null ? "null" : afterMoveOut.id) + " held=" + heldAfterMoveOut
                           );
                           SimpleContainer qaChest = new SimpleContainer(27);
                           qaChest.setItem(0, new ItemStack(Errands.item("boar_tusk"), 1));
                           a.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, qaChest), Component.literal("QA Chest")));
                           a.containerMenu.clicked(0, 40, ContainerInput.SWAP, a);
                           a.containerMenu.broadcastChanges();
                           QuestData.Step afterOffhandIn = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterOffhandIn = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_chest_offhand_swap_in_advances_while_open",
                              afterOffhandIn != null && "s3".equals(afterOffhandIn.id) && heldAfterOffhandIn == 3,
                              "step=" + (afterOffhandIn == null ? "null" : afterOffhandIn.id) + " held=" + heldAfterOffhandIn
                           );
                           a.containerMenu.clicked(0, 40, ContainerInput.SWAP, a);
                           a.containerMenu.broadcastChanges();
                           QuestData.Step afterOffhandOut = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterOffhandOut = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_chest_offhand_swap_out_reverts_while_open",
                              afterOffhandOut != null && "s2".equals(afterOffhandOut.id) && heldAfterOffhandOut == 2,
                              "step=" + (afterOffhandOut == null ? "null" : afterOffhandOut.id) + " held=" + heldAfterOffhandOut
                           );
                           a.closeContainer();
                           a.containerMenu.setCarried(new ItemStack(Errands.item("boar_tusk"), 1));
                           a.doCloseContainer();
                           QuestData.Step afterClose = QuestService.currentStep(a, "prelude/er_tusks");
                           int heldAfterClose = QuestService.state(a).basket.getOrDefault("boar_tusk", 0);
                           check(
                              "A_container_close_cursor_return_advances_exact_tick",
                              afterClose != null && "s3".equals(afterClose.id) && heldAfterClose == 3,
                              "step=" + (afterClose == null ? "null" : afterClose.id) + " held=" + heldAfterClose
                           );
                           FarmBasket beforeBasket = (FarmBasket)a.getData(CloverAttachments.FARM_BASKET);
                           CloverFarming.setTradedBasket(a, beforeBasket.withAdded("tato", 2).basket());
                           CloverFarming.basketChanged(a);
                           int tatoHeld = QuestService.state(a).basket.getOrDefault("tato", 0);
                           check("A_farm_basket_sync_exact_tick", tatoHeld >= 2, "tato=" + tatoHeld);
                        }

                        if (b != null) {
                           b.getInventory().clearContent();
                           b.containerMenu.broadcastChanges();
                           tpFlat(b, hage, siteFsv.x + 8.0, siteFsv.z);
                           signal("b_ready_for_tusks");
                           nextPhase(8, tick);
                        }
                     }
                     break;
                  case 8:
                     if (b == null || !has("b_ready_for_tusks_B")) {
                        return;
                     }

                     if (!watchPickupB && droppedTuskCountB == 0) {
                        watchPickupB = true;
                        pickupStepCountB = 0;
                        droppedTuskCountB = 1;
                        dropSpawnTickB = (int)tick;
                        spawnTuskAt(hage, b);
                     } else if (droppedTuskCountB == 1 && pickupStepCountB >= 1 && tick - dropSpawnTickB >= 6L) {
                        droppedTuskCountB = 2;
                        dropSpawnTickB = (int)tick;
                        spawnTuskAt(hage, b);
                     } else if (droppedTuskCountB == 2 && pickupStepCountB >= 2 && tick - dropSpawnTickB >= 6L) {
                        droppedTuskCountB = 3;
                        dropSpawnTickB = (int)tick;
                        spawnTuskAt(hage, b);
                     } else if (pickupStepCountB >= 3 && has("b_tusk3_B")) {
                        b.getInventory().clearContent();
                        b.containerMenu.broadcastChanges();
                        tpFlat(b, hage, siteFsv.x + 8.0, siteFsv.z);
                        signal("b_inside_for_reconnect");
                        nextPhase(9, tick);
                     }
                     break;
                  case 9:
                     if (!has("b_inside_for_reconnect_B")) {
                        return;
                     }

                     bReconnectPhase = true;
                     signal("b_disconnect_now");
                     nextPhase(10, tick);
                     break;
                  case 10:
                     if (!has("b_reconnected_B")) {
                        return;
                     }

                     bReconnectPhase = false;
                     QuestQa.complete(a, "prelude/er_tusks");
                     if (b != null) {
                        QuestQa.complete(b, "prelude/er_tusks");
                     }

                     eventCenter = WorldEventGuideQaHelper.startHoldPoint(srv, System.currentTimeMillis());
                     tpFlat(a, hage, eventCenter.x + 6.0, eventCenter.z);
                     if (b != null) {
                        tpFlat(b, hage, eventCenter.x - 6.0, eventCenter.z);
                     }

                     signal("we_join");
                     nextPhase(11, tick);
                     break;
                  case 11:
                     if (!WorldEventGuideQaHelper.battleLive()) {
                        return;
                     }

                     if (!has("we_joined_A") || !has("we_joined_B")) {
                        return;
                     }

                     a.setHealth(a.getMaxHealth());
                     if (b != null) {
                        b.setHealth(b.getMaxHealth());
                     }

                     tpFlat(a, hage, eventCenter.x + 60.0, eventCenter.z);
                     signal("we_far");
                     nextPhase(12, tick);
                     break;
                  case 12:
                     a.setHealth(a.getMaxHealth());
                     if (!has("we_far_A")) {
                        return;
                     }

                     tpFlat(a, hage, eventCenter.x + 24.0, eventCenter.z);
                     signal("we_inside");
                     nextPhase(13, tick);
                     break;
                  case 13:
                     a.setHealth(a.getMaxHealth());
                     if (!has("we_inside_A")) {
                        return;
                     }

                     tpFlat(a, hage, eventCenter.x + 45.0, eventCenter.z);
                     signal("we_hysteresis");
                     nextPhase(14, tick);
                     break;
                  case 14:
                     a.setHealth(a.getMaxHealth());
                     if (!has("we_hysteresis_A")) {
                        return;
                     }

                     tpFlat(a, hage, eventCenter.x + 55.0, eventCenter.z);
                     signal("we_left");
                     nextPhase(15, tick);
                     break;
                  case 15:
                     a.setHealth(a.getMaxHealth());
                     if (!has("we_left_A")) {
                        return;
                     }

                     tpFlat(a, hage, eventCenter.x + 24.0, eventCenter.z);
                     signal("we_reenter_for_death");
                     nextPhase(16, tick);
                     break;
                  case 16:
                     if (!has("we_reenter_for_death_A")) {
                        return;
                     }

                     weDeathRequested = true;
                     a.kill(hage);
                     nextPhase(17, tick);
                     break;
                  case 17:
                     if (!weRespawned || !has("we_after_death_A")) {
                        return;
                     }

                     WorldEventGuideQaHelper.clear();
                     readClientTimings();
                     signal("done");
                     nextPhase(99, tick);
               }
            }
         }
      }
   }

   private static void readClientTimings() {
      for (String key : List.of("a_tusk3_client_ms", "b_tusk3_client_ms")) {
         Path p = COORD.resolve(key + ".txt");
         if (Files.isRegularFile(p)) {
            try {
               TIMINGS.put(key, Files.readString(p).trim());
            } catch (IOException var4) {
            }
         }
      }
   }

   private static void pinQuest(ServerPlayer p, String questId) {
      QuestState st = QuestService.state(p);
      if (st != null) {
         st.montage = null;
         st.tracked = questId;
         st.untracked = false;
         QuestService.saveSiteState(p);
      }
   }

   private static void spawnTuskAt(ServerLevel level, ServerPlayer owner) {
      Item tusk = Errands.item("boar_tusk");
      ItemEntity drop = new ItemEntity(level, owner.getX(), owner.getY() + 0.1, owner.getZ(), new ItemStack(tusk));
      drop.setTarget(owner.getUUID());
      drop.setNoPickUpDelay();
      level.addFreshEntity(drop);
   }

   private static int findTuskSlot(ServerPlayer p) {
      Item tusk = Errands.item("boar_tusk");

      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (p.getInventory().getItem(i).is(tusk)) {
            return i;
         }
      }

      return -1;
   }

   private static void tpFlat(ServerPlayer p, ServerLevel hage, double x, double z) {
      int y = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z));
      p.teleportTo(hage, x, Math.max(55, y) + 0.2, z, Set.of(), 90.0F, 0.0F, true);
   }

   private static void nextPhase(int next, long tick) {
      phase = next;
      phaseStartTick = tick;
   }

   private static void check(String name, boolean ok, String note) {
      CHECKS.put(name, ok ? "pass" : "fail");
      NOTES.add(name + ": " + (ok ? "PASS" : "FAIL") + " (" + note + ")");
      if (!ok) {
         BlockClover.LOGGER.error("QuestCountsWaypoints QA FAIL: {} ({})", name, note);
      }
   }

   private static boolean has(String name) {
      return Files.isRegularFile(COORD.resolve(name + ".txt"));
   }

   private static void signal(String name) {
      writeText(name, name);
   }

   private static void writeText(String name, String text) {
      try {
         Files.createDirectories(COORD);
         Files.writeString(COORD.resolve(name + ".txt"), text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      boolean allPass = !CHECKS.isEmpty() && CHECKS.values().stream().allMatch("pass"::equals);
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", allPass ? "passed" : "failed");
      report.put("passed", CHECKS.values().stream().filter("pass"::equals).count());
      report.put("total", CHECKS.size());
      report.put("checks", CHECKS);
      report.put("timings", TIMINGS);
      report.put("notes", NOTES);
      String outProp = System.getProperty("blockclover.serverAuditOutput", "audit/server-audit.json");
      Path out = Path.of(outProp);

      try {
         if (out.getParent() != null) {
            Files.createDirectories(out.getParent());
         }

         Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n");
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }

      server.halt(false);
   }
}
