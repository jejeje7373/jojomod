package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class SekkeSkillRules {
   public static final String BOOK = "sekke";
   public static final int TPS = 20;
   public static final long NEVER = -1000000000L;
   public static final double EPS = 1.0E-8;
   public static final double WALK_SPEED = 0.215;
   public static final double SPRINT_SPEED = 0.28;
   public static final double BLAST_FAN_HALF_WIDTH = 0.65;
   public static final int BLAST_FLIGHT_TICKS = 6;
   public static final int RECOIL_TICKS = 16;
   public static final double GUARD_DAMAGE_FACTOR = 0.5;
   public static final double BASE_KNOCKBACK = 0.6;
   public static final int BASE_HIT_STUN = 7;
   public static final int MARK_FADE_TICKS = 8;
   public static final double TREAD_STRIDE = 0.52;
   public static final double TREAD_SIDE = 0.16;
   public static final double TREAD_BACK = 0.12;
   public static final double TREAD_Y = 0.012;
   public static final double STRAFE_DOT_LIMIT = 0.75;
   public static final double RECOIL_BACK_DOT = -0.25;
   public static final double CAP_LANE_MARGIN = 0.38;
   public static final double[] RELEASE_PALM_OFFSET = new double[]{0.06982434932852455, 1.3616014851047265, -0.88221017417898};
   public static final String NODE_NEEDLE_EYE = "needle_eye";
   public static final String NODE_TURNED_CUFF = "turned_cuff";
   public static final String NODE_SPLIT_HEM = "split_hem";
   public static final String NODE_BRASS_SOLES = "brass_soles";
   public static final String NODE_TRUE_BORE = "true_bore";
   public static final String NODE_BRONZE_RETORT = "bronze_retort";
   public static final String NODE_NICK_THE_SCALES = "nick_the_scales";
   public static final String NODE_LOW_CRAWL = "low_crawl";
   public static final String NODE_THREAD_THE_GAP = "thread_the_gap";
   public static final String NODE_HEEL_OF_THE_GLOVE = "heel_of_the_glove";
   public static final String NODE_ENDLESS_NEEDLES = "endless_needles";
   public static final String NODE_SPLIT_TONGUE = "split_tongue";
   public static final String NODE_SPREADING_NEEDLES = "spreading_needles";
   public static final String NODE_VENOM_SURGE = "venom_surge";
   public static final String NODE_THREE_RIVETS = "three_rivets";
   public static final String NODE_QUICK_SCALES = "quick_scales";
   public static final String NODE_BRASS_RECOIL = "brass_recoil";
   public static final String NODE_PATIENT_FANG = "patient_fang";
   public static final String NODE_HAIRLINE_POINT = "hairline_point";
   public static final String NODE_SHEDDING_BRASS = "shedding_brass";
   public static final String HOOK_NEEDLE_EYE = "sekke_needle_eye";
   public static final String HOOK_TURNED_CUFF = "sekke_turned_cuff";
   public static final String HOOK_SPLIT_HEM = "sekke_split_hem";
   public static final String HOOK_BRASS_SOLES = "sekke_brass_soles";
   public static final String HOOK_TRUE_BORE = "sekke_true_bore";
   public static final String HOOK_BRONZE_RETORT = "sekke_bronze_retort";
   public static final String HOOK_NICK_THE_SCALES = "sekke_nick_the_scales";
   public static final String HOOK_LOW_CRAWL = "sekke_low_crawl";
   public static final String HOOK_THREAD_THE_GAP = "sekke_thread_the_gap";
   public static final String HOOK_HEEL_OF_THE_GLOVE = "sekke_heel_of_the_glove";
   public static final String HOOK_ENDLESS_NEEDLES = "sekke_endless_needles";
   public static final String HOOK_SPLIT_TONGUE = "sekke_split_tongue";
   public static final String HOOK_SPREADING_NEEDLES = "sekke_spreading_needles";
   public static final String HOOK_VENOM_SURGE = "sekke_venom_surge";
   public static final String HOOK_THREE_RIVETS = "sekke_three_rivets";
   public static final String HOOK_QUICK_SCALES = "sekke_quick_scales";
   public static final String HOOK_BRASS_RECOIL = "sekke_brass_recoil";
   public static final String HOOK_PATIENT_FANG = "sekke_patient_fang";
   public static final String HOOK_HAIRLINE_POINT = "sekke_hairline_point";
   public static final String HOOK_SHEDDING_BRASS = "sekke_shedding_brass";
   public static final List<String> ALL_HOOKS = List.of(
      "sekke_needle_eye",
      "sekke_turned_cuff",
      "sekke_split_hem",
      "sekke_brass_soles",
      "sekke_true_bore",
      "sekke_bronze_retort",
      "sekke_nick_the_scales",
      "sekke_low_crawl",
      "sekke_thread_the_gap",
      "sekke_heel_of_the_glove",
      "sekke_endless_needles",
      "sekke_split_tongue",
      "sekke_spreading_needles",
      "sekke_venom_surge",
      "sekke_three_rivets",
      "sekke_quick_scales",
      "sekke_brass_recoil",
      "sekke_patient_fang",
      "sekke_hairline_point",
      "sekke_shedding_brass"
   );
   public static final double DEFAULT_NEEDLE_EYE_RANGE = 6.0;
   public static final double DEFAULT_NEEDLE_EYE_BONUS = 1.0;
   public static final int DEFAULT_TURNED_CUFF_WINDOW = 60;
   public static final double DEFAULT_TURNED_CUFF_REDUCE = 1.0;
   public static final double DEFAULT_SPLIT_HEM_BONUS = 1.15;
   public static final double DEFAULT_BRASS_SOLES_BOOST_PCT = 35.0;
   public static final int DEFAULT_BRASS_SOLES_DURATION = 30;
   public static final double DEFAULT_TRUE_BORE_ADD = 1.5;
   public static final double DEFAULT_BRONZE_RETORT_BONUS = 2.0;
   public static final int DEFAULT_BRONZE_RETORT_WINDOW = 80;
   public static final double DEFAULT_NICK_BONUS = 1.35;
   public static final int DEFAULT_NICK_CHARGES = 1;
   public static final double DEFAULT_LOW_CRAWL_WALK_PCT = 100.0;
   public static final int DEFAULT_THREAD_TARGETS = 2;
   public static final double DEFAULT_THREAD_REFUND = 1.0;
   public static final int DEFAULT_HEEL_GLOVE_WINDOW = 80;
   public static final double DEFAULT_HEEL_GLOVE_REDUCE = 1.5;
   public static final int DEFAULT_ENDLESS_NEEDLES_LOCKOUT = 200;
   public static final double DEFAULT_SPLIT_TONGUE_ADD = 1.5;
   public static final double DEFAULT_SPREADING_NEEDLES_PCT = 140.0;
   public static final double DEFAULT_VENOM_SURGE_BONUS = 3.0;
   public static final int DEFAULT_VENOM_SURGE_STACKS = 2;
   public static final int DEFAULT_THREE_RIVETS_COUNT = 3;
   public static final double DEFAULT_THREE_RIVETS_BONUS = 2.0;
   public static final double DEFAULT_QUICK_SCALES_REFUND = 2.0;
   public static final int DEFAULT_QUICK_SCALES_STACKS = 2;
   public static final double DEFAULT_BRASS_RECOIL_DISTANCE = 0.8;
   public static final int DEFAULT_PATIENT_FANG_EXT = 60;
   public static final int DEFAULT_PATIENT_FANG_STACKS = 1;
   public static final double DEFAULT_HAIRLINE_BONUS = 2.75;
   public static final int DEFAULT_HAIRLINE_MAX_TARGETS = 2;
   public static final double DEFAULT_SHEDDING_DAMAGE_COST = 1.0;
   public static final int DEFAULT_SHEDDING_MIN_TICKS = 0;
   public static final double DEFAULT_SHEDDING_CUT_PCT = 35.0;
   public static final String COOLDOWN_ENDLESS_NEEDLES = "sekke_endless_needles";
   public static final List<String> SKILL_SOUND_TAKES = List.of(
      "sekke_st_cuff_arm",
      "sekke_st_cuff_absorb",
      "sekke_st_glove_arm",
      "sekke_st_glove_absorb",
      "sekke_st_true_bore",
      "sekke_st_needle_ping",
      "sekke_st_rivet_snap",
      "sekke_st_nick_snip",
      "sekke_st_recoil_step",
      "sekke_st_brass_soles",
      "sekke_st_shed_hiss",
      "sekke_st_shed_flake",
      "sekke_st_mana_chime",
      "sekke_st_lizard_scurry",
      "sekke_st_patient_simmer",
      "sekke_u_lizard_venom"
   );

   private SekkeSkillRules() {
   }

   public static boolean isSekkeBuild(@Nullable SkillBuild build) {
      return build != null && !build.isEmpty() && "sekke".equals(build.book());
   }

   public static boolean has(@Nullable SkillBuild build, String hook, String node) {
      return !isSekkeBuild(build) ? false : build.has(hook) || build.active(node);
   }

   public static double param(@Nullable SkillBuild build, String hook, String node, String key, double fallbackIfActive) {
      if (!isSekkeBuild(build)) {
         return 0.0;
      } else if (build.has(hook)) {
         return build.param(hook, key);
      } else {
         return build.active(node) ? fallbackIfActive : 0.0;
      }
   }

   public static int wholeParam(@Nullable SkillBuild build, String hook, String node, String key, int fallbackIfActive) {
      return (int)Math.round(param(build, hook, node, key, fallbackIfActive));
   }

   public static double blastRange(double baseRange, @Nullable SkillBuild build) {
      return baseRange + param(build, "sekke_true_bore", "true_bore", "add_blocks", 1.5);
   }

   public static double blastTravel(double range, double ticksSinceRelease) {
      return range * Math.clamp(ticksSinceRelease / 6.0, 0.0, 1.0);
   }

   public static int blastTargetCap(int baseCap, @Nullable SkillBuild build) {
      if (!has(build, "sekke_hairline_point", "hairline_point")) {
         return baseCap;
      } else {
         int cap = wholeParam(build, "sekke_hairline_point", "hairline_point", "max_targets", 2);
         return Math.min(baseCap, cap);
      }
   }

   public static double lizardRange(double baseRange, @Nullable SkillBuild build) {
      return baseRange + param(build, "sekke_split_tongue", "split_tongue", "add_blocks", 1.5);
   }

   public static double lizardWindupFactor(double baseFactor, @Nullable SkillBuild build) {
      return !has(build, "sekke_low_crawl", "low_crawl") ? baseFactor : param(build, "sekke_low_crawl", "low_crawl", "walk_pct", 100.0) / 100.0;
   }

   public static double blastFanHalfWidth(@Nullable SkillBuild build) {
      double pct = has(build, "sekke_spreading_needles", "spreading_needles")
         ? param(build, "sekke_spreading_needles", "spreading_needles", "spread_pct", 140.0)
         : 100.0;
      return 0.65 * pct / 100.0;
   }

   public static double blastFanScale(@Nullable SkillBuild build) {
      return blastFanHalfWidth(build) / 0.65;
   }

   public static double venomSurgeBonus(@Nullable SkillBuild build, int prevStacks) {
      if (!has(build, "sekke_venom_surge", "venom_surge")) {
         return 0.0;
      } else {
         int stacks = wholeParam(build, "sekke_venom_surge", "venom_surge", "stacks", 2);
         return prevStacks >= stacks ? param(build, "sekke_venom_surge", "venom_surge", "bonus_hp", 3.0) : 0.0;
      }
   }

   public static double flatDistance(double ax, double az, double bx, double bz) {
      return Math.hypot(ax - bx, az - bz);
   }

   public static double[] unit2(double x, double z) {
      double len = Math.hypot(x, z);
      return len > 1.0E-8 ? new double[]{x / len, z / len} : new double[]{0.0, -1.0};
   }

   public static double[] releasePalm(double posX, double posY, double posZ, double dirX, double dirZ) {
      return releasePalm(posX, posY, posZ, dirX, dirZ, RELEASE_PALM_OFFSET);
   }

   public static double[] releasePalm(double posX, double posY, double posZ, double dirX, double dirZ, double[] offset) {
      double right = offset[0];
      double height = offset[1];
      double back = offset[2];
      return new double[]{posX - dirZ * right - dirX * back, posY + height, posZ + dirX * right - dirZ * back};
   }

   public static boolean isWalkingBackwards(double moveX, double moveZ, double dirX, double dirZ) {
      return moveX * dirX + moveZ * dirZ < -0.25;
   }

   public static boolean isStrafe(double moveX, double moveZ, double facingX, double facingZ, boolean sprinting) {
      if (sprinting) {
         return false;
      } else {
         double len = Math.hypot(moveX, moveZ);
         if (len <= 1.0E-8) {
            return false;
         } else {
            double ux = moveX / len;
            double uz = moveZ / len;
            return Math.abs(ux * facingX + uz * facingZ) < 0.75;
         }
      }
   }

   public static boolean isFrontal(double facingX, double facingZ, double toAttackerX, double toAttackerZ) {
      double[] toAtk = unit2(toAttackerX, toAttackerZ);
      return facingX * toAtk[0] + facingZ * toAtk[1] >= 0.0;
   }

   public static double blastVisualRange(double effectiveRange, int maxTargets, int hostileHits, double lastHitDist) {
      boolean cappedByTargets = maxTargets <= 2 && hostileHits >= maxTargets && hostileHits > 0;
      return cappedByTargets ? Math.min(effectiveRange, lastHitDist + 0.38) : effectiveRange;
   }

   public static SekkeSkillRules.BlastHitResult evaluateBlastHit(
      @Nullable SkillBuild build, SekkeSkillRules.BlastHitInput hit, boolean firstUnguardedAlreadyPaid, boolean cuffAlreadyArmedThisCast
   ) {
      if (!isSekkeBuild(build)) {
         return new SekkeSkillRules.BlastHitResult(0.0, firstUnguardedAlreadyPaid, false, false, 0, 0.0, false, List.of());
      } else {
         double flatBonus = 0.0;
         List<String> tags = new ArrayList<>(4);
         double needleEyeBonus = param(build, "sekke_needle_eye", "needle_eye", "bonus_hp", 1.0);
         double needleEyeRange = param(build, "sekke_needle_eye", "needle_eye", "range_blocks", 6.0);
         if (hit.order() == 0 && needleEyeBonus > 0.0 && hit.palmDistance() + 1.0E-8 >= needleEyeRange) {
            flatBonus += needleEyeBonus;
            tags.add("needle_eye");
         }

         double splitHemBonus = param(build, "sekke_split_hem", "split_hem", "second_bonus_hp", 1.15);
         if (hit.order() == 1 && splitHemBonus > 0.0) {
            flatBonus += splitHemBonus;
            tags.add("split_hem");
         }

         double threeRivetsBonus = param(build, "sekke_three_rivets", "three_rivets", "bonus_hp", 2.0);
         int threeRivetsReq = wholeParam(build, "sekke_three_rivets", "three_rivets", "target_count", 3);
         if (threeRivetsBonus > 0.0 && hit.totalDistinct() >= threeRivetsReq && hit.order() == hit.totalDistinct() - 1) {
            flatBonus += threeRivetsBonus;
            tags.add("three_rivets");
         }

         double hairlineBonus = param(build, "sekke_hairline_point", "hairline_point", "first_bonus_hp", 2.75);
         boolean firstUnguardedPaid = firstUnguardedAlreadyPaid;
         if (hairlineBonus > 0.0 && !hit.guarded() && !firstUnguardedAlreadyPaid) {
            firstUnguardedPaid = true;
            flatBonus += hairlineBonus;
            tags.add("hairline_point");
         }

         boolean consumedNick = false;
         double nickBonus = param(build, "sekke_nick_the_scales", "nick_the_scales", "bonus_hp", 1.35);
         if (nickBonus > 0.0 && hit.nickPrimed()) {
            consumedNick = true;
            flatBonus += nickBonus;
            tags.add("nick_the_scales");
         }

         boolean armedCuff = false;
         int cuffWindow = 0;
         double cuffReduce = 0.0;
         if (!hit.guarded() && !cuffAlreadyArmedThisCast && has(build, "sekke_turned_cuff", "turned_cuff")) {
            armedCuff = true;
            cuffWindow = wholeParam(build, "sekke_turned_cuff", "turned_cuff", "window_ticks", 60);
            cuffReduce = param(build, "sekke_turned_cuff", "turned_cuff", "reduce_hp", 1.0);
         }

         boolean paidRetort = false;
         if (hit.order() == 0 && hit.retortHp() > 0.0) {
            paidRetort = true;
            flatBonus += hit.retortHp();
            tags.add("bronze_retort");
         }

         return new SekkeSkillRules.BlastHitResult(
            flatBonus, firstUnguardedPaid, consumedNick, armedCuff, cuffWindow, cuffReduce, paidRetort, List.copyOf(tags)
         );
      }
   }

   public static SekkeSkillRules.BlastHitResult evaluateStreamingBlastHit(
      @Nullable SkillBuild build,
      int baseTargetCap,
      int order,
      double palmDistance,
      boolean guarded,
      boolean nickPrimed,
      boolean firstUnguardedAlreadyPaid,
      boolean cuffAlreadyArmedThisCast,
      double retortHp
   ) {
      int cap = blastTargetCap(baseTargetCap, build);
      int effectiveTotal = order + 1 >= cap ? cap : order + 1;
      return evaluateBlastHit(
         build,
         new SekkeSkillRules.BlastHitInput(order, effectiveTotal, palmDistance, guarded, nickPrimed, retortHp),
         firstUnguardedAlreadyPaid,
         cuffAlreadyArmedThisCast
      );
   }

   public static boolean hairlineStopped(@Nullable SkillBuild build, int baseTargetCap, int totalDistinct) {
      double hairlineBonus = param(build, "sekke_hairline_point", "hairline_point", "first_bonus_hp", 2.75);
      return hairlineBonus > 0.0 && totalDistinct == blastTargetCap(baseTargetCap, build) && totalDistinct >= 2;
   }

   public static double blastCompleteRefund(@Nullable SkillBuild build, int hostileHits) {
      if (!has(build, "sekke_thread_the_gap", "thread_the_gap")) {
         return 0.0;
      } else {
         int req = wholeParam(build, "sekke_thread_the_gap", "thread_the_gap", "targets", 2);
         return hostileHits < req ? 0.0 : param(build, "sekke_thread_the_gap", "thread_the_gap", "refund_mana", 1.0);
      }
   }

   public static int endlessNeedlesLockout(@Nullable SkillBuild build, boolean hostile, boolean helper, boolean onLockout) {
      return hostile && !helper && !onLockout && has(build, "sekke_endless_needles", "endless_needles")
         ? Math.max(1, wholeParam(build, "sekke_endless_needles", "endless_needles", "lockout_ticks", 200))
         : 0;
   }

   public static int patientFangExtension(int prevStacks, @Nullable SkillBuild build) {
      return prevStacks == 0 && has(build, "sekke_patient_fang", "patient_fang")
         ? wholeParam(build, "sekke_patient_fang", "patient_fang", "extension_ticks", 60)
         : 0;
   }

   public static int venomDurationTicks(int baseTicks, int prevStacks, @Nullable SkillBuild build) {
      return baseTicks + patientFangExtension(prevStacks, build);
   }

   public static double lizardBiteDamageCost(@Nullable SkillBuild build) {
      return param(build, "sekke_shedding_brass", "shedding_brass", "damage_cost_hp", 1.0);
   }

   public static double lizardBiteDamage(double baseScaledDamage, @Nullable SkillBuild build) {
      return Math.max(0.0, baseScaledDamage - lizardBiteDamageCost(build));
   }

   public static SekkeSkillRules.SlowTrim trimSlowTicks(int remainingTicks, @Nullable SkillBuild build) {
      if (remainingTicks > 0 && has(build, "sekke_shedding_brass", "shedding_brass")) {
         double cutPct = param(build, "sekke_shedding_brass", "shedding_brass", "cut_pct", 35.0);
         if (cutPct <= 0.0) {
            return new SekkeSkillRules.SlowTrim(remainingTicks, 0);
         } else {
            int minTicks = wholeParam(build, "sekke_shedding_brass", "shedding_brass", "min_ticks", 0);
            int nextRem = Math.max(minTicks, remainingTicks - (int)Math.round(remainingTicks * cutPct / 100.0));
            return new SekkeSkillRules.SlowTrim(nextRem, remainingTicks - nextRem);
         }
      } else {
         return new SekkeSkillRules.SlowTrim(Math.max(0, remainingTicks), 0);
      }
   }

   public static SekkeSkillRules.LizardBiteOutcome evaluateLizardBite(
      @Nullable SkillBuild build, double baseScaledDamage, int baseVenomTicks, int prevVenomStacks, int casterSlowRemainingTicks
   ) {
      double cost = lizardBiteDamageCost(build);
      double surge = venomSurgeBonus(build, prevVenomStacks);
      double directDmg = Math.max(0.0, baseScaledDamage - cost) + surge;
      int ext = patientFangExtension(prevVenomStacks, build);
      int duration = baseVenomTicks + ext;
      SekkeSkillRules.SlowTrim slowTrim = trimSlowTicks(casterSlowRemainingTicks, build);
      int nickCharges = 0;
      double nickBonus = 0.0;
      if (has(build, "sekke_nick_the_scales", "nick_the_scales")) {
         nickCharges = wholeParam(build, "sekke_nick_the_scales", "nick_the_scales", "charges_per_bite", 1);
         nickBonus = param(build, "sekke_nick_the_scales", "nick_the_scales", "bonus_hp", 1.35);
      }

      boolean armGlove = false;
      int gloveWindow = 0;
      double gloveReduce = 0.0;
      if (has(build, "sekke_heel_of_the_glove", "heel_of_the_glove")) {
         armGlove = true;
         gloveWindow = wholeParam(build, "sekke_heel_of_the_glove", "heel_of_the_glove", "window_ticks", 80);
         gloveReduce = param(build, "sekke_heel_of_the_glove", "heel_of_the_glove", "reduce_hp", 1.5);
      }

      double quickRefund = 0.0;
      if (has(build, "sekke_quick_scales", "quick_scales")) {
         int reqStacks = wholeParam(build, "sekke_quick_scales", "quick_scales", "stacks", 2);
         if (prevVenomStacks >= reqStacks) {
            quickRefund = param(build, "sekke_quick_scales", "quick_scales", "refund_mana", 2.0);
         }
      }

      return new SekkeSkillRules.LizardBiteOutcome(
         directDmg, cost, duration, ext, slowTrim.trimmed(), nickCharges, nickBonus, armGlove, gloveWindow, gloveReduce, quickRefund, surge
      );
   }

   public static SekkeSkillRules.IncomingWardResult resolveIncomingWards(
      @Nullable SkillBuild build,
      @Nullable SekkeSkillRules.WardTimer cuff,
      @Nullable SekkeSkillRules.WardTimer attackerGlove,
      long now,
      double afterMitigation,
      boolean direct,
      boolean hostile,
      boolean frontal
   ) {
      if (isSekkeBuild(build) && direct && hostile && !(afterMitigation <= 0.0)) {
         double cuffAbsorbed = 0.0;
         boolean spentCuff = false;
         if (frontal && cuff != null && cuff.activeAt(now) && has(build, "sekke_turned_cuff", "turned_cuff")) {
            cuffAbsorbed = Math.min(afterMitigation, cuff.reduceHp());
            spentCuff = true;
         }

         double gloveAbsorbed = 0.0;
         boolean spentGlove = false;
         if (attackerGlove != null && attackerGlove.activeAt(now) && has(build, "sekke_heel_of_the_glove", "heel_of_the_glove")) {
            gloveAbsorbed = Math.min(afterMitigation, attackerGlove.reduceHp());
            spentGlove = true;
         }

         double totalAbsorbed = Math.min(afterMitigation, cuffAbsorbed + gloveAbsorbed);
         return new SekkeSkillRules.IncomingWardResult(totalAbsorbed, cuffAbsorbed, spentCuff, gloveAbsorbed, spentGlove);
      } else {
         return SekkeSkillRules.IncomingWardResult.NONE;
      }
   }

   public static SekkeSkillRules.TreadStep advanceBrassSolesTread(
      SekkeSkillRules.BrassSolesState state, long now, double movedDistance, double nx, double y, double nz, double facingX, double facingZ
   ) {
      if (state.activeAt(now) && !(movedDistance <= 1.0E-8)) {
         state.stepDistance += movedDistance;
         if (state.steps != 0 && !(state.stepDistance >= 0.52)) {
            return SekkeSkillRules.TreadStep.NONE;
         } else {
            int side = state.steps % 2 != 0 ? -1 : 1;
            double tx = nx - facingZ * side * 0.16 - facingX * 0.12;
            double ty = y + 0.012;
            double tz = nz + facingX * side * 0.16 - facingZ * 0.12;
            state.stepDistance = state.steps != 0 ? state.stepDistance - 0.52 : 0.0;
            state.steps++;
            return new SekkeSkillRules.TreadStep(true, tx, ty, tz, facingX, facingZ);
         }
      } else {
         return SekkeSkillRules.TreadStep.NONE;
      }
   }

   @Nullable
   public static SekkeSkillRules.RecoilState tryStartBrassRecoil(
      @Nullable SkillBuild build,
      int castId,
      long now,
      double posX,
      double posZ,
      double forwardDirX,
      double forwardDirZ,
      double moveInputX,
      double moveInputZ,
      SekkeSkillRules.GroundClearanceCheck groundCheck
   ) {
      if (!has(build, "sekke_brass_recoil", "brass_recoil")) {
         return null;
      } else if (!isWalkingBackwards(moveInputX, moveInputZ, forwardDirX, forwardDirZ)) {
         return null;
      } else {
         double dist = param(build, "sekke_brass_recoil", "brass_recoil", "distance_blocks", 0.8);
         if (dist <= 1.0E-8) {
            return null;
         } else {
            double bx = -forwardDirX;
            double bz = -forwardDirZ;
            double step = dist / 16.0;
            return !groundCheck.supportedAndClear(posX + bx * step, posZ + bz * step) ? null : new SekkeSkillRules.RecoilState(castId, now, bx, bz, dist);
         }
      }
   }

   public static SekkeSkillRules.RecoilStep stepBrassRecoil(
      SekkeSkillRules.RecoilState recoil, long now, double posX, double posZ, SekkeSkillRules.GroundClearanceCheck groundCheck
   ) {
      if (recoil.cancelled) {
         return new SekkeSkillRules.RecoilStep(false, false, true, posX, posZ);
      } else {
         boolean moved = false;
         boolean cancelledNow = false;
         double nx = posX;
         double nz = posZ;
         if (now > recoil.startTick && now <= recoil.endTick) {
            double stepDist = recoil.stepDistance();
            double tx = posX + recoil.dx * stepDist;
            double tz = posZ + recoil.dz * stepDist;
            if (!groundCheck.supportedAndClear(tx, tz)) {
               recoil.cancelled = true;
               recoil.cancelTick = now;
               cancelledNow = true;
            } else {
               nx = tx;
               nz = tz;
               recoil.moved += stepDist;
               moved = true;
            }
         }

         boolean finished = cancelledNow || now >= recoil.endTick;
         return new SekkeSkillRules.RecoilStep(moved, cancelledNow, finished, nx, nz);
      }
   }

   public static SekkeSkillRules.CuePhase fadingStatusPhase(String kind, long start, long until, long now) {
      long fadeAt = Math.max(start, until - 8L);
      return now < fadeAt ? new SekkeSkillRules.CuePhase(kind, start, fadeAt) : new SekkeSkillRules.CuePhase(kind + "_fade", fadeAt, until);
   }

   public static List<SekkeSkillRules.SoundCue> soundCuesFor(String eventType, boolean flag, int count) {
      return switch (eventType) {
         case "turnedCuffArm" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_cuff_arm", 0.56F, 1.05, 0, false));
         case "turnedCuffSpend" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_cuff_absorb", 0.72F, 1.1, 0, false));
         case "bronzeRetort" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_needle_ping", 0.62F, 1.2, 0, false));
         case "heelGloveArm" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_glove_arm", 0.54F, 1.02, 0, false));
         case "heelGloveSpend" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_glove_absorb", 0.72F, 1.08, 0, false));
         case "blastRelease" -> flag ? List.of(new SekkeSkillRules.SoundCue("sekke_st_true_bore", 0.58F, 1.25, 1, false)) : List.of();
         case "needleEye", "hairlinePoint" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_needle_ping", 0.62F, 1.2, 0, false));
         case "splitHem", "threeRivets" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_rivet_snap", 0.64F, 1.2, 0, false));
         case "nickPop" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_nick_snip", 0.66F, 1.2, 0, false));
         case "brassRecoil" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_recoil_step", 0.62F, 0.15, 3, false));
         case "brassSoles" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_brass_soles", 0.44F, 0.18, 1, false));
         case "sheddingBrass" -> count > 0
            ? List.of(
               new SekkeSkillRules.SoundCue("sekke_st_shed_hiss", 0.58F, 0.65, 0, false),
               new SekkeSkillRules.SoundCue("sekke_st_shed_flake", 0.62F, 0.55, 1, false)
            )
            : List.of();
         case "endlessNeedles", "manaRefund" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_mana_chime", 0.52F, 1.0, 2, true));
         case "lizardLaunch" -> flag ? List.of(new SekkeSkillRules.SoundCue("sekke_st_lizard_scurry", 0.56F, 0.15, 10, false)) : List.of();
         case "venomSurge" -> List.of(new SekkeSkillRules.SoundCue("sekke_u_lizard_venom", 0.58F, 1.0, 0, false));
         case "patientFang" -> List.of(new SekkeSkillRules.SoundCue("sekke_st_patient_simmer", 0.46F, 0.85, 2, false));
         default -> List.of();
      };
   }

   public record BlastHitInput(int order, int totalDistinct, double palmDistance, boolean guarded, boolean nickPrimed, double retortHp) {
   }

   public record BlastHitResult(
      double flatBonus,
      boolean firstUnguardedPaid,
      boolean consumedNick,
      boolean armedCuff,
      int cuffWindowTicks,
      double cuffReduceHp,
      boolean paidRetort,
      List<String> tags
   ) {
      public double resolveTaken(double baseScaledDamage, boolean guarded) {
         double preGuard = baseScaledDamage + this.flatBonus;
         return guarded ? preGuard * 0.5 : preGuard;
      }
   }

   public static final class BrassSolesState {
      public long start = -1000000000L;
      public long until = -1000000000L;
      public int duration = 0;
      public double boost = 0.0;
      public double stepDistance = 0.0;
      public int steps = 0;

      public boolean activeAt(long now) {
         return now < this.until && this.boost > 0.0;
      }

      public void arm(long now, @Nullable SkillBuild build) {
         if (SekkeSkillRules.has(build, "sekke_brass_soles", "brass_soles")) {
            this.boost = SekkeSkillRules.param(build, "sekke_brass_soles", "brass_soles", "boost_pct", 35.0) / 100.0;
            this.duration = SekkeSkillRules.wholeParam(build, "sekke_brass_soles", "brass_soles", "duration_ticks", 30);
            this.start = now;
            this.until = now + this.duration;
            this.stepDistance = 0.0;
            this.steps = 0;
         }
      }

      public void clear() {
         this.start = -1000000000L;
         this.until = -1000000000L;
         this.duration = 0;
         this.boost = 0.0;
         this.stepDistance = 0.0;
         this.steps = 0;
      }
   }

   public record CuePhase(String kind, long start, long until) {
   }

   @FunctionalInterface
   public interface GroundClearanceCheck {
      boolean supportedAndClear(double var1, double var3);
   }

   public record IncomingWardResult(double totalAbsorbed, double cuffAbsorbed, boolean spentCuff, double gloveAbsorbed, boolean spentGlove) {
      public static final SekkeSkillRules.IncomingWardResult NONE = new SekkeSkillRules.IncomingWardResult(0.0, 0.0, false, 0.0, false);
   }

   public record LizardBiteOutcome(
      double directDamage,
      double damageCost,
      int venomDurationTicks,
      int patientExtensionTicks,
      int slowTrimmedTicks,
      int nickChargesPrimed,
      double nickBonusHp,
      boolean armedHeelGlove,
      int heelGloveWindowTicks,
      double heelGloveReduceHp,
      double quickScalesRefund,
      double surgeHp
   ) {
   }

   public record MarkTimer(long start, long until, int duration) {
      public static final SekkeSkillRules.MarkTimer NONE = new SekkeSkillRules.MarkTimer(-1000000000L, -1000000000L, 0);

      public boolean activeAt(long now) {
         return this.duration > 0 && now < this.until;
      }

      public double fractionLeft(long now) {
         return this.duration <= 0 ? 0.0 : Math.max(0.0, (double)(this.until - now) / this.duration);
      }
   }

   public static final class RecoilState {
      public final int castId;
      public final long startTick;
      public final long endTick;
      public final double dx;
      public final double dz;
      public final double total;
      public double moved;
      public boolean cancelled;
      public long cancelTick = -1000000000L;

      public RecoilState(int castId, long startTick, double dx, double dz, double total) {
         this.castId = castId;
         this.startTick = startTick;
         this.endTick = startTick + 16L;
         this.dx = dx;
         this.dz = dz;
         this.total = total;
      }

      public double stepDistance() {
         return this.total / 16.0;
      }
   }

   public record RecoilStep(boolean moved, boolean cancelledNow, boolean finished, double nextX, double nextZ) {
   }

   public static final class RetortState {
      public long start = -1000000000L;
      public long until = -1000000000L;
      public int duration = 0;
      public double bonusHp = 0.0;
      public int castId = -1;
      public boolean paid = false;

      public boolean arm(long now, @Nullable SkillBuild build) {
         if (!SekkeSkillRules.has(build, "sekke_bronze_retort", "bronze_retort")) {
            return false;
         } else {
            this.bonusHp = SekkeSkillRules.param(build, "sekke_bronze_retort", "bronze_retort", "bonus_hp", 2.0);
            this.duration = SekkeSkillRules.wholeParam(build, "sekke_bronze_retort", "bronze_retort", "window_ticks", 80);
            this.start = now;
            this.until = now + this.duration;
            this.castId = -1;
            this.paid = false;
            return true;
         }
      }

      public boolean readyAt(long now) {
         return this.castId < 0 && now < this.until;
      }

      public boolean load(int cast, long now) {
         if (!this.readyAt(now)) {
            return false;
         } else {
            this.castId = cast;
            return true;
         }
      }

      public double loadedFor(int cast) {
         return this.castId == cast && !this.paid ? this.bonusHp : 0.0;
      }

      public double pay(int cast) {
         double bonus = this.loadedFor(cast);
         if (bonus > 0.0) {
            this.paid = true;
         }

         return bonus;
      }

      public void clear() {
         this.start = -1000000000L;
         this.until = -1000000000L;
         this.duration = 0;
         this.bonusHp = 0.0;
         this.castId = -1;
         this.paid = false;
      }
   }

   public record SlowTrim(int nextRemaining, int trimmed) {
      public static final SekkeSkillRules.SlowTrim NONE = new SekkeSkillRules.SlowTrim(0, 0);
   }

   public record SoundCue(String sound, float gain, double height, int delayTicks, boolean ownerOnly) {
   }

   public record TreadStep(boolean emitted, double x, double y, double z, double dirX, double dirZ) {
      public static final SekkeSkillRules.TreadStep NONE = new SekkeSkillRules.TreadStep(false, 0.0, 0.0, 0.0, 0.0, -1.0);
   }

   public record WardTimer(long start, long until, int duration, double reduceHp) {
      public static final SekkeSkillRules.WardTimer NONE = new SekkeSkillRules.WardTimer(-1000000000L, -1000000000L, 0, 0.0);

      public boolean activeAt(long now) {
         return this.duration > 0 && this.reduceHp > 0.0 && now < this.until;
      }

      public double fractionLeft(long now) {
         return this.duration <= 0 ? 0.0 : Math.max(0.0, (double)(this.until - now) / this.duration);
      }
   }
}
