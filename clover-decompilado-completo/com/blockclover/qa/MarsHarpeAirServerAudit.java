package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.network.CloverMarsEventPayload;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class MarsHarpeAirServerAudit {
   private static final String USER_A = "HarpeQaA";
   private static final String USER_B = "HarpeQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final double LEDGE_RIM_Z = -4.0;
   private static final double JUMP_BAND_MIN = 6.5;
   private static final double JUMP_BAND_MAX = 7.5;
   private static final double HOVER_DRIFT_MAX = 0.75;
   private static final double LAUNCH_AIM_SWING_MAX = 8.0;
   private static final int FIRST_LAUNCH = 49;
   private static final int LAST_LAUNCH = 58;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<MarsHarpeAirServerAudit.Trial> TRIALS = List.of(
      new MarsHarpeAirServerAudit.Trial("flying_overhead", 0.5, 151.0, 0.5, 0.5, 157.2, -4.5, true, "open", 5, 10),
      new MarsHarpeAirServerAudit.Trial("flying_steep_fp", 0.5, 151.0, 0.5, 0.5, 159.2, -2.1, true, "open", 5, 10),
      new MarsHarpeAirServerAudit.Trial("flying_air_pull", 0.5, 151.0, 0.5, 0.5, 156.0, -6.5, true, "open", 5, 10),
      new MarsHarpeAirServerAudit.Trial("jumping_strafe", 0.5, 151.0, 0.5, -0.9, 151.0, -6.5, false, "open", 4, 10),
      new MarsHarpeAirServerAudit.Trial("ledge_up", 0.5, 151.0, 0.5, -1.5, 156.0, -4.4, false, "ledge", 5, 10),
      new MarsHarpeAirServerAudit.Trial("cliff_down", 0.5, 157.0, -0.5, 0.5, 152.5, -4.5, true, "cliff", 5, 10),
      new MarsHarpeAirServerAudit.Trial("flat_ground", 0.5, 151.0, 0.5, 0.5, 151.0, -7.0, false, "open", 7, 10),
      new MarsHarpeAirServerAudit.Trial("air_dodge", 0.5, 151.0, 0.5, 0.5, 156.5, -6.5, true, "open", 0, 2)
   );
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castStartTick = -1L;
   private static boolean castSeen;
   private static int trialHits;
   private static double trialDamage;
   private static boolean finished;
   private static int traceSeen;
   private static boolean leftGround;
   private static double bandMin;
   private static double bandMax;
   private static double rimMinY;
   private static double rimMinZ;
   private static int chestHidden;
   private static double hoverDrift;
   private static double launchSwing;
   @Nullable
   private static Vec3 launchLook;
   private static final List<String> TRACE = new ArrayList<>();
   private static long startedNs;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();

   private MarsHarpeAirServerAudit() {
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
         log("MarsHarpeAirServerAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var5 = p.getPlainTextName();
            if ("HarpeQaA".equals(var5) || "HarpeQaB".equals(var5)) {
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
               boolean isA = "HarpeQaA".equals(var5);
               p.teleportTo(server.overworld(), 0.5, 151.0, isA ? 0.5 : -7.0, Set.of(), isA ? 180.0F : 0.0F, 0.0F, true);
               log("Logged in " + var5 + " (id=" + p.getId() + ")");
            }
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               if (!finished && trialIdx >= 0 && !e.getEntity().level().isClientSide()) {
                  if (e.getEntity() instanceof ServerPlayer victim
                     && "HarpeQaB".equals(victim.getPlainTextName())
                     && e.getSource().getEntity() instanceof ServerPlayer attacker
                     && "HarpeQaA".equals(attacker.getPlainTextName())) {
                     trialHits++;
                     trialDamage = trialDamage + e.getInflictedDamage();
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void buildArena(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -22; x <= 22; x++) {
         for (int z = -22; z <= 22; z++) {
            level.setBlock(pos.set(x, 150, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 176; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }
   }

   private static void setTerrain(ServerLevel level, String kind) {
      MutableBlockPos pos = new MutableBlockPos();
      fillBox(level, pos, -5, 151, -10, 5, 158, 4, Blocks.AIR.defaultBlockState());
      if ("ledge".equals(kind)) {
         fillBox(level, pos, -5, 151, -8, 5, 155, -5, Blocks.STONE_BRICKS.defaultBlockState());
      } else if ("cliff".equals(kind)) {
         fillBox(level, pos, -3, 151, -1, 3, 156, 3, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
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
            ServerPlayer a = player("HarpeQaA");
            ServerPlayer b = player("HarpeQaB");
            if (a != null && b != null) {
               if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                  long now = server.overworld().getGameTime();
                  if (trialIdx < 0) {
                     startTrial(0, a, b, now);
                  } else {
                     MarsHarpeAirServerAudit.Trial t = TRIALS.get(trialIdx);
                     if (b.getHealth() < 80.0F) {
                        b.setHealth(200.0F);
                     }

                     b.fallDistance = 0.0;
                     if (t.flyB() && (!b.getAbilities().mayfly || !b.getAbilities().flying)) {
                        b.getAbilities().mayfly = true;
                        b.getAbilities().flying = true;
                        b.onUpdateAbilities();
                     }

                     long elapsed = now - phaseStartTick;
                     if (!castSeen && CloverMarsCombat.busy(a)) {
                        castSeen = true;
                        castStartTick = now;
                        log("Trial " + t.id() + ": Harpe cast detected at server tick " + now + " (elapsed=" + elapsed + ")");
                     }

                     long sinceCast = castSeen ? now - castStartTick : -1L;
                     if (castSeen && sinceCast <= 90L) {
                        trace(a, b, sinceCast);
                     }

                     boolean castDone = castSeen && sinceCast >= 86L && CloverMarsKit.cooldownLeft(a, "mars_harpe", 0.0F) <= 0.0F;
                     if (castDone || elapsed >= 190L) {
                        recordTrial(t, a, b, now);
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

   private static void startTrial(int idx, ServerPlayer a, ServerPlayer b, long now) {
      trialIdx = idx;
      phaseStartTick = now;
      castStartTick = -1L;
      castSeen = false;
      trialHits = 0;
      trialDamage = 0.0;
      traceSeen = 0;
      leftGround = false;
      bandMin = Double.POSITIVE_INFINITY;
      bandMax = 0.0;
      rimMinY = Double.POSITIVE_INFINITY;
      rimMinZ = Double.POSITIVE_INFINITY;
      chestHidden = 0;
      hoverDrift = 0.0;
      launchSwing = 0.0;
      launchLook = null;
      TRACE.clear();
      MarsHarpeAirServerAudit.Trial t = TRIALS.get(idx);
      ServerLevel level = server.overworld();
      setTerrain(level, t.terrain());
      a.setHealth(200.0F);
      a.getFoodData().setFoodLevel(20);
      CloverMana.fill(a);
      a.getAbilities().mayfly = false;
      a.getAbilities().flying = false;
      a.onUpdateAbilities();
      a.setDeltaMovement(Vec3.ZERO);
      a.hurtMarked = true;
      a.teleportTo(level, t.marsX(), t.marsY(), t.marsZ(), Set.of(), 180.0F, 0.0F, true);
      b.setHealth(200.0F);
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

   private static void recordTrial(MarsHarpeAirServerAudit.Trial t, ServerPlayer a, ServerPlayer b, long now) {
      String ok = t.id();

      String staging = switch (ok) {
         case "jumping_strafe" -> bandMin >= 6.5 && bandMax <= 7.5 && leftGround ? "" : "band=" + r2(bandMin) + ".." + r2(bandMax) + " jumped=" + leftGround;
         case "ledge_up" -> rimMinY >= t.bY() - 0.01 && rimMinZ >= -4.75 && chestHidden == 0
            ? ""
            : "minY=" + r2(rimMinY) + " minZ=" + r2(rimMinZ) + " chestHiddenTicks=" + chestHidden;
         default -> hovering(t) && (!(hoverDrift <= 0.75) || !(launchSwing <= 8.0))
            ? "hoverDrift=" + r2(hoverDrift) + " launchAimSwingDeg=" + r2(launchSwing)
            : "";
      };
      boolean ok = castSeen && staging.isEmpty() && trialHits >= t.minHits() && trialHits <= t.maxHits() && (t.minHits() == 0 || trialDamage > 0.0);
      int pingA = a.connection.latency();
      int pingB = b.connection.latency();
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("castSeen", castSeen);
      row.put("serverDamageHits", trialHits);
      row.put("damageDealt", Math.round(trialDamage * 100.0) / 100.0);
      row.put("minHits", t.minHits());
      row.put("maxHits", t.maxHits());
      row.put("pingAMs", pingA);
      row.put("pingBMs", pingB);
      row.put("bFinalPos", List.of(Math.round(b.getX() * 100.0) / 100.0, Math.round(b.getY() * 100.0) / 100.0, Math.round(b.getZ() * 100.0) / 100.0));
      row.put("bandMin", r2(bandMin));
      row.put("bandMax", r2(bandMax));
      row.put("hoverDrift", r2(hoverDrift));
      row.put("launchAimSwingDeg", r2(launchSwing));
      row.put("staging", staging.isEmpty() ? "ok" : staging);
      row.put("trace", List.copyOf(TRACE));
      row.put("passed", ok);
      ROWS.add(row);
      if (!ok) {
         FAILURES.add(
            t.id()
               + ": castSeen="
               + castSeen
               + " hits="
               + trialHits
               + " (want "
               + t.minHits()
               + ".."
               + t.maxHits()
               + ") dmg="
               + trialDamage
               + (staging.isEmpty() ? "" : " staging: " + staging)
         );
      }

      log(
         "Finished trial "
            + t.id()
            + ": ok="
            + ok
            + " hits="
            + trialHits
            + " dmg="
            + Math.round(trialDamage * 10.0) / 10.0
            + " pingA="
            + pingA
            + "ms pingB="
            + pingB
            + "ms"
      );
   }

   private static void trace(ServerPlayer a, ServerPlayer b, long age) {
      ServerLevel level = server.overworld();
      Vec3 eye = a.getEyePosition();
      AABB box = b.getBoundingBox();
      Vec3 center = box.getCenter();
      boolean feet = SpellClip.clear(level, eye, new Vec3(center.x, box.minY + 0.1, center.z), a);
      boolean chest = SpellClip.clear(level, eye, center, a);
      boolean head = SpellClip.clear(level, eye, new Vec3(center.x, box.maxY - 0.1, center.z), a);
      double dist = Math.hypot(b.getX() - a.getX(), b.getZ() - a.getZ());
      if (age >= 40L && age <= 80L) {
         bandMin = Math.min(bandMin, dist);
         bandMax = Math.max(bandMax, dist);
         rimMinY = Math.min(rimMinY, b.getY());
         rimMinZ = Math.min(rimMinZ, b.getZ());
         if (!b.onGround()) {
            leftGround = true;
         }

         if (!chest) {
            chestHidden++;
         }
      }

      Vec3 aim = CloverCastService.aim(a, level, "mars_harpe");
      if (age <= 80L) {
         MarsHarpeAirServerAudit.Trial t = TRIALS.get(trialIdx);
         hoverDrift = Math.max(hoverDrift, Math.max(Math.hypot(b.getX() - t.bX(), b.getZ() - t.bZ()), Math.abs(b.getY() - t.bY())));
      }

      if (age >= 49L && age <= 58L) {
         Vec3 look = aim.subtract(eye).normalize();
         if (launchLook == null) {
            launchLook = look;
         }

         launchSwing = Math.max(launchSwing, Math.toDegrees(Math.acos(Math.clamp(look.dot(launchLook), -1.0, 1.0))));
      }

      StringBuilder line = new StringBuilder(
         String.format(
            Locale.ROOT,
            "t=%d b=(%.2f,%.2f,%.2f)%s aim=(%.2f,%.2f,%.2f) d=%.2f los=%s%s%s",
            age,
            b.getX(),
            b.getY(),
            b.getZ(),
            b.onGround() ? "g" : "air",
            aim.x,
            aim.y,
            aim.z,
            dist,
            feet ? "F" : "-",
            chest ? "C" : "-",
            head ? "H" : "-"
         )
      );
      List<CloverMarsEventPayload> history = CloverMarsCombat.harpeHistoryForQa(a);

      for (int i = traceSeen; i < history.size(); i++) {
         CloverMarsEventPayload e = history.get(i);
         if ("aim".equals(e.event()) || "hit".equals(e.event()) || "miss".equals(e.event())) {
            line.append(String.format(Locale.ROOT, " %s%d=(%.2f,%.2f,%.2f)", e.event(), e.step(), e.pos().x, e.pos().y, e.pos().z));
         }
      }

      traceSeen = history.size();
      TRACE.add(line.toString());
   }

   private static boolean hovering(MarsHarpeAirServerAudit.Trial t) {
      return t.flyB() && !"air_dodge".equals(t.id());
   }

   private static double r2(double v) {
      return Double.isFinite(v) ? Math.round(v * 100.0) / 100.0 : v;
   }

   private static void finish(String status) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + status);
         writeText(DIR.resolve("done"), status);
         Map<String, Object> report = new LinkedHashMap<>();
         report.put("status", status);
         report.put("trials", ROWS);
         report.put("failures", FAILURES);
         report.put("log", LOG);
         String text = JSON.toJson(report);
         writeText(DIR.resolve("server-audit.json"), text);
         Path out = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
         writeText(out, text);
         log("MarsHarpeAirServerAudit finished: " + status + " (failures=" + FAILURES.size() + ")");
         if (server != null) {
            server.halt(false);
         }
      }
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[MarsHarpeAirQA] {}", msg);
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

   private record Trial(
      String id, double marsX, double marsY, double marsZ, double bX, double bY, double bZ, boolean flyB, String terrain, int minHits, int maxHits
   ) {
   }
}
