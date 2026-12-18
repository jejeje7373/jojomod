package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.npc.CloverFighter;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class RevchiBindingPvpServerAudit {
   private static final String USER_A = "RevchiQaA";
   private static final String USER_B = "RevchiQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final int HEADLINE_TRIALS = 5;
   private static final int METRICS_WAIT_TICKS = 600;
   private static final double LOCK_RING_TOL = 0.1;
   private static final double MAX_FRAME_JUMP = 1.0;
   private static final double MISS_MARGIN = 0.3;
   private static final List<RevchiBindingPvpServerAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castAcceptedTick = -1L;
   private static boolean trialDamaged;
   private static boolean trialBound;
   private static boolean trialSealed;
   private static long trialLockAge;
   private static boolean trialCoverBlocked;
   private static boolean trialSightAtLock;
   private static double trialAimErr = -1.0;
   private static long trialDodgeAge = -1L;
   private static boolean npcCastFired;
   @Nullable
   private static Mob npcCaster;
   private static long npcLaunchTick = -1L;
   private static long npcImpactTick = -1L;
   private static long npcEndTick = -1L;
   private static boolean npcBusyAt35;
   private static boolean npcFreeAt41;
   private static float bStartHealth;
   @Nullable
   private static Vec3 aimAtLock;
   @Nullable
   private static Vec3 posBAtImpact;
   private static boolean finished;
   @Nullable
   private static String finishReason;
   private static int finishWaitTicks;
   private static long startedNs;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Set<String> MEASURED = Set.of("escape_juke_lock", "escape_reaction_250");
   private static final Map<String, int[]> MODE_TALLY = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private RevchiBindingPvpServerAudit() {
   }

   private static List<RevchiBindingPvpServerAudit.Trial> buildTrials() {
      List<RevchiBindingPvpServerAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 5; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("walk_strafe", i, -1.8, 151.0, -9.0, -90.0F, true, false));
      }

      for (int i = 1; i <= 5; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("sprint_strafe", i, -3.0, 151.0, -9.0, -90.0F, true, false));
      }

      for (int i = 1; i <= 5; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("sprint_diag", i, -2.4, 151.0, -7.2, -135.0F, true, false));
      }

      for (int i = 1; i <= 5; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("sprint_jump", i, -3.0, 151.0, -9.0, -90.0F, true, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("ledge_elevated", i, -2.0, 153.0, -9.0, -90.0F, true, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("escape_juke_lock", i, -2.6, 151.0, -9.0, -90.0F, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("escape_dodge", i, 0.5, 151.0, -8.5, -90.0F, false, false));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("escape_reaction_200", i, i % 2 == 1 ? 0.5 : -1.8, 151.0, -9.0, -90.0F, false, false));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("escape_reaction_250", i, i % 2 == 1 ? 0.5 : -1.8, 151.0, -9.0, -90.0F, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("wall_cover", i, -1.6, 151.0, -8.5, -90.0F, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new RevchiBindingPvpServerAudit.Trial("bad_aim", i, 0.5, 151.0, -9.0, -90.0F, false, false));
      }

      out.add(new RevchiBindingPvpServerAudit.Trial("npc_revchi_story", 1, 0.5, 151.0, -7.5, 0.0F, true, true));
      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         resetArena(server.overworld(), "flat");
         writeText(DIR.resolve("ready"), "ok");
         log("RevchiBindingPvpServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.HIGH,
            PlayerLoggedInEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  String var3 = p.getPlainTextName();
                  if ("RevchiQaA".equals(var3) || "RevchiQaB".equals(var3)) {
                     if (!CloverStats.rollDone(p)) {
                        CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                     }

                     p.setData(CloverAttachments.HAGE_PLACED, true);
                     p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                     ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
                     CloverPages.qaOpenAll(p);
                     ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "RevchiQaA".equals(var3) ? "revchi" : "mars", List.of());
                     p.setGameMode(GameType.SURVIVAL);
                     p.setInvulnerable(false);
                     p.teleportTo(
                        server.overworld(), 0.5, 151.0, "RevchiQaA".equals(var3) ? 0.5 : -9.0, Set.of(), "RevchiQaA".equals(var3) ? 180.0F : 0.0F, 0.0F, true
                     );
                     log("Logged in " + var3);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && castAcceptedTick >= 0L && !e.getEntity().level().isClientSide()) {
            if (e.getEntity() instanceof ServerPlayer p && "RevchiQaB".equals(p.getPlainTextName())) {
               trialDamaged = true;
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void resetArena(ServerLevel level, String mode) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -18; x <= 18; x++) {
         for (int z = -18; z <= 18; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 158; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      if ("ledge_elevated".equals(mode)) {
         for (int x = -10; x <= 10; x++) {
            for (int z = -14; z <= -6; z++) {
               for (int y = 151; y <= 152; y++) {
                  level.setBlock(pos.set(x, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               }
            }
         }
      } else if ("wall_cover".equals(mode)) {
         for (int x = -1; x <= 4; x++) {
            for (int y = 151; y <= 153; y++) {
               level.setBlock(pos.set(x, y, -5), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
         }
      }
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void tick() {
      if (!finished && server != null) {
         if (finishReason != null) {
            boolean metrics = Files.exists(DIR.resolve("client_metrics_A.json")) && Files.exists(DIR.resolve("client_metrics_B.json"));
            if (metrics || ++finishWaitTicks > 600) {
               judge(finishReason);
            }
         } else if (System.nanoTime() - startedNs > 1800000000000L) {
            finish("timeout");
         } else {
            ServerPlayer a = player("RevchiQaA");
            ServerPlayer b = player("RevchiQaB");
            if (a != null && b != null) {
               ServerLevel level = server.overworld();
               long now = level.getGameTime();
               if (trialIdx < 0) {
                  if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                     startTrial(0, a, b, level, now);
                  }
               } else if (trialIdx >= TRIALS.size()) {
                  finish("complete");
               } else {
                  RevchiBindingPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  long age = now - phaseStartTick;
                  LivingEntity caster = (LivingEntity)(t.npc() ? npcCaster : a);
                  if (t.npc() && !npcCastFired && npcCaster != null && age >= 12L) {
                     npcCastFired = true;
                     boolean ok = CloverCastService.tryCastNpc(npcCaster, "revchi_iron_chain_binding", () -> b.position().add(0.0, 1.0, 0.0));
                     if (ok) {
                        CloverCastService.Running running = CloverCastService.casting(npcCaster);
                        if (running != null) {
                           castAcceptedTick = running.startTick();
                           npcLaunchTick = running.launchTick() - running.startTick();
                           npcImpactTick = running.impactTick() - running.startTick();
                           npcEndTick = running.endTick() - running.startTick();
                        }
                     }
                  }

                  if (!t.npc() && castAcceptedTick < 0L) {
                     CloverCastService.Running running = CloverCastService.casting(a);
                     if (running != null && "revchi_iron_chain_binding".equals(running.moveId())) {
                        castAcceptedTick = running.startTick();
                     }
                  }

                  if (castAcceptedTick >= 0L && caster != null) {
                     long castAge = now - castAcceptedTick;
                     if (!t.npc()) {
                        if (trialDodgeAge < 0L && CloverDefaultDodge.isDodgingAny(b, now)) {
                           trialDodgeAge = castAge;
                        }

                        if (castAge == CloverRevchiKit.binding().commit() - 1) {
                           Vec3 to = b.position().add(0.0, b.getBbHeight() * 0.55, 0.0).subtract(a.getEyePosition()).normalize();
                           trialAimErr = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, to.dot(a.getLookAngle())))));
                        }

                        if (trialLockAge < 0L && CloverRevchiCombat.qaHomingLocked(a)) {
                           trialLockAge = castAge;
                           aimAtLock = CloverRevchiCombat.qaAim(a);
                           trialSightAtLock = CloverRevchiCombat.qaBindingSight(a, b);
                        }

                        if (CloverRevchiCombat.qaCoverBlocked(a)) {
                           trialCoverBlocked = true;
                        }

                        if (castAge == CloverRevchiKit.binding().impact()) {
                           posBAtImpact = b.position();
                        }
                     } else {
                        if (castAge == 35L) {
                           npcBusyAt35 = CloverRevchiCombat.busy(caster) && CloverCastService.casting(caster) != null;
                        }

                        if (castAge == 41L) {
                           npcFreeAt41 = !CloverRevchiCombat.busy(caster) && CloverCastService.casting(caster) == null;
                        }
                     }

                     if (b.getHealth() < bStartHealth - 0.05F) {
                        trialDamaged = true;
                     }

                     if (CloverRevchiCombat.qaIsBound(b)) {
                        trialBound = true;
                     }

                     if (CloverRevchiCombat.qaIsManaSealed(b)) {
                        trialSealed = true;
                     }
                  }

                  int doneAfter = t.npc() ? 46 : 36;
                  boolean doneCast = castAcceptedTick >= 0L && now >= castAcceptedTick + doneAfter;
                  boolean timedOut = age >= 120L;
                  if (doneCast || timedOut) {
                     recordTrial(t, a, b, now);
                     int next = trialIdx + 1;
                     if (next >= TRIALS.size()) {
                        finish("complete");
                     } else {
                        startTrial(next, a, b, level, now);
                     }
                  }
               }
            }
         }
      }
   }

   private static void startTrial(int index, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      if (npcCaster != null) {
         CloverRevchiCombat.resetActorForQa(npcCaster);
         npcCaster.discard();
         npcCaster = null;
      }

      if (TRIALS.get(index).mode().startsWith("escape_reaction")) {
         if (!"yuno".equals(CloverPlayerGrimoire.owned(b) == null ? null : CloverPlayerGrimoire.owned(b).id())) {
            ServerSkillTwoPlayerDirector.equipAndApplyNodes(b, "yuno", List.of());
         }

         CloverDefaultDodge.clearCooldown(b);
      }

      trialIdx = index;
      phaseStartTick = now;
      castAcceptedTick = -1L;
      trialDamaged = false;
      trialBound = false;
      trialSealed = false;
      trialLockAge = -1L;
      trialCoverBlocked = false;
      trialSightAtLock = true;
      trialAimErr = -1.0;
      trialDodgeAge = -1L;
      npcCastFired = false;
      npcLaunchTick = -1L;
      npcImpactTick = -1L;
      npcEndTick = -1L;
      npcBusyAt35 = false;
      npcFreeAt41 = false;
      aimAtLock = null;
      posBAtImpact = null;
      CloverRevchiCombat.resetActorForQa(a);
      CloverRevchiCombat.resetActorForQa(b);
      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      ServerSkillTwoPlayerDirector.clearCooldowns(b);
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);
      RevchiBindingPvpServerAudit.Trial t = TRIALS.get(index);
      resetArena(level, t.mode());
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      a.getFoodData().setFoodLevel(20);
      b.getFoodData().setFoodLevel(20);
      bStartHealth = b.getHealth();
      CloverMana.set(a, CloverMana.max(a));
      CloverMana.set(b, CloverMana.max(b));
      a.setDeltaMovement(Vec3.ZERO);
      b.setDeltaMovement(Vec3.ZERO);
      a.teleportTo(level, t.npc() ? 6.5 : 0.5, 151.0, t.npc() ? -3.5 : 0.5, Set.of(), t.npc() ? 135.0F : 180.0F, 0.0F, true);
      b.teleportTo(level, t.startX(), t.startY(), t.startZ(), Set.of(), t.yawB(), 0.0F, true);
      if (t.npc()) {
         Mob boss = FighterKits.spawn(level, "chain_bandit", new Vec3(0.5, 151.0, 0.5), 180.0F);
         if (boss != null && FighterKits.attach(boss, "chain_bandit", 5, b.getUUID())) {
            if (boss instanceof CloverFighter f) {
               f.setBrain(null);
            }

            boss.setNoAi(true);
            boss.setSilent(true);
            npcCaster = boss;
         }
      }

      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(RevchiBindingPvpServerAudit.Trial t, ServerPlayer a, ServerPlayer b, long now) {
      boolean hit = trialBound && trialSealed;
      int[] tally = MODE_TALLY.computeIfAbsent(t.mode(), ignored -> new int[3]);
      boolean aimerOff = !hit && !t.npc() && t.expectHit() && trialAimErr > CloverRevchiKit.binding().aim().coneDeg();
      if (hit) {
         tally[0]++;
      }

      if (aimerOff) {
         tally[2]++;
      }

      tally[1]++;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("npc", t.npc());
      row.put("castAccepted", castAcceptedTick >= 0L);
      row.put("damaged", trialDamaged);
      row.put("bound", trialBound);
      row.put("sealed", trialSealed);
      row.put("hit", hit);
      row.put("expectHit", t.expectHit());
      row.put("lockAge", trialLockAge);
      row.put("coverBlocked", trialCoverBlocked);
      row.put("sightAtLock", trialSightAtLock);
      row.put("aimErrDeg", Math.round(trialAimErr * 10.0) / 10.0);
      row.put("dodgeAge", trialDodgeAge);
      row.put("aimAtLock", vec(aimAtLock));
      if (aimAtLock != null) {
         row.put("aimAtLockExact", List.of(aimAtLock.x, aimAtLock.y, aimAtLock.z));
      }

      row.put("posBAtImpact", vec(posBAtImpact));
      double distAtImpact = aimAtLock != null && posBAtImpact != null ? r2(posBAtImpact.subtract(aimAtLock).horizontalDistance()) : -1.0;
      row.put("distAtImpact", distAtImpact);
      row.put("endPosB", vec(b.position()));
      if (t.npc()) {
         row.put("npcLaunchTick", npcLaunchTick);
         row.put("npcImpactTick", npcImpactTick);
         row.put("npcEndTick", npcEndTick);
         row.put("npcBusyAt35", npcBusyAt35);
         row.put("npcFreeAt41", npcFreeAt41);
      }

      ROWS.add(row);
      log(
         "Trial "
            + t.id()
            + ": accepted="
            + (castAcceptedTick >= 0L)
            + " bound="
            + trialBound
            + " sealed="
            + trialSealed
            + " lockAge="
            + trialLockAge
            + " cover="
            + trialCoverBlocked
            + " dist="
            + distAtImpact
            + " expect="
            + t.expectHit()
            + (t.npc() ? " npc=" + npcLaunchTick + "/" + npcImpactTick + "/" + npcEndTick + " busy35=" + npcBusyAt35 + " free41=" + npcFreeAt41 : "")
      );
   }

   private static void finish(String reason) {
      if (finishReason == null) {
         finishReason = reason;
         if (npcCaster != null) {
            CloverRevchiCombat.resetActorForQa(npcCaster);
            npcCaster.discard();
            npcCaster = null;
         }

         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
      }
   }

   private static void judge(String reason) {
      finished = true;
      Map<String, Object> summary = new LinkedHashMap<>();
      Map<String, Object> rates = new LinkedHashMap<>();
      List<String> failures = new ArrayList<>();
      if (!"complete".equals(reason)) {
         failures.add("Audit ended early: " + reason);
      }

      for (Entry<String, int[]> e : MODE_TALLY.entrySet()) {
         rates.put(e.getKey(), e.getValue()[0] + "/" + e.getValue()[1]);
      }

      CloverRevchiKit.MoveSpec binding = CloverRevchiKit.binding();
      long lockAge = binding.effectiveHomingEnd();
      double missDist = binding.radius() + 0.3;

      for (Map<String, Object> row : ROWS) {
         Object id = row.get("trial");
         String mode = (String)row.get("mode");
         if (!Boolean.TRUE.equals(row.get("castAccepted"))) {
            failures.add("Cast not accepted in " + id);
         }

         if (Boolean.FALSE.equals(row.get("npc"))) {
            long got = (Long)row.get("lockAge");
            if (!"wall_cover".equals(mode)) {
               if (got != lockAge) {
                  failures.add("Homing locked at age " + got + ", want the kit homingEnd = " + lockAge + " in " + id);
               }
            } else {
               if (got < 0L || got > lockAge) {
                  failures.add("Homing lock at age " + got + " (want <= " + lockAge + ") in " + id);
               }

               if (!Boolean.TRUE.equals(row.get("coverBlocked")) && Boolean.TRUE.equals(row.get("sightAtLock"))) {
                  failures.add("Cover never hid the defender from the chains in " + id);
               }
            }

            if ((mode.startsWith("escape_") || "bad_aim".equals(mode)) && !MEASURED.contains(mode)) {
               double dist = (Double)row.get("distAtImpact");
               if (dist <= missDist) {
                  failures.add("Chains landed " + dist + " b from the defender (want > ring " + binding.radius() + " + 0.3) in " + id);
               }
            }
         }

         if (Boolean.TRUE.equals(row.get("npc"))) {
            if (!Long.valueOf(22L).equals(row.get("npcLaunchTick"))
               || !Long.valueOf(27L).equals(row.get("npcImpactTick"))
               || !Long.valueOf(40L).equals(row.get("npcEndTick"))) {
               failures.add("NPC Revchi timing drifted: " + row.get("npcLaunchTick") + "/" + row.get("npcImpactTick") + "/" + row.get("npcEndTick"));
            }

            if (!Boolean.TRUE.equals(row.get("npcBusyAt35")) || !Boolean.TRUE.equals(row.get("npcFreeAt41"))) {
               failures.add("NPC Revchi busy window drifted: busy35=" + row.get("npcBusyAt35") + " free41=" + row.get("npcFreeAt41"));
            }
         }
      }

      List<Map<String, Object>> hitTable = new ArrayList<>();
      StringBuilder md = new StringBuilder("| Mode | Hits / trials | Expected | Pass |\n|---|---:|---|---|\n");

      for (String modex : TRIALS.stream().map(RevchiBindingPvpServerAudit.Trial::mode).distinct().toList()) {
         checkRate(modex, failures, hitTable, md);
      }

      Map<String, Object> clients = checkClients(failures);
      String status = failures.isEmpty() ? "passed" : "failed";
      summary.put("status", status);
      summary.put("reason", reason);
      summary.put("rates", rates);
      summary.put("hitTable", hitTable);
      summary.put("clients", clients);
      summary.put("failures", failures);
      summary.put("trials", ROWS);
      summary.put("log", LOG);
      String mdText = "# Revchi Binding PvP server audit: "
         + status
         + "\n\n"
         + md
         + (failures.isEmpty() ? "" : "\nFailures:\n- " + String.join("\n- ", failures) + "\n");

      try {
         Path out = server.getWorldPath(LevelResource.ROOT).getParent().resolve("audit/server-audit.json");
         Files.createDirectories(out.getParent());
         Files.writeString(out, JSON.toJson(summary));
         Files.writeString(out.resolveSibling("server-audit.md"), mdText);
         Files.writeString(DIR.resolve("server-audit.json"), JSON.toJson(summary));
         Files.writeString(DIR.resolve("server-audit.md"), mdText);
      } catch (IOException var17) {
         throw new UncheckedIOException(var17);
      }

      writeText(DIR.resolve("done"), status);
      log("RevchiBindingPvpServerAudit finished: " + status + " rates=" + rates + " failures=" + failures);
      server.halt(false);
   }

   private static void checkRate(String mode, List<String> failures, List<Map<String, Object>> table, StringBuilder md) {
      List<RevchiBindingPvpServerAudit.Trial> planned = TRIALS.stream().filter(tx -> tx.mode().equals(mode)).toList();
      boolean expectHit = planned.getFirst().expectHit();
      int[] t = MODE_TALLY.getOrDefault(mode, new int[3]);
      int want = expectHit ? planned.size() : 0;
      boolean pass = t[1] == planned.size() && (MEASURED.contains(mode) || (expectHit ? t[0] + t[2] == want && t[2] <= 1 : t[0] == 0));
      if (t[1] < planned.size()) {
         failures.add(mode + ": ran " + t[1] + "/" + planned.size());
      } else if (!pass) {
         failures.add(mode + ": hits " + t[0] + "/" + t[1] + " (" + t[2] + " with A's aim off), want " + want + "/" + planned.size());
      }

      Map<String, Object> row = new LinkedHashMap<>();
      row.put("mode", mode);
      row.put("hits", t[0]);
      row.put("trials", t[1]);
      row.put("planned", planned.size());
      row.put("expectHit", expectHit);
      row.put("aimerOff", t[2]);
      row.put("pass", pass);
      table.add(row);
      md.append("| ")
         .append(mode)
         .append(" | ")
         .append(t[0])
         .append(" / ")
         .append(t[1])
         .append(t[2] > 0 ? " (" + t[2] + " aim off)" : "")
         .append(" | ")
         .append(MEASURED.contains(mode) ? "measured" : (expectHit ? "all hit" : "all miss"))
         .append(" | ")
         .append(MEASURED.contains(mode) ? "n/a" : (pass ? "yes" : "NO"))
         .append(" |\n");
   }

   private static Map<String, Object> checkClients(List<String> failures) {
      Map<String, Object> out = new LinkedHashMap<>();
      JsonObject a = readJson(DIR.resolve("client_metrics_A.json"));
      JsonObject b = readJson(DIR.resolve("client_metrics_B.json"));
      if (a == null) {
         failures.add("Client A metrics missing");
      } else if (a.get("sawCasterWarningBug").getAsBoolean()) {
         failures.add("Caster A saw his own Binding warning");
      }

      if (b == null) {
         failures.add("Client B metrics missing");
         return out;
      } else {
         if (b.get("defenderWarningTicks").getAsInt() <= 0) {
            failures.add("Defender B never saw the warning");
         }

         if (!b.get("sawLockedWarning").getAsBoolean()) {
            failures.add("Defender B never saw a locked warning");
         }

         if (b.has("boundInMissModes")) {
            for (JsonElement id : b.getAsJsonArray("boundInMissModes")) {
               boolean serverHit = ROWS.stream().anyMatch(r -> id.getAsString().equals(r.get("trial")) && Boolean.TRUE.equals(r.get("hit")));
               if (!serverHit) {
                  failures.add("Defender B saw a phantom bind on a miss in " + id.getAsString());
               }
            }
         }

         double jump = b.get("maxFrameJump").getAsDouble();
         out.put("maxFrameJump", jump);
         out.put("maxFrameJumpTrial", b.has("maxFrameJumpTrial") ? b.get("maxFrameJumpTrial").getAsString() : "");
         if (b.get("smoothFrameSamples").getAsInt() <= 0) {
            failures.add("Defender B drew no warning frames");
         }

         if (jump > 1.0) {
            failures.add("Warning ring jumped " + jump + " b in one frame-tick (limit 1.0) in " + out.get("maxFrameJumpTrial"));
         }

         JsonObject rings = b.has("lockRings") ? b.getAsJsonObject("lockRings") : new JsonObject();
         Map<String, Object> ringGaps = new LinkedHashMap<>();

         for (Map<String, Object> row : ROWS) {
            if (Boolean.FALSE.equals(row.get("npc"))) {
               String idx = (String)row.get("trial");
               List<Double> aim = (List<Double>)row.get("aimAtLockExact");
               JsonArray ring = rings.has(idx) ? rings.getAsJsonArray(idx) : null;
               if (aim != null && ring != null) {
                  double gap = Math.hypot(ring.get(0).getAsDouble() - aim.get(0), ring.get(1).getAsDouble() - aim.get(2));
                  double drift = ring.get(2).getAsDouble();
                  ringGaps.put(idx, List.of(Math.round(gap * 1000.0) / 1000.0, Math.round(drift * 1000.0) / 1000.0));
                  if (gap > 0.1) {
                     failures.add("Defender's locked ring sat " + r2(gap) + " b from the server's lock aim in " + idx);
                  }

                  if (drift > 0.1) {
                     failures.add("Defender's locked ring drifted " + r2(drift) + " b after locking in " + idx);
                  }
               } else {
                  failures.add("No locked ring / server lock aim to compare in " + idx);
               }
            }
         }

         out.put("lockRingGapAndDrift", ringGaps);
         return out;
      }
   }

   @Nullable
   private static JsonObject readJson(Path p) {
      try {
         return Files.exists(p) ? JsonParser.parseString(Files.readString(p)).getAsJsonObject() : null;
      } catch (RuntimeException | IOException var2) {
         log("Could not read " + p + ": " + var2);
         return null;
      }
   }

   @Nullable
   private static List<Double> vec(@Nullable Vec3 v) {
      return v == null ? null : List.of(r2(v.x), r2(v.y), r2(v.z));
   }

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static void writeText(Path path, String text) {
      try {
         Files.createDirectories(path.getParent());
         Files.writeString(path, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[RevchiBindingPvpQA] {}", msg);
   }

   private record Trial(String mode, int index, double startX, double startY, double startZ, float yawB, boolean expectHit, boolean npc) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
