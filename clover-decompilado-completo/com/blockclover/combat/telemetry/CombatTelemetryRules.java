package com.blockclover.combat.telemetry;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

public final class CombatTelemetryRules {
   public static final int SCHEMA_VERSION = 1;
   public static final double CLOSE_MAX = 3.5;
   public static final double MID_MAX = 9.0;
   public static final double KITE_MIN_DIST = 5.5;
   public static final double STILL_SPEED = 0.04;
   public static final double MOVING_SPEED = 0.08;
   public static final double RADIAL_THRESHOLD = 0.45;
   public static final int PAUSE_OVER_HALF_SEC_TICKS = 10;
   private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

   private CombatTelemetryRules() {
   }

   public static String distanceBand(double distance) {
      if (distance < 3.5) {
         return "close";
      } else {
         return distance <= 9.0 ? "mid" : "far";
      }
   }

   public static String movement(Vec3 enemyPos, Vec3 playerPos, Vec3 playerVel) {
      double vx = playerVel.x;
      double vz = playerVel.z;
      double speed = Math.hypot(vx, vz);
      if (speed < 0.04) {
         return "still";
      } else {
         double dx = enemyPos.x - playerPos.x;
         double dz = enemyPos.z - playerPos.z;
         double dist = Math.hypot(dx, dz);
         if (dist < 1.0E-4) {
            return "strafe";
         } else {
            double radial = (vx * dx + vz * dz) / (speed * dist);
            if (radial >= 0.45) {
               return "closing";
            } else {
               return radial <= -0.45 ? "back" : "strafe";
            }
         }
      }
   }

   public static double strafeSign(Vec3 enemyPos, Vec3 playerPos, Vec3 playerVel) {
      double vx = playerVel.x;
      double vz = playerVel.z;
      double speed = Math.hypot(vx, vz);
      if (speed < 0.04) {
         return 0.0;
      } else {
         double dx = enemyPos.x - playerPos.x;
         double dz = enemyPos.z - playerPos.z;
         double dist = Math.hypot(dx, dz);
         if (dist < 1.0E-4) {
            return 0.0;
         } else {
            double cross = (dx * vz - dz * vx) / (speed * dist);
            return Math.abs(cross) < 0.2 ? 0.0 : (cross > 0.0 ? 1.0 : -1.0);
         }
      }
   }

   public static boolean isKiting(double distance, String movement) {
      return "back".equals(movement) || distance >= 5.5 && !"closing".equals(movement);
   }

   public static CombatTelemetryRules.Outcome classifyMoveOutcome(
      boolean hit, boolean blocked, boolean dodged, boolean interrupted, boolean outRanged, double playerSpeed
   ) {
      if (hit && blocked) {
         return new CombatTelemetryRules.Outcome("blocked", "player_guarded");
      } else if (hit) {
         return new CombatTelemetryRules.Outcome("tanked", playerSpeed >= 0.08 ? "hit_moving" : "hit_still");
      } else if (interrupted) {
         return new CombatTelemetryRules.Outcome("interrupted", "enemy_stunned_or_cut");
      } else if (dodged) {
         return new CombatTelemetryRules.Outcome("dodged", "evaded_tell_or_dodge");
      } else {
         return outRanged
            ? new CombatTelemetryRules.Outcome("out_ranged", "player_outside_reach")
            : new CombatTelemetryRules.Outcome("missed_aim", playerSpeed >= 0.08 ? "missed_moving_target" : "missed_spread");
      }
   }

   public static String archetypeOf(String kitId, String role) {
      if (kitId != null && !kitId.isEmpty()) {
         return switch (kitId) {
            case "bandit", "bandit_leader" -> "brigand";
            case "road_bandit" -> !"flank".equals(role) && !"skirmisher".equals(role) ? ("caster".equals(role) ? "zoner" : "brigand") : "skirmisher";
            case "hage_may_asta", "asta", "hage_trial_knight", "temple_keeper", "temple_warden_blade" -> "duelist";
            case "yuno", "hage_camp_ember", "road_mage_fire", "road_mage_water" -> "zoner";
            case "hage_camp_gale", "road_mage_gale", "road_hunter" -> "skirmisher";
            case "portal_warden", "portal_sentry", "temple_watchman", "temple_warden_shield", "temple_warden_spear" -> "warden";
            case "chain_bandit" -> "revchi";
            default -> !kitId.contains("boar")
                  && !kitId.contains("wolf")
                  && !kitId.contains("bobcat")
                  && !kitId.contains("prowler")
                  && !kitId.contains("matriarch")
               ? "other"
               : "beast";
         };
      } else {
         return "other";
      }
   }

   public static JsonObject buildReport(
      CombatTelemetryRules.FightMeta meta,
      int closeTicks,
      int midTicks,
      int farTicks,
      int closingTicks,
      int backTicks,
      int strafeTicks,
      int stillTicks,
      int kiteTicks,
      int kiteHitsTaken,
      List<Integer> dodgeReactionTicks,
      List<Integer> pauseGaps,
      List<CombatTelemetryRules.MoveEvent> events,
      List<CombatTelemetryRules.TimelinePoint> timeline
   ) {
      JsonObject root = new JsonObject();
      root.addProperty("schemaVersion", 1);
      root.addProperty("fightId", meta.fightId());
      root.addProperty("recordedAt", meta.recordedAt());
      root.addProperty("kit", meta.kit());
      root.addProperty("role", meta.role());
      root.addProperty("archetype", archetypeOf(meta.kit(), meta.role()));
      root.addProperty("level", meta.level());
      root.addProperty("difficulty", meta.difficulty());
      root.addProperty("outcome", meta.outcome());
      root.addProperty("durationTicks", meta.durationTicks());
      root.addProperty("durationSeconds", r2(meta.durationTicks() / 20.0));
      JsonObject hp = new JsonObject();
      hp.addProperty("playerStart", r2(meta.playerStartHp()));
      hp.addProperty("playerEnd", r2(meta.playerEndHp()));
      hp.addProperty("enemyStart", r2(meta.enemyStartHp()));
      hp.addProperty("enemyEnd", r2(meta.enemyEndHp()));
      hp.addProperty("damageToPlayer", r2(meta.damageDealtToPlayer()));
      hp.addProperty("damageToEnemy", r2(meta.damageDealtToEnemy()));
      root.add("health", hp);
      int distTotal = Math.max(1, closeTicks + midTicks + farTicks);
      JsonObject bands = new JsonObject();
      bands.addProperty("close", r3((double)closeTicks / distTotal));
      bands.addProperty("mid", r3((double)midTicks / distTotal));
      bands.addProperty("far", r3((double)farTicks / distTotal));
      bands.addProperty("closeTicks", closeTicks);
      bands.addProperty("midTicks", midTicks);
      bands.addProperty("farTicks", farTicks);
      root.add("distanceBands", bands);
      int moveTotal = Math.max(1, closingTicks + backTicks + strafeTicks + stillTicks);
      JsonObject move = new JsonObject();
      move.addProperty("closing", r3((double)closingTicks / moveTotal));
      move.addProperty("back", r3((double)backTicks / moveTotal));
      move.addProperty("strafe", r3((double)strafeTicks / moveTotal));
      move.addProperty("still", r3((double)stillTicks / moveTotal));
      root.add("movement", move);
      double kiteShare = (double)kiteTicks / moveTotal;
      double kiteSuccess = kiteTicks == 0 ? 0.0 : Math.max(0.0, 1.0 - kiteHitsTaken * 0.25);
      JsonObject kiting = new JsonObject();
      kiting.addProperty("kiteShare", r3(kiteShare));
      kiting.addProperty("kiteTicks", kiteTicks);
      kiting.addProperty("kiteHitsTaken", kiteHitsTaken);
      kiting.addProperty("kiteSuccess", r3(kiteSuccess));
      root.add("kiting", kiting);
      JsonObject dodge = new JsonObject();
      dodge.addProperty("dodges", dodgeReactionTicks.size());
      if (dodgeReactionTicks.isEmpty()) {
         dodge.addProperty("avgReactionTicks", 0.0);
         dodge.addProperty("minReactionTicks", 0);
         dodge.addProperty("maxReactionTicks", 0);
      } else {
         double avg = dodgeReactionTicks.stream().mapToInt(Integer::intValue).average().orElse(0.0);
         int min = dodgeReactionTicks.stream().mapToInt(Integer::intValue).min().orElse(0);
         int max = dodgeReactionTicks.stream().mapToInt(Integer::intValue).max().orElse(0);
         dodge.addProperty("avgReactionTicks", r2(avg));
         dodge.addProperty("minReactionTicks", min);
         dodge.addProperty("maxReactionTicks", max);
      }

      root.add("dodgeTiming", dodge);
      JsonObject pauses = new JsonObject();
      pauses.addProperty("count", pauseGaps.size());
      if (pauseGaps.isEmpty()) {
         pauses.addProperty("avgTicks", 0.0);
         pauses.addProperty("maxTicks", 0);
         pauses.addProperty("overHalfSecCount", 0);
      } else {
         double avg = pauseGaps.stream().mapToInt(Integer::intValue).average().orElse(0.0);
         int max = pauseGaps.stream().mapToInt(Integer::intValue).max().orElse(0);
         long over = pauseGaps.stream().filter(t -> t >= 10).count();
         pauses.addProperty("avgTicks", r2(avg));
         pauses.addProperty("maxTicks", max);
         pauses.addProperty("overHalfSecCount", over);
      }

      root.add("pauseGaps", pauses);
      int movingAttempts = 0;
      int movingHits = 0;
      int totalAttempts = 0;
      int totalHits = 0;
      Map<String, CombatTelemetryRules.MoveAgg> byMove = new LinkedHashMap<>();

      for (CombatTelemetryRules.MoveEvent e : events) {
         totalAttempts++;
         boolean landed = "tanked".equals(e.reaction()) || "blocked".equals(e.reaction());
         boolean moving = e.playerSpeedAtEnd() >= 0.08;
         if (landed) {
            totalHits++;
         }

         if (moving) {
            movingAttempts++;
            if (landed) {
               movingHits++;
            }
         }

         CombatTelemetryRules.MoveAgg agg = byMove.computeIfAbsent(e.option(), k -> new CombatTelemetryRules.MoveAgg());
         agg.attempts++;
         if (moving) {
            agg.movingAttempts++;
            if (landed) {
               agg.movingHits++;
            }
         }

         String p = e.reaction();
         switch (p) {
            case "tanked":
               agg.tanked++;
               break;
            case "blocked":
               agg.blocked++;
               break;
            case "dodged":
               agg.dodged++;
               break;
            case "out_ranged":
               agg.outRanged++;
               break;
            case "interrupted":
               agg.interrupted++;
               break;
            default:
               agg.missedAim++;
         }
      }

      JsonObject targeting = new JsonObject();
      targeting.addProperty("attempts", totalAttempts);
      targeting.addProperty("hits", totalHits);
      targeting.addProperty("hitRate", r3(totalAttempts == 0 ? 0.0 : (double)totalHits / totalAttempts));
      targeting.addProperty("movingAttempts", movingAttempts);
      targeting.addProperty("movingHits", movingHits);
      targeting.addProperty("movingHitRate", r3(movingAttempts == 0 ? 0.0 : (double)movingHits / movingAttempts));
      targeting.addProperty("timeToFirstHitSeconds", meta.firstHitTick() < 0 ? -1.0 : r2(meta.firstHitTick() / 20.0));
      root.add("targeting", targeting);
      JsonObject movesObj = new JsonObject();
      byMove.forEach((opt, agg) -> {
         JsonObject m = new JsonObject();
         int hits = agg.tanked + agg.blocked;
         m.addProperty("attempts", agg.attempts);
         m.addProperty("hit", hits);
         m.addProperty("tanked", agg.tanked);
         m.addProperty("blocked", agg.blocked);
         m.addProperty("dodged", agg.dodged);
         m.addProperty("outRanged", agg.outRanged);
         m.addProperty("missedAim", agg.missedAim);
         m.addProperty("interrupted", agg.interrupted);
         m.addProperty("hitRate", r3(agg.attempts == 0 ? 0.0 : (double)hits / agg.attempts));
         m.addProperty("movingAttempts", agg.movingAttempts);
         m.addProperty("movingHits", agg.movingHits);
         m.addProperty("movingHitRate", r3(agg.movingAttempts == 0 ? 0.0 : (double)agg.movingHits / agg.movingAttempts));
         movesObj.add(opt, m);
      });
      root.add("moves", movesObj);
      JsonArray eventArr = new JsonArray();

      for (CombatTelemetryRules.MoveEvent e : events) {
         JsonObject o = new JsonObject();
         o.addProperty("startTick", e.startTick());
         o.addProperty("endTick", e.endTick());
         o.addProperty("option", e.option());
         if (!e.moveId().isEmpty()) {
            o.addProperty("moveId", e.moveId());
         }

         o.addProperty("kind", e.kind());
         o.addProperty("startDist", r2(e.startDist()));
         o.addProperty("endDist", r2(e.endDist()));
         o.addProperty("playerSpeed", r3(e.playerSpeedAtEnd()));
         o.addProperty("reaction", e.reaction());
         o.addProperty("reason", e.reason());
         if (e.dodgeReactionTicks() >= 0) {
            o.addProperty("dodgeReactionTicks", e.dodgeReactionTicks());
         }

         if (e.damage() > 0.0) {
            o.addProperty("damage", r2(e.damage()));
         }

         eventArr.add(o);
      }

      root.add("events", eventArr);
      JsonArray timeArr = new JsonArray();

      for (CombatTelemetryRules.TimelinePoint p : timeline) {
         JsonObject ox = new JsonObject();
         ox.addProperty("t", p.tick());
         ox.addProperty("d", r2(p.distance()));
         ox.addProperty("band", p.band());
         ox.addProperty("move", p.movement());
         ox.addProperty("spd", r3(p.speed()));
         if (p.strafeSign() != 0.0) {
            ox.addProperty("strafe", p.strafeSign() > 0.0 ? 1 : -1);
         }

         if (p.dodge()) {
            ox.addProperty("dodge", true);
         }

         if (p.guard()) {
            ox.addProperty("guard", true);
         }

         if (p.cast()) {
            ox.addProperty("cast", true);
         }

         if (p.swing()) {
            ox.addProperty("swing", true);
         }

         ox.addProperty("pHp", r2(p.playerHp()));
         ox.addProperty("eHp", r2(p.enemyHp()));
         if (!p.enemyOption().isEmpty()) {
            ox.addProperty("opt", p.enemyOption());
            ox.addProperty("phase", p.enemyPhase());
         }

         timeArr.add(ox);
      }

      root.add("timeline", timeArr);
      return root;
   }

   public static String toPrettyJson(JsonObject report) {
      return PRETTY.toJson(report) + "\n";
   }

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static double r3(double v) {
      return Math.round(v * 1000.0) / 1000.0;
   }

   public record FightMeta(
      String fightId,
      String recordedAt,
      String kit,
      String role,
      int level,
      String difficulty,
      String outcome,
      int durationTicks,
      double playerStartHp,
      double playerEndHp,
      double enemyStartHp,
      double enemyEndHp,
      double damageDealtToPlayer,
      double damageDealtToEnemy,
      int firstHitTick
   ) {
   }

   record Finished(
      CombatTelemetryRules.FightMeta meta,
      int closeTicks,
      int midTicks,
      int farTicks,
      int closingTicks,
      int backTicks,
      int strafeTicks,
      int stillTicks,
      int kiteTicks,
      int kiteHitsTaken,
      List<Integer> dodgeReactionTicks,
      List<Integer> pauseGaps,
      List<CombatTelemetryRules.MoveEvent> events,
      List<CombatTelemetryRules.TimelinePoint> timeline
   ) {
      Finished(
         CombatTelemetryRules.FightMeta meta,
         int closeTicks,
         int midTicks,
         int farTicks,
         int closingTicks,
         int backTicks,
         int strafeTicks,
         int stillTicks,
         int kiteTicks,
         int kiteHitsTaken,
         List<Integer> dodgeReactionTicks,
         List<Integer> pauseGaps,
         List<CombatTelemetryRules.MoveEvent> events,
         List<CombatTelemetryRules.TimelinePoint> timeline
      ) {
         dodgeReactionTicks = List.copyOf(dodgeReactionTicks);
         pauseGaps = List.copyOf(pauseGaps);
         events = List.copyOf(events);
         timeline = List.copyOf(timeline);
         this.meta = meta;
         this.closeTicks = closeTicks;
         this.midTicks = midTicks;
         this.farTicks = farTicks;
         this.closingTicks = closingTicks;
         this.backTicks = backTicks;
         this.strafeTicks = strafeTicks;
         this.stillTicks = stillTicks;
         this.kiteTicks = kiteTicks;
         this.kiteHitsTaken = kiteHitsTaken;
         this.dodgeReactionTicks = dodgeReactionTicks;
         this.pauseGaps = pauseGaps;
         this.events = events;
         this.timeline = timeline;
      }

      String json() {
         return CombatTelemetryRules.toPrettyJson(
            CombatTelemetryRules.buildReport(
               this.meta,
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
            )
         );
      }
   }

   private static final class MoveAgg {
      int attempts;
      int tanked;
      int blocked;
      int dodged;
      int outRanged;
      int missedAim;
      int interrupted;
      int movingAttempts;
      int movingHits;
   }

   public record MoveEvent(
      int startTick,
      int endTick,
      String option,
      String moveId,
      String kind,
      double startDist,
      double endDist,
      double playerSpeedAtEnd,
      String reaction,
      String reason,
      int dodgeReactionTicks,
      double damage
   ) {
   }

   public record Outcome(String reaction, String reason) {
   }

   public record TimelinePoint(
      int tick,
      double distance,
      String band,
      String movement,
      double speed,
      double strafeSign,
      boolean dodge,
      boolean guard,
      boolean cast,
      boolean swing,
      double playerHp,
      double enemyHp,
      String enemyOption,
      String enemyPhase
   ) {
   }
}
