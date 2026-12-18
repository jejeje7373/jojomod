package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class LotusSkillRules {
   public static final String BOOK = "lotus";
   public static final String HOOK_HEAVY_ASH = "lotus_heavy_ash";
   public static final String HOOK_COUGHING_FIT = "lotus_coughing_fit";
   public static final String HOOK_CHOKING_RETURN = "lotus_choking_return";
   public static final String HOOK_CROSSWIND = "lotus_crosswind";
   public static final String HOOK_LONG_REACH = "lotus_long_reach";
   public static final String HOOK_SHALLOW_BREATH = "lotus_shallow_breath";
   public static final String HOOK_STITCH_THE_ROOT = "lotus_stitch_the_root";
   public static final String HOOK_SLEEVE_CATCH = "lotus_sleeve_catch";
   public static final String HOOK_GREY_FURROW = "lotus_grey_furrow";
   public static final String HOOK_SMOKE_AT_MY_BACK = "lotus_smoke_at_my_back";
   public static final String HOOK_TWISTED_STEM = "lotus_twisted_stem";
   public static final String HOOK_SPARE_A_BREATH = "lotus_spare_a_breath";
   public static final String HOOK_EVENING_DEW = "lotus_evening_dew";
   public static final String HOOK_LOOSE_SLEEVES = "lotus_loose_sleeves";
   public static final String HOOK_SOOT_RIBBON = "lotus_soot_ribbon";
   public static final String HOOK_SEEPING_CROSS = "lotus_seeping_cross";
   public static final String HOOK_COLD_ASH = "lotus_cold_ash";
   public static final String HOOK_SMOKE_COLLAPSE = "lotus_smoke_collapse";
   public static final String HOOK_BITTER_CROP = "lotus_bitter_crop";
   public static final String HOOK_OPEN_PALM = "lotus_open_palm";
   public static final List<String> HOOKS = List.of(
      "lotus_heavy_ash",
      "lotus_coughing_fit",
      "lotus_choking_return",
      "lotus_crosswind",
      "lotus_long_reach",
      "lotus_shallow_breath",
      "lotus_stitch_the_root",
      "lotus_sleeve_catch",
      "lotus_grey_furrow",
      "lotus_smoke_at_my_back",
      "lotus_twisted_stem",
      "lotus_spare_a_breath",
      "lotus_evening_dew",
      "lotus_loose_sleeves",
      "lotus_soot_ribbon",
      "lotus_seeping_cross",
      "lotus_cold_ash",
      "lotus_smoke_collapse",
      "lotus_bitter_crop",
      "lotus_open_palm"
   );
   public static final String CUE_COUGHING_FIT = "coughing_fit";
   public static final String CUE_SMOKE_COLLAPSE = "smoke_collapse";
   public static final String CUE_OPEN_PALM = "open_palm";
   public static final String CUE_PALM_WARD_SPENT = "palm_ward_spent";
   public static final String CUE_SMOKE_AT_MY_BACK = "smoke_at_my_back";
   public static final String CUE_BACK_WARD_SPENT = "back_ward_spent";
   public static final String CUE_CROSSWIND = "crosswind";
   public static final String CUE_LOOSE_SLEEVES = "loose_sleeves";
   public static final String CUE_SOOT_RIBBON = "soot_ribbon";
   public static final String CUE_EVENING_DEW = "evening_dew";
   public static final String CUE_BITTER_CROP = "bitter_crop";
   private static final Set<String> PRIVATE_MOVEMENT = Set.of("crosswind", "loose_sleeves", "soot_ribbon", "evening_dew");
   public static final String ICD_SHALLOW_BREATH = "lotus_shallow_breath";
   public static final String ICD_SPARE_A_BREATH = "lotus_spare_a_breath";
   public static final int COUGH_VISUAL_TICKS = 27;
   public static final int WARD_SPENT_TICKS = 9;
   public static final int FINAL_BREATH_TICKS = 18;
   public static final int COLLAPSE_CUE_TICKS = 8;
   public static final String SOUND_COUGH = "lotus_cough";
   public static final float COUGH_GAIN = 0.78F;
   public static final double VOICE_RANGE = 16.0;
   public static final double WALK_HALF_WIDTH = 0.3;
   public static final double WALK_HALF_LENGTH = 0.3;
   public static final double WALK_HEIGHT = 1.8;
   public static final double CROSS_BIND_MAX_LIFT = 2.4;
   public static final double CROSS_BIND_RISE_TICKS = 10.0;
   private static final double EPS = 1.0E-8;

   private LotusSkillRules() {
   }

   public static double castRange(CloverLotusKit.Page page, @Nullable LotusSkillRules.Leaves leaves) {
      return castRange(page.range(), leaves);
   }

   public static double castRange(double baseRange, @Nullable LotusSkillRules.Leaves leaves) {
      return leaves != null && leaves.longReach ? baseRange + leaves.longReachRangeAdd : baseRange;
   }

   public static double castRadius(CloverLotusKit.Page page, @Nullable LotusSkillRules.Leaves leaves) {
      return castRadius(page.radius(), leaves);
   }

   public static double castRadius(double baseRadius, @Nullable LotusSkillRules.Leaves leaves) {
      return leaves != null && leaves.twistedStem ? baseRadius + leaves.twistedStemRadiusAdd : baseRadius;
   }

   public static boolean isInWalkWindow(CloverLotusKit.Page page, long age) {
      for (CloverLotusKit.Motion window : page.motion()) {
         if (age >= window.from() && age < window.to()) {
            return "walk".equals(window.tier());
         }
      }

      return false;
   }

   public static boolean armsChokingReturn(@Nullable LotusSkillRules.Leaves leaves, boolean alreadyReturned, int stacks) {
      return leaves != null && leaves.chokingReturn && !alreadyReturned && stacks >= leaves.chokingReturnMinExistingStacks;
   }

   public static int seepCrossStacks(long now, long bindStart, @Nullable LotusSkillRules.Leaves leaves, int currentStacks, int exposureMax) {
      if (leaves != null && leaves.seepingCross && leaves.seepingCrossStackEveryTicks > 0) {
         long since = now - bindStart;
         return since >= 0L && since % leaves.seepingCrossStackEveryTicks == 0L
            ? Math.min(exposureMax, Math.min(leaves.seepingCrossMaxStacks, currentStacks + 1))
            : currentStacks;
      } else {
         return currentStacks;
      }
   }

   @Nullable
   public static LotusSkillRules.CollapseOutcome collapseHit(int freeCode, int stacks, @Nullable LotusSkillRules.Leaves leaves) {
      if (leaves != null && leaves.smokeCollapse && stacks > 0 && (freeCode == 1 || freeCode == 2)) {
         double amount = Math.min(stacks, leaves.smokeCollapseMaxStacks) * leaves.smokeCollapseDamagePerStackHp;
         int left = Math.max(0, stacks - leaves.smokeCollapseStacksSpent);
         return new LotusSkillRules.CollapseOutcome(amount, left);
      } else {
         return null;
      }
   }

   public static double castMoveFactor(CloverLotusKit.Page page, @Nullable LotusSkillRules.Leaves leaves, long age) {
      for (CloverLotusKit.Motion window : page.motion()) {
         if (age >= window.from() && age < window.to()) {
            double factor = window.factor();
            if (leaves != null && !leaves.isEmpty() && "lotus_smoke_binding_cross_prison".equals(page.move()) && "walk".equals(window.tier())) {
               if (window.from() == 0 && leaves.sleeveCatch) {
                  factor = leaves.sleeveCatchWalkPct / 100.0;
               }

               if (age >= page.captureEnd() && leaves.looseSleeves) {
                  factor = leaves.looseSleevesRecoveryWalkPct / 100.0;
               }
            }

            return factor;
         }
      }

      return 1.0;
   }

   public static LotusSkillRules.PulseOutcome fieldPulsePower(
      @Nullable LotusSkillRules.Leaves build, int pulseCount, int distinctPulsedCount, boolean furrowSpent, double base
   ) {
      if (build == null || build.isEmpty()) {
         return new LotusSkillRules.PulseOutcome(base, false);
      } else if (pulseCount == 1) {
         return new LotusSkillRules.PulseOutcome(base - (build.bitterCrop ? build.bitterCropFirstCostHp : 0.0), false);
      } else if (pulseCount != 3) {
         return new LotusSkillRules.PulseOutcome(base, false);
      } else {
         double amount = base + (build.heavyAsh ? build.heavyAshBonusHp : 0.0) + (build.bitterCrop ? build.bitterCropThirdBonusHp : 0.0);
         boolean triggered = false;
         if (build.greyFurrow && !furrowSpent && distinctPulsedCount >= 2) {
            triggered = true;
            amount += build.greyFurrowBonusHp;
         }

         return new LotusSkillRules.PulseOutcome(amount, triggered);
      }
   }

   public static <T extends Comparable<T>> Comparator<LotusSkillRules.ThirdPulseCandidate<T>> thirdPulseOrder() {
      return Comparator.<LotusSkillRules.ThirdPulseCandidate<T>>comparingLong(c -> c.firstContactTick)
         .thenComparing(LotusSkillRules.ThirdPulseCandidate::entityKey);
   }

   public static double crossContactDamage(double baseScaledDamage, boolean immune, boolean inOwnedGarden, @Nullable LotusSkillRules.Leaves leaves) {
      return leaves != null && leaves.stitchTheRoot && !immune && inOwnedGarden ? baseScaledDamage + leaves.stitchTheRootBonusHp : baseScaledDamage;
   }

   public static int crossBindTicks(int baseBindTicks, @Nullable LotusSkillRules.Leaves leaves) {
      int cost = leaves != null && leaves.openPalm ? leaves.openPalmBindCostTicks : 0;
      return Math.max(0, baseBindTicks - cost);
   }

   public static LotusSkillRules.SiphonVector finalBreathVector(
      double ownerX, double ownerZ, double targetX, double targetZ, double ownerHeadingX, double ownerHeadingZ
   ) {
      double x = ownerX - targetX;
      double z = ownerZ - targetZ;
      double distance = Math.hypot(x, z);
      return distance > 0.01
         ? new LotusSkillRules.SiphonVector(x / distance, z / distance, distance)
         : new LotusSkillRules.SiphonVector(-ownerHeadingX, -ownerHeadingZ, distance);
   }

   public static LotusSkillRules.WalkWindow nextWalkWindow(long tick, double pct, int ticks) {
      long from = tick + 1L;
      return new LotusSkillRules.WalkWindow(from, from + ticks, pct);
   }

   public static double[] moveDelta(
      double headingX,
      double headingZ,
      double dx,
      double dy,
      double dz,
      long tick,
      boolean sprinting,
      boolean jumping,
      @Nullable LotusSkillRules.WalkWindow ribbon,
      @Nullable LotusSkillRules.WalkWindow crosswind
   ) {
      if (!sprinting && !jumping) {
         double walk = ribbon != null && ribbon.activeAt(tick) ? ribbon.pct / 100.0 : 0.0;
         double strafe = crosswind != null && crosswind.activeAt(tick) ? crosswind.pct / 100.0 : 0.0;
         if (walk == 0.0 && strafe == 0.0) {
            return new double[]{dx, dy, dz};
         } else {
            double rightX = -headingZ;
            double lateral = rightX * dx + headingX * dz;
            double extra = Math.max(0.0, strafe - walk) * lateral;
            return new double[]{dx * (1.0 + walk) + rightX * extra, dy, dz * (1.0 + walk) + headingX * extra};
         }
      } else {
         return new double[]{dx, dy, dz};
      }
   }

   public static double[] horizontalHeading(double fromX, double fromZ, double toX, double toZ) {
      double dx = toX - fromX;
      double dz = toZ - fromZ;
      double length = Math.hypot(dx, dz);
      return length != 0.0 ? new double[]{dx / length, dz / length} : new double[]{0.0, -1.0};
   }

   @Nullable
   public static LotusSkillRules.SmokeStride stepSmokeStride(
      @Nullable LotusSkillRules.SmokeStride previous,
      long now,
      double fromX,
      double fromZ,
      double nextX,
      double nextZ,
      double deltaX,
      double deltaZ,
      double headingX,
      double headingZ,
      boolean sprinting,
      boolean jumping,
      boolean recoveryActive,
      @Nullable LotusSkillRules.WalkWindow ribbonWindow,
      @Nullable LotusSkillRules.WalkWindow crosswindWindow,
      boolean groundValid,
      double groundY
   ) {
      if (!sprinting && !jumping && !(Math.hypot(nextX - fromX, nextZ - fromZ) <= 1.0E-8)) {
         boolean ribbon = ribbonWindow != null && ribbonWindow.activeAt(now);
         double lateral = -headingZ * deltaX + headingX * deltaZ;
         boolean slip = crosswindWindow != null
            && crosswindWindow.activeAt(now)
            && (!ribbon || crosswindWindow.pct > ribbonWindow.pct)
            && Math.abs(lateral) > 1.0E-8;
         if (!slip && !ribbon && !recoveryActive) {
            return previous;
         } else {
            double[] dir = horizontalHeading(fromX, fromZ, nextX, nextZ);
            boolean consecutive = previous != null && previous.tick == now - 1L;
            double flowFromX = consecutive ? previous.flowToX : dir[0];
            double flowFromZ = consecutive ? previous.flowToZ : dir[1];
            double flowToX = flowFromX + 0.34 * (dir[0] - flowFromX);
            double flowToZ = flowFromZ + 0.34 * (dir[1] - flowFromZ);
            double heading = Math.atan2(-dir[1], dir[0]);
            double yawFrom = consecutive ? previous.yawTo : heading;
            double turn = Math.atan2(Math.sin(heading - yawFrom), Math.cos(heading - yawFrom));
            double yawTo = yawFrom + turn * 0.42;
            return new LotusSkillRules.SmokeStride(
               now, dir[0], dir[1], flowFromX, flowFromZ, flowToX, flowToZ, yawFrom, yawTo, groundY, groundValid, slip, ribbon, recoveryActive
            );
         }
      } else {
         return previous;
      }
   }

   public static Vec3 gardenExit(Vec3 from, Vec3 to, Predicate<Vec3> fieldAffects) {
      double insideT = 0.0;
      double outsideT = 1.0;

      for (int i = 0; i < 18; i++) {
         double mid = (insideT + outsideT) * 0.5;
         Vec3 sample = new Vec3(from.x + mid * (to.x - from.x), from.y + mid * (to.y - from.y), from.z + mid * (to.z - from.z));
         if (fieldAffects.test(sample)) {
            insideT = mid;
         } else {
            outsideT = mid;
         }
      }

      return new Vec3(from.x + insideT * (to.x - from.x), from.y + insideT * (to.y - from.y), from.z + insideT * (to.z - from.z));
   }

   public static int clingingAshCueTicks(int baseDecayTicks, int cleanDelayTicks) {
      return Math.max(0, baseDecayTicks + cleanDelayTicks - 1);
   }

   public static LotusSkillRules.RefundResult grantRefund(long tick, long readyAt, double currentMana, double maxMana, double refundMana, int icdTicks) {
      if (!(refundMana <= 0.0) && tick >= readyAt) {
         double after = Math.min(maxMana, currentMana + refundMana);
         return new LotusSkillRules.RefundResult(after, after - currentMana, tick + Math.max(0, icdTicks), true);
      } else {
         return new LotusSkillRules.RefundResult(currentMana, 0.0, readyAt, false);
      }
   }

   public static LotusSkillRules.DirectReduction reduceDirect(
      long tick,
      double amount,
      @Nullable LotusSkillRules.CoughCharge cough,
      @Nullable LotusSkillRules.WardCharge backWard,
      @Nullable LotusSkillRules.WardCharge palmWard
   ) {
      if (amount <= 0.0) {
         return new LotusSkillRules.DirectReduction(amount, false, false, 0.0, false, 0.0);
      } else {
         double left = amount;
         boolean coughUsed = false;
         if (cough != null && cough.activeAt(tick)) {
            left = Math.max(0.0, amount - cough.amount);
            coughUsed = true;
         }

         boolean backUsed = false;
         double backAbsorbed = 0.0;
         if (left > 0.0 && backWard != null && backWard.activeAt(tick)) {
            backAbsorbed = Math.min(left, backWard.amount);
            left -= backAbsorbed;
            backUsed = true;
         }

         boolean palmUsed = false;
         double palmAbsorbed = 0.0;
         if (left > 0.0 && palmWard != null && palmWard.activeAt(tick)) {
            palmAbsorbed = Math.min(left, palmWard.amount);
            left -= palmAbsorbed;
            palmUsed = true;
         }

         return new LotusSkillRules.DirectReduction(left, coughUsed, backUsed, backAbsorbed, palmUsed, palmAbsorbed);
      }
   }

   @Nullable
   public static <T extends Comparable<T>> LotusSkillRules.AllyCandidate<T> pickPalmAlly(List<LotusSkillRules.AllyCandidate<T>> candidates, double rangeBlocks) {
      LotusSkillRules.AllyCandidate<T> best = null;

      for (LotusSkillRules.AllyCandidate<T> c : candidates) {
         if (c.visible && !(c.distance3d > rangeBlocks) && (best == null || c.health < best.health || c.health == best.health && c.key.compareTo(best.key) < 0)
            )
          {
            best = c;
         }
      }

      return best;
   }

   public static double crossBindLift(List<LotusSkillRules.Box3> boxes, double feetX, double feetY, double feetZ, double age) {
      double lift = 2.4 * Math.min(1.0, Math.max(0.0, age / 10.0));

      for (LotusSkillRules.Box3 b : boxes) {
         if (!(b.maxY <= feetY) && !(b.maxX <= feetX - 0.3) && !(b.minX >= feetX + 0.3) && !(b.maxZ <= feetZ - 0.3) && !(b.minZ >= feetZ + 0.3)) {
            lift = Math.min(lift, Math.max(0.0, b.minY - feetY - 1.8));
         }
      }

      return lift;
   }

   public static boolean isPrivateMovement(String kind) {
      return PRIVATE_MOVEMENT.contains(kind);
   }

   public static LotusSkillRules.CueVisibility cueVisibility(
      String kind,
      long from,
      long now,
      boolean viewerIsEnemy,
      boolean viewerIsLocalCaster,
      boolean targetAlive,
      boolean targetAlliedToOwner,
      boolean targetCloaked,
      boolean ownerCloaked
   ) {
      if (from > now) {
         return LotusSkillRules.CueVisibility.HIDDEN;
      } else {
         if (PRIVATE_MOVEMENT.contains(kind)) {
            if (viewerIsEnemy) {
               return LotusSkillRules.CueVisibility.HIDDEN;
            }

            if (!targetAlliedToOwner && targetCloaked) {
               return LotusSkillRules.CueVisibility.HIDDEN;
            }
         }

         if (!"bitter_crop".equals(kind) || !viewerIsEnemy && targetAlive && !targetCloaked) {
            if (!"open_palm".equals(kind)
                  && !"palm_ward_spent".equals(kind)
                  && !"smoke_at_my_back".equals(kind)
                  && !"back_ward_spent".equals(kind)
                  && !"coughing_fit".equals(kind)
                  && !"smoke_collapse".equals(kind)
               || targetAlive && (!viewerIsEnemy || !targetCloaked)) {
               boolean stripOwnerPos = viewerIsEnemy && ownerCloaked;
               return new LotusSkillRules.CueVisibility(true, stripOwnerPos);
            } else {
               return LotusSkillRules.CueVisibility.HIDDEN;
            }
         } else {
            return LotusSkillRules.CueVisibility.HIDDEN;
         }
      }
   }

   @Nullable
   public static LotusSkillRules.SkillVoice skillVoice(
      String eventType,
      boolean listenerIsOwner,
      double eventX,
      double eventY,
      double eventZ,
      double listenerX,
      double listenerY,
      double listenerZ,
      double forwardX,
      double forwardZ
   ) {
      boolean isCough = "cough".equals(eventType) || "coughing_fit".equals(eventType);
      if (!isCough) {
         return null;
      } else {
         double dx = eventX - listenerX;
         double dy = eventY - listenerY;
         double dz = eventZ - listenerZ;
         double distance = Math.hypot(Math.hypot(dx, dy), dz);
         if (distance >= 16.0) {
            return null;
         } else {
            double denom = Math.hypot(forwardX, forwardZ) * Math.max(1.0, Math.hypot(dx, dz));
            double side = denom == 0.0 ? 0.0 : (-forwardZ * dx + forwardX * dz) / denom;
            float gain = (float)(0.78F * (1.0 - distance / 16.0));
            float pan = (float)Math.max(-1.0, Math.min(1.0, side));
            return new LotusSkillRules.SkillVoice("lotus_cough", gain, pan);
         }
      }
   }

   public static boolean validHook(String hook) {
      return Objects.nonNull(hook) && HOOKS.contains(hook);
   }

   public record AllyCandidate<T extends Comparable<T>>(T key, double health, double distance3d, boolean visible) {
   }

   public record Box3(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
   }

   public record CollapseOutcome(double amount, int left) {
   }

   public record CoughCharge(long until, double amount) {
      public boolean activeAt(long tick) {
         return tick < this.until;
      }
   }

   public record CueVisibility(boolean visible, boolean stripOwnerPos) {
      public static final LotusSkillRules.CueVisibility HIDDEN = new LotusSkillRules.CueVisibility(false, false);
   }

   public record DirectReduction(
      double remaining, boolean coughConsumed, boolean backWardConsumed, double backAbsorbed, boolean palmWardConsumed, double palmAbsorbed
   ) {
   }

   public interface HookParams {
      LotusSkillRules.HookParams EMPTY = new LotusSkillRules.HookParams() {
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

      static LotusSkillRules.HookParams of(@Nullable final SkillBuild build) {
         return build != null && !build.isEmpty() ? new LotusSkillRules.HookParams() {
            @Override
            public boolean has(String hook) {
               return build.has(hook);
            }

            @Override
            public double param(String hook, String key) {
               return build.param(hook, key);
            }
         } : EMPTY;
      }
   }

   public record Leaves(
      boolean heavyAsh,
      double heavyAshBonusHp,
      boolean coughingFit,
      double coughingFitReduceHp,
      int coughingFitWindowTicks,
      boolean chokingReturn,
      int chokingReturnMinExistingStacks,
      double chokingReturnBonusHp,
      boolean crosswind,
      double crosswindBoostPct,
      int crosswindDurationTicks,
      boolean longReach,
      double longReachRangeAdd,
      boolean shallowBreath,
      double shallowBreathRefundMana,
      int shallowBreathIcdTicks,
      boolean greyFurrow,
      double greyFurrowBonusHp,
      boolean twistedStem,
      double twistedStemRadiusAdd,
      boolean eveningDew,
      int eveningDewDecayAddTicks,
      boolean sootRibbon,
      int sootRibbonRecoveryTicks,
      double sootRibbonBoostPct,
      boolean coldAsh,
      double coldAshRefundMana,
      boolean bitterCrop,
      double bitterCropFirstCostHp,
      double bitterCropThirdBonusHp,
      boolean stitchTheRoot,
      double stitchTheRootBonusHp,
      boolean sleeveCatch,
      double sleeveCatchWalkPct,
      boolean smokeAtMyBack,
      int smokeAtMyBackWindowTicks,
      double smokeAtMyBackReduceHp,
      boolean spareABreath,
      double spareABreathRefundMana,
      int spareABreathIcdTicks,
      boolean looseSleeves,
      double looseSleevesRecoveryWalkPct,
      boolean seepingCross,
      int seepingCrossStackEveryTicks,
      int seepingCrossMaxStacks,
      boolean smokeCollapse,
      double smokeCollapseDamagePerStackHp,
      int smokeCollapseMaxStacks,
      int smokeCollapseStacksSpent,
      boolean openPalm,
      int openPalmBindCostTicks,
      double openPalmShieldHp,
      int openPalmShieldTicks,
      double openPalmRangeBlocks
   ) {
      public static final LotusSkillRules.Leaves EMPTY = new LotusSkillRules.Leaves(
         false,
         0.0,
         false,
         0.0,
         0,
         false,
         0,
         0.0,
         false,
         0.0,
         0,
         false,
         0.0,
         false,
         0.0,
         0,
         false,
         0.0,
         false,
         0.0,
         false,
         0,
         false,
         0,
         0.0,
         false,
         0.0,
         false,
         0.0,
         0.0,
         false,
         0.0,
         false,
         0.0,
         false,
         0,
         0.0,
         false,
         0.0,
         0,
         false,
         0.0,
         false,
         0,
         0,
         false,
         0.0,
         0,
         0,
         false,
         0,
         0.0,
         0,
         0.0
      );

      public boolean isEmpty() {
         return this == EMPTY
            || !this.heavyAsh
               && !this.coughingFit
               && !this.chokingReturn
               && !this.crosswind
               && !this.longReach
               && !this.shallowBreath
               && !this.greyFurrow
               && !this.twistedStem
               && !this.eveningDew
               && !this.sootRibbon
               && !this.coldAsh
               && !this.bitterCrop
               && !this.stitchTheRoot
               && !this.sleeveCatch
               && !this.smokeAtMyBack
               && !this.spareABreath
               && !this.looseSleeves
               && !this.seepingCross
               && !this.smokeCollapse
               && !this.openPalm;
      }

      public boolean tracksGardenVisitors() {
         return this.shallowBreath || this.crosswind || this.eveningDew || this.chokingReturn;
      }

      public static LotusSkillRules.Leaves forMove(String moveId, @Nullable SkillBuild build) {
         return forMove(moveId, LotusSkillRules.HookParams.of(build));
      }

      public static LotusSkillRules.Leaves forMove(String moveId, @Nullable LotusSkillRules.HookParams params) {
         if (params == null || params == LotusSkillRules.HookParams.EMPTY || moveId == null) {
            return EMPTY;
         } else if ("lotus_smoke_garden".equals(moveId) || "garden".equals(moveId)) {
            boolean heavyAsh = params.has("lotus_heavy_ash");
            boolean coughingFit = params.has("lotus_coughing_fit");
            boolean chokingReturn = params.has("lotus_choking_return");
            boolean crosswind = params.has("lotus_crosswind");
            boolean longReach = params.has("lotus_long_reach");
            boolean shallowBreath = params.has("lotus_shallow_breath");
            boolean greyFurrow = params.has("lotus_grey_furrow");
            boolean twistedStem = params.has("lotus_twisted_stem");
            boolean eveningDew = params.has("lotus_evening_dew");
            boolean sootRibbon = params.has("lotus_soot_ribbon");
            boolean coldAsh = params.has("lotus_cold_ash");
            boolean bitterCrop = params.has("lotus_bitter_crop");
            return !heavyAsh
                  && !coughingFit
                  && !chokingReturn
                  && !crosswind
                  && !longReach
                  && !shallowBreath
                  && !greyFurrow
                  && !twistedStem
                  && !eveningDew
                  && !sootRibbon
                  && !coldAsh
                  && !bitterCrop
               ? EMPTY
               : new LotusSkillRules.Leaves(
                  heavyAsh,
                  heavyAsh ? params.param("lotus_heavy_ash", "bonus_hp") : 0.0,
                  coughingFit,
                  coughingFit ? params.param("lotus_coughing_fit", "reduce_hp") : 0.0,
                  coughingFit ? whole(params.param("lotus_coughing_fit", "window_ticks")) : 0,
                  chokingReturn,
                  chokingReturn ? whole(params.param("lotus_choking_return", "min_existing_stacks")) : 0,
                  chokingReturn ? params.param("lotus_choking_return", "bonus_hp") : 0.0,
                  crosswind,
                  crosswind ? params.param("lotus_crosswind", "boost_pct") : 0.0,
                  crosswind ? whole(params.param("lotus_crosswind", "duration_ticks")) : 0,
                  longReach,
                  longReach ? params.param("lotus_long_reach", "range_add_blocks") : 0.0,
                  shallowBreath,
                  shallowBreath ? params.param("lotus_shallow_breath", "refund_mana") : 0.0,
                  shallowBreath ? whole(params.param("lotus_shallow_breath", "icd_ticks")) : 0,
                  greyFurrow,
                  greyFurrow ? params.param("lotus_grey_furrow", "bonus_hp") : 0.0,
                  twistedStem,
                  twistedStem ? params.param("lotus_twisted_stem", "radius_add_blocks") : 0.0,
                  eveningDew,
                  eveningDew ? whole(params.param("lotus_evening_dew", "decay_add_ticks")) : 0,
                  sootRibbon,
                  sootRibbon ? whole(params.param("lotus_soot_ribbon", "recovery_ticks")) : 0,
                  sootRibbon ? params.param("lotus_soot_ribbon", "boost_pct") : 0.0,
                  coldAsh,
                  coldAsh ? params.param("lotus_cold_ash", "refund_mana") : 0.0,
                  bitterCrop,
                  bitterCrop ? params.param("lotus_bitter_crop", "first_cost_hp") : 0.0,
                  bitterCrop ? params.param("lotus_bitter_crop", "third_bonus_hp") : 0.0,
                  false,
                  0.0,
                  false,
                  0.0,
                  false,
                  0,
                  0.0,
                  false,
                  0.0,
                  0,
                  false,
                  0.0,
                  false,
                  0,
                  0,
                  false,
                  0.0,
                  0,
                  0,
                  false,
                  0,
                  0.0,
                  0,
                  0.0
               );
         } else if (!"lotus_smoke_binding_cross_prison".equals(moveId) && !"cross".equals(moveId)) {
            return EMPTY;
         } else {
            boolean stitchTheRoot = params.has("lotus_stitch_the_root");
            boolean sleeveCatch = params.has("lotus_sleeve_catch");
            boolean smokeAtMyBack = params.has("lotus_smoke_at_my_back");
            boolean spareABreath = params.has("lotus_spare_a_breath");
            boolean looseSleeves = params.has("lotus_loose_sleeves");
            boolean seepingCross = params.has("lotus_seeping_cross");
            boolean smokeCollapse = params.has("lotus_smoke_collapse");
            boolean openPalm = params.has("lotus_open_palm");
            return !stitchTheRoot && !sleeveCatch && !smokeAtMyBack && !spareABreath && !looseSleeves && !seepingCross && !smokeCollapse && !openPalm
               ? EMPTY
               : new LotusSkillRules.Leaves(
                  false,
                  0.0,
                  false,
                  0.0,
                  0,
                  false,
                  0,
                  0.0,
                  false,
                  0.0,
                  0,
                  false,
                  0.0,
                  false,
                  0.0,
                  0,
                  false,
                  0.0,
                  false,
                  0.0,
                  false,
                  0,
                  false,
                  0,
                  0.0,
                  false,
                  0.0,
                  false,
                  0.0,
                  0.0,
                  stitchTheRoot,
                  stitchTheRoot ? params.param("lotus_stitch_the_root", "bonus_hp") : 0.0,
                  sleeveCatch,
                  sleeveCatch ? params.param("lotus_sleeve_catch", "walk_pct") : 0.0,
                  smokeAtMyBack,
                  smokeAtMyBack ? whole(params.param("lotus_smoke_at_my_back", "window_ticks")) : 0,
                  smokeAtMyBack ? params.param("lotus_smoke_at_my_back", "reduce_hp") : 0.0,
                  spareABreath,
                  spareABreath ? params.param("lotus_spare_a_breath", "refund_mana") : 0.0,
                  spareABreath ? whole(params.param("lotus_spare_a_breath", "icd_ticks")) : 0,
                  looseSleeves,
                  looseSleeves ? params.param("lotus_loose_sleeves", "recovery_walk_pct") : 0.0,
                  seepingCross,
                  seepingCross ? whole(params.param("lotus_seeping_cross", "stack_every_ticks")) : 0,
                  seepingCross ? whole(params.param("lotus_seeping_cross", "max_stacks")) : 0,
                  smokeCollapse,
                  smokeCollapse ? params.param("lotus_smoke_collapse", "damage_per_stack_hp") : 0.0,
                  smokeCollapse ? whole(params.param("lotus_smoke_collapse", "max_stacks")) : 0,
                  smokeCollapse ? whole(params.param("lotus_smoke_collapse", "stacks_spent")) : 0,
                  openPalm,
                  openPalm ? whole(params.param("lotus_open_palm", "bind_cost_ticks")) : 0,
                  openPalm ? params.param("lotus_open_palm", "shield_hp") : 0.0,
                  openPalm ? whole(params.param("lotus_open_palm", "shield_ticks")) : 0,
                  openPalm ? params.param("lotus_open_palm", "range_blocks") : 0.0
               );
         }
      }

      private static int whole(double value) {
         return (int)Math.round(value);
      }
   }

   public record PulseOutcome(double amount, boolean furrowTriggered) {
   }

   public record RefundResult(double newMana, double refunded, long nextReadyTick, boolean granted) {
   }

   public record SiphonVector(double towardX, double towardZ, double distance) {
   }

   public record SkillVoice(String sound, float gain, float pan) {
   }

   public record SmokeStride(
      long tick,
      double dirX,
      double dirZ,
      double flowFromX,
      double flowFromZ,
      double flowToX,
      double flowToZ,
      double yawFrom,
      double yawTo,
      double groundY,
      boolean groundValid,
      boolean slip,
      boolean ribbon,
      boolean recovery
   ) {
   }

   public record ThirdPulseCandidate<T extends Comparable<T>>(T entityKey, long firstContactTick) {
   }

   public record WalkWindow(long from, long until, double pct) {
      public boolean activeAt(long tick) {
         return tick >= this.from && tick < this.until;
      }
   }

   public record WardCharge(String ownerKey, long castId, long since, long until, double amount) {
      public boolean activeAt(long tick) {
         return tick < this.until;
      }
   }
}
