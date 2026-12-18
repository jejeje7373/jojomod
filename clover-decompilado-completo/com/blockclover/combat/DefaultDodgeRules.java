package com.blockclover.combat;

import org.jspecify.annotations.Nullable;

public final class DefaultDodgeRules {
   public static final String ID_DEFAULT = "default";
   public static final String ID_MARS = "mars";
   public static final String ID_HEATH = "heath";
   public static final String ID_LUCK = "luck";
   public static final String ID_LUCK_BOOTS = "luck_boots";
   public static final int COOLDOWN_TICKS = 70;
   public static final double DISTANCE_BLOCKS = 2.2;
   public static final int TRAVEL_TICKS = 5;
   public static final int SUBSTEPS_PER_TICK = 4;
   public static final double MANA_COST = 0.0;
   public static final int IFRAME_TICKS = 0;
   public static final double MAX_STEP_DOWN = 0.6;
   public static final double LEDGE_AIR_DECAY = 0.5;
   public static final double GRAVITY_PER_TICK = 0.08;
   public static final double SHALLOW_WATER_MAX_DEPTH = 0.4;
   public static final double SHALLOW_WATER_SCALE = 0.65;
   public static final double MIN_SLOW_SCALE = 0.5;
   public static final double ARENA_EXIT_MARGIN = 0.5;
   public static final double ARENA_EXIT_RADIUS = 28.0;
   public static final double FIRST_HINT_SECONDS = 5.5;

   private DefaultDodgeRules() {
   }

   public static boolean isEnhancedBook(@Nullable String bookId) {
      return "mars".equals(bookId) || "heath".equals(bookId) || "luck".equals(bookId);
   }

   public static DefaultDodgeRules.Input resolveDefaultInput(int rawStrafe, int rawForward) {
      int s = Math.clamp((long)rawStrafe, -1, 1);
      int f = Math.clamp((long)rawForward, -1, 1);
      if (s == 0 && f == 0) {
         f = -1;
      }

      double len = Math.hypot(s, f);
      return new DefaultDodgeRules.Input(s, f, s / len, f / len);
   }

   public static DefaultDodgeRules.WorldDir worldDir(float yawDeg, int strafe, int forward) {
      double rad = Math.toRadians(yawDeg);
      double x = -strafe * Math.cos(rad) - forward * Math.sin(rad);
      double z = -strafe * Math.sin(rad) + forward * Math.cos(rad);
      double len = Math.hypot(x, z);
      return len < 1.0E-9 ? new DefaultDodgeRules.WorldDir(0.0, -1.0) : new DefaultDodgeRules.WorldDir(x / len, z / len);
   }

   public static int effectiveDefaultCooldown(int fightingLevel) {
      return 70;
   }

   public static DefaultDodgeRules.CooldownState recordCooldown(
      long nowTick, @Nullable DefaultDodgeRules.CooldownState current, String source, int cooldownTicks
   ) {
      long prevReady = current == null ? Long.MIN_VALUE : current.readyAt();
      long candidate = nowTick + Math.max(0, cooldownTicks);
      if (candidate > prevReady) {
         return new DefaultDodgeRules.CooldownState(candidate, source);
      } else {
         String keptSource = current != null && current.source() != null ? current.source() : source;
         return new DefaultDodgeRules.CooldownState(prevReady, keptSource);
      }
   }

   public static DefaultDodgeRules.OverrideResult applySkillCooldownOverride(
      long nowTick, long ownReadyAt, @Nullable DefaultDodgeRules.CooldownState shared, String requiredSource, int reducedTicks
   ) {
      long target = nowTick + Math.max(0, reducedTicks);
      long nextOwn = Math.min(ownReadyAt, target);
      if (shared != null && requiredSource.equals(shared.source()) && shared.readyAt() > -4611686018427387904L) {
         return new DefaultDodgeRules.OverrideResult(nextOwn, new DefaultDodgeRules.CooldownState(Math.min(shared.readyAt(), target), shared.source()), true);
      } else {
         DefaultDodgeRules.CooldownState kept = shared == null ? DefaultDodgeRules.CooldownState.NONE : shared;
         return new DefaultDodgeRules.OverrideResult(nextOwn, kept, false);
      }
   }

   public static double effectiveDefaultDistance(double speedScale, boolean inWater, double fluidDepth, int fightingLevel) {
      if (!(speedScale > 0.0)) {
         return 0.0;
      } else {
         double slow = Math.max(0.5, Math.min(1.0, speedScale));
         double dist = 2.2 * slow;
         if (inWater && fluidDepth < 0.4) {
            dist *= 0.65;
         }

         return Math.round(dist * 10000.0) / 10000.0;
      }
   }

   public static DefaultDodgeRules.GateResult canStartDefault(DefaultDodgeRules.GateInput g) {
      if (!g.alive()) {
         return deny("dead", true, false);
      } else if (g.spectator()) {
         return deny("spectator", true, false);
      } else if (g.passenger()) {
         return deny("passenger", true, false);
      } else if (g.sleeping()) {
         return deny("sleeping", true, false);
      } else if (g.menuOpen()) {
         return deny("menu_open", true, false);
      } else if (g.questTalking()) {
         return deny("talking", true, false);
      } else if (g.taskLocked()) {
         return deny("task_lock", true, false);
      } else if (g.ceremonyOrCutscene()) {
         return deny("cutscene", true, false);
      } else if (g.stunned()) {
         return deny("stunned", true, false);
      } else if (g.crowdControlled()) {
         return deny("crowd_controlled", true, false);
      } else if (g.usingItem() || g.guarding()) {
         return deny("using_or_guarding", true, false);
      } else if (g.castingOrBusy()) {
         return deny("casting", true, false);
      } else if (g.inLava()) {
         return deny("in_lava", true, false);
      } else if (!(g.speedScale() > 0.0)) {
         return deny("rooted", true, false);
      } else if (g.swimming()) {
         return deny("swimming", true, false);
      } else if (!g.inWater() || g.onGround() && !(g.fluidDepth() >= 0.4)) {
         if (!g.onGround()) {
            return deny("airborne", true, false);
         } else {
            return g.nowTick() < g.sharedReadyAt()
               ? deny("cooldown", false, true)
               : new DefaultDodgeRules.GateResult(true, "ok", false, false, g.activeM1(), g.inWater());
         }
      } else {
         return deny("deep_water", true, false);
      }
   }

   private static DefaultDodgeRules.GateResult deny(String reason, boolean held, boolean coolingDown) {
      return new DefaultDodgeRules.GateResult(false, reason, held, coolingDown, false, false);
   }

   public static DefaultDodgeRules.ArenaClamp clampToArena(
      double curX, double curZ, double nextX, double nextZ, double centerX, double centerZ, double maxRadius
   ) {
      double curDx = curX - centerX;
      double curDz = curZ - centerZ;
      double nextDx = nextX - centerX;
      double nextDz = nextZ - centerZ;
      double curRsq = curDx * curDx + curDz * curDz;
      double nextRsq = nextDx * nextDx + nextDz * nextDz;
      double limitSq = maxRadius * maxRadius;
      if (nextRsq > limitSq && nextRsq > curRsq) {
         double r = Math.sqrt(nextRsq);
         double scale = maxRadius / r;
         return new DefaultDodgeRules.ArenaClamp(centerX + nextDx * scale, centerZ + nextDz * scale, true);
      } else {
         return new DefaultDodgeRules.ArenaClamp(nextX, nextZ, false);
      }
   }

   public record ArenaClamp(double x, double z, boolean clamped) {
   }

   public record CooldownState(long readyAt, @Nullable String source) {
      public static final DefaultDodgeRules.CooldownState NONE = new DefaultDodgeRules.CooldownState(Long.MIN_VALUE, null);
   }

   public record GateInput(
      boolean alive,
      boolean spectator,
      boolean passenger,
      boolean sleeping,
      boolean menuOpen,
      boolean questTalking,
      boolean taskLocked,
      boolean ceremonyOrCutscene,
      boolean stunned,
      boolean crowdControlled,
      boolean usingItem,
      boolean guarding,
      boolean castingOrBusy,
      boolean inLava,
      boolean swimming,
      boolean inWater,
      double fluidDepth,
      boolean onGround,
      double speedScale,
      boolean activeM1,
      long nowTick,
      long sharedReadyAt
   ) {
   }

   public record GateResult(boolean ok, String reason, boolean held, boolean coolingDown, boolean cancelsM1, boolean waterSplash) {
   }

   public record Input(int strafe, int forward, double localX, double localZ) {
   }

   public record OverrideResult(long ownReadyAt, DefaultDodgeRules.CooldownState shared, boolean applied) {
   }

   public record WorldDir(double x, double z) {
   }
}
