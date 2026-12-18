package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.io.IOException;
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

public final class CloverMarsKit {
   public static final String HARPE = "mars_harpe";
   public static final String ARMOR = "mars_nemean_armor";
   public static final String TALOS = "mars_talos_puppet_cluster";
   public static final String SWORD = "mars_laevateinn";
   public static final String TITAN = "mars_heavy_armored_titan";
   public static final List<String> PAGES = List.of("mars_harpe", "mars_nemean_armor", "mars_talos_puppet_cluster", "mars_laevateinn");
   public static final List<String> ALL = List.of("mars_harpe", "mars_nemean_armor", "mars_talos_puppet_cluster", "mars_laevateinn", "mars_heavy_armored_titan");
   public static final CloverMarsKit.Data DATA = resource("mars_kit", CloverMarsKit.Data.class);
   private static final Map<String, CloverMarsKit.Page> BY_ID = DATA.moves
      .values()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverMarsKit.Page::move, p -> (CloverMarsKit.Page)p));

   static <T> T resource(String name, Class<T> type) {
      try {
         Object var3;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(CloverMarsKit.class.getResourceAsStream("/data/blockclover/combat/" + name + ".json")), StandardCharsets.UTF_8
            )) {
            var3 = new Gson().fromJson(reader, type);
         }

         return (T)var3;
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      }
   }

   public static boolean isPage(String id) {
      return id != null && ALL.contains(id);
   }

   public static CloverMarsKit.Page page(String id) {
      return id == null ? null : BY_ID.get(id);
   }

   public static int cooldown(Player p, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown() * CloverStats.derived(p).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverMarsKit.Groups.STACKS.get(id), partial);
   }

   private CloverMarsKit() {
   }

   public record Combat(double guardArc, int stun, int dodgeTicks, double dodgeSpeed, int dodgeCooldown) {
   }

   public record Data(CloverMarsKit.Facets facets, CloverMarsKit.Threat threat, CloverMarsKit.Combat combat, Map<String, CloverMarsKit.Page> moves) {
   }

   public record Facets(int cap, int expire) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverMarsKit.ALL.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Page(
      String move,
      int mana,
      int cooldown,
      int commit,
      int busyTo,
      double range,
      List<CloverMarsKit.Window> motion,
      JsonElement damage,
      Map<String, Integer> beats,
      int tell,
      int hp,
      int duration,
      double absorb,
      double cover,
      double coverRange,
      double lane,
      int facetCap,
      int targetCap,
      double[][] fists,
      int window,
      double swingWalk,
      int[] windup,
      int[] recovery,
      int bonus,
      int facets,
      double walk,
      double push,
      double turn
   ) {
      public int beat(String key) {
         return this.beats.get(key);
      }

      public double damage(int step) {
         return this.damage.isJsonPrimitive() ? this.damage.getAsDouble() : this.damage.getAsJsonArray().get(step).getAsDouble();
      }
   }

   public record Threat(double retargetRatio, double guardMultiplier, double titanMultiplier, double spellMultiplier, int decayPeriod, double decay) {
   }

   public record Window(int from, int to, double factor) implements CloverCastMobility.Window {
   }
}
