package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class HeathFangPvpServerAudit {
   private static final String USER_A = "FangQaA";
   private static final String USER_B = "FangQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final boolean PRE_WAVE2 = "1".equals(System.getenv("CLOVER_QA_HEATH_PRE_WAVE2"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<HeathFangPvpServerAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castAcceptedTick = -1L;
   private static boolean trialHit;
   private static double trialDamage;
   private static int trialFrost;
   private static boolean finished;
   private static long startedNs;
   private static long trialsStartedNs;
   @Nullable
   private static Vec3 pressAim;
   @Nullable
   private static Vec3 lockAim;
   @Nullable
   private static Vec3 posBAtCast;
   @Nullable
   private static Vec3 posBAtLock;
   @Nullable
   private static Vec3 posBAtImpact;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Map<String, int[]> MODE_TALLY = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private HeathFangPvpServerAudit() {
   }

   private static List<HeathFangPvpServerAudit.Trial> buildTrials() {
      List<HeathFangPvpServerAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("stand", i, 0.5, 151.0, 0.5, 0.5, 151.0, 9.5, 180.0F, true));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("walk_strafe", i, 0.5, 151.0, 0.5, -3.0, 151.0, 9.5, -90.0F, true));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("sprint_strafe", i, 0.5, 151.0, 0.5, -4.0, 151.0, 9.5, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("sprint_away", i, 0.5, 151.0, 0.5, 0.5, 151.0, 5.0, 0.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("sprint_jump", i, 0.5, 151.0, 0.5, -3.5, 151.0, 9.5, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("step_1b", i, 0.5, 151.0, 0.5, 3.0, 152.0, -8.5, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("ledge_2b", i, -8.5, 151.0, 0.5, -10.5, 153.0, -8.5, -90.0F, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("escape_dodge", i, 0.5, 151.0, 0.5, -1.5, 151.0, 9.5, -90.0F, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("escape_sprint_dodge", i, 0.5, 151.0, 0.5, -3.5, 151.0, 9.5, -90.0F, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new HeathFangPvpServerAudit.Trial("bad_aim", i, 0.5, 151.0, 0.5, 0.5, 151.0, 9.5, 180.0F, false));
      }

      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildArena(server.overworld());
         writeText(DIR.resolve("ready"), "ok");
         log("HeathFangPvpServerAudit ready (preWave2=" + PRE_WAVE2 + ", trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var5 = p.getPlainTextName();
            if ("FangQaA".equals(var5) || "FangQaB".equals(var5)) {
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               CloverStats.setLevel(p, 1);
               String book = "FangQaA".equals(var5) ? "heath" : "mars";
               CloverGrimoires.Book def = CloverGrimoires.book(book);
               if (def != null) {
                  CloverPlayerGrimoire.acquire(p, def);
                  CloverPlayerGrimoire.bind(p, def);
               }

               if ("FangQaA".equals(var5)) {
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
               }

               CloverPages.qaOpenAll(p);
               CloverPages.refresh(p);
               CloverMana.fill(p);
               p.setData(CloverSkills.SKILL_SAVE, CloverSkills.saveOf(p).withBook(book, List.of()));
               CloverSkills.onContextChanged(p);
               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(false);
               p.teleportTo(server.overworld(), 0.5, 151.0, "FangQaA".equals(var5) ? 0.5 : -8.5, Set.of(), "FangQaA".equals(var5) ? 180.0F : 0.0F, 0.0F, true);
               log("Logged in " + var5 + " (" + book + ")");
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && !e.getEntity().level().isClientSide()) {
            if (e.getEntity() instanceof ServerPlayer p && "FangQaB".equals(p.getPlainTextName())) {
               trialDamage = trialDamage + e.getInflictedDamage();
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void buildArena(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -22; x <= 22; x++) {
         for (int z = -22; z <= 22; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 158; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      for (int x = 2; x <= 12; x++) {
         for (int z = -13; z <= -5; z++) {
            level.setBlock(pos.set(x, 151, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
         }
      }

      for (int x = -13; x <= -3; x++) {
         for (int z = -12; z <= -6; z++) {
            level.setBlock(pos.set(x, 151, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            level.setBlock(pos.set(x, 152, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
         }
      }
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void tick() {
      if (!finished && server != null) {
         long nowNs = System.nanoTime();
         if (nowNs - startedNs <= 660000000000L && (trialsStartedNs <= 0L || nowNs - trialsStartedNs <= 240000000000L)) {
            ServerPlayer a = player("FangQaA");
            ServerPlayer b = player("FangQaB");
            if (a != null && b != null) {
               ServerLevel level = server.overworld();
               long now = level.getGameTime();
               if (trialIdx < 0) {
                  if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                     trialsStartedNs = nowNs;
                     startTrial(0, a, b, level, now);
                  }
               } else if (trialIdx >= TRIALS.size()) {
                  finish("complete");
               } else {
                  HeathFangPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  long age = now - phaseStartTick;
                  if (castAcceptedTick < 0L) {
                     long start = CloverHeathCombat.qaFangStart(a);
                     if (start >= phaseStartTick) {
                        castAcceptedTick = start;
                        pressAim = CloverHeathCombat.qaFangAim(a);
                        posBAtCast = b.position();
                     }
                  }

                  if (castAcceptedTick >= 0L) {
                     long castAge = now - castAcceptedTick;
                     if (castAge == 21L && posBAtLock == null) {
                        posBAtLock = b.position();
                        lockAim = CloverHeathCombat.qaFangAim(a);
                     }

                     if (castAge == 26L && posBAtImpact == null) {
                        posBAtImpact = b.position();
                        if (lockAim == null) {
                           lockAim = CloverHeathCombat.qaFangAim(a);
                        }
                     }

                     if (CloverHeathCombat.qaFangHit(a, b)) {
                        trialHit = true;
                     }

                     int stacks = CloverHeathCombat.qaFrostStacks(b);
                     if (stacks > trialFrost) {
                        trialFrost = stacks;
                     }
                  }

                  boolean doneCast = castAcceptedTick >= 0L && now >= castAcceptedTick + 34L;
                  boolean timedOut = age >= 90L;
                  if (doneCast || timedOut) {
                     recordTrial(t, b);
                     int next = trialIdx + 1;
                     if (next >= TRIALS.size()) {
                        finish("complete");
                     } else {
                        startTrial(next, a, b, level, now);
                     }
                  }
               }
            }
         } else {
            finish("timeout");
         }
      }
   }

   private static void startTrial(int index, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      trialIdx = index;
      phaseStartTick = now;
      castAcceptedTick = -1L;
      trialHit = false;
      trialDamage = 0.0;
      trialFrost = 0;
      pressAim = null;
      lockAim = null;
      posBAtCast = null;
      posBAtLock = null;
      posBAtImpact = null;
      CloverHeathCombat.qaReset(a, b);
      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      ServerSkillTwoPlayerDirector.clearCooldowns(b);
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      CloverMana.set(a, CloverMana.max(a));
      CloverMana.set(b, CloverMana.max(b));
      a.setDeltaMovement(Vec3.ZERO);
      b.setDeltaMovement(Vec3.ZERO);
      HeathFangPvpServerAudit.Trial t = TRIALS.get(index);
      a.teleportTo(level, t.casterX(), t.casterY(), t.casterZ(), Set.of(), t.startZ() > t.casterZ() ? 0.0F : 180.0F, 0.0F, true);
      b.teleportTo(level, t.startX(), t.startY(), t.startZ(), Set.of(), t.startYawB(), 0.0F, true);
      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(HeathFangPvpServerAudit.Trial t, ServerPlayer b) {
      int[] tally = MODE_TALLY.computeIfAbsent(t.mode(), ignored -> new int[2]);
      if (trialHit) {
         tally[0]++;
      }

      tally[1]++;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("castAccepted", castAcceptedTick >= 0L);
      row.put("hit", trialHit);
      row.put("damage", r2(trialDamage));
      row.put("frost", trialFrost);
      row.put("expectHit", t.expectHit());
      row.put("pressAim", vec(pressAim));
      row.put("lockAim", vec(lockAim));
      row.put("posBAtCast", vec(posBAtCast));
      row.put("posBAtLock", vec(posBAtLock));
      row.put("posBAtImpact", vec(posBAtImpact));
      double aimShift = pressAim != null && lockAim != null ? r2(lockAim.subtract(pressAim).horizontalDistance()) : 0.0;
      double distAtImpact = posBAtImpact != null && lockAim != null ? r2(posBAtImpact.subtract(lockAim).horizontalDistance()) : -1.0;
      row.put("aimShift", aimShift);
      row.put("distAtImpact", distAtImpact);
      row.put("endPosB", vec(b.position()));
      ROWS.add(row);
      log(
         "Trial "
            + t.id()
            + ": accepted="
            + (castAcceptedTick >= 0L)
            + " hit="
            + trialHit
            + " dmg="
            + r2(trialDamage)
            + " frost="
            + trialFrost
            + " shift="
            + aimShift
            + " dist="
            + distAtImpact
            + " press="
            + vec(pressAim)
            + " lock="
            + vec(lockAim)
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

            if ("stand".equals(row.get("mode")) && Boolean.TRUE.equals(row.get("hit"))) {
               double dmg = ((Number)row.get("damage")).doubleValue();
               int frost = ((Number)row.get("frost")).intValue();
               if (!PRE_WAVE2 && (dmg < 8.5 || frost != 1)) {
                  failures.add(row.get("trial") + ": expected >=8.5 dmg & 1 frost, got dmg=" + dmg + " frost=" + frost);
               }
            }
         }

         boolean checkStrict = !PRE_WAVE2 && !"1".equals(System.getenv("CLOVER_QA_HEATH_HIGH_PING"));
         if (checkStrict) {
            checkRate("stand", 2, 2, true, failures);
            checkRate("walk_strafe", 3, 3, true, failures);
            checkRate("sprint_strafe", 2, 3, true, failures);
            checkRate("sprint_away", 1, 2, true, failures);
            checkRate("sprint_jump", 2, 2, true, failures);
            checkRate("step_1b", 2, 2, true, failures);
            checkRate("ledge_2b", 2, 2, true, failures);
            checkRate("escape_dodge", 0, 2, false, failures);
            checkRate("escape_sprint_dodge", 0, 2, false, failures);
            checkRate("bad_aim", 0, 2, false, failures);
         }

         String status = failures.isEmpty() ? "passed" : "failed";
         summary.put("status", status);
         summary.put("preWave2", PRE_WAVE2);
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
         } catch (IOException var9) {
            throw new UncheckedIOException(var9);
         }

         writeText(DIR.resolve("done"), status);
         log("HeathFangPvpServerAudit finished: " + status + " rates=" + rates + " failures=" + failures);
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
      BlockClover.LOGGER.info("[HeathFangPvpQA] {}", msg);
   }

   private record Trial(
      String mode, int index, double casterX, double casterY, double casterZ, double startX, double startY, double startZ, float startYawB, boolean expectHit
   ) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
