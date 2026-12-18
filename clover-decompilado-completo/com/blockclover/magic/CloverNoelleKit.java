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

public final class CloverNoelleKit {
   public static final String WATERBALL = "noelle_sea_dragons_waterball";
   public static final String SHIELD = "noelle_water_shield";
   public static final String NEST = "noelle_sea_dragons_nest";
   public static final List<String> PAGES = List.of("noelle_sea_dragons_waterball", "noelle_water_shield", "noelle_sea_dragons_nest");
   private static final CloverNoelleKit.Data DATA = load();
   private static final Map<String, CloverNoelleKit.Page> BY_ID = DATA.moves
      .values()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverNoelleKit.Page::move, p -> (CloverNoelleKit.Page)p));

   private CloverNoelleKit() {
   }

   private static CloverNoelleKit.Data load() {
      InputStream in = Objects.requireNonNull(CloverNoelleKit.class.getResourceAsStream("/data/blockclover/combat/noelle_kit.json"));

      try {
         CloverNoelleKit.Data var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverNoelleKit.Data)new Gson().fromJson(reader, CloverNoelleKit.Data.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static CloverNoelleKit.Page page(String move) {
      return BY_ID.get(move);
   }

   public static boolean isPage(String move) {
      return BY_ID.containsKey(move);
   }

   public static CloverNoelleKit.Bind bind() {
      return DATA.bind;
   }

   public static CloverNoelleKit.Soak soak() {
      return DATA.soak;
   }

   public static CloverNoelleKit.Slow slow() {
      return DATA.slow;
   }

   public static double dropCooldown() {
      return DATA.dropCooldown;
   }

   public static double nestDropCooldown() {
      return DATA.nestDropCooldown;
   }

   public static boolean stunDropsNest() {
      return DATA.stunDropsNest;
   }

   public static int cooldown(Player player, String move) {
      return Math.max(1, (int)Math.round(page(move).cooldown * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String move, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverNoelleKit.Groups.STACKS.get(move), partial);
   }

   public record Ally(double pool, int ticks, double knock) {
   }

   public record Bind(int maxTicks, int pressCut, int pressGap, int immune) {
   }

   public record Burst(double radius, double push, int pushTicks) {
   }

   private record Data(
      CloverNoelleKit.Bind bind,
      CloverNoelleKit.Soak soak,
      CloverNoelleKit.Slow slow,
      double dropCooldown,
      double nestDropCooldown,
      boolean stunDropsNest,
      Map<String, CloverNoelleKit.Page> moves
   ) {
   }

   public record Drown(double radius, int ticks, double slow, int every, double damage, double bossSlow) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverNoelleKit.PAGES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Hit(double damage, double knock, int knockTicks, double pathRadius, double height) {
   }

   public record Page(
      String move,
      int mana,
      int cooldown,
      int busyTo,
      int lands,
      Map<String, Integer> beats,
      List<CloverNoelleKit.Window> motion,
      CloverNoelleKit.Hit hit,
      CloverNoelleKit.Splash splash,
      double range,
      int tellAt,
      int closeAt,
      CloverNoelleKit.Ally ally,
      CloverNoelleKit.Drown drown,
      CloverNoelleKit.Burst burst,
      double drain,
      CloverNoelleKit.Window held,
      double radius,
      double drawnRadius,
      int ticks,
      int hitPoints,
      Map<String, Integer> cost,
      double wall,
      double wade
   ) {
      public int beat(String key) {
         return this.beats.get(key);
      }

      public double speed(long age) {
         for (CloverNoelleKit.Window w : this.motion) {
            if (w.from <= age && age < w.to) {
               return w.factor;
            }
         }

         return 1.0;
      }
   }

   public record Slow(List<Double> repeat, int reset) {
   }

   public record Soak(int ticks, double lightning) {
   }

   public record Splash(double damage, double radius, double full, double edge) {
      public double at(double d) {
         return this.damage
            * (
               1.0
                  - (1.0 - this.edge)
                     * (this.radius > this.full ? Math.min(1.0, Math.max(0.0, (d - this.full) / (this.radius - this.full))) : (d > this.full ? 1.0 : 0.0))
            );
      }
   }

   public record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
