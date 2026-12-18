package com.blockclover.magic;

import com.blockclover.combat.CloverLuckMeleeRules;
import com.blockclover.skill.SkillBuild;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import org.jspecify.annotations.Nullable;

public final class LuckSkillRules {
   public static final String BOOK = "luck";
   public static final long NEVER = -100000L;
   public static final double[] SLOW_REPEAT = new double[]{1.0, 0.5, 0.0};
   public static final int SLOW_RESET_TICKS = 240;
   public static final double PROJECTILE_EVADE_RADIUS = 0.72;
   public static final String BRIGHT_SOLE = "bright_sole";
   public static final String DANCING_HEEL = "dancing_heel";
   public static final String COPPER_TOE = "copper_toe";
   public static final String QUICK_CHANGE = "quick_change";
   public static final String SKIPPING_SPARK = "skipping_spark";
   public static final String RAIN_RUNNER = "rain_runner";
   public static final String COPPER_KNUCKLES = "copper_knuckles";
   public static final String TOO_SLOW = "too_slow";
   public static final String STREET_CURRENT = "street_current";
   public static final String COUNTERBEAT = "counterbeat";
   public static final String CLEAR_AIR = "clear_air";
   public static final String LIGHTNING_RIPOSTE = "lightning_riposte";
   public static final String SPARE_CURRENT = "spare_current";
   public static final String FAR_CONDUCTOR = "far_conductor";
   public static final String DRY_GROUND = "dry_ground";
   public static final String CURRENT_BREAK = "current_break";
   public static final String LIVE_GROUND = "live_ground";
   public static final String BLUE_AFTERGLOW = "blue_afterglow";
   public static final String LAUGHING_RETREAT = "laughing_retreat";
   public static final String FORKED_ANKLET = "forked_anklet";
   public static final String CLOSED_CIRCUIT = "closed_circuit";
   public static final String STILL_SMILING = "still_smiling";
   public static final String HOOK_BRIGHT_SOLE = "luck_bright_sole";
   public static final String HOOK_DANCING_HEEL = "luck_dancing_heel";
   public static final String HOOK_COPPER_TOE = "luck_copper_toe";
   public static final String HOOK_QUICK_CHANGE = "luck_quick_change";
   public static final String HOOK_SKIPPING_SPARK = "luck_skipping_spark";
   public static final String HOOK_RAIN_RUNNER = "luck_rain_runner";
   public static final String HOOK_COPPER_KNUCKLES = "luck_copper_knuckles";
   public static final String HOOK_TOO_SLOW = "luck_too_slow";
   public static final String HOOK_STREET_CURRENT = "luck_street_current";
   public static final String HOOK_COUNTERBEAT = "luck_counterbeat";
   public static final String HOOK_CLEAR_AIR = "luck_clear_air";
   public static final String HOOK_LIGHTNING_RIPOSTE = "luck_lightning_riposte";
   public static final String HOOK_SPARE_CURRENT = "luck_spare_current";
   public static final String HOOK_FAR_CONDUCTOR = "luck_far_conductor";
   public static final String HOOK_DRY_GROUND = "luck_dry_ground";
   public static final String HOOK_CURRENT_BREAK = "luck_current_break";
   public static final String HOOK_LIVE_GROUND = "luck_live_ground";
   public static final String HOOK_BLUE_AFTERGLOW = "luck_blue_afterglow";
   public static final String HOOK_LAUGHING_RETREAT = "luck_laughing_retreat";
   public static final String HOOK_FORKED_ANKLET = "luck_forked_anklet";
   public static final String HOOK_CLOSED_CIRCUIT = "luck_closed_circuit";
   public static final String HOOK_STILL_SMILING = "luck_still_smiling";
   public static final List<String> HOOKS = List.of(
      "luck_bright_sole",
      "luck_dancing_heel",
      "luck_copper_toe",
      "luck_quick_change",
      "luck_skipping_spark",
      "luck_rain_runner",
      "luck_copper_knuckles",
      "luck_too_slow",
      "luck_street_current",
      "luck_counterbeat",
      "luck_clear_air",
      "luck_lightning_riposte",
      "luck_far_conductor",
      "luck_dry_ground",
      "luck_current_break",
      "luck_live_ground",
      "luck_blue_afterglow",
      "luck_laughing_retreat",
      "luck_forked_anklet",
      "luck_closed_circuit",
      "luck_spare_current",
      "luck_still_smiling"
   );
   public static final String CUE_LEADER = "leader";
   public static final String CUE_LEADER_FORKED = "leader_forked";
   public static final String CUE_WARNING = "warning";
   public static final String CUE_WARNING_SELF = "warning_self";
   public static final String CUE_WARNING_SLOW = "warning_slow";
   public static final String CUE_WARNING_SLOW_SELF = "warning_slow_self";
   public static final String CUE_STRIKE = "strike";
   public static final String CUE_STRIKE_FORKED = "strike_forked";
   public static final String CUE_COVER = "cover";
   public static final String CUE_HIT = "hit";
   public static final String CUE_HIT_FORKED = "hit_forked";
   public static final String CUE_RIPOSTE = "riposte";
   public static final String CUE_SLOW = "slow";
   public static final String CUE_SLOW_SELF = "slow_self";
   public static final String CUE_NORMAL_DODGE = "normal_dodge";
   public static final String CUE_CUFF = "cuff";
   public static final String CUE_ABSORB = "absorb";
   public static final String CUE_OVERCHARGED_CONTACT = "overcharged_contact";
   public static final String CUE_COUNTERBEAT = "counterbeat";
   public static final String CUE_CIRCUIT = "circuit";
   public static final String CUE_BRIGHT_SOLE = "bright_sole";
   public static final String CUE_CLEAR_AIR = "clear_air";
   public static final String CUE_DANCING_HEEL = "dancing_heel";
   public static final String CUE_LAUGHING_RETREAT = "laughing_retreat";
   public static final String CUE_RAIN_RUNNER = "rain_runner";
   public static final String CUE_COPPER_TOE = "copper_toe";
   public static final String CUE_COPPER_KNUCKLES = "copper_knuckles";
   public static final String CUE_BLUE_AFTERGLOW = "blue_afterglow";
   public static final String CUE_DRY_GROUND = "dry_ground";
   public static final String CD_COPPER_TOE = "luck_copper_toe";
   public static final String CD_COPPER_KNUCKLES = "luck_copper_knuckles";
   public static final String CD_QUICK_CHANGE = "luck_quick_change";
   public static final String CD_SPARK = "luck_skipping_spark";
   public static final String CD_RAIN_RUNNER = "luck_rain_runner";
   public static final String CD_TOO_SLOW = "luck_too_slow";
   public static final String CD_COUNTERBEAT = "luck_counterbeat";
   public static final String CD_LIGHTNING_RIPOSTE = "luck_lightning_riposte";
   public static final String CD_DRY_GROUND = "luck_dry_ground";
   public static final String CD_LIVE_GROUND = "luck_live_ground";
   public static final String CD_BLUE_AFTERGLOW = "luck_blue_afterglow";
   public static final String CD_LAUGHING_RETREAT = "luck_laughing_retreat";
   public static final int MANA_RETURN_TICKS = 16;
   public static final int DRY_GROUND_RETURN_TICKS = 10;
   public static final int OVERCHARGED_CONTACT_TICKS = 7;
   public static final int COUNTERBEAT_CUE_TICKS = 6;
   public static final int CIRCUIT_CUE_TICKS = 10;
   public static final int CUFF_ABSORB_TICKS = 7;
   public static final int RIPOSTE_CUE_TICKS = 7;
   public static final int DODGE_STREAK_TICKS = 9;
   public static final int COVER_SNUFF_TICKS = 8;

   private LuckSkillRules() {
   }

   public static double round2(double v) {
      return !Double.isFinite(v) ? 0.0 : BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
   }

   public static double round4(double v) {
      return !Double.isFinite(v) ? 0.0 : BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).doubleValue();
   }

   private static SkillBuild safe(@Nullable SkillBuild build) {
      return build == null ? SkillBuild.EMPTY : build;
   }

   public static boolean bootsOnly(boolean boots, boolean gloves) {
      return boots && !gloves;
   }

   public static boolean glovesOnly(boolean boots, boolean gloves) {
      return !boots && gloves;
   }

   public static boolean fullCharge(boolean boots, boolean gloves) {
      return boots && gloves;
   }

   public static void clearActiveWindowsOnStow(LuckSkillRules.FighterSkills st) {
      st.copperToeArmed = false;
      st.copperKnucklesArmed = false;
      st.soloOffPiece = null;
      st.soloOffAt = -100000L;
      st.quickChangeStart = -100000L;
      st.quickChangeUntil = -100000L;
      st.quickChangeBonus = 0.0;
      st.singleUpkeepPaid = 0.0;
      st.singleUpkeepReclaimed = 0.0;
      st.bootsUpkeepPaid = 0.0;
      st.bootsUpkeepReclaimed = 0.0;
      st.bootsUpkeepPauseUntil = -100000L;
      st.upkeepGrants.clear();
      st.brightSoleStart = -100000L;
      st.brightSoleUntil = -100000L;
      st.brightSolePct = 0.0;
      st.clearAirHost = null;
      st.clearAirStart = -100000L;
      st.clearAirUntil = -100000L;
      st.clearAirPct = 0.0;
      st.dancingHeelStart = -100000L;
      st.dancingHeelUntil = -100000L;
      st.dancingHeelPct = 0.0;
      st.laughingRetreatStart = -100000L;
      st.laughingRetreatUntil = -100000L;
      st.laughingRetreatPct = 0.0;
      st.liveGroundStart = -100000L;
      st.liveGroundUntil = -100000L;
      st.liveGroundAbsorb = 0.0;
      st.dodgeStartTick = -100000L;
      st.dodgeUntil = -100000L;
      st.hasDodgeStart = false;
      st.dodgeEvaluatedStrikes.clear();
      st.lastBootsDodgeSuccessAt = -100000L;
      st.lastDryBootsDodgeSuccessAt = -100000L;
      st.riposteTargetEntityId = -1;
      st.riposteAt = -100000L;
   }

   public static double upkeepMultiplier(double currentMana, double maxMana, @Nullable SkillBuild build) {
      SkillBuild skills = safe(build);
      if (skills.has("luck_still_smiling") && maxMana > 0.0) {
         double thresholdPct = skills.maxParam("luck_still_smiling", "mana_threshold_pct", 25.0);
         if (currentMana >= maxMana * thresholdPct / 100.0) {
            return 1.0;
         } else {
            double cutPct = skills.maxParam("luck_still_smiling", "upkeep_cut_pct", 30.0);
            return Math.max(0.0, 1.0 - cutPct / 100.0);
         }
      } else {
         return 1.0;
      }
   }

   public static long upkeepFreeUntil(LuckSkillRules.FighterSkills st, boolean boots, boolean gloves, long zeroUpkeepUntil) {
      return Math.max(zeroUpkeepUntil, bootsOnly(boots, gloves) ? st.bootsUpkeepPauseUntil : -100000L);
   }

   public static boolean isUpkeepPausedAt(LuckSkillRules.FighterSkills st, boolean boots, boolean gloves, long zeroUpkeepUntil, long now) {
      if (now < zeroUpkeepUntil) {
         return true;
      } else if (!bootsOnly(boots, gloves)) {
         return false;
      } else {
         for (LuckSkillRules.UpkeepGrant g : st.upkeepGrants) {
            if (now >= g.start() && now < g.end()) {
               return true;
            }
         }

         return false;
      }
   }

   public static long upkeepFreeUntilAt(LuckSkillRules.FighterSkills st, boolean boots, boolean gloves, long zeroUpkeepUntil, long now) {
      long until = now < zeroUpkeepUntil ? zeroUpkeepUntil : -100000L;
      if (bootsOnly(boots, gloves)) {
         for (LuckSkillRules.UpkeepGrant g : st.upkeepGrants) {
            if (now >= g.start() && now < g.end()) {
               until = Math.max(until, g.end());
            }
         }
      }

      return until;
   }

   public static void recordUpkeepPaid(LuckSkillRules.FighterSkills st, boolean boots, boolean gloves, double paid) {
      if (!(paid <= 0.0) && !fullCharge(boots, gloves)) {
         st.singleUpkeepPaid = round4(st.singleUpkeepPaid + paid);
         if (boots) {
            st.bootsUpkeepPaid = round4(st.bootsUpkeepPaid + paid);
         }
      }
   }

   public static double computeManaCredit(double currentMana, double maxMana, double want) {
      if (!(want > 0.0)) {
         return 0.0;
      } else {
         double amount = round4(Math.min(want, Math.max(0.0, maxMana - currentMana)));
         return amount > 0.0 ? amount : 0.0;
      }
   }

   public static LuckSkillRules.ManaRefund refundUpkeepMana(
      LuckSkillRules.FighterSkills st, double currentMana, double maxMana, double want, boolean bootsPool, String hook, @Nullable String sourceForm
   ) {
      if (!(want > 0.0)) {
         return LuckSkillRules.ManaRefund.NONE;
      } else {
         double singleAvail = Math.max(0.0, st.singleUpkeepPaid - st.singleUpkeepReclaimed);
         double avail = bootsPool ? Math.min(Math.max(0.0, st.bootsUpkeepPaid - st.bootsUpkeepReclaimed), singleAvail) : singleAvail;
         double refund = round4(Math.min(want, avail));
         if (!(refund > 1.0E-6)) {
            return LuckSkillRules.ManaRefund.NONE;
         } else {
            double credited = computeManaCredit(currentMana, maxMana, refund);
            st.singleUpkeepReclaimed = round4(st.singleUpkeepReclaimed + refund);
            if (bootsPool) {
               st.bootsUpkeepReclaimed = round4(st.bootsUpkeepReclaimed + refund);
            }

            int strandTicks = sourceForm == null ? 0 : ("luck_dry_ground".equals(hook) ? 10 : 16);
            return new LuckSkillRules.ManaRefund(refund, credited, hook, sourceForm, strandTicks);
         }
      }
   }

   public static LuckSkillRules.UpkeepGrant pauseBootsUpkeep(LuckSkillRules.FighterSkills st, long now, String rule, SkillBuild build) {
      String hook = "luck_" + rule;
      long start = now + 1L;
      int pauseTicks = (int)Math.round(safe(build).maxParam(hook, "upkeep_pause_ticks", 0.0));
      long until = start + pauseTicks;
      st.bootsUpkeepPauseUntil = Math.max(st.bootsUpkeepPauseUntil, until);
      LuckSkillRules.UpkeepGrant grant = new LuckSkillRules.UpkeepGrant(rule, start, until);
      st.upkeepGrants.removeIf(g -> now >= g.end());
      st.upkeepGrants.add(grant);
      return grant;
   }

   public static double directionalSpeedMultiplier(
      boolean boots, boolean blocked, double strafe, double forward, double strafeBackBonus, @Nullable LuckSkillRules.FighterSkills st, long now
   ) {
      if (blocked) {
         return 1.0;
      } else {
         double len = Math.hypot(strafe, forward);
         if (len < 1.0E-4) {
            return 1.0;
         } else {
            double forwardDot = forward / len;
            double mult = 1.0;
            if (boots && strafeBackBonus > 0.0 && forwardDot < 0.9999) {
               double weight = forwardDot <= 0.0 ? 1.0 : CloverLuckMeleeRules.smoothstep(1.0 - forwardDot);
               mult = 1.0 + strafeBackBonus * weight;
            }

            if (st == null) {
               return mult;
            } else {
               if (Math.abs(forwardDot) < 0.707) {
                  double strafePct = Math.max(now < st.brightSoleUntil ? st.brightSolePct : 0.0, now < st.clearAirUntil ? st.clearAirPct : 0.0);
                  if (strafePct > 0.0) {
                     mult *= 1.0 + strafePct / 100.0;
                  }
               }

               if (forwardDot < -0.35) {
                  double retreatPct = Math.max(now < st.dancingHeelUntil ? st.dancingHeelPct : 0.0, now < st.laughingRetreatUntil ? st.laughingRetreatPct : 0.0);
                  if (retreatPct > 0.0) {
                     mult *= 1.0 + retreatPct / 100.0;
                  }
               }

               return mult;
            }
         }
      }
   }

   public static double activeStrafePct(@Nullable LuckSkillRules.FighterSkills st, long now) {
      return st == null ? 0.0 : Math.max(now < st.brightSoleUntil ? st.brightSolePct : 0.0, now < st.clearAirUntil ? st.clearAirPct : 0.0);
   }

   public static double activeRetreatPct(@Nullable LuckSkillRules.FighterSkills st, long now) {
      return st == null ? 0.0 : Math.max(now < st.dancingHeelUntil ? st.dancingHeelPct : 0.0, now < st.laughingRetreatUntil ? st.laughingRetreatPct : 0.0);
   }

   public static double directionalSpeedMultiplierFromSynced(
      boolean boots, boolean blocked, double strafe, double forward, double strafeBackBonus, double syncedStrafePct, double syncedRetreatPct
   ) {
      if (blocked) {
         return 1.0;
      } else {
         double len = Math.hypot(strafe, forward);
         if (len < 1.0E-4) {
            return 1.0;
         } else {
            double forwardDot = forward / len;
            double mult = 1.0;
            if (boots && strafeBackBonus > 0.0 && forwardDot < 0.9999) {
               double weight = forwardDot <= 0.0 ? 1.0 : CloverLuckMeleeRules.smoothstep(1.0 - forwardDot);
               mult = 1.0 + strafeBackBonus * weight;
            }

            if (syncedStrafePct > 0.0 && Math.abs(forwardDot) < 0.707) {
               mult *= 1.0 + syncedStrafePct / 100.0;
            }

            if (syncedRetreatPct > 0.0 && forwardDot < -0.35) {
               mult *= 1.0 + syncedRetreatPct / 100.0;
            }

            return mult;
         }
      }
   }

   public static void onSprintStart(LuckSkillRules.FighterSkills st) {
      st.brightSoleUntil = -100000L;
      st.brightSolePct = 0.0;
   }

   public static boolean isSoloSwap(LuckSkillRules.FighterSkills st, String piece, boolean hasBoots, boolean hasGloves, int windowTicks, long now) {
      if (!hasBoots && !hasGloves) {
         String other = "boots".equals(piece) ? "gloves" : "boots";
         return other.equals(st.soloOffPiece) && now - st.soloOffAt <= windowTicks;
      } else {
         return false;
      }
   }

   public static double equipManaCost(
      double baseCost, LuckSkillRules.FighterSkills st, String piece, boolean hasBoots, boolean hasGloves, long now, @Nullable SkillBuild build
   ) {
      SkillBuild skills = safe(build);
      if (!skills.has("luck_spare_current")) {
         return baseCost;
      } else {
         int win = (int)Math.round(skills.maxParam("luck_spare_current", "swap_window_ticks", 10.0));
         return !isSoloSwap(st, piece, hasBoots, hasGloves, win, now)
            ? baseCost
            : Math.min(baseCost, skills.maxParam("luck_spare_current", "equip_cost_mana", 3.0));
      }
   }

   public static boolean canArmQuickChange(
      LuckSkillRules.FighterSkills st, String piece, boolean hasBoots, boolean hasGloves, long now, @Nullable SkillBuild build
   ) {
      SkillBuild skills = safe(build);
      if (skills.has("luck_quick_change") && now >= st.quickChangeLockoutUntil) {
         int win = (int)Math.round(skills.maxParam("luck_quick_change", "swap_window_ticks", 10.0));
         return isSoloSwap(st, piece, hasBoots, hasGloves, win, now);
      } else {
         return false;
      }
   }

   private static void startQuickChange(LuckSkillRules.FighterSkills st, long now, SkillBuild skills) {
      st.quickChangeStart = now;
      st.quickChangeUntil = now + Math.round(skills.maxParam("luck_quick_change", "hit_window_ticks", 30.0));
      st.quickChangeBonus = skills.maxParam("luck_quick_change", "bonus_hp", 1.5);
      st.quickChangeLockoutUntil = now + Math.round(skills.maxParam("luck_quick_change", "lockout_ticks", 100.0));
   }

   public static boolean onBootsOn(LuckSkillRules.FighterSkills st, boolean hasGloves, long now, @Nullable SkillBuild build) {
      boolean swapped = canArmQuickChange(st, "boots", false, hasGloves, now, build);
      return onBootsOn(st, hasGloves, swapped, now, build);
   }

   public static boolean onBootsOn(LuckSkillRules.FighterSkills st, boolean hasGloves, boolean swapped, long now, @Nullable SkillBuild build) {
      st.soloOffPiece = null;
      st.soloOffAt = -100000L;
      boolean armedQuickChange = false;
      if (swapped) {
         startQuickChange(st, now, safe(build));
         armedQuickChange = true;
      }

      st.bootsEquipSeq++;
      if (!hasGloves) {
         st.copperToeArmed = now >= st.copperToeLockoutUntil;
      } else {
         st.copperToeArmed = false;
         st.copperKnucklesArmed = false;
      }

      return armedQuickChange;
   }

   public static void onBootsOff(LuckSkillRules.FighterSkills st, boolean hasGloves, long now) {
      if (!hasGloves) {
         st.soloOffPiece = "boots";
         st.soloOffAt = now;
      }

      st.copperToeArmed = false;
      if (hasGloves && st.bootsDodgeSuccessSeq > 0) {
         st.swappedToGlovesAfterDodgeSeq = st.bootsDodgeSuccessSeq;
      }
   }

   public static boolean onGlovesOn(LuckSkillRules.FighterSkills st, boolean hasBoots, long now, @Nullable SkillBuild build) {
      boolean swapped = canArmQuickChange(st, "gloves", hasBoots, false, now, build);
      return onGlovesOn(st, hasBoots, swapped, now, build);
   }

   public static boolean onGlovesOn(LuckSkillRules.FighterSkills st, boolean hasBoots, boolean swapped, long now, @Nullable SkillBuild build) {
      st.soloOffPiece = null;
      st.soloOffAt = -100000L;
      boolean armedQuickChange = false;
      if (swapped) {
         startQuickChange(st, now, safe(build));
         armedQuickChange = true;
      }

      st.glovesEquipSeq++;
      if (!hasBoots) {
         st.copperKnucklesArmed = now >= st.copperKnucklesLockoutUntil;
         if (st.bootsDodgeSuccessSeq > 0) {
            st.swappedToGlovesAfterDodgeSeq = st.bootsDodgeSuccessSeq;
         }
      } else {
         st.copperToeArmed = false;
         st.copperKnucklesArmed = false;
      }

      return armedQuickChange;
   }

   public static void onGlovesOff(LuckSkillRules.FighterSkills st, boolean hasBoots, long now) {
      if (!hasBoots) {
         st.soloOffPiece = "gloves";
         st.soloOffAt = now;
      }

      st.copperKnucklesArmed = false;
   }

   public static void onFullChargeOn(LuckSkillRules.FighterSkills st, boolean hadBoots, boolean hadGloves) {
      st.soloOffPiece = null;
      st.soloOffAt = -100000L;
      if (!hadBoots) {
         st.bootsEquipSeq++;
      }

      if (!hadGloves) {
         st.glovesEquipSeq++;
      }

      st.copperToeArmed = false;
      st.copperKnucklesArmed = false;
   }

   public static void onEquipmentShatter(LuckSkillRules.FighterSkills st) {
      st.copperToeArmed = false;
      st.copperKnucklesArmed = false;
      st.soloOffPiece = null;
      st.soloOffAt = -100000L;
   }

   public static double dodgeDistance(boolean boots, double bareDist, double bootsDist) {
      return boots ? bootsDist : bareDist;
   }

   public static LuckSkillRules.DodgeStart onDodgeStart(
      LuckSkillRules.FighterSkills st,
      boolean boots,
      boolean gloves,
      boolean dryGround,
      double startX,
      double startY,
      double startZ,
      double bareDist,
      double bootsDist,
      int dodgeTicks,
      long now
   ) {
      double dist = dodgeDistance(boots, bareDist, bootsDist);
      st.dodgeStartTick = now;
      st.dodgeUntil = now + dodgeTicks;
      st.hasDodgeStart = true;
      st.dodgeStartX = startX;
      st.dodgeStartY = startY;
      st.dodgeStartZ = startZ;
      st.dodgeWasBootsOnly = bootsOnly(boots, gloves);
      st.dodgeDryGround = dryGround;
      st.dodgeEvaluatedStrikes.clear();
      st.brightSoleUntil = -100000L;
      st.brightSolePct = 0.0;
      return new LuckSkillRules.DodgeStart(dist, st.dodgeUntil - 1L, boots);
   }

   public static LuckSkillRules.DodgeEvade checkDodgeEvadeMelee(
      LuckSkillRules.FighterSkills st,
      long now,
      long strikeId,
      int attackerEntityId,
      double attackerX,
      double attackerZ,
      double currentX,
      double currentZ,
      double reach,
      long currentDodgeReady,
      SkillBuild build
   ) {
      if (st.hasDodgeStart && now >= st.dodgeStartTick && now < st.dodgeUntil) {
         double distStart = Math.hypot(st.dodgeStartX - attackerX, st.dodgeStartZ - attackerZ);
         double distNow = Math.hypot(currentX - attackerX, currentZ - attackerZ);
         return distStart <= reach && distNow > reach
            ? recordDodgeSuccess(st, now, strikeId, attackerEntityId, currentDodgeReady, build)
            : LuckSkillRules.DodgeEvade.NONE;
      } else {
         return LuckSkillRules.DodgeEvade.NONE;
      }
   }

   public static LuckSkillRules.DodgeEvade checkDodgeEvadeProjectile(
      LuckSkillRules.FighterSkills st,
      long now,
      long strikeId,
      int attackerEntityId,
      double prevX,
      double prevZ,
      double endX,
      double endZ,
      double currentX,
      double currentZ,
      long currentDodgeReady,
      SkillBuild build
   ) {
      if (st.hasDodgeStart && now >= st.dodgeStartTick && now < st.dodgeUntil) {
         double distStart = segmentDistanceXZ(prevX, prevZ, endX, endZ, st.dodgeStartX, st.dodgeStartZ);
         double distNow = segmentDistanceXZ(prevX, prevZ, endX, endZ, currentX, currentZ);
         return distStart <= 0.72 && distNow > 0.72
            ? recordDodgeSuccess(st, now, strikeId, attackerEntityId, currentDodgeReady, build)
            : LuckSkillRules.DodgeEvade.NONE;
      } else {
         return LuckSkillRules.DodgeEvade.NONE;
      }
   }

   public static LuckSkillRules.DodgeEvade recordDodgeSuccess(
      LuckSkillRules.FighterSkills st, long now, long strikeId, int attackerEntityId, long currentDodgeReady, SkillBuild build
   ) {
      if (st.hasDodgeStart && st.dodgeEvaluatedStrikes.add(strikeId)) {
         SkillBuild skills = safe(build);
         boolean wasBoots = st.dodgeWasBootsOnly;
         boolean dancingTriggered = false;
         boolean tooSlowTriggered = false;
         long nextReady = currentDodgeReady;
         boolean riposteArmed = false;
         if (wasBoots) {
            st.bootsDodgeSuccessSeq++;
            st.lastBootsDodgeSuccessAt = now;
            if (st.dodgeDryGround) {
               st.dryBootsDodgeSuccessSeq++;
               st.lastDryBootsDodgeSuccessAt = now;
            }

            int maxDodgeTicks = (int)Math.round(skills.maxParam("luck_dancing_heel", "dodge_ticks", 5.0));
            if (skills.has("luck_dancing_heel") && now - st.dodgeStartTick < maxDodgeTicks) {
               st.dancingHeelStart = now;
               st.dancingHeelUntil = now + Math.round(skills.maxParam("luck_dancing_heel", "walk_ticks", 30.0));
               st.dancingHeelPct = skills.maxParam("luck_dancing_heel", "retreat_speed_pct", 35.0);
               dancingTriggered = true;
            }

            if (skills.has("luck_too_slow") && now >= st.tooSlowLockoutUntil) {
               long readyAfter = Math.round(skills.maxParam("luck_too_slow", "ready_after_ticks", 10.0));
               nextReady = Math.min(currentDodgeReady, now + readyAfter);
               st.tooSlowLockoutUntil = now + Math.round(skills.maxParam("luck_too_slow", "lockout_ticks", 80.0));
               tooSlowTriggered = true;
            }

            if (skills.has("luck_lightning_riposte") && now >= st.riposteLockoutUntil && st.riposteTargetEntityId < 0 && attackerEntityId >= 0) {
               st.riposteTargetEntityId = attackerEntityId;
               st.riposteAt = st.dodgeUntil;
               riposteArmed = true;
            }
         }

         return new LuckSkillRules.DodgeEvade(true, wasBoots, st.dodgeDryGround, dancingTriggered, tooSlowTriggered, nextReady, riposteArmed);
      } else {
         return LuckSkillRules.DodgeEvade.NONE;
      }
   }

   public static LuckSkillRules.RiposteResolution resolveRiposte(
      LuckSkillRules.FighterSkills st, boolean ownerAlive, boolean targetAlive, double flatDist, boolean hasLineOfSight, long now, @Nullable SkillBuild build
   ) {
      if (st.riposteTargetEntityId >= 0 && now >= st.riposteAt) {
         st.riposteTargetEntityId = -1;
         st.riposteAt = -100000L;
         SkillBuild skills = safe(build);
         if (ownerAlive && targetAlive && skills.has("luck_lightning_riposte")) {
            double range = skills.maxParam("luck_lightning_riposte", "range_blocks", 4.0);
            if (!(flatDist > range + 1.0E-9) && hasLineOfSight) {
               double damageHp = skills.maxParam("luck_lightning_riposte", "damage_hp", 1.5);
               int lockoutTicks = (int)Math.round(skills.maxParam("luck_lightning_riposte", "lockout_ticks", 80.0));
               st.riposteLockoutUntil = now + lockoutTicks;
               return new LuckSkillRules.RiposteResolution(true, damageHp, lockoutTicks);
            } else {
               return LuckSkillRules.RiposteResolution.NONE;
            }
         } else {
            return LuckSkillRules.RiposteResolution.NONE;
         }
      } else {
         return LuckSkillRules.RiposteResolution.NONE;
      }
   }

   public static LuckSkillRules.MeleePreHit computeMeleePreHit(
      LuckSkillRules.FighterSkills st,
      boolean boots,
      boolean gloves,
      int meleeForm,
      boolean finisher,
      boolean sneaking,
      boolean willGuard,
      long now,
      SkillBuild build
   ) {
      SkillBuild skills = safe(build);
      boolean inBootsOnly = bootsOnly(boots, gloves) && meleeForm == 2;
      boolean inGlovesOnly = glovesOnly(boots, gloves) && meleeForm == 1;
      boolean trainedFinisher = inBootsOnly || inGlovesOnly && skills.has("luck_street_current");
      boolean slowMode = sneaking && skills.has("luck_current_break");
      double finisherBonus = finisher && trainedFinisher && !willGuard && !slowMode ? skills.maxParam("luck_forked_anklet", "finisher_bonus_hp", 0.0) : 0.0;
      int cbWindow = skills.has("luck_closed_circuit")
         ? (int)Math.round(skills.maxParam("luck_closed_circuit", "window_ticks", 20.0))
         : (int)Math.round(skills.maxParam("luck_counterbeat", "window_ticks", 20.0));
      boolean counterbeatEligible = !willGuard
         && st.bootsDodgeSuccessSeq > 0
         && st.counterbeatDodgeSeq != st.bootsDodgeSuccessSeq
         && now <= st.lastBootsDodgeSuccessAt + cbWindow
         && now >= st.counterbeatLockoutUntil;
      double counterbeatBonus = 0.0;
      boolean closedCircuitPending = false;
      if (counterbeatEligible && skills.has("luck_closed_circuit")) {
         counterbeatBonus = skills.maxParam("luck_closed_circuit", "bonus_hp", 0.0);
         closedCircuitPending = true;
      } else if (counterbeatEligible && skills.has("luck_counterbeat")) {
         counterbeatBonus = skills.maxParam("luck_counterbeat", "damage_hp", 0.9);
      }

      double quickBonus = skills.has("luck_quick_change") && now < st.quickChangeUntil ? st.quickChangeBonus : 0.0;
      return new LuckSkillRules.MeleePreHit(finisherBonus, counterbeatEligible, counterbeatBonus, closedCircuitPending, quickBonus);
   }

   public static LuckSkillRules.MeleePostHit onMeleePostHit(
      LuckSkillRules.FighterSkills st,
      LuckSkillRules.MeleePreHit pre,
      boolean boots,
      boolean gloves,
      int meleeForm,
      boolean finisher,
      boolean overchargedFullCharge,
      boolean guarded,
      double dealt,
      double currentMana,
      double maxMana,
      long now,
      SkillBuild build
   ) {
      if (pre.quickChangeBonusHp() > 0.0) {
         st.quickChangeUntil = -100000L;
      }

      if (!(dealt > 0.0)) {
         return new LuckSkillRules.MeleePostHit(
            false,
            0.0,
            false,
            0.0,
            false,
            0.0,
            0.0,
            false,
            0.0,
            null,
            false,
            0.0,
            -100000L,
            LuckSkillRules.ManaRefund.NONE,
            LuckSkillRules.ManaRefund.NONE,
            false,
            LuckSkillRules.ManaRefund.NONE,
            false,
            false
         );
      } else {
         SkillBuild skills = safe(build);
         boolean clean = !guarded;
         boolean inBootsOnly = bootsOnly(boots, gloves) && meleeForm == 2;
         boolean inGlovesOnly = glovesOnly(boots, gloves) && meleeForm == 1;
         double runningMana = currentMana;
         boolean quickChangeTriggered = pre.quickChangeBonusHp() > 0.0;
         double quickChangeApplied = quickChangeTriggered ? round2(guarded ? pre.quickChangeBonusHp() * 0.25 : pre.quickChangeBonusHp()) : 0.0;
         boolean overchargedContact = clean && pre.finisherBonusHp() > 0.0;
         boolean closedCircuitTriggered = false;
         double closedCircuitClaimed = 0.0;
         double closedCircuitCredited = 0.0;
         boolean counterbeatTriggered = false;
         double counterbeatBonusHp = 0.0;
         if (clean && pre.counterbeatEligible()) {
            if (pre.closedCircuitPending()) {
               double want = skills.maxParam("luck_closed_circuit", "refund_mana", 2.0);
               LuckSkillRules.ManaRefund ref = refundUpkeepMana(st, currentMana, maxMana, want, true, "luck_closed_circuit", null);
               runningMana = round4(currentMana + ref.credited());
               st.counterbeatDodgeSeq = st.bootsDodgeSuccessSeq;
               st.counterbeatLockoutUntil = now + Math.round(skills.maxParam("luck_closed_circuit", "lockout_ticks", 160.0));
               if (ref.claimed() > 0.0) {
                  closedCircuitTriggered = true;
                  closedCircuitClaimed = ref.claimed();
                  closedCircuitCredited = ref.credited();
               }
            } else if (pre.counterbeatBonusHp() > 0.0) {
               st.counterbeatDodgeSeq = st.bootsDodgeSuccessSeq;
               st.counterbeatLockoutUntil = now + Math.round(skills.maxParam("luck_counterbeat", "lockout_ticks", 160.0));
               counterbeatTriggered = true;
               counterbeatBonusHp = pre.counterbeatBonusHp();
            }
         }

         LuckSkillRules.UpkeepGrant rainRunnerPause = null;
         if (inBootsOnly
            && skills.has("luck_rain_runner")
            && st.bootsDodgeSuccessSeq > 0
            && now <= st.lastBootsDodgeSuccessAt + Math.round(skills.maxParam("luck_rain_runner", "window_ticks", 20.0))
            && now >= st.rainRunnerLockoutUntil) {
            rainRunnerPause = pauseBootsUpkeep(st, now, "rain_runner", skills);
            st.rainRunnerLockoutUntil = now + Math.round(skills.maxParam("luck_rain_runner", "lockout_ticks", 120.0));
         }

         boolean liveGroundArmed = false;
         double liveGroundAbsorb = 0.0;
         long liveGroundUntil = -100000L;
         if (clean
            && inGlovesOnly
            && skills.has("luck_live_ground")
            && st.bootsDodgeSuccessSeq > 0
            && st.swappedToGlovesAfterDodgeSeq == st.bootsDodgeSuccessSeq
            && now <= st.lastBootsDodgeSuccessAt + Math.round(skills.maxParam("luck_live_ground", "window_ticks", 20.0))
            && now >= st.liveGroundLockoutUntil) {
            long win = Math.round(skills.maxParam("luck_live_ground", "window_ticks", 20.0));
            st.liveGroundStart = now;
            st.liveGroundUntil = now + win;
            st.liveGroundAbsorb = skills.maxParam("luck_live_ground", "max_absorbed_hp", 1.5);
            st.liveGroundLockoutUntil = now + Math.round(skills.maxParam("luck_live_ground", "lockout_ticks", 160.0));
            liveGroundArmed = true;
            liveGroundAbsorb = st.liveGroundAbsorb;
            liveGroundUntil = st.liveGroundUntil;
         }

         LuckSkillRules.ManaRefund copperToeRefund = LuckSkillRules.ManaRefund.NONE;
         if (inBootsOnly && finisher && skills.has("luck_copper_toe") && st.copperToeArmed && now >= st.copperToeLockoutUntil) {
            double want = skills.maxParam("luck_copper_toe", "refund_mana", 3.0);
            double credited = computeManaCredit(runningMana, maxMana, want);
            runningMana = round4(runningMana + credited);
            st.copperToeArmed = false;
            st.copperToePaidSeq = st.bootsEquipSeq;
            st.copperToeLockoutUntil = now + Math.round(skills.maxParam("luck_copper_toe", "lockout_ticks", 200.0));
            if (credited > 0.0) {
               copperToeRefund = new LuckSkillRules.ManaRefund(want, credited, "luck_copper_toe", "boots", 16);
            }
         }

         LuckSkillRules.ManaRefund copperKnucklesRefund = LuckSkillRules.ManaRefund.NONE;
         if (clean && inGlovesOnly && finisher && skills.has("luck_copper_knuckles") && st.copperKnucklesArmed && now >= st.copperKnucklesLockoutUntil) {
            double want = skills.maxParam("luck_copper_knuckles", "refund_mana", 3.0);
            double credited = computeManaCredit(runningMana, maxMana, want);
            runningMana = round4(runningMana + credited);
            st.copperKnucklesArmed = false;
            st.copperKnucklesPaidSeq = st.glovesEquipSeq;
            st.copperKnucklesLockoutUntil = now + Math.round(skills.maxParam("luck_copper_knuckles", "lockout_ticks", 200.0));
            if (credited > 0.0) {
               copperKnucklesRefund = new LuckSkillRules.ManaRefund(want, credited, "luck_copper_knuckles", "gloves", 16);
            }
         }

         boolean brightSoleTriggered = false;
         if (clean && inBootsOnly && finisher && skills.has("luck_bright_sole")) {
            st.brightSoleStart = now;
            st.brightSoleUntil = now + Math.round(skills.maxParam("luck_bright_sole", "window_ticks", 30.0));
            st.brightSolePct = skills.maxParam("luck_bright_sole", "side_speed_pct", 30.0);
            brightSoleTriggered = true;
         }

         LuckSkillRules.ManaRefund dryGroundRefund = LuckSkillRules.ManaRefund.NONE;
         if (finisher
            && !fullCharge(boots, gloves)
            && meleeForm != 3
            && skills.has("luck_dry_ground")
            && st.dryBootsDodgeSuccessSeq > 0
            && st.dryGroundDodgeSeq != st.dryBootsDodgeSuccessSeq
            && now <= st.lastDryBootsDodgeSuccessAt + Math.round(skills.maxParam("luck_dry_ground", "window_ticks", 24.0))
            && now >= st.dryGroundLockoutUntil) {
            double want = skills.maxParam("luck_dry_ground", "mana_refund", 2.0);
            String host = meleeForm == 1 ? "gloves" : "boots";
            LuckSkillRules.ManaRefund ref = refundUpkeepMana(st, runningMana, maxMana, want, true, "luck_dry_ground", host);
            runningMana = round4(runningMana + ref.credited());
            if (ref.claimed() > 0.0) {
               st.dryGroundDodgeSeq = st.dryBootsDodgeSuccessSeq;
               st.dryGroundLockoutUntil = now + Math.round(skills.maxParam("luck_dry_ground", "lockout_ticks", 200.0));
               dryGroundRefund = ref;
            }
         }

         boolean laughingRetreatTriggered = false;
         if (guarded && inBootsOnly && finisher && skills.has("luck_laughing_retreat") && now >= st.laughingRetreatLockoutUntil) {
            st.laughingRetreatStart = now;
            st.laughingRetreatUntil = now + Math.round(skills.maxParam("luck_laughing_retreat", "window_ticks", 30.0));
            st.laughingRetreatPct = skills.maxParam("luck_laughing_retreat", "move_pct", 50.0);
            st.laughingRetreatLockoutUntil = now + Math.round(skills.maxParam("luck_laughing_retreat", "lockout_ticks", 160.0));
            laughingRetreatTriggered = true;
         }

         boolean trySpark = !overchargedFullCharge && clean && finisher;
         return new LuckSkillRules.MeleePostHit(
            overchargedContact,
            pre.finisherBonusHp(),
            quickChangeTriggered,
            quickChangeApplied,
            closedCircuitTriggered,
            closedCircuitClaimed,
            closedCircuitCredited,
            counterbeatTriggered,
            counterbeatBonusHp,
            rainRunnerPause,
            liveGroundArmed,
            liveGroundAbsorb,
            liveGroundUntil,
            copperToeRefund,
            copperKnucklesRefund,
            brightSoleTriggered,
            dryGroundRefund,
            laughingRetreatTriggered,
            trySpark
         );
      }
   }

   @Nullable
   public static LuckSkillRules.PendingSpark tryStartSkippingSpark(
      LuckSkillRules.FighterSkills st,
      int nextSparkId,
      String ownerId,
      boolean boots,
      boolean gloves,
      int meleeForm,
      boolean sneaking,
      String primaryId,
      int primaryEntityId,
      double primaryX,
      double primaryY,
      double primaryZ,
      List<LuckSkillRules.SparkCandidate> candidates,
      BiPredicate<LuckSkillRules.SparkCandidate, double[]> hasLineOfSight,
      long now,
      SkillBuild build
   ) {
      SkillBuild skills = safe(build);
      if (!fullCharge(boots, gloves) && skills.has("luck_skipping_spark")) {
         boolean inBoots = bootsOnly(boots, gloves) && meleeForm == 2;
         boolean inGloves = glovesOnly(boots, gloves) && meleeForm == 1 && skills.has("luck_street_current");
         if (!inBoots && !inGloves) {
            return null;
         } else if (now < st.sparkLockoutUntil) {
            return null;
         } else {
            String pageHook = inGloves ? "luck_street_current" : "luck_skipping_spark";
            double baseReach = skills.maxParam(pageHook, "search_blocks", 2.0);
            double searchBlocks = skills.maxParam("luck_far_conductor", "search_blocks", baseReach);
            double radiusBlocks = skills.maxParam(pageHook, "radius_blocks", 0.45);
            double heightBlocks = skills.maxParam("luck_skipping_spark", "height_blocks", 1.8);
            boolean slowMode = sneaking && skills.has("luck_current_break");
            int delayTicks = (int)Math.round(
               slowMode ? skills.maxParam("luck_current_break", "warning_ticks", 14.0) : skills.maxParam(pageHook, "delay_ticks", 10.0)
            );
            boolean forked = skills.has("luck_forked_anklet");
            double baseDamageHp = skills.maxParam(pageHook, "damage_hp", 2.5);
            String damageHook = slowMode ? "luck_current_break" : (forked ? "luck_forked_anklet" : pageHook);
            double damageHp = skills.maxParam(damageHook, "damage_hp", 0.0);
            int lockoutTicks = (int)Math.round(
               forked
                  ? skills.maxParam("luck_forked_anklet", slowMode ? "slow_cycle_ticks" : "damage_cycle_ticks", 160.0)
                  : skills.maxParam(pageHook, "lockout_ticks", 120.0)
            );
            double[] originPos = new double[]{primaryX, primaryY, primaryZ};
            List<LuckSkillRules.SparkCandidate> eligible = new ArrayList<>();

            for (LuckSkillRules.SparkCandidate c : candidates) {
               if (!c.stableId().equals(primaryId)) {
                  double dist = Math.hypot(c.x() - primaryX, c.z() - primaryZ);
                  if (dist <= searchBlocks + 1.0E-9 && hasLineOfSight.test(c, originPos)) {
                     eligible.add(c);
                  }
               }
            }

            if (eligible.isEmpty()) {
               return null;
            } else {
               eligible.sort(
                  Comparator.<LuckSkillRules.SparkCandidate>comparingDouble(cx -> Math.hypot(cx.x() - primaryX, cx.z() - primaryZ))
                     .thenComparing(LuckSkillRules.SparkCandidate::stableId)
               );
               LuckSkillRules.SparkCandidate secondary = eligible.getFirst();
               double bestDist = Math.hypot(secondary.x() - primaryX, secondary.z() - primaryZ);

               for (int i = 1; i < eligible.size(); i++) {
                  LuckSkillRules.SparkCandidate cx = eligible.get(i);
                  double d = Math.hypot(cx.x() - primaryX, cx.z() - primaryZ);
                  if (Math.abs(d - bestDist) <= 1.0E-6 && cx.stableId().compareTo(secondary.stableId()) < 0) {
                     secondary = cx;
                  }
               }

               st.sparkLockoutUntil = now + lockoutTicks;
               String sourceForm = inBoots ? "boots" : "gloves";
               String limb = inBoots ? "LeftLeg" : "RightArm";
               double slowPct = slowMode ? skills.maxParam("luck_current_break", "walk_slow_pct", 20.0) : 0.0;
               int slowTicks = slowMode ? (int)Math.round(skills.maxParam("luck_current_break", "slow_ticks", 24.0)) : 0;
               return new LuckSkillRules.PendingSpark(
                  nextSparkId,
                  ownerId,
                  sourceForm,
                  limb,
                  primaryId,
                  primaryEntityId,
                  primaryX,
                  primaryY,
                  primaryZ,
                  secondary.stableId(),
                  secondary.entityId(),
                  secondary.x(),
                  secondary.y(),
                  secondary.z(),
                  secondary.groundY(),
                  radiusBlocks,
                  heightBlocks,
                  now,
                  delayTicks,
                  slowMode,
                  damageHp,
                  baseDamageHp,
                  slowPct,
                  slowTicks,
                  forked,
                  skills
               );
            }
         }
      } else {
         return null;
      }
   }

   public static LuckSkillRules.SparkResolution resolveSpark(
      LuckSkillRules.PendingSpark sp,
      LuckSkillRules.FighterSkills ownerSkills,
      boolean ownerAlive,
      boolean targetAlive,
      double tgtX,
      double tgtY,
      double tgtZ,
      boolean targetGuarded,
      boolean targetSlowImmune,
      @Nullable LuckSkillRules.SlowState targetSlow,
      LuckSkillRules.CoverTrace coverTrace,
      LuckSkillRules.SparkDamageCallback damageCallback,
      double ownerMana,
      double ownerMaxMana,
      long now
   ) {
      return resolveSpark(
         sp,
         ownerSkills,
         ownerAlive,
         targetAlive,
         tgtX,
         tgtY,
         tgtZ,
         targetGuarded,
         targetSlowImmune,
         targetSlow,
         null,
         coverTrace,
         damageCallback,
         ownerMana,
         ownerMaxMana,
         now
      );
   }

   public static LuckSkillRules.SparkResolution resolveSpark(
      LuckSkillRules.PendingSpark sp,
      LuckSkillRules.FighterSkills ownerSkills,
      boolean ownerAlive,
      boolean targetAlive,
      double tgtX,
      double tgtY,
      double tgtZ,
      boolean targetGuarded,
      boolean targetSlowImmune,
      @Nullable LuckSkillRules.SlowState targetSlow,
      @Nullable LuckSkillRules.SparkSlowCallback slowCallback,
      LuckSkillRules.CoverTrace coverTrace,
      LuckSkillRules.SparkDamageCallback damageCallback,
      double ownerMana,
      double ownerMaxMana,
      long now
   ) {
      sp.resolved = true;
      sp.impactTick = now;
      SkillBuild skills = safe(sp.buildSnapshot);
      double destX = targetAlive ? tgtX : sp.spotX;
      double destY = targetAlive ? tgtY : sp.spotY;
      double destZ = targetAlive ? tgtZ : sp.spotZ;
      double fromX = sp.primaryX;
      double fromY = sp.primaryY + 0.9;
      double fromZ = sp.primaryZ;
      double toY = destY + 0.9;
      double entry = coverTrace.entry(fromX, fromY, fromZ, destX, toY, destZ);
      boolean snuffed = entry < 1.0;
      double snuffX = snuffed ? fromX + (destX - fromX) * entry : 0.0;
      double snuffY = snuffed ? fromY + (toY - fromY) * entry : 0.0;
      double snuffZ = snuffed ? fromZ + (destZ - fromZ) * entry : 0.0;
      boolean inRadius = targetAlive && Math.hypot(tgtX - sp.spotX, tgtZ - sp.spotZ) <= sp.radius + 1.0E-6;
      double aboveMark = targetAlive ? tgtY - sp.groundY : Double.POSITIVE_INFINITY;
      boolean inHeight = aboveMark >= -1.0E-6 && aboveMark <= sp.height + 1.0E-6;
      boolean hit = ownerAlive && targetAlive && !snuffed && inRadius && inHeight;
      if (!hit) {
         sp.hit = false;
         sp.snuffed = snuffed;
         sp.snuffX = snuffX;
         sp.snuffY = snuffY;
         sp.snuffZ = snuffZ;
         sp.end = now + 8L;
         boolean clearAirTriggered = false;
         if (ownerAlive && skills.has("luck_clear_air")) {
            ownerSkills.clearAirHost = sp.sourceForm;
            ownerSkills.clearAirStart = now;
            ownerSkills.clearAirUntil = now + Math.round(skills.maxParam("luck_clear_air", "window_ticks", 30.0));
            ownerSkills.clearAirPct = skills.maxParam("luck_clear_air", "side_speed_pct", 35.0);
            clearAirTriggered = true;
         }

         return new LuckSkillRules.SparkResolution(
            false, false, snuffed, snuffX, snuffY, snuffZ, sp.slowMode, targetGuarded, 0.0, 0, LuckSkillRules.ManaRefund.NONE, clearAirTriggered
         );
      } else {
         double dealt = 0.0;
         int slowDur = 0;
         boolean effectiveHit;
         if (sp.slowMode) {
            if (targetGuarded || targetSlowImmune) {
               slowDur = 0;
            } else if (slowCallback != null) {
               slowDur = Math.max(0, slowCallback.apply(sp.slowPct, sp.slowTicks));
            } else {
               slowDur = targetSlow == null ? 0 : applySharedSlow(targetSlow, now, false, sp.slowPct, sp.slowTicks, sp.ownerId);
            }

            effectiveHit = slowDur > 0;
            sp.hit = effectiveHit;
            sp.end = now + Math.max(12L, slowDur + 2L);
         } else {
            dealt = damageCallback.apply(sp.damageHp, targetGuarded);
            effectiveHit = dealt > 0.0;
            sp.hit = effectiveHit;
            sp.dealtHp = dealt;
            sp.end = now + 14L;
         }

         LuckSkillRules.ManaRefund afterglow = LuckSkillRules.ManaRefund.NONE;
         if (effectiveHit && skills.has("luck_blue_afterglow") && now >= ownerSkills.blueAfterglowLockoutUntil) {
            double want = skills.maxParam("luck_blue_afterglow", "refund_mana", 2.0);
            LuckSkillRules.ManaRefund ref = refundUpkeepMana(ownerSkills, ownerMana, ownerMaxMana, want, false, "luck_blue_afterglow", sp.sourceForm);
            if (ref.claimed() > 0.0) {
               ownerSkills.blueAfterglowLockoutUntil = now + Math.round(skills.maxParam("luck_blue_afterglow", "lockout_ticks", 200.0));
               afterglow = ref;
            }
         }

         return new LuckSkillRules.SparkResolution(true, effectiveHit, false, 0.0, 0.0, 0.0, sp.slowMode, targetGuarded, dealt, slowDur, afterglow, false);
      }
   }

   public static int applySharedSlow(LuckSkillRules.SlowState sl, long now, boolean slowImmune, double pct, int ticks, String sourceId) {
      if (!slowImmune && ticks > 0 && pct > 0.0) {
         if (now >= sl.resetAt) {
            sl.count = 0;
         }

         double mult = SLOW_REPEAT[Math.min(sl.count, SLOW_REPEAT.length - 1)];
         int dur = (int)Math.round(ticks * mult);
         if (dur <= 0) {
            return 0;
         } else {
            sl.count++;
            sl.resetAt = now + 240L;
            double amount = pct / 100.0;
            if (now >= sl.until) {
               sl.start = now;
            }

            sl.amount = now < sl.until ? Math.max(sl.amount, amount) : amount;
            sl.until = Math.max(sl.until, now + dur);
            sl.source = sourceId;
            return dur;
         }
      } else {
         return 0;
      }
   }

   public static LuckSkillRules.IncomingAbsorb absorbIncomingDamage(LuckSkillRules.FighterSkills st, long now, double amount) {
      if (now < st.liveGroundUntil && st.liveGroundAbsorb > 0.0 && amount > 0.0) {
         double absorbed = round2(Math.min(amount, st.liveGroundAbsorb));
         double remaining = Math.max(0.0, amount - absorbed);
         st.liveGroundUntil = -100000L;
         st.liveGroundAbsorb = 0.0;
         return new LuckSkillRules.IncomingAbsorb(absorbed, remaining);
      } else {
         return new LuckSkillRules.IncomingAbsorb(0.0, amount);
      }
   }

   public static List<LuckSkillRules.ActiveStatusCue> activeStatusCues(LuckSkillRules.FighterSkills st, boolean boots, boolean gloves, long now) {
      List<LuckSkillRules.ActiveStatusCue> out = new ArrayList<>(4);
      if (now < st.liveGroundUntil && st.liveGroundAbsorb > 0.0) {
         out.add(new LuckSkillRules.ActiveStatusCue("gloves", "cuff", st.liveGroundStart, st.liveGroundUntil));
      }

      boolean bright = now < st.brightSoleUntil;
      boolean clear = now < st.clearAirUntil;
      if (clear && (!bright || st.clearAirPct >= st.brightSolePct)) {
         out.add(new LuckSkillRules.ActiveStatusCue(st.clearAirHost == null ? "boots" : st.clearAirHost, "clear_air", st.clearAirStart, st.clearAirUntil));
      } else if (bright) {
         out.add(new LuckSkillRules.ActiveStatusCue("boots", "bright_sole", st.brightSoleStart, st.brightSoleUntil));
      }

      boolean dancing = now < st.dancingHeelUntil;
      boolean laughing = now < st.laughingRetreatUntil;
      if (!laughing || dancing && !(st.laughingRetreatPct >= st.dancingHeelPct)) {
         if (dancing) {
            out.add(new LuckSkillRules.ActiveStatusCue("boots", "dancing_heel", st.dancingHeelStart, st.dancingHeelUntil));
         }
      } else {
         out.add(new LuckSkillRules.ActiveStatusCue("boots", "laughing_retreat", st.laughingRetreatStart, st.laughingRetreatUntil));
      }

      if (bootsOnly(boots, gloves)) {
         LuckSkillRules.UpkeepGrant best = null;

         for (LuckSkillRules.UpkeepGrant g : st.upkeepGrants) {
            if (now >= g.start() && now < g.end() && (best == null || g.end() > best.end())) {
               best = g;
            }
         }

         if (best != null) {
            out.add(new LuckSkillRules.ActiveStatusCue("boots", best.rule(), best.start(), best.end()));
         }
      }

      return out;
   }

   public static double segmentDistanceXZ(double ax, double az, double bx, double bz, double px, double pz) {
      double vx = bx - ax;
      double vz = bz - az;
      double l2 = vx * vx + vz * vz;
      double u = l2 > 1.0E-6 ? Math.clamp(((px - ax) * vx + (pz - az) * vz) / l2, 0.0, 1.0) : 0.0;
      return Math.hypot(px - (ax + vx * u), pz - (az + vz * u));
   }

   public record ActiveStatusCue(String host, String kind, long from, long until) {
   }

   @FunctionalInterface
   public interface CoverTrace {
      double entry(double var1, double var3, double var5, double var7, double var9, double var11);
   }

   public record DodgeEvade(
      boolean succeeded,
      boolean bootsOnly,
      boolean dryGround,
      boolean dancingHeelTriggered,
      boolean tooSlowTriggered,
      long nextDodgeReady,
      boolean riposteArmed
   ) {
      public static final LuckSkillRules.DodgeEvade NONE = new LuckSkillRules.DodgeEvade(false, false, false, false, false, 0L, false);
   }

   public record DodgeStart(double distance, long plantTick, boolean emitStreak) {
   }

   public static final class FighterSkills {
      public int bootsEquipSeq;
      public int glovesEquipSeq;
      public boolean copperToeArmed;
      public boolean copperKnucklesArmed;
      public int copperToePaidSeq;
      public long copperToeLockoutUntil = -100000L;
      public int copperKnucklesPaidSeq;
      public long copperKnucklesLockoutUntil = -100000L;
      @Nullable
      public String soloOffPiece;
      public long soloOffAt = -100000L;
      public long quickChangeStart = -100000L;
      public long quickChangeUntil = -100000L;
      public double quickChangeBonus;
      public long quickChangeLockoutUntil = -100000L;
      public long bootsUpkeepPauseUntil = -100000L;
      public final List<LuckSkillRules.UpkeepGrant> upkeepGrants = new ArrayList<>(2);
      public double bootsUpkeepPaid;
      public double bootsUpkeepReclaimed;
      public double singleUpkeepPaid;
      public double singleUpkeepReclaimed;
      public long brightSoleStart = -100000L;
      public long brightSoleUntil = -100000L;
      public double brightSolePct;
      public long clearAirStart = -100000L;
      public long clearAirUntil = -100000L;
      public double clearAirPct;
      @Nullable
      public String clearAirHost;
      public long dancingHeelStart = -100000L;
      public long dancingHeelUntil = -100000L;
      public double dancingHeelPct;
      public long laughingRetreatStart = -100000L;
      public long laughingRetreatUntil = -100000L;
      public double laughingRetreatPct;
      public long laughingRetreatLockoutUntil = -100000L;
      public long sparkLockoutUntil = -100000L;
      public long blueAfterglowLockoutUntil = -100000L;
      public long dodgeStartTick = -100000L;
      public long dodgeUntil = -100000L;
      public boolean hasDodgeStart;
      public double dodgeStartX;
      public double dodgeStartY;
      public double dodgeStartZ;
      public boolean dodgeWasBootsOnly;
      public boolean dodgeDryGround;
      public final Set<Long> dodgeEvaluatedStrikes = new HashSet<>();
      public int bootsDodgeSuccessSeq;
      public long lastBootsDodgeSuccessAt = -100000L;
      public int dryBootsDodgeSuccessSeq;
      public long lastDryBootsDodgeSuccessAt = -100000L;
      public int swappedToGlovesAfterDodgeSeq;
      public long rainRunnerLockoutUntil = -100000L;
      public int counterbeatDodgeSeq;
      public long counterbeatLockoutUntil = -100000L;
      public long tooSlowLockoutUntil = -100000L;
      public int riposteTargetEntityId = -1;
      public long riposteAt = -100000L;
      public long riposteLockoutUntil = -100000L;
      public int dryGroundDodgeSeq;
      public long dryGroundLockoutUntil = -100000L;
      public long liveGroundStart = -100000L;
      public long liveGroundUntil = -100000L;
      public double liveGroundAbsorb;
      public long liveGroundLockoutUntil = -100000L;

      public void initInitiallyWorn(boolean boots, boolean gloves) {
         this.bootsEquipSeq = boots ? 1 : 0;
         this.glovesEquipSeq = gloves ? 1 : 0;
         this.copperToeArmed = boots && !gloves;
         this.copperKnucklesArmed = gloves && !boots;
      }
   }

   public record IncomingAbsorb(double absorbed, double remaining) {
   }

   public record ManaRefund(double claimed, double credited, String hook, @Nullable String sourceForm, int strandTicks) {
      public static final LuckSkillRules.ManaRefund NONE = new LuckSkillRules.ManaRefund(0.0, 0.0, "", null, 0);
   }

   public record MeleePostHit(
      boolean overchargedContact,
      double overchargedBonusHp,
      boolean quickChangeTriggered,
      double quickChangeAppliedHp,
      boolean closedCircuitTriggered,
      double closedCircuitClaimed,
      double closedCircuitCredited,
      boolean counterbeatTriggered,
      double counterbeatBonusHp,
      @Nullable LuckSkillRules.UpkeepGrant rainRunnerPause,
      boolean liveGroundArmed,
      double liveGroundAbsorb,
      long liveGroundUntil,
      LuckSkillRules.ManaRefund copperToeRefund,
      LuckSkillRules.ManaRefund copperKnucklesRefund,
      boolean brightSoleTriggered,
      LuckSkillRules.ManaRefund dryGroundRefund,
      boolean laughingRetreatTriggered,
      boolean trySkippingSpark
   ) {
   }

   public record MeleePreHit(
      double finisherBonusHp, boolean counterbeatEligible, double counterbeatBonusHp, boolean closedCircuitPending, double quickChangeBonusHp
   ) {
      public static final LuckSkillRules.MeleePreHit NONE = new LuckSkillRules.MeleePreHit(0.0, false, 0.0, false, 0.0);
   }

   public static final class PendingSpark {
      public final int id;
      public final String ownerId;
      public final String sourceForm;
      public final String contactLimb;
      public final String primaryId;
      public final int primaryEntityId;
      public final double primaryX;
      public final double primaryY;
      public final double primaryZ;
      public final String targetId;
      public final int targetEntityId;
      public final double spotX;
      public final double spotY;
      public final double spotZ;
      public final double groundY;
      public final double radius;
      public final double height;
      public final long start;
      public final long at;
      public final int delay;
      public long end;
      public final boolean slowMode;
      public final double damageHp;
      public final double baseDamageHp;
      public final double slowPct;
      public final int slowTicks;
      public final boolean forked;
      public final SkillBuild buildSnapshot;
      public boolean resolved;
      public boolean hit;
      public boolean snuffed;
      public double snuffX;
      public double snuffY;
      public double snuffZ;
      public long impactTick = -100000L;
      public double dealtHp;

      public PendingSpark(
         int id,
         String ownerId,
         String sourceForm,
         String contactLimb,
         String primaryId,
         int primaryEntityId,
         double primaryX,
         double primaryY,
         double primaryZ,
         String targetId,
         int targetEntityId,
         double spotX,
         double spotY,
         double spotZ,
         double groundY,
         double radius,
         double height,
         long start,
         int delay,
         boolean slowMode,
         double damageHp,
         double baseDamageHp,
         double slowPct,
         int slowTicks,
         boolean forked,
         SkillBuild buildSnapshot
      ) {
         this.id = id;
         this.ownerId = ownerId;
         this.sourceForm = sourceForm;
         this.contactLimb = contactLimb;
         this.primaryId = primaryId;
         this.primaryEntityId = primaryEntityId;
         this.primaryX = primaryX;
         this.primaryY = primaryY;
         this.primaryZ = primaryZ;
         this.targetId = targetId;
         this.targetEntityId = targetEntityId;
         this.spotX = spotX;
         this.spotY = spotY;
         this.spotZ = spotZ;
         this.groundY = groundY;
         this.radius = radius;
         this.height = height;
         this.start = start;
         this.at = start + delay;
         this.delay = delay;
         this.end = start + delay + 14L;
         this.slowMode = slowMode;
         this.damageHp = damageHp;
         this.baseDamageHp = baseDamageHp;
         this.slowPct = slowPct;
         this.slowTicks = slowTicks;
         this.forked = forked;
         this.buildSnapshot = buildSnapshot;
      }
   }

   public record RiposteResolution(boolean fire, double damageHp, int lockoutTicks) {
      public static final LuckSkillRules.RiposteResolution NONE = new LuckSkillRules.RiposteResolution(false, 0.0, 0);
   }

   public static final class SlowState {
      public double amount;
      public long start = -100000L;
      public long until = -100000L;
      public int count;
      public long resetAt = -100000L;
      public String source = "";

      public boolean active(long now) {
         return now < this.until && this.amount > 0.0;
      }
   }

   public record SparkCandidate(String stableId, int entityId, double x, double y, double z, double groundY) {
   }

   @FunctionalInterface
   public interface SparkDamageCallback {
      double apply(double var1, boolean var3);
   }

   public record SparkResolution(
      boolean hit,
      boolean effectiveHit,
      boolean snuffed,
      double snuffX,
      double snuffY,
      double snuffZ,
      boolean slowMode,
      boolean guarded,
      double damageDealt,
      int slowDuration,
      LuckSkillRules.ManaRefund blueAfterglowRefund,
      boolean clearAirTriggered
   ) {
   }

   @FunctionalInterface
   public interface SparkSlowCallback {
      int apply(double var1, int var3);
   }

   public record UpkeepGrant(String rule, long start, long end) {
   }
}
