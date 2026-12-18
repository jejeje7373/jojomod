package com.blockclover.combat.telemetry;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverSwordGuard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;

public final class CombatTelemetry {
   private static final int TIMELINE_STRIDE = 4;
   private static final int MAX_TIMELINE_POINTS = 900;
   private static final int MIN_FIGHT_TICKS_TO_SAVE = 10;
   private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);
   private static final Map<UUID, CombatTelemetry.ActiveFight> BY_MOB = new HashMap<>();
   private static final Map<UUID, Set<UUID>> BY_PLAYER = new HashMap<>();
   private static final AtomicReference<Boolean> RUNTIME_OVERRIDE = new AtomicReference<>(null);
   private static final CombatReportQueue WRITER = new CombatReportQueue();
   @Nullable
   private static volatile Path lastWrittenFile;

   private CombatTelemetry() {
   }

   public static boolean isEnabled() {
      return Boolean.TRUE.equals(RUNTIME_OVERRIDE.get());
   }

   public static void setRuntimeOverride(@Nullable Boolean enabled) {
      RUNTIME_OVERRIDE.set(enabled);
      if (!Boolean.TRUE.equals(enabled)) {
         flushAll("disabled");
      }
   }

   public static void onServerStopped() {
      RUNTIME_OVERRIDE.set(null);
      flushAll("server_stopped");
   }

   @Nullable
   public static Boolean runtimeOverride() {
      return RUNTIME_OVERRIDE.get();
   }

   public static Path logDirectory() {
      try {
         Path gameDir = FMLPaths.GAMEDIR.get();
         if (gameDir != null) {
            return gameDir.resolve("logs").resolve("blockclover-combat");
         }
      } catch (Throwable var1) {
      }

      return Path.of("logs", "blockclover-combat");
   }

   @Nullable
   public static Path lastWrittenFile() {
      return lastWrittenFile;
   }

   public static void sampleBrainTick(ServerLevel level, Mob mob, KitBrain brain, ServerPlayer player) {
      if (isEnabled()) {
         long now = level.getGameTime();
         UUID mobId = mob.getUUID();
         CombatTelemetry.ActiveFight fight = BY_MOB.get(mobId);
         if (fight != null && !fight.playerId.equals(player.getUUID())) {
            finishFight(mobId, "target_switched");
            fight = null;
         }

         if (fight == null) {
            FighterClaim claim = Combat.claimOf(mob);
            String kitId = claim.present() ? claim.kit() : "";
            int lvl = claim.present() ? claim.level() : 1;
            String difficulty = level.getDifficulty().getSerializedName();
            fight = new CombatTelemetry.ActiveFight(
               mobId, player.getUUID(), kitId, brain.role(), lvl, difficulty, now, player.getHealth(), mob.getHealth(), player.position()
            );
            BY_MOB.put(mobId, fight);
            BY_PLAYER.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).add(mobId);
         }

         fight.sample(now, mob, brain, player);
      }
   }

   public static void onDamage(LivingEntity attacker, LivingEntity victim, float amount, boolean blocked, String moveId) {
      if (isEnabled() && !(amount <= 0.0F)) {
         if (victim instanceof ServerPlayer player && attacker instanceof Mob mob) {
            CombatTelemetry.ActiveFight fight = BY_MOB.get(mob.getUUID());
            if (fight != null && fight.playerId.equals(player.getUUID())) {
               fight.onEnemyHitPlayer(mob.level().getGameTime(), amount, blocked, moveId);
            }
         } else if (attacker instanceof ServerPlayer playerx && victim instanceof Mob mobx) {
            CombatTelemetry.ActiveFight fight = BY_MOB.get(mobx.getUUID());
            if (fight != null && fight.playerId.equals(playerx.getUUID())) {
               fight.damageToEnemy += amount;
               fight.lastPlayerHp = playerx.getHealth();
               fight.lastEnemyHp = Math.max(0.0F, mobx.getHealth());
            }
         }
      }
   }

   public static void onPlayerDodge(ServerPlayer player, long tick) {
      if (isEnabled()) {
         Set<UUID> mobs = BY_PLAYER.get(player.getUUID());
         if (mobs != null && !mobs.isEmpty()) {
            for (UUID mobId : mobs) {
               CombatTelemetry.ActiveFight fight = BY_MOB.get(mobId);
               if (fight != null) {
                  fight.onPlayerDodge(tick);
               }
            }
         }
      }
   }

   public static void onPlayerAttack(ServerPlayer player, LivingEntity target) {
      if (isEnabled()) {
         if (target instanceof Mob mob) {
            CombatTelemetry.ActiveFight fight = BY_MOB.get(mob.getUUID());
            if (fight != null && fight.playerId.equals(player.getUUID())) {
               fight.swingPending = true;
            }
         }
      }
   }

   public static void onSpellFlightEnded(LivingEntity caster, String moveId, boolean hitAny) {
      if (isEnabled() && caster instanceof Mob mob) {
         CombatTelemetry.ActiveFight fight = BY_MOB.get(mob.getUUID());
         if (fight != null) {
            fight.onSpellEnded(moveId, hitAny);
         }
      }
   }

   public static void onFightEnded(UUID mobId, String outcome) {
      finishFight(mobId, outcome);
   }

   public static void onPlayerEnded(UUID playerId, String outcome) {
      Set<UUID> mobs = BY_PLAYER.remove(playerId);
      if (mobs != null && !mobs.isEmpty()) {
         for (UUID mobId : List.copyOf(mobs)) {
            finishFight(mobId, outcome);
         }
      }
   }

   private static void flushAll(String outcome) {
      for (UUID mobId : List.copyOf(BY_MOB.keySet())) {
         finishFight(mobId, outcome);
      }

      BY_MOB.clear();
      BY_PLAYER.clear();
   }

   public static void awaitPendingWrites(long timeoutMs) {
      WRITER.awaitPending(timeoutMs);
   }

   private static void finishFight(UUID mobId, String outcome) {
      CombatTelemetry.ActiveFight fight = BY_MOB.remove(mobId);
      if (fight != null) {
         Set<UUID> mobs = BY_PLAYER.get(fight.playerId);
         if (mobs != null) {
            mobs.remove(mobId);
            if (mobs.isEmpty()) {
               BY_PLAYER.remove(fight.playerId);
            }
         }

         if (fight.ticks >= 10 || !fight.events.isEmpty()) {
            fight.closeOpenMove(fight.lastTick, false);
            if (fight.currentPauseTicks > 0 && fight.hadAction) {
               fight.pauseGaps.add(fight.currentPauseTicks);
               fight.currentPauseTicks = 0;
            }

            CombatTelemetryRules.Finished report = fight.finish(outcome);
            String fileName = FILE_TIME.format(Instant.now())
               + "_"
               + sanitize(fight.kit.isEmpty() ? "unknown" : fight.kit)
               + "_"
               + fight.fightId.substring(0, 8)
               + ".json";
            Path dir = logDirectory();
            int maxFiles = CloverServerConfig.combatTelemetryMaxFiles();
            WRITER.submit(maxFiles, () -> writeAsync(dir, fileName, report, maxFiles));
         }
      }
   }

   private static void writeAsync(Path dir, String fileName, CombatTelemetryRules.Finished report, int maxFiles) {
      long skipped = WRITER.takeSkippedCount();
      if (skipped > 0L) {
         BlockClover.LOGGER.warn("Combat telemetry writer backlog superseded {} older queued reports", skipped);
      }

      try {
         Files.createDirectories(dir);
         Path target = dir.resolve(fileName);
         Path tmp = dir.resolve(fileName + ".tmp");
         Files.writeString(tmp, report.json(), StandardCharsets.UTF_8);
         Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
         lastWrittenFile = target;
         pruneOldFiles(dir, maxFiles);
      } catch (RuntimeException | IOException var8) {
         BlockClover.LOGGER.warn("CombatTelemetry: failed writing {}: {}", fileName, var8.getMessage());
      }
   }

   private static void pruneOldFiles(Path dir, int maxFiles) {
      if (maxFiles > 0) {
         try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(p -> p.getFileName().toString().endsWith(".json"))
               .sorted(Comparator.comparing(p -> p.getFileName().toString()))
               .toList();
            int excess = files.size() - maxFiles;

            for (int i = 0; i < excess; i++) {
               Files.deleteIfExists(files.get(i));
            }
         } catch (IOException var8) {
         }
      }
   }

   private static String sanitize(String raw) {
      return raw.replaceAll("[^a-zA-Z0-9_-]", "_");
   }

   private static final class ActiveFight {
      final String fightId = UUID.randomUUID().toString();
      final String recordedAt = Instant.now().toString();
      final UUID mobId;
      final UUID playerId;
      final String kit;
      final String role;
      final int level;
      final String difficulty;
      final long startTick;
      final double playerStartHp;
      final double enemyStartHp;
      long lastTick;
      int ticks;
      Vec3 lastPlayerPos;
      double lastPlayerSpeed;
      double lastDist;
      String lastMovement = "still";
      double lastPlayerHp;
      double lastEnemyHp;
      double damageToPlayer;
      double damageToEnemy;
      int firstHitTick = -1;
      int closeTicks;
      int midTicks;
      int farTicks;
      int closingTicks;
      int backTicks;
      int strafeTicks;
      int stillTicks;
      int kiteTicks;
      int kiteHitsTaken;
      boolean hadAction;
      int currentPauseTicks;
      final List<Integer> pauseGaps = new ArrayList<>();
      final List<Integer> dodgeReactionTicks = new ArrayList<>();
      final List<CombatTelemetryRules.MoveEvent> events = new ArrayList<>();
      final List<CombatTelemetryRules.TimelinePoint> timeline = new ArrayList<>();
      @Nullable
      CombatTelemetry.OpenMove openMove;
      @Nullable
      CombatTelemetry.OpenMove recentMove;
      long recentMoveEndTick = -100L;
      boolean dodgePending;
      boolean swingPending;
      long lastDodgeTick = -100L;

      ActiveFight(
         UUID mobId,
         UUID playerId,
         String kit,
         String role,
         int level,
         String difficulty,
         long startTick,
         double playerStartHp,
         double enemyStartHp,
         Vec3 initialPlayerPos
      ) {
         this.mobId = mobId;
         this.playerId = playerId;
         this.kit = kit;
         this.role = role;
         this.level = level;
         this.difficulty = difficulty;
         this.startTick = startTick;
         this.lastTick = startTick;
         this.playerStartHp = playerStartHp;
         this.enemyStartHp = enemyStartHp;
         this.lastPlayerHp = playerStartHp;
         this.lastEnemyHp = enemyStartHp;
         this.lastPlayerPos = initialPlayerPos;
      }

      void sample(long now, Mob mob, KitBrain brain, ServerPlayer player) {
         long dt = Math.max(1L, now - this.lastTick);
         Vec3 pPos = player.position();
         Vec3 ePos = mob.position();
         Vec3 vel = this.ticks == 0 ? player.getDeltaMovement() : pPos.subtract(this.lastPlayerPos).scale(1.0 / dt);
         this.lastPlayerPos = pPos;
         this.lastTick = now;
         this.ticks++;
         double dist = Math.hypot(ePos.x - pPos.x, ePos.z - pPos.z);
         double speed = Math.hypot(vel.x, vel.z);
         String band = CombatTelemetryRules.distanceBand(dist);
         String move = CombatTelemetryRules.movement(ePos, pPos, vel);
         double strafeSign = CombatTelemetryRules.strafeSign(ePos, pPos, vel);
         this.lastDist = dist;
         this.lastPlayerSpeed = speed;
         this.lastMovement = move;
         this.lastPlayerHp = player.getHealth();
         this.lastEnemyHp = mob.getHealth();
         switch (band) {
            case "close":
               this.closeTicks++;
               break;
            case "mid":
               this.midTicks++;
               break;
            default:
               this.farTicks++;
         }

         switch (move) {
            case "closing":
               this.closingTicks++;
               break;
            case "back":
               this.backTicks++;
               break;
            case "strafe":
               this.strafeTicks++;
               break;
            default:
               this.stillTicks++;
         }

         if (CombatTelemetryRules.isKiting(dist, move)) {
            this.kiteTicks++;
         }

         boolean guarding = HitStun.guarding(player) || CloverSwordGuard.state(player).defends(now);
         boolean casting = CloverCastService.casting(player) != null;
         boolean evasiveBurst = speed > 0.34
            && ("strafe".equals(move) || "back".equals(move))
            && this.openMove != null
            && !this.openMove.dodged
            && now - this.lastDodgeTick > 6L;
         if (evasiveBurst) {
            this.onPlayerDodge(now);
         }

         String opt = brain.option();
         Action.Phase phase = brain.actionPhase();
         String phaseName = phase == null ? "" : phase.name();
         boolean busy = !opt.isEmpty();
         boolean stunnedOrStaggered = HitStun.isStunned(mob) || HitStun.staggered(mob);
         boolean opening = HitStun.opening(mob);
         if (busy) {
            if (this.hadAction && this.currentPauseTicks > 0) {
               this.pauseGaps.add(this.currentPauseTicks);
            }

            this.currentPauseTicks = 0;
            this.hadAction = true;
         } else if (this.hadAction && !stunnedOrStaggered && !opening && brain.view().state() == KitBrain.State.FIGHT) {
            this.currentPauseTicks++;
         }

         if (this.openMove != null && (!opt.equals(this.openMove.option) || !busy)) {
            this.closeOpenMove(now, stunnedOrStaggered);
         }

         if (busy && this.openMove == null) {
            FighterDef.Option defOpt = brain.currentOptionDef();
            if (defOpt != null && isAttackOption(defOpt)) {
               this.openMove = new CombatTelemetry.OpenMove(
                  this.rel(now), opt, defOpt.move(), defOpt.kind(), dist, Math.max(defOpt.max(), defOpt.num("reach", 4.0))
               );
            }
         } else if (this.openMove != null) {
            this.openMove.endDist = dist;
            this.openMove.endSpeed = speed;
            if (guarding) {
               this.openMove.playerGuarded = true;
            }
         }

         boolean discrete = this.dodgePending || this.swingPending || busy && this.openMove != null && this.openMove.startTick == this.rel(now);
         if (this.timeline.size() < 900 && (this.ticks == 1 || this.ticks % 4 == 0 || discrete)) {
            this.timeline
               .add(
                  new CombatTelemetryRules.TimelinePoint(
                     this.rel(now),
                     dist,
                     band,
                     move,
                     speed,
                     strafeSign,
                     this.dodgePending,
                     guarding,
                     casting,
                     this.swingPending,
                     this.lastPlayerHp,
                     this.lastEnemyHp,
                     opt,
                     phaseName
                  )
               );
         }

         this.dodgePending = false;
         this.swingPending = false;
      }

      void onPlayerDodge(long now) {
         this.dodgePending = true;
         this.lastDodgeTick = now;
         if (this.openMove != null && !this.openMove.dodged) {
            int react = Math.max(0, this.rel(now) - this.openMove.startTick);
            this.openMove.dodged = true;
            this.openMove.dodgeReactionTicks = react;
            this.dodgeReactionTicks.add(react);
         }
      }

      void onEnemyHitPlayer(long now, float amount, boolean blocked, String moveId) {
         this.damageToPlayer += amount;
         if (this.firstHitTick < 0) {
            this.firstHitTick = this.rel(now);
         }

         if (CombatTelemetryRules.isKiting(this.lastDist, this.lastMovement)) {
            this.kiteHitsTaken++;
         }

         CombatTelemetry.OpenMove target = this.openMove;
         if (target != null || this.recentMove == null || now - this.recentMoveEndTick > 20L || !moveId.isEmpty() && !moveId.equals(this.recentMove.moveId)) {
            if (target != null) {
               target.hit = true;
               target.blocked |= blocked;
               target.damage += amount;
               target.endDist = this.lastDist;
               target.endSpeed = this.lastPlayerSpeed;
            }
         } else {
            if (!this.events.isEmpty()) {
               CombatTelemetryRules.MoveEvent prev = this.events.get(this.events.size() - 1);
               if (prev.option().equals(this.recentMove.option)) {
                  CombatTelemetryRules.Outcome out = CombatTelemetryRules.classifyMoveOutcome(true, blocked, false, false, false, prev.playerSpeedAtEnd());
                  this.events
                     .set(
                        this.events.size() - 1,
                        new CombatTelemetryRules.MoveEvent(
                           prev.startTick(),
                           this.rel(now),
                           prev.option(),
                           prev.moveId(),
                           prev.kind(),
                           prev.startDist(),
                           this.lastDist,
                           prev.playerSpeedAtEnd(),
                           out.reaction(),
                           out.reason(),
                           prev.dodgeReactionTicks(),
                           prev.damage() + amount
                        )
                     );
               }
            }
         }
      }

      void onSpellEnded(String moveId, boolean hitAny) {
         if (this.openMove != null && moveId.equals(this.openMove.moveId) && hitAny) {
            this.openMove.hit = true;
         }
      }

      void closeOpenMove(long now, boolean interrupted) {
         if (this.openMove != null) {
            CombatTelemetry.OpenMove m = this.openMove;
            this.openMove = null;
            boolean outRanged = !m.hit && m.endDist > m.maxReach + 1.25;
            CombatTelemetryRules.Outcome outcome = CombatTelemetryRules.classifyMoveOutcome(
               m.hit, m.blocked, m.dodged, interrupted && !m.hit, outRanged, m.endSpeed
            );
            this.events
               .add(
                  new CombatTelemetryRules.MoveEvent(
                     m.startTick,
                     this.rel(now),
                     m.option,
                     m.moveId,
                     m.kind,
                     m.startDist,
                     m.endDist,
                     m.endSpeed,
                     outcome.reaction(),
                     outcome.reason(),
                     m.dodgeReactionTicks,
                     m.damage
                  )
               );
            this.recentMove = m;
            this.recentMoveEndTick = now;
         }
      }

      CombatTelemetryRules.Finished finish(String outcome) {
         int duration = Math.max(1, (int)(this.lastTick - this.startTick));
         CombatTelemetryRules.FightMeta meta = new CombatTelemetryRules.FightMeta(
            this.fightId,
            this.recordedAt,
            this.kit,
            this.role,
            this.level,
            this.difficulty,
            outcome,
            duration,
            this.playerStartHp,
            this.lastPlayerHp,
            this.enemyStartHp,
            this.lastEnemyHp,
            this.damageToPlayer,
            this.damageToEnemy,
            this.firstHitTick
         );
         return new CombatTelemetryRules.Finished(
            meta,
            this.closeTicks,
            this.midTicks,
            this.farTicks,
            this.closingTicks,
            this.backTicks,
            this.strafeTicks,
            this.stillTicks,
            this.kiteTicks,
            this.kiteHitsTaken,
            this.dodgeReactionTicks,
            this.pauseGaps,
            this.events,
            this.timeline
         );
      }

      private int rel(long now) {
         return (int)Math.max(0L, now - this.startTick);
      }

      private static boolean isAttackOption(FighterDef.Option opt) {
         String k = opt.kind();
         return "combo".equals(k)
            || "cast".equals(k)
            || "charge".equals(k)
            || "gore".equals(k)
            || "pounce".equals(k)
            || "bite".equals(k)
            || "stomp".equals(k)
            || "throw".equals(k)
            || "beam".equals(k);
      }
   }

   private static final class OpenMove {
      final int startTick;
      final String option;
      final String moveId;
      final String kind;
      final double startDist;
      final double maxReach;
      double endDist;
      double endSpeed;
      boolean hit;
      boolean blocked;
      boolean dodged;
      boolean playerGuarded;
      int dodgeReactionTicks = -1;
      double damage;

      OpenMove(int startTick, String option, String moveId, String kind, double startDist, double maxReach) {
         this.startTick = startTick;
         this.option = option;
         this.moveId = moveId;
         this.kind = kind;
         this.startDist = startDist;
         this.maxReach = maxReach;
         this.endDist = startDist;
      }
   }
}
