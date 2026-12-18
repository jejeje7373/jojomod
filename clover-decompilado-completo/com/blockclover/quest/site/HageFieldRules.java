package com.blockclover.quest.site;

import com.blockclover.combat.TellShape;
import com.blockclover.combat.ai.Action;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestState;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class HageFieldRules {
   public static final double EVADE_MOVE_MIN = 0.1;
   public static final int COUNTER_WINDOW_TICKS = 40;
   public static final double DRIVE_OFF_FRACTION = 0.5;
   public static final double PACK_PICKUP_RANGE = 1.5;
   public static final double ESCAPE_RANGE = 2.5;
   public static final double SPAWN_RANGE = 34.0;
   public static final double LEAVE_RANGE = 52.0;
   public static final int LEAVE_TICKS = 100;
   public static final int RETRY_COOLDOWN_TICKS = 80;
   public static final int FAIL_COOLDOWN_TICKS = 100;
   public static final Map<String, HageFieldRules.Spec> SPECS = buildSpecs();

   private static Map<String, HageFieldRules.Spec> buildSpecs() {
      Map<String, HageFieldRules.Spec> map = new LinkedHashMap<>();
      put(map, new HageFieldRules.Spec("footwork", "square", "hage_may_asta", 5, "asta", "rival", "player", true, false, null, null, null, false));
      put(map, new HageFieldRules.Spec("wind_spar", "yard", "yuno", 7, "yuno", "trainer", "gate", true, false, null, null, null, false));
      put(map, new HageFieldRules.Spec("runner", "tower_road", "hage_camp_ember", 5, "", "caster", "lane_start", false, false, null, null, null, true));
      put(map, new HageFieldRules.Spec("waybill", "bandit_camp", "hage_camp_gale", 5, "", "bandit_4", "entrance", false, false, "loot_stand", null, null, true));
      put(map, new HageFieldRules.Spec("prowler", "f_sv", "hage_fence_prowler", 6, "", "prowler_spawn", "prowler_tracks", false, false, null, null, null, true));
      put(
         map,
         new HageFieldRules.Spec(
            "ridge", "rib_edge", "hage_ridge_wolf", 7, "", "ridge_wolf", "wolf_den", false, false, null, "dropped_pack", "escape_point", false
         )
      );
      put(map, new HageFieldRules.Spec("den_bobcat", "rib_forest", "hage_den_bobcat", 7, "", "boss_spawn", "boss_entry", false, false, null, null, null, false));
      put(map, new HageFieldRules.Spec("matriarch", "skull", "hage_rush_matriarch", 8, "", "boar_boss", "boar_start", false, false, null, null, null, true));
      return Map.copyOf(map);
   }

   private static void put(Map<String, HageFieldRules.Spec> map, HageFieldRules.Spec spec) {
      map.put(spec.deed(), spec);
   }

   @Nullable
   public static HageFieldRules.Spec spec(@Nullable String deed) {
      return deed == null ? null : SPECS.get(deed);
   }

   public static boolean isEligible(@Nullable QuestData data, @Nullable QuestState state, @Nullable QuestData.Quest quest, @Nullable QuestData.Step step) {
      if (data != null
         && state != null
         && quest != null
         && step != null
         && state.started
         && !state.chapterDone
         && QuestRules.isDone(state, "prelude/m4")
         && "field_deed".equals(step.type)
         && step.deed != null) {
         if (state.flags.getOrDefault("hage.field." + step.deed, false)) {
            return false;
         } else if (!step.bankable) {
            return QuestRules.currentStep(data, state, quest.id) == step;
         } else if (QuestRules.isActive(state, quest.id)) {
            return true;
         } else {
            int questMonth = quest.month == null ? -1 : data.month(quest.month);
            return questMonth >= 0 && state.month >= questMonth;
         }
      } else {
         return false;
      }
   }

   public static double creditRadius(String deed, double stepCreditRadius, double siteRadius) {
      double minRadius = !"waybill".equals(deed) && !"ridge".equals(deed) ? 60.0 : 16.0;
      double authored = stepCreditRadius > 0.0 ? stepCreditRadius : siteRadius;
      return Math.max(authored, minRadius);
   }

   public static boolean withinCreditRange(Vec3 playerPos, @Nullable Vec3 centre, String deed, double stepCreditRadius, double siteRadius) {
      return centre != null && horizontalDistance(playerPos, centre) <= creditRadius(deed, stepCreditRadius, siteRadius);
   }

   public static boolean hadQuestBeforeWin(@Nullable QuestData data, @Nullable QuestState state, String questId, String stepId) {
      if (data != null && state != null && state.started) {
         QuestData.Quest quest = data.quest(questId);
         QuestState.Progress progress = state.quests.get(questId);
         if (quest != null && progress != null && progress.active() && progress.step < quest.steps.size()) {
            QuestData.Step current = quest.steps.get(progress.step);
            return !current.bankable ? stepId.equals(current.id) : progress.step > 0;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static String winNoticeKey(String deed, boolean hadQuest) {
      if (!hadQuest) {
         String organic = switch (deed) {
            case "prowler" -> "blockclover.prelude.field.prowler_won_organic";
            case "waybill" -> "blockclover.prelude.field.waybill_won_organic";
            case "ridge" -> "blockclover.prelude.field.ridge_won_organic";
            case "den_bobcat" -> "blockclover.prelude.field.bobcat_won_organic";
            case "matriarch" -> "blockclover.prelude.field.matriarch_won_organic";
            default -> null;
         };
         if (organic != null) {
            return organic;
         }
      }
      return switch (deed) {
         case "runner" -> "blockclover.prelude.field.runner_won";
         case "waybill" -> "blockclover.prelude.field.waybill_won";
         case "prowler" -> "blockclover.prelude.field.prowler_won";
         case "ridge" -> "blockclover.prelude.field.ridge_won";
         case "den_bobcat" -> "blockclover.prelude.field.bobcat_won";
         case "matriarch" -> "blockclover.prelude.field.matriarch_won";
         case "footwork" -> "blockclover.prelude.field.footwork_won";
         case "wind_spar" -> "blockclover.prelude.field.wind_spar_won";
         default -> null;
      };
   }

   private HageFieldRules() {
   }

   static boolean eligibleEvadeMove(String deed, String move) {
      String lower = move.toLowerCase(Locale.ROOT);
      if (!"runner".equals(deed)) {
         return "matriarch".equals(deed) ? lower.contains("charge") : true;
      } else {
         return lower.contains("ember") || lower.contains("dart");
      }
   }

   private static boolean moved(Vec3 now, Vec3 from) {
      return horizontalDistance(now, from) > 0.1;
   }

   static double horizontalDistance(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   public static enum EventResult {
      NONE,
      WON,
      SENTRY_ROUTED,
      CHARGE_COUNTERED,
      PACK_PICKED_UP,
      RUNNER_STREAK_1,
      BOBCAT_INTERCEPT_1;
   }

   private static final class PendingTell {
      final TellShape shape;
      final Vec3 from;
      final String move;
      final boolean spell;
      final long until;
      boolean committed;

      PendingTell(TellShape shape, Vec3 from, String move, boolean spell, long until) {
         this.shape = shape;
         this.from = from;
         this.move = move;
         this.spell = spell;
         this.until = until;
      }
   }

   public record Spec(
      String deed,
      String place,
      String kit,
      int level,
      String standsIn,
      String spawnAnchor,
      String entryAnchor,
      boolean spar,
      boolean driveOffHalf,
      @Nullable String collectAnchor,
      @Nullable String packAnchor,
      @Nullable String escapeAnchor,
      boolean killXp
   ) {
      public boolean isSpar() {
         return this.spar;
      }
   }

   public static final class Tracker {
      private final HageFieldRules.Spec spec;
      @Nullable
      private HageFieldRules.PendingTell pending;
      private int streak;
      private long openingUntil = -4611686018427387904L;
      @Nullable
      private String missedOption;
      private String lastOption = "";
      @Nullable
      private Action.Phase lastPhase;
      private boolean punished;
      private boolean sentryRouted;
      private boolean carryingPack;
      private boolean foeDefeated;
      private boolean tookSpellHit;
      @Nullable
      private String bobcatAttack;
      private long bobcatRetreatStart = -1L;
      private long lastBobcatInterceptStart = -1L;
      private int bobcatIntercepts;

      public Tracker(HageFieldRules.Spec spec) {
         this.spec = spec;
      }

      public HageFieldRules.Spec spec() {
         return this.spec;
      }

      public int streak() {
         return this.streak;
      }

      public boolean punished() {
         return this.punished;
      }

      public boolean sentryRouted() {
         return this.sentryRouted;
      }

      public boolean carryingPack() {
         return this.carryingPack;
      }

      public boolean foeDefeated() {
         return this.foeDefeated;
      }

      public boolean tookSpellHit() {
         return this.tookSpellHit;
      }

      public boolean bonusEarned() {
         if ("runner".equals(this.spec.deed())) {
            return !this.tookSpellHit;
         } else {
            return "matriarch".equals(this.spec.deed()) ? this.punished : false;
         }
      }

      public int bobcatIntercepts() {
         return this.bobcatIntercepts;
      }

      public boolean bobcatRetreatOpen() {
         return this.bobcatAttack != null && this.bobcatRetreatStart >= 0L && this.bobcatRetreatStart != this.lastBobcatInterceptStart;
      }

      public void onTell(TellShape shape, long startTick, int ticks, String move, boolean spell, AABB ownerBox, Vec3 ownerFeet) {
         if (ticks > 0 && !move.isEmpty() && shape.hits(ownerBox)) {
            this.pending = new HageFieldRules.PendingTell(shape, ownerFeet, move, spell, startTick + ticks);
         }
      }

      public void onOwnerDamaged() {
         this.onOwnerDamaged(true);
      }

      public void onOwnerDamaged(boolean spellHit) {
         if (spellHit) {
            this.tookSpellHit = true;
         }

         this.pending = null;
         this.streak = 0;
         this.openingUntil = -4611686018427387904L;
         this.missedOption = null;
      }

      public void onFoeInterrupted() {
         this.pending = null;
      }

      public HageFieldRules.EventResult tick(long tick, String option, @Nullable Action.Phase phase, AABB ownerBox, Vec3 ownerFeet, boolean foeInterrupted) {
         if (this.pending != null && !this.pending.spell) {
            if (foeInterrupted && !this.pending.committed) {
               this.pending = null;
            } else {
               if (option.equals(this.pending.move) && (phase == Action.Phase.ACTIVE || phase == Action.Phase.RECOVERY && tick >= this.pending.until - 1L)) {
                  this.pending.committed = true;
               }

               boolean done = tick >= this.pending.until && (phase == Action.Phase.RECOVERY || !option.equals(this.pending.move))
                  || foeInterrupted && this.pending.committed;
               if (done) {
                  HageFieldRules.PendingTell finished = this.pending;
                  this.pending = null;
                  if (finished.committed && !finished.shape.hits(ownerBox) && HageFieldRules.moved(ownerFeet, finished.from)) {
                     HageFieldRules.EventResult evaded = this.recordEvade(tick, finished.move);
                     this.syncBobcat(tick, option, phase);
                     this.lastOption = option;
                     this.lastPhase = phase;
                     return evaded;
                  }
               }
            }
         }

         this.syncBobcat(tick, option, phase);
         this.lastOption = option;
         this.lastPhase = phase;
         return HageFieldRules.EventResult.NONE;
      }

      public HageFieldRules.EventResult onSpellEnded(long tick, String moveId, boolean hitOwner, AABB ownerBox, Vec3 ownerFeet) {
         if (hitOwner) {
            this.tookSpellHit = true;
         }

         if (this.pending != null && this.pending.spell && this.pending.move.equals(moveId)) {
            HageFieldRules.PendingTell finished = this.pending;
            this.pending = null;
            return !hitOwner && !finished.shape.hits(ownerBox) && HageFieldRules.moved(ownerFeet, finished.from)
               ? this.recordEvade(tick, finished.move)
               : HageFieldRules.EventResult.NONE;
         } else {
            return HageFieldRules.EventResult.NONE;
         }
      }

      public HageFieldRules.EventResult onOwnerHitFoe(
         long tick, boolean physicalMelee, double foeHealthAfter, double foeMaxHealth, String option, @Nullable Action.Phase phase
      ) {
         if ("matriarch".equals(this.spec.deed())
            && !this.punished
            && tick <= this.openingUntil
            && this.missedOption != null
            && this.isRecovering(option, phase)) {
            this.punished = true;
            return HageFieldRules.EventResult.CHARGE_COUNTERED;
         } else {
            if ("den_bobcat".equals(this.spec.deed())) {
               this.syncBobcat(tick, option, phase);
               if (foeHealthAfter > 0.0
                  && this.bobcatAttack != null
                  && "slink_off".equals(option)
                  && phase == Action.Phase.ACTIVE
                  && this.bobcatRetreatStart >= 0L
                  && this.lastBobcatInterceptStart != this.bobcatRetreatStart) {
                  this.lastBobcatInterceptStart = this.bobcatRetreatStart;
                  this.bobcatIntercepts++;
                  if (this.bobcatIntercepts < 2 && !(foeHealthAfter <= 1.05)) {
                     return HageFieldRules.EventResult.BOBCAT_INTERCEPT_1;
                  }

                  return HageFieldRules.EventResult.WON;
               }

               if (foeHealthAfter <= 1.05) {
                  return HageFieldRules.EventResult.WON;
               }
            }

            return HageFieldRules.EventResult.NONE;
         }
      }

      public HageFieldRules.EventResult onFoeDied(boolean byOwner) {
         if ("waybill".equals(this.spec.deed())) {
            if (byOwner && !this.sentryRouted) {
               this.sentryRouted = true;
               return HageFieldRules.EventResult.SENTRY_ROUTED;
            } else {
               return HageFieldRules.EventResult.NONE;
            }
         } else if ("ridge".equals(this.spec.deed())) {
            this.foeDefeated = true;
            return HageFieldRules.EventResult.NONE;
         } else if ("prowler".equals(this.spec.deed()) || "runner".equals(this.spec.deed())) {
            return byOwner ? HageFieldRules.EventResult.WON : HageFieldRules.EventResult.NONE;
         } else {
            return !"den_bobcat".equals(this.spec.deed()) && !"matriarch".equals(this.spec.deed())
               ? HageFieldRules.EventResult.NONE
               : HageFieldRules.EventResult.WON;
         }
      }

      public HageFieldRules.EventResult onFoeYielded(boolean byOwner) {
         return this.spec.isSpar() && byOwner ? HageFieldRules.EventResult.WON : HageFieldRules.EventResult.NONE;
      }

      public HageFieldRules.EventResult pickupRidgePack() {
         if ("ridge".equals(this.spec.deed()) && !this.carryingPack) {
            this.carryingPack = true;
            return HageFieldRules.EventResult.PACK_PICKED_UP;
         } else {
            return HageFieldRules.EventResult.NONE;
         }
      }

      public HageFieldRules.EventResult checkRidgePosition(Vec3 ownerFeet, Vec3 packPos, Vec3 escapePos) {
         if ("ridge".equals(this.spec.deed()) && this.carryingPack) {
            return ownerFeet.distanceTo(escapePos) <= 2.5 ? HageFieldRules.EventResult.WON : HageFieldRules.EventResult.NONE;
         } else {
            return HageFieldRules.EventResult.NONE;
         }
      }

      public HageFieldRules.EventResult collectWaybill() {
         return "waybill".equals(this.spec.deed()) && this.sentryRouted ? HageFieldRules.EventResult.WON : HageFieldRules.EventResult.NONE;
      }

      private HageFieldRules.EventResult recordEvade(long tick, String move) {
         if (!HageFieldRules.eligibleEvadeMove(this.spec.deed(), move)) {
            return HageFieldRules.EventResult.NONE;
         } else {
            this.streak++;
            this.openingUntil = tick + 40L;
            this.missedOption = move;
            return "runner".equals(this.spec.deed()) && this.streak == 1 ? HageFieldRules.EventResult.RUNNER_STREAK_1 : HageFieldRules.EventResult.NONE;
         }
      }

      private boolean isRecovering(String option, @Nullable Action.Phase phase) {
         if (this.missedOption == null) {
            return false;
         } else {
            return (!this.missedOption.equals(option) || phase != Action.Phase.RECOVERY)
                  && (!this.missedOption.equals(this.lastOption) || this.lastPhase != Action.Phase.RECOVERY)
               ? "matriarch".equals(this.spec.deed()) && (option.isEmpty() && phase == null || phase == Action.Phase.RECOVERY)
               : true;
         }
      }

      private void syncBobcat(long tick, String option, @Nullable Action.Phase phase) {
         if ("den_bobcat".equals(this.spec.deed())) {
            if (!"slink_off".equals(option) || phase != Action.Phase.ACTIVE) {
               this.bobcatRetreatStart = -1L;
            }

            if (!"stalk_pounce".equals(option) && !"rake".equals(option) && !"rake_again".equals(option)) {
               if (!"slink_off".equals(option)) {
                  this.bobcatAttack = null;
               } else if (this.bobcatAttack != null && phase == Action.Phase.ACTIVE && this.bobcatRetreatStart < 0L) {
                  this.bobcatRetreatStart = tick;
               }
            } else {
               this.bobcatAttack = phase != Action.Phase.ACTIVE && phase != Action.Phase.RECOVERY ? null : option;
            }
         }
      }
   }
}
