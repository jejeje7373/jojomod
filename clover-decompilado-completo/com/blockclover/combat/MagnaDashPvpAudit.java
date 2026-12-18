package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.skill.SkillTrees;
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

public final class MagnaDashPvpAudit {
   private static final String USER_A = "DashQaA";
   private static final String USER_B = "DashQaB";
   private static final String MOVE = "magna_cinder_step";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final double AX = 0.5;
   private static final double AZ = 0.5;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<MagnaDashPvpAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStart;
   private static long castTick = -1L;
   private static boolean finished;
   private static boolean teleported;
   private static long startedNs;
   private static long trialsStartedNs;
   @Nullable
   private static Vec3 posBAtCast;
   @Nullable
   private static Vec3 posBAtLaunch;
   @Nullable
   private static Vec3 posBAtCrash;
   @Nullable
   private static Vec3 posBAfterCrash;
   private static boolean stunnedAfterCrash;
   private static CloverMagnaCombat.QaMetrics metrics = CloverMagnaCombat.QaMetrics.EMPTY;
   private static int maxBurn;
   private static int lastBurn;
   private static final List<Map<String, Object>> HITS_B = new ArrayList<>();
   private static final List<Map<String, Object>> HITS_A = new ArrayList<>();
   private static final List<List<Integer>> BURN_STEPS = new ArrayList<>();
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Map<String, int[]> TALLY = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private MagnaDashPvpAudit() {
   }

   private static List<MagnaDashPvpAudit.Trial> buildTrials() {
      List<MagnaDashPvpAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 2; i++) {
         out.add(new MagnaDashPvpAudit.Trial("stand", i, 0.5, 4.0, 180.0F, true, 30));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new MagnaDashPvpAudit.Trial("walk_strafe", i, -1.0, 4.0, -90.0F, true, 30));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new MagnaDashPvpAudit.Trial("sprint_strafe", i, -1.5, 4.0, -90.0F, true, 30));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new MagnaDashPvpAudit.Trial("sprint_jump", i, -1.5, 4.0, -90.0F, true, 30));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new MagnaDashPvpAudit.Trial("sprint_away", i, 0.5, 3.0, 0.0F, true, 30));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new MagnaDashPvpAudit.Trial("dodge", i, -0.5, 4.0, -90.0F, false, 30));
      }

      out.add(new MagnaDashPvpAudit.Trial("blast", 1, 0.5, 7.0, 180.0F, false, 30));
      out.add(new MagnaDashPvpAudit.Trial("trail", 1, 3.5, 3.0, 180.0F, false, 66));
      out.add(new MagnaDashPvpAudit.Trial("punch", 1, 2.5, 2.0, 90.0F, false, 30));
      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildArena(server.overworld());
         writeText(DIR.resolve("ready"), "ok");
         log("MagnaDashPvpAudit ready (trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var6 = p.getPlainTextName();
            boolean isA = "DashQaA".equals(var6);
            if (isA || "DashQaB".equals(var6)) {
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               CloverStats.setLevel(p, isA ? 10 : 1);
               String book = isA ? "magna" : "mars";
               CloverGrimoires.Book def = CloverGrimoires.book(book);
               if (def != null) {
                  CloverPlayerGrimoire.acquire(p, def);
               }

               if (isA) {
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"))));
               }

               CloverPages.qaOpenAll(p);
               if (isA) {
                  ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
               }

               ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, book, isA ? List.of("cinder_step") : List.of());
               CloverMana.fill(p);
               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(false);
               p.teleportTo(server.overworld(), 0.5, 151.0, isA ? 0.5 : 6.5, Set.of(), isA ? 0.0F : 180.0F, 0.0F, true);
               log("Logged in " + var6 + " (" + book + ")");
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && castTick >= 0L && !e.getEntity().level().isClientSide() && e.getEntity() instanceof ServerPlayer p) {
            String var7 = p.getPlainTextName();
            int age = (int)(p.level().getGameTime() - castTick);
            Map<String, Object> hit = new LinkedHashMap<>();
            hit.put("age", age);
            hit.put("amount", r2(e.getInflictedDamage()));
            hit.put("burn", e.getSource().is(CloverMagnaCombat.BURN));
            hit.put("from", e.getSource().getEntity() instanceof ServerPlayer s ? s.getPlainTextName() : String.valueOf(e.getSource().getEntity()));
            if ("DashQaB".equals(var7)) {
               HITS_B.add(hit);
            }

            if ("DashQaA".equals(var7)) {
               HITS_A.add(hit);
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
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void tick() {
      if (!finished && server != null) {
         long nowNs = System.nanoTime();
         if (nowNs - startedNs <= 660000000000L && (trialsStartedNs <= 0L || nowNs - trialsStartedNs <= 300000000000L)) {
            ServerPlayer a = player("DashQaA");
            ServerPlayer b = player("DashQaB");
            if (a != null && b != null) {
               ServerLevel level = server.overworld();
               long now = level.getGameTime();
               if (trialIdx >= 0) {
                  MagnaDashPvpAudit.Trial t = TRIALS.get(trialIdx);
                  if (castTick < 0L && CloverMagnaCombat.dashBusy(a)) {
                     castTick = now - 1L;
                     posBAtCast = b.position();
                     writeText(DIR.resolve("cast.txt"), trialIdx + ":" + castTick);
                  }

                  if (castTick < 0L && now - phaseStart == 40L) {
                     CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(a);
                     log(
                        "No cast by 40 in "
                           + t.id()
                           + ": book="
                           + (book == null ? null : book.id())
                           + " node="
                           + SkillTrees.nodeOfMove("magna_cinder_step")
                           + " active="
                           + CloverSkills.of(a).active(SkillTrees.nodeOfMove("magna_cinder_step"))
                           + " free="
                           + CloverPages.free(a)
                           + " cd="
                           + CloverSkills.onCooldown(a, "magna_cinder_step")
                           + " canAct="
                           + HitStun.canAct(a)
                           + " mana="
                           + CloverMana.current(a)
                           + " main="
                           + a.getMainHandItem()
                           + " castNow="
                           + CloverCastService.casting(a)
                           + " skillsOn="
                           + CloverSkills.enabled()
                     );
                  }

                  if (castTick >= 0L) {
                     int age = (int)(now - castTick);
                     CloverMagnaCombat.QaMetrics live = CloverMagnaCombat.qaMetrics(a);
                     if (live != CloverMagnaCombat.QaMetrics.EMPTY) {
                        metrics = live;
                     }

                     CloverMagnaCombat.QaMetrics m = metrics;
                     if (age == 4) {
                        posBAtLaunch = b.position();
                     }

                     if (m.crashAge() >= 0 && posBAtCrash == null) {
                        posBAtCrash = b.position();
                        stunnedAfterCrash = !HitStun.canAct(b);
                     }

                     if (posBAtCrash != null && posBAfterCrash == null && age >= m.crashAge() + 3) {
                        posBAfterCrash = b.position();
                     }

                     int burn = CloverMagnaCombat.burnStacks(b);
                     if (burn > lastBurn) {
                        BURN_STEPS.add(List.of(age, burn));
                     }

                     lastBurn = burn;
                     maxBurn = Math.max(maxBurn, burn);
                     if ("trail".equals(t.mode()) && age == 15 && !teleported && m.dashStart() != null) {
                        teleported = true;
                        Vec3 on = m.dashStart().add(m.dashDirX() * 2.0, 0.0, m.dashDirZ() * 2.0);
                        b.teleportTo(level, on.x, 151.0, on.z, Set.of(), b.getYRot(), 0.0F, true);
                     }
                  }

                  if (castTick >= 0L && now >= castTick + t.length() || now - phaseStart >= 100L) {
                     recordTrial(t, a, b);
                     if (trialIdx + 1 >= TRIALS.size()) {
                        finish("complete");
                     } else {
                        startTrial(trialIdx + 1, a, b, level, now);
                     }
                  }
               } else if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                  trialsStartedNs = nowNs;
                  startTrial(0, a, b, level, now);
               }
            }
         } else {
            finish("timeout");
         }
      }
   }

   private static void startTrial(int index, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      trialIdx = index;
      phaseStart = now;
      castTick = -1L;
      teleported = false;
      posBAfterCrash = null;
      posBAtCrash = null;
      posBAtLaunch = null;
      posBAtCast = null;
      stunnedAfterCrash = false;
      metrics = CloverMagnaCombat.QaMetrics.EMPTY;
      lastBurn = 0;
      maxBurn = 0;
      HITS_A.clear();
      HITS_B.clear();
      BURN_STEPS.clear();
      CloverMagnaCombat.resetForQa(a);
      CloverMagnaCombat.resetForQa(b);
      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      ServerSkillTwoPlayerDirector.clearCooldowns(b);
      ServerSkillTwoPlayerDirector.equipAndApplyNodes(a, "magna", List.of("cinder_step"));
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);

      for (ServerPlayer p : List.of(a, b)) {
         p.setHealth(p.getMaxHealth());
         CloverMana.set(p, CloverMana.max(p));
         p.setDeltaMovement(Vec3.ZERO);
         p.invulnerableTime = 0;
      }

      MagnaDashPvpAudit.Trial t = TRIALS.get(index);
      a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      b.teleportTo(level, t.bx(), 151.0, t.bz(), Set.of(), t.yawB(), 0.0F, true);
      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(MagnaDashPvpAudit.Trial t, ServerPlayer a, ServerPlayer b) {
      CloverMagnaCombat.QaMetrics m = metrics;
      boolean crash = m.crashAge() >= 0;
      if (t.rate() || "dodge".equals(t.mode())) {
         int[] tally = TALLY.computeIfAbsent(t.mode(), k -> new int[2]);
         if (crash) {
            tally[0]++;
         }

         tally[1]++;
      }

      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("castAccepted", castTick >= 0L);
      row.put("launched", m.dashStart() != null);
      row.put("crash", crash);
      row.put("crashAge", m.crashAge());
      row.put("blastAge", m.blastAge());
      row.put("endReason", m.dashEndReason());
      row.put("moved", r2(m.dashMoved()));
      row.put("turned", r2(m.dashTurnedDeg()));
      row.put("dashStart", vec(m.dashStart()));
      row.put("dashDir", List.of(r2(m.dashDirX()), r2(m.dashDirZ())));
      row.put("blastPos", vec(m.blastPos()));
      row.put("posBAtCast", vec(posBAtCast));
      row.put("posBAtLaunch", vec(posBAtLaunch));
      row.put("posBAtCrash", vec(posBAtCrash));
      row.put("knockback", posBAtCrash != null && posBAfterCrash != null ? r2(posBAfterCrash.subtract(posBAtCrash).horizontalDistance()) : -1.0);
      row.put("stunnedAfterCrash", stunnedAfterCrash);
      row.put("maxBurnB", maxBurn);
      row.put("burnStepsB", List.copyOf(BURN_STEPS));
      row.put("hitsOnB", List.copyOf(HITS_B));
      row.put("hitsOnA", List.copyOf(HITS_A));
      ROWS.add(row);
      log(
         "Trial "
            + t.id()
            + ": cast="
            + (castTick >= 0L)
            + " crash="
            + crash
            + "@"
            + m.crashAge()
            + " blast@"
            + m.blastAge()
            + " end="
            + m.dashEndReason()
            + " moved="
            + r2(m.dashMoved())
            + " burn="
            + BURN_STEPS
            + " hitsB="
            + HITS_B
            + " hitsA="
            + HITS_A
      );
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
         List<String> failures = new ArrayList<>();
         if (!"complete".equals(reason)) {
            failures.add("Audit ended early: " + reason);
         }

         Map<String, Object> rates = new LinkedHashMap<>();
         int hits = 0;
         int total = 0;

         for (Entry<String, int[]> e : TALLY.entrySet()) {
            rates.put(e.getKey(), e.getValue()[0] + "/" + e.getValue()[1]);
            if (!"dodge".equals(e.getKey())) {
               hits += ((int[])e.getValue())[0];
               total += ((int[])e.getValue())[1];
            }
         }

         rates.put("overall_ordinary_aim", hits + "/" + total);

         for (Map<String, Object> row : ROWS) {
            String id = (String)row.get("trial");
            String mode = (String)row.get("mode");
            if (!Boolean.TRUE.equals(row.get("launched"))) {
               failures.add(id + ": dash not launched");
            }

            List<Map<String, Object>> hitsB = (List<Map<String, Object>>)row.get("hitsOnB");
            List<Map<String, Object>> hitsA = (List<Map<String, Object>>)row.get("hitsOnA");
            List<List<Integer>> burnSteps = (List<List<Integer>>)row.get("burnStepsB");
            int crashAge = (Integer)row.get("crashAge");
            int blastAge = (Integer)row.get("blastAge");
            if (Boolean.TRUE.equals(row.get("crash"))) {
               boolean struck = hitsB.stream().anyMatch(h -> !(Boolean)h.get("burn") && (Integer)h.get("age") == crashAge);
               if (!struck) {
                  failures.add(id + ": crash at " + crashAge + " dealt no hit on B");
               }

               if (burnSteps.isEmpty()) {
                  failures.add(id + ": crash gave no Burn");
               }

               if ((Double)row.get("knockback") > 0.25 && "stand".equals(mode)) {
                  failures.add(id + ": B moved " + row.get("knockback") + " after the crash");
               }

               if (Boolean.TRUE.equals(row.get("stunnedAfterCrash"))) {
                  failures.add(id + ": B stunned after the crash");
               }

               if (!"crash".equals(row.get("endReason"))) {
                  failures.add(id + ": crash but end reason " + row.get("endReason"));
               }
            }

            if (Boolean.TRUE.equals(row.get("launched")) && blastAge != 13 && !"stunned".equals(row.get("endReason"))) {
               failures.add(id + ": exit blast at age " + blastAge + ", spec 13");
            }

            switch (mode) {
               case "stand":
                  if (!Boolean.TRUE.equals(row.get("crash"))) {
                     failures.add(id + ": standing target not crashed");
                  }
                  break;
               case "blast":
                  boolean blast = hitsB.stream().anyMatch(h -> !(Boolean)h.get("burn") && (Integer)h.get("age") == 13);
                  if (!blast) {
                     failures.add(id + ": no exit-blast hit on B at age 13");
                  }

                  if (burnSteps.isEmpty() || burnSteps.getFirst().get(0) != 13) {
                     failures.add(id + ": no Burn from the blast at 13: " + burnSteps);
                  }

                  if (Boolean.TRUE.equals(row.get("crash"))) {
                     failures.add(id + ": B beside the path was crashed");
                  }
                  break;
               case "trail":
                  if (burnSteps.size() != 2) {
                     failures.add(id + ": trail Burn steps " + burnSteps + ", want exactly 2");
                  } else {
                     int first = burnSteps.get(0).get(0);
                     int second = burnSteps.get(1).get(0);
                     if (first < 15 || first > 17) {
                        failures.add(id + ": first trail Burn at age " + first);
                     }

                     if (second - first != 20) {
                        failures.add(id + ": second trail Burn " + (second - first) + " ticks after the first, spec 20");
                     }
                  }

                  if (hitsB.stream().anyMatch(h -> !(Boolean)h.get("burn"))) {
                     failures.add(id + ": B took a non-Burn hit: " + hitsB);
                  }
                  break;
               case "punch":
                  boolean landed = hitsA.stream().anyMatch(h -> "DashQaB".equals(h.get("from")) && (Integer)h.get("age") >= 4 && (Integer)h.get("age") <= 12);
                  if (!landed) {
                     failures.add(id + ": B's hit on A in flight did not land: " + hitsA);
                  }

                  if (landed && !"done".equals(row.get("endReason"))) {
                     failures.add(id + ": the punch ended the dash: " + row.get("endReason"));
                  }

                  if (landed && blastAge != 13) {
                     failures.add(id + ": no exit blast after the punch (age " + blastAge + ")");
                  }
            }
         }

         String status = failures.isEmpty() ? "passed" : "failed";
         Map<String, Object> summary = new LinkedHashMap<>();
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
         } catch (IOException var18) {
            throw new UncheckedIOException(var18);
         }

         writeText(DIR.resolve("done"), status);
         log("MagnaDashPvpAudit finished: " + status + " rates=" + rates + " failures=" + failures);
         server.halt(false);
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
      BlockClover.LOGGER.info("[MagnaDashPvpQA] {}", msg);
   }

   private record Trial(String mode, int index, double bx, double bz, float yawB, boolean rate, int length) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
