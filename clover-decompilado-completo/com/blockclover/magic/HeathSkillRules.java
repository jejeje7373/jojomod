package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class HeathSkillRules {
   public static final String BOOK = "heath";
   public static final String DIAL_MOVE = "heath_rime_dial";
   public static final String HOOK_WHITE_MINUTE = "heath_white_minute";
   public static final String HOOK_BITING_RIME = "heath_biting_rime";
   public static final String HOOK_FIRST_SNOW = "heath_first_snow";
   public static final String HOOK_HEEL_PRINTS = "heath_heel_prints";
   public static final String HOOK_MEASURED_BREATH = "heath_measured_breath";
   public static final String HOOK_CLEAN_BREAK = "heath_clean_break";
   public static final String HOOK_HOUR_HAND = "heath_hour_hand";
   public static final String HOOK_HELD_STAMP = "heath_held_stamp";
   public static final String HOOK_BLUE_NEEDLE = "heath_blue_needle";
   public static final String HOOK_RIME_DIAL = "heath_rime_dial";
   public static final String HOOK_LAST_GRAIN = "heath_last_grain";
   public static final String HOOK_FREEZE_MANTLE = "heath_freeze_mantle";
   public static final String HOOK_MINUTE_GLASS = "heath_minute_glass";
   public static final String HOOK_RIME_BURST = "heath_rime_burst";
   public static final String HOOK_SECOND_HAND = "heath_second_hand";
   public static final String HOOK_COOLED_NERVES = "heath_cooled_nerves";
   public static final String HOOK_BRITTLE_FROST = "heath_brittle_frost";
   public static final String HOOK_TWIN_RIME = "heath_twin_rime";
   public static final String HOOK_COLD_LEDGER = "heath_cold_ledger";
   public static final String HOOK_UNBROKEN_RIME = "heath_unbroken_rime";
   public static final List<String> ALL_HOOKS = List.of(
      "heath_white_minute",
      "heath_biting_rime",
      "heath_first_snow",
      "heath_heel_prints",
      "heath_measured_breath",
      "heath_clean_break",
      "heath_hour_hand",
      "heath_held_stamp",
      "heath_blue_needle",
      "heath_rime_dial",
      "heath_last_grain",
      "heath_freeze_mantle",
      "heath_minute_glass",
      "heath_rime_burst",
      "heath_second_hand",
      "heath_cooled_nerves",
      "heath_brittle_frost",
      "heath_twin_rime",
      "heath_cold_ledger",
      "heath_unbroken_rime"
   );
   public static final long NEVER = -1000000000L;
   public static final double RETREAT_COS = Math.sqrt(0.5);
   public static final double GROUNDED_TOLERANCE = 0.3;
   public static final int HEEL_FX_INTERVAL = 8;
   public static final int HELD_STAMP_FX_INTERVAL = 6;
   public static final double BURST_HEIGHT_BLOCKS = 2.0;
   public static final int MAX_TRACKED_TARGETS = 64;
   private static final double EPS = 1.0E-8;
   private static final HeathSkillRules.TreeData TREE = HeathSkillRules.TreeData.load();

   private HeathSkillRules() {
   }

   public static List<String> namedBuildOrder(String name) {
      return TREE.builds.getOrDefault(name, List.of());
   }

   public static boolean has(@Nullable SkillBuild build, String hook) {
      if (build == null || build.isEmpty()) {
         return false;
      } else {
         return !build.book().isEmpty() && !"heath".equals(build.book()) ? false : build.has(hook) || TREE.has(build, hook);
      }
   }

   public static double param(@Nullable SkillBuild build, String hook, String key) {
      if (!has(build, hook)) {
         return 0.0;
      } else {
         return build.has(hook) ? build.param(hook, key) : TREE.param(build, hook, key);
      }
   }

   private static int intParam(@Nullable SkillBuild build, String hook, String key) {
      return (int)Math.round(param(build, hook, key));
   }

   public static HeathSkillRules.DialSpec defaultDialSpec() {
      return new HeathSkillRules.DialSpec(
         (int)Math.round(TREE.rawParam("heath_rime_dial", "mana")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "cooldown_ticks")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "commit_tick")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "recovery_tick")),
         TREE.rawParam("heath_rime_dial", "target_range_blocks"),
         TREE.rawParam("heath_rime_dial", "radius_blocks"),
         TREE.rawParam("heath_rime_dial", "height_blocks"),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "arm_ticks")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "expires_ticks")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "coat_ticks")),
         TREE.rawParam("heath_rime_dial", "coat_absorb_hp"),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "attacker_frost")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "attacker_frost_lockout_ticks")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "claims")),
         (int)Math.round(TREE.rawParam("heath_rime_dial", "cooldown_on_interrupt_ticks"))
      );
   }

   @Nullable
   public static HeathSkillRules.DialSpec dialSpec(@Nullable SkillBuild build) {
      return !has(build, "heath_rime_dial")
         ? null
         : new HeathSkillRules.DialSpec(
            intParam(build, "heath_rime_dial", "mana"),
            intParam(build, "heath_rime_dial", "cooldown_ticks"),
            intParam(build, "heath_rime_dial", "commit_tick"),
            intParam(build, "heath_rime_dial", "recovery_tick"),
            param(build, "heath_rime_dial", "target_range_blocks"),
            param(build, "heath_rime_dial", "radius_blocks"),
            param(build, "heath_rime_dial", "height_blocks"),
            intParam(build, "heath_rime_dial", "arm_ticks"),
            intParam(build, "heath_rime_dial", "expires_ticks"),
            intParam(build, "heath_rime_dial", "coat_ticks"),
            param(build, "heath_rime_dial", "coat_absorb_hp"),
            intParam(build, "heath_rime_dial", "attacker_frost"),
            intParam(build, "heath_rime_dial", "attacker_frost_lockout_ticks"),
            has(build, "heath_twin_rime") ? intParam(build, "heath_twin_rime", "claims") : intParam(build, "heath_rime_dial", "claims"),
            intParam(build, "heath_rime_dial", "cooldown_on_interrupt_ticks")
         );
   }

   @Nullable
   public static HeathSkillRules.CoatSpec dialCoat(@Nullable SkillBuild build) {
      HeathSkillRules.DialSpec dial = dialSpec(build);
      return dial == null
         ? null
         : new HeathSkillRules.CoatSpec(dial.coatAbsorbHp(), dial.coatTicks(), dial.attackerFrost(), dial.attackerFrostLockoutTicks(), "rime_dial");
   }

   @Nullable
   public static HeathSkillRules.CoatSpec mantleCoat(@Nullable SkillBuild build, int attackerFrost, int frostLockoutTicks) {
      return !has(build, "heath_freeze_mantle")
         ? null
         : new HeathSkillRules.CoatSpec(
            param(build, "heath_freeze_mantle", "coat_absorb_hp"),
            intParam(build, "heath_freeze_mantle", "coat_ticks"),
            attackerFrost,
            frostLockoutTicks,
            "freeze_mantle"
         );
   }

   @Nullable
   public static HeathSkillRules.BurstSpec burstSpec(@Nullable SkillBuild build) {
      return !has(build, "heath_rime_burst")
         ? null
         : new HeathSkillRules.BurstSpec(
            param(build, "heath_rime_burst", "radius_blocks"),
            intParam(build, "heath_rime_burst", "warning_ticks"),
            intParam(build, "heath_rime_burst", "frost")
         );
   }

   @Nullable
   public static HeathSkillRules.UnbrokenSpec unbrokenSpec(@Nullable SkillBuild build) {
      return !has(build, "heath_unbroken_rime")
         ? null
         : new HeathSkillRules.UnbrokenSpec(
            param(build, "heath_unbroken_rime", "absorb_per_hit_hp"), intParam(build, "heath_unbroken_rime", "attacker_frost_lockout_ticks")
         );
   }

   public static double heldStampFactor(@Nullable SkillBuild build, String moveId, int age, double baseFactor) {
      if ("heath_ground_freeze".equals(moveId) && has(build, "heath_held_stamp")) {
         int from = intParam(build, "heath_held_stamp", "from_tick");
         int toExcl = intParam(build, "heath_held_stamp", "to_tick_exclusive");
         return age >= from && age < toExcl ? param(build, "heath_held_stamp", "walk_pct") / 100.0 : baseFactor;
      } else {
         return baseFactor;
      }
   }

   public static HeathSkillRules.FangHitOutcome evaluateFangHit(
      @Nullable SkillBuild build,
      long now,
      double paidMana,
      String targetId,
      double targetHealthAfterBaseHit,
      boolean guarded,
      int preStacks,
      long preRemaining,
      HeathSkillRules.FighterState casterState,
      HeathSkillRules.CastState castState,
      HeathSkillRules.Lockouts lockouts
   ) {
      if (build != null && !build.isEmpty()) {
         List<HeathSkillRules.Proc> procs = new ArrayList<>();
         double manaRefund = 0.0;
         String manaRefundHook = null;
         int extraStacks = 0;
         int bonusTicks = 0;
         double directDamage = 0.0;
         HeathSkillRules.ColdLedgerSpec coldLedger = null;
         if (has(build, "heath_biting_rime") && lockouts.ready("heath_biting_rime", now)) {
            casterState.bitingRime = new HeathSkillRules.BitingRime(
               now + intParam(build, "heath_biting_rime", "window_ticks"),
               intParam(build, "heath_biting_rime", "attacker_frost"),
               intParam(build, "heath_biting_rime", "lockout_ticks")
            );
         }

         if (has(build, "heath_heel_prints")) {
            int win = intParam(build, "heath_heel_prints", "window_ticks");
            double pct = param(build, "heath_heel_prints", "backward_speed_pct");
            casterState.heelPrints = new HeathSkillRules.HeelPrints(targetId, now + win, pct);
         }

         if (has(build, "heath_measured_breath")
            && preStacks >= intParam(build, "heath_measured_breath", "threshold_stacks")
            && !castState.manaRefunded
            && lockouts.ready("heath_measured_breath", now)
            && paidMana > 0.0) {
            double refund = Math.min(param(build, "heath_measured_breath", "refund_mana"), paidMana);
            castState.manaRefunded = true;
            lockouts.start("heath_measured_breath", now, intParam(build, "heath_measured_breath", "lockout_ticks"));
            manaRefund = refund;
            manaRefundHook = "heath_measured_breath";
            procs.add(new HeathSkillRules.Proc("heath_measured_breath", "mana_wisp", refund, 0, 0));
         }

         if (has(build, "heath_second_hand") && !castState.manaRefunded && lockouts.ready("heath_second_hand", now) && paidMana > 0.0) {
            long lastFreeze = casterState.freezeHits.getOrDefault(targetId, -1000000000L);
            if (now - lastFreeze <= intParam(build, "heath_second_hand", "window_ticks")) {
               double refund = Math.min(param(build, "heath_second_hand", "refund_mana"), paidMana);
               castState.manaRefunded = true;
               lockouts.start("heath_second_hand", now, intParam(build, "heath_second_hand", "lockout_ticks"));
               manaRefund = refund;
               manaRefundHook = "heath_second_hand";
               procs.add(new HeathSkillRules.Proc("heath_second_hand", "mana_wisp", refund, 0, 0));
            }
         }

         if (guarded) {
            return new HeathSkillRules.FangHitOutcome(manaRefund, manaRefundHook, 0, 0, 0.0, false, null, List.copyOf(procs));
         } else {
            if (has(build, "heath_clean_break") && lockouts.ready("heath_clean_break", now)) {
               casterState.cleanBreak = new HeathSkillRules.CleanBreak(
                  now + intParam(build, "heath_clean_break", "guard_window_ticks"),
                  param(build, "heath_clean_break", "max_absorbed_hp"),
                  intParam(build, "heath_clean_break", "lockout_ticks")
               );
            }

            if (targetHealthAfterBaseHit <= 0.0) {
               return new HeathSkillRules.FangHitOutcome(manaRefund, manaRefundHook, 0, 0, 0.0, false, null, List.copyOf(procs));
            } else {
               if (has(build, "heath_blue_needle")
                  && preStacks >= intParam(build, "heath_blue_needle", "threshold_stacks")
                  && lockouts.ready("heath_blue_needle", now)) {
                  directDamage = Math.min(param(build, "heath_blue_needle", "damage_hp"), targetHealthAfterBaseHit);
                  lockouts.start("heath_blue_needle", now, intParam(build, "heath_blue_needle", "lockout_ticks"));
                  procs.add(new HeathSkillRules.Proc("heath_blue_needle", "blue_needle", directDamage, 0, 0));
                  if (directDamage >= targetHealthAfterBaseHit) {
                     return new HeathSkillRules.FangHitOutcome(manaRefund, manaRefundHook, 0, 0, directDamage, true, null, List.copyOf(procs));
                  }
               }

               if (has(build, "heath_white_minute")) {
                  bonusTicks += intParam(build, "heath_white_minute", "extra_ticks");
               }

               if (has(build, "heath_first_snow")
                  && preStacks == intParam(build, "heath_first_snow", "start_stacks")
                  && lockouts.ready("heath_first_snow", now)) {
                  int stacks = intParam(build, "heath_first_snow", "bonus_stacks");
                  extraStacks += stacks;
                  lockouts.start("heath_first_snow", now, intParam(build, "heath_first_snow", "lockout_ticks"));
                  procs.add(new HeathSkillRules.Proc("heath_first_snow", "frost_pip", 0.0, stacks, 0));
               }

               if (has(build, "heath_last_grain")
                  && !castState.lastGrainUsed
                  && preStacks > 0
                  && preRemaining > 0L
                  && preRemaining <= intParam(build, "heath_last_grain", "threshold_ticks")) {
                  int ticks = intParam(build, "heath_last_grain", "bonus_ticks");
                  bonusTicks += ticks;
                  castState.lastGrainUsed = true;
                  procs.add(new HeathSkillRules.Proc("heath_last_grain", "", 0.0, 0, ticks));
               }

               if (has(build, "heath_minute_glass")
                  && preStacks > 0
                  && preRemaining > 0L
                  && preRemaining <= intParam(build, "heath_minute_glass", "remaining_ticks")
                  && lockouts.ready("heath_minute_glass", now)) {
                  int stacks = intParam(build, "heath_minute_glass", "bonus_stacks");
                  extraStacks += stacks;
                  lockouts.start("heath_minute_glass", now, intParam(build, "heath_minute_glass", "lockout_ticks"));
                  procs.add(new HeathSkillRules.Proc("heath_minute_glass", "frost_pip", 0.0, stacks, 0));
               }

               if (has(build, "heath_cold_ledger")
                  && preStacks >= intParam(build, "heath_cold_ledger", "minimum_stacks")
                  && lockouts.ready("heath_cold_ledger", now)) {
                  coldLedger = new HeathSkillRules.ColdLedgerSpec(
                     intParam(build, "heath_cold_ledger", "minimum_stacks"),
                     intParam(build, "heath_cold_ledger", "consume_stacks"),
                     param(build, "heath_cold_ledger", "damage_hp"),
                     intParam(build, "heath_cold_ledger", "lockout_ticks")
                  );
               }

               return new HeathSkillRules.FangHitOutcome(
                  manaRefund, manaRefundHook, extraStacks, bonusTicks, directDamage, false, coldLedger, List.copyOf(procs)
               );
            }
         }
      } else {
         return HeathSkillRules.FangHitOutcome.NONE;
      }
   }

   public static HeathSkillRules.ColdLedgerOutcome applyColdLedger(
      HeathSkillRules.ColdLedgerSpec spec, long now, int stacksAfterNormalRefresh, double remainingTargetHealth, HeathSkillRules.Lockouts lockouts
   ) {
      int spent = Math.min(Math.max(0, stacksAfterNormalRefresh), spec.consumeStacks());
      int after = Math.max(0, stacksAfterNormalRefresh - spent);
      lockouts.start("heath_cold_ledger", now, spec.lockoutTicks());
      double dealt = Math.min(spec.damageHp(), Math.max(0.0, remainingTargetHealth));
      return new HeathSkillRules.ColdLedgerOutcome(stacksAfterNormalRefresh, spent, after, dealt, after == 0);
   }

   public static HeathSkillRules.FreezeHitOutcome evaluateFreezeHit(
      @Nullable SkillBuild build,
      long now,
      String targetId,
      int preStacks,
      boolean grounded,
      boolean frozen,
      HeathSkillRules.FighterState casterState,
      HeathSkillRules.CastState castState,
      HeathSkillRules.Lockouts lockouts
   ) {
      if (build != null && !build.isEmpty()) {
         int keepWindow = Math.max(40, (int)Math.round(TREE.rawParam("heath_second_hand", "window_ticks")));
         casterState.freezeHits.values().removeIf(hitAt -> now - hitAt > keepWindow);
         casterState.freezeHits.remove(targetId);
         casterState.freezeHits.put(targetId, now);
         HeathSkillRules.FighterState.capTargetMap(casterState.freezeHits);
         int bonusTicks = 0;
         boolean armed = false;
         List<HeathSkillRules.Proc> procs = new ArrayList<>();
         if (has(build, "heath_hour_hand") && grounded && preStacks >= intParam(build, "heath_hour_hand", "required_stacks")) {
            bonusTicks += intParam(build, "heath_hour_hand", "bonus_ticks");
            procs.add(new HeathSkillRules.Proc("heath_hour_hand", "", 0.0, 0, bonusTicks));
         }

         if (frozen) {
            castState.frozenTargets.add(targetId);
            if (has(build, "heath_cooled_nerves")
               && !castState.cooledNervesArmed
               && castState.frozenTargets.size() >= 2
               && lockouts.ready("heath_cooled_nerves", now)) {
               castState.cooledNervesArmed = true;
               armed = true;
               casterState.cooledNerves = new HeathSkillRules.CooledNerves(
                  now + intParam(build, "heath_cooled_nerves", "window_ticks"),
                  param(build, "heath_cooled_nerves", "reduction_hp"),
                  intParam(build, "heath_cooled_nerves", "lockout_ticks")
               );
            }
         }

         return new HeathSkillRules.FreezeHitOutcome(bonusTicks, armed, List.copyOf(procs));
      } else {
         return HeathSkillRules.FreezeHitOutcome.NONE;
      }
   }

   public static HeathSkillRules.MeleeShaveOutcome shaveMeleeDamage(
      long now, boolean isMelee, boolean guarded, double postGuardDamage, HeathSkillRules.FighterState targetState, HeathSkillRules.Lockouts targetLockouts
   ) {
      if (isMelee && postGuardDamage > 0.0) {
         double damage = postGuardDamage;
         double cleanShaved = 0.0;
         double cooledShaved = 0.0;
         List<HeathSkillRules.Proc> procs = new ArrayList<>();
         if (guarded && targetState.cleanBreak != null && now < targetState.cleanBreak.until() && targetLockouts.ready("heath_clean_break", now)) {
            cleanShaved = Math.min(postGuardDamage, targetState.cleanBreak.shave());
            damage = Math.max(0.0, postGuardDamage - cleanShaved);
            targetLockouts.start("heath_clean_break", now, targetState.cleanBreak.lockout());
            targetState.cleanBreak = null;
            procs.add(new HeathSkillRules.Proc("heath_clean_break", "guard_gleam", cleanShaved, 0, 0));
         }

         if (damage > 0.0 && targetState.cooledNerves != null && now < targetState.cooledNerves.until() && targetLockouts.ready("heath_cooled_nerves", now)) {
            cooledShaved = Math.min(damage, targetState.cooledNerves.shave());
            damage = Math.max(0.0, damage - cooledShaved);
            targetLockouts.start("heath_cooled_nerves", now, targetState.cooledNerves.lockout());
            targetState.cooledNerves = null;
            procs.add(new HeathSkillRules.Proc("heath_cooled_nerves", "guard_gleam", cooledShaved, 0, 0));
         }

         return new HeathSkillRules.MeleeShaveOutcome(damage, cleanShaved, cooledShaved, List.copyOf(procs));
      } else {
         return new HeathSkillRules.MeleeShaveOutcome(postGuardDamage, 0.0, 0.0, List.of());
      }
   }

   @Nullable
   public static HeathSkillRules.RimeDial createDial(@Nullable SkillBuild build, long dialId, String ownerId, String side, Vec3 pos, Vec3 dir, long now) {
      HeathSkillRules.DialSpec spec = dialSpec(build);
      HeathSkillRules.CoatSpec coat = dialCoat(build);
      if (spec != null && coat != null) {
         long armAt = now + spec.armTicks();
         return new HeathSkillRules.RimeDial(
            dialId, ownerId, side, pos, dir, spec.radiusBlocks(), spec.heightBlocks(), now, armAt, armAt + spec.expiresTicks(), spec.claims(), coat
         );
      } else {
         return null;
      }
   }

   public static List<String> claimDial(HeathSkillRules.RimeDial dial, long now, List<HeathSkillRules.DialCandidate> candidates) {
      if (now >= dial.armAt && now < dial.expiresAt && dial.claimed.size() < dial.claims) {
         List<HeathSkillRules.DialCandidate> eligible = new ArrayList<>();

         for (HeathSkillRules.DialCandidate c : candidates) {
            if (c.alive()
               && dial.side.equals(c.side())
               && !dial.claimed.contains(c.id())
               && !(flatDist(c.pos(), dial.pos) > dial.radius + 1.0E-8)
               && !(c.pos().y < dial.pos.y - 1.0E-8)) {
               double var10001 = dial.pos.y + dial.height;
               if (!(c.pos().y > var10001 + 1.0E-8)) {
                  eligible.add(c);
               }
            }
         }

         eligible.sort(Comparator.comparing(HeathSkillRules.DialCandidate::id));
         List<String> out = new ArrayList<>();

         for (HeathSkillRules.DialCandidate cx : eligible.subList(0, Math.min(eligible.size(), dial.claims - dial.claimed.size()))) {
            dial.claimed.add(cx.id());
            out.add(cx.id());
         }

         return out;
      } else {
         return List.of();
      }
   }

   @Nullable
   public static HeathSkillRules.RimeCoat grantRimeCoat(
      HeathSkillRules.FighterState wearer, String ownerId, HeathSkillRules.CoatSpec spec, long now, long coatId
   ) {
      HeathSkillRules.RimeCoat old = wearer.rimeCoat;
      if (old != null && now < old.until && old.pool > spec.pool() + 1.0E-8) {
         return null;
      } else {
         wearer.rimeCoat = new HeathSkillRules.RimeCoat(coatId, ownerId, spec, now);
         return wearer.rimeCoat;
      }
   }

   public static HeathSkillRules.CoatHit absorbWithCoat(
      HeathSkillRules.FighterState target, @Nullable SkillBuild ownerBuild, String attackerId, double damage, boolean melee, long now
   ) {
      HeathSkillRules.RimeCoat coat = target.rimeCoat;
      if (coat != null && now < coat.until) {
         HeathSkillRules.UnbrokenSpec unbroken = unbrokenSpec(ownerBuild);
         int frost = 0;
         if (melee) {
            int lockout = unbroken != null ? unbroken.attackerFrostLockoutTicks() : coat.frostLockout;
            Long last = coat.frostAt.get(attackerId);
            if (last == null || now - last >= lockout) {
               coat.frostAt.remove(attackerId);
               coat.frostAt.put(attackerId, now);
               HeathSkillRules.FighterState.capTargetMap(coat.frostAt);
               frost = coat.attackerFrost;
            }
         }

         if (!(damage > 0.0)) {
            return new HeathSkillRules.CoatHit(damage, 0.0, frost, null);
         } else {
            double absorbed = Math.min(damage, unbroken != null ? unbroken.absorbPerHitHp() : coat.pool);
            HeathSkillRules.RimeCoat broken = null;
            if (unbroken == null) {
               coat.pool -= absorbed;
               if (coat.pool <= 1.0E-8) {
                  broken = coat;
                  target.rimeCoat = null;
               }
            }

            return new HeathSkillRules.CoatHit(damage - absorbed, absorbed, frost, broken);
         }
      } else {
         return new HeathSkillRules.CoatHit(damage, 0.0, 0, null);
      }
   }

   public static int bitingRimeHit(HeathSkillRules.FighterState target, boolean melee, long now, HeathSkillRules.Lockouts targetLockouts) {
      HeathSkillRules.BitingRime b = target.bitingRime;
      if (melee && b != null && now < b.until()) {
         target.bitingRime = null;
         targetLockouts.start("heath_biting_rime", now, b.lockout());
         return b.frost();
      } else {
         return 0;
      }
   }

   public static HeathSkillRules.CoatEnd expireCoat(HeathSkillRules.FighterState wearer, @Nullable SkillBuild ownerBuild, long now) {
      HeathSkillRules.RimeCoat coat = wearer.rimeCoat;
      if (coat != null && now >= coat.until) {
         wearer.rimeCoat = null;
         return has(ownerBuild, "heath_unbroken_rime") ? HeathSkillRules.CoatEnd.EXPIRE_BURST : HeathSkillRules.CoatEnd.EXPIRE;
      } else {
         return HeathSkillRules.CoatEnd.NONE;
      }
   }

   public static boolean inBurst(Vec3 centre, double radius, Vec3 pos) {
      return flatDist(pos, centre) <= radius + 1.0E-8 && Math.abs(pos.y - centre.y) <= 2.00000001;
   }

   public static double brittleFrostFactor(@Nullable SkillBuild build, int activeTargetStacks) {
      return has(build, "heath_brittle_frost") && activeTargetStacks >= intParam(build, "heath_brittle_frost", "stacks_required")
         ? 1.0 + param(build, "heath_brittle_frost", "melee_bonus_pct") / 100.0
         : 1.0;
   }

   public static double heelPrintsFactor(
      long now, Vec3 casterPos, @Nullable Vec3 victimPos, double moveDx, double moveDz, boolean sprinting, HeathSkillRules.FighterState casterState
   ) {
      if (casterState.heelPrints == null) {
         return 1.0;
      } else if (sprinting || now >= casterState.heelPrints.until()) {
         casterState.heelPrints = null;
         return 1.0;
      } else if (victimPos == null) {
         return 1.0;
      } else {
         double len = Math.hypot(moveDx, moveDz);
         if (len < 1.0E-8) {
            return 1.0;
         } else {
            double ax = casterPos.x - victimPos.x;
            double az = casterPos.z - victimPos.z;
            double ad = Math.hypot(ax, az);
            double awayX = ad <= 1.0E-8 ? 0.0 : ax / ad;
            double awayZ = ad <= 1.0E-8 ? -1.0 : az / ad;
            double dot = moveDx / len * awayX + moveDz / len * awayZ;
            return dot >= RETREAT_COS - 1.0E-8 ? 1.0 + casterState.heelPrints.pct() / 100.0 : 1.0;
         }
      }
   }

   public static List<HeathSkillRules.RimeDial> onRespec(
      @Nullable SkillBuild next,
      String ownerId,
      HeathSkillRules.FighterState ownerState,
      List<HeathSkillRules.RimeDial> allDials,
      List<HeathSkillRules.FighterState> allFighters
   ) {
      SkillBuild resolved = next == null ? SkillBuild.EMPTY : next;
      if (ownerState.bitingRime != null && !has(resolved, "heath_biting_rime")) {
         ownerState.bitingRime = null;
      }

      if (ownerState.heelPrints != null && !has(resolved, "heath_heel_prints")) {
         ownerState.heelPrints = null;
      }

      if (ownerState.cleanBreak != null && !has(resolved, "heath_clean_break")) {
         ownerState.cleanBreak = null;
      }

      if (ownerState.cooledNerves != null && !has(resolved, "heath_cooled_nerves")) {
         ownerState.cooledNerves = null;
      }

      List<HeathSkillRules.RimeDial> removed = new ArrayList<>();
      if (!has(resolved, "heath_rime_dial")) {
         Iterator<HeathSkillRules.RimeDial> it = allDials.iterator();

         while (it.hasNext()) {
            HeathSkillRules.RimeDial d = it.next();
            if (ownerId.equals(d.ownerId)) {
               removed.add(d);
               it.remove();
            }
         }
      }

      for (HeathSkillRules.FighterState f : allFighters) {
         HeathSkillRules.RimeCoat c = f.rimeCoat;
         if (c != null && ownerId.equals(c.ownerId) && !resolved.active(c.source)) {
            f.rimeCoat = null;
         }
      }

      return removed;
   }

   private static double flatDist(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   public record BitingRime(long until, int frost, int lockout) {
   }

   public record BurstSpec(double radiusBlocks, int warningTicks, int frost) {
   }

   public static final class CastState {
      public boolean manaRefunded;
      public boolean lastGrainUsed;
      public boolean mantleGranted;
      public final Set<String> frozenTargets = new LinkedHashSet<>();
      public boolean cooledNervesArmed;
      public boolean dialCommitted;
      public long nextStrideFx = -1000000000L;
   }

   public record CleanBreak(long until, double shave, int lockout) {
   }

   public static enum CoatEnd {
      NONE,
      EXPIRE,
      EXPIRE_BURST;
   }

   public record CoatHit(double damage, double absorbed, int attackerFrost, @Nullable HeathSkillRules.RimeCoat broken) {
   }

   public record CoatSpec(double pool, int ticks, int attackerFrost, int frostLockoutTicks, String source) {
   }

   public record ColdLedgerOutcome(int stacksBefore, int stacksSpent, int stacksAfter, double damageDealt, boolean clearTimer) {
   }

   public record ColdLedgerSpec(int minimumStacks, int consumeStacks, double damageHp, int lockoutTicks) {
   }

   public record CooledNerves(long until, double shave, int lockout) {
   }

   public record DialCandidate(String id, String side, boolean alive, Vec3 pos) {
   }

   public record DialSpec(
      int mana,
      int cooldownTicks,
      int commitTick,
      int recoveryTick,
      double targetRangeBlocks,
      double radiusBlocks,
      double heightBlocks,
      int armTicks,
      int expiresTicks,
      int coatTicks,
      double coatAbsorbHp,
      int attackerFrost,
      int attackerFrostLockoutTicks,
      int claims,
      int interruptCooldownTicks
   ) {
      public CloverHeathKit.Page toPage() {
         int plantEnd = Math.min(this.recoveryTick, 28);
         List<CloverHeathKit.Window> motion = new ArrayList<>();
         motion.add(new CloverHeathKit.Window(0, plantEnd, 0.0));
         if (this.recoveryTick > plantEnd) {
            motion.add(new CloverHeathKit.Window(plantEnd, this.recoveryTick, 0.65));
         }

         Map<String, Integer> beats = Map.of(
            "summon",
            0,
            "open",
            4,
            "flip",
            7,
            "glow",
            8,
            "release",
            this.commitTick,
            "travel",
            this.commitTick + this.armTicks,
            "impact",
            44,
            "dissipate",
            72,
            "end",
            86
         );
         return new CloverHeathKit.Page(
            "heath_rime_dial",
            this.mana,
            this.cooldownTicks,
            this.recoveryTick,
            this.commitTick,
            this.targetRangeBlocks,
            0.0,
            0,
            this.heightBlocks,
            0.0,
            0,
            List.of(),
            0.0,
            this.recoveryTick,
            beats,
            List.copyOf(motion),
            null
         );
      }
   }

   public record FangHitOutcome(
      double manaRefund,
      @Nullable String manaRefundHook,
      int extraStacks,
      int bonusTicks,
      double directDamage,
      boolean lethalDirectDamage,
      @Nullable HeathSkillRules.ColdLedgerSpec coldLedger,
      List<HeathSkillRules.Proc> procs
   ) {
      public static final HeathSkillRules.FangHitOutcome NONE = new HeathSkillRules.FangHitOutcome(0.0, null, 0, 0, 0.0, false, null, List.of());
   }

   public static final class FighterState {
      @Nullable
      public HeathSkillRules.BitingRime bitingRime;
      @Nullable
      public HeathSkillRules.HeelPrints heelPrints;
      @Nullable
      public HeathSkillRules.CleanBreak cleanBreak;
      @Nullable
      public HeathSkillRules.CooledNerves cooledNerves;
      @Nullable
      public HeathSkillRules.RimeCoat rimeCoat;
      public final Map<String, Long> freezeHits = new LinkedHashMap<>();
      public long heelFxAt = -1000000000L;

      public void expireAt(long now) {
         if (this.bitingRime != null && now >= this.bitingRime.until()) {
            this.bitingRime = null;
         }

         if (this.heelPrints != null && now >= this.heelPrints.until()) {
            this.heelPrints = null;
         }

         if (this.cleanBreak != null && now >= this.cleanBreak.until()) {
            this.cleanBreak = null;
         }

         if (this.cooledNerves != null && now >= this.cooledNerves.until()) {
            this.cooledNerves = null;
         }

         if (!this.freezeHits.isEmpty()) {
            int keepWindow = Math.max(40, (int)Math.round(HeathSkillRules.TREE.rawParam("heath_second_hand", "window_ticks")));
            this.freezeHits.values().removeIf(hitAt -> now - hitAt > keepWindow);
         }
      }

      static void capTargetMap(Map<String, Long> map) {
         while (map.size() > 64) {
            Iterator<Entry<String, Long>> it = map.entrySet().iterator();
            if (it.hasNext()) {
               it.next();
               it.remove();
               continue;
            }
            break;
         }
      }

      public boolean isIdle() {
         return this.bitingRime == null
            && this.heelPrints == null
            && this.cleanBreak == null
            && this.cooledNerves == null
            && this.rimeCoat == null
            && this.freezeHits.isEmpty();
      }
   }

   public record FreezeHitOutcome(int bonusTicks, boolean cooledNervesArmed, List<HeathSkillRules.Proc> procs) {
      public static final HeathSkillRules.FreezeHitOutcome NONE = new HeathSkillRules.FreezeHitOutcome(0, false, List.of());
   }

   public record HeelPrints(String victimId, long until, double pct) {
   }

   private record HookEntry(String nodeId, Map<String, Double> params) {
   }

   public interface Lockouts {
      boolean ready(String var1, long var2);

      void start(String var1, long var2, int var4);
   }

   public record MeleeShaveOutcome(double finalDamage, double cleanBreakShaved, double cooledNervesShaved, List<HeathSkillRules.Proc> procs) {
   }

   public static final class MemoryLockouts implements HeathSkillRules.Lockouts {
      private final Map<String, Long> readyAt = new HashMap<>();

      @Override
      public boolean ready(String family, long now) {
         return now >= this.readyAt.getOrDefault(family, -1000000000L);
      }

      @Override
      public void start(String family, long now, int ticks) {
         this.readyAt.put(family, now + ticks);
      }

      public long readyAt(String family) {
         return this.readyAt.getOrDefault(family, -1000000000L);
      }
   }

   public record Proc(String hook, String fx, double amount, int stacks, int bonusTicks) {
   }

   public static final class RimeCoat {
      public final long id;
      public final String ownerId;
      public final String source;
      public final long from;
      public final long until;
      public final int duration;
      public double pool;
      public final int attackerFrost;
      public final int frostLockout;
      final Map<String, Long> frostAt = new LinkedHashMap<>();

      public RimeCoat(long id, String ownerId, HeathSkillRules.CoatSpec spec, long now) {
         this.id = id;
         this.ownerId = ownerId;
         this.source = spec.source();
         this.from = now;
         this.until = now + spec.ticks();
         this.duration = spec.ticks();
         this.pool = spec.pool();
         this.attackerFrost = spec.attackerFrost();
         this.frostLockout = spec.frostLockoutTicks();
      }
   }

   public static final class RimeDial {
      public final long id;
      public final String ownerId;
      public final String side;
      public final Vec3 pos;
      public final Vec3 dir;
      public final double radius;
      public final double height;
      public final long placedAt;
      public final long armAt;
      public long expiresAt;
      public final int claims;
      public final List<String> claimed = new ArrayList<>();
      public final HeathSkillRules.CoatSpec coat;

      public RimeDial(
         long id,
         String ownerId,
         String side,
         Vec3 pos,
         Vec3 dir,
         double radius,
         double height,
         long placedAt,
         long armAt,
         long expiresAt,
         int claims,
         HeathSkillRules.CoatSpec coat
      ) {
         this.id = id;
         this.ownerId = ownerId;
         this.side = side;
         this.pos = pos;
         this.dir = dir;
         this.radius = radius;
         this.height = height;
         this.placedAt = placedAt;
         this.armAt = armAt;
         this.expiresAt = expiresAt;
         this.claims = claims;
         this.coat = coat;
      }
   }

   private static final class TreeData {
      private final Map<String, HeathSkillRules.HookEntry> byHook;
      private final Map<String, List<String>> builds;

      private TreeData(Map<String, HeathSkillRules.HookEntry> byHook, Map<String, List<String>> builds) {
         this.byHook = byHook;
         this.builds = builds;
      }

      private static HeathSkillRules.TreeData load() {
         InputStream input = Objects.requireNonNull(
            HeathSkillRules.class.getResourceAsStream("/data/blockclover/skill_trees/heath.json"), "Missing /data/blockclover/skill_trees/heath.json"
         );

         try {
            HeathSkillRules.TreeData var21;
            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
               JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
               Map<String, HeathSkillRules.HookEntry> map = new LinkedHashMap<>();

               for (JsonElement elem : root.getAsJsonArray("nodes")) {
                  JsonObject node = elem.getAsJsonObject();
                  String nodeId = node.get("id").getAsString();

                  for (JsonElement effElem : node.getAsJsonArray("effects")) {
                     JsonObject eff = effElem.getAsJsonObject();
                     String hook = eff.get("hook").getAsString();
                     Map<String, Double> params = new LinkedHashMap<>();
                     JsonObject rawParams = eff.getAsJsonObject("params");
                     if (rawParams != null) {
                        for (Entry<String, JsonElement> entry : rawParams.entrySet()) {
                           if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                              params.put(entry.getKey(), entry.getValue().getAsDouble());
                           }
                        }
                     }

                     map.put(hook, new HeathSkillRules.HookEntry(nodeId, Map.copyOf(params)));
                  }
               }

               Map<String, List<String>> presets = new LinkedHashMap<>();
               if (root.has("builds")) {
                  for (JsonElement bElem : root.getAsJsonArray("builds")) {
                     JsonObject b = bElem.getAsJsonObject();
                     List<String> order = new ArrayList<>();

                     for (JsonElement id : b.getAsJsonArray("order")) {
                        order.add(id.getAsString());
                     }

                     presets.put(b.get("name").getAsString(), List.copyOf(order));
                  }
               }

               var21 = new HeathSkillRules.TreeData(Map.copyOf(map), Map.copyOf(presets));
            }

            return var21;
         } catch (IOException var18) {
            throw new UncheckedIOException(var18);
         }
      }

      boolean has(SkillBuild build, String hook) {
         HeathSkillRules.HookEntry entry = this.byHook.get(hook);
         return entry != null && build.active(entry.nodeId());
      }

      double param(SkillBuild build, String hook, String key) {
         HeathSkillRules.HookEntry entry = this.byHook.get(hook);
         return entry != null && build.active(entry.nodeId()) ? entry.params().getOrDefault(key, 0.0) : 0.0;
      }

      double rawParam(String hook, String key) {
         HeathSkillRules.HookEntry entry = this.byHook.get(hook);
         return entry == null ? 0.0 : entry.params().getOrDefault(key, 0.0);
      }
   }

   public record UnbrokenSpec(double absorbPerHitHp, int attackerFrostLockoutTicks) {
   }
}
