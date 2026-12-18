package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLotusKit;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

public final class LotusCrossPvpServerAudit {
   private static final String USER_A = "CrossQaA";
   private static final String USER_B = "CrossQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final boolean PRE_WAVE2 = "1".equals(System.getenv("CLOVER_QA_LOTUS_PRE_WAVE2"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<LotusCrossPvpServerAudit.Trial> TRIALS = buildTrials();
   private static MinecraftServer server;
   private static int trialIdx = -1;
   private static long phaseStartTick;
   private static long castAcceptedTick = -1L;
   private static boolean trialBound;
   private static boolean trialDamaged;
   private static boolean npcCastFired;
   @Nullable
   private static Mob npcCaster;
   private static boolean finished;
   private static long startedNs;
   private static long trialsStartedNs;
   @Nullable
   private static Vec3 posBAtCast;
   @Nullable
   private static Vec3 posBAtMark;
   @Nullable
   private static Vec3 markTarget;
   @Nullable
   private static Vec3 posBAtLock;
   @Nullable
   private static Vec3 lockTarget;
   @Nullable
   private static Vec3 aimAtLock;
   @Nullable
   private static Vec3 rayStartAtLock;
   @Nullable
   private static Vec3 posBAtImpact;
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static final Map<String, int[]> MODE_TALLY = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private LotusCrossPvpServerAudit() {
   }

   private static List<LotusCrossPvpServerAudit.Trial> buildTrials() {
      List<LotusCrossPvpServerAudit.Trial> out = new ArrayList<>();

      for (int i = 1; i <= 3; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("walk_strafe", i, -2.5, 151.0, -4.0, true, false, false));
      }

      for (int i = 1; i <= 3; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("sprint_strafe", i, -3.0, 151.0, -4.0, true, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("sprint_jump", i, -3.0, 151.0, -4.0, true, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("chest_slip", i, -2.5, 151.0, -3.0, true, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("bad_aim", i, 0.5, 151.0, -4.0, false, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("airborne_fly", i, 0.5, 153.6, -4.0, false, false, true));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("escape_reverse180", i, -3.0, 151.0, -4.0, false, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("escape_cut90", i, -3.0, 151.0, -4.0, false, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("escape_dodge", i, -1.5, 151.0, -4.0, false, false, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("npc_sprint", i, -3.0, 151.0, -4.0, true, true, false));
      }

      for (int i = 1; i <= 2; i++) {
         out.add(new LotusCrossPvpServerAudit.Trial("npc_reverse180", i, -3.0, 151.0, -4.0, false, true, false));
      }

      return out;
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildArena(server.overworld());
         writeText(DIR.resolve("ready"), "ok");
         log("LotusCrossPvpServerAudit ready (preWave2=" + PRE_WAVE2 + ", trials=" + TRIALS.size() + ")");
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.HIGH,
            PlayerLoggedInEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p) {
                  String var5 = p.getPlainTextName();
                  if ("CrossQaA".equals(var5) || "CrossQaB".equals(var5)) {
                     if (!CloverStats.rollDone(p)) {
                        CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                     }

                     p.setData(CloverAttachments.HAGE_PLACED, true);
                     p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                     CloverStats.setLevel(p, 10);
                     String book = "CrossQaA".equals(var5) ? "lotus" : "mars";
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
                        server.overworld(),
                        "CrossQaA".equals(var5) ? 0.5 : 0.5,
                        151.0,
                        "CrossQaA".equals(var5) ? 0.5 : -4.0,
                        Set.of(),
                        "CrossQaA".equals(var5) ? 180.0F : 0.0F,
                        0.0F,
                        true
                     );
                     log("Logged in " + var5);
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished && !e.getEntity().level().isClientSide()) {
            if (e.getEntity() instanceof ServerPlayer p && "CrossQaB".equals(p.getPlainTextName()) && e.getSource().is(CloverLotusCombat.SMOKE)) {
               trialDamaged = true;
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
         if (nowNs - startedNs <= 660000000000L && (trialsStartedNs <= 0L || nowNs - trialsStartedNs <= 240000000000L)) {
            ServerPlayer a = player("CrossQaA");
            ServerPlayer b = player("CrossQaB");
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
                  LotusCrossPvpServerAudit.Trial t = TRIALS.get(trialIdx);
                  long age = now - phaseStartTick;
                  if (t.fly()) {
                     b.setDeltaMovement(Vec3.ZERO);
                     b.fallDistance = 0.0;
                  }

                  if (t.npc() && !npcCastFired && age >= 12L && npcCaster != null && npcCaster.isAlive()) {
                     npcCastFired = CloverCastService.tryCastNpc(npcCaster, "lotus_smoke_binding_cross_prison", () -> b.position());
                     if (npcCastFired) {
                        castAcceptedTick = now;
                        writeText(DIR.resolve("npc_cast_" + trialIdx), npcCaster.getId() + ":" + now);
                     }
                  }

                  if (!t.npc() && castAcceptedTick < 0L) {
                     CloverCastService.Running running = CloverCastService.casting(a);
                     if (running != null && "lotus_smoke_binding_cross_prison".equals(running.moveId())) {
                        castAcceptedTick = running.startTick();
                     }
                  }

                  if (castAcceptedTick >= 0L) {
                     long castAge = now - castAcceptedTick;
                     LivingEntity caster = (LivingEntity)(t.npc() ? npcCaster : a);
                     if (posBAtCast == null) {
                        posBAtCast = b.position();
                     }

                     if (castAge == 14L && posBAtMark == null) {
                        posBAtMark = b.position();
                        markTarget = caster == null ? null : CloverLotusCombat.lockedTargetForQa(caster);
                     }

                     int lockTick = CloverLotusKit.page("lotus_smoke_binding_cross_prison").lock();
                     boolean locked = castAge == lockTick || caster != null && CloverLotusCombat.crossLockedForQa(caster);
                     if (locked && posBAtLock == null) {
                        posBAtLock = b.position();
                        lockTarget = caster == null ? null : CloverLotusCombat.lockedTargetForQa(caster);
                        aimAtLock = t.npc() ? b.position() : CloverCastService.aim(a, level, "lotus_smoke_binding_cross_prison");
                        rayStartAtLock = caster == null ? null : CloverAimServer.rayStart(caster);
                     }

                     if (castAge == 28L && posBAtImpact == null) {
                        posBAtImpact = b.position();
                        if (lockTarget == null && caster != null) {
                           lockTarget = CloverLotusCombat.lockedTargetForQa(caster);
                        }
                     }

                     if (Binds.isBound(b) || CloverLotusStatus.of(b).bindUntil() > now) {
                        trialBound = true;
                     }
                  }

                  boolean doneCast = castAcceptedTick >= 0L && now >= castAcceptedTick + 38L;
                  boolean timedOut = age >= 95L;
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
         } else {
            finish("timeout");
         }
      }
   }

   private static void startTrial(int index, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      trialIdx = index;
      phaseStartTick = now;
      castAcceptedTick = -1L;
      trialBound = false;
      trialDamaged = false;
      npcCastFired = false;
      posBAtCast = null;
      posBAtMark = null;
      markTarget = null;
      posBAtLock = null;
      lockTarget = null;
      aimAtLock = null;
      rayStartAtLock = null;
      posBAtImpact = null;
      if (npcCaster != null) {
         CloverLotusCombat.clearForQa(npcCaster);
         npcCaster.discard();
         npcCaster = null;
      }

      CloverLotusCombat.clearForQa(a, b);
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
      LotusCrossPvpServerAudit.Trial t = TRIALS.get(index);
      b.getAbilities().mayfly = t.fly();
      b.getAbilities().flying = t.fly();
      b.onUpdateAbilities();
      a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 180.0F, 0.0F, true);
      b.teleportTo(level, t.startX(), t.startY(), t.startZ(), Set.of(), -90.0F, 0.0F, true);
      if (t.npc()) {
         Mob mob = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
         if (mob != null) {
            mob.setPos(0.5, 151.0, 0.5);
            mob.setYRot(180.0F);
            mob.setYHeadRot(180.0F);
            mob.setYBodyRot(180.0F);
            mob.setNoAi(true);
            mob.setSilent(true);
            mob.addTag("clover_qa_lotus_npc");
            AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
               hp.setBaseValue(100.0);
            }

            mob.setHealth(100.0F);
            level.addFreshEntity(mob);
            npcCaster = mob;
         }
      }

      writeText(DIR.resolve("phase.txt"), index + ":" + t.mode() + ":" + t.id() + ":" + now);
   }

   private static void recordTrial(LotusCrossPvpServerAudit.Trial t, ServerPlayer a, ServerPlayer b, long now) {
      boolean hit = trialBound || trialDamaged;
      int[] tally = MODE_TALLY.computeIfAbsent(t.mode(), ignored -> new int[2]);
      if (hit) {
         tally[0]++;
      }

      tally[1]++;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("trial", t.id());
      row.put("mode", t.mode());
      row.put("npc", t.npc());
      row.put("castAccepted", castAcceptedTick >= 0L);
      row.put("bound", trialBound);
      row.put("damaged", trialDamaged);
      row.put("hit", hit);
      row.put("expectHit", t.expectHit());
      row.put("posBAtCast", vec(posBAtCast));
      row.put("posBAtMark", vec(posBAtMark));
      row.put("markTarget", vec(markTarget));
      row.put("posBAtLock", vec(posBAtLock));
      row.put("lockTarget", vec(lockTarget));
      row.put("aimAtLock", vec(aimAtLock));
      row.put("rayStartAtLock", vec(rayStartAtLock));
      row.put("posBAtImpact", vec(posBAtImpact));
      double distAtImpact = posBAtImpact != null && lockTarget != null ? r2(posBAtImpact.subtract(lockTarget).horizontalDistance()) : -1.0;
      row.put("distAtImpact", distAtImpact);
      row.put("endPosB", vec(b.position()));
      ROWS.add(row);
      log(
         "Trial "
            + t.id()
            + ": accepted="
            + (castAcceptedTick >= 0L)
            + " bound="
            + trialBound
            + " dmg="
            + trialDamaged
            + " expect="
            + t.expectHit()
            + " bLock="
            + vec(posBAtLock)
            + " lock="
            + vec(lockTarget)
            + " bImp="
            + vec(posBAtImpact)
            + " dist="
            + distAtImpact
            + " aimLock="
            + vec(aimAtLock)
            + " endB="
            + row.get("endPosB")
      );
   }

   @Nullable
   private static List<Double> vec(@Nullable Vec3 v) {
      return v == null ? null : List.of(r2(v.x), r2(v.y), r2(v.z));
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         if (npcCaster != null) {
            CloverLotusCombat.clearForQa(npcCaster);
            npcCaster.discard();
            npcCaster = null;
         }

         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
         Map<String, Object> summary = new LinkedHashMap<>();
         Map<String, Object> rates = new LinkedHashMap<>();
         List<String> failures = new ArrayList<>();
         if (!"complete".equals(reason)) {
            failures.add("Audit ended early: " + reason);
         }

         for (Entry<String, int[]> e : MODE_TALLY.entrySet()) {
            int hits = e.getValue()[0];
            int total = e.getValue()[1];
            rates.put(e.getKey(), hits + "/" + total);
         }

         for (Map<String, Object> row : ROWS) {
            if (!Boolean.TRUE.equals(row.get("castAccepted"))) {
               failures.add("Cast not accepted in " + row.get("trial"));
            }
         }

         if (!PRE_WAVE2) {
            checkRate("walk_strafe", 2, 3, true, failures);
            checkRate("sprint_strafe", 2, 3, true, failures);
            checkRate("sprint_jump", 2, 2, true, failures);
            checkRate("chest_slip", 2, 2, true, failures);
            checkRate("npc_sprint", 2, 2, true, failures);
            checkRate("bad_aim", 0, 2, false, failures);
            checkRate("airborne_fly", 0, 2, false, failures);
            checkRate("escape_reverse180", 0, 2, false, failures);
            checkRate("escape_cut90", 0, 2, false, failures);
            checkRate("escape_dodge", 0, 2, false, failures);
            checkRate("npc_reverse180", 0, 2, false, failures);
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
         } catch (IOException var8) {
            throw new UncheckedIOException(var8);
         }

         writeText(DIR.resolve("done"), status);
         log("LotusCrossPvpServerAudit finished: " + status + " rates=" + rates + " failures=" + failures);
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
      BlockClover.LOGGER.info("[LotusCrossPvpQA] {}", msg);
   }

   private record Trial(String mode, int index, double startX, double startY, double startZ, boolean expectHit, boolean npc, boolean fly) {
      String id() {
         return this.mode + "_" + this.index;
      }
   }
}
