package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

public final class MarsSkillRules {
   public static final String BOOK = "mars";
   public static final String NODE_SET_THE_EDGE = "set_the_edge";
   public static final String NODE_STONE_HEEL = "stone_heel";
   public static final String NODE_CEASELESS_BLADES = "ceaseless_blades";
   public static final String NODE_DIAMOND_SKIN = "diamond_skin";
   public static final String NODE_TALL_CUT = "tall_cut";
   public static final String NODE_OVERFLOWING_CRYSTAL = "overflowing_crystal";
   public static final String NODE_CRYSTAL_PROVOCATION = "crystal_provocation";
   public static final String NODE_FITTED_PLATES = "fitted_plates";
   public static final String NODE_CRACKED_POINT = "cracked_point";
   public static final String NODE_SHOULDER_TO_SHOULDER = "shoulder_to_shoulder";
   public static final String NODE_SPLIT_THE_SEAM = "split_the_seam";
   public static final String NODE_SURE_FOOTING = "sure_footing";
   public static final String NODE_RETURN_STROKE = "return_stroke";
   public static final String NODE_SECOND_RANK = "second_rank";
   public static final String NODE_SWEEPING_CHALLENGE = "sweeping_challenge";
   public static final String NODE_SPIKED_PLATES = "spiked_plates";
   public static final String NODE_THIN_BLADES = "thin_blades";
   public static final String NODE_CRYSTAL_DEBT = "crystal_debt";
   public static final String NODE_CHISEL_EDGE = "chisel_edge";
   public static final String NODE_SHELTERING_SHOULDER = "sheltering_shoulder";
   public static final String HOOK_SET_THE_EDGE = "mars_set_the_edge";
   public static final String HOOK_STONE_HEEL = "mars_stone_heel";
   public static final String HOOK_CEASELESS_BLADES = "mars_ceaseless_blades";
   public static final String HOOK_DIAMOND_SKIN = "mars_diamond_skin";
   public static final String HOOK_TALL_CUT = "mars_tall_cut";
   public static final String HOOK_OVERFLOWING_CRYSTAL = "mars_overflowing_crystal";
   public static final String HOOK_CRYSTAL_PROVOCATION = "mars_crystal_provocation";
   public static final String HOOK_FITTED_PLATES = "mars_fitted_plates";
   public static final String HOOK_CRACKED_POINT = "mars_cracked_point";
   public static final String HOOK_SHOULDER_TO_SHOULDER = "mars_shoulder_to_shoulder";
   public static final String HOOK_SPLIT_THE_SEAM = "mars_split_the_seam";
   public static final String HOOK_SURE_FOOTING = "mars_sure_footing";
   public static final String HOOK_RETURN_STROKE = "mars_return_stroke";
   public static final String HOOK_SECOND_RANK = "mars_second_rank";
   public static final String HOOK_SWEEPING_CHALLENGE = "mars_sweeping_challenge";
   public static final String HOOK_SPIKED_PLATES = "mars_spiked_plates";
   public static final String HOOK_THIN_BLADES = "mars_thin_blades";
   public static final String HOOK_CRYSTAL_DEBT = "mars_crystal_debt";
   public static final String HOOK_CHISEL_EDGE = "mars_chisel_edge";
   public static final String HOOK_SHELTERING_SHOULDER = "mars_sheltering_shoulder";
   public static final List<String> ALL_HOOKS = List.of(
      "mars_set_the_edge",
      "mars_stone_heel",
      "mars_ceaseless_blades",
      "mars_diamond_skin",
      "mars_tall_cut",
      "mars_overflowing_crystal",
      "mars_crystal_provocation",
      "mars_fitted_plates",
      "mars_cracked_point",
      "mars_shoulder_to_shoulder",
      "mars_split_the_seam",
      "mars_sure_footing",
      "mars_return_stroke",
      "mars_second_rank",
      "mars_sweeping_challenge",
      "mars_spiked_plates",
      "mars_thin_blades",
      "mars_crystal_debt",
      "mars_chisel_edge",
      "mars_sheltering_shoulder"
   );
   public static final String CUE_SET_THE_EDGE = "set_the_edge";
   public static final String CUE_CHISEL_EDGE = "chisel_edge";
   public static final String CUE_CEASELESS_BLADES = "ceaseless_blades";
   public static final String CUE_SPLIT_THE_SEAM = "split_the_seam";
   public static final String CUE_CRYSTAL_PROVOCATION = "crystal_provocation";
   public static final String CUE_SPIKED_PLATES = "spiked_plates";
   public static final String CUE_SHELTERING_SHOULDER = "sheltering_shoulder";
   public static final String CUE_CRYSTAL_DEBT = "crystal_debt";
   public static final String CUE_CRYSTAL_DEBT_MANA = "crystal_debt_mana";
   public static final String CUE_COVER_PULSE = "cover_pulse";
   public static final String CUE_COVER_LEAVE = "cover_leave";
   public static final int FACET_WAIT_TICKS = 1;
   public static final int FACET_HOLD_TICKS = 29;
   public static final int FACET_MARK_TICKS = 30;
   public static final int SHELTER_MARK_TICKS = 18;
   public static final int DEBT_MARK_TICKS = 10;
   public static final int FLASH_MARK_TICKS = 10;
   public static final int HARVEST_MARK_TICKS = 20;
   public static final int COVER_PULSE_TICKS = 18;
   public static final int COVER_SCAN_TICKS = 5;
   public static final int LINGER_TICKS = 12;

   public static boolean coverScanDue(long now, long lastScan, long suitId, long scannedSuit) {
      return suitId != scannedSuit || now - lastScan >= 5L;
   }

   private MarsSkillRules() {
   }

   public static double harpeRange(double baseRange, @Nullable SkillBuild build) {
      return harpeRange(baseRange, MarsSkillRules.BuildView.of(build));
   }

   public static double harpeRange(double baseRange, MarsSkillRules.BuildView build) {
      return baseRange + safe(build).param("mars_tall_cut", "range_add_blocks");
   }

   public static double harpeTurn(double baseTurn, @Nullable SkillBuild build) {
      return harpeTurn(baseTurn, MarsSkillRules.BuildView.of(build));
   }

   public static double harpeTurn(double baseTurn, MarsSkillRules.BuildView build) {
      MarsSkillRules.BuildView k = safe(build);
      return Math.max(0.0, baseTurn + k.param("mars_thin_blades", "turn_add_deg_per_tick") - k.param("mars_chisel_edge", "turn_cost_deg_per_tick"));
   }

   public static double overflowMana(@Nullable SkillBuild build) {
      return overflowMana(MarsSkillRules.BuildView.of(build));
   }

   public static double overflowMana(MarsSkillRules.BuildView build) {
      MarsSkillRules.BuildView k = safe(build);
      return k.has("mars_overflowing_crystal") ? k.param("mars_overflowing_crystal", "refund_mana") : 0.0;
   }

   public static double armorIntegrity(double baseHp, @Nullable SkillBuild build) {
      return armorIntegrity(baseHp, MarsSkillRules.BuildView.of(build));
   }

   public static double armorIntegrity(double baseHp, MarsSkillRules.BuildView build) {
      return baseHp + safe(build).param("mars_fitted_plates", "integrity_hp");
   }

   public static double armorFormWalkFactor(double baseFactor, @Nullable SkillBuild build) {
      return armorFormWalkFactor(baseFactor, MarsSkillRules.BuildView.of(build));
   }

   public static double armorFormWalkFactor(double baseFactor, MarsSkillRules.BuildView build) {
      MarsSkillRules.BuildView k = safe(build);
      return !k.has("mars_sure_footing") ? baseFactor : Math.max(baseFactor * 100.0, k.param("mars_sure_footing", "walk_pct")) / 100.0;
   }

   public static MarsSkillRules.CoverSpec coverGeometry(CloverMarsKit.Page armorPage, @Nullable SkillBuild build) {
      return coverGeometry(armorPage.coverRange(), armorPage.lane(), armorPage.absorb(), armorPage.cover(), MarsSkillRules.BuildView.of(build));
   }

   public static MarsSkillRules.CoverSpec coverGeometry(double baseRange, double baseLane, double baseAbsorb, double baseCover, @Nullable SkillBuild build) {
      return coverGeometry(baseRange, baseLane, baseAbsorb, baseCover, MarsSkillRules.BuildView.of(build));
   }

   public static MarsSkillRules.CoverSpec coverGeometry(double baseRange, double baseLane, double baseAbsorb, double baseCover, MarsSkillRules.BuildView build) {
      MarsSkillRules.BuildView k = safe(build);
      return new MarsSkillRules.CoverSpec(
         baseRange + k.param("mars_second_rank", "range_add_blocks"),
         baseLane + k.param("mars_shoulder_to_shoulder", "cover_add_blocks"),
         baseAbsorb - k.param("mars_sheltering_shoulder", "self_cost_pct_points") / 100.0,
         baseCover + k.param("mars_sheltering_shoulder", "ally_add_pct_points") / 100.0
      );
   }

   public static double[] clampAim(double ownerX, double ownerZ, double pointX, double pointY, double pointZ, double maxRange) {
      double d = Math.hypot(pointX - ownerX, pointZ - ownerZ);
      double u = Math.min(1.0, maxRange / (d > 0.0 ? d : 1.0));
      return new double[]{ownerX + (pointX - ownerX) * u, pointY, ownerZ + (pointZ - ownerZ) * u};
   }

   public static double[] flatDirection(double ax, double az, double bx, double bz) {
      double d = Math.hypot(bx - ax, bz - az);
      return d > 1.0E-7 ? new double[]{(bx - ax) / d, (bz - az) / d} : new double[]{0.0, -1.0};
   }

   public static boolean coversAlly(
      double ownerX,
      double ownerZ,
      double faceX,
      double faceZ,
      double allyX,
      double allyZ,
      double sourceX,
      double sourceZ,
      double guardArcDeg,
      MarsSkillRules.CoverSpec cover
   ) {
      double fl = Math.hypot(faceX, faceZ);
      double fx = fl > 1.0E-7 ? faceX / fl : 0.0;
      double fz = fl > 1.0E-7 ? faceZ / fl : -1.0;
      double[] toSource = flatDirection(ownerX, ownerZ, sourceX, sourceZ);
      if (fx * toSource[0] + fz * toSource[1] < Math.cos(Math.toRadians(guardArcDeg))) {
         return false;
      } else {
         double dx = allyX - ownerX;
         double dz = allyZ - ownerZ;
         if (!(dx * fx + dz * fz >= 0.0) && !(Math.hypot(dx, dz) > cover.range()) && !(Math.abs(dx * fz - dz * fx) > cover.lane())) {
            double[] d = flatDirection(sourceX, sourceZ, allyX, allyZ);
            double x = ownerX - sourceX;
            double z = ownerZ - sourceZ;
            double t = x * d[0] + z * d[1];
            double sd = Math.hypot(allyX - sourceX, allyZ - sourceZ);
            return t > 0.0 && t < sd && Math.abs(x * d[1] - z * d[0]) <= cover.lane();
         } else {
            return false;
         }
      }
   }

   public static boolean hitFromBack(double victimX, double victimZ, double victimFaceX, double victimFaceZ, double attackerX, double attackerZ) {
      double fl = Math.hypot(victimFaceX, victimFaceZ);
      double fx = fl > 1.0E-7 ? victimFaceX / fl : 0.0;
      double fz = fl > 1.0E-7 ? victimFaceZ / fl : -1.0;
      double[] to = flatDirection(victimX, victimZ, attackerX, attackerZ);
      return fx * to[0] + fz * to[1] < 0.0;
   }

   private static MarsSkillRules.BuildView safe(@Nullable MarsSkillRules.BuildView build) {
      return build == null ? MarsSkillRules.BuildView.EMPTY : build;
   }

   public record ArmorAbsorbResult(double manaRefund, boolean debtMark, boolean shelterMark, double reflectHp, boolean spikedMark) {
      public static final MarsSkillRules.ArmorAbsorbResult NONE = new MarsSkillRules.ArmorAbsorbResult(0.0, false, false, 0.0, false);
   }

   public interface BuildView {
      MarsSkillRules.BuildView EMPTY = new MarsSkillRules.BuildView() {
         @Override
         public boolean active(String node) {
            return false;
         }

         @Override
         public double param(String hook, String key) {
            return 0.0;
         }

         @Override
         public boolean has(String hook) {
            return false;
         }
      };

      boolean active(String var1);

      double param(String var1, String var2);

      boolean has(String var1);

      static MarsSkillRules.BuildView of(@Nullable final SkillBuild build) {
         return build != null && !build.isEmpty() && "mars".equals(build.book()) ? new MarsSkillRules.BuildView() {
            @Override
            public boolean active(String node) {
               return build.active(node);
            }

            @Override
            public double param(String hook, String key) {
               return build.param(hook, key);
            }

            @Override
            public boolean has(String hook) {
               return build.has(hook);
            }
         } : EMPTY;
      }
   }

   public static enum CoverPulseKind {
      NONE,
      GAIN,
      LEAVE;
   }

   public record CoverSpec(double range, double lane, double absorb, double cover) {
   }

   public record FacetMark(String node, String targetKey, double[] pos, int ticks, boolean back) {
   }

   public record HarpeHitResult(double bonusHp, List<MarsSkillRules.FacetMark> marks) {
      public static final MarsSkillRules.HarpeHitResult NONE = new MarsSkillRules.HarpeHitResult(0.0, List.of());
   }

   public record HarpeLandedResult(@Nullable String provokedTarget, @Nullable MarsSkillRules.ProvocationSpec provocation) {
      public static final MarsSkillRules.HarpeLandedResult NONE = new MarsSkillRules.HarpeLandedResult(null, null);
   }

   public record HitTakenResult(double reduceHp, double damageScale) {
      public static final MarsSkillRules.HitTakenResult NONE = new MarsSkillRules.HitTakenResult(0.0, 1.0);
   }

   public record ProvocationSpec(int durationTicks, int bossTicks, double pvpReducePct) {
   }

   public static final class Tracker {
      private long setEdgeCast = Long.MIN_VALUE;
      private long chiselEdgeCast = Long.MIN_VALUE;
      private long crackedPointCast = Long.MIN_VALUE;
      private long crystalDebtSuit = Long.MIN_VALUE;
      private long splitSeamCast = Long.MIN_VALUE;
      private final Set<String> splitTargets = new HashSet<>();
      private boolean splitPaid;
      private long harvestBankUntil = Long.MIN_VALUE;
      private long ceaselessCast = Long.MIN_VALUE;
      private int ceaselessBlades;
      private boolean ceaselessPaid;
      private long provokeCast = Long.MIN_VALUE;
      private final List<String> provokeStruck = new ArrayList<>();
      @Nullable
      private MarsSkillRules.ProvocationSpec provokeSpec;
      private long spikedSuit = Long.MIN_VALUE;
      private final Set<String> spikedAttacks = new HashSet<>();
      private long returnStrokeUntil = Long.MIN_VALUE;
      private long stoneHeelArmedBy = Long.MIN_VALUE;
      private long stoneHeelSpentBy = Long.MIN_VALUE;
      private long coverSuit = Long.MIN_VALUE;
      private long soakedSuit = Long.MIN_VALUE;
      private final Set<String> coverAllies = new HashSet<>();
      private final Map<Long, Map<String, Integer>> harpeContacts = new HashMap<>();

      public void reset() {
         this.setEdgeCast = this.chiselEdgeCast = this.crackedPointCast = this.crystalDebtSuit = Long.MIN_VALUE;
         this.splitSeamCast = Long.MIN_VALUE;
         this.splitTargets.clear();
         this.splitPaid = false;
         this.harvestBankUntil = Long.MIN_VALUE;
         this.ceaselessCast = Long.MIN_VALUE;
         this.ceaselessBlades = 0;
         this.ceaselessPaid = false;
         this.provokeCast = Long.MIN_VALUE;
         this.provokeStruck.clear();
         this.provokeSpec = null;
         this.spikedSuit = Long.MIN_VALUE;
         this.spikedAttacks.clear();
         this.returnStrokeUntil = Long.MIN_VALUE;
         this.stoneHeelArmedBy = this.stoneHeelSpentBy = Long.MIN_VALUE;
         this.coverSuit = Long.MIN_VALUE;
         this.soakedSuit = Long.MIN_VALUE;
         this.coverAllies.clear();
         this.harpeContacts.clear();
      }

      public int nextHarpeContact(long castId, String targetKey) {
         return this.harpeContacts.computeIfAbsent(castId, k -> new HashMap<>()).merge(targetKey, 1, Integer::sum);
      }

      public void clearHarpeCast(long castId) {
         this.harpeContacts.remove(castId);
      }

      public MarsSkillRules.HarpeHitResult onHarpeHit(
         @Nullable SkillBuild build, long castId, String targetKey, int contact, boolean unblocked, boolean armoredLaunch, double[] pos, boolean back
      ) {
         return this.onHarpeHit(MarsSkillRules.BuildView.of(build), castId, targetKey, contact, unblocked, armoredLaunch, pos, back);
      }

      public MarsSkillRules.HarpeHitResult onHarpeHit(
         MarsSkillRules.BuildView build, long castId, String targetKey, int contact, boolean unblocked, boolean armoredLaunch, double[] pos, boolean back
      ) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         if (k == MarsSkillRules.BuildView.EMPTY) {
            return MarsSkillRules.HarpeHitResult.NONE;
         } else {
            double bonus = 0.0;
            List<MarsSkillRules.FacetMark> marks = null;
            if (k.has("mars_set_the_edge") && contact == 5 && this.setEdgeCast != castId) {
               this.setEdgeCast = castId;
               bonus += k.param("mars_set_the_edge", "bonus_hp");
               marks = new ArrayList<>(2);
               marks.add(new MarsSkillRules.FacetMark("set_the_edge", targetKey, (double[])pos.clone(), 30, back));
            }

            if (k.has("mars_chisel_edge") && contact == 8 && this.chiselEdgeCast != castId) {
               this.chiselEdgeCast = castId;
               bonus += k.param("mars_chisel_edge", "bonus_hp");
               if (marks == null) {
                  marks = new ArrayList<>(1);
               }

               marks.add(new MarsSkillRules.FacetMark("chisel_edge", targetKey, (double[])pos.clone(), 30, back));
            }

            if (k.has("mars_cracked_point") && armoredLaunch && unblocked && this.crackedPointCast != castId) {
               this.crackedPointCast = castId;
               bonus += k.param("mars_cracked_point", "bonus_hp");
            }

            return bonus == 0.0 && marks == null
               ? MarsSkillRules.HarpeHitResult.NONE
               : new MarsSkillRules.HarpeHitResult(bonus, marks == null ? List.of() : List.copyOf(marks));
         }
      }

      public MarsSkillRules.HarpeLandedResult onHarpeLanded(
         @Nullable SkillBuild build,
         long tick,
         long castId,
         String targetKey,
         int contact,
         boolean unblocked,
         boolean first,
         boolean facetEarned,
         double damageAmount
      ) {
         return this.onHarpeLanded(MarsSkillRules.BuildView.of(build), tick, castId, targetKey, contact, unblocked, first, facetEarned, damageAmount);
      }

      public MarsSkillRules.HarpeLandedResult onHarpeLanded(
         MarsSkillRules.BuildView build,
         long tick,
         long castId,
         String targetKey,
         int contact,
         boolean unblocked,
         boolean first,
         boolean facetEarned,
         double damageAmount
      ) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         if (k == MarsSkillRules.BuildView.EMPTY) {
            return MarsSkillRules.HarpeLandedResult.NONE;
         } else {
            if (k.has("mars_split_the_seam")) {
               if (this.splitSeamCast != castId) {
                  this.splitSeamCast = castId;
                  this.splitTargets.clear();
                  this.splitPaid = false;
               }

               if (unblocked) {
                  this.splitTargets.add(targetKey);
               }
            }

            if (k.has("mars_ceaseless_blades")) {
               if (this.ceaselessCast != castId) {
                  this.ceaselessCast = castId;
                  this.ceaselessBlades = 0;
                  this.ceaselessPaid = false;
               }

               if (damageAmount > 0.0) {
                  this.ceaselessBlades++;
               }
            }

            String provokedTarget = null;
            MarsSkillRules.ProvocationSpec provocation = null;
            if (k.has("mars_crystal_provocation")) {
               int bladesNeeded = (int)Math.round(k.param("mars_crystal_provocation", "blades"));
               if (contact == bladesNeeded) {
                  if (this.provokeCast != castId) {
                     this.provokeCast = castId;
                     this.provokeStruck.clear();
                     this.provokeSpec = new MarsSkillRules.ProvocationSpec(
                        (int)Math.round(k.param("mars_crystal_provocation", "duration_ticks")),
                        (int)Math.round(k.param("mars_crystal_provocation", "boss_ticks")),
                        k.param("mars_crystal_provocation", "pvp_reduce_pct")
                     );
                     provokedTarget = targetKey;
                     provocation = this.provokeSpec;
                  }

                  this.provokeStruck.add(targetKey);
               }
            }

            if (k.has("mars_return_stroke") && first && facetEarned) {
               this.returnStrokeUntil = tick + Math.round(k.param("mars_return_stroke", "duration_ticks"));
            }

            if (k.has("mars_stone_heel") && unblocked && this.stoneHeelArmedBy != castId && this.stoneHeelSpentBy != castId) {
               this.stoneHeelArmedBy = castId;
            }

            return provokedTarget == null ? MarsSkillRules.HarpeLandedResult.NONE : new MarsSkillRules.HarpeLandedResult(provokedTarget, provocation);
         }
      }

      public MarsSkillRules.VolleyEndResult onHarpeVolleyEnd(
         @Nullable SkillBuild build, long tick, long castId, boolean armored, ToDoubleFunction<String> distanceOf
      ) {
         return this.onHarpeVolleyEnd(MarsSkillRules.BuildView.of(build), tick, castId, armored, distanceOf);
      }

      public MarsSkillRules.VolleyEndResult onHarpeVolleyEnd(
         MarsSkillRules.BuildView build, long tick, long castId, boolean armored, ToDoubleFunction<String> distanceOf
      ) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         this.clearHarpeCast(castId);
         if (k == MarsSkillRules.BuildView.EMPTY) {
            return MarsSkillRules.VolleyEndResult.NONE;
         } else {
            boolean harvested = false;
            double mend = 0.0;
            if (k.has("mars_split_the_seam")) {
               int needed = (int)Math.round(k.param("mars_split_the_seam", "targets"));
               if (this.splitSeamCast == castId && !this.splitPaid && this.splitTargets.size() >= needed) {
                  this.splitPaid = true;
                  harvested = true;
                  if (armored) {
                     mend = k.param("mars_split_the_seam", "mend_integrity");
                  } else {
                     this.harvestBankUntil = tick + Math.round(k.param("mars_split_the_seam", "window_ticks"));
                  }
               }
            }

            int cooldownCut = 0;
            if (k.has("mars_ceaseless_blades")) {
               int needed = (int)Math.round(k.param("mars_ceaseless_blades", "blades"));
               if (this.ceaselessCast == castId && !this.ceaselessPaid && this.ceaselessBlades >= needed) {
                  this.ceaselessPaid = true;
                  cooldownCut = (int)Math.round(k.param("mars_ceaseless_blades", "cooldown_cut_ticks"));
               }
            }

            List<String> sweepTargets = List.of();
            MarsSkillRules.ProvocationSpec sweepSpec = null;
            if (k.has("mars_sweeping_challenge") && this.provokeCast == castId && this.provokeSpec != null && this.provokeStruck.size() > 1) {
               int extra = (int)Math.round(k.param("mars_sweeping_challenge", "extra_targets"));
               List<String> rest = new ArrayList<>();

               for (int i = 1; i < this.provokeStruck.size(); i++) {
                  String id = this.provokeStruck.get(i);
                  double d = distanceOf.applyAsDouble(id);
                  if (Double.isFinite(d)) {
                     rest.add(id);
                  }
               }

               rest.sort(Comparator.comparingDouble(distanceOf).thenComparing(String::compareTo));
               if (extra > 0 && !rest.isEmpty()) {
                  sweepTargets = List.copyOf(rest.subList(0, Math.min(extra, rest.size())));
                  sweepSpec = this.provokeSpec;
               }
            }

            return !harvested && cooldownCut == 0 && sweepTargets.isEmpty()
               ? MarsSkillRules.VolleyEndResult.NONE
               : new MarsSkillRules.VolleyEndResult(harvested, mend, cooldownCut, sweepTargets, sweepSpec);
         }
      }

      public double onArmorFormed(@Nullable SkillBuild build, long tick) {
         return this.onArmorFormed(MarsSkillRules.BuildView.of(build), tick);
      }

      public double onArmorFormed(MarsSkillRules.BuildView build, long tick) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         if (k.has("mars_split_the_seam") && this.harvestBankUntil != Long.MIN_VALUE) {
            double bank = tick <= this.harvestBankUntil ? k.param("mars_split_the_seam", "mend_integrity") : 0.0;
            this.harvestBankUntil = Long.MIN_VALUE;
            return bank;
         } else {
            return 0.0;
         }
      }

      public double onMeleeHit(@Nullable SkillBuild build, long tick, boolean unblocked) {
         return this.onMeleeHit(MarsSkillRules.BuildView.of(build), tick, unblocked);
      }

      public double onMeleeHit(MarsSkillRules.BuildView build, long tick, boolean unblocked) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         if (k.has("mars_return_stroke") && unblocked && this.returnStrokeUntil != Long.MIN_VALUE) {
            double bonus = tick <= this.returnStrokeUntil ? k.param("mars_return_stroke", "bonus_hp") : 0.0;
            this.returnStrokeUntil = Long.MIN_VALUE;
            return bonus;
         } else {
            return 0.0;
         }
      }

      public MarsSkillRules.HitTakenResult onHitTaken(@Nullable SkillBuild liveBuild, long tick, boolean direct, boolean guarded, int facets) {
         return this.onHitTaken(MarsSkillRules.BuildView.of(liveBuild), tick, direct, guarded, facets);
      }

      public MarsSkillRules.HitTakenResult onHitTaken(MarsSkillRules.BuildView liveBuild, long tick, boolean direct, boolean guarded, int facets) {
         MarsSkillRules.BuildView live = MarsSkillRules.safe(liveBuild);
         if (direct && live != MarsSkillRules.BuildView.EMPTY) {
            double reduce = 0.0;
            double scale = 1.0;
            if (live.has("mars_stone_heel") && this.stoneHeelArmedBy != Long.MIN_VALUE && (guarded || facets <= 0)) {
               if (facets > 0) {
                  reduce += live.param("mars_stone_heel", "reduce_hp");
               }

               this.stoneHeelSpentBy = this.stoneHeelArmedBy;
               this.stoneHeelArmedBy = Long.MIN_VALUE;
            }

            if (live.has("mars_diamond_skin") && facets >= (int)Math.round(live.param("mars_diamond_skin", "facets"))) {
               scale *= 1.0 - live.param("mars_diamond_skin", "reduce_pct") / 100.0;
            }

            return reduce == 0.0 && scale == 1.0 ? MarsSkillRules.HitTakenResult.NONE : new MarsSkillRules.HitTakenResult(reduce, scale);
         } else {
            return MarsSkillRules.HitTakenResult.NONE;
         }
      }

      public MarsSkillRules.ArmorAbsorbResult onArmorAbsorb(
         @Nullable SkillBuild armorBuild, long suitId, boolean forAlly, boolean melee, @Nullable String attackKey, double soaked, double allyTotal
      ) {
         return this.onArmorAbsorb(MarsSkillRules.BuildView.of(armorBuild), suitId, forAlly, melee, attackKey, soaked, allyTotal);
      }

      public MarsSkillRules.ArmorAbsorbResult onArmorAbsorb(
         MarsSkillRules.BuildView armorBuild, long suitId, boolean forAlly, boolean melee, @Nullable String attackKey, double soaked, double allyTotal
      ) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(armorBuild);
         if (k == MarsSkillRules.BuildView.EMPTY) {
            return MarsSkillRules.ArmorAbsorbResult.NONE;
         } else {
            if (forAlly && soaked > 0.0) {
               this.soakedSuit = suitId;
            }

            double refund = 0.0;
            boolean debtMark = false;
            boolean shelterMark = false;
            double reflectHp = 0.0;
            boolean spikedMark = false;
            if (forAlly && k.has("mars_crystal_debt") && allyTotal >= k.param("mars_crystal_debt", "absorbed_hp") && this.crystalDebtSuit != suitId) {
               this.crystalDebtSuit = suitId;
               refund += k.param("mars_crystal_debt", "refund_mana");
               debtMark = true;
            }

            if (forAlly && k.has("mars_sheltering_shoulder") && soaked > 0.0) {
               shelterMark = true;
            }

            if (k.has("mars_spiked_plates") && melee && soaked > 0.0) {
               if (this.spikedSuit != suitId) {
                  this.spikedSuit = suitId;
                  this.spikedAttacks.clear();
               }

               if (attackKey == null || this.spikedAttacks.add(attackKey)) {
                  reflectHp = k.param("mars_spiked_plates", "reflect_hp");
                  spikedMark = true;
               }
            }

            return refund == 0.0 && !debtMark && !shelterMark && reflectHp == 0.0 && !spikedMark
               ? MarsSkillRules.ArmorAbsorbResult.NONE
               : new MarsSkillRules.ArmorAbsorbResult(refund, debtMark, shelterMark, reflectHp, spikedMark);
         }
      }

      public void onFacetsExpired() {
         if (this.stoneHeelArmedBy != Long.MIN_VALUE) {
            this.stoneHeelSpentBy = this.stoneHeelArmedBy;
            this.stoneHeelArmedBy = Long.MIN_VALUE;
         }
      }

      public void clearBookSwap() {
         this.returnStrokeUntil = Long.MIN_VALUE;
         this.stoneHeelArmedBy = Long.MIN_VALUE;
         this.stoneHeelSpentBy = Long.MIN_VALUE;
         this.coverSuit = Long.MIN_VALUE;
         this.soakedSuit = Long.MIN_VALUE;
         this.coverAllies.clear();
      }

      public boolean hasReturnStroke(long tick) {
         return this.returnStrokeUntil != Long.MIN_VALUE && tick <= this.returnStrokeUntil;
      }

      public boolean hasStoneHeelCharge() {
         return this.stoneHeelArmedBy != Long.MIN_VALUE;
      }

      public MarsSkillRules.CoverPulseKind stepCoverPulse(MarsSkillRules.BuildView build, long suitId, Set<String> currentCovered) {
         MarsSkillRules.BuildView k = MarsSkillRules.safe(build);
         boolean soakedAllyThisTick = suitId != Long.MIN_VALUE && this.soakedSuit == suitId;
         this.soakedSuit = Long.MIN_VALUE;
         if (!k.active("shoulder_to_shoulder") && !k.active("second_rank")) {
            this.coverSuit = Long.MIN_VALUE;
            this.coverAllies.clear();
            return MarsSkillRules.CoverPulseKind.NONE;
         } else {
            MarsSkillRules.CoverPulseKind out = MarsSkillRules.CoverPulseKind.NONE;
            if (suitId != Long.MIN_VALUE && (suitId != this.coverSuit || !currentCovered.equals(this.coverAllies) || soakedAllyThisTick)) {
               boolean added = false;

               for (String id : currentCovered) {
                  if (!this.coverAllies.contains(id)) {
                     added = true;
                     break;
                  }
               }

               boolean leave = suitId == this.coverSuit && !soakedAllyThisTick && !added;
               out = leave ? MarsSkillRules.CoverPulseKind.LEAVE : MarsSkillRules.CoverPulseKind.GAIN;
            }

            this.coverSuit = suitId;
            this.coverAllies.clear();
            this.coverAllies.addAll(currentCovered);
            return out;
         }
      }
   }

   public record VolleyEndResult(
      boolean harvested, double mendIntegrity, int cooldownCutTicks, List<String> sweepTargets, @Nullable MarsSkillRules.ProvocationSpec sweepSpec
   ) {
      public static final MarsSkillRules.VolleyEndResult NONE = new MarsSkillRules.VolleyEndResult(false, 0.0, 0, List.of(), null);
   }
}
