package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverMarsKit;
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
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class WarningGlideServerAudit {
   private static final String USER_A = "WarnQaA";
   private static final String USER_B = "WarnQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<WarningGlideServerAudit.Trial> TRIALS = List.of(
      new WarningGlideServerAudit.Trial("harpe_ground_strafe", true, false, "open", 0.5, 151.0, 0.5, -2.5, 151.0, -6.5),
      new WarningGlideServerAudit.Trial("harpe_airborne", true, true, "open", 0.5, 151.0, 0.5, -2.0, 155.5, -6.0),
      new WarningGlideServerAudit.Trial("tell_step_reverse", false, false, "step", 0.5, 151.0, 0.5, 0.5, 151.0, -10.5),
      new WarningGlideServerAudit.Trial("tell_airborne_line", false, true, "open", 0.5, 151.0, 0.5, 0.5, 155.5, -10.5)
   );
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castStartTick = -1L;
   private static boolean castSeen;
   private static boolean tellLocked;
   @Nullable
   private static Vec3 lockedPos;
   private static float lockedYaw;
   private static double lockedSize;
   private static double lockedSize2;
   private static int serverUpdates;
   private static float lastHealthB;
   private static final List<Map<String, Object>> HITS_B = new ArrayList<>();
   private static boolean finished;
   private static long startedNs;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();

   private WarningGlideServerAudit() {
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         ServerLevel overworld = server.overworld();
         overworld.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
         overworld.getGameRules().set(GameRules.KEEP_INVENTORY, true, server);
         overworld.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "weather clear");
         buildArena(overworld);
         writeText(DIR.resolve("ready"), "ok");
         log("WarningGlideServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var5 = p.getPlainTextName();
            if ("WarnQaA".equals(var5) || "WarnQaB".equals(var5)) {
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
               CloverPages.qaOpenAll(p);
               ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "mars", List.of());
               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(false);
               AttributeInstance maxHp = p.getAttribute(Attributes.MAX_HEALTH);
               if (maxHp != null) {
                  maxHp.setBaseValue(200.0);
               }

               p.setHealth(200.0F);
               p.getFoodData().setFoodLevel(20);
               CloverMana.fill(p);
               boolean isA = "WarnQaA".equals(var5);
               p.teleportTo(server.overworld(), 0.5, 151.0, isA ? 0.5 : -6.5, Set.of(), isA ? 180.0F : 0.0F, 0.0F, true);
               log("Logged in " + var5 + " (id=" + p.getId() + ")");
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> tick());
   }

   private static void buildArena(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -20; x <= 20; x++) {
         for (int z = -20; z <= 20; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 170; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }
   }

   private static void setTerrain(ServerLevel level, String kind) {
      MutableBlockPos pos = new MutableBlockPos();
      fillBox(level, pos, -8, 151, -12, 8, 156, 4, Blocks.AIR.defaultBlockState());
      if ("step".equals(kind)) {
         fillBox(level, pos, 1, 151, -9, 7, 151, -3, Blocks.STONE_BRICKS.defaultBlockState());
      }
   }

   private static void fillBox(ServerLevel level, MutableBlockPos pos, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
      for (int x = x0; x <= x1; x++) {
         for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
               level.setBlock(pos.set(x, y, z), state, 3);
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
         if (System.nanoTime() - startedNs > 420000000000L) {
            FAILURES.add("timeout");
            finish("failed");
         } else {
            ServerPlayer a = player("WarnQaA");
            ServerPlayer b = player("WarnQaB");
            if (a != null && b != null) {
               if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                  long now = server.overworld().getGameTime();
                  if (trialIdx < 0) {
                     startTrial(0, a, b, now);
                  } else {
                     WarningGlideServerAudit.Trial t = TRIALS.get(trialIdx);
                     if (b.getHealth() < lastHealthB - 0.01F) {
                        Map<String, Object> hit = new LinkedHashMap<>();
                        hit.put("sinceCast", castSeen ? now - castStartTick : -1L);
                        hit.put("damage", lastHealthB - b.getHealth());
                        hit.put("pos", List.of(b.getX(), b.getY(), b.getZ()));
                        HITS_B.add(hit);
                     }

                     if (b.getHealth() < 80.0F) {
                        b.setHealth(200.0F);
                     }

                     lastHealthB = b.getHealth();
                     b.fallDistance = 0.0;
                     if (t.flyB() && (!b.getAbilities().mayfly || !b.getAbilities().flying)) {
                        b.getAbilities().mayfly = true;
                        b.getAbilities().flying = true;
                        b.onUpdateAbilities();
                     }

                     long elapsed = now - phaseStartTick;
                     boolean doneTrial;
                     if (t.harpe()) {
                        driveHarpeTargetMotion(t, b, elapsed);
                        if (!castSeen && CloverMarsCombat.busy(a)) {
                           castSeen = true;
                           castStartTick = now;
                           log("Trial " + t.id() + ": Harpe cast started at tick " + now);
                        }

                        long sinceCast = castSeen ? now - castStartTick : -1L;
                        doneTrial = castSeen && sinceCast >= 86L && CloverMarsKit.cooldownLeft(a, "mars_harpe", 0.0F) <= 0.0F || elapsed >= 190L;
                     } else {
                        doneTrial = tickTellTrial(t, a, b, now, elapsed);
                     }

                     if (doneTrial) {
                        recordTrial(t, a, b);
                        int next = trialIdx + 1;
                        if (next >= TRIALS.size()) {
                           finish(FAILURES.isEmpty() ? "passed" : "failed");
                        } else {
                           startTrial(next, a, b, now);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void driveHarpeTargetMotion(WarningGlideServerAudit.Trial t, ServerPlayer b, long elapsed) {
      if (elapsed >= 10L && elapsed <= 100L) {
         double s = elapsed - 10L;
         double period = 46.0;
         double phase = s % period / period;
         double tri = phase < 0.5 ? phase * 4.0 - 1.0 : 3.0 - phase * 4.0;
         double bx = 0.5 + tri * 2.8;
         double by = t.flyB() ? 155.2 + Math.sin(s * 0.16) * 1.1 : 151.0;
         double bz = t.bZ();
         b.setDeltaMovement(Vec3.ZERO);
         b.teleportTo(server.overworld(), bx, by, bz, Set.of(Relative.Y_ROT, Relative.X_ROT), 0.0F, 0.0F, false);
      }
   }

   private static boolean tickTellTrial(WarningGlideServerAudit.Trial t, ServerPlayer a, ServerPlayer b, long now, long elapsed) {
      int startAt = 16;
      int duration = 42;
      int lockOffset = 34;
      if (elapsed < 16L) {
         return false;
      } else {
         if (!castSeen) {
            castSeen = true;
            castStartTick = now;
         }

         long age = now - castStartTick;
         long lockTick = castStartTick + 34L;
         if ("tell_step_reverse".equals(t.id())) {
            double x;
            if (age <= 14L) {
               x = -1.5 + age * 0.34;
            } else if (age <= 28L) {
               x = 3.26 - (age - 14L) * 0.34;
            } else {
               x = -1.5 + (age - 28L) * 0.25;
            }

            double y = x >= 1.0 ? 152.0 : 151.0;
            Vec3 origin = new Vec3(x, y, -6.0);
            TellShape shape = TellShape.circle(origin, 1.85);
            if (age < 34L) {
               Tells.follow(a, shape, castStartTick, 42, lockTick);
               serverUpdates++;
            } else if (!tellLocked) {
               tellLocked = true;
               lockedPos = origin;
               lockedYaw = 0.0F;
               lockedSize = 1.85;
               lockedSize2 = 0.0;
               Tells.lock(a, shape, castStartTick);
               serverUpdates++;
            }
         } else {
            double y = 154.5 + Math.sin(age * 0.16) * 0.45;
            float yaw = (float)(150.0 + age * 2.2);
            Vec3 origin = new Vec3(0.5, y, -1.5);
            TellShape shape = TellShape.line(origin, yaw, 7.0, 0.85);
            if (age < 34L) {
               Tells.followAir(a, shape, castStartTick, 42, lockTick);
               serverUpdates++;
            } else if (!tellLocked) {
               tellLocked = true;
               lockedPos = origin;
               lockedYaw = shape.yaw();
               lockedSize = 7.0;
               lockedSize2 = 0.85;
               Tells.lock(a, shape, castStartTick);
               serverUpdates++;
            }
         }

         return age >= 50L;
      }
   }

   private static void startTrial(int idx, ServerPlayer a, ServerPlayer b, long now) {
      trialIdx = idx;
      phaseStartTick = now;
      castStartTick = -1L;
      castSeen = false;
      tellLocked = false;
      lockedPos = null;
      lockedYaw = 0.0F;
      lockedSize = 0.0;
      lockedSize2 = 0.0;
      serverUpdates = 0;
      HITS_B.clear();
      WarningGlideServerAudit.Trial t = TRIALS.get(idx);
      ServerLevel level = server.overworld();
      Tells.drop(a);
      setTerrain(level, t.terrain());
      a.setHealth(200.0F);
      a.getFoodData().setFoodLevel(20);
      CloverMana.fill(a);
      a.getAbilities().mayfly = false;
      a.getAbilities().flying = false;
      a.onUpdateAbilities();
      a.setDeltaMovement(Vec3.ZERO);
      a.hurtMarked = true;
      a.teleportTo(level, t.aX(), t.aY(), t.aZ(), Set.of(), 180.0F, 0.0F, true);
      b.setHealth(200.0F);
      lastHealthB = b.getHealth();
      b.getFoodData().setFoodLevel(20);
      CloverMana.fill(b);
      b.getAbilities().mayfly = t.flyB();
      b.getAbilities().flying = t.flyB();
      b.onUpdateAbilities();
      b.setDeltaMovement(Vec3.ZERO);
      b.hurtMarked = true;
      b.teleportTo(level, t.bX(), t.bY(), t.bZ(), Set.of(), 0.0F, 0.0F, true);
      writeText(DIR.resolve("phase.txt"), idx + ":" + t.id() + ":" + now + ":" + (t.flyB() ? "1" : "0"));
      log("Started trial " + idx + " (" + t.id() + ") at tick " + now);
   }

   private static void recordTrial(WarningGlideServerAudit.Trial t, ServerPlayer a, ServerPlayer b) {
      boolean ok = castSeen && (t.harpe() || tellLocked);
      int pingA = a.connection.latency();
      int pingB = b.connection.latency();
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("harpe", t.harpe());
      row.put("airborne", t.flyB());
      row.put("castSeen", castSeen);
      row.put("castStartTick", castStartTick);
      row.put("tellLocked", tellLocked);
      row.put("serverUpdates", serverUpdates);
      row.put("hitsOnB", new ArrayList<>(HITS_B));
      if (lockedPos != null) {
         row.put("lockedPos", List.of(lockedPos.x, lockedPos.y, lockedPos.z));
         row.put("lockedYaw", lockedYaw);
         row.put("lockedSize", lockedSize);
         row.put("lockedSize2", lockedSize2);
      }

      row.put("pingAMs", pingA);
      row.put("pingBMs", pingB);
      row.put("passed", ok);
      ROWS.add(row);
      if (!ok) {
         FAILURES.add(t.id() + ": castSeen=" + castSeen + " tellLocked=" + tellLocked);
      }

      log("Finished trial " + t.id() + ": ok=" + ok + " pingA=" + pingA + "ms pingB=" + pingB + "ms");
   }

   private static void finish(String status) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + status);
         writeText(DIR.resolve("done"), status);
         Map<String, Object> report = new LinkedHashMap<>();
         report.put("status", status);
         report.put("floorY", 151.0);
         report.put("trials", ROWS);
         report.put("failures", FAILURES);
         report.put("log", LOG);
         String text = JSON.toJson(report);
         writeText(DIR.resolve("server-audit.json"), text);
         Path out = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
         writeText(out, text);
         log("WarningGlideServerAudit finished: " + status + " (failures=" + FAILURES.size() + ")");
         if (server != null) {
            server.halt(false);
         }
      }
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[WarningGlideQA] {}", msg);
   }

   private static void writeText(Path path, String text) {
      try {
         if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
         }

         Files.writeString(path, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private record Trial(String id, boolean harpe, boolean flyB, String terrain, double aX, double aY, double aZ, double bX, double bY, double bZ) {
   }
}
