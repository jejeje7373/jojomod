package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class MimosaSkillRules {
   public static final String BOOK = "mimosa";
   public static final double EPS = 1.0E-9;
   public static final int SKILL_CUE_TICKS = 30;
   public static final String HOOK_TOUCH_HEAL = "touch_heal";
   public static final String HOOK_TOUCH_CHANNEL = "touch_channel";
   public static final String HOOK_SHARED_SAP = "mimosa_shared_sap";
   public static final String HOOK_GARDENERS_PACE = "mimosa_gardeners_pace";
   public static final String HOOK_TRUTH_BLOOM = "truth_bloom";
   public static final String HOOK_STRANGLING_ROOTS = "mimosa_strangling_roots";
   public static final String HOOK_WILTING_BLOOM = "mimosa_wilting_bloom";
   public static final String HOOK_FIELD_HEAL = "field_heal";
   public static final String HOOK_FIELD_DAMAGE = "field_damage";
   public static final String HOOK_FIELD_CONTACT = "field_contact";
   public static final String HOOK_BITTER_POLLEN = "mimosa_bitter_pollen";
   public static final String HOOK_GUIDEPOST_HEAL = "guidepost_heal";
   public static final String HOOK_HEAVY_POLLEN = "mimosa_heavy_pollen";
   public static final String HOOK_POLLEN_BURST = "mimosa_pollen_burst";
   public static final List<String> HOOKS = List.of(
      "touch_heal",
      "touch_channel",
      "mimosa_shared_sap",
      "mimosa_gardeners_pace",
      "truth_bloom",
      "mimosa_strangling_roots",
      "mimosa_wilting_bloom",
      "field_heal",
      "field_damage",
      "field_contact",
      "mimosa_bitter_pollen",
      "guidepost_heal",
      "mimosa_heavy_pollen",
      "mimosa_pollen_burst"
   );
   public static final String CUE_BITTER_POLLEN_DUST = "bitter_pollen_dust";
   public static final String CUE_POLLEN_BLOOM_DUST = "pollen_bloom_dust";
   public static final String FIRST_PETAL = "first_petal";
   public static final String SEED_SCRATCH = "seed_scratch";
   public static final String WALK_BESIDE_ME = "walk_beside_me";
   public static final String BITTER_POLLEN = "bitter_pollen";
   public static final String SIX_PETALS = "six_petals";
   public static final String BURR_AT_THE_HEM = "burr_at_the_hem";
   public static final String TENDER_HANDS = "tender_hands";
   public static final String GARDENERS_PACE = "gardeners_pace";
   public static final String STAY_WITH_ME = "stay_with_me";
   public static final String ROOT_AFTER_RAIN = "root_after_rain";
   public static final String CLOSE_ENOUGH = "close_enough";
   public static final String STRANGLING_ROOTS = "strangling_roots";
   public static final String FIND_THE_PATIENT = "find_the_patient";
   public static final String WILTING_BLOOM = "wilting_bloom";
   public static final String LITTLE_WAYSIDE_BLOOM = "little_wayside_bloom";
   public static final String HEAVY_POLLEN = "heavy_pollen";
   public static final String SHARED_SAP = "shared_sap";
   public static final String POLLEN_BURST = "pollen_burst";
   public static final String ONE_PATIENT = "one_patient";
   public static final String BRIAR_MOUTH = "briar_mouth";
   private static final List<String> FIELD_SOUND_NODES = List.of("first_petal", "six_petals", "seed_scratch", "burr_at_the_hem");
   private static final List<String> GUIDEPOST_SOUND_NODES = List.of("little_wayside_bloom");
   private static final List<String> TOUCH_SOUND_NODES = List.of("tender_hands", "stay_with_me", "one_patient");
   private static final List<String> TRUTH_SOUND_NODES = List.of("root_after_rain", "briar_mouth");
   private static final List<MimosaSkillRules.EffectEntry> EFFECTS = loadEffects();

   private MimosaSkillRules() {
   }

   private static List<MimosaSkillRules.EffectEntry> loadEffects() {
      SkillTreeDef.Tree tree = Objects.requireNonNull(SkillTrees.get("mimosa"), "Missing skill tree: mimosa");
      List<MimosaSkillRules.EffectEntry> out = new ArrayList<>();

      for (SkillTreeDef.Node node : tree.nodes()) {
         for (SkillTreeDef.Effect effect : node.effects()) {
            out.add(new MimosaSkillRules.EffectEntry(node.id(), effect.hook(), effect.params()));
         }
      }

      return List.copyOf(out);
   }

   public static boolean applicable(@Nullable SkillBuild build) {
      return build != null && !build.isEmpty() && (build.book().isEmpty() || "mimosa".equals(build.book()));
   }

   private static List<MimosaSkillRules.EffectEntry> activeEffects(@Nullable SkillBuild build, String hook) {
      if (!applicable(build)) {
         return List.of();
      } else {
         List<MimosaSkillRules.EffectEntry> out = new ArrayList<>();

         for (MimosaSkillRules.EffectEntry e : EFFECTS) {
            if (e.hook().equals(hook) && build.active(e.nodeId())) {
               out.add(e);
            }
         }

         return out;
      }
   }

   @Nullable
   private static MimosaSkillRules.EffectEntry leafOf(@Nullable SkillBuild build, String hook, String nodeId) {
      if (applicable(build) && build.active(nodeId)) {
         for (MimosaSkillRules.EffectEntry e : EFFECTS) {
            if (e.hook().equals(hook) && e.nodeId().equals(nodeId)) {
               return e;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static boolean any(@Nullable SkillBuild build, String hook) {
      if (!applicable(build)) {
         return false;
      } else {
         for (MimosaSkillRules.EffectEntry e : EFFECTS) {
            if (e.hook().equals(hook) && build.active(e.nodeId())) {
               return true;
            }
         }

         return false;
      }
   }

   private static double sum(@Nullable SkillBuild build, String hook, String key) {
      double total = 0.0;

      for (MimosaSkillRules.EffectEntry e : activeEffects(build, hook)) {
         if (e.has(key)) {
            total += e.param(key, 0.0);
         }
      }

      return total;
   }

   private static double max(@Nullable SkillBuild build, String hook, String key, double base) {
      double best = base;

      for (MimosaSkillRules.EffectEntry e : activeEffects(build, hook)) {
         if (e.has(key)) {
            best = Math.max(best, e.param(key, base));
         }
      }

      return best;
   }

   public static MimosaSkillRules.PulseBonus fieldLeaves(@Nullable SkillBuild build, int completedPulses, String... hooks) {
      double bonus = 0.0;
      List<String> nodes = new ArrayList<>(2);

      for (String hook : hooks) {
         for (MimosaSkillRules.EffectEntry e : activeEffects(build, hook)) {
            double hp = e.param("bonus_hp", 0.0);
            int pulses = (int)Math.round(e.param("pulses", 1.0));
            if (!(hp <= 0.0) && completedPulses == pulses - 1) {
               bonus += hp;
               nodes.add(e.nodeId());
            }
         }
      }

      return nodes.isEmpty() ? MimosaSkillRules.PulseBonus.NONE : new MimosaSkillRules.PulseBonus(bonus, List.copyOf(nodes));
   }

   @Nullable
   public static MimosaSkillRules.SwiftSpec fieldSwift(@Nullable SkillBuild build) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "field_contact", "walk_beside_me");
      return e == null ? null : new MimosaSkillRules.SwiftSpec(e.param("walk_pct", 0.0) / 100.0, (int)Math.round(e.param("duration_ticks", 0.0)));
   }

   public static MimosaSkillRules.SwiftState applySwift(double currentAmount, long currentUntil, long now, MimosaSkillRules.SwiftSpec spec) {
      double active = now < currentUntil ? currentAmount : 0.0;
      return new MimosaSkillRules.SwiftState(Math.max(spec.speedBoost(), active), now + spec.durationTicks());
   }

   @Nullable
   public static MimosaSkillRules.Dust bitterPollen(@Nullable SkillBuild build) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "mimosa_bitter_pollen", "bitter_pollen");
      return e == null ? null : new MimosaSkillRules.Dust((int)Math.round(e.param("duration_ticks", 0.0)), e.param("bonus_hp", 0.0));
   }

   public static CloverMimosaKit.Window truthWindow(@Nullable SkillBuild build, CloverMimosaKit.Window base) {
      if (!(base.factor() <= 0.0) && !base.held() && any(build, "mimosa_gardeners_pace")) {
         double factor = max(build, "mimosa_gardeners_pace", "walk_pct", base.factor() * 100.0) / 100.0;
         return new CloverMimosaKit.Window(base.from(), base.to(), factor, base.held());
      } else {
         return base;
      }
   }

   @Nullable
   public static String truthMotionCue(@Nullable SkillBuild build, CloverMimosaKit.Window base, long age) {
      CloverMimosaKit.Window w = truthWindow(build, base);
      return !w.equals(base) && age >= w.from() && age < w.to() ? "gardeners_pace" : null;
   }

   public static int strangleTicks(@Nullable SkillBuild build, boolean inOwnField) {
      return inOwnField ? (int)Math.round(sum(build, "mimosa_strangling_roots", "bind_add_ticks")) : 0;
   }

   @Nullable
   public static MimosaSkillRules.Mark wiltingBloom(@Nullable SkillBuild build, long now) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "mimosa_wilting_bloom", "wilting_bloom");
      return e == null ? null : new MimosaSkillRules.Mark(e.param("vuln_pct", 0.0) / 100.0, now + Math.round(e.param("duration_ticks", 0.0)));
   }

   public static MimosaSkillRules.MarkSlot vulnerable(
      @Nullable MimosaSkillRules.Mark top, @Nullable MimosaSkillRules.Mark under, MimosaSkillRules.Mark fresh, long now
   ) {
      List<MimosaSkillRules.Mark> live = new ArrayList<>(3);
      if (top != null && now < top.until()) {
         live.add(top);
      }

      if (under != null && now < under.until()) {
         live.add(under);
      }

      live.add(fresh);
      live.sort((a, b) -> a.amount() != b.amount() ? Double.compare(b.amount(), a.amount()) : Long.compare(b.until(), a.until()));
      MimosaSkillRules.Mark first = live.getFirst();
      MimosaSkillRules.Mark next = null;

      for (int i = 1; i < live.size() && next == null; i++) {
         MimosaSkillRules.Mark m = live.get(i);
         if (m.until() > first.until() && m.amount() < first.amount() - 1.0E-9) {
            next = m;
         }
      }

      return new MimosaSkillRules.MarkSlot(first, next, first == fresh || next == fresh);
   }

   public static MimosaSkillRules.MarkSlot markResume(@Nullable MimosaSkillRules.Mark top, @Nullable MimosaSkillRules.Mark under, long now) {
      return under != null && (top == null || now >= top.until())
         ? new MimosaSkillRules.MarkSlot(now < under.until() ? under : top, null, false)
         : new MimosaSkillRules.MarkSlot(top, under, false);
   }

   public static int truthRainWindowTicks(@Nullable SkillBuild build) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "truth_bloom", "root_after_rain");
      return e == null ? 0 : (int)Math.round(e.param("window_ticks", 0.0));
   }

   public static MimosaSkillRules.TruthBloomResult truthBloom(
      @Nullable SkillBuild build, boolean robed, boolean rainAlreadyPaid, boolean fieldDamagedInWindow, boolean briarAlreadyPaid
   ) {
      List<MimosaSkillRules.EffectEntry> list = activeEffects(build, "truth_bloom");
      if (list.isEmpty()) {
         return new MimosaSkillRules.TruthBloomResult(0.0, null, rainAlreadyPaid, briarAlreadyPaid, List.of());
      } else {
         double damage = 0.0;
         Double weaken = null;
         boolean rainPaid = rainAlreadyPaid;
         boolean briarPaid = briarAlreadyPaid;
         List<String> cues = new ArrayList<>(2);

         for (MimosaSkillRules.EffectEntry e : list) {
            if (e.has("window_ticks")) {
               if (!rainPaid && fieldDamagedInWindow) {
                  rainPaid = true;
                  damage += e.param("bonus_hp", 0.0);
                  cues.add(e.nodeId());
               }
            } else if (e.has("weaken_pct") && !briarPaid && !robed) {
               briarPaid = true;
               damage += e.param("bonus_hp", 0.0);
               weaken = e.param("weaken_pct", 0.0) / 100.0;
               cues.add(e.nodeId());
            }
         }

         return new MimosaSkillRules.TruthBloomResult(damage, weaken, rainPaid, briarPaid, List.copyOf(cues));
      }
   }

   public static MimosaSkillRules.TouchHeldResult touchHeldStep(@Nullable SkillBuild build, int currentHeld, boolean allied, boolean injured) {
      if (allied && injured && any(build, "touch_heal")) {
         int nextHeld = currentHeld + 1;
         double bonus = 0.0;
         List<String> cues = new ArrayList<>(2);

         for (MimosaSkillRules.EffectEntry e : activeEffects(build, "touch_heal")) {
            int wantTicks = (int)Math.round(e.param("continuous_ticks", -1.0));
            double hp = e.param("bonus_hp", 0.0);
            if (wantTicks == nextHeld && !(hp <= 0.0)) {
               bonus += hp;
               cues.add(e.nodeId());
            }
         }

         return new MimosaSkillRules.TouchHeldResult(nextHeld, bonus, List.copyOf(cues));
      } else {
         return new MimosaSkillRules.TouchHeldResult(currentHeld, 0.0, List.of());
      }
   }

   public static double touchSelfShare(@Nullable SkillBuild build) {
      return 1.0 - max(build, "touch_heal", "self_loss_pct", 0.0) / 100.0;
   }

   public static double touchExtraBreakRange(@Nullable SkillBuild build, boolean allied) {
      return allied ? sum(build, "touch_channel", "range_blocks") : 0.0;
   }

   public static double touchCatchCone(@Nullable SkillBuild build, double baseCone, boolean allied, boolean injured) {
      double extra = allied && injured ? sum(build, "touch_channel", "angle_degrees") : 0.0;
      return baseCone + extra;
   }

   @Nullable
   public static MimosaSkillRules.SapStep sharedSap(@Nullable SkillBuild build, int sapTicks, double given) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "mimosa_shared_sap", "shared_sap");
      if (e == null) {
         return null;
      } else {
         int ticks = sapTicks + 1;
         double cap = e.param("cap_mana", 0.0);
         return ticks % 20 == 0 && !(given + 1.0E-9 >= cap)
            ? new MimosaSkillRules.SapStep(ticks, Math.min(e.param("mana_per_second", 0.0), cap - given))
            : new MimosaSkillRules.SapStep(ticks, 0.0);
      }
   }

   public static double guidepostHealBonus(@Nullable SkillBuild build, boolean alreadyPaid) {
      if (alreadyPaid) {
         return 0.0;
      } else {
         MimosaSkillRules.EffectEntry e = leafOf(build, "guidepost_heal", "little_wayside_bloom");
         return e == null ? 0.0 : e.param("bonus_hp", 0.0);
      }
   }

   public static int guidepostMarkTicks(@Nullable SkillBuild build, int baseTicks) {
      return (int)Math.round(max(build, "mimosa_heavy_pollen", "mark_ticks", baseTicks));
   }

   @Nullable
   public static MimosaSkillRules.Burst pollenBurst(@Nullable SkillBuild build) {
      MimosaSkillRules.EffectEntry e = leafOf(build, "mimosa_pollen_burst", "pollen_burst");
      return e == null
         ? null
         : new MimosaSkillRules.Burst(e.param("burst_hp", 0.0), new MimosaSkillRules.Dust((int)Math.round(e.param("dust_ticks", 0.0)), e.param("dust_hp", 0.0)));
   }

   @Nullable
   public static <T> T pickNearest(double cx, double cy, double cz, List<MimosaSkillRules.Positioned<T>> candidates) {
      MimosaSkillRules.Positioned<T> best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (MimosaSkillRules.Positioned<T> c : candidates) {
         double dx = c.x() - cx;
         double dy = c.y() - cy;
         double dz = c.z() - cz;
         double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (best == null || d < bestDist - 1.0E-9) {
            best = c;
            bestDist = d;
         }
      }

      return best == null ? null : best.value();
   }

   @Nullable
   public static <T> T pickLowestHealthShare(List<MimosaSkillRules.HealthEntry<T>> candidates) {
      MimosaSkillRules.HealthEntry<T> best = null;
      double bestShare = Double.POSITIVE_INFINITY;

      for (MimosaSkillRules.HealthEntry<T> c : candidates) {
         if (!(c.maxHealth() <= 0.0) && !(c.health() >= c.maxHealth() - 1.0E-9)) {
            double share = c.health() / c.maxHealth();
            if (best == null || share < bestShare - 1.0E-9 || share <= bestShare + 1.0E-9 && c.stableId() < best.stableId()) {
               best = c;
               bestShare = share;
            }
         }
      }

      return best == null ? null : best.value();
   }

   public static List<String> soundCueNodes(String moveId, List<String> sameTickNodes) {
      if (sameTickNodes != null && !sameTickNodes.isEmpty()) {
         List<String> allowed;
         boolean oneAtATime;
         if ("mimosa_flowerbud_shot".equals(moveId)) {
            allowed = FIELD_SOUND_NODES;
            oneAtATime = false;
         } else if ("mimosa_magic_flower_guidepost".equals(moveId)) {
            allowed = GUIDEPOST_SOUND_NODES;
            oneAtATime = false;
         } else if ("mimosa_healing_flower_touch".equals(moveId)) {
            allowed = TOUCH_SOUND_NODES;
            oneAtATime = true;
         } else {
            if (!"mimosa_flower_of_truth".equals(moveId)) {
               return List.of();
            }

            allowed = TRUTH_SOUND_NODES;
            oneAtATime = true;
         }

         List<String> matched = new ArrayList<>();

         for (String node : allowed) {
            if (sameTickNodes.contains(node)) {
               matched.add(node);
            }
         }

         if (oneAtATime && matched.size() > 1) {
            String winner = matched.stream().max(Comparator.comparingInt(allowed::indexOf)).orElseThrow();
            return List.of(winner);
         } else {
            return List.copyOf(matched);
         }
      } else {
         return List.of();
      }
   }

   public record Burst(double burstHp, MimosaSkillRules.Dust dust) {
   }

   public record Dust(int ticks, double bonusHp) {
   }

   private record EffectEntry(String nodeId, String hook, Map<String, Double> params) {
      double param(String key, double fallback) {
         Double v = this.params.get(key);
         return v != null && Double.isFinite(v) ? v : fallback;
      }

      boolean has(String key) {
         Double v = this.params.get(key);
         return v != null && Double.isFinite(v);
      }
   }

   public record HealthEntry<T>(T value, int stableId, double health, double maxHealth) {
   }

   public record Mark(double amount, long until) {
   }

   public record MarkSlot(@Nullable MimosaSkillRules.Mark top, @Nullable MimosaSkillRules.Mark under, boolean took) {
   }

   public record Positioned<T>(T value, double x, double y, double z) {
   }

   public record PulseBonus(double bonusHp, List<String> nodes) {
      public static final MimosaSkillRules.PulseBonus NONE = new MimosaSkillRules.PulseBonus(0.0, List.of());
   }

   public record SapStep(int sapTicks, double mana) {
   }

   public record SwiftSpec(double speedBoost, int durationTicks) {
   }

   public record SwiftState(double amount, long until) {
   }

   public record TouchHeldResult(int heldTicks, double bonusHp, List<String> cueNodes) {
   }

   public record TruthBloomResult(double bonusDamage, @Nullable Double weakenOverride, boolean rainPaid, boolean briarPaid, List<String> cueNodes) {
      public boolean treeHit() {
         return this.bonusDamage > 0.0;
      }

      public boolean briarApplied() {
         return this.weakenOverride != null;
      }
   }
}
