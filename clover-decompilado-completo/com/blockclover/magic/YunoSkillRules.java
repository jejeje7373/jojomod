package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class YunoSkillRules {
   public static final String BOOK = "yuno";
   public static final String NEEDLE_POINT = "needle_point";
   public static final String BACK_TO_THE_WIND = "back_to_the_wind";
   public static final String LINGERING_GALE = "lingering_gale";
   public static final String TAILWIND_STEP = "tailwind_step";
   public static final String SECOND_TURN = "second_turn";
   public static final String WATCH_MY_BACK = "watch_my_back";
   public static final String FALLING_GALE = "falling_gale";
   public static final String RISING_CURRENT = "rising_current";
   public static final String FOLLOW_THE_DRAFT = "follow_the_draft";
   public static final String SWEEPING_SLEEVES = "sweeping_sleeves";
   public static final String HONING_WIND = "honing_wind";
   public static final String RETURNING_CRESCENT = "returning_crescent";
   public static final String CLIP_THE_GRASS = "clip_the_grass";
   public static final String BROAD_CRESCENT = "broad_crescent";
   public static final String HAWK_ALONE = "hawk_alone";
   public static final String SWIFT_DESCENT = "swift_descent";
   public static final String HUNTED_PREY = "hunted_prey";
   public static final String WINDWARD_FRIEND = "windward_friend";
   public static final String A_SINGLE_FEATHER = "a_single_feather";
   public static final String SHEPHERDS_WIND = "shepherds_wind";
   public static final String HOOK_TORNADO_DAMAGE = "tornado_damage";
   public static final String HOOK_TORNADO_RECOVERY = "tornado_recovery";
   public static final String HOOK_TORNADO_DURATION = "tornado_duration";
   public static final String HOOK_TORNADO_CONTACT = "tornado_contact";
   public static final String HOOK_TORNADO_COMMIT = "tornado_commit";
   public static final String HOOK_TORNADO_GEOMETRY = "tornado_geometry";
   public static final String HOOK_CRESCENT_DAMAGE = "crescent_damage";
   public static final String HOOK_CRESCENT_MOTION = "crescent_motion";
   public static final String HOOK_CRESCENT_LAUNCH = "crescent_launch";
   public static final String HOOK_HAWK_IMPACT = "hawk_impact";
   public static final String HOOK_HAWK_RECOVERY = "hawk_recovery";
   public static final String CUE_FOCUSED_CUT = "focused_cut";
   public static final String CUE_SPLIT_CUT = "split_cut";
   public static final String CUE_EXTENDED_CONTACT = "extended_contact";
   public static final String CUE_CASTER_HEEL_WASH = "caster_heel_wash";
   public static final String CUE_ALLY_HEEL_WASH = "ally_heel_wash";
   public static final String CUE_CASTER_HEEL_CURL = "caster_heel_curl";
   public static final String CUE_ALLY_HEEL_CURL = "ally_heel_curl";
   public static final String CUE_COMPANION_WIND = "companion_wind";
   public static final int TORNADO_TELL_START = 9;
   public static final int TORNADO_PLANT_FROM = 14;
   public static final int TORNADO_PLANT_TO = 24;
   public static final int TORNADO_RISE = 24;
   public static final int TORNADO_END = 54;
   public static final int TORNADO_OUT = 30;
   public static final int TORNADO_LIFE = 44;
   public static final int PULSE_GAP = 11;
   public static final int TORNADO_BASE_PULSES_PER_FOE = 3;
   public static final int TORNADO_HOLD_FROM = 11;
   public static final int TORNADO_HOLD_TICKS = 4;
   public static final int TORNADO_WALL_HOLD_END = 28;
   public static final int TORNADO_WALL_LOOP_FROM = 8;
   public static final int TORNADO_WALL_LOOP_TICKS = 20;
   public static final List<String> TORNADO_WALL_LAYERS = List.of(
      "tornado", "gale", "swirl", "yw_wide_tornado", "yw_wide_gale", "yw_wide_swirl", "shed_chips", "blow_dust"
   );
   public static final double TORNADO_BASE_DAMAGE = 6.0;
   public static final double TORNADO_GROUND_RADIUS = 1.32;
   public static final double TORNADO_BASE_SLOPE = 0.45;
   public static final double TORNADO_BASE_FLARE = 0.9;
   public static final double TORNADO_FULL_HEIGHT = 7.5;
   public static final double TORNADO_RISE_TICKS = 8.0;
   public static final int CRESCENT_TRAVEL = 14;
   public static final int[] CRESCENT_LAUNCH = new int[]{0, 4, 8, 12};
   public static final int CRESCENT_FLY = 7;
   public static final int CRESCENT_END = 50;
   public static final double CRESCENT_RANGE = 14.0;
   public static final double CRESCENT_GRAZE = 0.9;
   public static final double CRESCENT_SOLO_DAMAGE = 4.0;
   public static final double CRESCENT_PAIR_DAMAGE = 7.0;
   public static final int RETURN_PACKET = 4;
   public static final int HORIZON_IMPACT_TICKS = 12;
   public static final int FOLD_TICKS = 17;
   public static final int SPLIT_TICKS = 11;
   public static final int HAWK_LAUNCH = 38;
   public static final int HAWK_IMPACT = 45;
   public static final int HAWK_LAND = 56;
   public static final double HAWK_BASE_DAMAGE = 13.0;
   public static final double HAWK_PATH_RADIUS = 0.95;
   public static final double HAWK_SPLASH_RADIUS = 2.1;
   public static final double HAWK_SPLASH_BASE = -1.4;
   public static final double HAWK_SPLASH_HEIGHT = 2.8;
   public static final int LEAF_FLIGHT_TICKS = 9;
   public static final int HEEL_FADE_TICKS = 3;
   public static final int MARK_WIDTH = 24;
   public static final int MARK_HEIGHT = 32;
   public static final double VANILLA_WALK_SPEED = 4.317;
   public static final double VANILLA_SPRINT_SPEED = 5.612;
   public static final List<String> ALL_NODES = List.of(
      "needle_point",
      "back_to_the_wind",
      "lingering_gale",
      "tailwind_step",
      "second_turn",
      "watch_my_back",
      "falling_gale",
      "rising_current",
      "follow_the_draft",
      "sweeping_sleeves",
      "honing_wind",
      "returning_crescent",
      "clip_the_grass",
      "broad_crescent",
      "hawk_alone",
      "swift_descent",
      "hunted_prey",
      "windward_friend",
      "a_single_feather",
      "shepherds_wind"
   );
   public static final List<String> ALL_HOOKS = List.of(
      "tornado_damage",
      "tornado_recovery",
      "tornado_duration",
      "tornado_contact",
      "tornado_commit",
      "tornado_geometry",
      "crescent_damage",
      "crescent_motion",
      "crescent_launch",
      "hawk_impact",
      "hawk_recovery"
   );
   public static final YunoSkillRules.BaseMovement SWIFT_DESCENT_FREE = new YunoSkillRules.BaseMovement("free", 1.0, true, false);

   private YunoSkillRules() {
   }

   public static float damageBeforeFocus(double base, double total, double moveScale, double focus) {
      return (float)(base * moveScale + (total - base) / Math.max(1.0E-6, focus));
   }

   public static double mcYawToLabYaw(float mcYawDeg) {
      return Math.toRadians(mcYawDeg - 180.0);
   }

   public static double clamp(double v, double lo, double hi) {
      return Math.max(lo, Math.min(hi, v));
   }

   public static double distance(double[] a, double[] b) {
      return hypot3(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
   }

   public static double hypot3(double x, double y, double z) {
      return Math.sqrt(x * x + y * y + z * z);
   }

   public static double[] direction(double[] a, double[] b) {
      double dx = b[0] - a[0];
      double dy = b[1] - a[1];
      double dz = b[2] - a[2];
      double len = hypot3(dx, dy, dz);
      return len > 0.0 ? new double[]{dx / len, dy / len, dz / len} : new double[]{0.0, 0.0, -1.0};
   }

   public static double dot3(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   public static boolean isWalkingSideways(double x, double z, double labYawRad) {
      double side = x * Math.cos(labYawRad) + z * Math.sin(labYawRad);
      return Math.abs(side) > 1.0E-6;
   }

   public static boolean isWalkingBackward(double x, double z, double labYawRad) {
      double back = z * Math.cos(labYawRad) - x * Math.sin(labYawRad);
      return back > 1.0E-6;
   }

   public static int tornadoEruptEarlier(YunoSkillRules.Resolved r, boolean present) {
      return present && r.risingCurrent ? r.risingEruptionTicksEarlier : 0;
   }

   public static int tornadoExtraTicks(YunoSkillRules.Resolved r, boolean present) {
      return present && r.lingeringGale ? r.lingeringExtraTicks : 0;
   }

   public static int tornadoRise(YunoSkillRules.Resolved r, boolean present) {
      return 24 - tornadoEruptEarlier(r, present);
   }

   public static int tornadoEnd(YunoSkillRules.Resolved r, boolean present) {
      return tornadoRise(r, present) + 30 + tornadoExtraTicks(r, present);
   }

   public static int tornadoGoneAt(YunoSkillRules.Resolved r, boolean present) {
      return tornadoRise(r, present) + 44 + tornadoExtraTicks(r, present);
   }

   public static int maxPulsesPerFoe(YunoSkillRules.Resolved r, boolean present) {
      return 3 + (present && r.lingeringGale ? r.lingeringExtraPulsesPerFoe : 0);
   }

   public static boolean canPulse(YunoSkillRules.CastState state, YunoSkillRules.Resolved r, String targetId, int tick) {
      Integer last = state.lastHits.get(targetId);
      return state.pulseCounts.getOrDefault(targetId, 0) < maxPulsesPerFoe(r, !state.suspended) && (last == null || tick - last >= 11);
   }

   public static double tornadoPoseTick(double t, int eruptEarlier) {
      return eruptEarlier > 0 && t >= 11.0 ? t + Math.min(eruptEarlier, 4) : t;
   }

   public static double tornadoLayerTick(double t, int eruptEarlier, int extraTicks, String layerId) {
      double tau = t - (24 - eruptEarlier);
      if (tau < 0.0) {
         return -1.0;
      } else {
         int extra = TORNADO_WALL_LAYERS.contains(layerId) ? extraTicks : 0;
         if (extra > 0 && tau >= 28.0 && tau < 28 + extra) {
            return 32.0 + (tau - 28.0) % 20.0;
         } else {
            double mapped = extra > 0 && tau >= 28 + extra ? tau - extra : tau;
            return 24.0 + mapped;
         }
      }
   }

   public static CloverTargetLift tornadoCaptureLift(int rise, int tornadoEnd, int tick) {
      if (tick < rise + 30) {
         return new CloverTargetLift(rise + 4, rise + 30, rise + 48, 4.5, 3.0, 0.35, "inout", new double[]{2.0, 1.5, -4.0});
      } else {
         int to = Math.min(tick + 10, tornadoEnd);
         return new CloverTargetLift(tick, to, to + 14, 3.0, 1.5, 0.35, "inout", new double[]{1.5, 1.0, -2.5});
      }
   }

   public static double tornadoRadiusScale(YunoSkillRules.Resolved r, boolean present) {
      return present && r.shepherdsWind && r.shepherdsRadiusPct > 0.0 ? r.shepherdsRadiusPct / 100.0 : 1.0;
   }

   public static double tornadoLiftScale(YunoSkillRules.Resolved r, boolean present) {
      return present && r.shepherdsWind && r.shepherdsLiftPct > 0.0 ? r.shepherdsLiftPct / 100.0 : 1.0;
   }

   public static void onTornadoErupt(YunoSkillRules.CastState state, YunoSkillRules.Resolved r, double[] columnFeet, int tick) {
      boolean present = !state.suspended;
      state.columnFeet = (double[])columnFeet.clone();
      state.carryScale = tornadoLiftScale(r, present);
      state.radiusScale = tornadoRadiusScale(r, present);
      if (present && r.tailwindStep) {
         state.tailUntil = tick + r.tailwindDurationTicks;
      }
   }

   public static YunoSkillRules.Column tornadoColumn(YunoSkillRules.CastState state, YunoSkillRules.Resolved r, double[] fallbackFeet, int tick) {
      boolean present = !state.suspended;
      int rise = tornadoRise(r, present);
      int end = tornadoEnd(r, present);
      double scale = state.radiusScale != null ? state.radiusScale : tornadoRadiusScale(r, present);
      double liftScale = state.carryScale != null ? state.carryScale : tornadoLiftScale(r, present);
      double[] feet = state.columnFeet != null ? state.columnFeet : fallbackFeet;
      double height = 7.5 * clamp((tick - rise + 1) / 8.0, 0.0, 1.0);
      boolean active = tick >= rise && tick <= end;
      boolean tell = tick >= 9 && tick < rise;
      return new YunoSkillRules.Column(
         (double[])feet.clone(), 7.5, end, tornadoGoneAt(r, present), 1.32 * scale, 0.45 * scale, 0.9 * scale, scale, liftScale, height, active, tell
      );
   }

   public static boolean columnTouches(YunoSkillRules.Column column, double[] feet, double width, double height) {
      double half = width / 2.0;
      double minX = feet[0] - half;
      double maxX = feet[0] + half;
      double minY = feet[1];
      double maxY = feet[1] + height;
      double minZ = feet[2] - half;
      double maxZ = feet[2] + half;
      double cx = column.feet[0];
      double cy = column.feet[1];
      double cz = column.feet[2];
      if (column.active && !(minY > cy + column.height) && !(maxY < cy - 0.5)) {
         double p = clamp((Math.min(maxY, cy + column.height) - cy) / column.fullHeight, 0.0, 1.0);
         double r = column.radius + column.slope * p + column.flare * p * p;
         double dx = cx - clamp(cx, minX, maxX);
         double dz = cz - clamp(cz, minZ, maxZ);
         return Math.hypot(dx, dz) <= r + 1.0E-9;
      } else {
         return false;
      }
   }

   public static int compareTornadoTargets(double colX, double colZ, String aId, double aX, double aZ, String bId, double bX, double bZ) {
      int cmp = Double.compare(Math.hypot(aX - colX, aZ - colZ), Math.hypot(bX - colX, bZ - colZ));
      return cmp != 0 ? cmp : aId.compareTo(bId);
   }

   public static boolean hasMark(YunoSkillRules.CastState state, String leaf, String target, int tick) {
      for (YunoSkillRules.Mark m : state.marks) {
         if (m.leaf.equals(leaf) && m.target.equals(target) && tick >= m.start && tick < m.until) {
            return true;
         }
      }

      return false;
   }

   public static YunoSkillRules.TornadoHitResult resolveTornadoHit(
      YunoSkillRules.CastState state,
      YunoSkillRules.Resolved r,
      String targetId,
      int tick,
      @Nullable YunoSkillRules.AllyCandidate nearestFriendAlly,
      boolean hunted
   ) {
      boolean present = !state.suspended;
      List<YunoSkillRules.Bonus> bonuses = new ArrayList<>(3);
      boolean firstInCast = state.first == null;
      if (firstInCast) {
         state.first = targetId;
         if (present && r.needlePoint) {
            bonuses.add(new YunoSkillRules.Bonus("needle_point", r.needleBonusHp));
         }
      }

      if (present && r.secondTurn && !state.second) {
         Integer prev = state.lastHits.get(targetId);
         int count = prev != null && prev == tick - 11 ? state.consecutivePulses.getOrDefault(targetId, 0) + 1 : 1;
         state.consecutivePulses.put(targetId, count);
         if (count == r.secondPulseNumber) {
            bonuses.add(new YunoSkillRules.Bonus("second_turn", r.secondBonusHp));
            state.second = true;
         }
      }

      if (present && r.huntedPrey && hunted) {
         bonuses.add(new YunoSkillRules.Bonus("hunted_prey", r.huntedBonusHp));
      }

      state.pulseCounts.merge(targetId, 1, Integer::sum);
      state.lastHits.put(targetId, tick);
      state.tornadoHits.put(targetId, tick);
      String friendId = null;
      int friendUntil = -1;
      if (present && r.windwardFriend && state.friend == null && nearestFriendAlly != null) {
         state.friend = nearestFriendAlly.id;
         state.friendUntil = tick + r.windwardDurationTicks;
         friendId = state.friend;
         friendUntil = state.friendUntil;
      }

      return new YunoSkillRules.TornadoHitResult(6.0, List.copyOf(bonuses), total(6.0, bonuses), firstInCast, friendId, friendUntil);
   }

   public static boolean companionWindOpen(
      YunoSkillRules.Resolved r,
      boolean present,
      @Nullable YunoSkillRules.Column column,
      boolean caught,
      boolean airborne,
      @Nullable Integer landedAt,
      int tick
   ) {
      if (!present || !r.watchMyBack || column == null || !caught) {
         return false;
      } else {
         return landedAt != null ? tick < landedAt + r.watchAfterLandTicks : column.active || airborne;
      }
   }

   public static boolean companionWindOpen(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, boolean present, @Nullable YunoSkillRules.Column column, String foeId, int tick
   ) {
      return companionWindOpen(
         r,
         present,
         column,
         state.pulseCounts.getOrDefault(foeId, 0) > 0,
         state.liftedAt.containsKey(foeId) && !state.landed.contains(foeId),
         state.landedAt.get(foeId),
         tick
      );
   }

   public static double companionWindMul(YunoSkillRules.Resolved r, boolean present, @Nullable YunoSkillRules.Column column, double[] allyFeet, boolean foeOpen) {
      if (present && r.watchMyBack && column != null && foeOpen) {
         double reach = Math.hypot(allyFeet[0] - column.feet[0], allyFeet[2] - column.feet[2]);
         return reach <= r.watchAllyRadiusBlocks + 1.0E-9 ? 1.0 + r.watchAllyDamagePct / 100.0 : 1.0;
      } else {
         return 1.0;
      }
   }

   public static double fallingGaleLanding(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, String targetId, int tick, boolean airborne, boolean grounded, boolean alive, boolean blocked
   ) {
      if (airborne) {
         state.liftedAt.putIfAbsent(targetId, tick);
         return 0.0;
      } else {
         Integer lifted = state.liftedAt.get(targetId);
         if (lifted != null && !state.landed.contains(targetId) && grounded) {
            state.landed.add(targetId);
            state.landedAt.put(targetId, tick);
            return alive && !state.suspended && r.fallingGale && !blocked && tick - lifted <= r.fallingWindowTicks ? r.fallingLandBonusHp : 0.0;
         } else {
            return 0.0;
         }
      }
   }

   public static double crescentRange(YunoSkillRules.Resolved r, boolean present, int packet) {
      return 14.0 + (packet == 3 && present && r.clipTheGrass ? r.clipReachBlocks : 0.0);
   }

   public static double crescentRadius(YunoSkillRules.Resolved r, boolean present, int packet) {
      return packet == 3 && present && r.broadCrescent ? r.broadPairWidthBlocks : 0.9;
   }

   public static double crescentBaseDamage(YunoSkillRules.Resolved r, int packet) {
      return packet == 4 ? r.returningDamageHp : (packet == 3 ? 7.0 : 4.0);
   }

   public static void commitCrossedPair(YunoSkillRules.CastState state, double[] from, double[] dir, double intended, double radius, int tick) {
      state.pairCommit = new YunoSkillRules.PairCommit((double[])from.clone(), (double[])dir.clone(), intended, radius, tick);
   }

   public static boolean tryLaunchReturn(YunoSkillRules.CastState state, YunoSkillRules.Resolved r, int tick) {
      YunoSkillRules.PairCommit pair = state.pairCommit;
      if (!state.suspended && r.returningCrescent && pair != null && !state.returnLaunched && tick == pair.launch + r.returningDelayTicks) {
         state.returnLaunched = true;
         return true;
      } else {
         return false;
      }
   }

   public static void recordCrescentMiss(YunoSkillRules.CastState state, int packet) {
      if (packet >= 0 && packet < 3) {
         state.solo[packet] = null;
      }
   }

   public static boolean honingAtCap(YunoSkillRules.Resolved r, double honingBonus) {
      return honingBonus >= r.honingMaxBonusHp - 1.0E-6;
   }

   public static YunoSkillRules.CrescentHitResult resolveCrescentHit(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, int packet, String targetId, double travelDistance, int tick, boolean hunted
   ) {
      boolean present = !state.suspended;
      state.volleyHits++;
      List<YunoSkillRules.Bonus> bonuses = new ArrayList<>(4);
      Integer lastTornado = state.tornadoHits.get(targetId);
      if (packet < 4
         && present
         && r.followTheDraft
         && !state.draft
         && lastTornado != null
         && tick - lastTornado >= 0
         && tick - lastTornado <= r.draftWindowTicks) {
         bonuses.add(new YunoSkillRules.Bonus("follow_the_draft", r.draftBonusHp));
         state.draft = true;
      }

      int priorHits = state.honingHits.getOrDefault(targetId, 0);
      if (present && r.honingWind && priorHits > 0) {
         bonuses.add(new YunoSkillRules.Bonus("honing_wind", Math.min(r.honingMaxBonusHp, priorHits * r.honingBonusPerHitHp)));
      }

      state.honingHits.put(targetId, priorHits + 1);
      if (present && r.huntedPrey && hunted) {
         bonuses.add(new YunoSkillRules.Bonus("hunted_prey", r.huntedBonusHp));
      }

      String convergence = null;
      if (packet < 3) {
         state.solo[packet] = targetId;
      } else if (present && r.aSingleFeather) {
         boolean hitBoth = targetId.equals(state.solo[1]) && targetId.equals(state.solo[2]);
         bonuses.add(new YunoSkillRules.Bonus("a_single_feather", hitBoth ? r.convergenceBonusHp : -r.convergenceSplitLossHp));
         if (packet == 3) {
            convergence = hitBoth ? "focused_cut" : "split_cut";
         }
      }

      boolean horizonContact = packet == 3 && present && r.clipTheGrass && travelDistance > 14.0000001;
      double base = crescentBaseDamage(r, packet);
      return new YunoSkillRules.CrescentHitResult(base, List.copyOf(bonuses), total(base, bonuses), convergence, horizonContact);
   }

   @Nullable
   public static String gatheringOutcome(YunoSkillRules.CastState state, YunoSkillRules.Resolved r, @Nullable String aheadTargetId) {
      if (!state.suspended && r.aSingleFeather && aheadTargetId != null) {
         return aheadTargetId.equals(state.solo[1]) && aheadTargetId.equals(state.solo[2]) ? "focused_cut" : "split_cut";
      } else {
         return null;
      }
   }

   public static YunoSkillRules.HawkHitResult resolveHawkHit(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, String targetId, boolean otherHostileWithinRadius, @Nullable String aimedTargetId, int tick
   ) {
      boolean present = !state.suspended;
      state.hawkVictims.add(targetId);
      if (targetId.equals(aimedTargetId)) {
         state.aimedHit = true;
      }

      List<YunoSkillRules.Bonus> bonuses = present && r.hawkAlone && !otherHostileWithinRadius
         ? List.of(new YunoSkillRules.Bonus("hawk_alone", r.hawkAloneBonusHp))
         : List.of();
      int huntedUntil = -1;
      if (present && r.huntedPrey) {
         huntedUntil = Math.max(tick, 56) + r.huntedWindowTicks;
         putMark(state, targetId, "hunted_prey", tick, huntedUntil - tick);
      }

      return new YunoSkillRules.HawkHitResult(13.0, bonuses, total(13.0, bonuses), huntedUntil);
   }

   public static int hawkFreeTick(YunoSkillRules.Resolved r, boolean present) {
      return 56 - (present && r.swiftDescent ? r.swiftFreeTicksEarlier : 0);
   }

   public static boolean tryArmYieldingBreeze(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, int tick, boolean alive, boolean groundWalk, boolean movingBackward
   ) {
      if (alive && !state.suspended && r.backToTheWind && tick >= tornadoRise(r, true) && !state.guarded && state.backUntil < 0 && groundWalk && movingBackward
         )
       {
         state.backUntil = tick + r.backWindowTicks;
         return true;
      } else {
         return false;
      }
   }

   public static double applyYieldingBreeze(
      YunoSkillRules.CastState state, YunoSkillRules.Resolved r, int tick, boolean hostile, boolean physical, double damage
   ) {
      if (!state.suspended && r.backToTheWind && hostile && physical && damage > 0.0 && !state.guarded && tick < state.backUntil) {
         state.guarded = true;
         return 1.0 - r.backReducePct / 100.0;
      } else {
         return 1.0;
      }
   }

   public static double castSpeed(String moveId, double age, YunoSkillRules.Resolved r, double baseSpeed) {
      return "yuno_crescent_kamaitachi".equals(moveId) && r.sweepingSleeves && baseSpeed > 0.0 && baseSpeed < 1.0 ? r.sweepingWalkPct / 100.0 : baseSpeed;
   }

   public static YunoSkillRules.BaseMovement effectiveBaseMovement(
      String moveId, int tick, boolean alive, YunoSkillRules.CastState state, YunoSkillRules.Resolved r, YunoSkillRules.BaseMovement rule
   ) {
      if (!alive || state.suspended || !"rooted".equals(rule.tier)) {
         return rule;
      } else if ("yuno_towering_tornado".equals(moveId) && r.risingCurrent && tick >= tornadoRise(r, true)) {
         return YunoSkillRules.BaseMovement.FREE;
      } else {
         return "yuno_swift_white_hawk".equals(moveId) && r.swiftDescent && tick >= hawkFreeTick(r, true) ? SWIFT_DESCENT_FREE : rule;
      }
   }

   public static YunoSkillRules.MovementState evaluateMovement(
      String moveId,
      int tick,
      boolean alive,
      YunoSkillRules.CastState state,
      YunoSkillRules.Resolved r,
      YunoSkillRules.BaseMovement baseRule,
      YunoSkillRules.WalkInput input
   ) {
      boolean present = !state.suspended;
      YunoSkillRules.BaseMovement rule = effectiveBaseMovement(moveId, tick, alive, state, r, baseRule);
      int rise = tornadoRise(r, present);
      double factor = rule.factor;
      double sideFactor = 1.0;
      if (alive && present) {
         if ("yuno_towering_tornado".equals(moveId)) {
            if (r.tailwindStep && tick >= rise && tick < state.tailUntil) {
               sideFactor += r.tailwindSpeedPct / 100.0;
            }
         } else if ("yuno_crescent_kamaitachi".equals(moveId) && r.sweepingSleeves && "walk".equals(rule.tier)) {
            factor = r.sweepingWalkPct / 100.0;
         }
      }

      boolean groundWalk = !input.sprint && !input.jump && input.grounded;
      double yaw = input.yawRad;
      double x = input.x;
      double z = input.z;
      double side = x * Math.cos(yaw) + z * Math.sin(yaw);
      double sideBoost = groundWalk ? side * (sideFactor - 1.0) : 0.0;
      double dx = x + sideBoost * Math.cos(yaw);
      double dz = z + sideBoost * Math.sin(yaw);
      double magnitude = Math.hypot(x, z);
      double applied = magnitude > 0.0 ? Math.hypot(dx, dz) / magnitude : 1.0;
      double finalFactor = factor * applied;
      double bonus = finalFactor - rule.factor;
      boolean walking = input.grounded && (!input.sprint || !rule.sprint) && (!input.jump || !rule.jump);
      String heelLeaf = null;
      if (walking && magnitude > 0.0 && bonus > 0.0) {
         if ("yuno_towering_tornado".equals(moveId) && sideBoost != 0.0) {
            heelLeaf = "tailwind_step";
         } else if ("yuno_crescent_kamaitachi".equals(moveId)) {
            heelLeaf = "sweeping_sleeves";
         }
      }

      return new YunoSkillRules.MovementState(
         rule.tier, finalFactor, factor, sideFactor, 1.0, 1.0, bonus, rule.sprint, rule.jump, dx, dz, sideBoost, 0.0, heelLeaf
      );
   }

   public static YunoSkillRules.AllyStepResult evaluateAllySideBoost(
      double deltaX, double deltaZ, double labYawRad, boolean sprint, boolean jump, boolean grounded, double existingWalkFactor, YunoSkillRules.Resolved r
   ) {
      double existing = existingWalkFactor > 0.0 ? existingWalkFactor : 1.0;
      double best = Math.max(existing, 1.0 + r.windwardSpeedPct / 100.0);
      if (!sprint && !jump && grounded && isWalkingSideways(deltaX, deltaZ, labYawRad)) {
         double side = deltaX * Math.cos(labYawRad) + deltaZ * Math.sin(labYawRad);
         double extra = side * (best / existing - 1.0);
         double ex = Math.cos(labYawRad) * extra;
         double ez = Math.sin(labYawRad) * extra;
         double[] vel = extra != 0.0 ? new double[]{deltaX + ex, 0.0, deltaZ + ez} : null;
         return new YunoSkillRules.AllyStepResult(ex, ez, best, vel);
      } else {
         return new YunoSkillRules.AllyStepResult(0.0, 0.0, best, null);
      }
   }

   public static void putMark(YunoSkillRules.CastState state, String target, String leaf, int tick, int durationTicks) {
      state.marks.removeIf(m -> m.leaf.equals(leaf) && m.target.equals(target));
      state.marks.add(new YunoSkillRules.Mark(target, leaf, tick, tick + durationTicks));
   }

   public static boolean isMarkShown(YunoSkillRules.Mark mark, YunoSkillRules.Resolved r, boolean present, int tick) {
      return present && (!"hunted_prey".equals(mark.leaf) || r.huntedPrey) && tick >= mark.start && tick < mark.until;
   }

   private static double total(double base, List<YunoSkillRules.Bonus> bonuses) {
      double total = base;

      for (YunoSkillRules.Bonus b : bonuses) {
         total += b.amount;
      }

      return total;
   }

   public static List<YunoSkillRules.SkillRow> footworkSkillEntries(List<YunoSkillRules.HeelWake> wakes, int tick, List<YunoSkillRules.SkillRow> previous) {
      List<YunoSkillRules.SkillRow> entries = new ArrayList<>();

      for (YunoSkillRules.HeelWake w : wakes) {
         entries.add(YunoSkillRules.SkillRow.wakeTag(w));
      }

      for (YunoSkillRules.HeelWake w : wakes) {
         String kind = "caster".equals(w.id) ? "caster_heel_wash" : "ally_heel_wash";
         YunoSkillRules.SkillRow prev = findOpenWash(previous, kind, w.id);
         entries.add(YunoSkillRules.SkillRow.wash(w.id, kind, prev != null ? prev.from : tick, null, w.feet, w.velocity));
      }

      for (YunoSkillRules.SkillRow e : previous) {
         if (("caster_heel_wash".equals(e.kind) || "ally_heel_wash".equals(e.kind)) && !wakes.stream().anyMatch(w -> w.id.equals(e.id))) {
            int release = e.release != null ? e.release : tick;
            if (tick < release + 3) {
               entries.add(YunoSkillRules.SkillRow.wash(e.id, e.kind, e.from, release, Objects.requireNonNull(e.feet), Objects.requireNonNull(e.velocity)));
            }
         }
      }

      if (Math.floorMod(tick, 9) == 0) {
         for (YunoSkillRules.HeelWake w : wakes) {
            String kind = "caster".equals(w.id) ? "caster_heel_curl" : "ally_heel_curl";
            entries.add(YunoSkillRules.SkillRow.curl(w.id, kind, tick, w.feet, w.velocity, w.yaw));
         }
      } else {
         for (YunoSkillRules.SkillRow ex : previous) {
            if (("caster_heel_curl".equals(ex.kind) || "ally_heel_curl".equals(ex.kind)) && tick < ex.from + 9) {
               entries.add(ex);
            }
         }
      }

      return entries;
   }

   @Nullable
   private static YunoSkillRules.SkillRow findOpenWash(List<YunoSkillRules.SkillRow> previous, String kind, String id) {
      for (YunoSkillRules.SkillRow e : previous) {
         if (e.kind.equals(kind) && e.id.equals(id) && e.release == null) {
            return e;
         }
      }

      return null;
   }

   public static List<YunoSkillRules.SkillRow> markSkillEntries(List<YunoSkillRules.ActiveMark> marks, List<YunoSkillRules.SkillRow> previous) {
      List<YunoSkillRules.SkillRow> entries = new ArrayList<>(marks.size());

      for (YunoSkillRules.ActiveMark m : marks) {
         int formed = m.start;

         for (YunoSkillRules.SkillRow prev : previous) {
            if (prev.id.equals(m.target) && prev.kind.equals(m.leaf)) {
               formed = prev.formed;
               break;
            }
         }

         entries.add(YunoSkillRules.SkillRow.mark(m.target, m.leaf, m.start, formed, m.until));
      }

      return entries;
   }

   public record ActiveMark(String target, String leaf, int start, int until, double[] feet) {
   }

   public record AllyCandidate(String id, double[] feet) {
   }

   public record AllyHit(String ally, String target, double amount) {
   }

   public record AllyStepResult(double extraX, double extraZ, double bestWalkFactor, @Nullable double[] velocity) {
   }

   public record BaseMovement(String tier, double factor, boolean sprint, boolean jump) {
      public static final YunoSkillRules.BaseMovement FREE = new YunoSkillRules.BaseMovement("free", 1.0, true, true);
   }

   public record BodyFrame(String id, String side, double[] feet, double width, double height, double damage, double walkFactor, double yaw) {
   }

   public record BodySpec(
      String id,
      String side,
      double[] feet,
      double width,
      double height,
      double eyeHeight,
      double resistance,
      double walkFactor,
      double yaw,
      boolean sprint,
      boolean jump,
      boolean grounded,
      boolean alive,
      boolean blocked,
      boolean immuneLift
   ) {
      public static YunoSkillRules.BodySpec hostile(String id, double x, double y, double z) {
         return new YunoSkillRules.BodySpec(id, "hostile", new double[]{x, y, z}, 0.6, 1.8, 1.62, 0.0, 1.0, 0.0, false, false, true, true, false, false);
      }

      public static YunoSkillRules.BodySpec ally(String id, double x, double y, double z) {
         return new YunoSkillRules.BodySpec(id, "ally", new double[]{x, y, z}, 0.6, 1.8, 1.62, 0.0, 1.0, 0.0, false, false, true, true, false, false);
      }
   }

   public record Bonus(String leaf, double amount) {
   }

   public record Box(double[] min, double[] max) {
   }

   public static final class CastState {
      public boolean suspended;
      public final Map<String, Integer> consecutivePulses = new HashMap<>();
      public final Map<String, Integer> pulseCounts = new HashMap<>();
      public final Map<String, Integer> honingHits = new HashMap<>();
      public final Map<String, Integer> lastHits = new HashMap<>();
      public final Map<String, Integer> tornadoHits = new HashMap<>();
      public final Map<String, Integer> liftedAt = new HashMap<>();
      public final Set<String> landed = new HashSet<>();
      public final Map<String, Integer> landedAt = new HashMap<>();
      public final List<YunoSkillRules.Mark> marks = new ArrayList<>();
      public final String[] solo = new String[3];
      public final Set<String> hawkVictims = new HashSet<>();
      public int backUntil = -1;
      public int tailUntil = -1;
      @Nullable
      public String friend;
      public int friendUntil = -1;
      @Nullable
      public String first;
      public boolean second;
      public boolean guarded;
      public boolean draft;
      public int volleyHits;
      public boolean aimedHit;
      @Nullable
      public YunoSkillRules.PairCommit pairCommit;
      public boolean returnLaunched;
      @Nullable
      public Double radiusScale;
      @Nullable
      public Double carryScale;
      @Nullable
      public double[] columnFeet;

      public YunoSkillRules.CastState copy() {
         YunoSkillRules.CastState c = new YunoSkillRules.CastState();
         c.suspended = this.suspended;
         c.consecutivePulses.putAll(this.consecutivePulses);
         c.pulseCounts.putAll(this.pulseCounts);
         c.honingHits.putAll(this.honingHits);
         c.lastHits.putAll(this.lastHits);
         c.tornadoHits.putAll(this.tornadoHits);
         c.liftedAt.putAll(this.liftedAt);
         c.landed.addAll(this.landed);
         c.landedAt.putAll(this.landedAt);
         c.marks.addAll(this.marks);
         System.arraycopy(this.solo, 0, c.solo, 0, 3);
         c.hawkVictims.addAll(this.hawkVictims);
         c.backUntil = this.backUntil;
         c.tailUntil = this.tailUntil;
         c.friend = this.friend;
         c.friendUntil = this.friendUntil;
         c.first = this.first;
         c.second = this.second;
         c.guarded = this.guarded;
         c.draft = this.draft;
         c.volleyHits = this.volleyHits;
         c.aimedHit = this.aimedHit;
         c.pairCommit = this.pairCommit;
         c.returnLaunched = this.returnLaunched;
         c.radiusScale = this.radiusScale;
         c.carryScale = this.carryScale;
         c.columnFeet = this.columnFeet == null ? null : (double[])this.columnFeet.clone();
         return c;
      }
   }

   public record Column(
      double[] feet,
      double fullHeight,
      int unravelsAt,
      int goneAt,
      double radius,
      double slope,
      double flare,
      double scale,
      double liftScale,
      double height,
      boolean active,
      boolean tell
   ) {
   }

   public record CrescentHitResult(
      double baseDamage, List<YunoSkillRules.Bonus> bonuses, double totalDamage, @Nullable String convergenceKind, boolean horizonContact
   ) {
   }

   public record HawkHitResult(double baseDamage, List<YunoSkillRules.Bonus> bonuses, double totalDamage, int huntedUntil) {
   }

   public record HeelWake(String id, String leaf, double[] feet, double[] velocity, double yaw) {
   }

   public record IncomingBlow(@Nullable String source, boolean hostile, boolean physical, @Nullable String element, double damage, @Nullable double[] push) {
   }

   public record Mark(String target, String leaf, int start, int until) {
   }

   public record MovementState(
      String tier,
      double factor,
      double baseFactor,
      double sideFactor,
      double backFactor,
      double pushFactor,
      double bonus,
      boolean sprint,
      boolean jump,
      double dx,
      double dz,
      double sideBoost,
      double backBoost,
      @Nullable String casterHeelLeaf
   ) {
   }

   public record PacketFrame(
      int packet, double[] from, double[] to, int launch, int impact, @Nullable String hitTarget, boolean blocked, @Nullable String surface
   ) {
   }

   public record PairCommit(double[] from, double[] dir, double intended, double radius, int launch) {
   }

   public interface ParamSource {
      YunoSkillRules.ParamSource EMPTY = new YunoSkillRules.ParamSource() {
         @Override
         public boolean active(String nodeId) {
            return false;
         }

         @Override
         public double param(String nodeId, String hook, String key) {
            return 0.0;
         }
      };

      boolean active(String var1);

      double param(String var1, String var2, String var3);

      static YunoSkillRules.ParamSource of(@Nullable final SkillBuild build) {
         return build != null && !build.isEmpty() && "yuno".equals(build.book()) ? new YunoSkillRules.ParamSource() {
            @Override
            public boolean active(String nodeId) {
               return build.active(nodeId);
            }

            @Override
            public double param(String nodeId, String hook, String key) {
               return !build.active(nodeId) ? 0.0 : new SkillBuild(build.book(), Set.of(nodeId)).param(hook, key);
            }
         } : EMPTY;
      }

      static YunoSkillRules.ParamSource fromTreeJson(JsonObject treeJson, Set<String> selected, Set<String> ownedPages) {
         final Map<String, Map<String, Map<String, Double>>> active = new HashMap<>();
         if (treeJson != null && treeJson.has("nodes")) {
            for (JsonElement element : treeJson.getAsJsonArray("nodes")) {
               JsonObject node = element.getAsJsonObject();
               String id = node.get("id").getAsString();
               if (selected.contains(id)) {
                  boolean pagesOk = true;
                  if (node.has("pages")) {
                     for (JsonElement page : node.getAsJsonArray("pages")) {
                        if (!ownedPages.contains(page.getAsString())) {
                           pagesOk = false;
                           break;
                        }
                     }
                  }

                  if (pagesOk) {
                     Map<String, Map<String, Double>> byHook = new HashMap<>();

                     for (JsonElement effectEl : node.getAsJsonArray("effects")) {
                        JsonObject effect = effectEl.getAsJsonObject();
                        String hook = effect.get("hook").getAsString();
                        Map<String, Double> map = new HashMap<>();
                        if (effect.has("params") && effect.get("params").isJsonObject()) {
                           for (java.util.Map.Entry<String, JsonElement> entry : effect.getAsJsonObject("params").entrySet()) {
                              if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                                 map.put(entry.getKey(), entry.getValue().getAsDouble());
                              }
                           }
                        }

                        byHook.put(hook, map);
                     }

                     active.put(id, byHook);
                  }
               }
            }
         }

         return new YunoSkillRules.ParamSource() {
            @Override
            public boolean active(String nodeId) {
               return active.containsKey(nodeId);
            }

            @Override
            public double param(String nodeId, String hook, String key) {
               Map<String, Map<String, Double>> byHook = active.get(nodeId);
               if (byHook == null) {
                  return 0.0;
               } else {
                  Map<String, Double> params = byHook.get(hook);
                  return params == null ? 0.0 : params.getOrDefault(key, 0.0);
               }
            }
         };
      }
   }

   public record Resolved(
      boolean needlePoint,
      double needleBonusHp,
      boolean backToTheWind,
      int backWindowTicks,
      double backReducePct,
      boolean lingeringGale,
      int lingeringExtraTicks,
      int lingeringExtraPulsesPerFoe,
      boolean tailwindStep,
      int tailwindDurationTicks,
      double tailwindSpeedPct,
      boolean secondTurn,
      int secondPulseNumber,
      double secondBonusHp,
      boolean watchMyBack,
      double watchAllyRadiusBlocks,
      double watchAllyDamagePct,
      int watchAfterLandTicks,
      boolean fallingGale,
      double fallingLandBonusHp,
      int fallingWindowTicks,
      boolean risingCurrent,
      int risingEruptionTicksEarlier,
      boolean followTheDraft,
      int draftWindowTicks,
      double draftBonusHp,
      boolean sweepingSleeves,
      double sweepingWalkPct,
      boolean honingWind,
      double honingBonusPerHitHp,
      double honingMaxBonusHp,
      boolean returningCrescent,
      int returningDelayTicks,
      double returningDamageHp,
      boolean clipTheGrass,
      double clipReachBlocks,
      boolean broadCrescent,
      double broadPairWidthBlocks,
      boolean hawkAlone,
      double hawkAloneBonusHp,
      double hawkAloneRadiusBlocks,
      boolean swiftDescent,
      int swiftFreeTicksEarlier,
      boolean huntedPrey,
      int huntedWindowTicks,
      double huntedBonusHp,
      boolean windwardFriend,
      double windwardRadiusBlocks,
      int windwardDurationTicks,
      double windwardSpeedPct,
      boolean aSingleFeather,
      double convergenceBonusHp,
      double convergenceSplitLossHp,
      boolean shepherdsWind,
      double shepherdsRadiusPct,
      double shepherdsLiftPct
   ) {
      public static final YunoSkillRules.Resolved EMPTY = resolve(YunoSkillRules.ParamSource.EMPTY);

      public static YunoSkillRules.Resolved of(@Nullable SkillBuild build) {
         return build != null && !build.isEmpty() ? resolve(YunoSkillRules.ParamSource.of(build)) : EMPTY;
      }

      public static YunoSkillRules.Resolved resolve(YunoSkillRules.ParamSource src) {
         boolean needle = src.active("needle_point");
         boolean back = src.active("back_to_the_wind");
         boolean linger = src.active("lingering_gale");
         boolean tail = src.active("tailwind_step");
         boolean second = src.active("second_turn");
         boolean watch = src.active("watch_my_back");
         boolean falling = src.active("falling_gale");
         boolean rising = src.active("rising_current");
         boolean draft = src.active("follow_the_draft");
         boolean sleeves = src.active("sweeping_sleeves");
         boolean honing = src.active("honing_wind");
         boolean returning = src.active("returning_crescent");
         boolean clip = src.active("clip_the_grass");
         boolean broad = src.active("broad_crescent");
         boolean alone = src.active("hawk_alone");
         boolean swift = src.active("swift_descent");
         boolean hunted = src.active("hunted_prey");
         boolean friend = src.active("windward_friend");
         boolean converge = src.active("a_single_feather");
         boolean shepherd = src.active("shepherds_wind");
         return new YunoSkillRules.Resolved(
            needle,
            needle ? src.param("needle_point", "tornado_damage", "bonus_hp") : 0.0,
            back,
            back ? ticks(src, "back_to_the_wind", "tornado_recovery", "window_ticks") : 0,
            back ? src.param("back_to_the_wind", "tornado_recovery", "reduce_pct") : 0.0,
            linger,
            linger ? ticks(src, "lingering_gale", "tornado_duration", "extra_ticks") : 0,
            linger ? ticks(src, "lingering_gale", "tornado_duration", "extra_pulses_per_foe") : 0,
            tail,
            tail ? ticks(src, "tailwind_step", "tornado_recovery", "duration_ticks") : 0,
            tail ? src.param("tailwind_step", "tornado_recovery", "speed_pct") : 0.0,
            second,
            second ? ticks(src, "second_turn", "tornado_damage", "pulse_number") : 0,
            second ? src.param("second_turn", "tornado_damage", "bonus_hp") : 0.0,
            watch,
            watch ? src.param("watch_my_back", "tornado_damage", "ally_radius_blocks") : 0.0,
            watch ? src.param("watch_my_back", "tornado_damage", "ally_damage_pct") : 0.0,
            watch ? ticks(src, "watch_my_back", "tornado_damage", "after_land_ticks") : 0,
            falling,
            falling ? src.param("falling_gale", "tornado_contact", "land_bonus_hp") : 0.0,
            falling ? ticks(src, "falling_gale", "tornado_contact", "window_ticks") : 0,
            rising,
            rising ? ticks(src, "rising_current", "tornado_commit", "eruption_ticks_earlier") : 0,
            draft,
            draft ? ticks(src, "follow_the_draft", "crescent_damage", "window_ticks") : 0,
            draft ? src.param("follow_the_draft", "crescent_damage", "bonus_hp") : 0.0,
            sleeves,
            sleeves ? src.param("sweeping_sleeves", "crescent_motion", "walk_pct") : 0.0,
            honing,
            honing ? src.param("honing_wind", "crescent_damage", "bonus_per_hit_hp") : 0.0,
            honing ? src.param("honing_wind", "crescent_damage", "max_bonus_hp") : 0.0,
            returning,
            returning ? ticks(src, "returning_crescent", "crescent_launch", "delay_ticks") : 0,
            returning ? src.param("returning_crescent", "crescent_launch", "damage_hp") : 0.0,
            clip,
            clip ? src.param("clip_the_grass", "crescent_launch", "reach_blocks") : 0.0,
            broad,
            broad ? src.param("broad_crescent", "crescent_launch", "pair_width_blocks") : 0.0,
            alone,
            alone ? src.param("hawk_alone", "hawk_impact", "bonus_hp") : 0.0,
            alone ? src.param("hawk_alone", "hawk_impact", "radius_blocks") : 0.0,
            swift,
            swift ? ticks(src, "swift_descent", "hawk_recovery", "free_ticks_earlier") : 0,
            hunted,
            hunted ? ticks(src, "hunted_prey", "hawk_impact", "window_ticks") : 0,
            hunted ? src.param("hunted_prey", "hawk_impact", "bonus_hp") : 0.0,
            friend,
            friend ? src.param("windward_friend", "tornado_recovery", "radius_blocks") : 0.0,
            friend ? ticks(src, "windward_friend", "tornado_recovery", "duration_ticks") : 0,
            friend ? src.param("windward_friend", "tornado_recovery", "speed_pct") : 0.0,
            converge,
            converge ? src.param("a_single_feather", "crescent_damage", "bonus_hp") : 0.0,
            converge ? src.param("a_single_feather", "crescent_damage", "split_loss_hp") : 0.0,
            shepherd,
            shepherd ? src.param("shepherds_wind", "tornado_geometry", "radius_pct") : 100.0,
            shepherd ? src.param("shepherds_wind", "tornado_geometry", "lift_pct") : 100.0
         );
      }

      private static int ticks(YunoSkillRules.ParamSource src, String node, String hook, String key) {
         return (int)Math.round(src.param(node, hook, key));
      }

      public boolean isEmpty() {
         return !this.needlePoint
            && !this.backToTheWind
            && !this.lingeringGale
            && !this.tailwindStep
            && !this.secondTurn
            && !this.watchMyBack
            && !this.fallingGale
            && !this.risingCurrent
            && !this.followTheDraft
            && !this.sweepingSleeves
            && !this.honingWind
            && !this.returningCrescent
            && !this.clipTheGrass
            && !this.broadCrescent
            && !this.hawkAlone
            && !this.swiftDescent
            && !this.huntedPrey
            && !this.windwardFriend
            && !this.aSingleFeather
            && !this.shepherdsWind;
      }
   }

   public interface SimEnv {
      default List<YunoSkillRules.BodySpec> bodies(int tick) {
         return List.of(YunoSkillRules.BodySpec.hostile("target", 0.0, 0.0, -8.0));
      }

      default List<YunoSkillRules.Box> covers(int tick) {
         return List.of();
      }

      default YunoSkillRules.WalkInput input(int tick) {
         return YunoSkillRules.WalkInput.STILL;
      }

      default double floorY(int tick) {
         return 0.0;
      }

      @Nullable
      default double[] caster(int tick) {
         return null;
      }

      default double[] aim(int tick) {
         return new double[]{0.0, 0.9, -8.0};
      }

      default String aimedId(int tick) {
         return "target";
      }

      @Nullable
      default double[] column(int tick) {
         return null;
      }

      @Nullable
      default double[] launch(int packet, int tick) {
         return null;
      }

      @Nullable
      default double[] hawk(int tick) {
         return null;
      }

      default List<YunoSkillRules.IncomingBlow> incoming(int tick) {
         return List.of();
      }

      default List<YunoSkillRules.AllyHit> allyHits(int tick) {
         return List.of();
      }

      default Map<String, Integer> initialTornadoHits() {
         return Map.of();
      }

      default List<YunoSkillRules.Mark> seededMarks() {
         return List.of();
      }

      default int interruptAt() {
         return Integer.MAX_VALUE;
      }

      default boolean equipped(int tick) {
         return true;
      }
   }

   public record SimEvent(
      int tick,
      String type,
      @Nullable String target,
      @Nullable String leaf,
      @Nullable String ally,
      @Nullable String packet,
      double base,
      double amount,
      double resisted,
      @Nullable double[] from,
      @Nullable double[] to,
      @Nullable double[] dir,
      int until,
      List<YunoSkillRules.Bonus> bonuses
   ) {
   }

   public record SimFrame(
      int tick,
      String move,
      double floorY,
      double[] caster,
      double[] casterPush,
      List<YunoSkillRules.BodyFrame> bodies,
      List<YunoSkillRules.SimEvent> events,
      List<YunoSkillRules.ActiveMark> marks,
      @Nullable YunoSkillRules.Column column,
      List<YunoSkillRules.PacketFrame> packets,
      @Nullable String gathering,
      @Nullable YunoSkillRules.SkillRow horizonContact,
      List<YunoSkillRules.HeelWake> heelWakes,
      List<YunoSkillRules.SkillRow> skills,
      YunoSkillRules.MovementState movement,
      double damageTaken,
      double damageDealt,
      Map<String, Integer> tornadoHits
   ) {
   }

   public static final class Simulator {
      private final String move;
      private final YunoSkillRules.Resolved resolved;
      private final YunoSkillRules.SimEnv env;
      private final int palmFrom;
      private final int palmTo;
      private final double crescentBaseFactor;
      private final List<YunoSkillRules.Simulator.Entry> history = new ArrayList<>();
      private static final double[] HAWK_APEX = hawkCircle(1.0);
      private static final double[] HAWK_KICK = hawkKick();

      public Simulator(String move, YunoSkillRules.Resolved resolved, YunoSkillRules.SimEnv env) {
         this(move, resolved, env, 14, 24, 0.5);
      }

      public Simulator(String move, YunoSkillRules.Resolved resolved, YunoSkillRules.SimEnv env, int palmFrom, int palmTo, double crescentBaseFactor) {
         this.move = move;
         this.resolved = resolved;
         this.env = env;
         this.palmFrom = palmFrom;
         this.palmTo = palmTo;
         this.crescentBaseFactor = crescentBaseFactor;
      }

      public YunoSkillRules.SimFrame frame(double time) {
         int end = Math.max(0, (int)Math.floor(time + 1.0E-8));

         while (this.history.size() <= end) {
            YunoSkillRules.Simulator.SimState state;
            YunoSkillRules.SimFrame prev;
            if (this.history.isEmpty()) {
               state = new YunoSkillRules.Simulator.SimState();
               state.cast.tornadoHits.putAll(this.env.initialTornadoHits());
               state.cast.marks.addAll(this.env.seededMarks());
               prev = null;
            } else {
               YunoSkillRules.Simulator.Entry last = this.history.getLast();
               state = last.state.copy();
               prev = last.frame;
            }

            int t = this.history.size();
            YunoSkillRules.SimFrame frame = this.step(state, t, prev);
            this.history.add(new YunoSkillRules.Simulator.Entry(state, frame));
         }

         return this.history.get(end).frame;
      }

      public void invalidate(int from) {
         int keep = Math.min(this.history.size(), Math.max(0, from));

         while (this.history.size() > keep) {
            this.history.removeLast();
         }
      }

      private YunoSkillRules.BaseMovement baseMovement(int t, boolean alive) {
         if (!alive) {
            return YunoSkillRules.BaseMovement.FREE;
         } else if ("yuno_towering_tornado".equals(this.move) && t >= this.palmFrom && t < this.palmTo) {
            return new YunoSkillRules.BaseMovement("rooted", 0.0, false, false);
         } else if ("yuno_crescent_kamaitachi".equals(this.move) && t >= 10 && t < 29) {
            return new YunoSkillRules.BaseMovement("walk", this.crescentBaseFactor, false, false);
         } else {
            return "yuno_swift_white_hawk".equals(this.move) && t >= 0 && t < 56
               ? new YunoSkillRules.BaseMovement("rooted", 0.0, false, false)
               : YunoSkillRules.BaseMovement.FREE;
         }
      }

      private YunoSkillRules.Simulator.SimShot launchShot(
         int packet,
         double[] from,
         double[] dir,
         double intended,
         double radius,
         int t,
         List<YunoSkillRules.Box> covers,
         double floorY,
         List<YunoSkillRules.Simulator.SimBody> foes
      ) {
         YunoSkillRules.Simulator.SurfaceHit stop = firstSurface(from, dir, intended, covers, floorY);
         double limit = Math.min(intended, stop.dist);
         YunoSkillRules.Simulator.SimShot shot = new YunoSkillRules.Simulator.SimShot(
            packet, (double[])from.clone(), (double[])dir.clone(), radius, limit, add(from, dir, limit), t, t + 7, stop.surface != null, stop.surface
         );
         YunoSkillRules.Simulator.SimBody expected = contactBody(shot, foes);
         shot.endpoint = expected != null ? contactPoint(shot, expected) : (double[])shot.to.clone();
         return shot;
      }

      private YunoSkillRules.SimFrame step(YunoSkillRules.Simulator.SimState s, int t, @Nullable YunoSkillRules.SimFrame previousFrame) {
         if (!this.env.equipped(t)) {
            s.cast.suspended = true;
         }

         boolean present = !s.cast.suspended;
         boolean alive = t < this.env.interruptAt();
         List<YunoSkillRules.Box> covers = this.env.covers(t);
         YunoSkillRules.WalkInput input = this.env.input(t);
         double floorY = this.env.floorY(t);
         double[] rawCaster = this.env.caster(t);
         double[] casterBase = rawCaster != null ? rawCaster : s.walked;
         double[] caster = add(casterBase, s.takePush, 1.0);
         double[] eye = add(caster, new double[]{0.0, 1.62, 0.0}, 1.0);
         double[] aim = this.env.aim(t);
         String aimedId = this.env.aimedId(t);
         List<YunoSkillRules.HeelWake> heelWakes = new ArrayList<>();
         List<YunoSkillRules.Simulator.SimBody> bodies = new ArrayList<>();

         for (YunoSkillRules.BodySpec b : this.env.bodies(t)) {
            if (b.alive) {
               YunoSkillRules.Simulator.SimBody out = new YunoSkillRules.Simulator.SimBody(b, s.damage.getOrDefault(b.id, 0.0));
               double[] previous = s.lastBodyFeet.get(b.id);
               double[] friendVel = null;
               if (previous != null && b.id.equals(s.cast.friend) && t - 1 < s.cast.friendUntil && present && this.resolved.windwardFriend) {
                  double[] delta = add(b.feet, previous, -1.0);
                  double existing = s.lastAllyFactor.getOrDefault(b.id, 1.0);
                  YunoSkillRules.AllyStepResult allyRes = YunoSkillRules.evaluateAllySideBoost(
                     delta[0], delta[2], b.yaw, b.sprint, b.jump, b.grounded, existing, this.resolved
                  );
                  if (allyRes.extraX != 0.0 || allyRes.extraZ != 0.0) {
                     double[] acc = s.allySteps.getOrDefault(b.id, new double[]{0.0, 0.0, 0.0});
                     s.allySteps.put(b.id, new double[]{acc[0] + allyRes.extraX, 0.0, acc[2] + allyRes.extraZ});
                     if (alive && t < s.cast.friendUntil && allyRes.velocity != null) {
                        friendVel = allyRes.velocity;
                     }
                  }
               }

               s.lastBodyFeet.put(b.id, (double[])b.feet.clone());
               s.lastAllyFactor.put(b.id, out.walkFactor);
               double[] allyStep = s.allySteps.get(b.id);
               if (allyStep != null) {
                  out.feet = add(out.feet, allyStep, 1.0);
               }

               double[] shift = s.shifts.get(b.id);
               if (shift != null) {
                  out.feet = add(out.feet, shift, 1.0);
               }

               double[] capture = s.captures.get(b.id);
               if (capture != null) {
                  double[] cur = s.captureLifts.get(b.id).pos(t);
                  double[] rel = add(cur, capture, -1.0);
                  rel[1] *= s.cast.carryScale != null ? s.cast.carryScale : 1.0;
                  out.feet = add(out.feet, rel, 1.0);
               }

               if (friendVel != null) {
                  heelWakes.add(new YunoSkillRules.HeelWake(b.id, "windward_friend", (double[])out.feet.clone(), friendVel, b.yaw));
               }

               bodies.add(out);
            }
         }

         bodies.sort(Comparator.comparing(bx -> bx.spec.id));
         List<YunoSkillRules.Simulator.SimBody> foes = bodies.stream().filter(bx -> "hostile".equals(bx.spec.side)).toList();
         List<YunoSkillRules.Simulator.SimBody> allies = bodies.stream().filter(bx -> "ally".equals(bx.spec.side)).toList();
         int rise = YunoSkillRules.tornadoRise(this.resolved, present);
         int funnelEnd = YunoSkillRules.tornadoEnd(this.resolved, present);
         if ("yuno_towering_tornado".equals(this.move)) {
            for (YunoSkillRules.Simulator.SimBody bx : foes) {
               if (s.captures.containsKey(bx.spec.id)) {
                  double bonus = YunoSkillRules.fallingGaleLanding(
                     s.cast, this.resolved, bx.spec.id, t, bx.feet[1] > floorY + 1.0E-4, bx.spec.grounded, alive, bx.spec.blocked
                  );
                  if (bonus != 0.0) {
                     applyDamage(s, bx, 0.0, List.of(new YunoSkillRules.Bonus("falling_gale", bonus)), "tornado_land", t);
                  }
               }
            }
         }

         YunoSkillRules.Column column = null;
         if ("yuno_towering_tornado".equals(this.move) && alive) {
            double[] envCol = this.env.column(t);
            double[] colFallback = envCol != null ? envCol : new double[]{aim[0], 0.0, aim[2]};
            if (t == rise) {
               YunoSkillRules.onTornadoErupt(s.cast, this.resolved, s.cast.columnFeet != null ? s.cast.columnFeet : colFallback, t);
            }

            column = YunoSkillRules.tornadoColumn(s.cast, this.resolved, colFallback, t);
            double[] heart = add(column.feet, new double[]{0.0, Math.min(1.2, column.height * 0.5), 0.0}, 1.0);
            List<YunoSkillRules.Simulator.SimBody> hit = new ArrayList<>();

            for (YunoSkillRules.Simulator.SimBody bxx : foes) {
               if (!bxx.spec.blocked
                  && YunoSkillRules.columnTouches(column, bxx.feet, bxx.spec.width, bxx.spec.height)
                  && clearToBody(heart, bxx, covers)
                  && YunoSkillRules.canPulse(s.cast, this.resolved, bxx.spec.id, t)) {
                  hit.add(bxx);
               }
            }

            double colX = column.feet[0];
            double colZ = column.feet[2];
            hit.sort((a, bxxx) -> YunoSkillRules.compareTornadoTargets(colX, colZ, a.spec.id, a.feet[0], a.feet[2], bxxx.spec.id, bxxx.feet[0], bxxx.feet[2]));

            for (YunoSkillRules.Simulator.SimBody bxxx : hit) {
               YunoSkillRules.AllyCandidate friendAlly = nearest(allies, bxxx.feet, this.resolved.windwardRadiusBlocks);
               boolean hunted = YunoSkillRules.hasMark(s.cast, "hunted_prey", bxxx.spec.id, t);
               YunoSkillRules.TornadoHitResult res = YunoSkillRules.resolveTornadoHit(s.cast, this.resolved, bxxx.spec.id, t, friendAlly, hunted);
               applyDamage(s, bxxx, res.baseDamage, res.bonuses, "funnel", t);
               if (!s.captures.containsKey(bxxx.spec.id) && t < funnelEnd && !bxxx.spec.immuneLift) {
                  CloverTargetLift lift = YunoSkillRules.tornadoCaptureLift(rise, funnelEnd, t);
                  s.captures.put(bxxx.spec.id, lift.pos(t));
                  s.captureLifts.put(bxxx.spec.id, lift);
               }

               if (res.friendId != null) {
                  s.events
                     .add(
                        new YunoSkillRules.SimEvent(
                           t, "buff", res.friendId, "windward_friend", null, null, 0.0, 0.0, 0.0, null, null, null, res.friendUntil, List.of()
                        )
                     );
               }
            }
         }

         List<String> companions = new ArrayList<>();
         if ("yuno_towering_tornado".equals(this.move) && column != null && present && this.resolved.watchMyBack) {
            boolean anyOpen = foes.stream().anyMatch(bxxx -> YunoSkillRules.companionWindOpen(s.cast, this.resolved, true, column, bxxx.spec.id, t));

            for (YunoSkillRules.Simulator.SimBody a : anyOpen ? allies : List.of()) {
               if (YunoSkillRules.companionWindMul(this.resolved, true, column, a.feet, true) > 1.0) {
                  companions.add(a.spec.id);
               }
            }

            for (YunoSkillRules.AllyHit blow : this.env.allyHits(t)) {
               YunoSkillRules.Simulator.SimBody bxxx = body(bodies, blow.target());
               YunoSkillRules.Simulator.SimBody ally = body(bodies, blow.ally());
               if (bxxx != null && "hostile".equals(bxxx.spec.side) && ally != null) {
                  double mul = YunoSkillRules.companionWindMul(
                     this.resolved, true, column, ally.feet, YunoSkillRules.companionWindOpen(s.cast, this.resolved, true, column, bxxx.spec.id, t)
                  );
                  double amount = blow.amount() * mul;
                  bxxx.damage = s.damage.getOrDefault(bxxx.spec.id, 0.0) + amount;
                  s.damage.put(bxxx.spec.id, bxxx.damage);
                  s.events
                     .add(
                        new YunoSkillRules.SimEvent(
                           t,
                           "ally_damage",
                           bxxx.spec.id,
                           mul > 1.0 ? "watch_my_back" : null,
                           blow.ally(),
                           null,
                           blow.amount(),
                           amount,
                           0.0,
                           null,
                           null,
                           null,
                           0,
                           List.of()
                        )
                     );
               }
            }
         }

         if ("yuno_crescent_kamaitachi".equals(this.move) && alive) {
            int launchPacket = -1;

            for (int i = 0; i < YunoSkillRules.CRESCENT_LAUNCH.length; i++) {
               if (t == 14 + YunoSkillRules.CRESCENT_LAUNCH[i]) {
                  launchPacket = i;
                  break;
               }
            }

            if (launchPacket >= 0) {
               double[] hand = this.env.launch(launchPacket, t);
               double[] from = hand != null ? add(hand, s.takePush, 1.0) : add(caster, new double[]{0.0, 1.2, 0.0}, 1.0);
               double[] armDir = YunoSkillRules.direction(eye, from);
               double armLen = YunoSkillRules.distance(eye, from);
               YunoSkillRules.Simulator.SurfaceHit handStop = firstSurface(eye, armDir, armLen, covers, floorY);
               if (handStop.surface != null) {
                  from = add(eye, armDir, Math.max(0.0, handStop.dist - 0.02));
               }

               double[] dir = YunoSkillRules.direction(from, aim);
               double range = YunoSkillRules.crescentRange(this.resolved, present, launchPacket);
               double radius = YunoSkillRules.crescentRadius(this.resolved, present, launchPacket);
               double intended = Math.min(range, YunoSkillRules.distance(from, aim) + 1.0);
               s.shots.add(this.launchShot(launchPacket, from, dir, intended, radius, t, covers, floorY, foes));
               if (launchPacket == 3) {
                  YunoSkillRules.commitCrossedPair(s.cast, from, dir, intended, radius, t);
               }
            }

            if (YunoSkillRules.tryLaunchReturn(s.cast, this.resolved, t)) {
               YunoSkillRules.PairCommit pair = Objects.requireNonNull(s.cast.pairCommit);
               s.shots.add(this.launchShot(4, pair.from(), pair.dir(), pair.intended(), pair.radius(), t, covers, floorY, foes));
            }

            for (YunoSkillRules.Simulator.SimShot shot : s.shots) {
               if (shot.launch < t && t <= shot.impact && !shot.intercepted) {
                  double stepLen = YunoSkillRules.distance(shot.from, shot.endpoint) / 7.0;
                  double[] segStart = add(shot.from, shot.dir, stepLen * (t - shot.launch - 1));
                  YunoSkillRules.Simulator.SurfaceHit stop = firstSurface(segStart, shot.dir, stepLen, covers, floorY);
                  double reached = stepLen * (t - shot.launch - 1) + stop.dist;
                  if (stop.surface != null && reached < shot.limit - 1.0E-7) {
                     shot.limit = reached;
                     shot.to = add(shot.from, shot.dir, shot.limit);
                     shot.endpoint = (double[])shot.to.clone();
                     shot.surface = stop.surface;
                     shot.intercepted = true;
                     shot.blocked = true;
                  }
               }
            }

            for (YunoSkillRules.Simulator.SimShot shotx : s.shots) {
               if (shotx.impact == t) {
                  double traveled = YunoSkillRules.distance(shotx.from, shotx.endpoint);
                  if (traveled < shotx.limit - 1.0E-7 && !shotx.intercepted) {
                     YunoSkillRules.Simulator.SurfaceHit stop = firstSurface(shotx.endpoint, shotx.dir, shotx.limit - traveled, covers, floorY);
                     if (stop.surface != null) {
                        shotx.limit = traveled + stop.dist;
                        shotx.to = add(shotx.from, shotx.dir, shotx.limit);
                        shotx.blocked = true;
                        shotx.surface = stop.surface;
                     }
                  }

                  YunoSkillRules.Simulator.SimBody hitBody = shotx.intercepted ? null : contactBody(shotx, foes);
                  if (hitBody != null && !hitBody.spec.blocked) {
                     shotx.endpoint = contactPoint(shotx, hitBody);
                     shotx.hitTarget = hitBody.spec.id;
                     shotx.blocked = false;
                     shotx.surface = null;
                     double hitDist = YunoSkillRules.distance(shotx.from, shotx.endpoint);
                     boolean huntedx = YunoSkillRules.hasMark(s.cast, "hunted_prey", hitBody.spec.id, t);
                     YunoSkillRules.CrescentHitResult resx = YunoSkillRules.resolveCrescentHit(
                        s.cast, this.resolved, shotx.packet, hitBody.spec.id, hitDist, t, huntedx
                     );
                     if (resx.horizonContact) {
                        shotx.horizonContact = YunoSkillRules.SkillRow.contact(
                           "extended_contact",
                           hitBody.spec.id,
                           t,
                           new double[]{
                              hitBody.feet[0],
                              YunoSkillRules.clamp(shotx.endpoint[1], hitBody.feet[1] + 0.25 * hitBody.spec.height, hitBody.feet[1] + 0.8 * hitBody.spec.height),
                              hitBody.feet[2]
                           },
                           shotx.dir
                        );
                     }

                     if (resx.convergenceKind != null) {
                        shotx.convergence = YunoSkillRules.SkillRow.contact(
                           resx.convergenceKind,
                           hitBody.spec.id,
                           t,
                           new double[]{
                              hitBody.feet[0],
                              YunoSkillRules.clamp(
                                 shotx.endpoint[1], hitBody.feet[1] + 0.25 * hitBody.spec.height, hitBody.feet[1] + 0.82 * hitBody.spec.height
                              ),
                              hitBody.feet[2]
                           },
                           shotx.dir
                        );
                     }

                     applyDamage(s, hitBody, resx.baseDamage, resx.bonuses, String.valueOf(shotx.packet), t);
                     if (shotx.packet == 3) {
                        double resist = YunoSkillRules.clamp(1.0 - hitBody.spec.resistance, 0.0, 1.0);
                        double fwdLen = Math.hypot(shotx.dir[0], shotx.dir[2]);
                        if (fwdLen > 0.0) {
                           applyPush(s, hitBody, new double[]{0.3 * resist * shotx.dir[0] / fwdLen, 0.0, 0.3 * resist * shotx.dir[2] / fwdLen}, covers, t);
                        }
                     }
                  } else {
                     shotx.endpoint = hitBody != null ? contactPoint(shotx, hitBody) : (double[])shotx.to.clone();
                     if (hitBody != null && hitBody.spec.blocked) {
                        shotx.blocked = true;
                     }

                     YunoSkillRules.recordCrescentMiss(s.cast, shotx.packet);
                     s.events
                        .add(
                           new YunoSkillRules.SimEvent(
                              t,
                              "miss",
                              hitBody != null ? hitBody.spec.id : null,
                              null,
                              null,
                              String.valueOf(shotx.packet),
                              0.0,
                              0.0,
                              0.0,
                              null,
                              null,
                              null,
                              0,
                              List.of()
                           )
                        );
                  }
               }
            }
         }

         if ("yuno_swift_white_hawk".equals(this.move) && alive && t >= 38 && t <= 47) {
            if (t == 38) {
               s.hawkAim = (double[])aim.clone();
               s.aimed = aimedId;
               s.hawkStart = (double[])caster.clone();
            }

            double[] end = this.sampleHawk(s, Math.min(t, 45));
            double[] fromx = this.sampleHawk(s, Math.max(38, t - 1));
            double[] dir = YunoSkillRules.direction(fromx, end);
            double len = YunoSkillRules.distance(fromx, end);
            YunoSkillRules.Column splash = new YunoSkillRules.Column(
               add(Objects.requireNonNull(s.hawkAim), new double[]{0.0, -1.4, 0.0}, 1.0), 2.8, 0, 0, 2.1, 0.0, 0.0, 1.0, 1.0, 2.8, true, false
            );
            double[] splashHeart = add(splash.feet, new double[]{0.0, 1.2, 0.0}, 1.0);

            for (YunoSkillRules.Simulator.SimBody bxxx : foes) {
               if (!s.cast.hawkVictims.contains(bxxx.spec.id) && !bxxx.spec.blocked) {
                  boolean path = t <= 45
                     && firstSweep(fromx, end, 0.95, bxxx) <= Math.min(len, firstWall(fromx, dir, len, covers))
                     && (clearToBody(eye, bxxx, covers) || clearToBody(fromx, bxxx, covers));
                  boolean splashHit = t >= 45
                     && YunoSkillRules.columnTouches(splash, bxxx.feet, bxxx.spec.width, bxxx.spec.height)
                     && clearToBody(splashHeart, bxxx, covers);
                  if (path || splashHit) {
                     boolean hasNeighbor = foes.stream()
                        .anyMatch(o -> !o.spec.id.equals(b.spec.id) && YunoSkillRules.distance(o.feet, b.feet) <= this.resolved.hawkAloneRadiusBlocks + 1.0E-9);
                     YunoSkillRules.HawkHitResult resxx = YunoSkillRules.resolveHawkHit(s.cast, this.resolved, bxxx.spec.id, hasNeighbor, s.aimed, t);
                     applyDamage(s, bxxx, resxx.baseDamage, resxx.bonuses, "hawk", t);
                     if (resxx.huntedUntil >= 0) {
                        s.events
                           .add(
                              new YunoSkillRules.SimEvent(
                                 t, "mark", bxxx.spec.id, "hunted_prey", null, null, 0.0, 0.0, 0.0, null, null, null, resxx.huntedUntil, List.of()
                              )
                           );
                     }
                  }
               }
            }
         }

         YunoSkillRules.MovementState movement = YunoSkillRules.evaluateMovement(this.move, t, alive, s.cast, this.resolved, this.baseMovement(t, alive), input);
         boolean groundWalk = !input.sprint && !input.jump && input.grounded;
         if ("yuno_towering_tornado".equals(this.move)
            && YunoSkillRules.tryArmYieldingBreeze(
               s.cast, this.resolved, t, alive, groundWalk, YunoSkillRules.isWalkingBackward(input.x, input.z, input.yawRad)
            )) {
            s.events
               .add(
                  new YunoSkillRules.SimEvent(t, "buff", "caster", "back_to_the_wind", null, null, 0.0, 0.0, 0.0, null, null, null, s.cast.backUntil, List.of())
               );
         }

         for (YunoSkillRules.IncomingBlow blowx : this.env.incoming(t)) {
            double base = blowx.damage;
            boolean phys = blowx.physical || "physical".equals(blowx.element);
            double mul = present && alive && "yuno_towering_tornado".equals(this.move)
               ? YunoSkillRules.applyYieldingBreeze(s.cast, this.resolved, t, blowx.hostile, phys, base)
               : 1.0;
            double amount = base * mul;
            s.damageTaken += amount;
            s.events
               .add(
                  new YunoSkillRules.SimEvent(
                     t, "incoming", "caster", mul < 1.0 ? "back_to_the_wind" : null, null, null, base, amount, 0.0, null, null, null, 0, List.of()
                  )
               );
            if (blowx.push != null) {
               double[] delta = new double[]{blowx.push[0] * movement.pushFactor, blowx.push[1], blowx.push[2] * movement.pushFactor};
               double[] at = add(rawCaster != null ? rawCaster : s.walked, s.takePush, 1.0);
               double[] actual = displace(at, 0.6, 1.8, delta, covers);
               s.takePush = add(s.takePush, actual, 1.0);
               s.events
                  .add(
                     new YunoSkillRules.SimEvent(
                        t,
                        "incoming_push",
                        "caster",
                        null,
                        null,
                        null,
                        0.0,
                        YunoSkillRules.hypot3(actual[0], actual[1], actual[2]),
                        0.0,
                        at,
                        add(at, actual, 1.0),
                        null,
                        0,
                        List.of()
                     )
                  );
            }
         }

         if (s.cast.friend != null && present && t < s.cast.friendUntil) {
            for (YunoSkillRules.Simulator.SimBody bxxxx : bodies) {
               if (bxxxx.spec.id.equals(s.cast.friend)) {
                  bxxxx.walkFactor = Math.max(bxxxx.walkFactor, 1.0 + this.resolved.windwardSpeedPct / 100.0);
               }
            }
         }

         List<YunoSkillRules.ActiveMark> activeMarks = new ArrayList<>();
         if (present) {
            for (YunoSkillRules.Mark m : s.cast.marks) {
               if (YunoSkillRules.isMarkShown(m, this.resolved, true, t)) {
                  for (YunoSkillRules.Simulator.SimBody bxxxxx : bodies) {
                     if (bxxxxx.spec.id.equals(m.target)) {
                        activeMarks.add(new YunoSkillRules.ActiveMark(m.target, m.leaf, m.start, m.until, (double[])bxxxxx.feet.clone()));
                        break;
                     }
                  }
               }
            }
         }

         double magnitude = Math.hypot(input.x, input.z);
         double speed = (input.sprint && movement.sprint ? 5.612 : 4.317) / 20.0 * movement.baseFactor / Math.max(1.0, magnitude);
         double[] casterPosition = add(rawCaster != null ? rawCaster : s.walked, s.takePush, 1.0);
         if (movement.casterHeelLeaf != null) {
            heelWakes.add(
               new YunoSkillRules.HeelWake(
                  "caster",
                  movement.casterHeelLeaf,
                  (double[])casterPosition.clone(),
                  new double[]{movement.dx * speed, 0.0, movement.dz * speed},
                  input.yawRad
               )
            );
         }

         s.walked = add(s.walked, new double[]{movement.dx * speed, 0.0, movement.dz * speed}, 1.0);
         List<YunoSkillRules.PacketFrame> packets = new ArrayList<>(s.shots.size());
         YunoSkillRules.Simulator.SimShot crossed = null;

         for (YunoSkillRules.Simulator.SimShot shotxx : s.shots) {
            packets.add(
               new YunoSkillRules.PacketFrame(
                  shotxx.packet,
                  (double[])shotxx.from.clone(),
                  (double[])shotxx.endpoint.clone(),
                  shotxx.launch,
                  shotxx.impact,
                  shotxx.hitTarget,
                  shotxx.blocked,
                  shotxx.surface
               )
            );
            if (shotxx.packet == 3) {
               crossed = shotxx;
            }
         }

         String gathering = null;
         if (present
            && alive
            && this.resolved.aSingleFeather
            && crossed != null
            && !crossed.intercepted
            && s.shots.size() > 2
            && t >= s.shots.get(2).impact
            && t < crossed.impact) {
            YunoSkillRules.Simulator.SimBody ahead = contactBody(crossed, foes);
            if (ahead != null && !ahead.spec.blocked) {
               gathering = YunoSkillRules.gatheringOutcome(s.cast, this.resolved, ahead.spec.id);
            }
         }

         YunoSkillRules.SkillRow horizonContact = present && alive && crossed != null ? crossed.horizonContact : null;
         List<YunoSkillRules.SkillRow> prevSkills = previousFrame != null ? previousFrame.skills : List.of();
         List<YunoSkillRules.SkillRow> skills = new ArrayList<>();
         if (present && alive) {
            if (crossed != null && crossed.convergence != null && t < crossed.impact + 17) {
               skills.add(crossed.convergence);
            }

            if (horizonContact != null && (crossed == null || crossed.convergence == null) && t < crossed.impact + 12) {
               skills.add(horizonContact);
            }

            skills.addAll(YunoSkillRules.markSkillEntries(activeMarks, prevSkills));
            skills.addAll(YunoSkillRules.footworkSkillEntries(heelWakes, t, prevSkills));

            for (String id : companions) {
               skills.add(YunoSkillRules.SkillRow.companion(id));
            }
         }

         List<YunoSkillRules.BodyFrame> bodyFrames = new ArrayList<>(bodies.size());

         for (YunoSkillRules.Simulator.SimBody bxxxxxx : bodies) {
            bodyFrames.add(
               new YunoSkillRules.BodyFrame(
                  bxxxxxx.spec.id,
                  bxxxxxx.spec.side,
                  (double[])bxxxxxx.feet.clone(),
                  bxxxxxx.spec.width,
                  bxxxxxx.spec.height,
                  bxxxxxx.damage,
                  bxxxxxx.walkFactor,
                  bxxxxxx.spec.yaw
               )
            );
         }

         return new YunoSkillRules.SimFrame(
            t,
            this.move,
            floorY,
            casterPosition,
            (double[])s.takePush.clone(),
            List.copyOf(bodyFrames),
            List.copyOf(s.events),
            List.copyOf(activeMarks),
            column,
            List.copyOf(packets),
            gathering,
            horizonContact,
            List.copyOf(heelWakes),
            List.copyOf(skills),
            movement,
            s.damageTaken,
            s.damageDealt,
            Map.copyOf(s.cast.tornadoHits)
         );
      }

      private double[] sampleHawk(YunoSkillRules.Simulator.SimState s, int k) {
         double[] custom = this.env.hawk(k);
         if (custom != null) {
            return custom;
         } else {
            double[] start = Objects.requireNonNull(s.hawkStart);
            double[] relAim = add(Objects.requireNonNull(s.hawkAim), new double[]{start[0], 0.0, start[2]}, -1.0);
            double[] local = hawkDivePoint(k, relAim);
            return new double[]{start[0] + local[0], local[1], start[2] + local[2]};
         }
      }

      private static double[] hawkCircle(double w) {
         double a0 = -Math.PI * 7.0 / 12.0;
         double a = a0 + (Math.PI * 2) * w;
         double v = YunoSkillRules.clamp((w - 0.85) / 0.15, 0.0, 1.0);
         double c = YunoSkillRules.clamp((w - 0.76) / 0.24, 0.0, 1.0);
         double r = 2.2 - 0.9000000000000001 * v * v * (2.0 - v);
         double high = -Math.PI / 6;
         double baseW = 0.9 + 0.5 * Math.cos(a0 + (Math.PI * 2) * w - high);
         double base1 = 0.9 + 0.5 * Math.cos(a0 + (Math.PI * 2) - high);
         double y = 2.5 + baseW + (3.0 - base1) * (c * c * (3.0 - 2.0 * c) - 1.07 * (c * c * c - c * c));
         return new double[]{-r * Math.sin(a), y, -0.7 - r * Math.cos(a)};
      }

      private static double[] hawkKick() {
         double[] prev = hawkCircle(0.9999);
         double[] d = new double[]{HAWK_APEX[0] - prev[0], HAWK_APEX[1] - prev[1], HAWK_APEX[2] - prev[2]};
         double n = YunoSkillRules.hypot3(d[0], d[1], d[2]);
         return new double[]{d[0] / n, d[1] / n, d[2] / n};
      }

      private static double[] hawkDivePoint(int tick, double[] target) {
         if (tick <= 38) {
            return (double[])HAWK_APEX.clone();
         } else {
            double s = Math.min(1.0, (tick - 38) / 7.0);
            double u = 0.07 * s + 0.93 * Math.pow(s, 2.5);
            double l = YunoSkillRules.hypot3(target[0] - HAWK_APEX[0], target[1] - HAWK_APEX[1], target[2] - HAWK_APEX[2]);
            double[] b = new double[]{HAWK_APEX[0] + 0.3 * l * HAWK_KICK[0], HAWK_APEX[1] + 0.3 * l * HAWK_KICK[1], HAWK_APEX[2] + 0.3 * l * HAWK_KICK[2]};
            double[] c = new double[]{target[0], target[1] + 0.02 * l + 0.9 * Math.max(0.0, 1.2 - target[1]), target[2] + 0.5 * l};
            double v = 1.0 - u;
            return new double[]{
               v * v * v * HAWK_APEX[0] + 3.0 * v * v * u * b[0] + 3.0 * v * u * u * c[0] + u * u * u * target[0],
               v * v * v * HAWK_APEX[1] + 3.0 * v * v * u * b[1] + 3.0 * v * u * u * c[1] + u * u * u * target[1],
               v * v * v * HAWK_APEX[2] + 3.0 * v * v * u * b[2] + 3.0 * v * u * u * c[2] + u * u * u * target[2]
            };
         }
      }

      @Nullable
      private static YunoSkillRules.Simulator.SimBody body(List<YunoSkillRules.Simulator.SimBody> bodies, String id) {
         for (YunoSkillRules.Simulator.SimBody b : bodies) {
            if (b.spec.id.equals(id)) {
               return b;
            }
         }

         return null;
      }

      @Nullable
      private static YunoSkillRules.AllyCandidate nearest(List<YunoSkillRules.Simulator.SimBody> list, double[] point, double radius) {
         YunoSkillRules.Simulator.SimBody best = null;
         double bestDist = Double.POSITIVE_INFINITY;

         for (YunoSkillRules.Simulator.SimBody b : list) {
            double d = YunoSkillRules.distance(b.feet, point);
            if (d <= radius + 1.0E-9 && (best == null || d < bestDist || d == bestDist && b.spec.id.compareTo(best.spec.id) < 0)) {
               best = b;
               bestDist = d;
            }
         }

         return best == null ? null : new YunoSkillRules.AllyCandidate(best.spec.id, (double[])best.feet.clone());
      }

      private static void applyDamage(
         YunoSkillRules.Simulator.SimState s, YunoSkillRules.Simulator.SimBody b, double base, List<YunoSkillRules.Bonus> bonuses, String packet, int t
      ) {
         double amount = base;

         for (YunoSkillRules.Bonus bonus : bonuses) {
            amount += bonus.amount;
         }

         b.damage = s.damage.getOrDefault(b.spec.id, 0.0) + amount;
         s.damage.put(b.spec.id, b.damage);
         s.damageDealt += amount;
         s.events.add(new YunoSkillRules.SimEvent(t, "damage", b.spec.id, null, null, packet, base, amount, 0.0, null, null, null, 0, bonuses));
      }

      private static void applyPush(
         YunoSkillRules.Simulator.SimState s, YunoSkillRules.Simulator.SimBody b, double[] delta, List<YunoSkillRules.Box> covers, int t
      ) {
         double[] applied = displace(b.feet, b.spec.width, b.spec.height, delta, covers);
         double[] from = (double[])b.feet.clone();
         double[] prev = s.shifts.getOrDefault(b.spec.id, new double[]{0.0, 0.0, 0.0});
         s.shifts.put(b.spec.id, add(prev, applied, 1.0));
         b.feet = add(from, applied, 1.0);
         s.events
            .add(
               new YunoSkillRules.SimEvent(
                  t,
                  "push",
                  b.spec.id,
                  null,
                  null,
                  null,
                  0.0,
                  YunoSkillRules.hypot3(applied[0], applied[1], applied[2]),
                  0.0,
                  from,
                  (double[])b.feet.clone(),
                  null,
                  0,
                  List.of()
               )
            );
      }

      private static double[] add(double[] a, double[] b, double s) {
         return new double[]{a[0] + b[0] * s, a[1] + b[1] * s, a[2] + b[2] * s};
      }

      private static YunoSkillRules.Box bounds(double[] feet, double width, double height, double pad, double up) {
         double r = width / 2.0 + pad;
         return new YunoSkillRules.Box(new double[]{feet[0] - r, feet[1] - up, feet[2] - r}, new double[]{feet[0] + r, feet[1] + height + up, feet[2] + r});
      }

      private static double rayBox(double[] from, double[] dir, double limit, YunoSkillRules.Box box) {
         double enter = 0.0;
         double leave = limit;

         for (int i = 0; i < 3; i++) {
            if (Math.abs(dir[i]) < 1.0E-9) {
               if (from[i] < box.min[i] || from[i] > box.max[i]) {
                  return Double.POSITIVE_INFINITY;
               }
            } else {
               double a = (box.min[i] - from[i]) / dir[i];
               double b = (box.max[i] - from[i]) / dir[i];
               enter = Math.max(enter, Math.min(a, b));
               leave = Math.min(leave, Math.max(a, b));
               if (enter > leave + 1.0E-9) {
                  return Double.POSITIVE_INFINITY;
               }
            }
         }

         return enter;
      }

      private static double firstWall(double[] from, double[] dir, double limit, List<YunoSkillRules.Box> covers) {
         double first = Double.POSITIVE_INFINITY;

         for (YunoSkillRules.Box box : covers) {
            first = Math.min(first, rayBox(from, dir, limit, box));
         }

         return first;
      }

      private static boolean clearToBody(double[] from, YunoSkillRules.Simulator.SimBody body, List<YunoSkillRules.Box> covers) {
         if (covers.isEmpty()) {
            return true;
         } else {
            double[] heights = new double[]{body.spec.height / 2.0, body.spec.eyeHeight > 0.0 ? body.spec.eyeHeight : body.spec.height * 0.9};

            for (double h : heights) {
               double[] to = new double[]{body.feet[0], body.feet[1] + h, body.feet[2]};
               if (!Double.isFinite(firstWall(from, YunoSkillRules.direction(from, to), YunoSkillRules.distance(from, to), covers))) {
                  return true;
               }
            }

            return false;
         }
      }

      private static double firstSweep(double[] from, double[] to, double radius, YunoSkillRules.Simulator.SimBody body) {
         double length = YunoSkillRules.distance(from, to);
         double[] dir = YunoSkillRules.direction(from, to);
         YunoSkillRules.Box box = bounds(body.feet, body.spec.width, body.spec.height, 0.0, 0.0);
         int steps = Math.max(1, (int)Math.ceil(length / Math.max(0.1, radius * 0.5)));

         for (int i = 0; i <= steps; i++) {
            double at = length * i / steps;
            double[] p = add(from, dir, at);
            double d2 = 0.0;

            for (int k = 0; k < 3; k++) {
               double v = p[k] - YunoSkillRules.clamp(p[k], box.min[k], box.max[k]);
               d2 += v * v;
            }

            if (d2 <= radius * radius) {
               return at;
            }
         }

         return Double.POSITIVE_INFINITY;
      }

      private static YunoSkillRules.Simulator.SurfaceHit firstSurface(double[] from, double[] dir, double limit, List<YunoSkillRules.Box> covers, double floorY) {
         double drop = dir[1] < -1.0E-9 ? Math.max(0.0, from[1] - floorY) / -dir[1] : Double.POSITIVE_INFINITY;
         double dist = drop <= limit ? drop : Double.POSITIVE_INFINITY;
         String surface = Double.isFinite(dist) ? "ground" : null;

         for (YunoSkillRules.Box box : covers) {
            double at = rayBox(from, dir, limit, box);
            if (at < dist) {
               dist = at;
               surface = dir[1] < 0.0 && Math.abs(from[1] + at * dir[1] - box.max[1]) < 1.0E-7 ? "ground" : "wall";
            }
         }

         return new YunoSkillRules.Simulator.SurfaceHit(dist, surface);
      }

      @Nullable
      private static YunoSkillRules.Simulator.SimBody contactBody(YunoSkillRules.Simulator.SimShot line, List<YunoSkillRules.Simulator.SimBody> bodies) {
         YunoSkillRules.Simulator.SimBody best = null;
         double nearest = Double.POSITIVE_INFINITY;

         for (YunoSkillRules.Simulator.SimBody b : bodies) {
            YunoSkillRules.Box box = bounds(b.feet, b.spec.width, b.spec.height, Math.max(0.0, line.radius - b.spec.width / 2.0), 0.3);
            double entry = rayBox(line.from, line.dir, line.limit, box);
            if (Double.isFinite(entry) && (entry < nearest || best == null && entry == nearest)) {
               best = b;
               nearest = entry;
            }
         }

         return best;
      }

      private static double[] contactPoint(YunoSkillRules.Simulator.SimShot line, YunoSkillRules.Simulator.SimBody b) {
         YunoSkillRules.Box box = bounds(b.feet, b.spec.width, b.spec.height, Math.max(0.0, line.radius - b.spec.width / 2.0), 0.3);
         return add(line.from, line.dir, rayBox(line.from, line.dir, line.limit, box));
      }

      private static double[] displace(double[] feet, double width, double height, double[] delta, List<YunoSkillRules.Box> covers) {
         double len = YunoSkillRules.hypot3(delta[0], delta[1], delta[2]);
         if (len == 0.0) {
            return new double[]{0.0, 0.0, 0.0};
         } else {
            double[] dir = new double[]{delta[0] / len, delta[1] / len, delta[2] / len};
            double radius = width / 2.0;
            double step = len;

            for (YunoSkillRules.Box box : covers) {
               YunoSkillRules.Box expanded = new YunoSkillRules.Box(
                  new double[]{box.min[0] - radius, box.min[1] - height, box.min[2] - radius},
                  new double[]{box.max[0] + radius, box.max[1], box.max[2] + radius}
               );
               step = Math.min(step, rayBox(feet, dir, len, expanded));
            }

            return new double[]{dir[0] * step, dir[1] * step, dir[2] * step};
         }
      }

      private record Entry(YunoSkillRules.Simulator.SimState state, YunoSkillRules.SimFrame frame) {
      }

      private static final class SimBody {
         final YunoSkillRules.BodySpec spec;
         double[] feet;
         double damage;
         double walkFactor;

         SimBody(YunoSkillRules.BodySpec spec, double damage) {
            this.spec = spec;
            this.feet = (double[])spec.feet.clone();
            this.damage = damage;
            this.walkFactor = spec.walkFactor;
         }
      }

      private static final class SimShot {
         final int packet;
         final double[] from;
         final double[] dir;
         final double radius;
         double limit;
         double[] to;
         double[] endpoint;
         final int launch;
         final int impact;
         @Nullable
         String hitTarget;
         boolean blocked;
         boolean intercepted;
         @Nullable
         String surface;
         @Nullable
         YunoSkillRules.SkillRow convergence;
         @Nullable
         YunoSkillRules.SkillRow horizonContact;

         SimShot(
            int packet,
            double[] from,
            double[] dir,
            double radius,
            double limit,
            double[] to,
            int launch,
            int impact,
            boolean blocked,
            @Nullable String surface
         ) {
            this.packet = packet;
            this.from = from;
            this.dir = dir;
            this.radius = radius;
            this.limit = limit;
            this.to = to;
            this.endpoint = to;
            this.launch = launch;
            this.impact = impact;
            this.blocked = blocked;
            this.surface = surface;
         }

         YunoSkillRules.Simulator.SimShot copy() {
            YunoSkillRules.Simulator.SimShot s = new YunoSkillRules.Simulator.SimShot(
               this.packet,
               (double[])this.from.clone(),
               (double[])this.dir.clone(),
               this.radius,
               this.limit,
               (double[])this.to.clone(),
               this.launch,
               this.impact,
               this.blocked,
               this.surface
            );
            s.endpoint = (double[])this.endpoint.clone();
            s.hitTarget = this.hitTarget;
            s.intercepted = this.intercepted;
            s.convergence = this.convergence;
            s.horizonContact = this.horizonContact;
            return s;
         }
      }

      private static final class SimState {
         YunoSkillRules.CastState cast = new YunoSkillRules.CastState();
         final Map<String, Double> damage = new HashMap<>();
         final Map<String, double[]> shifts = new HashMap<>();
         final Map<String, double[]> allySteps = new HashMap<>();
         final Map<String, double[]> lastBodyFeet = new HashMap<>();
         final Map<String, Double> lastAllyFactor = new HashMap<>();
         final Map<String, double[]> captures = new HashMap<>();
         final Map<String, CloverTargetLift> captureLifts = new HashMap<>();
         final List<YunoSkillRules.Simulator.SimShot> shots = new ArrayList<>();
         final List<YunoSkillRules.SimEvent> events = new ArrayList<>();
         double damageDealt;
         double damageTaken;
         double[] takePush = new double[]{0.0, 0.0, 0.0};
         double[] walked = new double[]{0.0, 0.0, 0.0};
         @Nullable
         double[] hawkAim;
         @Nullable
         String aimed;
         @Nullable
         double[] hawkStart;

         YunoSkillRules.Simulator.SimState copy() {
            YunoSkillRules.Simulator.SimState s = new YunoSkillRules.Simulator.SimState();
            s.cast = this.cast.copy();
            s.damage.putAll(this.damage);
            this.shifts.forEach((k, v) -> s.shifts.put(k, (double[])v.clone()));
            this.allySteps.forEach((k, v) -> s.allySteps.put(k, (double[])v.clone()));
            this.lastBodyFeet.forEach((k, v) -> s.lastBodyFeet.put(k, (double[])v.clone()));
            s.lastAllyFactor.putAll(this.lastAllyFactor);
            this.captures.forEach((k, v) -> s.captures.put(k, (double[])v.clone()));
            s.captureLifts.putAll(this.captureLifts);

            for (YunoSkillRules.Simulator.SimShot shot : this.shots) {
               s.shots.add(shot.copy());
            }

            s.events.addAll(this.events);
            s.damageDealt = this.damageDealt;
            s.damageTaken = this.damageTaken;
            s.takePush = (double[])this.takePush.clone();
            s.walked = (double[])this.walked.clone();
            s.hawkAim = this.hawkAim == null ? null : (double[])this.hawkAim.clone();
            s.aimed = this.aimed;
            s.hawkStart = this.hawkStart == null ? null : (double[])this.hawkStart.clone();
            return s;
         }
      }

      private record SurfaceHit(double dist, @Nullable String surface) {
      }
   }

   public record SkillRow(
      String id,
      @Nullable String fighter,
      String kind,
      int from,
      int formed,
      int until,
      @Nullable Integer release,
      @Nullable double[] pos,
      @Nullable double[] dir,
      @Nullable double[] feet,
      @Nullable double[] velocity,
      double travel,
      double yaw
   ) {
      public static YunoSkillRules.SkillRow wakeTag(YunoSkillRules.HeelWake w) {
         return new YunoSkillRules.SkillRow(w.id, w.id, w.leaf, 0, 0, 0, null, null, null, null, (double[])w.velocity.clone(), 0.0, w.yaw);
      }

      public static YunoSkillRules.SkillRow wash(String id, String kind, int from, @Nullable Integer release, double[] feet, double[] velocity) {
         return new YunoSkillRules.SkillRow(id, id, kind, from, from, 0, release, null, null, (double[])feet.clone(), (double[])velocity.clone(), 0.0, 0.0);
      }

      public static YunoSkillRules.SkillRow curl(String id, String kind, int from, double[] feet, double[] velocity, double yaw) {
         return new YunoSkillRules.SkillRow(id, id, kind, from, from, 0, null, null, null, (double[])feet.clone(), (double[])velocity.clone(), 0.0, yaw);
      }

      public static YunoSkillRules.SkillRow mark(String target, String leaf, int from, int formed, int until) {
         return new YunoSkillRules.SkillRow(target, target, leaf, from, formed, until, null, null, null, null, null, 0.0, 0.0);
      }

      public static YunoSkillRules.SkillRow contact(String kind, String target, int from, double[] pos, double[] dir) {
         return new YunoSkillRules.SkillRow(target, target, kind, from, from, 0, null, (double[])pos.clone(), (double[])dir.clone(), null, null, 0.0, 0.0);
      }

      public static YunoSkillRules.SkillRow companion(String allyId) {
         return new YunoSkillRules.SkillRow(allyId, allyId, "companion_wind", 0, 0, 0, null, null, null, null, null, 0.0, 0.0);
      }
   }

   public record TornadoHitResult(
      double baseDamage, List<YunoSkillRules.Bonus> bonuses, double totalDamage, boolean firstInCast, @Nullable String friendId, int friendUntil
   ) {
   }

   public record WalkInput(double x, double z, double yawRad, boolean sprint, boolean jump, boolean grounded) {
      public static final YunoSkillRules.WalkInput STILL = new YunoSkillRules.WalkInput(0.0, 0.0, 0.0, false, false, true);
   }
}
