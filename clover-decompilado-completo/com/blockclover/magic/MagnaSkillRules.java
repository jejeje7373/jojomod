package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class MagnaSkillRules {
   public static final String BOOK = "magna";
   public static final String CINDER_STEP = "magna_cinder_step";
   public static final long NEVER = -1000000000L;
   public static final double EPS = 1.0E-9;
   public static final String HOOK_HOT_STITCH = "magna_hot_stitch";
   public static final String HOOK_COLD_CUFF = "magna_cold_cuff";
   public static final String HOOK_OUTER_SEAM = "magna_outer_seam";
   public static final String HOOK_LOOSE_LACES = "magna_loose_laces";
   public static final String HOOK_HOT_COUNT = "magna_hot_count";
   public static final String HOOK_WIND_IN_THE_FURNACE = "magna_wind_in_the_furnace";
   public static final String HOOK_SIDEARM = "magna_sidearm";
   public static final String HOOK_CINDER_STEP = "magna_cinder_step";
   public static final String HOOK_EXTRA_INNINGS = "magna_extra_innings";
   public static final String HOOK_WICK_LINE = "magna_wick_line";
   public static final String HOOK_SINGE_THE_HEM = "magna_singe_the_hem";
   public static final String HOOK_CROOKED_STITCH = "magna_crooked_stitch";
   public static final String HOOK_INFIELD_TURN = "magna_infield_turn";
   public static final String HOOK_CATCHERS_MITT = "magna_catchers_mitt";
   public static final String HOOK_CINDER_RETURN = "magna_cinder_return";
   public static final String HOOK_LONG_FLY = "magna_long_fly";
   public static final String HOOK_DUGOUT_SLIDE = "magna_dugout_slide";
   public static final String HOOK_STOKED_EMBERS = "magna_stoked_embers";
   public static final String HOOK_PACKED_INFERNO = "magna_packed_inferno";
   public static final String HOOK_POINT_BLANK = "magna_point_blank";
   public static final String HOOK_CATCHING_BLAZE = "magna_catching_blaze";
   public static final List<String> ALL_HOOKS = List.of(
      "magna_hot_stitch",
      "magna_cold_cuff",
      "magna_outer_seam",
      "magna_loose_laces",
      "magna_hot_count",
      "magna_wind_in_the_furnace",
      "magna_sidearm",
      "magna_cinder_step",
      "magna_extra_innings",
      "magna_stoked_embers",
      "magna_wick_line",
      "magna_singe_the_hem",
      "magna_crooked_stitch",
      "magna_infield_turn",
      "magna_packed_inferno",
      "magna_catchers_mitt",
      "magna_point_blank",
      "magna_cinder_return",
      "magna_catching_blaze",
      "magna_long_fly",
      "magna_dugout_slide"
   );
   public static final String NODE_HOT_STITCH = "hot_stitch";
   public static final String NODE_COLD_CUFF = "cold_cuff";
   public static final String NODE_OUTER_SEAM = "outer_seam";
   public static final String NODE_LOOSE_LACES = "loose_laces";
   public static final String NODE_HOT_COUNT = "hot_count";
   public static final String NODE_WIND_IN_THE_FURNACE = "wind_in_the_furnace";
   public static final String NODE_SIDEARM = "sidearm";
   public static final String NODE_CINDER_STEP = "cinder_step";
   public static final String NODE_EXTRA_INNINGS = "extra_innings";
   public static final String NODE_STOKED_EMBERS = "stoked_embers";
   public static final String NODE_WICK_LINE = "wick_line";
   public static final String NODE_SINGE_THE_HEM = "singe_the_hem";
   public static final String NODE_CROOKED_STITCH = "crooked_stitch";
   public static final String NODE_INFIELD_TURN = "infield_turn";
   public static final String NODE_PACKED_INFERNO = "packed_inferno";
   public static final String NODE_CATCHERS_MITT = "catchers_mitt";
   public static final String NODE_POINT_BLANK = "point_blank";
   public static final String NODE_CINDER_RETURN = "cinder_return";
   public static final String NODE_CATCHING_BLAZE = "catching_blaze";
   public static final String NODE_LONG_FLY = "long_fly";
   public static final String NODE_DUGOUT_SLIDE = "dugout_slide";
   public static final String CUE_HOT_STITCH_HIT = "hot_stitch_hit";
   public static final String CUE_HOT_COUNT_FLARE = "hot_count_flare";
   public static final String CUE_CROOKED_STITCH_POP = "crooked_stitch_pop";
   public static final String CUE_WIND_CHARGE = "wind_charge";
   public static final String CUE_CATCHERS_MITT_BRACE = "catchers_mitt_brace";
   public static final String CUE_COLD_CUFF_CUT = "cold_cuff_cut";
   public static final String CUE_COLD_CUFF_OUT = "cold_cuff_out";
   public static final String CUE_SINGE_THE_HEM_CUT = "singe_the_hem_cut";
   public static final String CUE_SINGE_THE_HEM_OUT = "singe_the_hem_out";
   public static final String CUE_EXTRA_INNINGS_REFUND = "extra_innings_refund";
   public static final String CUE_CINDER_RETURN_REFUND = "cinder_return_refund";
   public static final String CUE_HEEL_LOOSE_LACES = "heel_loose_laces";
   public static final String CUE_HEEL_SIDEARM = "heel_sidearm";
   public static final String CUE_CATCHING_BLAZE_SPREAD = "catching_blaze_spread";
   public static final String CUE_PACKED_INFERNO_RENEW = "packed_inferno_renew";
   public static final String CUE_POINT_BLANK_POP = "point_blank_pop";
   public static final int CUE_SPREAD_TICKS = 68;
   public static final int CUE_RENEW_TICKS = 68;
   public static final int CUE_POINT_BLANK_TICKS = 52;
   public static final String CUE_DASH_TRAIL = "dash_trail";
   public static final String CUE_DASH_CRASH = "dash_crash";
   public static final String CUE_DASH_BLAST = "dash_blast";
   public static final String CUE_STOKED_EMBERS_PRIMED = "stoked_embers_primed";
   public static final int CUE_DASH_CRASH_TICKS = 11;
   public static final int CUE_DASH_BLAST_TICKS = 84;
   public static final int CUE_HOT_STITCH_TICKS = 53;
   public static final int CUE_HOT_COUNT_TICKS = 68;
   public static final int CUE_CROOKED_STITCH_TICKS = 52;
   public static final int CUE_CATCHERS_MITT_TICKS = 14;
   public static final int CUE_CUT_TICKS = 45;
   public static final int CUE_OUT_TICKS = 30;
   public static final int CUE_REFUND_TICKS = 21;
   public static final int CUE_HEEL_TICKS = 14;
   public static final double CRASH_BRACE = 1.6;

   public static MagnaSkillRules.Build of(@Nullable final SkillBuild build) {
      return build != null && !build.isEmpty() && "magna".equals(build.book()) ? new MagnaSkillRules.Build() {
         @Override
         public boolean has(String hook) {
            return build.has(hook);
         }

         @Override
         public double param(String hook, String key) {
            return build.param(hook, key);
         }
      } : MagnaSkillRules.Build.EMPTY;
   }

   private MagnaSkillRules() {
   }

   public static MagnaSkillRules.FireballShape fireballShape(double baseBlastRadius, double baseScorchRadius, int hitTicks, MagnaSkillRules.Build build) {
      double grow = build.param("magna_outer_seam", "radius_add_blocks") + build.param("magna_long_fly", "radius_add_blocks");
      double scorchAdd = build.param("magna_wick_line", "scorch_add_blocks");
      return new MagnaSkillRules.FireballShape(baseBlastRadius + grow, grow, baseScorchRadius + scorchAdd, scorchAdd, hitTicks);
   }

   public static double fireFront(double age) {
      return 1.0 + 3.7 * (1.0 - StrictMath.exp(-Math.max(0.0, age) / 7.0));
   }

   public static double fireballRadiusAt(double baseBlastRadius, MagnaSkillRules.FireballShape shape, int ticksSinceBurst) {
      return ticksSinceBurst >= 0 && ticksSinceBurst < shape.ticks()
         ? Math.min(baseBlastRadius, fireFront(ticksSinceBurst + 1)) * shape.scale(baseBlastRadius)
         : 0.0;
   }

   public static MagnaSkillRules.FireballDamage fireballDamage(
      double baseDirectDamage,
      double spellDamage,
      double focusMultiplier,
      boolean windCharged,
      boolean windAlreadyPaid,
      boolean firstDirectContact,
      int priorBurnStacks,
      MagnaSkillRules.Build build
   ) {
      double base = baseDirectDamage - build.param("magna_long_fly", "direct_cost_hp");
      double windAdd = 0.0;
      boolean consumedWind = false;
      if (windCharged && !windAlreadyPaid && build.has("magna_wind_in_the_furnace")) {
         consumedWind = true;
         windAdd = baseDirectDamage * build.param("magna_wind_in_the_furnace", "bonus_pct") / 100.0;
         base += windAdd;
      }

      double stitch = 0.0;
      double fuel = 0.0;
      if (firstDirectContact) {
         stitch = build.param("magna_hot_stitch", "bonus_hp");
         if (build.has("magna_hot_count")) {
            int needed = (int)Math.round(build.param("magna_hot_count", "stacks"));
            if (priorBurnStacks >= needed) {
               fuel = build.param("magna_hot_count", "bonus_hp");
            }
         }
      }

      double scaledBase = base * spellDamage * focusMultiplier;
      double total = Math.max(0.0, scaledBase + stitch + fuel);
      return new MagnaSkillRules.FireballDamage(scaledBase, windAdd, consumedWind, stitch, fuel, total);
   }

   public static int catchingBlazeSpread(boolean hasDirectVictim, int directPriorBurn, MagnaSkillRules.Build build) {
      return hasDirectVictim && directPriorBurn > 0 ? whole(build, "magna_catching_blaze", "extra_stacks") : 0;
   }

   public static int rekindlingBurnTicks(MagnaSkillRules.Build build) {
      return Math.max(0, whole(build, "magna_packed_inferno", "burn_ticks"));
   }

   public static long burnUntil(boolean lit, long liveUntil, long now, int burnTicks) {
      return Math.max(lit ? liveUntil : -1000000000L, now + burnTicks);
   }

   public static long blazingFootworkUntil(long releaseTick, MagnaSkillRules.Build build) {
      int ticks = (int)Math.round(build.param("magna_loose_laces", "duration_ticks"));
      return ticks > 0 ? releaseTick + 1L + ticks : -1000000000L;
   }

   public static double blazingFootworkMultiplier(long now, long laceUntil, boolean grounded, boolean sprinting, MagnaSkillRules.Build build) {
      return !sprinting && grounded && now < laceUntil ? 1.0 + build.param("magna_loose_laces", "strafe_pct") / 100.0 : 1.0;
   }

   public static MagnaSkillRules.BuckshotWalk buckshotWalk(double baseFactor, MagnaSkillRules.Build build) {
      return !build.has("magna_sidearm")
         ? new MagnaSkillRules.BuckshotWalk(baseFactor, null)
         : new MagnaSkillRules.BuckshotWalk(build.param("magna_sidearm", "walk_pct") / 100.0, "heel_sidearm");
   }

   public static double pointBlankBonus(double flatDistanceToMagna, MagnaSkillRules.Build build) {
      if (!build.has("magna_point_blank")) {
         return 0.0;
      } else {
         return flatDistanceToMagna <= build.param("magna_point_blank", "range_blocks") + 1.0E-9 ? build.param("magna_point_blank", "bonus_hp") : 0.0;
      }
   }

   public static double buckshotPopBonus(int priorHitsOnTarget, MagnaSkillRules.Build build) {
      if (!build.has("magna_crooked_stitch")) {
         return 0.0;
      } else {
         int pops = (int)Math.round(build.param("magna_crooked_stitch", "pops"));
         return priorHitsOnTarget + 1 == pops ? build.param("magna_crooked_stitch", "last_bonus_hp") : 0.0;
      }
   }

   public static MagnaSkillRules.RefundOutcome crossfireRefund(int distinctHostilesHit, MagnaSkillRules.Build build) {
      if (!build.has("magna_extra_innings")) {
         return MagnaSkillRules.RefundOutcome.NONE;
      } else {
         int needed = (int)Math.round(build.param("magna_extra_innings", "targets"));
         if (distinctHostilesHit < needed) {
            return MagnaSkillRules.RefundOutcome.NONE;
         } else {
            double refund = build.param("magna_extra_innings", "refund_mana");
            return refund > 0.0 ? new MagnaSkillRules.RefundOutcome(refund, 0, "extra_innings_refund") : MagnaSkillRules.RefundOutcome.NONE;
         }
      }
   }

   public static MagnaSkillRules.MittOutcome mitigateWindHit(boolean windElement, double incomingAmount, long now, long mittUntil, MagnaSkillRules.Build build) {
      double reduce = build.param("magna_catchers_mitt", "reduce_hp");
      return windElement && reduce > 0.0 && now <= mittUntil
         ? new MagnaSkillRules.MittOutcome(Math.max(0.0, incomingAmount - reduce), reduce, true)
         : new MagnaSkillRules.MittOutcome(incomingAmount, 0.0, false);
   }

   public static MagnaSkillRules.WindChargeOutcome onHostileWindDamage(
      boolean windElement, boolean hostile, boolean aliveAfterHit, double healthLost, long now, boolean onIcd, MagnaSkillRules.Build build
   ) {
      if (build.has("magna_wind_in_the_furnace") && windElement && hostile && aliveAfterHit && !(healthLost <= 1.0E-9) && !onIcd) {
         int window = (int)Math.round(build.param("magna_wind_in_the_furnace", "window_ticks"));
         int icd = (int)Math.round(build.param("magna_wind_in_the_furnace", "icd_ticks"));
         long mittUntil = build.has("magna_catchers_mitt") ? now + Math.round(build.param("magna_catchers_mitt", "window_ticks")) : -1000000000L;
         return new MagnaSkillRules.WindChargeOutcome(true, now + window, window + 1, icd, mittUntil);
      } else {
         return MagnaSkillRules.WindChargeOutcome.NONE;
      }
   }

   public static boolean canSpendWindCharge(long now, long windUntil, MagnaSkillRules.Build build) {
      return build.has("magna_wind_in_the_furnace") && now <= windUntil;
   }

   public static MagnaSkillRules.FireCut onLeaveIgnition(
      boolean wasInIgnition, boolean inIgnition, int remainingFireTicks, boolean onIcd, MagnaSkillRules.Build build
   ) {
      if (wasInIgnition && !inIgnition && !onIcd && build.has("magna_cold_cuff")) {
         int left = whole(build, "magna_cold_cuff", "fire_left_ticks");
         return remainingFireTicks <= left
            ? MagnaSkillRules.FireCut.NONE
            : applyFireCut(remainingFireTicks, remainingFireTicks - left, whole(build, "magna_cold_cuff", "cooldown_ticks"), "cold_cuff_cut", "cold_cuff_out");
      } else {
         return MagnaSkillRules.FireCut.NONE;
      }
   }

   private static MagnaSkillRules.FireCut applyFireCut(int before, int cutTicks, int icdTicks, String cutCue, String outCue) {
      int after = Math.max(0, before - cutTicks);
      return new MagnaSkillRules.FireCut(true, before - after, after, after == 0, icdTicks, cutCue, after == 0 ? outCue : null);
   }

   public static double eyeFirePull(double ageSinceCut, int removedTicks, int remainingFireTicks, int burnStacks) {
      return burnStacks <= 0 && remainingFireTicks > 0 && !(ageSinceCut < 0.0) && removedTicks > 0
         ? Math.min(0.84, removedTicks / (removedTicks + 12.0))
            * Math.min(1.0, ageSinceCut / 3.0)
            * Math.clamp((removedTicks + 15.0 - ageSinceCut) / 12.0, 0.0, 1.0)
         : 0.0;
   }

   public static double eyeFireShedFade(double ageSinceShedOut) {
      return Math.clamp(1.0 - ageSinceShedOut / 6.0, 0.0, 1.0);
   }

   @Nullable
   public static MagnaSkillRules.DashSpec cinderStep(MagnaSkillRules.Build build) {
      return cinderStep(build, CloverMagnaKit.dashLockToHit());
   }

   @Nullable
   public static MagnaSkillRules.DashSpec cinderStep(MagnaSkillRules.Build build, int lockToHit) {
      if (!build.has("magna_cinder_step")) {
         return null;
      } else {
         int blastTick = whole(build, "magna_cinder_step", "blast_tick");
         return new MagnaSkillRules.DashSpec(
            build.param("magna_cinder_step", "mana"),
            whole(build, "magna_cinder_step", "cooldown_ticks") + whole(build, "magna_dugout_slide", "cooldown_add_ticks"),
            build.param("magna_cinder_step", "travel_blocks") + build.param("magna_dugout_slide", "travel_add_blocks"),
            build.param("magna_dugout_slide", "travel_add_blocks"),
            whole(build, "magna_cinder_step", "start_tick"),
            whole(build, "magna_cinder_step", "stop_tick"),
            blastTick,
            whole(build, "magna_cinder_step", "walk_tick"),
            whole(build, "magna_cinder_step", "action_tick"),
            blastTick - lockToHit,
            build.has("magna_infield_turn") ? build.param("magna_infield_turn", "turn_deg") : 0.0,
            build.param("magna_cinder_step", "crash_damage_hp"),
            build.param("magna_cinder_step", "blast_radius_blocks") + build.param("magna_dugout_slide", "blast_radius_add_blocks"),
            build.param("magna_cinder_step", "blast_height_blocks"),
            build.param("magna_cinder_step", "blast_damage_hp") + build.param("magna_dugout_slide", "blast_damage_add_hp"),
            whole(build, "magna_cinder_step", "burn_stacks"),
            build.param("magna_cinder_step", "trail_half_width_blocks"),
            whole(build, "magna_cinder_step", "trail_ticks"),
            whole(build, "magna_cinder_step", "trail_every_ticks"),
            whole(build, "magna_cinder_step", "trail_max_stacks")
         );
      }
   }

   private static int whole(MagnaSkillRules.Build build, String hook, String key) {
      return (int)Math.round(build.param(hook, key));
   }

   public static double dashFraction(double t, int startTick, int stopTick) {
      double u = Math.max(0.0, Math.min(1.0, (t - startTick) / (stopTick + 1 - startTick)));
      return 1.0 - StrictMath.pow(1.0 - u, 2.2);
   }

   public static double[] dashChord(double arc, double b0Rad, double b1Rad) {
      if (Math.abs(b1Rad - b0Rad) < 1.0E-12) {
         return new double[]{arc * StrictMath.cos(b0Rad), arc * StrictMath.sin(b0Rad)};
      } else {
         double r = arc / (b1Rad - b0Rad);
         return new double[]{r * (StrictMath.sin(b1Rad) - StrictMath.sin(b0Rad)), r * (StrictMath.cos(b0Rad) - StrictMath.cos(b1Rad))};
      }
   }

   public static MagnaSkillRules.DashStep dashTickStep(
      int age,
      MagnaSkillRules.DashSpec spec,
      double dirX,
      double dirZ,
      double steeredDeg,
      double trackedDeg,
      double steer,
      double fromX,
      double fromY,
      double fromZ,
      List<MagnaSkillRules.Body> enemies
   ) {
      double share = dashFraction(age + 1, spec.startTick(), spec.stopTick()) - dashFraction(age, spec.startTick(), spec.stopTick());
      double arc = spec.travelBlocks() * share;
      double part = age <= spec.lockTick() ? share / dashFraction(spec.lockTick() + 1, spec.startTick(), spec.stopTick()) : 0.0;
      double turnMax = spec.turnMaxDeg();
      double steered = turnMax > 0.0 ? clampAbs(steeredDeg + Math.clamp(steer, -1.0, 1.0) * turnMax * part, turnMax) : steeredDeg;
      double tracked = trackedDeg;
      MagnaSkillRules.Body e = part > 0.0 ? dashTrackTarget(spec, dirX, dirZ, age, fromX, fromY, fromZ, steered + trackedDeg, enemies) : null;
      if (e != null) {
         double vx = e.x() - fromX;
         double vz = e.z() - fromZ;
         double want = Math.toDegrees(StrictMath.atan2(-vx * dirZ + vz * dirX, vx * dirX + vz * dirZ));
         double m = CloverMagnaKit.dashTrack().maxDeg();
         tracked = clampAbs(trackedDeg + clampAbs(want - steered - trackedDeg, m * part), m);
      }

      double turned0 = steeredDeg + trackedDeg;
      double turned = steered + tracked;
      double[] chord = dashChord(arc, turned0 * Math.PI / 180.0, turned * Math.PI / 180.0);
      double ahead = chord[0];
      double right = chord[1];
      double b = turned * Math.PI / 180.0;
      double headX = dirX * StrictMath.cos(b) - dirZ * StrictMath.sin(b);
      double headZ = dirZ * StrictMath.cos(b) + dirX * StrictMath.sin(b);
      return new MagnaSkillRules.DashStep(dirX * ahead - dirZ * right, dirZ * ahead + dirX * right, steered, tracked, headX, headZ, arc);
   }

   private static double clampAbs(double v, double m) {
      return Math.max(-m, Math.min(m, v));
   }

   @Nullable
   public static MagnaSkillRules.Body dashTrackTarget(
      MagnaSkillRules.DashSpec spec,
      double dirX,
      double dirZ,
      int t,
      double fromX,
      double fromY,
      double fromZ,
      double turnedDeg,
      List<MagnaSkillRules.Body> enemies
   ) {
      CloverMagnaKit.DashTrack track = CloverMagnaKit.dashTrack();
      double b = turnedDeg * Math.PI / 180.0;
      double headX = dirX * StrictMath.cos(b) - dirZ * StrictMath.sin(b);
      double headZ = dirZ * StrictMath.cos(b) + dirX * StrictMath.sin(b);
      double left = spec.travelBlocks() * (1.0 - dashFraction(t, spec.startTick(), spec.stopTick())) + track.reachAdd();
      MagnaSkillRules.Body best = null;
      double bestGap = Double.POSITIVE_INFINITY;

      for (MagnaSkillRules.Body e : enemies) {
         double gap = Math.hypot(e.x() - fromX, e.z() - fromZ);
         if (!(Math.abs(e.y() - fromY) > 2.0) && !(gap < 1.0E-9) && !(gap - e.half() > left + 1.0E-9)) {
            double cos = ((e.x() - fromX) * headX + (e.z() - fromZ) * headZ) / gap;
            double off = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, cos)))) - Math.toDegrees(Math.asin(Math.min(1.0, e.half() / gap)));
            if (!(off > track.coneDeg() + 1.0E-9) && !(cos <= 0.0) && !(gap >= bestGap)) {
               best = e;
               bestGap = gap;
            }
         }
      }

      return best;
   }

   public static boolean dashArmoured(boolean done, int age) {
      CloverMagnaKit.DashArmour a = CloverMagnaKit.dashArmour();
      return !done && age >= a.from() && age < a.to();
   }

   public static boolean dashFull(String reason) {
      return "done".equals(reason);
   }

   public static boolean dashInterrupt(String reason) {
      return "stunned".equals(reason) || "caged".equals(reason) || "died".equals(reason);
   }

   public static int dashCrashAhead(boolean done, int planFrom, int startTick, String planReason, int enemyBody) {
      return !done && planFrom >= startTick && "body".equals(planReason) ? enemyBody : -1;
   }

   public static double crashBrace(double flatDistance, double contact) {
      double u = Math.clamp(1.0 - (flatDistance - contact) / 1.6, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   public static double cinderReturnWithin(MagnaSkillRules.Build build) {
      return build.has("magna_cinder_return") ? build.param("magna_cinder_return", "within_blocks") : 0.0;
   }

   public static MagnaSkillRules.RefundOutcome cinderReturnRefund(
      String endReason, boolean hadNearEnemy, boolean enemyAlive, double endFlatDistance, MagnaSkillRules.Build build
   ) {
      if (hadNearEnemy && enemyAlive && !dashInterrupt(endReason) && build.has("magna_cinder_return")) {
         if (endFlatDistance <= build.param("magna_cinder_return", "within_blocks") + 1.0E-9) {
            return MagnaSkillRules.RefundOutcome.NONE;
         } else {
            double refund = build.param("magna_cinder_return", "refund_mana");
            return refund > 0.0 ? new MagnaSkillRules.RefundOutcome(refund, 0, "cinder_return_refund") : MagnaSkillRules.RefundOutcome.NONE;
         }
      } else {
         return MagnaSkillRules.RefundOutcome.NONE;
      }
   }

   public static MagnaSkillRules.Shed shedTheFlames(
      boolean fullDash, boolean slowed, boolean inIgnition, int remainingFireTicks, boolean onIcd, MagnaSkillRules.Build build
   ) {
      boolean fire = !inIgnition && remainingFireTicks > 0;
      if (fullDash && build.has("magna_singe_the_hem") && !onIcd && (fire || slowed)) {
         int icd = whole(build, "magna_singe_the_hem", "icd_ticks");
         MagnaSkillRules.FireCut cut = fire
            ? applyFireCut(remainingFireTicks, whole(build, "magna_singe_the_hem", "cut_ticks"), icd, "singe_the_hem_cut", "singe_the_hem_out")
            : MagnaSkillRules.FireCut.NONE;
         return new MagnaSkillRules.Shed(true, slowed, cut, icd);
      } else {
         return MagnaSkillRules.Shed.NONE;
      }
   }

   public static long stokedUntil(long castTick, MagnaSkillRules.DashSpec spec, MagnaSkillRules.Build build) {
      return build.has("magna_stoked_embers") ? castTick + spec.actionTick() + whole(build, "magna_stoked_embers", "window_ticks") : -1000000000L;
   }

   public static double stokedBonus(long releaseTick, long stokedUntil, MagnaSkillRules.Build build) {
      double hp = build.param("magna_stoked_embers", "bonus_hp");
      return releaseTick < stokedUntil && hp > 0.0 ? hp : 0.0;
   }

   public static String cinderStepTakeId(double travelAddBlocks, double turnDeg, boolean left) {
      StringBuilder sb = new StringBuilder("mv_").append("magna_cinder_step");
      if (travelAddBlocks > 0.0) {
         sb.append("_slide");
      }

      if (turnDeg != 0.0) {
         sb.append("_turn");
         if (left) {
            sb.append("_left");
         }
      }

      return sb.toString();
   }

   public static float contactCueYawDeg(double targetX, double targetZ, double originX, double originZ) {
      double dx = originX - targetX;
      double dz = originZ - targetZ;
      double d = Math.hypot(dx, dz);
      double wx = d < 1.0E-9 ? 0.0 : dx / d;
      double wz = d < 1.0E-9 ? -1.0 : dz / d;
      return (float)(-Math.toDegrees(StrictMath.atan2(wx, wz)));
   }

   public record Body(double x, double y, double z, double half) {
   }

   public record BuckshotWalk(double factor, @Nullable String heelCueKind) {
   }

   public interface Build {
      MagnaSkillRules.Build EMPTY = new MagnaSkillRules.Build() {
         @Override
         public boolean has(String hook) {
            return false;
         }

         @Override
         public double param(String hook, String key) {
            return 0.0;
         }
      };

      boolean has(String var1);

      double param(String var1, String var2);

      default double param(String hook, String key, double base) {
         return base + this.param(hook, key);
      }
   }

   public record DashSpec(
      double mana,
      int cooldownTicks,
      double travelBlocks,
      double travelAddBlocks,
      int startTick,
      int stopTick,
      int blastTick,
      int walkTick,
      int actionTick,
      int lockTick,
      double turnMaxDeg,
      double crashDamage,
      double blastRadius,
      double blastHeight,
      double blastDamage,
      int burnStacks,
      double trailHalfWidth,
      int trailTicks,
      int trailEvery,
      int trailMaxStacks
   ) {
      public int cooldown(double statCooldownMultiplier) {
         return Math.max(1, (int)Math.round(this.cooldownTicks * statCooldownMultiplier));
      }

      public int dropCooldown(double statCooldownMultiplier, double dropFactor) {
         return (int)Math.round(this.cooldownTicks * statCooldownMultiplier * dropFactor);
      }

      public double firstTickLength() {
         return this.travelBlocks * MagnaSkillRules.dashFraction(this.startTick + 1, this.startTick, this.stopTick);
      }

      public MagnaSkillRules.DashSpec withTravel(double travel) {
         return new MagnaSkillRules.DashSpec(
            this.mana,
            this.cooldownTicks,
            travel,
            this.travelAddBlocks,
            this.startTick,
            this.stopTick,
            this.blastTick,
            this.walkTick,
            this.actionTick,
            this.lockTick,
            this.turnMaxDeg,
            this.crashDamage,
            this.blastRadius,
            this.blastHeight,
            this.blastDamage,
            this.burnStacks,
            this.trailHalfWidth,
            this.trailTicks,
            this.trailEvery,
            this.trailMaxStacks
         );
      }
   }

   public record DashStep(double dx, double dz, double steeredDeg, double trackedDeg, double headX, double headZ, double arcBlocks) {
      public double turnedDeg() {
         return this.steeredDeg + this.trackedDeg;
      }
   }

   public record FireCut(
      boolean cut, int removedTicks, int remainingTicks, boolean extinguished, int icdTicks, @Nullable String cutCueKind, @Nullable String outCueKind
   ) {
      public static final MagnaSkillRules.FireCut NONE = new MagnaSkillRules.FireCut(false, 0, 0, false, 0, null, null);
   }

   public record FireballDamage(double scaledBase, double windAddedBase, boolean windConsumed, double stitchBonus, double fuelBonus, double totalDamage) {
      public double flatBonus() {
         return this.stitchBonus + this.fuelBonus;
      }
   }

   public record FireballShape(double radius, double radiusAdd, double scorchRadius, double scorchAdd, int ticks) {
      public double scale(double baseRadius) {
         return baseRadius > 0.0 ? this.radius / baseRadius : 1.0;
      }
   }

   public record MittOutcome(double remainingDamage, double reducedBy, boolean triggered) {
   }

   public record RefundOutcome(double mana, int icdTicks, @Nullable String cueKind) {
      public static final MagnaSkillRules.RefundOutcome NONE = new MagnaSkillRules.RefundOutcome(0.0, 0, null);

      public boolean triggered() {
         return this.mana > 0.0;
      }
   }

   public record Shed(boolean triggered, boolean endSlow, MagnaSkillRules.FireCut cut, int icdTicks) {
      public static final MagnaSkillRules.Shed NONE = new MagnaSkillRules.Shed(false, false, MagnaSkillRules.FireCut.NONE, 0);
   }

   public record WindChargeOutcome(boolean armed, long windUntil, int windCueTicks, int icdTicks, long mittUntil) {
      public static final MagnaSkillRules.WindChargeOutcome NONE = new MagnaSkillRules.WindChargeOutcome(false, -1000000000L, 0, 0, -1000000000L);
   }
}
