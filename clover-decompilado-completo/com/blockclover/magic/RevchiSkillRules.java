package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class RevchiSkillRules {
   public static final String BOOK = "revchi";
   public static final String LOOSE_END_MOVE = "revchi_loose_end";
   public static final String FEEDBACK_COMBO_MOVE = "revchi_skill_feedback_combo";
   public static final int TPS = 20;
   public static final double EPS = 1.0E-8;
   private static final long NEVER = -1000000000L;
   public static final String LONG_SHACKLE = "long_shackle";
   public static final String APPRAISERS_EYE = "appraisers_eye";
   public static final String RECOILING_CHAINS = "recoiling_chains";
   public static final String IRON_KNUCKLE = "iron_knuckle";
   public static final String SECOND_LINK = "second_link";
   public static final String CLOSE_ACCOUNTS = "close_accounts";
   public static final String HOLLOW_RATTLE = "hollow_rattle";
   public static final String BARBED_LEDGER = "barbed_ledger";
   public static final String SPARE_LOOP = "spare_loop";
   public static final String VIPERS_DUE = "vipers_due";
   public static final String LOOSE_END = "loose_end";
   public static final String FESTERING_REND = "festering_rend";
   public static final String PAY_OUT = "pay_out";
   public static final String COLLECTING_INTEREST = "collecting_interest";
   public static final String TAUT_WIRE = "taut_wire";
   public static final String CAREFUL_MEASURE = "careful_measure";
   public static final String PARTING_CUT = "parting_cut";
   public static final String MEASURED_CUTS = "measured_cuts";
   public static final String LONG_CHAIN = "long_chain";
   public static final String LAST_ACCOUNT = "last_account";
   public static final String PAID_IN_FULL = "paid_in_full";
   public static final List<String> ALL_NODES = List.of(
      "long_shackle",
      "appraisers_eye",
      "recoiling_chains",
      "iron_knuckle",
      "second_link",
      "close_accounts",
      "hollow_rattle",
      "barbed_ledger",
      "spare_loop",
      "vipers_due",
      "loose_end",
      "festering_rend",
      "pay_out",
      "collecting_interest",
      "taut_wire",
      "careful_measure",
      "parting_cut",
      "measured_cuts",
      "long_chain",
      "last_account",
      "paid_in_full"
   );
   public static final List<String> QUERY_HOOKS = List.of(
      "revchi_long_shackle", "revchi_hollow_rattle", "revchi_appraisers_eye", "revchi_barbed_ledger", "revchi_pay_out", "revchi_long_chain", "revchi_loose_end"
   );
   public static final List<String> REACTION_HOOKS = List.of(
      "revchi_recoiling_chains",
      "revchi_second_link",
      "revchi_spare_loop",
      "revchi_iron_knuckle",
      "revchi_close_accounts",
      "revchi_vipers_due",
      "revchi_last_account",
      "revchi_festering_rend",
      "revchi_collecting_interest",
      "revchi_careful_measure",
      "revchi_parting_cut",
      "revchi_measured_cuts",
      "revchi_paid_in_full",
      "revchi_taut_wire"
   );
   public static final String CUE_SECOND_LINK = "second_link";
   public static final String CUE_RELAY_HELD = "relay_held";
   public static final String CUE_RELAY_BROKEN = "relay_broken";
   public static final String CUE_RELAY_EXPIRED = "relay_expired";
   public static final String CUE_RELAY_MISSED = "relay_missed";
   public static final String CUE_LOOSE_WRIST = "loose_wrist";
   public static final String CUE_LOOSE_RELEASE = "loose_release";
   public static final String CUE_VIPERS_DUE = "vipers_due";
   public static final String CUE_LAST_ACCOUNT = "last_account";
   public static final String CUE_IRON_KNUCKLE = "iron_knuckle";
   public static final String CUE_PARTING_CUT = "parting_cut";
   public static final String CUE_FESTERING_REND = "festering_rend";
   public static final String CUE_COLLECTING_INTEREST = "collecting_interest";
   public static final String CUE_PAID_IN_FULL = "paid_in_full";
   public static final String CUE_TAUT_WIRE = "taut_wire";
   public static final String CUE_CLOSE_ACCOUNTS_REFUND = "close_accounts_refund";
   public static final String CUE_CAREFUL_MEASURE_REFUND = "careful_measure_refund";
   public static final String CUE_SPARE_LOOP_REFUND = "spare_loop_refund";
   public static final String CUE_LOOSE_END_REFUND = "loose_end_refund";
   public static final int CUE_TICKS_VIPERS_DUE = 16;
   public static final int CUE_TICKS_LAST_ACCOUNT = 20;
   public static final int CUE_TICKS_IRON_KNUCKLE = 16;
   public static final int CUE_TICKS_PARTING_CUT = 14;
   public static final int CUE_TICKS_ACCENT = 10;
   public static final int CUE_TICKS_TAUT_WIRE = 14;
   public static final int CUE_TICKS_REFUND = 16;
   public static final int CUE_TICKS_CHAIN_EVENT = 16;
   public static final int HUD_READ_EXTEND_TICKS = 4;
   public static final int HUD_SPENT_REND_TICKS = 7;
   public static final String CD_SECOND_LINK = "revchi_second_link";
   public static final String CD_SPARE_LOOP = "revchi_spare_loop";
   public static final String CD_IRON_KNUCKLE = "revchi_iron_knuckle";
   public static final String CD_CLOSE_ACCOUNTS = "revchi_close_accounts";
   public static final String CD_DEBT = "revchi_debt";
   public static final String CD_LOOSE_END = "revchi_loose_end";
   public static final String CD_TAUT_WIRE = "revchi_taut_wire";
   public static final String CD_CAREFUL_MEASURE = "revchi_careful_measure";
   public static final String CD_PAID_IN_FULL = "revchi_paid_in_full";
   public static final List<String> SKILL_AUDIO_TAKES = List.of(
      "relay_depart",
      "cuff_seat",
      "loose_tail",
      "wrist_drop",
      "link_snap",
      "viper_bite",
      "iron_knock",
      "rend_tear",
      "wire_twang",
      "refund_clink",
      "rev_u_viper_final_clink",
      "rev_u_bind_seal_pulse",
      "rev_u_bind_slack_slide",
      "rev_u_viper_converge_hit"
   );
   public static final Set<String> REFUND_NODES = Set.of("close_accounts", "careful_measure", "spare_loop", "loose_end");
   public static final Set<String> BINDING_ENDING_SOUNDS = Set.of(
      "rev_u_bind_slack_latch",
      "rev_u_bind_dark_release",
      "rev_u_bind_slack_slide",
      "rev_u_bind_pile_drop",
      "rev_u_bind_pile_chains",
      "rev_u_bind_pile_thud",
      "rev_u_bind_settle"
   );
   public static final double LONG_SHACKLE_EXTRA_RANGE_BLOCKS = 2.0;
   public static final int APPRAISERS_EYE_EXTRA_READ_TICKS = 40;
   public static final int RECOILING_CHAINS_COOLDOWN_CUT_TICKS = 60;
   public static final double IRON_KNUCKLE_BONUS_HP = 1.0;
   public static final int IRON_KNUCKLE_LOCKOUT_TICKS = 180;
   public static final int SECOND_LINK_MAX_TARGETS = 1;
   public static final double SECOND_LINK_SEARCH_BLOCKS = 2.25;
   public static final double SECOND_LINK_HIT_RADIUS_BLOCKS = 0.55;
   public static final double SECOND_LINK_HEIGHT_BLOCKS = 2.0;
   public static final int SECOND_LINK_DELAY_TICKS = 14;
   public static final int SECOND_LINK_ROOT_TICKS = 16;
   public static final double SECOND_LINK_BREAK_HP = 1.0;
   public static final int SECOND_LINK_LOCKOUT_TICKS = 200;
   public static final double CLOSE_ACCOUNTS_REFUND_MANA = 2.0;
   public static final int CLOSE_ACCOUNTS_LOCKOUT_TICKS = 180;
   public static final double HOLLOW_RATTLE_WALK_PCT = 100.0;
   public static final int HOLLOW_RATTLE_START_TICK = 0;
   public static final int HOLLOW_RATTLE_END_TICK_EXCLUSIVE = 22;
   public static final int BARBED_LEDGER_READ_BONUS_TICKS = 32;
   public static final int SPARE_LOOP_WINDOW_TICKS = 20;
   public static final double SPARE_LOOP_REFUND_MANA = 3.0;
   public static final int SPARE_LOOP_LOCKOUT_TICKS = 200;
   public static final int VIPERS_DUE_MINIMUM_REND = 2;
   public static final double VIPERS_DUE_DAMAGE_HP = 1.5;
   public static final int VIPERS_DUE_LOCKOUT_TICKS = 180;
   public static final double LOOSE_END_MANA = 0.0;
   public static final int LOOSE_END_COOLDOWN_TICKS = 200;
   public static final int LOOSE_END_COMMIT_TICK = 6;
   public static final int LOOSE_END_RECOVERY_TICK = 18;
   public static final double LOOSE_END_RANGE_BLOCKS = 16.0;
   public static final double LOOSE_END_MANA_REFUND = 4.0;
   public static final int FESTERING_REND_EXTRA_TICKS = 40;
   public static final double PAY_OUT_SEARCH_BLOCKS = 2.8;
   public static final double COLLECTING_INTEREST_DRAIN_MANA = 3.0;
   public static final double COLLECTING_INTEREST_CAP_PER_READ = 12.0;
   public static final int TAUT_WIRE_WINDOW_TICKS = 20;
   public static final double TAUT_WIRE_DAMAGE_REDUCTION_HP = 1.5;
   public static final int TAUT_WIRE_LOCKOUT_TICKS = 180;
   public static final double CAREFUL_MEASURE_REFUND_MANA = 3.0;
   public static final int CAREFUL_MEASURE_LOCKOUT_TICKS = 240;
   public static final double PARTING_CUT_DAMAGE_HP = 3.0;
   public static final int PARTING_CUT_REND_STACKS = 1;
   public static final double MEASURED_CUTS_BONUS_HP_PER_RAKE = 1.0;
   public static final int LONG_CHAIN_ROOT_TICKS = 22;
   public static final int LONG_CHAIN_PRIMARY_ROOT_COST_TICKS = 14;
   public static final int LAST_ACCOUNT_MINIMUM_REND = 2;
   public static final double LAST_ACCOUNT_BONUS_HP = 3.9;
   public static final int LAST_ACCOUNT_SPEND_REND = 2;
   public static final int LAST_ACCOUNT_LOCKOUT_TICKS = 180;
   public static final double LAST_ACCOUNT_SEALED_BONUS_HP = 3.0;
   public static final double PAID_IN_FULL_BONUS_HP = 3.0;
   public static final double PAID_IN_FULL_MANA_THRESHOLD_PCT = 40.0;
   public static final int PAID_IN_FULL_LOCKOUT_TICKS = 160;

   private RevchiSkillRules() {
   }

   public static boolean active(@Nullable SkillBuild build, String nodeId) {
      return build != null && !build.isEmpty() && "revchi".equals(build.book()) && build.active(nodeId);
   }

   public static double param(@Nullable SkillBuild build, String nodeId, String hook, String key, double fallback) {
      if (!active(build, nodeId)) {
         return 0.0;
      } else {
         return build.has(hook) ? build.param(hook, key) : fallback;
      }
   }

   public static int wholeParam(@Nullable SkillBuild build, String nodeId, String hook, String key, int fallback) {
      if (!active(build, nodeId)) {
         return 0;
      } else {
         return build.has(hook) ? (int)Math.round(build.param(hook, key)) : fallback;
      }
   }

   public static double openingWalkFactor(@Nullable SkillBuild build, String moveId, double age, String tier, double baseFactor) {
      if ("revchi_pitless_viper".equals(moveId) && "walk".equals(tier) && active(build, "hollow_rattle")) {
         int start = wholeParam(build, "hollow_rattle", "revchi_hollow_rattle", "start_tick", 0);
         int end = wholeParam(build, "hollow_rattle", "revchi_hollow_rattle", "end_tick_exclusive", 22);
         return age >= start && age < end ? param(build, "hollow_rattle", "revchi_hollow_rattle", "walk_pct", 100.0) / 100.0 : baseFactor;
      } else {
         return baseFactor;
      }
   }

   public static double reach(@Nullable SkillBuild build, String moveId, double baseReach) {
      return "revchi_iron_chain_binding".equals(moveId)
         ? baseReach + param(build, "long_shackle", "revchi_long_shackle", "extra_range_blocks", 2.0)
         : baseReach;
   }

   public static int bindingReadBonusTicks(@Nullable SkillBuild build, boolean boss, boolean refusesBind) {
      return !boss && !refusesBind && active(build, "appraisers_eye")
         ? wholeParam(build, "appraisers_eye", "revchi_appraisers_eye", "extra_read_ticks", 40)
         : 0;
   }

   public static int viperReadBonusTicks(@Nullable SkillBuild build, boolean guarded, int existingRend) {
      return !guarded && existingRend > 0 && active(build, "barbed_ledger")
         ? wholeParam(build, "barbed_ledger", "revchi_barbed_ledger", "read_bonus_ticks", 32)
         : 0;
   }

   @Nullable
   public static RevchiSkillRules.ReadExtendCue readExtensionCue(int baseTicks, int totalTicks, long age) {
      return totalTicks > baseTicks && age >= 0L && age < 4L
         ? new RevchiSkillRules.ReadExtendCue(1.0 - age / 4.0, (double)(totalTicks - baseTicks) / totalTicks)
         : null;
   }

   public static int spentRendHudAge(long lastAccountTick, long now) {
      long age = now - lastAccountTick;
      return age >= 0L && age < 7L ? (int)age : -1;
   }

   @Nullable
   public static RevchiSkillRules.RelayPlan scheduleRelay(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      String casterId,
      long castId,
      String primaryId,
      double[] primaryPos,
      double primaryGroundY,
      List<RevchiSkillRules.RelayCandidate> candidates
   ) {
      if (active(build, "second_link") && memory.ready("revchi_second_link", now)) {
         double baseReach = param(build, "second_link", "revchi_second_link", "search_blocks", 2.25);
         double reach = active(build, "pay_out") ? param(build, "pay_out", "revchi_pay_out", "search_blocks", 2.8) : baseReach;
         RevchiSkillRules.RelayCandidate nearest = null;
         double bestDist = Double.POSITIVE_INFINITY;

         for (RevchiSkillRules.RelayCandidate c : candidates) {
            if (eligibleRelay(primaryId, c)) {
               double d = dist3(primaryPos, c.pos());
               if (!(d > reach + 1.0E-8)
                  && (nearest == null || d < bestDist - 1.0E-12 || Math.abs(d - bestDist) <= 1.0E-12 && c.id().compareTo(nearest.id()) < 0)) {
                  nearest = c;
                  bestDist = d;
               }
            }
         }

         if (nearest == null) {
            return null;
         } else {
            int delay = wholeParam(build, "second_link", "revchi_second_link", "delay_ticks", 14);
            int baseRoot = wholeParam(build, "second_link", "revchi_second_link", "root_ticks", 16);
            double hitRadius = param(build, "second_link", "revchi_second_link", "hit_radius_blocks", 0.55);
            double height = param(build, "second_link", "revchi_second_link", "height_blocks", 2.0);
            double breakHp = param(build, "second_link", "revchi_second_link", "break_hp", 1.0);
            int lockout = wholeParam(build, "second_link", "revchi_second_link", "lockout_ticks", 200);
            int rootTicks = active(build, "long_chain") ? wholeParam(build, "long_chain", "revchi_long_chain", "root_ticks", 22) : baseRoot;
            int primaryCost = active(build, "long_chain") ? wholeParam(build, "long_chain", "revchi_long_chain", "primary_root_cost_ticks", 14) : 0;
            memory.setReadyAt("revchi_second_link", now + lockout);
            double[] origin = new double[]{primaryPos[0], primaryGroundY, primaryPos[2]};
            double[] ring = new double[]{nearest.pos()[0], nearest.groundY(), nearest.pos()[2]};
            return new RevchiSkillRules.RelayPlan(
               casterId, castId, primaryId, nearest.id(), origin, ring, reach, hitRadius, height, breakHp, now, now + delay, rootTicks, primaryCost
            );
         }
      } else {
         return null;
      }
   }

   public static boolean eligibleRelay(String primaryId, RevchiSkillRules.RelayCandidate c) {
      return c != null
         && !Objects.equals(primaryId, c.id())
         && c.hostile()
         && c.visibleFromPrimary()
         && !c.boss()
         && !c.armoured()
         && !c.bindImmune()
         && !c.alreadyBound();
   }

   public static RevchiSkillRules.RelayResolution resolveRelay(
      RevchiSkillRules.RelayPlan relay, boolean primaryHeld, @Nullable RevchiSkillRules.RelayCandidate targetNow
   ) {
      if (!primaryHeld) {
         return new RevchiSkillRules.RelayResolution(false, "stakes_lost");
      } else if (targetNow != null && eligibleRelay(relay.primaryId(), targetNow)) {
         double flatDist = flat(targetNow.pos(), relay.ringGround());
         double feetAboveRing = targetNow.pos()[1] - relay.ringGround()[1];
         return !(flatDist > relay.radius() + 1.0E-8) && !(feetAboveRing < -1.0E-8) && !(feetAboveRing > relay.height() + 1.0E-8)
            ? new RevchiSkillRules.RelayResolution(true, "caught")
            : new RevchiSkillRules.RelayResolution(false, "miss");
      } else {
         return new RevchiSkillRules.RelayResolution(false, "miss");
      }
   }

   public static String relayBreakClip(long releasedAt, long impactAt) {
      long age = releasedAt - impactAt;
      return age >= 0L && age < 5L ? "break_" + age : "break";
   }

   private static double applyRefund(@Nullable RevchiSkillRules.ManaReceipt receipt, double amount, double currentMana, double maxMana) {
      if (receipt != null && !(receipt.remaining <= 0.0)) {
         double credited = Math.min(amount, Math.min(receipt.remaining, Math.max(0.0, maxMana - currentMana)));
         if (credited <= 1.0E-8) {
            return 0.0;
         } else {
            receipt.remaining -= credited;
            return credited;
         }
      } else {
         return 0.0;
      }
   }

   public static RevchiSkillRules.RefundResult onRelayCatch(
      @Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now, long castId, long elapsedTicks, double currentMana, double maxMana
   ) {
      if (active(build, "spare_loop") && memory.ready("revchi_spare_loop", now)) {
         int window = wholeParam(build, "spare_loop", "revchi_spare_loop", "window_ticks", 20);
         if (elapsedTicks <= window && memory.lastBinding != null && memory.lastBinding.castId == castId) {
            double amount = param(build, "spare_loop", "revchi_spare_loop", "refund_mana", 3.0);
            double credited = applyRefund(memory.lastBinding, amount, currentMana, maxMana);
            if (credited <= 0.0) {
               return RevchiSkillRules.RefundResult.NONE;
            } else {
               int lockout = wholeParam(build, "spare_loop", "revchi_spare_loop", "lockout_ticks", 200);
               memory.setReadyAt("revchi_spare_loop", now + lockout);
               return new RevchiSkillRules.RefundResult(credited, "spare_loop_refund", "spare_loop");
            }
         } else {
            return RevchiSkillRules.RefundResult.NONE;
         }
      } else {
         return RevchiSkillRules.RefundResult.NONE;
      }
   }

   public static boolean isEarlyRelayEscape(String reason) {
      return "struggle".equals(reason) || "broken".equals(reason) || "anti_magic".equals(reason);
   }

   public static boolean onRelayEnd(@Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now, String targetId, String reason) {
      if (active(build, "taut_wire") && isEarlyRelayEscape(reason) && memory.ready("revchi_taut_wire", now)) {
         int window = wholeParam(build, "taut_wire", "revchi_taut_wire", "window_ticks", 20);
         double reduction = param(build, "taut_wire", "revchi_taut_wire", "damage_reduction_hp", 1.5);
         int lockout = wholeParam(build, "taut_wire", "revchi_taut_wire", "lockout_ticks", 180);
         memory.tautWire = new RevchiSkillRules.TautWireBuff(targetId, now + window, reduction);
         memory.setReadyAt("revchi_taut_wire", now + lockout);
         return true;
      } else {
         return false;
      }
   }

   public static double onDirectHitTaken(
      @Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now, @Nullable String attackerId, double damage, boolean periodic
   ) {
      if (active(build, "taut_wire") && !periodic && !(damage <= 0.0) && attackerId != null) {
         RevchiSkillRules.TautWireBuff wire = memory.tautWire;
         if (wire != null && wire.activeFor(attackerId, now)) {
            double reduction = Math.min(wire.reductionHp(), damage);
            memory.tautWire = null;
            return reduction;
         } else {
            return 0.0;
         }
      } else {
         return 0.0;
      }
   }

   public static double beforeMeleeHit(@Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now, boolean ownsRead, boolean guarded) {
      return active(build, "iron_knuckle") && ownsRead && !guarded && memory.ready("revchi_iron_knuckle", now)
         ? param(build, "iron_knuckle", "revchi_iron_knuckle", "bonus_hp", 1.0)
         : 0.0;
   }

   public static RevchiSkillRules.MeleeLandedResult onMeleeHitLanded(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      boolean ownsRead,
      boolean guarded,
      boolean finisher,
      double bonusHpApplied,
      double currentMana,
      double maxMana
   ) {
      boolean knuckle = false;
      if (active(build, "iron_knuckle") && ownsRead && !guarded && bonusHpApplied > 0.0) {
         int lockout = wholeParam(build, "iron_knuckle", "revchi_iron_knuckle", "lockout_ticks", 180);
         memory.setReadyAt("revchi_iron_knuckle", now + lockout);
         knuckle = true;
      }

      RevchiSkillRules.RefundResult refund = RevchiSkillRules.RefundResult.NONE;
      if (active(build, "close_accounts") && ownsRead && !guarded && finisher && memory.ready("revchi_close_accounts", now)) {
         double amount = param(build, "close_accounts", "revchi_close_accounts", "refund_mana", 2.0);
         double credited = applyRefund(memory.lastBinding, amount, currentMana, maxMana);
         if (credited > 0.0) {
            int lockout = wholeParam(build, "close_accounts", "revchi_close_accounts", "lockout_ticks", 180);
            memory.setReadyAt("revchi_close_accounts", now + lockout);
            refund = new RevchiSkillRules.RefundResult(credited, "close_accounts_refund", "close_accounts");
         }
      }

      return new RevchiSkillRules.MeleeLandedResult(knuckle, refund);
   }

   public static double collectingInterestDrain(@Nullable SkillBuild build, boolean marked, double targetMana, double targetMaxMana, double drainedThisRead) {
      if (active(build, "collecting_interest") && marked && !(targetMaxMana <= 0.0) && !(targetMana <= 1.0E-8)) {
         double drain = param(build, "collecting_interest", "revchi_collecting_interest", "drain_mana", 3.0);
         double cap = param(build, "collecting_interest", "revchi_collecting_interest", "cap_per_read", 12.0);
         double drained = Math.min(targetMana, Math.min(drain, Math.max(0.0, cap - drainedThisRead)));
         return drained <= 1.0E-8 ? 0.0 : drained;
      } else {
         return 0.0;
      }
   }

   public static double paidInFullBonus(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      boolean marked,
      boolean finisher,
      double targetMana,
      double targetMaxMana,
      boolean targetExhausted
   ) {
      if (active(build, "paid_in_full") && marked && finisher && memory.ready("revchi_paid_in_full", now)) {
         double pct = param(build, "paid_in_full", "revchi_paid_in_full", "mana_threshold_pct", 40.0);
         boolean lowMana = targetMaxMana > 0.0 && targetMana / targetMaxMana <= pct / 100.0 + 1.0E-8;
         return !lowMana && !targetExhausted ? 0.0 : param(build, "paid_in_full", "revchi_paid_in_full", "bonus_hp", 3.0);
      } else {
         return 0.0;
      }
   }

   public static int onPaidInFullLanded(@Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now) {
      int lockout = wholeParam(build, "paid_in_full", "revchi_paid_in_full", "lockout_ticks", 160);
      memory.setReadyAt("revchi_paid_in_full", now + lockout);
      return lockout;
   }

   public static double measuredCutsBonus(@Nullable SkillBuild build, boolean marked) {
      return marked ? param(build, "measured_cuts", "revchi_measured_cuts", "bonus_hp_per_rake", 1.0) : 0.0;
   }

   public static long festeringRendUntil(@Nullable SkillBuild build, boolean guarded, boolean ownRend, int stacks, long rendUntil) {
      return !guarded && ownRend && stacks > 0 && active(build, "festering_rend")
         ? rendUntil + wholeParam(build, "festering_rend", "revchi_festering_rend", "extra_ticks", 40)
         : rendUntil;
   }

   public static RevchiSkillRules.ViperBeforeResult beforeViperConvergence(
      @Nullable SkillBuild build, RevchiSkillRules.Memory memory, long now, boolean guarded, int existingRend, boolean sneakAtCommit, boolean sealedExecution
   ) {
      if (!guarded && memory.ready("revchi_debt", now)) {
         boolean spend = sneakAtCommit && active(build, "last_account");
         if (spend) {
            int minRend = wholeParam(build, "last_account", "revchi_last_account", "minimum_rend", 2);
            if (existingRend < minRend) {
               return RevchiSkillRules.ViperBeforeResult.NONE;
            } else {
               double bonus = param(build, "last_account", "revchi_last_account", "bonus_hp", 3.9);
               if (sealedExecution) {
                  bonus += param(build, "last_account", "revchi_last_account", "sealed_bonus_hp", 3.0);
               }

               return new RevchiSkillRules.ViperBeforeResult(bonus, true);
            }
         } else {
            if (active(build, "vipers_due")) {
               int minRend = wholeParam(build, "vipers_due", "revchi_vipers_due", "minimum_rend", 2);
               if (existingRend >= minRend) {
                  double bonus = param(build, "vipers_due", "revchi_vipers_due", "damage_hp", 1.5);
                  return new RevchiSkillRules.ViperBeforeResult(bonus, false);
               }
            }

            return RevchiSkillRules.ViperBeforeResult.NONE;
         }
      } else {
         return RevchiSkillRules.ViperBeforeResult.NONE;
      }
   }

   public static RevchiSkillRules.ViperLandedResult onViperConvergenceLanded(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      RevchiSkillRules.ViperBeforeResult before,
      boolean alreadyRead,
      boolean allRakesMissed,
      @Nullable RevchiSkillRules.ManaReceipt viperReceipt,
      double currentMana,
      double maxMana
   ) {
      String debtCue = null;
      int rendToSpend = 0;
      if (before.bonusHp() > 0.0) {
         if (before.spendDebt() && active(build, "last_account")) {
            int lockout = wholeParam(build, "last_account", "revchi_last_account", "lockout_ticks", 180);
            memory.setReadyAt("revchi_debt", now + lockout);
            rendToSpend = wholeParam(build, "last_account", "revchi_last_account", "spend_rend", 2);
            debtCue = "last_account";
         } else if (!before.spendDebt() && active(build, "vipers_due")) {
            int lockout = wholeParam(build, "vipers_due", "revchi_vipers_due", "lockout_ticks", 180);
            memory.setReadyAt("revchi_debt", now + lockout);
            debtCue = "vipers_due";
         }
      }

      RevchiSkillRules.RefundResult salvage = RevchiSkillRules.RefundResult.NONE;
      if (active(build, "careful_measure") && alreadyRead && allRakesMissed && memory.ready("revchi_careful_measure", now)) {
         double amount = param(build, "careful_measure", "revchi_careful_measure", "refund_mana", 3.0);
         double credited = applyRefund(viperReceipt, amount, currentMana, maxMana);
         if (credited > 0.0) {
            int lockout = wholeParam(build, "careful_measure", "revchi_careful_measure", "lockout_ticks", 240);
            memory.setReadyAt("revchi_careful_measure", now + lockout);
            salvage = new RevchiSkillRules.RefundResult(credited, "careful_measure_refund", "careful_measure");
         }
      }

      return new RevchiSkillRules.ViperLandedResult(debtCue, rendToSpend, salvage);
   }

   public static long recoiledReadyAt(@Nullable SkillBuild build, long now, long readyAt) {
      if (active(build, "recoiling_chains") && readyAt > now) {
         int cut = wholeParam(build, "recoiling_chains", "revchi_recoiling_chains", "cooldown_cut_ticks", 60);
         return Math.max(now, readyAt - cut);
      } else {
         return readyAt;
      }
   }

   public static double ransomRange(@Nullable SkillBuild build) {
      return param(build, "loose_end", "revchi_loose_end", "range_blocks", 16.0);
   }

   public static String ransomRefusal(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      boolean casterAlive,
      boolean casterBound,
      boolean casterStunned,
      boolean casterManaSealed,
      boolean casterBusyOtherThanBinding,
      boolean casterExhausted,
      boolean targetValidOwnedPrimary
   ) {
      if (!casterAlive) {
         return "dead";
      } else if (!active(build, "loose_end")) {
         return "unknown";
      } else if (casterBound) {
         return "bound";
      } else if (casterStunned) {
         return "stunned";
      } else if (casterManaSealed) {
         return "mana_sealed";
      } else if (memory.releaseBusyAt(now) || casterBusyOtherThanBinding) {
         return "busy";
      } else if (now < memory.releaseReadyAt) {
         return "cooldown";
      } else if (casterExhausted) {
         return "exhausted";
      } else {
         return !targetValidOwnedPrimary ? "no_visible_owned_stakes" : "";
      }
   }

   public static boolean validRansomTarget(
      @Nullable SkillBuild build,
      double[] casterPos,
      boolean targetAlive,
      boolean targetVisible,
      boolean targetHostile,
      boolean targetChainBound,
      boolean targetRelayBind,
      boolean boundByCaster,
      long targetBindCastId,
      long expectedCastId,
      double[] targetPos
   ) {
      return active(build, "loose_end")
            && targetAlive
            && targetVisible
            && targetHostile
            && targetChainBound
            && !targetRelayBind
            && boundByCaster
            && targetBindCastId == expectedCastId
         ? dist3(casterPos, targetPos) <= ransomRange(build) + 1.0E-8
         : false;
   }

   public static RevchiSkillRules.ReleaseCast startRansom(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      String casterId,
      String targetId,
      long bindingCastId,
      long actionCastId,
      double[] targetPos
   ) {
      int commit = wholeParam(build, "loose_end", "revchi_loose_end", "commit_tick", 6);
      int recovery = wholeParam(build, "loose_end", "revchi_loose_end", "recovery_tick", 18);
      RevchiSkillRules.ReleaseCast cast = new RevchiSkillRules.ReleaseCast(
         casterId, targetId, bindingCastId, actionCastId, targetPos, now, now + commit, now + recovery
      );
      memory.releaseCast = cast;
      return cast;
   }

   public static RevchiSkillRules.ReleaseStepResult advanceRansom(
      @Nullable SkillBuild build,
      RevchiSkillRules.Memory memory,
      long now,
      double[] casterPos,
      boolean casterIncapacitated,
      boolean targetStillPrimaryBound,
      boolean targetValidAtCommit,
      double[] targetPos,
      double currentMana,
      double maxMana
   ) {
      RevchiSkillRules.ReleaseCast release = memory.releaseCast;
      if (release == null) {
         return RevchiSkillRules.ReleaseStepResult.NONE;
      } else if (release.committed) {
         if (now >= release.recoverAt) {
            memory.releaseCast = null;
            return new RevchiSkillRules.ReleaseStepResult(RevchiSkillRules.ReleaseStepKind.RECOVERED, null, release, RevchiSkillRules.RefundResult.NONE);
         } else {
            return RevchiSkillRules.ReleaseStepResult.NONE;
         }
      } else if (!targetStillPrimaryBound || casterIncapacitated) {
         memory.releaseCast = null;
         return new RevchiSkillRules.ReleaseStepResult(RevchiSkillRules.ReleaseStepKind.CANCELLED, "interrupted", release, RevchiSkillRules.RefundResult.NONE);
      } else if (now < release.commitAt) {
         return RevchiSkillRules.ReleaseStepResult.NONE;
      } else if (!targetValidAtCommit) {
         memory.releaseCast = null;
         return new RevchiSkillRules.ReleaseStepResult(RevchiSkillRules.ReleaseStepKind.CANCELLED, "lost_target", release, RevchiSkillRules.RefundResult.NONE);
      } else {
         release.committed = true;
         release.pos = (double[])targetPos.clone();
         release.casterPos = (double[])casterPos.clone();
         int cooldown = wholeParam(build, "loose_end", "revchi_loose_end", "cooldown_ticks", 200);
         memory.releaseReadyAt = now + cooldown;
         RevchiSkillRules.RefundResult refund = RevchiSkillRules.RefundResult.NONE;
         if (memory.lastBinding != null && memory.lastBinding.castId == release.bindingCastId) {
            double amount = param(build, "loose_end", "revchi_loose_end", "mana_refund", 4.0);
            double credited = applyRefund(memory.lastBinding, amount, currentMana, maxMana);
            if (credited > 0.0) {
               refund = new RevchiSkillRules.RefundResult(credited, "loose_end_refund", "loose_end");
            }
         }

         return new RevchiSkillRules.ReleaseStepResult(RevchiSkillRules.ReleaseStepKind.COMMITTED, "loose_end", release, refund);
      }
   }

   @Nullable
   public static RevchiSkillRules.PartingCut partingCut(@Nullable SkillBuild build) {
      return !active(build, "parting_cut")
         ? null
         : new RevchiSkillRules.PartingCut(
            param(build, "parting_cut", "revchi_parting_cut", "damage_hp", 3.0), wholeParam(build, "parting_cut", "revchi_parting_cut", "rend_stacks", 1)
         );
   }

   public static List<RevchiSkillRules.SkillSoundCue> audioCuesForEvent(
      String eventType,
      @Nullable String reason,
      @Nullable String refundNode,
      double refundAmount,
      @Nullable double[] origin,
      @Nullable double[] targetPos,
      @Nullable double[] casterPos
   ) {
      return switch (eventType) {
         case "relayWarn" -> List.of(new RevchiSkillRules.SkillSoundCue("relay_depart", origin, 0.69F, 0.16, 0, false));
         case "relayCatch" -> List.of(new RevchiSkillRules.SkillSoundCue("cuff_seat", targetPos, 0.66F, 0.54, 0, false));
         case "relayEnd" -> isEarlyRelayEscape(reason == null ? "" : reason)
            ? List.of(new RevchiSkillRules.SkillSoundCue("link_snap", targetPos, 0.49F, 0.54, 0, false))
            : List.of();
         case "looseEndCommit" -> List.of(
            new RevchiSkillRules.SkillSoundCue("loose_tail", casterPos, 0.68F, 1.25, 0, false),
            new RevchiSkillRules.SkillSoundCue("wrist_drop", targetPos, 0.68F, 0.35, 2, false)
         );
         case "lastAccount" -> List.of(new RevchiSkillRules.SkillSoundCue("rend_tear", targetPos, 0.81F, 1.6, 0, false));
         case "vipersDue" -> List.of(new RevchiSkillRules.SkillSoundCue("viper_bite", targetPos, 0.74F, 1.35, 0, false));
         case "ironKnuckle" -> List.of(new RevchiSkillRules.SkillSoundCue("iron_knock", targetPos, 0.83F, 1.2, 0, false));
         case "festeringRend" -> List.of(new RevchiSkillRules.SkillSoundCue("rev_u_viper_final_clink", targetPos, 0.7F, 1.3, 0, false));
         case "collectingInterest" -> List.of(new RevchiSkillRules.SkillSoundCue("rev_u_bind_seal_pulse", targetPos, 0.62F, 1.2, 0, false));
         case "partingCut" -> List.of(new RevchiSkillRules.SkillSoundCue("rev_u_bind_slack_slide", targetPos, 0.7F, 1.1, 0, false));
         case "paidInFull" -> List.of(new RevchiSkillRules.SkillSoundCue("rev_u_viper_converge_hit", targetPos, 0.78F, 1.2, 0, false));
         case "tautWire" -> List.of(new RevchiSkillRules.SkillSoundCue("wire_twang", casterPos, 0.73F, 0.9, 0, false));
         case "manaRefund" -> refundAmount > 0.0 && refundNode != null && REFUND_NODES.contains(refundNode)
            ? List.of(new RevchiSkillRules.SkillSoundCue("refund_clink", casterPos, 0.67F, 1.05, 1, false))
            : List.of();
         default -> List.of();
      };
   }

   public static boolean isBindingEndingSound(String soundKey) {
      if (soundKey == null) {
         return false;
      } else {
         int slash = soundKey.lastIndexOf(47);
         String stem = slash >= 0 ? soundKey.substring(slash + 1) : soundKey;
         return BINDING_ENDING_SOUNDS.contains(stem);
      }
   }

   public static boolean shouldPlayPrimaryEndingAudio(boolean primaryBind, @Nullable String reason) {
      return primaryBind && !"loose_end".equals(reason);
   }

   public static double flat(double[] a, double[] b) {
      return Math.hypot(a[0] - b[0], a[2] - b[2]);
   }

   public static double dist3(double[] a, double[] b) {
      return Math.hypot(Math.hypot(a[0] - b[0], a[1] - b[1]), a[2] - b[2]);
   }

   public static final class ManaReceipt {
      public final long castId;
      public double remaining;

      public ManaReceipt(long castId, double paidMana) {
         this.castId = castId;
         this.remaining = Math.max(0.0, paidMana);
      }
   }

   public record MeleeLandedResult(boolean ironKnuckleTriggered, RevchiSkillRules.RefundResult closeAccountsRefund) {
   }

   public static final class Memory {
      private final Map<String, Long> readyAt = new HashMap<>();
      @Nullable
      public RevchiSkillRules.TautWireBuff tautWire;
      @Nullable
      public RevchiSkillRules.ManaReceipt lastBinding;
      @Nullable
      public RevchiSkillRules.ReleaseCast releaseCast;
      public long releaseReadyAt = -1000000000L;

      public void clear() {
         this.readyAt.clear();
         this.tautWire = null;
         this.lastBinding = null;
         this.releaseCast = null;
         this.releaseReadyAt = -1000000000L;
      }

      public boolean ready(String key, long tick) {
         return tick >= this.readyAt.getOrDefault(key, -1000000000L);
      }

      public long readyAt(String key) {
         return this.readyAt.getOrDefault(key, -1000000000L);
      }

      public void setReadyAt(String key, long tick) {
         this.readyAt.put(key, tick);
      }

      public void syncReadyAt(String key, long tick) {
         if (tick > this.readyAt.getOrDefault(key, -1000000000L)) {
            this.readyAt.put(key, tick);
         }
      }

      public void syncReleaseReadyAt(long tick) {
         if (tick > this.releaseReadyAt) {
            this.releaseReadyAt = tick;
         }
      }

      public boolean releaseBusyAt(long tick) {
         return this.releaseCast != null && tick < this.releaseCast.recoverAt;
      }
   }

   public record PartingCut(double damageHp, int rendStacks) {
   }

   public record ReadExtendCue(double k, double gain) {
   }

   public record RefundResult(double credited, @Nullable String cueKind, @Nullable String nodeId) {
      public static final RevchiSkillRules.RefundResult NONE = new RevchiSkillRules.RefundResult(0.0, null, null);
   }

   public record RelayCandidate(
      String id,
      double[] pos,
      double groundY,
      boolean hostile,
      boolean visibleFromPrimary,
      boolean boss,
      boolean armoured,
      boolean bindImmune,
      boolean alreadyBound
   ) {
   }

   public record RelayPlan(
      String casterId,
      long castId,
      String primaryId,
      String targetId,
      double[] originGround,
      double[] ringGround,
      double searchBlocks,
      double radius,
      double height,
      double breakHp,
      long start,
      long impactAt,
      int rootTicks,
      int primaryRootCostTicks
   ) {
      public long until() {
         return this.impactAt + this.rootTicks;
      }
   }

   public record RelayResolution(boolean caught, String reason) {
   }

   public static final class ReleaseCast {
      public final String casterId;
      public final String targetId;
      public final long bindingCastId;
      public final long actionCastId;
      public final long start;
      public final long commitAt;
      public final long recoverAt;
      public double[] pos;
      @Nullable
      public double[] casterPos;
      public boolean committed;

      public ReleaseCast(String casterId, String targetId, long bindingCastId, long actionCastId, double[] targetPos, long start, long commitAt, long recoverAt) {
         this.casterId = casterId;
         this.targetId = targetId;
         this.bindingCastId = bindingCastId;
         this.actionCastId = actionCastId;
         this.pos = (double[])targetPos.clone();
         this.start = start;
         this.commitAt = commitAt;
         this.recoverAt = recoverAt;
      }
   }

   public static enum ReleaseStepKind {
      NONE,
      CANCELLED,
      COMMITTED,
      RECOVERED;
   }

   public record ReleaseStepResult(
      RevchiSkillRules.ReleaseStepKind kind, @Nullable String reason, @Nullable RevchiSkillRules.ReleaseCast cast, RevchiSkillRules.RefundResult manaRefund
   ) {
      public static final RevchiSkillRules.ReleaseStepResult NONE = new RevchiSkillRules.ReleaseStepResult(
         RevchiSkillRules.ReleaseStepKind.NONE, null, null, RevchiSkillRules.RefundResult.NONE
      );
   }

   public record SkillSoundCue(String take, @Nullable double[] pos, float gain, double height, int delayTicks, boolean own) {
   }

   public record TautWireBuff(String targetId, long until, double reductionHp) {
      public boolean activeFor(String attackerId, long tick) {
         return tick < this.until && Objects.equals(this.targetId, attackerId);
      }
   }

   public record ViperBeforeResult(double bonusHp, boolean spendDebt) {
      public static final RevchiSkillRules.ViperBeforeResult NONE = new RevchiSkillRules.ViperBeforeResult(0.0, false);
   }

   public record ViperLandedResult(@Nullable String debtCueKind, int rendToSpend, RevchiSkillRules.RefundResult carefulMeasureRefund) {
   }
}
