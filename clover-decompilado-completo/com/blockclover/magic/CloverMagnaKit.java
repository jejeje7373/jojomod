package com.blockclover.magic;

import com.blockclover.BlockClover;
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

public final class CloverMagnaKit {
   public static final String FIREBALL = "magna_exploding_fireball";
   public static final String BUCKSHOT = "magna_exploding_buckshot";
   public static final String ROPE = "magna_flame_rope_binding";
   public static final String SLAM = "magna_grand_slam";
   public static final String CAGE = "magna_prison_kill_buckshot";
   public static final String CINDER_STEP = "magna_cinder_step";
   public static final List<String> PAGES = List.of(
      "magna_exploding_fireball", "magna_exploding_buckshot", "magna_flame_rope_binding", "magna_grand_slam", "magna_prison_kill_buckshot"
   );
   public static final List<String> ALL_MOVES = List.of(
      "magna_exploding_fireball", "magna_exploding_buckshot", "magna_flame_rope_binding", "magna_grand_slam", "magna_prison_kill_buckshot", "magna_cinder_step"
   );
   private static final CloverMagnaKit.Data DATA = load();
   private static final Map<String, CloverMagnaKit.Page> PAGES_BY_ID = DATA.moves()
      .values()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverMagnaKit.Page::move, p -> (CloverMagnaKit.Page)p));

   private CloverMagnaKit() {
   }

   private static CloverMagnaKit.Data load() {
      InputStream in = Objects.requireNonNull(CloverMagnaKit.class.getResourceAsStream("/data/blockclover/combat/magna_kit.json"));

      try {
         CloverMagnaKit.Data var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverMagnaKit.Data)new Gson().fromJson(reader, CloverMagnaKit.Data.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static boolean isPage(String id) {
      return PAGES_BY_ID.containsKey(id);
   }

   public static boolean isMove(String id) {
      return PAGES_BY_ID.containsKey(id) || "magna_cinder_step".equals(id);
   }

   public static CloverMagnaKit.Page page(String id) {
      return PAGES_BY_ID.get(id);
   }

   public static double bodyRadius() {
      return DATA.bodyRadius();
   }

   public static double dashLeadBlocks() {
      return DATA.dashLead().blocks();
   }

   public static CloverMagnaKit.DashGround dashGround() {
      return DATA.dashGround();
   }

   public static int dashLockToHit() {
      return DATA.dashWarning().lockToHit();
   }

   public static CloverMagnaKit.DashTrack dashTrack() {
      return DATA.dashTrack();
   }

   public static CloverMagnaKit.DashArmour dashArmour() {
      return DATA.dashArmour();
   }

   public static double crashReach() {
      return 2.0 * DATA.bodyRadius() + DATA.dashCrash().shroud();
   }

   public static CloverMagnaKit.Walk walk() {
      return DATA.walk();
   }

   public static CloverMagnaKit.Fire fire() {
      return DATA.fire();
   }

   public static CloverMagnaKit.Burn burn() {
      return DATA.burn();
   }

   public static CloverMagnaKit.Scorch scorch() {
      return DATA.scorch();
   }

   public static CloverMagnaKit.Slow slow() {
      return DATA.slow();
   }

   public static double dropCooldown() {
      return DATA.dropCooldown();
   }

   public static int cooldown(Player player, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown() * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String move, float partial) {
      ItemStack stack = CloverMagnaKit.Groups.STACKS.get(move);
      return stack == null ? 0.0F : player.getCooldowns().getCooldownPercent(stack, partial);
   }

   public record Burn(int maxStacks, int ticks, int every, double perSecond) {
   }

   public record DashArmour(int from, int to) {
   }

   public record DashCrash(double shroud) {
   }

   public record DashGround(double stepUp, double maxDrop) {
   }

   public record DashLead(double blocks) {
   }

   public record DashTrack(double coneDeg, double maxDeg, double reachAdd) {
   }

   public record DashWarning(int lockToHit) {
   }

   private record Data(
      double bodyRadius,
      CloverMagnaKit.DashLead dashLead,
      CloverMagnaKit.DashGround dashGround,
      CloverMagnaKit.DashWarning dashWarning,
      CloverMagnaKit.DashTrack dashTrack,
      CloverMagnaKit.DashCrash dashCrash,
      CloverMagnaKit.DashArmour dashArmour,
      CloverMagnaKit.Walk walk,
      CloverMagnaKit.Fire fire,
      CloverMagnaKit.Burn burn,
      CloverMagnaKit.Scorch scorch,
      CloverMagnaKit.Slow slow,
      double dropCooldown,
      Map<String, CloverMagnaKit.Page> moves
   ) {
   }

   public record Fire(int sourceTicks, int every, double damage) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverMagnaKit.ALL_MOVES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Hit(
      double damage,
      int stun,
      double knock,
      int knockTicks,
      double pathRadius,
      double radius,
      double height,
      int ticks,
      int cap,
      double length,
      double flare,
      List<Integer> strikes
   ) {
   }

   public record Page(
      String move,
      int mana,
      int cooldown,
      int busyTo,
      Map<String, Integer> beats,
      List<CloverMagnaKit.Window> motion,
      CloverMagnaKit.Hit hit,
      int stacks,
      List<List<Double>> scorch,
      List<List<Double>> pops,
      CloverMagnaKit.Spread spread,
      int secondStackAt,
      int catchTick,
      double catchRadius,
      double height,
      int slowTicks,
      int lastTug,
      int letGo,
      double snapRange,
      List<Integer> armour,
      int punch,
      int shut,
      double radius,
      int ticks,
      int stackEvery
   ) {
      public int beat(String beat) {
         return this.beats.get(beat);
      }

      public double speed(int age) {
         for (CloverMagnaKit.Window w : this.motion) {
            if (age >= w.from() && age < w.to()) {
               return w.factor();
            }
         }

         return 1.0;
      }
   }

   public record Scorch(int ticks, int every) {
   }

   public record Slow(double amount, List<Double> repeat, int reset) {
   }

   public record Spread(double per, double min, double max) {
   }

   public record Walk(double speed, double sprint) {
   }

   public record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
