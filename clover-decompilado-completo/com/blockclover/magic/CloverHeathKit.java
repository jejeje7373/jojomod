package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.stats.CloverStats;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.UseCooldown;

public final class CloverHeathKit {
   public static final String FREEZE = "heath_ground_freeze";
   public static final String FANG = "heath_heavenly_ice_fang";
   public static final String BLOCK = "heath_ice_block";
   public static final String CAGE = "heath_cage_of_infinite_hail";
   public static final String WALL = "heath_ice_wall";
   public static final String FUNERAL = "heath_ice_funeral";
   public static final String DIAL = "heath_rime_dial";
   public static final List<String> PAGES = List.of(
      "heath_ground_freeze", "heath_heavenly_ice_fang", "heath_ice_block", "heath_cage_of_infinite_hail", "heath_ice_wall", "heath_ice_funeral"
   );
   public static final List<String> ALL_MOVES = List.of(
      "heath_ground_freeze",
      "heath_heavenly_ice_fang",
      "heath_ice_block",
      "heath_cage_of_infinite_hail",
      "heath_ice_wall",
      "heath_ice_funeral",
      "heath_rime_dial"
   );
   public static final CloverHeathKit.Data DATA = CloverMarsKit.resource("heath_kit", CloverHeathKit.Data.class);
   private static final Map<String, CloverHeathKit.Page> BY_ID = loadPages();

   private static Map<String, CloverHeathKit.Page> loadPages() {
      LinkedHashMap<String, CloverHeathKit.Page> map = new LinkedHashMap<>();

      for (CloverHeathKit.Page p : DATA.moves.values()) {
         if (p.aimLive() != null
            && (p.aimLive().until() < 1 || p.aimLive().until() >= p.beat("impact") || !Double.isFinite(p.aimLive().rate()) || !(p.aimLive().rate() > 0.0))) {
            throw new IllegalStateException(p.move() + ": aimLive must lock from tick 1 to before impact with a rate above 0");
         }

         map.put(p.move(), p);
      }

      CloverHeathKit.Page dial = HeathSkillRules.defaultDialSpec().toPage();
      map.put(dial.move(), dial);
      return Collections.unmodifiableMap(map);
   }

   public static CloverHeathKit.Page page(String id) {
      return id == null ? null : BY_ID.get(id);
   }

   public static boolean isPage(String id) {
      return page(id) != null;
   }

   public static int cooldown(Player player, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown() * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverHeathKit.Groups.STACKS.get(id), partial);
   }

   private CloverHeathKit() {
   }

   public record AimLive(int until, double rate) {
   }

   public record Data(
      Map<String, CloverHeathKit.Page> moves,
      CloverHeathKit.Frost rime,
      CloverHeathKit.RimeCoatRule rimeCoat,
      CloverHeathKit.Freeze freeze,
      CloverHeathKit.Guard guard,
      CloverHeathKit.Walk walk,
      CloverHeathKit.Mana mana,
      int sharedRecovery
   ) {
   }

   public record Freeze(int ticks, int immune, int pressGap, int pressCut) {
   }

   public record Frost(int max, int ticks, double slow, double bossSlowCap) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverHeathKit.ALL_MOVES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Guard(double arc, double damage) {
   }

   public record Mana(double dropCooldown) {
   }

   public record Page(
      String move,
      int mana,
      int cooldown,
      int busyTo,
      int commit,
      double range,
      double damage,
      int stacks,
      double height,
      double shatter,
      int hitCap,
      List<Integer> rimeHits,
      double splash,
      double tailTo,
      Map<String, Integer> beats,
      List<CloverHeathKit.Window> motion,
      CloverHeathKit.AimLive aimLive
   ) {
      public int beat(String beat) {
         return this.beats.get(beat);
      }

      public int end() {
         return (int)Math.ceil(Math.max(this.tailTo, (double)this.beat("end")));
      }
   }

   public record RimeCoatRule(int attackerFrost, int frostLockoutTicks) {
   }

   public record Walk(double dodgeDistance, int dodgeCooldown) {
   }

   public record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
