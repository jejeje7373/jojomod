package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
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
import java.util.TreeSet;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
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

public final class KamaitachiPvpServerAudit {
   private static final String USER_A = "KamaQaA";
   private static final String USER_B = "KamaQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final int[] HIT_AGES = new int[]{21, 25, 29, 33};
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<KamaitachiPvpServerAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long readySince = -1L;
   private static final int SETTLE_TICKS = 60;
   private static long castStart = -1L;
   private static final Set<Integer> damageAges = new TreeSet<>();
   private static final List<Double> bTrack = new ArrayList<>();
   @Nullable
   private static ArmorStand stand;
   private static boolean finished;
   private static long startedNs;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Map<String, int[]> BLADES = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private KamaitachiPvpServerAudit() {
   }

   private static List<KamaitachiPvpServerAudit.Trial> buildTrials() {
      List<KamaitachiPvpServerAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 3; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("sweep", i, 0.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("still", i, 0.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 4; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("strafe_walk", i, -3.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 4; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("strafe_ad", i, 0.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 4; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("strafe_sprint", i, -5.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("near_post", i, 1.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("ally_stand", i, 1.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("sidestep_after_lock", i, 0.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("juke_walk", i, -3.5, -9.5, -90.0F));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new KamaitachiPvpServerAudit.Trial("juke_sprint", i, -5.5, -9.5, -90.0F));
      }

      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         resetArena(server.overworld(), "flat");
         writeText(DIR.resolve("ready"), "ok");
         log("KamaitachiPvpServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.HIGH,
            PlayerLoggedInEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  String var3 = p.getPlainTextName();
                  if ("KamaQaA".equals(var3) || "KamaQaB".equals(var3)) {
                     if (!CloverStats.rollDone(p)) {
                        CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                     }

                     p.setData(CloverAttachments.HAGE_PLACED, true);
                     p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                     ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
                     CloverPages.qaOpenAll(p);
                     ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "KamaQaA".equals(var3) ? "yuno" : "mars", List.of());
                     p.setGameMode(GameType.SURVIVAL);
                     p.setInvulnerable(false);
                     p.teleportTo(
                        server.overworld(), 0.5, 151.0, "KamaQaA".equals(var3) ? 0.5 : -9.5, Set.of(), "KamaQaA".equals(var3) ? 180.0F : -90.0F, 0.0F, true
                     );
                     log("Logged in " + var3);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && castStart >= 0L && !e.getEntity().level().isClientSide()) {
            if (e.getEntity() instanceof ServerPlayer p && "KamaQaB".equals(p.getPlainTextName())) {
               damageAges.add((int)(p.level().getGameTime() - castStart));
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void resetArena(ServerLevel level, String mode) {
      if (stand != null) {
         stand.discard();
         stand = null;
      }

      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -20; x <= 20; x++) {
         for (int z = -20; z <= 20; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 156; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      if ("near_post".equals(mode)) {
         for (int y = 151; y <= 152; y++) {
            level.setBlock(pos.set(1, y, -1), Blocks.STONE_BRICKS.defaultBlockState(), 2);
         }
      } else if ("ally_stand".equals(mode)) {
         stand = (ArmorStand)EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
         if (stand != null) {
            stand.snapTo(1.6, 151.0, -1.2, 0.0F, 0.0F);
            stand.setNoGravity(true);
            level.addFreshEntity(stand);
         }
      }
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void tick() {
      if (!finished && server != null) {
         if (System.nanoTime() - startedNs > 600000000000L) {
            finish("timeout");
         } else {
            ServerPlayer a = player("KamaQaA");
            ServerPlayer b = player("KamaQaB");
            if (a != null && b != null) {
               ServerLevel level = server.overworld();
               long now = level.getGameTime();
               if (trialIdx < 0) {
                  if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                     if (readySince < 0L) {
                        readySince = now;
                     }

                     if (now - readySince >= 60L) {
                        startTrial(0, a, b, level, now);
                     }
                  }
               } else {
                  KamaitachiPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  if (castStart < 0L) {
                     CloverCastService.Running running = CloverCastService.casting(a);
                     if (running != null && "yuno_crescent_kamaitachi".equals(running.moveId()) && running.startTick() >= phaseStartTick) {
                        castStart = running.startTick();
                     }
                  }

                  b.setHealth(b.getMaxHealth());
                  if (castStart >= 0L && now - castStart >= 10L && now - castStart <= 34L) {
                     bTrack.add(r2(b.getX()));
                  }

                  if (castStart >= 0L && now >= castStart + 52L || now - phaseStartTick >= 120L) {
                     recordTrial(t, a, b);
                     if (trialIdx + 1 >= TRIALS.size()) {
                        finish("complete");
                     } else {
                        startTrial(trialIdx + 1, a, b, level, now);
                     }
                  }
               }
            }
         }
      }
   }

   private static void startTrial(int index, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      trialIdx = index;
      phaseStartTick = now;
      castStart = -1L;
      damageAges.clear();
      bTrack.clear();
      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      ServerSkillTwoPlayerDirector.clearCooldowns(b);
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);
      KamaitachiPvpServerAudit.Trial t = TRIALS.get(index);
      resetArena(level, t.mode());
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      a.getFoodData().setFoodLevel(20);
      b.getFoodData().setFoodLevel(20);
      CloverMana.set(a, CloverMana.max(a));
      CloverMana.set(b, CloverMana.max(b));
      a.setDeltaMovement(Vec3.ZERO);
      b.setDeltaMovement(Vec3.ZERO);
      a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 180.0F, 0.0F, true);
      b.teleportTo(level, t.bx(), 151.0, t.bz(), Set.of(), t.yawB(), 0.0F, true);
      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(KamaitachiPvpServerAudit.Trial t, ServerPlayer a, ServerPlayer b) {
      boolean[] cut = new boolean[HIT_AGES.length];
      int hits = 0;

      for (int i = 0; i < HIT_AGES.length; i++) {
         for (int age : damageAges) {
            cut[i] |= Math.abs(age - HIT_AGES[i]) <= 1;
         }

         if (cut[i]) {
            hits++;
         }
      }

      int[] tally = BLADES.computeIfAbsent(t.mode(), ignored -> new int[2]);
      tally[0] += hits;
      tally[1] += HIT_AGES.length;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("castAccepted", castStart >= 0L);
      row.put("castStart", castStart);
      row.put("damageAges", List.copyOf(damageAges));
      row.put("cut", List.of(cut[0], cut[1], cut[2], cut[3]));
      row.put("hits", hits);
      if (stand != null) {
         row.put("standHarmable", Combat.canHarm(a, stand));
      }

      row.put("bXFromAge10", List.copyOf(bTrack));
      row.put("endPosB", List.of(r2(b.getX()), r2(b.getY()), r2(b.getZ())));
      ROWS.add(row);
      log("Trial " + t.id() + ": accepted=" + (castStart >= 0L) + " ages=" + damageAges + " hits=" + hits + "/4 endB=" + row.get("endPosB"));
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
         Map<String, Object> rates = new LinkedHashMap<>();
         List<String> failures = new ArrayList<>();
         if (!"complete".equals(reason)) {
            failures.add("Audit ended early: " + reason);
         }

         for (Entry<String, int[]> e : BLADES.entrySet()) {
            rates.put(e.getKey(), e.getValue()[0] + "/" + e.getValue()[1]);
         }

         int blade0Landed = 0;
         int sidesteps = 0;
         int jukes = 0;
         int jukeLanded = 0;

         for (Map<String, Object> row : ROWS) {
            if (!Boolean.TRUE.equals(row.get("castAccepted"))) {
               failures.add("Cast not accepted in " + row.get("trial"));
            }

            String mode = (String)row.get("mode");
            List<Boolean> cut = (List<Boolean>)row.get("cut");
            int hits = (Integer)row.get("hits");
            switch (mode) {
               case "still":
                  if (hits < 3) {
                     failures.add(row.get("trial") + ": a standing target took " + hits + "/4");
                  }
                  break;
               case "near_post":
               case "ally_stand":
                  if (hits < 2) {
                     failures.add(row.get("trial") + ": a near blocker turned the blades off B (" + hits + "/4)");
                  }
                  break;
               case "juke_walk":
               case "juke_sprint":
                  jukes++;
                  if (cut.get(0)) {
                     jukeLanded++;
                     failures.add(row.get("trial") + ": blade 0 still cut B, who turned back after its lock");
                  }
                  break;
               case "sidestep_after_lock":
                  sidesteps++;
                  if (cut.get(0)) {
                     blade0Landed++;
                  }
            }
         }

         if (sidesteps > 0 && blade0Landed * 3 > sidesteps) {
            failures.add("sidestep after the lock: blade 0 still landed " + blade0Landed + "/" + sidesteps);
         }

         rates.put("sidestep_blade0_landed", blade0Landed + "/" + sidesteps);
         rates.put("juke_blade0_landed", jukeLanded + "/" + jukes);
         Map<String, Object> summary = new LinkedHashMap<>();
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
         } catch (IOException var14) {
            throw new UncheckedIOException(var14);
         }

         writeText(DIR.resolve("done"), status);
         log("KamaitachiPvpServerAudit finished: " + status + " rates=" + rates + " failures=" + failures);
         server.halt(false);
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
      BlockClover.LOGGER.info("[KamaitachiPvpQA] {}", msg);
   }

   private record Trial(String mode, int index, double bx, double bz, float yawB) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
