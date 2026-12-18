package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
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

public final class MimosaFlowerfieldPvpServerAudit {
   private static final String USER_A = "FieldQaA";
   private static final String USER_B = "FieldQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<MimosaFlowerfieldPvpServerAudit.Trial> TRIALS = List.of(
      new MimosaFlowerfieldPvpServerAudit.Trial("pvp_sprint_chase", 0.5, 151.0, 0.5, 135.0F, -4.5, 151.0, -4.5, -90.0F, 95),
      new MimosaFlowerfieldPvpServerAudit.Trial("pvp_dodge_escape", 0.5, 151.0, 0.5, 180.0F, 0.5, 151.0, -3.5, 90.0F, 95),
      new MimosaFlowerfieldPvpServerAudit.Trial("caster_freedom_truth_hitstun", 0.5, 151.0, 0.5, 180.0F, 0.5, 151.0, -6.5, 0.0F, 95),
      new MimosaFlowerfieldPvpServerAudit.Trial("terrain_steps_wall_water", 14.5, 151.0, 3.5, 180.0F, 10.5, 152.0, -5.5, -90.0F, 95),
      new MimosaFlowerfieldPvpServerAudit.Trial("early_end_smooth_fade", 0.5, 151.0, 0.5, 180.0F, 0.5, 151.0, -6.0, 0.0F, 70)
   );
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long fieldCastStart = -1L;
   private static int pulsesHit;
   private static Vec3 casterStartPos = Vec3.ZERO;
   private static double casterMaxMove;
   private static boolean truthLaunched;
   private static boolean appliedHitStun;
   private static boolean fieldSurvivedHitStun;
   private static boolean warningSurvivedHitStun;
   private static boolean fieldAliveAtAge40;
   private static double minFieldY;
   private static double maxFieldY;
   private static double maxFieldWallX;
   private static boolean terrainEndedEarly;
   private static boolean killedCaster;
   private static boolean warningDroppedAfterKill;
   private static boolean finished;
   private static long startedNs;
   private static long trialsStartedNs;
   private static long landTick = -1L;
   private static long firstHitTick = -1L;
   private static double maxHitDist;
   private static double maxHitDy;
   private static double maxTellGap;
   private static int tellSamples;
   private static int fieldTicks;
   private static List<Map<String, Object>> trace = new ArrayList<>();
   private static final Map<String, Object> TRACES = new LinkedHashMap<>();
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();

   private MimosaFlowerfieldPvpServerAudit() {
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildArena(server.overworld());
         writeText(DIR.resolve("ready"), "ok");
         log("MimosaFlowerfieldPvpServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.HIGH,
            PlayerLoggedInEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  String var5 = p.getPlainTextName();
                  if ("FieldQaA".equals(var5) || "FieldQaB".equals(var5)) {
                     if (!CloverStats.rollDone(p)) {
                        CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                     }

                     p.setData(CloverAttachments.HAGE_PLACED, true);
                     p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                     CloverStats.setLevel(p, 10);
                     String book = "FieldQaA".equals(var5) ? "mimosa" : "mars";
                     CloverGrimoires.Book def = CloverGrimoires.book(book);
                     if (def != null) {
                        CloverPlayerGrimoire.acquire(p, def);
                        CloverPlayerGrimoire.bind(p, def);
                     }

                     CloverPages.qaOpenAll(p);
                     CloverPages.refresh(p);
                     CloverMana.fill(p);
                     p.setData(CloverSkills.SKILL_SAVE, CloverSkills.saveOf(p).withBook(book, List.of()));
                     CloverSkills.onContextChanged(p);
                     p.setGameMode(GameType.SURVIVAL);
                     p.setInvulnerable(false);
                     p.teleportTo(
                        server.overworld(), 0.5, 151.0, "FieldQaA".equals(var5) ? 0.5 : -5.5, Set.of(), "FieldQaA".equals(var5) ? 180.0F : 0.0F, 0.0F, true
                     );
                     log("Logged in " + var5);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               if (!finished && !e.getEntity().level().isClientSide() && trialIdx >= 0 && trialIdx < TRIALS.size()) {
                  if (e.getEntity() instanceof ServerPlayer victim
                     && "FieldQaB".equals(victim.getPlainTextName())
                     && e.getSource().is(Combat.MOVE)
                     && e.getSource().getEntity() instanceof ServerPlayer attacker
                     && "FieldQaA".equals(attacker.getPlainTextName())) {
                     String mode = TRIALS.get(trialIdx).mode();
                     if ("pvp_sprint_chase".equals(mode) || "pvp_dodge_escape".equals(mode)) {
                        pulsesHit++;
                        long hitTick = victim.level().getGameTime();
                        if (firstHitTick < 0L) {
                           firstHitTick = hitTick;
                        }

                        Vec3 fp = CloverMimosaCombat.fieldPoint(attacker);
                        if (fp != null) {
                           double dx = victim.getX() - fp.x;
                           double dz = victim.getZ() - fp.z;
                           maxHitDist = Math.max(maxHitDist, Math.sqrt(dx * dx + dz * dz));
                           maxHitDy = Math.max(maxHitDy, Math.abs(victim.getY() - fp.y));
                        } else {
                           maxHitDist = Double.POSITIVE_INFINITY;
                        }

                        victim.setHealth(victim.getMaxHealth());
                     }
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void buildArena(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -16; x <= 24; x++) {
         for (int z = -18; z <= 12; z++) {
            level.setBlock(pos.set(x, 149, z), Blocks.DIRT.defaultBlockState(), 2);
            level.setBlock(pos.set(x, 150, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);

            for (int y = 151; y <= 158; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      for (int x = 10; x <= 12; x++) {
         for (int z = -6; z <= -1; z++) {
            level.setBlock(pos.set(x, 151, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
         }
      }

      for (int x = 13; x <= 15; x++) {
         for (int z = -6; z <= -1; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos.set(x, 149, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
         }
      }

      for (int x = 12; x <= 16; x++) {
         for (int z = -11; z <= -9; z++) {
            level.setBlock(pos.set(x, 148, z), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos.set(x, 149, z), Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(pos.set(x, 150, z), Blocks.AIR.defaultBlockState(), 2);
         }
      }

      for (int z = -10; z <= 0; z++) {
         for (int y = 151; y <= 153; y++) {
            level.setBlock(pos.set(17, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
         }
      }

      for (int x = 9; x <= 11; x++) {
         for (int z = -6; z <= -4; z++) {
            level.setBlock(pos.set(x, 151, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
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
         if (nowNs - startedNs <= 480000000000L && (trialsStartedNs <= 0L || nowNs - trialsStartedNs <= 240000000000L)) {
            ServerPlayer a = player("FieldQaA");
            ServerPlayer b = player("FieldQaB");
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
                  MimosaFlowerfieldPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  long age = now - phaseStartTick;
                  if (fieldCastStart < 0L) {
                     CloverCastService.Running running = CloverCastService.casting(a);
                     if (running != null && "mimosa_flowerbud_shot".equals(running.moveId())) {
                        fieldCastStart = running.startTick();
                        log("Trial " + t.mode() + ": Flowerfield cast accepted at tick " + fieldCastStart);
                     }
                  }

                  if (fieldCastStart >= 0L) {
                     long castAge = now - fieldCastStart;
                     Vec3 fp = CloverMimosaCombat.fieldPoint(a);
                     if (fp != null) {
                        if (landTick < 0L) {
                           landTick = now;
                        }

                        fieldTicks++;
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("t", now);
                        row.put("age", now - landTick);
                        row.put("c", new double[]{r3(fp.x), r3(fp.y), r3(fp.z)});
                        row.put("b", new double[]{r3(b.getX()), r3(b.getY()), r3(b.getZ())});
                        row.put("a", new double[]{r3(a.getX()), r3(a.getY()), r3(a.getZ())});
                        row.put("bInside", MimosaFlowerfieldMotion.inside(fp, b.position()));
                        Vec3 aim = CloverCastService.aim(a, a.level(), "mimosa_flowerbud_shot");
                        Vec3 tgt = MimosaFlowerfieldMotion.resolveSteer(a.level(), a, aim, a.getEyePosition(), a.position(), a.getLookAngle());
                        if (aim != null) {
                           row.put("aim", new double[]{r3(aim.x), r3(aim.y), r3(aim.z)});
                        }

                        row.put("tgt", new double[]{r3(tgt.x), r3(tgt.y), r3(tgt.z)});
                        TellPayload tell = Tells.active(a);
                        if (tell != null && CloverMimosaCombat.hasActiveFieldWarning(a)) {
                           Vec3 o = tell.shape().origin();
                           double gap = Math.sqrt((o.x - fp.x) * (o.x - fp.x) + (o.z - fp.z) * (o.z - fp.z));
                           maxTellGap = Math.max(
                              maxTellGap, Math.max(gap, Math.abs(tell.shape().radius() - CloverMimosaKit.page("mimosa_flowerbud_shot").radius()))
                           );
                           tellSamples++;
                           row.put("tellGap", r3(gap));
                        }

                        trace.add(row);
                        minFieldY = Math.min(minFieldY, fp.y);
                        maxFieldY = Math.max(maxFieldY, fp.y);
                        maxFieldWallX = Math.max(maxFieldWallX, fp.x);
                     }

                     if ("caster_freedom_truth_hitstun".equals(t.mode())) {
                        casterMaxMove = Math.max(casterMaxMove, a.position().subtract(casterStartPos).horizontalDistance());
                        CloverCastService.Running running = CloverCastService.casting(a);
                        if (running != null && "mimosa_flower_of_truth".equals(running.moveId())) {
                           truthLaunched = true;
                        }

                        if (!appliedHitStun && castAge == 16L && fp != null) {
                           appliedHitStun = true;
                           HitStun.stun(a, 6);
                           Tells.interrupt(a);
                           fieldSurvivedHitStun = CloverMimosaCombat.fieldPoint(a) != null;
                           warningSurvivedHitStun = Tells.active(a) != null && Tells.active(a).startTick() == fieldCastStart + 10L;
                           log("HitStun at castAge 16: fieldSurvived=" + fieldSurvivedHitStun + " warningSurvived=" + warningSurvivedHitStun);
                        }

                        if (castAge == 50L && fp != null) {
                           fieldAliveAtAge40 = true;
                        }
                     } else if ("terrain_steps_wall_water".equals(t.mode())) {
                        if (castAge >= 11L && castAge < 68L && fp == null) {
                           terrainEndedEarly = true;
                        }
                     } else if ("early_end_smooth_fade".equals(t.mode()) && !killedCaster && castAge >= 34L) {
                        killedCaster = true;
                        a.hurtServer(level, level.damageSources().genericKill(), 1000.0F);
                        warningDroppedAfterKill = Tells.active(a) == null;
                        log("Killed Mimosa at castAge " + castAge + "; warningDropped=" + warningDroppedAfterKill);
                     }
                  }

                  if (age >= t.maxTicks()) {
                     recordTrial(t);
                     startTrial(trialIdx + 1, a, b, level, now);
                  }
               }
            }
         } else {
            finish("timeout");
         }
      }
   }

   private static void startTrial(int next, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      trialIdx = next;
      if (next >= TRIALS.size()) {
         writeText(DIR.resolve("phase.txt"), "DONE:" + now);
         finish("complete");
      } else {
         MimosaFlowerfieldPvpServerAudit.Trial t = TRIALS.get(next);
         phaseStartTick = now;
         fieldCastStart = -1L;
         pulsesHit = 0;
         casterMaxMove = 0.0;
         truthLaunched = false;
         appliedHitStun = false;
         fieldSurvivedHitStun = false;
         warningSurvivedHitStun = false;
         fieldAliveAtAge40 = false;
         minFieldY = Double.POSITIVE_INFINITY;
         maxFieldY = Double.NEGATIVE_INFINITY;
         maxFieldWallX = Double.NEGATIVE_INFINITY;
         terrainEndedEarly = false;
         killedCaster = false;
         warningDroppedAfterKill = false;
         landTick = -1L;
         firstHitTick = -1L;
         maxHitDist = 0.0;
         maxHitDy = 0.0;
         maxTellGap = 0.0;
         tellSamples = 0;
         fieldTicks = 0;
         trace = new ArrayList<>();
         CloverMimosaCombat.clearForQa(a);
         CloverMimosaCombat.clearForQa(b);
         Tells.drop(a);
         Tells.drop(b);
         a.getCooldowns().removeCooldown(BlockClover.id("mimosa_flowerbud_shot"));
         a.getCooldowns().removeCooldown(BlockClover.id("mimosa_flower_of_truth"));
         CloverCastService.clearReady(a);
         CloverCastService.clearReady(b);
         CloverMana.fill(a);
         CloverMana.fill(b);
         a.setHealth(a.getMaxHealth());
         b.setHealth(b.getMaxHealth());
         a.setDeltaMovement(Vec3.ZERO);
         b.setDeltaMovement(Vec3.ZERO);
         a.teleportTo(level, t.ax(), t.ay(), t.az(), Set.of(), t.aYaw(), 0.0F, true);
         b.teleportTo(level, t.bx(), t.by(), t.bz(), Set.of(), t.bYaw(), 0.0F, true);
         casterStartPos = new Vec3(t.ax(), t.ay(), t.az());
         writeText(DIR.resolve("phase.txt"), next + ":" + t.mode() + ":" + now);
         log("Started trial " + next + " (" + t.mode() + ") at tick " + now);
      }
   }

   private static void recordTrial(MimosaFlowerfieldPvpServerAudit.Trial t) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("mode", t.mode());
      row.put("fieldCastStart", fieldCastStart);
      row.put("fieldLandTick", landTick);
      boolean ok = fieldCastStart >= 0L;
      CloverMimosaKit.Page page = CloverMimosaKit.page("mimosa_flowerbud_shot");
      int pulses = page.duration() / page.pulseEvery();
      if (fieldTicks > 0) {
         row.put("warningTicks", tellSamples + "/" + fieldTicks);
         row.put("maxWarningGap", r3(maxTellGap));
         boolean tellOk = tellSamples >= fieldTicks - 1 && maxTellGap <= 0.001;
         if (!tellOk) {
            FAILURES.add(t.mode() + ": warning off the true area " + tellSamples + "/" + fieldTicks + " gap " + maxTellGap);
         }

         if (!"early_end_smooth_fade".equals(t.mode())) {
            ok &= tellOk;
         }
      }

      if ("pvp_sprint_chase".equals(t.mode()) || "pvp_dodge_escape".equals(t.mode())) {
         row.put("pulses", pulsesHit + "/" + pulses);
         row.put("maxHitDistFromTrueCentre", r3(maxHitDist));
         row.put("maxHitDy", r3(maxHitDy));
         boolean honest = maxHitDist <= page.radius() + 0.01 && maxHitDy <= page.heightTolerance() + 0.01;
         if (!honest) {
            FAILURES.add(t.mode() + ": a pulse landed outside the true centre (" + maxHitDist + ", dy " + maxHitDy + ")");
         }

         ok &= honest;
      }

      String var10 = t.mode();
      switch (var10) {
         case "pvp_sprint_chase":
            row.put("pulsesHit", pulsesHit);
            ok &= pulsesHit >= 3;
            if (pulsesHit < 3) {
               FAILURES.add("pvp_sprint_chase: expected >=3 pulses on sprinting player, got " + pulsesHit);
            }
            break;
         case "pvp_dodge_escape":
            int open = firstHitTick >= 0L && landTick >= 0L ? (int)((landTick + page.duration() - 1L - firstHitTick) / page.pulseEvery()) + 1 : 0;
            int escaped = open - pulsesHit;
            row.put("pulsesHit", pulsesHit);
            row.put("pulsesEscaped", escaped);
            ok &= pulsesHit >= 1 && escaped >= 1;
            if (pulsesHit < 1 || escaped < 1) {
               FAILURES.add("pvp_dodge_escape: expected a hit then >=1 escaped pulse, got hits=" + pulsesHit + " escaped=" + escaped);
            }
            break;
         case "caster_freedom_truth_hitstun":
            row.put("casterMaxMove", Math.round(casterMaxMove * 100.0) / 100.0);
            row.put("truthLaunched", truthLaunched);
            row.put("fieldSurvivedHitStun", fieldSurvivedHitStun);
            row.put("warningSurvivedHitStun", warningSurvivedHitStun);
            row.put("fieldAliveAtAge40", fieldAliveAtAge40);
            ok &= casterMaxMove >= 2.5 && truthLaunched && fieldSurvivedHitStun && warningSurvivedHitStun && fieldAliveAtAge40;
            if (!ok) {
               FAILURES.add("caster_freedom_truth_hitstun failed: " + row);
            }
            break;
         case "terrain_steps_wall_water":
            row.put("minFieldY", Double.isFinite(minFieldY) ? Math.round(minFieldY * 100.0) / 100.0 : null);
            row.put("maxFieldY", Double.isFinite(maxFieldY) ? Math.round(maxFieldY * 100.0) / 100.0 : null);
            row.put("maxFieldWallX", Double.isFinite(maxFieldWallX) ? Math.round(maxFieldWallX * 100.0) / 100.0 : null);
            row.put("terrainEndedEarly", terrainEndedEarly);
            ok &= maxFieldY >= 151.9 && minFieldY <= 150.1 && maxFieldWallX <= 17.05 && !terrainEndedEarly;
            if (!ok) {
               FAILURES.add("terrain_steps_wall_water failed: " + row);
            }
            break;
         case "early_end_smooth_fade":
            row.put("killedCaster", killedCaster);
            row.put("warningDroppedAfterKill", warningDroppedAfterKill);
            ok &= killedCaster && warningDroppedAfterKill;
            if (!ok) {
               FAILURES.add("early_end_smooth_fade failed: " + row);
            }
      }

      row.put("passed", ok);
      ROWS.add(row);
      TRACES.put(t.mode(), trace);
      writeText(DIR.resolve("server_trace.json"), JSON.toJson(TRACES));
      log("Finished trial " + t.mode() + " ok=" + ok + " " + row);
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         if (!"complete".equals(reason)) {
            FAILURES.add("Audit ended with " + reason);
         }

         Map<String, Object> report = new LinkedHashMap<>();
         report.put("status", FAILURES.isEmpty() ? "passed" : "failed");
         report.put("reason", reason);
         report.put("trials", ROWS);
         report.put("failures", FAILURES);
         report.put("log", LOG);
         String out = JSON.toJson(report);
         writeText(DIR.resolve("server-audit.json"), out);
         if (server != null) {
            Path worldAudit = server.getWorldPath(LevelResource.ROOT).resolve("audit/server-audit.json");
            writeText(worldAudit, out);
         }

         writeText(DIR.resolve("done"), "ok");
         log("MimosaFlowerfieldPvpServerAudit finished: status=" + report.get("status"));
         if (server != null) {
            server.halt(false);
         }
      }
   }

   private static double r3(double v) {
      return Double.isFinite(v) ? Math.round(v * 1000.0) / 1000.0 : v;
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[FlowerfieldPvP] {}", msg);
   }

   private static void writeText(Path path, String text) {
      try {
         Files.createDirectories(path.getParent());
         Files.writeString(path, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private record Trial(String mode, double ax, double ay, double az, float aYaw, double bx, double by, double bz, float bYaw, int maxTicks) {
   }
}
