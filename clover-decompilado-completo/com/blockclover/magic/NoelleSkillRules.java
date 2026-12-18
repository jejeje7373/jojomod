package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class NoelleSkillRules {
   public static final String BOOK = "noelle";
   public static final double EPS = 1.0E-9;
   public static final long NEVER = -1000000000L;
   public static final String DISTANT_BEAD = "distant_bead";
   public static final String STAND_BEHIND_ME = "stand_behind_me";
   public static final String SWIFT_CURRENT = "swift_current";
   public static final String WADING_STEP = "wading_step";
   public static final String A_SECOND_DROP = "a_second_drop";
   public static final String SHELTERING_SPRAY = "sheltering_spray";
   public static final String DRENCHING_CROWN = "drenching_crown";
   public static final String NOBLE_REBUKE = "noble_rebuke";
   public static final String THREAD_THE_SPRAY = "thread_the_spray";
   public static final String PURIFYING_SPRAY = "purifying_spray";
   public static final String CATCH_THE_CROWN = "catch_the_crown";
   public static final String NOBLE_RETRIBUTION = "noble_retribution";
   public static final String ROYAL_RESERVOIR = "royal_reservoir";
   public static final String MERCIFUL_TIDE = "merciful_tide";
   public static final String STILL_WATERS = "still_waters";
   public static final String CHOSEN_WARD = "chosen_ward";
   public static final String GRACE_RENEWED = "grace_renewed";
   public static final String SILVER_VEIL = "silver_veil";
   public static final String SHARP_CENTRE = "sharp_centre";
   public static final String ROYAL_PROMISE = "royal_promise";
   public static final List<String> NODES = List.of(
      "distant_bead",
      "stand_behind_me",
      "swift_current",
      "wading_step",
      "a_second_drop",
      "sheltering_spray",
      "drenching_crown",
      "noble_rebuke",
      "thread_the_spray",
      "purifying_spray",
      "catch_the_crown",
      "noble_retribution",
      "royal_reservoir",
      "merciful_tide",
      "still_waters",
      "chosen_ward",
      "grace_renewed",
      "silver_veil",
      "sharp_centre",
      "royal_promise"
   );
   public static final String HOOK_WATERBALL_DIRECT = "waterball_direct";
   public static final String HOOK_WATERBALL_IMPACT = "waterball_impact";
   public static final String HOOK_WATERBALL_DAMAGE = "waterball_damage";
   public static final String HOOK_SHIELD_CAST = "shield_cast";
   public static final String HOOK_SWIFT_CURRENT = "noelle_swift_current";
   public static final String HOOK_WADING_STEP = "noelle_wading_step";
   public static final String HOOK_SHELTERING_SPRAY = "noelle_sheltering_spray";
   public static final String HOOK_DRENCHING_CROWN = "noelle_drenching_crown";
   public static final String HOOK_NOBLE_REBUKE = "noelle_noble_rebuke";
   public static final String HOOK_THREAD_THE_SPRAY = "noelle_thread_the_spray";
   public static final String HOOK_PURIFYING_SPRAY = "noelle_purifying_spray";
   public static final String HOOK_NOBLE_RETRIBUTION = "noelle_noble_retribution";
   public static final String HOOK_ROYAL_RESERVOIR = "noelle_royal_reservoir";
   public static final String HOOK_MERCIFUL_TIDE = "noelle_merciful_tide";
   public static final String HOOK_STILL_WATERS = "noelle_still_waters";
   public static final String HOOK_GRACE_RENEWED = "noelle_grace_renewed";
   public static final String HOOK_SILVER_VEIL = "noelle_silver_veil";
   public static final List<String> HOOKS = List.of(
      "waterball_direct",
      "waterball_impact",
      "waterball_damage",
      "shield_cast",
      "noelle_swift_current",
      "noelle_wading_step",
      "noelle_sheltering_spray",
      "noelle_drenching_crown",
      "noelle_noble_rebuke",
      "noelle_thread_the_spray",
      "noelle_purifying_spray",
      "noelle_noble_retribution",
      "noelle_royal_reservoir",
      "noelle_merciful_tide",
      "noelle_still_waters",
      "noelle_grace_renewed",
      "noelle_silver_veil"
   );
   public static final String CUE_PRECISION_TIER_1 = "precision_tier_1";
   public static final String CUE_PRECISION_TIER_2 = "precision_tier_2";
   public static final String CUE_PRECISION_TIER_3 = "precision_tier_3";
   public static final String CUE_SHARP_CONTACT = "sharp_contact";
   public static final String CUE_CATCH_THE_CROWN = "catch_the_crown";
   public static final String CUE_DRENCH_CROWN = "drench_crown";
   public static final String CUE_DRENCH_SOAK = "drench_soak";
   public static final String CUE_RESERVOIR = "reservoir";
   public static final String CUE_RETRIBUTION = "retribution";
   public static final String CUE_SHELTER = "shelter";
   public static final String CUE_SHELTER_MERCIFUL = "shelter_merciful";
   public static final String CUE_SPRAY_HIT = "spray_hit";
   public static final String CUE_PURIFY = "purify";
   public static final String CUE_TELL_BASE = "tell_base";
   public static final String CUE_TELL_ROYAL = "tell_royal";
   public static final String CUE_CHOSEN_WARD = "chosen_ward";
   public static final String CUE_SHIELD_HIT = "shield_hit";
   public static final String CUE_ROYAL_CREST = "royal_crest";
   public static final String CUE_STILL_WATERS = "still_waters";
   public static final String CUE_STAND_BEHIND_ME = "stand_behind_me";
   public static final int CUE_PRECISION_TICKS = 16;
   public static final int CUE_SHARP_CONTACT_TICKS = 40;
   public static final int CUE_CATCH_CROWN_TICKS = 16;
   public static final int CUE_DRENCH_TICKS = 16;
   public static final int CUE_RESERVOIR_TICKS = 16;
   public static final int CUE_RETRIBUTION_TICKS = 24;
   public static final int CUE_SPRAY_HIT_TICKS = 10;
   public static final int CUE_PURIFY_TICKS = 16;
   public static final int CUE_CHOSEN_WARD_TICKS = 12;
   public static final int CUE_SHIELD_HIT_TICKS = 10;
   public static final int CUE_STILL_WATERS_TICKS = 21;
   public static final int CUE_STAND_BEHIND_ME_TICKS = 12;
   public static final String VIS_ALL = "all";
   public static final String VIS_OWNER = "owner";
   public static final String VIS_WEARER = "wearer";
   public static final String VIS_OBSERVERS = "observers";
   public static final double DISTANT_BEAD_TRAVEL_BLOCKS = treeNum("distant_bead", "travel_blocks", 6.0);
   public static final double DISTANT_BEAD_BONUS_HP = treeNum("distant_bead", "bonus_hp", 1.0);
   public static final double STAND_BEHIND_ME_REDUCE_PCT = treeNum("stand_behind_me", "reduce_pct", 10.0);
   public static final int STAND_BEHIND_ME_WINDOW_TICKS = treeInt("stand_behind_me", "window_ticks", 100);
   public static final double SWIFT_CURRENT_SPEED_PCT = treeNum("swift_current", "speed_pct", 50.0);
   public static final double WADING_STEP_WALK_PCT = treeNum("wading_step", "walk_pct", 85.0);
   public static final int A_SECOND_DROP_WINDOW_TICKS = treeInt("a_second_drop", "window_ticks", 140);
   public static final double A_SECOND_DROP_BONUS_HP = treeNum("a_second_drop", "bonus_hp", 1.25);
   public static final int SHELTERING_SPRAY_WINDOW_TICKS = treeInt("sheltering_spray", "window_ticks", 100);
   public static final double SHELTERING_SPRAY_BARRIER_HP = treeNum("sheltering_spray", "barrier_hp", 2.0);
   public static final int SHELTERING_SPRAY_DURATION_TICKS = treeInt("sheltering_spray", "duration_ticks", 60);
   public static final int SHELTERING_SPRAY_ALLY_LOCKOUT_TICKS = treeInt("sheltering_spray", "ally_lockout_ticks", 160);
   public static final double DRENCHING_CROWN_SOAK_RADIUS_BLOCKS = treeNum("drenching_crown", "soak_radius_blocks", 4.5);
   public static final int DRENCHING_CROWN_SOAK_TICKS = treeInt("drenching_crown", "soak_ticks", 120);
   public static final double DRENCHING_CROWN_OUTER_DAMAGE_HP = treeNum("drenching_crown", "outer_damage_hp", 2.0);
   public static final double NOBLE_REBUKE_REDUCE_HP = treeNum("noble_rebuke", "reduce_hp", 2.0);
   public static final int THREAD_THE_SPRAY_WINDOW_TICKS = treeInt("thread_the_spray", "window_ticks", 120);
   public static final int THREAD_THE_SPRAY_LEAD_TICKS = treeInt("thread_the_spray", "lead_ticks", 5);
   public static final int PURIFYING_SPRAY_BURN_BLOCK_TICKS = treeInt("purifying_spray", "burn_block_ticks", 60);
   public static final int CATCH_THE_CROWN_EXTRA_TICKS = treeInt("catch_the_crown", "extra_ticks", 24);
   public static final int NOBLE_RETRIBUTION_WINDOW_TICKS = treeInt("noble_retribution", "window_ticks", 60);
   public static final double NOBLE_RETRIBUTION_BONUS_HP = treeNum("noble_retribution", "bonus_hp", 1.5);
   public static final double ROYAL_RESERVOIR_REFUND_MANA = treeNum("royal_reservoir", "refund_mana", 3.0);
   public static final double MERCIFUL_TIDE_BARRIER_HP = treeNum("merciful_tide", "barrier_hp", 4.0);
   public static final double MERCIFUL_TIDE_HEALTH_BELOW_PCT = treeNum("merciful_tide", "health_below_pct", 50.0);
   public static final double STILL_WATERS_HEAL_PCT_OF_POOL = treeNum("still_waters", "heal_pct_of_pool", 50.0);
   public static final double STILL_WATERS_HEAL_CAP_HP = treeNum("still_waters", "heal_cap_hp", 4.0);
   public static final double CHOSEN_WARD_RANGE_BLOCKS = treeNum("chosen_ward", "range_blocks", 2.5);
   public static final int GRACE_RENEWED_COOLDOWN_CUT_TICKS = treeInt("grace_renewed", "cooldown_cut_ticks", 60);
   public static final int SILVER_VEIL_DURATION_TICKS = treeInt("silver_veil", "duration_ticks", 220);
   public static final double SHARP_CENTRE_BONUS_HP = treeNum("sharp_centre", "bonus_hp", 2.0);
   public static final double SHARP_CENTRE_SPLASH_LOSS_HP = treeNum("sharp_centre", "splash_loss_hp", 2.0);
   public static final double ROYAL_PROMISE_POOL_BONUS_PCT = treeNum("royal_promise", "pool_bonus_pct", 30.0);
   public static final double ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS = treeNum("royal_promise", "hostile_radius_blocks", 1.75);
   public static final String SND_SHIELD_SEAL = "noelle/shield_seal";
   public static final String SND_SHIELD_BEADS = "noelle/shield_beads";
   public static final String SND_SHIELD_TEAR = "noelle/shield_tear";
   public static final String SND_SHIELD_RUNOFF = "noelle/shield_runoff";
   public static final String SND_WATERBALL_BEADS = "noelle/waterball_beads";
   public static final String SND_WATERBALL_LAST_DROP = "noelle/waterball_last_drop";
   public static final double WORN_SHIELD_SHARE = 0.35;
   public static final int STRUCK_LEDGER_TICKS = Math.max(NOBLE_RETRIBUTION_WINDOW_TICKS, SHELTERING_SPRAY_WINDOW_TICKS);

   private static double treeNum(String nodeId, String param, double fallback) {
      SkillTreeDef.Tree tree = SkillTrees.get("noelle");
      if (tree == null) {
         return fallback;
      } else {
         SkillTreeDef.Node node = tree.node(nodeId);
         if (node == null) {
            return fallback;
         } else {
            for (SkillTreeDef.Effect eff : node.effects()) {
               Double v = eff.params().get(param);
               if (v != null && Double.isFinite(v)) {
                  return v;
               }
            }

            return fallback;
         }
      }
   }

   private static int treeInt(String nodeId, String param, int fallback) {
      return (int)Math.round(treeNum(nodeId, param, fallback));
   }

   private NoelleSkillRules() {
   }

   public static boolean active(@Nullable SkillBuild build, String node) {
      return build != null && !build.isEmpty() && (build.book().isEmpty() || "noelle".equals(build.book())) && build.active(node);
   }

   public static double flatDistance(double ax, double az, double bx, double bz) {
      return Math.hypot(ax - bx, az - bz);
   }

   public static double distance3d(double ax, double ay, double az, double bx, double by, double bz) {
      double dx = ax - bx;
      double dy = ay - by;
      double dz = az - bz;
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public static double[] bearing(double fromX, double fromZ, double toX, double toZ) {
      double dx = toX - fromX;
      double dz = toZ - fromZ;
      double length = Math.hypot(dx, dz);
      return length > 1.0E-5 ? new double[]{dx / length, 0.0, dz / length} : new double[]{0.0, 0.0, 1.0};
   }

   public static float bearingYaw(double fromX, double fromZ, double toX, double toZ) {
      double[] dir = bearing(fromX, fromZ, toX, toZ);
      return (float)Math.toDegrees(Math.atan2(-dir[0], dir[2]));
   }

   public static double waterballSpeedMultiplier(@Nullable SkillBuild build) {
      return active(build, "swift_current") ? 1.0 + SWIFT_CURRENT_SPEED_PCT / 100.0 : 1.0;
   }

   public static boolean isInWalkWindow(CloverNoelleKit.Page page, long age) {
      for (CloverNoelleKit.Window w : page.motion()) {
         if (age >= w.from() && age < w.to()) {
            return w.factor() > 0.0 && w.factor() < 1.0;
         }
      }

      return false;
   }

   public static double waterballWalkFactor(double baseFactor, @Nullable SkillBuild build) {
      return active(build, "wading_step") ? Math.max(baseFactor, WADING_STEP_WALK_PCT / 100.0) : baseFactor;
   }

   public static int waterballLeadTicks(boolean threaded, @Nullable SkillBuild build) {
      return threaded && active(build, "thread_the_spray") ? THREAD_THE_SPRAY_LEAD_TICKS : 0;
   }

   public static boolean isThreadReady(long now, long threadReadyTick, @Nullable SkillBuild build) {
      return active(build, "thread_the_spray")
         && threadReadyTick != -1000000000L
         && now >= threadReadyTick
         && now - threadReadyTick <= THREAD_THE_SPRAY_WINDOW_TICKS;
   }

   public static boolean isDistantHit(double flightDist3d, @Nullable SkillBuild build) {
      return active(build, "distant_bead") && flightDist3d >= DISTANT_BEAD_TRAVEL_BLOCKS - 1.0E-9;
   }

   public static boolean isSecondDrop(long now, @Nullable Object lastDirectTarget, long lastDirectTick, @Nullable Object target, @Nullable SkillBuild build) {
      return active(build, "a_second_drop")
         && target != null
         && target.equals(lastDirectTarget)
         && lastDirectTick != -1000000000L
         && now >= lastDirectTick
         && now - lastDirectTick <= A_SECOND_DROP_WINDOW_TICKS;
   }

   public static double waterballDirectDamage(double baseDamage, boolean distantHit, boolean secondHit, boolean avengedAlly, @Nullable SkillBuild build) {
      double damage = baseDamage;
      if (distantHit) {
         damage = baseDamage + DISTANT_BEAD_BONUS_HP;
      }

      if (secondHit) {
         damage += A_SECOND_DROP_BONUS_HP;
      }

      if (active(build, "sharp_centre")) {
         damage += SHARP_CENTRE_BONUS_HP;
      }

      if (avengedAlly && active(build, "noble_retribution")) {
         damage += NOBLE_RETRIBUTION_BONUS_HP;
      }

      return damage;
   }

   public static double waterballDirectDamage(double baseDamage, boolean distantHit, boolean secondHit, @Nullable SkillBuild build) {
      return waterballDirectDamage(baseDamage, distantHit, secondHit, false, build);
   }

   public static double waterballSplashDamage(double baseSplashDamage, @Nullable SkillBuild build) {
      return !active(build, "sharp_centre") ? baseSplashDamage : Math.max(0.0, baseSplashDamage - SHARP_CENTRE_SPLASH_LOSS_HP);
   }

   public static int precisionTier(boolean distantHit, boolean secondHit, @Nullable SkillBuild build) {
      if (active(build, "sharp_centre")) {
         return 3;
      } else if (secondHit) {
         return 2;
      } else {
         return distantHit ? 1 : 0;
      }
   }

   @Nullable
   public static String precisionCueKind(int tier) {
      return switch (tier) {
         case 1 -> "precision_tier_1";
         case 2 -> "precision_tier_2";
         case 3 -> "precision_tier_3";
         default -> null;
      };
   }

   public static int directSoakTicks(int baseSoakTicks, @Nullable SkillBuild build) {
      return active(build, "catch_the_crown") ? baseSoakTicks + CATCH_THE_CROWN_EXTRA_TICKS : baseSoakTicks;
   }

   public static double drenchSoakRadius(@Nullable SkillBuild build) {
      return active(build, "drenching_crown") ? DRENCHING_CROWN_SOAK_RADIUS_BLOCKS : 0.0;
   }

   public static int drenchSoakTicks(@Nullable SkillBuild build) {
      return active(build, "drenching_crown") ? DRENCHING_CROWN_SOAK_TICKS : 0;
   }

   public static double drenchOuterDamage(@Nullable SkillBuild build) {
      return active(build, "drenching_crown") ? waterballSplashDamage(DRENCHING_CROWN_OUTER_DAMAGE_HP, build) : 0.0;
   }

   public static double royalReservoirRefund(boolean wasSoaked, @Nullable SkillBuild build) {
      return wasSoaked && active(build, "royal_reservoir") ? ROYAL_RESERVOIR_REFUND_MANA : 0.0;
   }

   public static double shelterPool(@Nullable SkillBuild build, double allyHealth, double allyMaxHealth) {
      if (!active(build, "sheltering_spray")) {
         return 0.0;
      } else {
         return active(build, "merciful_tide") && allyMaxHealth > 1.0E-9 && allyHealth < allyMaxHealth * (MERCIFUL_TIDE_HEALTH_BELOW_PCT / 100.0) - 1.0E-9
            ? MERCIFUL_TIDE_BARRIER_HP
            : SHELTERING_SPRAY_BARRIER_HP;
      }
   }

   public static boolean shelterEligible(long now, long struckTick) {
      return now - struckTick <= SHELTERING_SPRAY_WINDOW_TICKS;
   }

   public static boolean struckLedgerKeeps(long now, long struckTick) {
      return now - struckTick <= STRUCK_LEDGER_TICKS;
   }

   public static double meleeWardSaved(
      double amount,
      boolean isMelee,
      long now,
      @Nullable Object wardFoe,
      long wardUntil,
      @Nullable Object attacker,
      boolean victimIsOwner,
      boolean victimIsTeammate,
      @Nullable SkillBuild build
   ) {
      if (isMelee && attacker != null && attacker.equals(wardFoe) && now < wardUntil && active(build, "stand_behind_me")) {
         boolean rebuke = active(build, "noble_rebuke");
         if (victimIsOwner || victimIsTeammate && rebuke) {
            return rebuke ? Math.min(amount, NOBLE_REBUKE_REDUCE_HP) : amount * (STAND_BEHIND_ME_REDUCE_PCT / 100.0);
         } else {
            return 0.0;
         }
      } else {
         return 0.0;
      }
   }

   public static double shieldRange(double baseRange, boolean sameTeamAlly, boolean injured, @Nullable SkillBuild build) {
      return sameTeamAlly && injured && active(build, "chosen_ward") ? baseRange + CHOSEN_WARD_RANGE_BLOCKS : baseRange;
   }

   public static int friendlyShieldTicks(int baseTicks, @Nullable SkillBuild build) {
      return active(build, "silver_veil") ? SILVER_VEIL_DURATION_TICKS : baseTicks;
   }

   public static double shieldPoolBonus(double maxHealth, double basePoolFraction, @Nullable SkillBuild build) {
      double basePool = maxHealth * basePoolFraction;
      return active(build, "royal_promise") ? basePool * (ROYAL_PROMISE_POOL_BONUS_PCT / 100.0) : 0.0;
   }

   public static double shieldPool(double maxHealth, double basePoolFraction, @Nullable SkillBuild build) {
      return maxHealth * basePoolFraction + shieldPoolBonus(maxHealth, basePoolFraction, build);
   }

   public static double hostileCatchRadius(double baseRadius, @Nullable SkillBuild build) {
      return active(build, "royal_promise") ? ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS : baseRadius;
   }

   public static double stillWatersHeal(double remainingPool, boolean unbrokenEnd, @Nullable SkillBuild build) {
      return unbrokenEnd && !(remainingPool <= 1.0E-9) && active(build, "still_waters")
         ? Math.min(STILL_WATERS_HEAL_CAP_HP, remainingPool * (STILL_WATERS_HEAL_PCT_OF_POOL / 100.0))
         : 0.0;
   }

   public static int graceRenewedCutTicks(boolean hostileBreak, @Nullable SkillBuild build) {
      return hostileBreak && active(build, "grace_renewed") ? GRACE_RENEWED_COOLDOWN_CUT_TICKS : 0;
   }

   public static NoelleSkillRules.SkillSound soundForAbsorbed(double shareAfter) {
      boolean worn = shareAfter < 0.35;
      return new NoelleSkillRules.SkillSound("noelle/shield_seal", 0, 0.56F, worn ? 0.94F : 1.0F, "all");
   }

   public static NoelleSkillRules.SkillSound soundForSprayAbsorbed() {
      return new NoelleSkillRules.SkillSound("noelle/shield_seal", 0, 0.4F, 1.14F, "all");
   }

   public static List<NoelleSkillRules.SkillSound> soundsForShieldBreak() {
      return List.of(
         new NoelleSkillRules.SkillSound("noelle/shield_tear", 0, 0.64F, 1.0F, "all"),
         new NoelleSkillRules.SkillSound("noelle/shield_runoff", 5, 0.46F, 1.04F, "all")
      );
   }

   public static NoelleSkillRules.SkillSound soundForStandBehindMe() {
      return new NoelleSkillRules.SkillSound("noelle/waterball_beads", 0, 0.48F, 1.06F, "all");
   }

   public static NoelleSkillRules.SkillSound soundForShelteringSpray(boolean merciful) {
      return new NoelleSkillRules.SkillSound("noelle/waterball_beads", 2, merciful ? 0.38F : 0.32F, merciful ? 1.16F : 1.12F, "all");
   }

   public static NoelleSkillRules.SkillSound soundForPurifyingSpray() {
      return new NoelleSkillRules.SkillSound("noelle/shield_runoff", 3, 0.36F, 1.24F, "all");
   }

   public static NoelleSkillRules.SkillSound soundForStillWaters() {
      return new NoelleSkillRules.SkillSound("noelle/shield_beads", 1, 0.4F, 0.96F, "all");
   }

   public static NoelleSkillRules.SkillSound soundForRoyalReservoir() {
      return new NoelleSkillRules.SkillSound("noelle/waterball_last_drop", 2, 0.4F, 1.18F, "owner");
   }

   public static double skillTailScale(double local, double duration, double tailTicks) {
      double tail = Math.min(tailTicks, duration);
      if (!(tail > 0.0)) {
         return 0.0;
      } else {
         double remaining = Math.max(0.0, Math.min(1.0, (duration - local) / tail));
         return remaining * remaining * (3.0 - 2.0 * remaining);
      }
   }

   public static double drenchRingScale(double radius, double authoredRadius) {
      return authoredRadius > 0.0 && radius > 0.0 ? radius / authoredRadius : 0.0;
   }

   public static double precisionRingScale(double local, double duration, double tailTicks, @Nullable String kind) {
      double collar = "precision_tier_3".equals(kind) ? 0.52 : 1.0;
      return collar * skillTailScale(local, duration, tailTicks);
   }

   public static double precisionCoreScale(@Nullable String kind) {
      return "precision_tier_3".equals(kind) ? 0.62 : 1.0;
   }

   public static double royalPoolScale(boolean royalTell, double radius, double baseRadius) {
      return royalTell ? radius / baseRadius : 1.0;
   }

   public static double hostileGatherScale(double age, double ticks, double radius, double baseRadius, double[] bounds, boolean blendedInk) {
      int index = Math.max(0, Math.min((int)Math.floor(age), bounds.length - 1));
      double first = bounds[index];
      double next = index + 1 < bounds.length ? bounds[index + 1] : first;
      double envelope = blendedInk ? first : first + (next - first) * (age - index);
      double ratio = radius / baseRadius;
      double u = Math.max(0.0, Math.min(1.0, age / ticks));
      double closing = u * u * u * u * u;
      return Math.min(ratio + (1.0 - ratio) * closing, (radius - 0.045) / Math.max(0.01, envelope));
   }

   public static double[] skillPoint(double[] pos, double[] dir, double forward, double right, double height) {
      double dx = dir[0];
      double dz = dir[2];
      return new double[]{pos[0] + forward * dx - right * dz, pos[1] + height, pos[2] + forward * dz + right * dx};
   }

   public record SkillSound(String sound, int offsetTicks, float gain, float pitch, String audience) {
   }
}
