package com.blockclover.quest;

import java.util.Set;

public final class WaypointGuideRules {
   public static final float BUNK_RADIUS = 0.5F;
   public static final float DEFAULT_MARGIN = 5.0F;
   public static final float FIGHT_AREA_MIN_RADIUS = 14.0F;
   public static final float FIGHT_LEAVE_MARGIN = 14.0F;
   public static final float YARD_AREA_MIN_RADIUS = 16.0F;
   public static final float YARD_LEAVE_MARGIN = 6.0F;
   public static final float GATHER_AREA_MIN_RADIUS = 6.0F;
   public static final float GATHER_LEAVE_MARGIN = 4.0F;
   public static final float POINT_AREA_MIN_RADIUS = 8.0F;
   public static final float POINT_LEAVE_MARGIN = 5.0F;
   public static final float POINT_PIN_LEAVE_MARGIN = 2.0F;
   public static final double TALK_CLOSE_RANGE = 6.0;
   public static final double EVENT_SITE_RADIUS = 44.0;
   public static final double EVENT_RAID_RADIUS = 64.0;
   public static final double EVENT_LIVE_LEAVE_MARGIN = 8.0;
   public static final double EVENT_LIVE_ENTER_RADIUS = 36.0;
   public static final double EVENT_MUSTER_ENTER_RADIUS = 14.0;
   public static final double EVENT_MUSTER_LEAVE_MARGIN = 6.0;
   public static final double EVENT_LIVE_VERTICAL_ENTER = 24.0;
   public static final double EVENT_LIVE_VERTICAL_LEAVE = 32.0;
   public static final double EVENT_MUSTER_VERTICAL_ENTER = 12.0;
   public static final double EVENT_MUSTER_VERTICAL_LEAVE = 18.0;
   private static final Set<String> YARD_DRILLS = Set.of("dummies", "cast_targets", "moving_target", "mana_rest", "cast_range");
   private static final Set<String> POINT_DRILLS = Set.of("log_carry", "hill_loop", "scare_crows");

   private WaypointGuideRules() {
   }

   public static WaypointGuideRules.Classification classifyQuestWaypoint(
      String stepType,
      String drill,
      boolean hasFieldGoal,
      boolean hasRoadFieldworkGoal,
      boolean hasMissingCrop,
      boolean isDynamic,
      String dynamicKind,
      boolean isWaitRow,
      boolean isSleepBunk,
      float siteRadius,
      float wpRadius
   ) {
      float baseSite = Math.max(3.0F, Float.isFinite(siteRadius) ? siteRadius : 8.0F);
      float baseWp = Math.max(0.5F, Float.isFinite(wpRadius) ? wpRadius : baseSite);
      String type = stepType == null ? "" : stepType;
      String drillId = drill == null ? "" : drill;
      String dyn = dynamicKind == null ? "" : dynamicKind;
      if (isDynamic) {
         if ("collect".equals(dyn) || "interact".equals(dyn) || "prop".equals(dyn)) {
            return new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F);
         } else {
            return !"enemies".equals(dyn) && !"defeat".equals(dyn)
               ? new WaypointGuideRules.Classification(false, baseSite, 5.0F)
               : new WaypointGuideRules.Classification(false, Math.max(baseSite, 14.0F), 14.0F);
         }
      } else if (isSleepBunk || baseWp <= 0.5F) {
         return new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F);
      } else if ("farm_visit".equals(type) || "recover".equals(type) || "road_escort".equals(type) || "road_action".equals(type)) {
         return new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F);
      } else if ("cook".equals(type)) {
         return hasMissingCrop
            ? new WaypointGuideRules.Classification(false, Math.max(6.0F, baseWp), 4.0F)
            : new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F);
      } else if ("gather".equals(type) || isWaitRow) {
         return new WaypointGuideRules.Classification(false, Math.max(6.0F, baseWp), 4.0F);
      } else if ("field_deed".equals(type)) {
         return hasFieldGoal
            ? new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F)
            : new WaypointGuideRules.Classification(false, Math.max(baseSite, 14.0F), 14.0F);
      } else if ("road_fight".equals(type)) {
         return hasRoadFieldworkGoal
            ? new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F)
            : new WaypointGuideRules.Classification(false, Math.max(baseSite, 14.0F), 14.0F);
      } else if ("kill".equals(type)) {
         return new WaypointGuideRules.Classification(false, Math.max(baseSite, 14.0F), 14.0F);
      } else if (!"drill".equals(type)) {
         return new WaypointGuideRules.Classification(false, baseSite, 5.0F);
      } else if (drillId.startsWith("spar_")) {
         return new WaypointGuideRules.Classification(false, Math.max(baseSite, 14.0F), 14.0F);
      } else if (YARD_DRILLS.contains(drillId)) {
         return new WaypointGuideRules.Classification(false, Math.max(baseSite, 16.0F), 6.0F);
      } else {
         return POINT_DRILLS.contains(drillId)
            ? new WaypointGuideRules.Classification(true, Math.max(baseSite, 8.0F), 5.0F)
            : new WaypointGuideRules.Classification(false, baseSite, 5.0F);
      }
   }

   public static WaypointGuideRules.QuestDecision stepQuestGuide(WaypointGuideRules.QuestGuideState st, WaypointGuideRules.QuestInput in) {
      boolean isBreadcrumb = in.pointTarget() && Float.isFinite(in.areaRadius()) && in.areaRadius() <= 0.0F;
      double enterR = isBreadcrumb ? 0.0 : Math.max(3.0, Float.isFinite(in.areaRadius()) ? in.areaRadius() : 3.0);
      double leaveR = isBreadcrumb ? 0.0 : enterR + Math.max(1.0, Float.isFinite(in.leaveMargin()) ? in.leaveMargin() : 5.0);
      if (!in.playerAlive() || !in.shown() || in.waitingLevel()) {
         st.reset();
         boolean showTravel = !in.waitingLevel() && in.shown() && in.travel();
         return new WaypointGuideRules.QuestDecision(false, showTravel, false, !in.waitingLevel() && in.shown() ? "travel" : "place", enterR, leaveR);
      } else if (!in.travel() && in.sameDimension()) {
         String key = in.key() == null ? "" : in.key();
         if (isBreadcrumb) {
            st.arrived = false;
            st.pinNear = false;
            st.key = key;
            st.lastX = in.x();
            st.lastZ = in.z();
            return new WaypointGuideRules.QuestDecision(true, true, false, "distance", 0.0, 0.0);
         } else {
            double shiftLimit = Math.max(12.0, enterR);
            boolean shifted = !in.pointTarget()
               && Double.isFinite(st.lastX)
               && Double.isFinite(st.lastZ)
               && (in.x() - st.lastX) * (in.x() - st.lastX) + (in.z() - st.lastZ) * (in.z() - st.lastZ) > shiftLimit * shiftLimit;
            if (key.isEmpty() || !key.equals(st.key) || shifted) {
               st.arrived = false;
               st.pinNear = false;
               st.key = key;
            }

            st.lastX = in.x();
            st.lastZ = in.z();
            double enterV = Math.max(12.0, enterR);
            double leaveV = Math.max(16.0, leaveR);
            boolean npcWallBlocked = in.hasNpc() && !in.pointTarget() && in.npcLoaded() && !in.npcSeen();
            if (!st.arrived) {
               boolean withinArea = in.flatDist() <= enterR && in.verticalDist() <= enterV;
               boolean npcReady = !in.hasNpc()
                  || in.pointTarget()
                  || in.npcSeen()
                  || !in.npcLoaded() && Double.isFinite(in.npcDist()) && in.npcDist() <= Math.min(enterR, 6.0);
               if (withinArea && npcReady) {
                  st.arrived = true;
               }
            } else if (in.flatDist() > leaveR || in.verticalDist() > leaveV || npcWallBlocked) {
               st.arrived = false;
            }

            boolean showArrow;
            if (in.pointTarget()) {
               if (in.radius() <= 0.5F) {
                  st.pinNear = false;
                  showArrow = true;
               } else {
                  double pinEnter = Math.max(1.0, (double)in.radius());
                  double pinLeave = pinEnter + 2.0;
                  if (!st.pinNear && in.flatDist() <= pinEnter && in.verticalDist() <= Math.max(4.0, pinEnter)) {
                     st.pinNear = true;
                  } else if (st.pinNear && (in.flatDist() > pinLeave || in.verticalDist() > Math.max(6.0, pinLeave))) {
                     st.pinNear = false;
                  }

                  showArrow = !st.pinNear;
               }
            } else {
               st.pinNear = false;
               showArrow = !st.arrived;
            }

            boolean showWhere = !st.arrived;
            return new WaypointGuideRules.QuestDecision(showArrow, showWhere, st.arrived, showWhere ? "distance" : "hidden", enterR, leaveR);
         }
      } else {
         st.reset();
         return new WaypointGuideRules.QuestDecision(false, true, false, in.travel() ? "travel" : "place", enterR, leaveR);
      }
   }

   public static boolean isTerminalPhase(String phase) {
      return "complete".equals(phase) || "failed".equals(phase);
   }

   public static boolean isMusterPhase(String phase) {
      return "muster".equals(phase) || "waiting".equals(phase);
   }

   public static boolean isLivePhase(String phase) {
      return phase != null && !phase.isEmpty() && !isTerminalPhase(phase) && !isMusterPhase(phase);
   }

   public static String worldEventTaskHint(String kind, String phase) {
      if (!isLivePhase(phase)) {
         return "";
      } else if ("witch_raid".equals(kind)) {
         return "ward_hint";
      } else if ("capture".equals(phase)) {
         return "map_hint";
      } else {
         return "salvage".equals(phase) ? "sack_hint" : "";
      }
   }

   public static String worldEventHintKey(String kind, String phase, String member, String bearing) {
      String p = phase == null ? "" : phase;
      String m = member == null ? "" : member;
      String b = bearing == null ? "" : bearing;
      boolean ended = isTerminalPhase(p);
      boolean live = isLivePhase(p);
      boolean invite = "invite".equals(m) && !ended;

      String blocked = switch (m) {
         case "level", "mode", "recover" -> m;
         default -> "busy";
      };
      if (ended) {
         return "failed".equals(p) ? "retreat" : ("helped".equals(m) ? "helped" : "victory");
      } else if (invite) {
         return "enlist";
      } else if (b.isEmpty()) {
         return blocked;
      } else if ("arrived".equals(b)) {
         String task = worldEventTaskHint(kind, p);
         if (!task.isEmpty()) {
            return task;
         } else {
            return live ? "" : "arrived";
         }
      } else {
         return b;
      }
   }

   public static String bearingFromTurn(double turnDegrees) {
      if (Math.abs(turnDegrees) < 25.0) {
         return "front";
      } else if (Math.abs(turnDegrees) > 145.0) {
         return "back";
      } else {
         return turnDegrees < 0.0 ? "left" : "right";
      }
   }

   public static WaypointGuideRules.WorldEventDecision stepWorldEventGuide(WaypointGuideRules.WorldEventGuideState st, WaypointGuideRules.WorldEventInput in) {
      String kind = in.kind() == null ? "" : in.kind();
      String phase = in.phase() == null ? "" : in.phase();
      String member = in.member() == null ? "" : in.member();
      String site = in.site() == null ? "" : in.site();
      boolean live = isLivePhase(phase);
      double battleRadius = "witch_raid".equals(kind) ? 64.0 : 44.0;
      double enterR = live ? battleRadius - 8.0 : 14.0;
      double leaveR = enterR + (live ? 8.0 : 6.0);
      boolean joined = "joined".equals(member);
      boolean terminal = isTerminalPhase(phase);
      if (kind.isEmpty() || !in.playerAlive() || !joined || terminal) {
         st.reset();
         return new WaypointGuideRules.WorldEventDecision(false, false, "", false, worldEventHintKey(kind, phase, member, ""), enterR, leaveR);
      } else if (!in.inHage()) {
         st.reset();
         return new WaypointGuideRules.WorldEventDecision(false, false, "far", false, "far", enterR, leaveR);
      } else {
         String key = kind + "|" + site + "|" + in.centerX() + "," + in.centerY() + "," + in.centerZ();
         if (!key.equals(st.key)) {
            st.arrived = false;
            st.key = key;
         }

         double enterV = live ? 24.0 : 12.0;
         double leaveV = live ? 32.0 : 18.0;
         if (!st.arrived) {
            if (in.flatDist() <= enterR && in.verticalDist() <= enterV) {
               st.arrived = true;
            }
         } else if (in.flatDist() > leaveR || in.verticalDist() > leaveV) {
            st.arrived = false;
         }

         String bearing = st.arrived ? "arrived" : bearingFromTurn(in.turnDegrees());
         return new WaypointGuideRules.WorldEventDecision(
            !st.arrived, st.arrived, bearing, !st.arrived, worldEventHintKey(kind, phase, member, bearing), enterR, leaveR
         );
      }
   }

   public record Classification(boolean pointTarget, float areaRadius, float leaveMargin) {
   }

   public record QuestDecision(boolean showArrow, boolean showWhere, boolean arrived, String whereMode, double enterRadius, double leaveRadius) {
   }

   public static final class QuestGuideState {
      public boolean arrived;
      public boolean pinNear;
      public String key = "";
      public double lastX = Double.NaN;
      public double lastZ = Double.NaN;

      public void reset() {
         this.arrived = false;
         this.pinNear = false;
         this.key = "";
         this.lastX = Double.NaN;
         this.lastZ = Double.NaN;
      }
   }

   public record QuestInput(
      boolean shown,
      boolean travel,
      boolean sameDimension,
      boolean waitingLevel,
      boolean playerAlive,
      String key,
      double x,
      double z,
      float radius,
      boolean pointTarget,
      float areaRadius,
      float leaveMargin,
      double flatDist,
      double verticalDist,
      boolean hasNpc,
      boolean npcLoaded,
      boolean npcSeen,
      double npcDist
   ) {
   }

   public record WorldEventDecision(
      boolean showRallyPin, boolean arrived, String bearing, boolean showDistance, String hintKey, double enterRadius, double leaveRadius
   ) {
   }

   public static final class WorldEventGuideState {
      public boolean arrived;
      public String key = "";

      public void reset() {
         this.arrived = false;
         this.key = "";
      }
   }

   public record WorldEventInput(
      String kind,
      String phase,
      String member,
      String site,
      int centerX,
      int centerY,
      int centerZ,
      boolean inHage,
      boolean playerAlive,
      double flatDist,
      double verticalDist,
      double turnDegrees
   ) {
   }
}
