package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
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
import org.jspecify.annotations.Nullable;

public final class CloverLuckKit {
   public static final String BOOTS = "luck_thunder_god_boots";
   public static final String GLOVES = "luck_thunder_god_gloves";
   public static final String BLITZ = "luck_lightning_blitz";
   public static final String FLICKER = "luck_mana_sense_flicker";
   public static final String ORB = "luck_thunderclap_crumbling_orb";
   public static final String FULL_CHARGE = "luck_full_charge";
   public static final String MELEE = "luck_melee";
   public static final List<String> PAGES = List.of(
      "luck_thunder_god_boots", "luck_thunder_god_gloves", "luck_lightning_blitz", "luck_mana_sense_flicker", "luck_thunderclap_crumbling_orb"
   );
   public static final List<String> ALL = PAGES;
   public static final CloverLuckKit.Data DATA = load();
   private static final Map<String, CloverLuckKit.Page> BY_ID = DATA.moves
      .values()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverLuckKit.Page::move, p -> (CloverLuckKit.Page)p));

   private CloverLuckKit() {
   }

   private static CloverLuckKit.Data load() {
      InputStream in = Objects.requireNonNull(CloverLuckKit.class.getResourceAsStream("/data/blockclover/combat/luck_kit.json"));

      try {
         CloverLuckKit.Data var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverLuckKit.Data)new Gson().fromJson(reader, CloverLuckKit.Data.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static boolean isPage(@Nullable String id) {
      return id != null && ALL.contains(id);
   }

   @Nullable
   public static CloverLuckKit.Page page(@Nullable String id) {
      return id == null ? null : BY_ID.get(id);
   }

   public static int cooldown(Player player, String id) {
      CloverLuckKit.Page page = page(id);
      int base = page == null ? 80 : page.cooldown();
      return Math.max(1, (int)Math.round(base * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      ItemStack stack = CloverLuckKit.Groups.STACKS.get(id);
      return stack == null ? 0.0F : player.getCooldowns().getCooldownPercent(stack, partial);
   }

   public record BootsEquipment(
      int equipMana, double upkeepPerSec, int offCooldown, double speedBonus, double strafeBackBonus, double jumpBonus, double blitzRangeBonus
   ) {
   }

   public record Combat(
      double guardArc,
      double guardDamage,
      int mobStunCap,
      int mobStunGap,
      int playerStunCap,
      int playerStunGap,
      int stun,
      int dodgeTicks,
      double dodgeDistance,
      int dodgeCooldown,
      double bootsDodgeDistance,
      int bootsDodgeCooldown
   ) {
   }

   public record ComboStep(
      String label,
      @Nullable String clip,
      @Nullable String combo,
      int step,
      int length,
      int hit,
      int chain,
      double rootTravel,
      double reach,
      double damage,
      double knockback,
      boolean finisher
   ) {
   }

   public record Combos(
      List<CloverLuckKit.ComboStep> bare,
      List<CloverLuckKit.ComboStep> gloves,
      List<CloverLuckKit.ComboStep> boots,
      List<CloverLuckKit.ComboStep> both,
      CloverLuckKit.ComboStep sprint
   ) {
   }

   public record Data(
      CloverLuckKit.Combat combat,
      CloverLuckKit.Equipment equipment,
      @SerializedName("static") CloverLuckKit.StaticRule staticRule,
      CloverLuckKit.Shocked shocked,
      CloverLuckKit.Soaked soaked,
      CloverLuckKit.MeleeMotion meleeMotion,
      CloverLuckKit.Combos combos,
      Map<String, CloverLuckKit.Page> moves
   ) {
   }

   public record Equipment(CloverLuckKit.BootsEquipment boots, CloverLuckKit.GlovesEquipment gloves, CloverLuckKit.Synergy synergy) {
   }

   public record GlovesEquipment(
      int equipMana, double upkeepPerSec, int offCooldown, double meleeDamageBonus, double blitzDamageBonus, int orbSpeedupTicks, double orbDamagePerHit
   ) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverLuckKit.ALL.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record MeleeMotion(double entryBlendTicks, double chainBlendTicks, double exitBlendTicks) {
   }

   public record Page(
      String move,
      String label,
      int slot,
      int mana,
      int cooldown,
      int commit,
      int busyTo,
      int tellTicks,
      int dashTicks,
      double baseRange,
      double overchargeRangeBonus,
      double laneRadius,
      double baseDamage,
      double overchargeDamage,
      int comboBridgeTicks,
      int windowTicks,
      int whiffTicks,
      double meleeCounterRange,
      double meleeBlinkBehind,
      double rangedBlinkDist,
      double glovesDamage,
      double bothDamage,
      int staggerTicks,
      double rangedBlitzRefund,
      double range,
      double projectileSpeed,
      int orbCount,
      int[] shotsBare,
      int[] shotsGloves,
      double baseDamagePerOrb,
      double glovesDamagePerOrb,
      double overchargeDamagePerOrb,
      double overchargeSplashRadius,
      double overchargeSplashDamage,
      List<CloverLuckKit.Window> motion,
      Map<String, Integer> beats
   ) {
      public int beat(String key) {
         return this.beats.get(key);
      }
   }

   public record Shocked(int durationTicks, double regenPenalty, double manaSap) {
   }

   public record Soaked(int durationTicks, double lightningBonus) {
   }

   public record StaticRule(int cap, int durationTicks, int meleeGain, int blitzGain, int flickerGain) {
   }

   public record Synergy(
      int fullEquipMana,
      double upkeepPerSec,
      double extraSpeedBonus,
      double extraMeleeDamageBonus,
      double finisherBonus,
      double finisherArcRadius,
      int finisherZeroUpkeepTicks
   ) {
   }

   public record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
