package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.vault.VaultFightService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.party.Parties;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class RelicPartyServerAudit {
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final String USER_A = "RelicQaA";
   private static final String USER_B = "RelicQaB";
   private static final String VAULT = "vault_three_vows";
   private static final String KILN = "hideout_cinder_kiln";
   private static final List<RelicPartyServerAudit.Step> STEPS = new ArrayList<>();
   private static final Map<String, Object> CHECKS = new LinkedHashMap<>();
   private static final Map<String, Object> DETAILS = new LinkedHashMap<>();
   private static MinecraftServer server;
   private static int at = -1;
   private static int since;
   private static boolean finished;
   private static String runId1;
   private static String runId2;
   private static String kilnRunId;
   private static UUID bossId;
   private static String pickIdA1;
   private static String pickedA1;
   private static String remainingA2;
   private static String pickIdA2;
   private static String pickIdB2;
   private static String kilnPickA;
   private static String kilnPickB;
   private static String chosenScrollA;
   private static String chosenScrollB;

   private RelicPartyServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         write(DIR.resolve("ready"), "ok");
         buildSteps();
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && !STEPS.isEmpty()) {
            try {
               tick();
            } catch (RuntimeException var2) {
               BlockClover.LOGGER.error("Relic party QA error", var2);
               CHECKS.put("exception", "FAIL " + var2);
               finish();
            }
         }
      });
   }

   private static void tick() {
      if (at < 0) {
         at = 0;
         begin();
      }

      RelicPartyServerAudit.Step s = STEPS.get(at);
      since++;
      boolean ok = since >= s.min && s.ok.getAsBoolean();
      if (ok || since >= s.max) {
         String detail = ok ? "pass" : "FAIL after " + since + "t | A=" + view("A") + " | B=" + view("B");
         CHECKS.put(s.name, detail);
         BlockClover.LOGGER.info("RelicParty QA {}: {}", s.name, detail);
         if (!ok) {
            finish();
         } else {
            if (++at == STEPS.size()) {
               finish();
            } else if (!finished) {
               begin();
            }
         }
      }
   }

   private static void begin() {
      since = 0;
      STEPS.get(at).act.run();
   }

   private static void step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
      STEPS.add(new RelicPartyServerAudit.Step(name, min, max, act, ok));
   }

   private static void buildSteps() {
      STEPS.clear();
      step(
         "two_clients_join",
         20,
         4800,
         () -> {
            cmd("A", "connect");
            cmd("B", "connect");
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            return a != null && b != null && boolView("A", "connected") && boolView("B", "connected")
               ? RelicSwitch.on(server) && RelicData.places() != null && RelicData.defs() != null && hage() != null
               : false;
         }
      );
      step("setup_and_form_party", 10, 400, () -> {
         RelicRunData.of(server).set(RelicRuns.EMPTY);
         PlaceService.clear();
         VaultFightService.clear();
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         prep(a, -20.5, 111.0, -242.0);
         prep(b, -18.5, 111.0, -242.0);
         RelicService.set(a, RelicState.EMPTY.grantTome("tome_reversal"));
         RelicService.set(b, RelicState.EMPTY);
         cmd("A", "party_invite " + b.getUUID());
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (Parties.roster(a.getUUID()).contains(b.getUUID())) {
            return intView("A", "partySize") == 2 && intView("B", "partySize") == 2 && listView("A", "ownedTomes").contains("tome_reversal");
         } else {
            if (since == 20 || since == 60 || since == 100) {
               cmd("A", "party_invite " + b.getUUID());
               cmd("B", "party_accept " + a.getUUID());
            }

            return false;
         }
      });
      step("party_enter_vault", 10, 240, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         tp(a, -20.5, 98.0, -269.6);
         tp(b, -18.5, 98.0, -269.6);
         cmd("A", "relic_enter vault_three_vows");
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         String ra = RelicRunService.runOf(a.getUUID());
         if (ra == null) {
            if (since % 20 == 0) {
               cmd("A", "relic_enter vault_three_vows");
            }

            return false;
         } else {
            String rb = RelicRunService.runOf(b.getUUID());
            if (rb == null) {
               if (since % 15 == 0) {
                  cmd("B", "relic_enter vault_three_vows");
               }

               return false;
            } else if (!ra.equals(rb)) {
               return false;
            } else {
               Optional<RelicRun> r = run(ra);
               if (!r.isEmpty() && r.get().running()) {
                  boolean ok = r.get().members().equals(Set.of(a.getUUID(), b.getUUID())) && r.get().alive().equals(Set.of(a.getUUID(), b.getUUID()));
                  if (ok) {
                     runId1 = ra;
                     DETAILS.put("vault_run_1", ra);
                  }

                  return ok;
               } else {
                  return false;
               }
            }
         }
      });
      step("antechamber_spawn_both", 10, 240, () -> {
         tp(player("A"), -20.5, 96.0, -277.5);
         tp(player("B"), -18.5, 96.0, -277.5);
      }, () -> place(runId1).map(pr -> pr.actors().getOrDefault("antechamber", Set.of()).size() == 3).orElse(false));
      step("b_dies_locked_90m_a_carries_on", 10, 300, () -> {
         ServerPlayer b = player("B");
         b.setInvulnerable(false);
         b.hurtServer(hage(), hage().damageSources().genericKill(), 10000.0F);
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (b.isAlive() && !b.isDeadOrDying()) {
            Optional<RelicRun> r = run(runId1);
            if (!r.isEmpty() && r.get().running()) {
               boolean aAlive = runId1.equals(RelicRunService.runOf(a.getUUID())) && r.get().alive().equals(Set.of(a.getUUID()));
               boolean bDead = RelicRunService.runOf(b.getUUID()) == null && r.get().dead().contains(b.getUUID());
               long minsB = lockoutMins(b, "vault_three_vows", RelicState.Reason.DEATH);
               long clientMinsB = longView("B", "vaultLockMins");
               boolean clientDeathB = "DEATH".equals(strView("B", "vaultLockReason"));
               if (aAlive && bDead && minsB >= 88L && minsB <= 90L && clientDeathB && clientMinsB >= 88L && clientMinsB <= 90L) {
                  DETAILS.put("b_death_lockout_mins", minsB);
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      });
      step("b_locked_reentry_refused", 10, 200, () -> {
         ServerPlayer b = player("B");
         b.setInvulnerable(true);
         b.setHealth(b.getMaxHealth());
         tp(b, -18.5, 98.0, -269.6);
         cmd("B", "relic_enter vault_three_vows");
      }, () -> {
         ServerPlayer b = player("B");
         boolean refused = "LOCKED".equals(strView("B", "doorRefusalCode")) && "vault_three_vows".equals(strView("B", "doorRefusalScope"));
         boolean stillOut = RelicRunService.runOf(b.getUUID()) == null;
         if (refused && stillOut) {
            tp(b, -18.5, 111.0, -242.0);
            return true;
         } else {
            if (since % 30 == 0) {
               cmd("B", "relic_enter vault_three_vows");
            }

            return false;
         }
      });
      step("a_spawns_and_kills_warden", 1, 300, () -> {
         bossId = null;
         tp(player("A"), -19.5, 76.0, -366.0);
      }, () -> {
         if (bossId == null) {
            Set<UUID> actors = place(runId1).map(pr -> pr.actors().getOrDefault("rotunda", Set.of())).orElse(Set.of());
            if (actors.size() == 1) {
               bossId = actors.iterator().next();
               if (hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
                  killMob(player("A"), boss);
               }
            }

            return false;
         } else {
            if (since % 10 == 0 && hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
               killMob(player("A"), boss);
            }

            return place(runId1).map(PlaceRun::won).orElse(false);
         }
      });
      step(
         "verify_run1_awards_and_owned_excluded",
         10,
         200,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            RelicState sa = RelicService.get(a);
            RelicState sb = RelicService.get(b);
            if (sa.picks().size() != 1) {
               return false;
            } else {
               RelicState.PendingPick pa = sa.picks().getFirst();
               boolean aExcludesOwned = !pa.options().contains("tome_reversal")
                  && pa.options().size() == 2
                  && pa.options().contains("tome_confinement")
                  && pa.options().contains("tome_binding");
               long aWinMins = lockoutMins(a, "vault_three_vows", RelicState.Reason.WIN);
               boolean bNoOfferKeepsDeath = sb.picks().isEmpty()
                  && lockoutMins(b, "vault_three_vows", RelicState.Reason.DEATH) >= 88L
                  && lockoutMins(b, "vault_three_vows", RelicState.Reason.WIN) < 0L;
               List<String> clientOptsA = listView("A", "firstPickOptions");
               boolean synced = clientOptsA.equals(pa.options())
                  && "WIN".equals(strView("A", "vaultLockReason"))
                  && longView("A", "vaultLockMins") >= 1438L
                  && intView("B", "pickCount") == 0
                  && "DEATH".equals(strView("B", "vaultLockReason"));
               if (aExcludesOwned && aWinMins >= 1438L && aWinMins <= 1440L && bNoOfferKeepsDeath && synced) {
                  pickIdA1 = pa.pickId();
                  pickedA1 = pa.options().get(0);
                  remainingA2 = pa.options().get(1);
                  DETAILS.put("run1_a_offer", pa.options());
                  DETAILS.put("run1_b_dead_rule", "core.md §3: dead member receives no offer and keeps 90m DEATH lockout");
                  return true;
               } else {
                  return false;
               }
            }
         }
      );
      step(
         "a_picks_run1_tome",
         5,
         200,
         () -> cmd("A", "relic_pick " + pickIdA1 + " 0"),
         () -> {
            ServerPlayer a = player("A");
            RelicState sa = RelicService.get(a);
            return sa.picks().isEmpty()
               && sa.owns("tome_reversal")
               && sa.owns(pickedA1)
               && intView("A", "pickCount") == 0
               && listView("A", "ownedTomes").contains(pickedA1);
         }
      );
      step("run1_expired_and_reset_lockouts_for_alive_party_win", 5, 160, () -> {}, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (RelicRunService.runOf(a.getUUID()) == null && RelicRunService.runOf(b.getUUID()) == null) {
            PlaceService.clear();
            VaultFightService.clear();
            CloverStats.setLevel(a, 10);
            CloverStats.setLevel(b, 10);
            RelicState sa = RelicService.get(a);
            RelicService.set(a, new RelicState(sa.equippedTome(), sa.ownedTomes(), 0L, "", 0L, Map.of(), List.of(), sa.seenScrolls(), sa.counts()));
            RelicService.set(b, RelicState.EMPTY);
            return true;
         } else {
            return false;
         }
      });
      step("both_alive_enter_vault", 10, 240, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         tp(a, -20.5, 98.0, -269.6);
         tp(b, -18.5, 98.0, -269.6);
         cmd("A", "relic_enter vault_three_vows");
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         String ra = RelicRunService.runOf(a.getUUID());
         if (ra == null) {
            if (since % 20 == 0) {
               cmd("A", "relic_enter vault_three_vows");
            }

            return false;
         } else {
            String rb = RelicRunService.runOf(b.getUUID());
            if (rb == null) {
               if (since % 15 == 0) {
                  cmd("B", "relic_enter vault_three_vows");
               }

               return false;
            } else if (!ra.equals(rb)) {
               return false;
            } else {
               runId2 = ra;
               return true;
            }
         }
      });
      step("both_alive_kill_warden", 1, 300, () -> {
         bossId = null;
         tp(player("A"), -21.0, 76.0, -366.0);
         tp(player("B"), -18.0, 76.0, -366.0);
      }, () -> {
         if (bossId == null) {
            Set<UUID> actors = place(runId2).map(pr -> pr.actors().getOrDefault("rotunda", Set.of())).orElse(Set.of());
            if (actors.size() == 1) {
               bossId = actors.iterator().next();
               if (hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
                  boss.hurtServer(hage(), hage().damageSources().playerAttack(player("B")), 5.0F);
                  killMob(player("A"), boss);
               }
            }

            return false;
         } else {
            if (since % 10 == 0 && hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
               boss.hurtServer(hage(), hage().damageSources().playerAttack(player("B")), 5.0F);
               killMob(player("A"), boss);
            }

            return place(runId2).map(PlaceRun::won).orElse(false);
         }
      });
      step(
         "verify_both_tome_offers_and_24h_lockouts",
         10,
         200,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            RelicState sa = RelicService.get(a);
            RelicState sb = RelicService.get(b);
            if (sa.picks().size() == 1 && sb.picks().size() == 1) {
               RelicState.PendingPick pa = sa.picks().getFirst();
               RelicState.PendingPick pb = sb.picks().getFirst();
               boolean distinctIds = !pa.pickId().equals(pb.pickId());
               boolean aOnlyLast = pa.options().equals(List.of(remainingA2));
               boolean bAllThree = pb.options().size() == 3 && pb.options().containsAll(List.of("tome_reversal", "tome_confinement", "tome_binding"));
               long aLock = lockoutMins(a, "vault_three_vows", RelicState.Reason.WIN);
               long bLock = lockoutMins(b, "vault_three_vows", RelicState.Reason.WIN);
               boolean synced = listView("A", "firstPickOptions").equals(pa.options())
                  && listView("B", "firstPickOptions").equals(pb.options())
                  && "WIN".equals(strView("A", "vaultLockReason"))
                  && longView("A", "vaultLockMins") >= 1438L
                  && "WIN".equals(strView("B", "vaultLockReason"))
                  && longView("B", "vaultLockMins") >= 1438L;
               if (distinctIds && aOnlyLast && bAllThree && aLock >= 1438L && aLock <= 1440L && bLock >= 1438L && bLock <= 1440L && synced) {
                  pickIdA2 = pa.pickId();
                  pickIdB2 = pb.pickId();
                  DETAILS.put("run2_a_offer", pa.options());
                  DETAILS.put("run2_b_offer", pb.options());
                  DETAILS.put("run2_a_lockout_mins", aLock);
                  DETAILS.put("run2_b_lockout_mins", bLock);
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
      step(
         "both_pick_run2_tomes",
         5,
         200,
         () -> {
            cmd("A", "relic_pick " + pickIdA2 + " 0");
            cmd("B", "relic_pick " + pickIdB2 + " 0");
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            RelicState sa = RelicService.get(a);
            RelicState sb = RelicService.get(b);
            return sa.picks().isEmpty()
               && sb.picks().isEmpty()
               && sa.ownedTomes().size() == 3
               && sb.ownedTomes().size() == 1
               && intView("A", "pickCount") == 0
               && intView("B", "pickCount") == 0;
         }
      );
      step("wait_run2_expired", 5, 160, () -> {}, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         if (RelicRunService.runOf(a.getUUID()) == null && RelicRunService.runOf(b.getUUID()) == null) {
            CloverStats.setLevel(a, 9);
            CloverStats.setLevel(b, 9);
            return true;
         } else {
            return false;
         }
      });
      step("party_enter_cinder_kiln", 10, 240, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         tp(a, 167.5, 89.0, 269.0);
         tp(b, 169.5, 89.0, 269.0);
         cmd("A", "relic_enter hideout_cinder_kiln");
      }, () -> {
         ServerPlayer a = player("A");
         ServerPlayer b = player("B");
         String ra = RelicRunService.runOf(a.getUUID());
         if (ra == null) {
            if (since % 20 == 0) {
               cmd("A", "relic_enter hideout_cinder_kiln");
            }

            return false;
         } else {
            String rb = RelicRunService.runOf(b.getUUID());
            if (rb == null) {
               if (since % 15 == 0) {
                  cmd("B", "relic_enter hideout_cinder_kiln");
               }

               return false;
            } else if (!ra.equals(rb)) {
               return false;
            } else {
               Optional<RelicRun> r = run(ra);
               if (!r.isEmpty() && r.get().kind() == RelicRun.Kind.HIDEOUT) {
                  kilnRunId = ra;
                  DETAILS.put("kiln_run", ra);
                  return true;
               } else {
                  return false;
               }
            }
         }
      });
      step("both_kill_kiln_boss", 1, 300, () -> {
         bossId = null;
         tp(player("A"), 167.0, 83.5, 320.0);
         tp(player("B"), 169.0, 83.5, 320.0);
      }, () -> {
         if (bossId == null) {
            Set<UUID> actors = place(kilnRunId).map(pr -> pr.actors().getOrDefault("kiln_heart", Set.of())).orElse(Set.of());
            if (actors.size() == 1) {
               bossId = actors.iterator().next();
               if (hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
                  boss.hurtServer(hage(), hage().damageSources().playerAttack(player("B")), 5.0F);
                  killMob(player("A"), boss);
               }
            }

            return false;
         } else {
            if (since % 10 == 0 && hage().getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
               boss.hurtServer(hage(), hage().damageSources().playerAttack(player("B")), 5.0F);
               killMob(player("A"), boss);
            }

            return place(kilnRunId).map(PlaceRun::won).orElse(false);
         }
      });
      step(
         "verify_kiln_hourly_scroll_offers",
         10,
         200,
         () -> {},
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            RelicState sa = RelicService.get(a);
            RelicState sb = RelicService.get(b);
            if (sa.picks().size() == 1 && sb.picks().size() == 1) {
               RelicState.PendingPick pa = sa.picks().getFirst();
               RelicState.PendingPick pb = sb.picks().getFirst();
               boolean distinct = !pa.pickId().equals(pb.pickId()) && "hideout_cinder_kiln".equals(pa.dungeon()) && "hideout_cinder_kiln".equals(pb.dungeon());
               boolean hasScrolls = pa.options().size() >= 2 && pb.options().size() >= 2;
               long aLock = lockoutMins(a, "hideout_cinder_kiln", RelicState.Reason.WIN);
               long bLock = lockoutMins(b, "hideout_cinder_kiln", RelicState.Reason.WIN);
               boolean synced = listView("A", "firstPickOptions").equals(pa.options())
                  && listView("B", "firstPickOptions").equals(pb.options())
                  && "WIN".equals(strView("A", "kilnLockReason"))
                  && longView("A", "kilnLockMins") >= 58L
                  && "WIN".equals(strView("B", "kilnLockReason"))
                  && longView("B", "kilnLockMins") >= 58L;
               if (distinct && hasScrolls && aLock >= 58L && aLock <= 60L && bLock >= 58L && bLock <= 60L && synced) {
                  kilnPickA = pa.pickId();
                  kilnPickB = pb.pickId();
                  chosenScrollA = pa.options().get(0);
                  chosenScrollB = pb.options().get(1);
                  DETAILS.put("kiln_a_offer", pa.options());
                  DETAILS.put("kiln_b_offer", pb.options());
                  DETAILS.put("kiln_a_lockout_mins", aLock);
                  DETAILS.put("kiln_b_lockout_mins", bLock);
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
      step(
         "both_pick_own_kiln_scrolls",
         5,
         200,
         () -> {
            cmd("A", "relic_pick " + kilnPickA + " 0");
            cmd("B", "relic_pick " + kilnPickB + " 1");
         },
         () -> {
            ServerPlayer a = player("A");
            ServerPlayer b = player("B");
            RelicState sa = RelicService.get(a);
            RelicState sb = RelicService.get(b);
            boolean aGot = sa.picks().isEmpty() && sa.seenScrolls().contains(chosenScrollA) && sa.count(chosenScrollA) == 1;
            boolean bGot = sb.picks().isEmpty() && sb.seenScrolls().contains(chosenScrollB) && sb.count(chosenScrollB) == 1;
            boolean synced = intView("A", "pickCount") == 0
               && intView("B", "pickCount") == 0
               && listView("A", "seenScrolls").contains(chosenScrollA)
               && listView("B", "seenScrolls").contains(chosenScrollB)
               && relicCountView("A", chosenScrollA) == 1
               && relicCountView("B", chosenScrollB) == 1;
            if (aGot && bGot && synced) {
               DETAILS.put("kiln_a_picked", chosenScrollA);
               DETAILS.put("kiln_b_picked", chosenScrollB);
               return true;
            } else {
               return false;
            }
         }
      );
   }

   private static ServerLevel hage() {
      return server.getLevel(HageWorld.LEVEL);
   }

   private static ServerPlayer player(String role) {
      return server.getPlayerList().getPlayerByName("A".equals(role) ? "RelicQaA" : "RelicQaB");
   }

   private static void prep(ServerPlayer p, double x, double y, double z) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 10);
      CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
      p.getInventory().clearContent();
      p.setInvulnerable(true);
      p.setHealth(p.getMaxHealth());
      tp(p, x, y, z);
   }

   private static void tp(ServerPlayer p, double x, double y, double z) {
      p.teleportTo(hage(), x, y, z, Set.of(), 180.0F, 0.0F, true);
   }

   private static void killMob(ServerPlayer killer, LivingEntity mob) {
      ServerLevel level = hage();

      for (int i = 0; i < 6 && mob.isAlive(); i++) {
         mob.invulnerableTime = 0;
         mob.hurtServer(level, level.damageSources().playerAttack(killer), 10000.0F);
      }
   }

   private static Optional<RelicRun> run(String id) {
      return id == null ? Optional.empty() : RelicRunData.of(server).runs().get(id);
   }

   private static Optional<PlaceRun> place(String id) {
      return id == null ? Optional.empty() : PlaceService.get(id);
   }

   private static long lockoutMins(ServerPlayer p, String placeId, RelicState.Reason reason) {
      long now = System.currentTimeMillis();
      return RelicService.get(p).lockedOut(placeId, now).filter(l -> l.reason() == reason).map(l -> (l.untilEpochMs() - now) / 60000L).orElse(-1L);
   }

   private static void cmd(String role, String line) {
      try {
         Files.writeString(DIR.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static Map<?, ?> view(String role) {
      Path f = DIR.resolve("view_" + role + ".json");
      if (!Files.exists(f)) {
         return Map.of();
      } else {
         try {
            Map<?, ?> m = (Map<?, ?>)new Gson().fromJson(Files.readString(f), Map.class);
            return m == null ? Map.of() : m;
         } catch (Exception var3) {
            return Map.of();
         }
      }
   }

   private static boolean boolView(String role, String key) {
      return Boolean.TRUE.equals(view(role).get(key));
   }

   private static int relicCountView(String role, String id) {
      return view(role).get("relicCounts") instanceof Map<?, ?> counts && counts.get(id) instanceof Number n ? n.intValue() : 0;
   }

   private static int intView(String role, String key) {
      return view(role).get(key) instanceof Number n ? n.intValue() : 0;
   }

   private static long longView(String role, String key) {
      return view(role).get(key) instanceof Number n ? n.longValue() : -1L;
   }

   private static String strView(String role, String key) {
      Object v = view(role).get(key);
      return v == null ? "" : String.valueOf(v);
   }

   private static List<String> listView(String role, String key) {
      return view(role).get(key) instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of();
   }

   private static void write(Path file, String text) {
      try {
         Files.createDirectories(file.toAbsolutePath().getParent());
         Files.writeString(file, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish() {
      finished = true;
      boolean passed = !CHECKS.isEmpty() && CHECKS.values().stream().allMatch("pass"::equals) && at >= STEPS.size();
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", passed ? "passed" : "failed");
      report.put("passed", CHECKS.values().stream().filter("pass"::equals).count());
      report.put("total", STEPS.size());
      report.put("checks", CHECKS);
      report.put("details", DETAILS);
      String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(report);
      write(Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json")), json);
      write(DIR.resolve("server-audit.json"), json);
      write(DIR.resolve("done"), "ok");
      server.halt(false);
   }

   private record Step(String name, int min, int max, Runnable act, BooleanSupplier ok) {
   }
}
