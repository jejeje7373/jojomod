package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverSekkeCombat;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverPages;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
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
import java.util.Map.Entry;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

public final class SekkeLizardPvpServerAudit {
   private static final String USER_A = "SekkeQaA";
   private static final String USER_B = "SekkeQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<SekkeLizardPvpServerAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castAcceptedTick = -1L;
   private static boolean trialDamaged;
   private static boolean trialVenom;
   private static float bStartHealth;
   private static boolean finished;
   private static long startedNs;
   @Nullable
   private static Vec3 bAtLock;
   @Nullable
   private static Vec3 bAtImpact;
   private static double bPrevX;
   private static long bTurnAge = -1L;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Map<String, int[]> MODE_TALLY = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private SekkeLizardPvpServerAudit() {
   }

   private static List<SekkeLizardPvpServerAudit.Trial> buildTrials() {
      List<SekkeLizardPvpServerAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("close_beside_crouch", i, 0.5, 151.0, -4.5, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("point_blank", i, 0.5, 151.0, -1.6, 0.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("shoulder_near_post", i, 1.5, 151.0, -5.5, 0.0F, true));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("walk_strafe", i, -2.5, 151.0, -4.8, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("sprint_strafe", i, -2.5, 151.0, -4.8, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("step_climb", i, -1.2, 152.0, -4.8, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("pillar_corner", i, 1.0, 151.0, -5.2, 90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("escape_mars_dodge", i, 0.5, 151.0, -4.8, -90.0F, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("escape_sprint_juke", i, -2.5, 151.0, -4.8, -90.0F, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new SekkeLizardPvpServerAudit.Trial("wide_wall_cover", i, 0.5, 151.0, -5.5, 0.0F, false));
      }

      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         resetArena(server.overworld(), "flat");
         writeText(DIR.resolve("ready"), "ok");
         log("SekkeLizardPvpServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.HIGH,
            PlayerLoggedInEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  String var3 = p.getPlainTextName();
                  if ("SekkeQaA".equals(var3) || "SekkeQaB".equals(var3)) {
                     if (!CloverStats.rollDone(p)) {
                        CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                     }

                     p.setData(CloverAttachments.HAGE_PLACED, true);
                     p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                     ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
                     CloverPages.qaOpenAll(p);
                     ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "SekkeQaA".equals(var3) ? "sekke" : "mars", List.of());
                     p.setGameMode(GameType.SURVIVAL);
                     p.setInvulnerable(false);
                     p.teleportTo(
                        server.overworld(), 0.5, 151.0, "SekkeQaA".equals(var3) ? 0.5 : -4.5, Set.of(), "SekkeQaA".equals(var3) ? 180.0F : 0.0F, 0.0F, true
                     );
                     log("Logged in " + var3);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && castAcceptedTick >= 0L && !e.getEntity().level().isClientSide()) {
            if (e.getEntity() instanceof ServerPlayer p && "SekkeQaB".equals(p.getPlainTextName())) {
               trialDamaged = true;
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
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

      switch (mode) {
         case "shoulder_near_post":
            for (int y = 151; y <= 152; y++) {
               level.setBlock(pos.set(1, y, -1), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
            break;
         case "step_climb":
            for (int x = -10; x <= 10; x++) {
               for (int z = -12; z <= -2; z++) {
                  level.setBlock(pos.set(x, 151, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               }
            }
            break;
         case "pillar_corner":
            for (int x = -2; x <= -1; x++) {
               for (int y = 151; y <= 153; y++) {
                  level.setBlock(pos.set(x, y, -3), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               }
            }
            break;
         case "wide_wall_cover":
            for (int x = -3; x <= 3; x++) {
               for (int y = 151; y <= 153; y++) {
                  level.setBlock(pos.set(x, y, -3), Blocks.STONE_BRICKS.defaultBlockState(), 2);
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
         if (System.nanoTime() - startedNs > 900000000000L) {
            finish("timeout");
         } else {
            ServerPlayer a = player("SekkeQaA");
            ServerPlayer b = player("SekkeQaB");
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
                  SekkeLizardPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  long age = now - phaseStartTick;
                  if (castAcceptedTick < 0L) {
                     CloverCastService.Running running = CloverCastService.casting(a);
                     if (running != null && "sekke_poison_lizard".equals(running.moveId())) {
                        castAcceptedTick = running.startTick();
                     }
                  }

                  if (castAcceptedTick >= 0L) {
                     long castAge = now - castAcceptedTick;
                     if (castAge == 0L
                        || castAge == 24L
                        || castAge == 28L
                        || castAge == 32L
                        || castAge == 36L
                        || castAge == 37L
                        || castAge == 40L
                        || castAge == 44L
                        || castAge == 50L) {
                        log(t.id() + " t" + castAge + " B=" + List.<Double>of(r2(b.getX()), r2(b.getY()), r2(b.getZ())));
                     }

                     if (castAge == 37L) {
                        bAtLock = b.position();
                     }

                     if (castAge == 44L) {
                        bAtImpact = b.position();
                     }

                     if (castAge > 24L && bTurnAge < 0L && b.getX() < bPrevX - 0.01) {
                        bTurnAge = castAge;
                     }

                     bPrevX = b.getX();
                     if (b.getHealth() < bStartHealth - 0.05F) {
                        trialDamaged = true;
                     }

                     CloverSekkeStatus st = CloverSekkeStatus.of(b);
                     if (st != null && st.venom().stream().anyMatch(v -> v.stacks() > 0 && v.until() > now)) {
                        trialVenom = true;
                     }
                  }

                  boolean doneCast = castAcceptedTick >= 0L && now >= castAcceptedTick + 54L;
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
      trialIdx = index;
      bAtLock = null;
      bAtImpact = null;
      bTurnAge = -1L;
      phaseStartTick = now;
      castAcceptedTick = -1L;
      trialDamaged = false;
      trialVenom = false;
      CloverSekkeCombat.clearActorForQa(a);
      CloverSekkeCombat.clearActorForQa(b);
      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      ServerSkillTwoPlayerDirector.clearCooldowns(b);
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);
      SekkeLizardPvpServerAudit.Trial t = TRIALS.get(index);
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
      a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 180.0F, 0.0F, true);
      b.teleportTo(level, t.startX(), t.startY(), t.startZ(), Set.of(), t.yawB(), 0.0F, true);
      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(SekkeLizardPvpServerAudit.Trial t, ServerPlayer a, ServerPlayer b, long now) {
      boolean hit = trialDamaged && trialVenom;
      int[] tally = MODE_TALLY.computeIfAbsent(t.mode(), ignored -> new int[2]);
      if (hit) {
         tally[0]++;
      }

      tally[1]++;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("castAccepted", castAcceptedTick >= 0L);
      row.put("damaged", trialDamaged);
      row.put("venom", trialVenom);
      row.put("hit", hit);
      row.put("expectHit", t.expectHit());
      row.put("endPosB", List.of(r2(b.getX()), r2(b.getY()), r2(b.getZ())));
      if (bAtLock != null && bAtImpact != null) {
         row.put("bRanLockToImpact", r2(bAtLock.subtract(bAtImpact).horizontalDistance()));
      }

      if ("escape_sprint_juke".equals(t.mode())) {
         row.put("bTurnServerAge", bTurnAge);
      }

      ROWS.add(row);
      log(
         "Trial "
            + t.id()
            + ": accepted="
            + (castAcceptedTick >= 0L)
            + " dmg="
            + trialDamaged
            + " venom="
            + trialVenom
            + " expect="
            + t.expectHit()
            + " endB="
            + row.get("endPosB")
      );
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
         Map<String, Object> summary = new LinkedHashMap<>();
         Map<String, Object> rates = new LinkedHashMap<>();
         List<String> failures = new ArrayList<>();
         if (!"complete".equals(reason)) {
            failures.add("Audit ended early: " + reason);
         }

         for (Entry<String, int[]> e : MODE_TALLY.entrySet()) {
            rates.put(e.getKey(), e.getValue()[0] + "/" + e.getValue()[1]);
         }

         for (Map<String, Object> row : ROWS) {
            if (!Boolean.TRUE.equals(row.get("castAccepted"))) {
               failures.add("Cast not accepted in " + row.get("trial"));
            }
         }

         checkRate("close_beside_crouch", 2, 2, true, failures);
         checkRate("point_blank", 2, 2, true, failures);
         checkRate("shoulder_near_post", 2, 2, true, failures);
         checkRate("walk_strafe", 2, 3, true, failures);
         checkRate("sprint_strafe", 1, 2, true, failures);
         checkRate("step_climb", 2, 2, true, failures);
         checkRate("pillar_corner", 1, 2, true, failures);
         checkRate("escape_mars_dodge", 0, 2, false, failures);
         checkRate("escape_sprint_juke", 0, 2, false, failures);
         checkRate("wide_wall_cover", 0, 2, false, failures);
         String status = failures.isEmpty() ? "passed" : "failed";
         summary.put("status", status);
         summary.put("reason", reason);
         summary.put("rates", rates);
         summary.put("failures", failures);
         summary.put("trials", ROWS);
         summary.put("log", LOG);

         try {
            Path out = server.getWorldPath(LevelResource.ROOT).getParent().resolve("audit/server-audit.json");
            Files.createDirectories(out.getParent());
            Files.writeString(out, JSON.toJson(summary));
            Files.writeString(DIR.resolve("server-audit.json"), JSON.toJson(summary));
         } catch (IOException var6) {
            throw new UncheckedIOException(var6);
         }

         writeText(DIR.resolve("done"), status);
         log("SekkeLizardPvpServerAudit finished: " + status + " rates=" + rates + " failures=" + failures);
         server.halt(false);
      }
   }

   private static void checkRate(String mode, int boundHits, int expectedTotal, boolean min, List<String> failures) {
      int[] t = MODE_TALLY.getOrDefault(mode, new int[2]);
      if (t[1] < expectedTotal) {
         failures.add(mode + ": ran " + t[1] + "/" + expectedTotal);
      } else {
         if (min && t[0] < boundHits) {
            failures.add(mode + ": hits " + t[0] + "/" + t[1] + " < " + boundHits);
         }

         if (!min && t[0] > boundHits) {
            failures.add(mode + ": false hits " + t[0] + "/" + t[1] + " > " + boundHits);
         }
      }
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
      BlockClover.LOGGER.info("[SekkeLizardPvpQA] {}", msg);
   }

   private record Trial(String mode, int index, double startX, double startY, double startZ, float yawB, boolean expectHit) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
