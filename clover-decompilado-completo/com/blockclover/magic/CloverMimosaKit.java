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

public final class CloverMimosaKit {
   public static final double PRACTICE_BOARD_RANGE = 24.0;
   public static final String TOUCH = "mimosa_healing_flower_touch";
   public static final String BASKET = "mimosa_dream_healing_flower_basket";
   public static final String TRUTH = "mimosa_flower_of_truth";
   public static final String GUIDEPOST = "mimosa_magic_flower_guidepost";
   public static final String ROBE = "mimosa_princess_healing_flower_robe";
   public static final String FLOWERFIELD = "mimosa_flowerbud_shot";
   public static final List<String> PAGES = List.of(
      "mimosa_flowerbud_shot", "mimosa_flower_of_truth", "mimosa_healing_flower_touch", "mimosa_magic_flower_guidepost", "mimosa_dream_healing_flower_basket"
   );
   private static final CloverMimosaKit.Data DATA = read();
   private static final Map<String, CloverMimosaKit.Page> APPROVED = List.of("flowerbud", "touch", "basket", "truth", "guidepost", "robe")
      .stream()
      .map(DATA.moves()::get)
      .collect(Collectors.toUnmodifiableMap(CloverMimosaKit.Page::move, p -> (CloverMimosaKit.Page)p));

   private CloverMimosaKit() {
   }

   private static CloverMimosaKit.Data read() {
      InputStream in = Objects.requireNonNull(CloverMimosaKit.class.getResourceAsStream("/data/blockclover/combat/mimosa_kit.json"));

      try {
         CloverMimosaKit.Data var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverMimosaKit.Data)new Gson().fromJson(reader, CloverMimosaKit.Data.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static boolean isPage(String id) {
      return id != null && PAGES.contains(id);
   }

   public static CloverMimosaKit.Page page(String id) {
      return id == null ? null : APPROVED.get(id);
   }

   public static CloverMimosaKit.Page placed() {
      return DATA.moves().get("placed");
   }

   public static CloverMimosaKit.UnderFire underFire() {
      return DATA.underFire();
   }

   public static CloverMimosaKit.Slow slow() {
      return DATA.slow();
   }

   public static List<Double> guidepostOffset() {
      return DATA.scene().moves().get("guidepost").script().getFirst().pos();
   }

   public static int cooldown(Player player, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown() * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverMimosaKit.Groups.STACKS.get(id), partial);
   }

   private record Data(CloverMimosaKit.UnderFire underFire, CloverMimosaKit.Slow slow, Map<String, CloverMimosaKit.Page> moves, CloverMimosaKit.Scene scene) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverMimosaKit.APPROVED.keySet().stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Page(
      String move,
      int castAt,
      List<CloverMimosaKit.Window> motion,
      int cooldown,
      int mana,
      int ticks,
      double range,
      double breakRange,
      double catchCone,
      double holdCone,
      double rate,
      double selfRate,
      double pool,
      double cap,
      double radius,
      int growTicks,
      double enterRange,
      double aimCone,
      int tellTicks,
      int bindTicks,
      int bloomTicks,
      double damage,
      double weaken,
      int weakenTicks,
      int repeatWindow,
      double repeatFactor,
      int immune,
      double slow,
      int slowTicks,
      double health,
      double regen,
      double regenRange,
      double outlineRange,
      int outlineTicks,
      double markRange,
      double mark,
      int markTicks,
      double drain,
      double healBonus,
      double rangeBonus,
      double basketBonus,
      int autoTargets,
      double autoRange,
      double autoRate,
      int duration,
      double maxSpeed,
      double accel,
      double heightTolerance,
      int pulseEvery,
      double heal,
      double sproutRadius,
      int maxTargets
   ) {
   }

   private record Scene(Map<String, CloverMimosaKit.SceneMove> moves) {
   }

   private record SceneAction(List<Double> pos) {
   }

   private record SceneMove(List<CloverMimosaKit.SceneAction> script) {
   }

   public record Slow(List<Double> repeat, int reset) {
   }

   public record UnderFire(int ticks, double factor) {
   }

   public record Window(int from, int to, double factor, boolean held) implements CloverCastMobility.Window {
   }
}
