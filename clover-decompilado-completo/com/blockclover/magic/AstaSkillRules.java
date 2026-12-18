package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class AstaSkillRules {
   public static final String BOOK = "asta";
   public static final String OPENING_CUT = "opening_cut";
   public static final String BRACED_WRISTS = "braced_wrists";
   public static final String NO_ESCAPE = "no_escape";
   public static final String QUIET_BREATHING = "quiet_breathing";
   public static final String STUBBORN_MARK = "stubborn_mark";
   public static final String STEADY_BLADE = "steady_blade";
   public static final String INSIDE_EDGE = "inside_edge";
   public static final String BRANDED_FLANK = "branded_flank";
   public static final String ALL_FIVE = "all_five";
   public static final String SWATTED_BACK = "swatted_back";
   public static final String BREAKING_POINT = "breaking_point";
   public static final String HILT_CHECK = "hilt_check";
   public static final String CUT_THROUGH = "cut_through";
   public static final String HOLD_THE_FLAT = "hold_the_flat";
   public static final String BULLS_PINCER = "bulls_pincer";
   public static final String MARKING_HILT = "marking_hilt";
   public static final String SWING_THROUGH_IT = "swing_through_it";
   public static final String AGAIN_AND_AGAIN = "again_and_again";
   public static final String HEAVY_LAST_STROKE = "heavy_last_stroke";
   public static final String NARROW_GUARD = "narrow_guard";
   public static final String HOOK_SWORD_CONTACT = "sword_contact";
   public static final String HOOK_GUARD_CHIP = "guard_chip";
   public static final String HOOK_NO_ESCAPE = "asta_no_escape";
   public static final String HOOK_STRAIN_RECOVERY = "strain_recovery";
   public static final String HOOK_FRACTURE_REFRESH = "fracture_refresh";
   public static final String HOOK_STEADY_BLADE = "asta_steady_blade";
   public static final String HOOK_FLANK_FOLLOWUP = "flank_followup";
   public static final String HOOK_BRANDED_FLANK = "asta_branded_flank";
   public static final String HOOK_COMBO_FINISHER = "combo_finisher";
   public static final String HOOK_SWATTED_BACK = "asta_swatted_back";
   public static final String HOOK_BREAKING_POINT = "asta_breaking_point";
   public static final String HOOK_HILT_CHECK = "hilt_check";
   public static final String HOOK_CUT_THROUGH = "asta_cut_through";
   public static final String HOOK_STRAIN_COST = "strain_cost";
   public static final String HOOK_BULLS_PINCER = "asta_bulls_pincer";
   public static final String HOOK_MARKING_HILT = "asta_marking_hilt";
   public static final String HOOK_SWING_THROUGH_IT = "asta_swing_through_it";
   public static final String HOOK_AGAIN_AND_AGAIN = "asta_again_and_again";
   public static final String HOOK_COMBO_DAMAGE = "combo_damage";
   public static final List<String> HOOKS = List.of(
      "sword_contact",
      "guard_chip",
      "asta_no_escape",
      "strain_recovery",
      "fracture_refresh",
      "asta_steady_blade",
      "flank_followup",
      "asta_branded_flank",
      "combo_finisher",
      "asta_swatted_back",
      "asta_breaking_point",
      "hilt_check",
      "asta_cut_through",
      "strain_cost",
      "asta_bulls_pincer",
      "asta_marking_hilt",
      "asta_swing_through_it",
      "asta_again_and_again",
      "combo_damage"
   );
   public static final String HILT_MOVE_ID = "asta_hilt_check";
   public static final String COOLDOWN_BRACED_WRISTS = "asta_braced_wrists";
   public static final String COOLDOWN_HILT_CHECK = "asta_hilt_check";
   public static final int CUE_TICKS = 10;
   public static final int FRACTURE_EMBER_TICKS = 9;
   public static final int HOLD_FLAT_CUE_TICKS = 8;
   public static final int STRAIN_EARLY_HUD_SHOW = 10;
   public static final int STRAIN_REDUCED_HUD_SHOW = 8;
   public static final int FRACTURE_HUD_SHOW = 8;
   public static final double OPENING_CUT_BONUS_HP = 1.0;
   public static final int OPENING_CUT_RESET_TICKS = 200;
   public static final double NO_ESCAPE_EXTRA_REACH_BLOCKS = 0.5;
   public static final int NO_ESCAPE_MIN_MARKS = 1;
   public static final int STUBBORN_MARK_DURATION_TICKS = 24;
   public static final int STUBBORN_MARK_MAX_MARKS = 3;
   public static final int ALL_FIVE_CONSECUTIVE_HITS = 5;
   public static final double ALL_FIVE_BONUS_HP = 2.25;
   public static final double BREAKING_POINT_BONUS_HP = 3.0;
   public static final int BREAKING_POINT_MARKS_REQUIRED = 3;
   public static final int SWING_THROUGH_IT_STRAIN_SHED = 15;
   public static final double HEAVY_LAST_STROKE_OPENING_LOSS_HP = 2.0;
   public static final double HEAVY_LAST_STROKE_FINISHER_BONUS_HP = 4.5;
   public static final double BRACED_WRISTS_CHIP_POINTS = 12.0;
   public static final int BRACED_WRISTS_COOLDOWN_TICKS = 100;
   public static final int STEADY_BLADE_STRAIN_SHED = 20;
   public static final double NARROW_GUARD_CHIP_POINTS = 6.0;
   public static final double NARROW_GUARD_LOST_ARC_DEGREES = 20.0;
   public static final int QUIET_BREATHING_EARLIER_TICKS = 20;
   public static final int HOLD_THE_FLAT_PIECE_COST = 0;
   public static final int CUT_THROUGH_STRAIN_COST = 10;
   public static final int CUT_THROUGH_CUTS_PER_LUNGE = 1;
   public static final double SWATTED_BACK_RETURN_PCT = 125.0;
   public static final double SWATTED_BACK_RETURN_CAP_HP = 18.75;
   public static final double HILT_CHECK_DAMAGE_HP = 2.0;
   public static final double HILT_CHECK_PUSH_BLOCKS = 0.6;
   public static final int HILT_CHECK_PUSH_TICKS = 4;
   public static final double HILT_CHECK_REACH_BLOCKS = 1.25;
   public static final double HILT_CHECK_HALF_WIDTH_BLOCKS = 0.35;
   public static final double HILT_CHECK_HEIGHT_BLOCKS = 1.4;
   public static final int HILT_CHECK_PLANT_TICK = 0;
   public static final int HILT_CHECK_COMMIT_TICK = 5;
   public static final int HILT_CHECK_CONTACT_TICKS = 10;
   public static final int HILT_CHECK_RELEASE_TICK = 14;
   public static final int HILT_CHECK_END_TICKS = 20;
   public static final int HILT_CHECK_COOLDOWN_TICKS = 160;
   public static final int HILT_CHECK_MANA_COST = 0;
   public static final double MARKING_HILT_BONUS_HP_PER_MARK = 1.0;
   public static final double MARKING_HILT_MAX_BONUS_HP = 3.0;
   public static final int AGAIN_AND_AGAIN_COOLDOWN_CUT_TICKS = 60;
   public static final int AGAIN_AND_AGAIN_MIN_MARKS = 1;
   public static final double INSIDE_EDGE_BONUS_HP = 1.3;
   public static final double BRANDED_FLANK_BONUS_HP = 2.0;
   public static final int BRANDED_FLANK_MIN_MARKS = 1;
   public static final double BULLS_PINCER_ALLY_RADIUS_BLOCKS = 3.0;
   public static final double BULLS_PINCER_BONUS_HP = 2.5;
   public static final double[] SWORD_STRING_HP = new double[]{8.5, 8.5, 8.5, 8.5, 12.0};
   public static final double BASE_GUARD_CHIP_FRACTION = 0.25;
   public static final int CHAIN_GRACE_FRAMES = 21;
   public static final AstaSkillRules.HiltBody DEFAULT_BODY = new AstaSkillRules.HiltBody(0.3, 1.8);

   private AstaSkillRules() {
   }

   public static boolean active(@Nullable SkillBuild build, String nodeId) {
      return build != null && !build.isEmpty() && "asta".equals(build.book()) && build.active(nodeId);
   }

   private static boolean asta(@Nullable SkillBuild build) {
      return build != null && !build.isEmpty() && "asta".equals(build.book());
   }

   @Nullable
   public static AstaSkillRules.CueSound soundForCue(String kind) {
      return switch (kind) {
         case "opening_cut" -> new AstaSkillRules.CueSound("asta_fb_opening", 0.52F, 0.0, false);
         case "inside_edge" -> new AstaSkillRules.CueSound("asta_fb_opening", 0.4F, 0.0, false);
         case "all_five" -> new AstaSkillRules.CueSound("asta_fb_fifth", 0.9F, 0.0, false);
         case "heavy_last_stroke" -> new AstaSkillRules.CueSound("asta_fb_heavy", 0.85F, 0.0, false);
         case "breaking_point", "bulls_pincer" -> new AstaSkillRules.CueSound("asta_fb_mark", 1.0F, 0.0, false);
         case "braced_wrists" -> new AstaSkillRules.CueSound("asta_fb_braced", 0.65F, 0.0, false);
         case "narrow_guard" -> new AstaSkillRules.CueSound("asta_fb_narrow", 0.45F, 0.0, false);
         case "quiet_breathing" -> new AstaSkillRules.CueSound("asta_fb_breath", 0.8F, 0.0, true);
         case "hold_the_flat" -> new AstaSkillRules.CueSound("asta_fb_flat", 0.5F, 0.0, true);
         default -> null;
      };
   }

   private static int wholeFrom(double tick) {
      return (int)Math.ceil(tick - 1.0E-6);
   }

   private static AstaSkillRules.CueEntry cue(String subject, String kind, double tick, int ticks, boolean own) {
      int from = wholeFrom(tick);
      return new AstaSkillRules.CueEntry(subject, kind, tick, from, from + ticks, own);
   }

   public static List<AstaSkillRules.CueEntry> withCueEvents(List<AstaSkillRules.CueEntry> existing, List<AstaSkillRules.CueEntry> added) {
      List<AstaSkillRules.CueEntry> out = new ArrayList<>(existing.size() + added.size());
      out.addAll(existing);
      out.addAll(added);
      return out;
   }

   public static List<AstaSkillRules.CueEntry> cuesAt(List<AstaSkillRules.CueEntry> list, int tick) {
      List<AstaSkillRules.CueEntry> out = new ArrayList<>();

      for (AstaSkillRules.CueEntry e : list) {
         if (e.activeAt(tick)) {
            out.add(e);
         }
      }

      return out;
   }

   public static AstaSkillRules.SwordResult onSwordEvent(
      @Nullable SkillBuild build, AstaSkillRules.Memory memory, AstaSkillRules.SwordEvent ev, String wielderId
   ) {
      if (!asta(build)) {
         return AstaSkillRules.SwordResult.NONE;
      } else {
         double bonusHp = 0.0;
         int fractureTicks = 0;
         int strainShed = 0;
         boolean openingBonus = false;
         boolean flankBonus = false;
         boolean stringComplete = false;
         boolean heavyFinisher = false;
         boolean breakingPoint = false;
         boolean stringShed = false;
         boolean markExtended = false;
         boolean pincer = false;
         if (active(build, "opening_cut") && ev.hit() && ev.sword() && !ev.blocked()) {
            Double last = memory.openingLastTick.put(ev.target() == null ? "" : ev.target(), ev.tick());
            if (ev.standing() && ev.hostile() && (last == null || ev.tick() - last >= 200.0)) {
               openingBonus = true;
               bonusHp++;
            }
         }

         if (active(build, "stubborn_mark") && ev.hit() && ev.melee() && ev.marked()) {
            markExtended = true;
            fractureTicks += 24;
         }

         if (active(build, "inside_edge") && ev.flankFollowup() && !Objects.equals(memory.insideLunge, ev.lungeId())) {
            memory.insideLunge = ev.lungeId();
            if (ev.hit()) {
               flankBonus = true;
               bonusHp++;
            }
         }

         if (active(build, "all_five") && ev.standingSword()) {
            boolean chained = memory.allFiveChain.inOrder(ev);
            if (chained && ev.hostile() && ev.step() == 4) {
               stringComplete = true;
               bonusHp += 2.25;
            }
         }

         if (active(build, "breaking_point") && ev.fifthLands() && ev.marks() >= 3) {
            breakingPoint = true;
            bonusHp += 3.0;
         }

         if (active(build, "bulls_pincer")
            && ev.hit()
            && ev.flankFollowup()
            && !ev.blocked()
            && ev.allyDistance() <= 3.0
            && !Objects.equals(memory.pincerLunge, ev.lungeId())) {
            memory.pincerLunge = ev.lungeId();
            pincer = true;
            bonusHp += 2.5;
         }

         if (active(build, "swing_through_it") && ev.fifthLands() && !ev.burnout() && !Objects.equals(memory.swingString, ev.stringId())) {
            memory.swingString = ev.stringId();
            stringShed = true;
            strainShed += 15;
         }

         if (active(build, "heavy_last_stroke") && ev.standingSword()) {
            boolean chained = memory.heavyChain.inOrder(ev);
            if (ev.hit()) {
               if (ev.step() == 0) {
                  bonusHp -= 2.0;
               } else if (chained && ev.step() == 4) {
                  heavyFinisher = true;
                  bonusHp += 4.5;
               }
            }
         }

         List<AstaSkillRules.CueEntry> cues = new ArrayList<>();
         String targetId = ev.target() == null ? wielderId : ev.target();
         double t = ev.tick();
         if (openingBonus) {
            cues.add(cue(targetId, "opening_cut", t, 10, false));
         }

         if (flankBonus) {
            cues.add(cue(targetId, "inside_edge", t, 10, false));
         }

         if (stringComplete) {
            cues.add(cue(targetId, "all_five", t, 10, false));
         }

         if (heavyFinisher) {
            cues.add(cue(targetId, "heavy_last_stroke", t, 10, false));
         }

         if (breakingPoint) {
            cues.add(cue(targetId, "breaking_point", t, 9, false));
         }

         if (stringShed) {
            cues.add(cue(wielderId, "swing_through_it", t, 10, true));
         }

         if (markExtended) {
            cues.add(cue(targetId, "stubborn_mark", t, 9, true));
         }

         if (pincer) {
            cues.add(cue(targetId, "bulls_pincer", t, 9, false));
         }

         if (ev.reachUsed()) {
            cues.add(cue(targetId, "no_escape", t, 10, false));
         }

         return new AstaSkillRules.SwordResult(
            bonusHp,
            fractureTicks,
            strainShed,
            openingBonus,
            flankBonus,
            stringComplete,
            heavyFinisher,
            breakingPoint,
            stringShed,
            markExtended,
            pincer,
            List.copyOf(cues)
         );
      }
   }

   public static double swordReachBonus(@Nullable SkillBuild build, int marks) {
      return active(build, "no_escape") && marks >= 1 ? 0.5 : 0.0;
   }

   public static AstaSkillRules.LungeArriveResult onLungeArrive(
      @Nullable SkillBuild build, AstaSkillRules.Memory memory, double tick, String target, long lungeId, boolean connected, int marks
   ) {
      if (active(build, "branded_flank") && connected && marks >= 1 && !Objects.equals(memory.brandedLunge, lungeId)) {
         memory.brandedLunge = lungeId;
         return new AstaSkillRules.LungeArriveResult(2.0, List.of(cue(target, "branded_flank", tick, 9, false)));
      } else {
         return AstaSkillRules.LungeArriveResult.NONE;
      }
   }

   public static AstaSkillRules.HitTakenResult onHitTaken(
      @Nullable SkillBuild build, AstaSkillRules.Memory memory, AstaSkillRules.HitTakenEvent ev, String wielderId
   ) {
      if (!asta(build)) {
         return AstaSkillRules.HitTakenResult.NONE;
      } else {
         double chipPoints = 0.0;
         int strainShed = 0;
         boolean braced = false;
         boolean narrow = false;
         boolean steadyShed = false;
         if (active(build, "braced_wrists")
            && ev.guarded()
            && ev.physical()
            && ev.frontal()
            && !ev.parry()
            && ev.hasGuardRaisedAt()
            && (Double.isNaN(memory.lastGuardRaisedAt) || memory.lastGuardRaisedAt != ev.guardRaisedAt())) {
            memory.lastGuardRaisedAt = ev.guardRaisedAt();
            if (ev.tick() >= memory.bracedReadyAt) {
               memory.bracedReadyAt = ev.tick() + 100.0;
               braced = true;
               chipPoints += 12.0;
            }
         }

         if (active(build, "steady_blade") && braced && !ev.burnout()) {
            steadyShed = true;
            strainShed += 20;
         }

         if (active(build, "narrow_guard") && braced) {
            narrow = true;
            chipPoints += 6.0;
         }

         List<AstaSkillRules.CueEntry> cues = new ArrayList<>();
         if (braced) {
            cues.add(cue(wielderId, "braced_wrists", ev.tick(), 10, false));
         }

         if (narrow) {
            cues.add(cue(wielderId, "narrow_guard", ev.tick(), 10, false));
         }

         if (steadyShed) {
            cues.add(cue(wielderId, "steady_blade", ev.tick(), 10, true));
         }

         return new AstaSkillRules.HitTakenResult(chipPoints, strainShed, braced, narrow, steadyShed, List.copyOf(cues));
      }
   }

   public static double physicalGuardDegrees(double baseDegrees, @Nullable SkillBuild build) {
      return baseDegrees - (active(build, "narrow_guard") ? 20.0 : 0.0);
   }

   public static double guardChipFraction(double chipPoints, double baseFraction) {
      return Math.max(0.0, baseFraction - chipPoints / 100.0);
   }

   public static double guardChip(double damage, double chipPoints, double baseFraction) {
      return damage * guardChipFraction(chipPoints, baseFraction);
   }

   public static double guardChip(double damage, AstaSkillRules.HitTakenResult result) {
      return guardChip(damage, result.chipPoints(), 0.25);
   }

   @Nullable
   public static Double bracedCooldownLeft(@Nullable SkillBuild build, AstaSkillRules.Memory memory, double tick) {
      if (!active(build, "braced_wrists")) {
         return null;
      } else {
         double ready = Double.isFinite(memory.bracedReadyAt) ? memory.bracedReadyAt : 0.0;
         return Math.max(0.0, ready - tick);
      }
   }

   public static double shedStrain(double heat, int strainShed, boolean burnout) {
      return burnout ? heat : Math.max(0.0, heat - strainShed);
   }

   public static AstaSkillRules.StrainBeforeResult onStrainCutBefore(@Nullable SkillBuild build, double tick, int piece, int normalCost, String wielderId) {
      return piece >= 1 && active(build, "hold_the_flat")
         ? new AstaSkillRules.StrainBeforeResult(0, true, List.of(cue(wielderId, "hold_the_flat", tick, 8, true)))
         : new AstaSkillRules.StrainBeforeResult(normalCost, false, List.of());
   }

   public static AstaSkillRules.StrainAfterResult onStrainCutAfter(@Nullable SkillBuild build, double tick, boolean heavy, boolean burnout, String wielderId) {
      return !heavy && !burnout && active(build, "quiet_breathing")
         ? new AstaSkillRules.StrainAfterResult(20, true, List.of(cue(wielderId, "quiet_breathing", tick, 10, true)))
         : new AstaSkillRules.StrainAfterResult(0, false, List.of());
   }

   public static AstaSkillRules.DashCutResult onDashCut(
      @Nullable SkillBuild build, AstaSkillRules.Memory memory, double tick, long lungeId, boolean burnout, String wielderId
   ) {
      if (active(build, "cut_through") && !burnout) {
         if (!Objects.equals(memory.cutThroughLunge, lungeId)) {
            memory.cutThroughLunge = lungeId;
            memory.cutThroughCuts = 0;
         }

         if (memory.cutThroughCuts >= 1) {
            return AstaSkillRules.DashCutResult.NONE;
         } else {
            memory.cutThroughCuts++;
            return new AstaSkillRules.DashCutResult(true, 10, List.of(cue(wielderId, "cut_through", tick, 10, true)));
         }
      } else {
         return AstaSkillRules.DashCutResult.NONE;
      }
   }

   public static double deflectReturnDamage(double originalDamage, double returnFraction, double returnCap, @Nullable SkillBuild build) {
      boolean swatted = active(build, "swatted_back");
      return Math.min(swatted ? 18.75 : returnCap, originalDamage * returnFraction * (swatted ? 1.25 : 1.0));
   }

   public static double fractureUntil(int baseDurationTicks, @Nullable Double currentUntil, double tick, boolean marked, int fractureTicks) {
      double base = marked ? tick + baseDurationTicks : (currentUntil != null ? currentUntil : tick);
      return base + fractureTicks;
   }

   public static double hudK(double at, double show, double tick) {
      return !(tick < at) && !(tick >= at + show) && !(show <= 0.0) ? 1.0 - (tick - at) / show : Double.NaN;
   }

   public static double lungeProgress(AstaSkillRules.HiltLunge l, double tick) {
      double u = Math.max(0.0, Math.min(1.0, (tick - l.launchTicks()) / (l.arriveTicks() - l.launchTicks())));
      return u * u * (3.0 - 2.0 * u);
   }

   public static double lungeLimit(AstaSkillRules.HiltParams p, AstaSkillRules.HiltLunge l, double wall, double ledge) {
      return Math.max(0.0, Math.min(l.travelBlocks(), Math.min(wall - p.reachBlocks(), ledge - l.edgeBlocks())));
   }

   public static double lungeExtent(AstaSkillRules.HiltParams p, AstaSkillRules.HiltLunge l, double wall, double ledge) {
      double limit = lungeLimit(p, l, wall, ledge);
      return limit + hiltBox(p, wall - limit).reach();
   }

   private static boolean inHiltLane(AstaSkillRules.HiltParams p, double[] local, AstaSkillRules.HiltBody body) {
      return Math.abs(local[0]) <= p.halfWidthBlocks() + body.half() && local[1] <= p.heightBlocks() && local[1] + body.height() >= 0.0;
   }

   public static boolean hiltDodgeSaves(long dodgeAge) {
      return dodgeAge >= 5L;
   }

   public static AstaSkillRules.HiltLungeStep lungeTickMinecraft(
      AstaSkillRules.HiltParams p,
      AstaSkillRules.HiltLunge l,
      double travelled,
      double tick,
      float yRotDeg,
      double wall,
      double ledge,
      List<AstaSkillRules.HiltTarget> worldOffsets
   ) {
      List<AstaSkillRules.HiltTarget> live = new ArrayList<>();
      double room = Math.min(wall - p.reachBlocks(), ledge - l.edgeBlocks());

      for (AstaSkillRules.HiltTarget t : worldOffsets) {
         if (t.hostile() && t.visible()) {
            live.add(t);
            double[] local = committedMinecraft(yRotDeg, t.x(), t.y(), t.z());
            if (inHiltLane(p, local, t.body()) && -local[2] + t.body().half() >= 0.0) {
               room = Math.min(room, -local[2] - t.body().half() - l.standBlocks());
            }
         }
      }

      double step = Math.max(0.0, Math.min(Math.min(l.travelBlocks() * lungeProgress(l, tick) - travelled, room), l.stepBlocks()));
      AstaSkillRules.HiltOutcome outcome = null;
      if (tick >= p.contactTicks()) {
         double rad = Math.toRadians(yRotDeg);
         double fx = -Math.sin(rad);
         double fz = Math.cos(rad);
         List<AstaSkillRules.HiltTarget> shifted = new ArrayList<>(live.size());

         for (AstaSkillRules.HiltTarget tx : live) {
            shifted.add(new AstaSkillRules.HiltTarget(tx.id(), tx.x() - fx * step, tx.y(), tx.z() - fz * step, tx.hostile(), tx.visible(), tx.body()));
         }

         outcome = resolveHiltCheckMinecraft(p, yRotDeg, wall - step, shifted);
      }

      return new AstaSkillRules.HiltLungeStep(step, travelled + step, outcome);
   }

   @Nullable
   public static AstaSkillRules.HiltParams hiltCheckParams(@Nullable SkillBuild build) {
      return !active(build, "hilt_check") ? null : new AstaSkillRules.HiltParams(2.0, 0.6, 4, 1.25, 0.35, 1.4, 10, 20, 160, 0);
   }

   public static AstaSkillRules.HiltBox hiltBox(AstaSkillRules.HiltParams p, double wallDistance) {
      return new AstaSkillRules.HiltBox(Math.max(0.0, Math.min(p.reachBlocks(), wallDistance)), p.halfWidthBlocks(), p.heightBlocks());
   }

   public static boolean boxHitsBody(AstaSkillRules.HiltBox box, double x, double y, double z, AstaSkillRules.HiltBody body) {
      return box.reach() > 0.0
         && Math.abs(x) <= box.halfWidth() + body.half()
         && -z + body.half() >= 0.0
         && -z - body.half() <= box.reach()
         && y <= box.height()
         && y + body.height() >= 0.0;
   }

   public static double[] committed(double yawRad, double x, double y, double z) {
      double c = Math.cos(yawRad);
      double s = Math.sin(yawRad);
      return new double[]{c * x - s * z, y, s * x + c * z};
   }

   public static double[] committedMinecraft(float yRotDeg, double dx, double dy, double dz) {
      double rad = Math.toRadians(yRotDeg);
      double fx = -Math.sin(rad);
      double fz = Math.cos(rad);
      double rx = -Math.cos(rad);
      double rz = -Math.sin(rad);
      double localX = dx * rx + dz * rz;
      double localForward = dx * fx + dz * fz;
      return new double[]{localX, dy, -localForward};
   }

   public static double hiltAimTick(double tick) {
      return Math.min(tick, 5.0);
   }

   public static AstaSkillRules.HiltOutcome resolveHiltCheck(
      AstaSkillRules.HiltParams p, double yawRad, double wallDistance, List<AstaSkillRules.HiltTarget> targets
   ) {
      AstaSkillRules.HiltBox box = hiltBox(p, wallDistance);
      Integer bestId = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (AstaSkillRules.HiltTarget t : targets) {
         if (t.hostile() && t.visible()) {
            double[] local = committed(yawRad, t.x(), t.y(), t.z());
            if (boxHitsBody(box, local[0], local[1], local[2], t.body())) {
               double d = Math.hypot(local[0], local[2]);
               if (bestId == null || d < bestDist - 1.0E-9 || Math.abs(d - bestDist) <= 1.0E-9 && t.id() < bestId) {
                  bestId = t.id();
                  bestDist = d;
               }
            }
         }
      }

      boolean terrain = bestId == null && wallDistance <= p.reachBlocks();
      double[] dir = bestId != null ? new double[]{-Math.sin(yawRad), 0.0, -Math.cos(yawRad)} : null;
      AstaSkillRules.HiltPush push = bestId != null ? new AstaSkillRules.HiltPush(p.pushBlocks(), p.pushTicks(), dir) : null;
      return new AstaSkillRules.HiltOutcome(bestId, bestId != null ? p.damageHp() : 0.0, push, terrain, p.cooldownTicks());
   }

   public static AstaSkillRules.HiltOutcome resolveHiltCheckMinecraft(
      AstaSkillRules.HiltParams p, float yRotDeg, double wallDistance, List<AstaSkillRules.HiltTarget> worldOffsets
   ) {
      AstaSkillRules.HiltBox box = hiltBox(p, wallDistance);
      Integer bestId = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (AstaSkillRules.HiltTarget t : worldOffsets) {
         if (t.hostile() && t.visible()) {
            double[] local = committedMinecraft(yRotDeg, t.x(), t.y(), t.z());
            if (boxHitsBody(box, local[0], local[1], local[2], t.body())) {
               double d = Math.hypot(local[0], local[2]);
               if (bestId == null || d < bestDist - 1.0E-9 || Math.abs(d - bestDist) <= 1.0E-9 && t.id() < bestId) {
                  bestId = t.id();
                  bestDist = d;
               }
            }
         }
      }

      boolean terrain = bestId == null && wallDistance <= p.reachBlocks();
      double rad = Math.toRadians(yRotDeg);
      double[] dir = bestId != null ? new double[]{-Math.sin(rad), 0.0, Math.cos(rad)} : null;
      AstaSkillRules.HiltPush push = bestId != null ? new AstaSkillRules.HiltPush(p.pushBlocks(), p.pushTicks(), dir) : null;
      return new AstaSkillRules.HiltOutcome(bestId, bestId != null ? p.damageHp() : 0.0, push, terrain, p.cooldownTicks());
   }

   public static double hiltPushAt(@Nullable AstaSkillRules.HiltPush push, double since) {
      return push == null ? 0.0 : push.blocks() * Math.max(0.0, Math.min(1.0, since / push.ticks()));
   }

   public static AstaSkillRules.HiltHitResult onHiltHit(
      @Nullable SkillBuild build, AstaSkillRules.Memory memory, double tick, String target, long castId, boolean confirmed, int marks, String wielderId
   ) {
      if (asta(build) && confirmed) {
         double bonusHp = 0.0;
         int cut = 0;
         List<AstaSkillRules.CueEntry> cues = new ArrayList<>();
         if (active(build, "marking_hilt") && marks > 0) {
            bonusHp = Math.min(3.0, marks * 1.0);
            cues.add(cue(target, "marking_hilt", tick, 9, false));
         }

         if (active(build, "again_and_again") && marks >= 1 && !Objects.equals(memory.againCast, castId)) {
            memory.againCast = castId;
            cut = 60;
            cues.add(cue(wielderId, "again_and_again", tick, 10, true));
         }

         return new AstaSkillRules.HiltHitResult(bonusHp, cut, List.copyOf(cues));
      } else {
         return AstaSkillRules.HiltHitResult.NONE;
      }
   }

   private static final class ChainState {
      long stringId;
      @Nullable
      String target;
      int next = -1;

      void reset() {
         this.stringId = 0L;
         this.target = null;
         this.next = -1;
      }

      void copyFrom(AstaSkillRules.ChainState other) {
         this.stringId = other.stringId;
         this.target = other.target;
         this.next = other.next;
      }

      boolean inOrder(AstaSkillRules.SwordEvent ev) {
         if (ev.hit()
            && !ev.blocked()
            && (ev.step() == 0 || this.stringId == ev.stringId() && Objects.equals(this.target, ev.target()) && this.next == ev.step())) {
            if (ev.step() == 0) {
               this.stringId = ev.stringId();
               this.target = ev.target();
            }

            this.next = ev.step() + 1;
            return true;
         } else {
            this.next = -1;
            return false;
         }
      }
   }

   public record CueEntry(String subjectId, String kind, double at, int from, int until, boolean own) {
      public boolean activeAt(int tick) {
         return tick >= this.from && tick < this.until;
      }
   }

   public record CueSound(String sound, float gain, double offsetTicks, boolean own) {
   }

   public record DashCutResult(boolean cut, int cost, List<AstaSkillRules.CueEntry> cues) {
      public static final AstaSkillRules.DashCutResult NONE = new AstaSkillRules.DashCutResult(false, 0, List.of());
   }

   public record HiltBody(double half, double height) {
   }

   public record HiltBox(double reach, double halfWidth, double height) {
   }

   public record HiltHitResult(double bonusHp, int cooldownCutTicks, List<AstaSkillRules.CueEntry> cues) {
      public static final AstaSkillRules.HiltHitResult NONE = new AstaSkillRules.HiltHitResult(0.0, 0, List.of());
   }

   public record HiltLunge(
      double travelBlocks, double launchTicks, double arriveTicks, double stepBlocks, int activeTicks, double standBlocks, double edgeBlocks
   ) {
      public static final AstaSkillRules.HiltLunge DEFAULT = new AstaSkillRules.HiltLunge(2.25, 6.0, 9.5, 0.95, 2, 1.2, 0.3);

      public static AstaSkillRules.HiltLunge fromMove() {
         try {
            JsonObject json = CloverMoveDef.load("asta_hilt_check").json();
            if (json.has("hiltCheck") && json.getAsJsonObject("hiltCheck").has("lunge")) {
               JsonObject l = json.getAsJsonObject("hiltCheck").getAsJsonObject("lunge");
               return new AstaSkillRules.HiltLunge(
                  l.has("travel_blocks") ? l.get("travel_blocks").getAsDouble() : DEFAULT.travelBlocks,
                  l.has("launch_ticks") ? l.get("launch_ticks").getAsDouble() : DEFAULT.launchTicks,
                  l.has("arrive_ticks") ? l.get("arrive_ticks").getAsDouble() : DEFAULT.arriveTicks,
                  l.has("step_blocks") ? l.get("step_blocks").getAsDouble() : DEFAULT.stepBlocks,
                  l.has("active_ticks") ? l.get("active_ticks").getAsInt() : DEFAULT.activeTicks,
                  l.has("stand_blocks") ? l.get("stand_blocks").getAsDouble() : DEFAULT.standBlocks,
                  l.has("edge_blocks") ? l.get("edge_blocks").getAsDouble() : DEFAULT.edgeBlocks
               );
            }
         } catch (Exception var2) {
         }

         return DEFAULT;
      }
   }

   public record HiltLungeStep(double step, double travelled, @Nullable AstaSkillRules.HiltOutcome outcome) {
   }

   public record HiltOutcome(@Nullable Integer hitId, double damageHp, @Nullable AstaSkillRules.HiltPush push, boolean terrain, int cooldownTicks) {
      public boolean hit() {
         return this.hitId != null;
      }
   }

   public record HiltParams(
      double damageHp,
      double pushBlocks,
      int pushTicks,
      double reachBlocks,
      double halfWidthBlocks,
      double heightBlocks,
      int contactTicks,
      int endTicks,
      int cooldownTicks,
      int manaCost
   ) {
   }

   public record HiltPush(double blocks, int ticks, double[] dir) {
   }

   public record HiltTarget(int id, double x, double y, double z, boolean hostile, boolean visible, AstaSkillRules.HiltBody body) {
      public HiltTarget(int id, double x, double y, double z, boolean hostile, boolean visible) {
         this(id, x, y, z, hostile, visible, AstaSkillRules.DEFAULT_BODY);
      }
   }

   public record HitTakenEvent(
      double tick, boolean guarded, boolean physical, boolean frontal, boolean parry, boolean hasGuardRaisedAt, double guardRaisedAt, boolean burnout
   ) {
   }

   public record HitTakenResult(double chipPoints, int strainShed, boolean braced, boolean narrow, boolean steadyShed, List<AstaSkillRules.CueEntry> cues) {
      public static final AstaSkillRules.HitTakenResult NONE = new AstaSkillRules.HitTakenResult(0.0, 0, false, false, false, List.of());
   }

   public record LungeArriveResult(double bonusHp, List<AstaSkillRules.CueEntry> cues) {
      public static final AstaSkillRules.LungeArriveResult NONE = new AstaSkillRules.LungeArriveResult(0.0, List.of());
   }

   public static final class Memory {
      private final Map<String, Double> openingLastTick = new HashMap<>();
      private final AstaSkillRules.ChainState allFiveChain = new AstaSkillRules.ChainState();
      private final AstaSkillRules.ChainState heavyChain = new AstaSkillRules.ChainState();
      private double lastGuardRaisedAt = Double.NaN;
      private double bracedReadyAt = Double.NEGATIVE_INFINITY;
      @Nullable
      private Long insideLunge;
      @Nullable
      private Long pincerLunge;
      @Nullable
      private Long swingString;
      @Nullable
      private Long brandedLunge;
      @Nullable
      private Long cutThroughLunge;
      private int cutThroughCuts;
      @Nullable
      private Long againCast;

      public void clear() {
         this.openingLastTick.clear();
         this.allFiveChain.reset();
         this.heavyChain.reset();
         this.lastGuardRaisedAt = Double.NaN;
         this.bracedReadyAt = Double.NEGATIVE_INFINITY;
         this.insideLunge = null;
         this.pincerLunge = null;
         this.swingString = null;
         this.brandedLunge = null;
         this.cutThroughLunge = null;
         this.cutThroughCuts = 0;
         this.againCast = null;
      }

      public AstaSkillRules.Memory copy() {
         AstaSkillRules.Memory out = new AstaSkillRules.Memory();
         out.openingLastTick.putAll(this.openingLastTick);
         out.allFiveChain.copyFrom(this.allFiveChain);
         out.heavyChain.copyFrom(this.heavyChain);
         out.lastGuardRaisedAt = this.lastGuardRaisedAt;
         out.bracedReadyAt = this.bracedReadyAt;
         out.insideLunge = this.insideLunge;
         out.pincerLunge = this.pincerLunge;
         out.swingString = this.swingString;
         out.brandedLunge = this.brandedLunge;
         out.cutThroughLunge = this.cutThroughLunge;
         out.cutThroughCuts = this.cutThroughCuts;
         out.againCast = this.againCast;
         return out;
      }

      public void syncBracedReadyAt(double readyAtTick) {
         if (Double.isFinite(readyAtTick) && readyAtTick > this.bracedReadyAt) {
            this.bracedReadyAt = readyAtTick;
         }
      }

      public double bracedReadyAt() {
         return this.bracedReadyAt;
      }

      public void pruneOldOpeningTargets(double nowTick) {
         if (this.openingLastTick.size() > 64) {
            this.openingLastTick.values().removeIf(last -> nowTick - last >= 200.0);
         }
      }
   }

   public record StrainAfterResult(int recoveryEarlyTicks, boolean earlyRecovery, List<AstaSkillRules.CueEntry> cues) {
   }

   public record StrainBeforeResult(int cost, boolean reducedCost, List<AstaSkillRules.CueEntry> cues) {
   }

   public record SwordEvent(
      boolean hit,
      double tick,
      @Nullable String target,
      boolean hostile,
      boolean sword,
      boolean standing,
      boolean m1,
      boolean melee,
      int step,
      long stringId,
      boolean blocked,
      int marks,
      boolean marked,
      boolean flankFollowup,
      long lungeId,
      double allyDistance,
      boolean burnout,
      boolean reachUsed
   ) {
      public boolean standingSword() {
         return this.sword && this.standing && this.step >= 0;
      }

      boolean fifthLands() {
         return this.hit && this.sword && this.standing && this.step == 4 && this.hostile && !this.blocked;
      }
   }

   public record SwordResult(
      double bonusHp,
      int fractureTicks,
      int strainShed,
      boolean openingBonus,
      boolean flankBonus,
      boolean stringComplete,
      boolean heavyFinisher,
      boolean breakingPoint,
      boolean stringShed,
      boolean markExtended,
      boolean pincer,
      List<AstaSkillRules.CueEntry> cues
   ) {
      public static final AstaSkillRules.SwordResult NONE = new AstaSkillRules.SwordResult(
         0.0, 0, 0, false, false, false, false, false, false, false, false, List.of()
      );

      public double strikeHp(int step, boolean landed, boolean blocked) {
         return landed && !blocked && step >= 0 && step < AstaSkillRules.SWORD_STRING_HP.length
            ? Math.max(0.0, AstaSkillRules.SWORD_STRING_HP[step] + this.bonusHp)
            : 0.0;
      }
   }
}
