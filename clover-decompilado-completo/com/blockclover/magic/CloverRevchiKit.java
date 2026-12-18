package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.skill.SkillBuild;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.UseCooldown;

public final class CloverRevchiKit {
   public static final String BINDING = "revchi_iron_chain_binding";
   public static final String VIPER = "revchi_pitless_viper";
   public static final String LOOSE_END = "revchi_loose_end";
   public static final List<String> PAGES = List.of("revchi_iron_chain_binding", "revchi_pitless_viper");
   public static final CloverRevchiKit.Data DATA = load();

   private CloverRevchiKit() {
   }

   public static boolean isPage(String id) {
      return "revchi_iron_chain_binding".equals(id) || "revchi_pitless_viper".equals(id);
   }

   public static CloverRevchiKit.MoveSpec binding() {
      return DATA.moves().get("binding");
   }

   public static CloverRevchiKit.MoveSpec viper() {
      return DATA.moves().get("viper");
   }

   public static CloverRevchiKit.MoveSpec page(String moveId) {
      if ("revchi_iron_chain_binding".equals(moveId)) {
         return binding();
      } else if ("revchi_pitless_viper".equals(moveId)) {
         return viper();
      } else {
         throw new IllegalArgumentException("Unknown Revchi page: " + moveId);
      }
   }

   public static double speed(String moveId, double age) {
      return speed(moveId, age, false);
   }

   public static double speed(String moveId, double age, boolean encounter) {
      CloverRevchiKit.MoveSpec p = page(moveId);

      for (CloverRevchiKit.MotionWindow w : encounter ? p.encounterMotion() : p.motion()) {
         if (age >= w.from() && age < w.to()) {
            return w.factor();
         }
      }

      return 1.0;
   }

   public static double speed(String moveId, double age, SkillBuild build) {
      for (CloverRevchiKit.MotionWindow w : page(moveId).motion()) {
         if (age >= w.from() && age < w.to()) {
            return RevchiSkillRules.openingWalkFactor(build, moveId, age, w.tier(), w.factor());
         }
      }

      return 1.0;
   }

   public static double sealedExecutionBonus(boolean boundOrSealed, int existingRendStacks) {
      if (!boundOrSealed) {
         return 0.0;
      } else {
         CloverRevchiKit.MoveSpec v = viper();
         return Math.min(v.sealedBonusCap(), v.sealedBonus() + Math.max(0, existingRendStacks) * v.sealedPerRend());
      }
   }

   public static double sealedManaShred(boolean boundOrSealed) {
      return boundOrSealed ? viper().sealedManaShred() : 0.0;
   }

   public static double lowManaPredationBonus(boolean manaRead, double manaShare, boolean exhausted) {
      if (!manaRead) {
         return 0.0;
      } else {
         return !exhausted && !(manaShare <= DATA.manaRead().lowManaShare() + 1.0E-9) ? 0.0 : DATA.manaRead().predationBonus();
      }
   }

   public static double rendTickDamage(int stacks, double spellDamage) {
      int clamped = Math.clamp((long)stacks, 0, DATA.rend().maxStacks());
      return clamped * DATA.rend().perSecondPerStack() * spellDamage;
   }

   public static double finisherRendPop(int rendStacks, double spellDamage) {
      return rendStacks > 0 ? DATA.rend().finisherPop() * spellDamage : 0.0;
   }

   public static double slowShare(int repeatIndex) {
      List<Double> repeat = DATA.slow().repeat();
      return repeat.get(Math.clamp((long)repeatIndex, 0, repeat.size() - 1));
   }

   public static double dropCooldown() {
      return DATA.mana().dropCooldown();
   }

   public static int cooldown(Player player, String moveId) {
      return Math.max(1, (int)Math.round(page(moveId).cooldown() * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String moveId, float partial) {
      ItemStack stack = CloverRevchiKit.Groups.STACKS.get(moveId);
      return stack == null ? 0.0F : player.getCooldowns().getCooldownPercent(stack, partial);
   }

   private static CloverRevchiKit.Data load() {
      InputStream in = Objects.requireNonNull(
         CloverRevchiKit.class.getResourceAsStream("/data/blockclover/combat/revchi_kit.json"), "Missing data/blockclover/combat/revchi_kit.json"
      );

      try {
         CloverRevchiKit.Data var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverRevchiKit.Data)new Gson().fromJson(reader, CloverRevchiKit.Data.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record AimSpec(
      double coneDeg,
      double lateralMax,
      double velSmooth,
      double windupTurnDeg,
      double windupRadial,
      double windupLatMax,
      double flightTurnDeg,
      double flightRadial,
      double flightLatMax,
      double leadTicks,
      double leadMax,
      double vertMax
   ) {
   }

   public record Bind(int ticks, int pressCut, int pressGap, int immune, double breakHp, double bossSlow, int bossSlowTicks) {
   }

   public record Data(
      String kit,
      CloverRevchiKit.Walk walk,
      CloverRevchiKit.Mana mana,
      CloverRevchiKit.Guard guard,
      CloverRevchiKit.Bind bind,
      CloverRevchiKit.Slow slow,
      CloverRevchiKit.Seal seal,
      CloverRevchiKit.Rend rend,
      CloverRevchiKit.ManaRead manaRead,
      CloverRevchiKit.Melee melee,
      Map<String, CloverRevchiKit.MoveSpec> moves
   ) {
   }

   public record EncounterSpec(int commit, int busyTo, int impact, List<Integer> tugs, double radius, double height, List<CloverRevchiKit.MotionWindow> motion) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverRevchiKit.PAGES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Guard(double damageFactor) {
   }

   public record Mana(double regen, int exhaustTicks, double exhaustSlow, double dropCooldown) {
   }

   public record ManaRead(int ticks, double lowManaShare, double predationBonus) {
   }

   public record Melee(double reach, int comboResetTicks, List<CloverRevchiKit.MeleeStep> steps) {
   }

   public record MeleeStep(String label, double damage, int cooldown, boolean finisher) {
   }

   public record MotionWindow(int from, int to, String tier, double factor, boolean sprint, String facing) implements CloverCastMobility.Window {
   }

   public record MoveSpec(
      String move,
      int slot,
      String role,
      double mana,
      int cooldown,
      int commit,
      int busyTo,
      double range,
      double playerRange,
      double leadMax,
      double leadStopGap,
      double radius,
      double rakeRadius,
      double finalRadius,
      double height,
      double airHeight,
      double heightBelow,
      int tellFrom,
      int homingEnd,
      int impact,
      List<Integer> tugs,
      double contactDamage,
      double tugDamage,
      List<Integer> rakes,
      double rakeDamage,
      int finalAt,
      double finalDamage,
      double sealedBonus,
      double sealedPerRend,
      double sealedBonusCap,
      double sealedManaShred,
      CloverRevchiKit.AimSpec aim,
      CloverRevchiKit.EncounterSpec encounter,
      Map<String, Integer> beats,
      List<CloverRevchiKit.MotionWindow> motion
   ) {
      public double reach(boolean player) {
         return player && this.playerRange > 0.0 ? this.playerRange : this.range;
      }

      public double effectiveAirHeight() {
         return this.airHeight > 0.0 ? this.airHeight : this.height;
      }

      public double effectiveHeightBelow() {
         return this.heightBelow > 0.0 ? this.heightBelow : this.height;
      }

      public int effectiveHomingEnd() {
         return this.homingEnd > 0 ? this.homingEnd : this.commit;
      }

      public int encounterCommit() {
         return this.encounter != null && this.encounter.commit() > 0 ? this.encounter.commit() : this.commit;
      }

      public int encounterBusyTo() {
         return this.encounter != null && this.encounter.busyTo() > 0 ? this.encounter.busyTo() : this.busyTo;
      }

      public int encounterImpact() {
         return this.encounter != null && this.encounter.impact() > 0 ? this.encounter.impact() : this.impact;
      }

      public List<Integer> encounterTugs() {
         return this.encounter != null && this.encounter.tugs() != null ? this.encounter.tugs() : this.tugs;
      }

      public double encounterRadius() {
         return this.encounter != null && this.encounter.radius() > 0.0 ? this.encounter.radius() : this.radius;
      }

      public double encounterHeight() {
         return this.encounter != null && this.encounter.height() > 0.0 ? this.encounter.height() : this.height;
      }

      public List<CloverRevchiKit.MotionWindow> encounterMotion() {
         return this.encounter != null && this.encounter.motion() != null && !this.encounter.motion().isEmpty() ? this.encounter.motion() : this.motion;
      }

      public int beat(String name) {
         return this.beats != null && this.beats.containsKey(name) ? this.beats.get(name) : 0;
      }
   }

   public record Rend(int maxStacks, int ticks, int every, double perSecondPerStack, double finisherPop) {
   }

   public record Seal(int ticks, int bossTicks, int afterBreakTicks, int interruptBonusTicks, double interruptManaBurn) {
   }

   public record Slow(List<Double> repeat, int reset) {
   }

   public record Walk(double speed, double sprint) {
   }
}
