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

public final class CloverSekkeKit {
   public static final String BLAST = "sekke_mana_blast";
   public static final String WHIP = "sekke_mana_whip";
   public static final String LIZARD = "sekke_poison_lizard";
   public static final String CANNON = "sekke_magnum_cannonball";
   public static final String STAR = "sekke_shooting_star";
   public static final List<String> PAGES = List.of("sekke_mana_blast", "sekke_mana_whip", "sekke_poison_lizard", "sekke_magnum_cannonball");
   private static final Map<String, CloverSekkeKit.Page> BY_ID = load();

   private CloverSekkeKit() {
   }

   private static Map<String, CloverSekkeKit.Page> load() {
      InputStream input = Objects.requireNonNull(CloverSekkeKit.class.getResourceAsStream("/data/blockclover/combat/sekke_kit.json"));

      try {
         Map var2;
         try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var2 = ((CloverSekkeKit.Data)new Gson().fromJson(reader, CloverSekkeKit.Data.class))
               .moves
               .values()
               .stream()
               .collect(Collectors.toUnmodifiableMap(CloverSekkeKit.Page::move, p -> (CloverSekkeKit.Page)p));
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static boolean isPage(String id) {
      return BY_ID.containsKey(id);
   }

   public static CloverSekkeKit.Page page(String id) {
      return BY_ID.get(id);
   }

   public static int cooldown(Player player, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverSekkeKit.Groups.STACKS.get(id), partial);
   }

   private record Data(Map<String, CloverSekkeKit.Page> moves) {
   }

   private static final class Groups {
      static final Map<String, ItemStack> STACKS = CloverSekkeKit.PAGES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Hit(double damage, int targetCap, double volleyDamageCapPerTarget, double knock) {
   }

   public record Lash(int windup, int contact, double damage, double knock) {
   }

   public record Page(
      String move,
      int slot,
      int mana,
      int cooldown,
      int commit,
      int busyTo,
      double range,
      List<CloverSekkeKit.Window> motion,
      CloverSekkeKit.Hit hit,
      List<CloverSekkeKit.Lash> lashes,
      int leap,
      int impact,
      CloverSekkeKit.Venom venom,
      CloverSekkeKit.Ward ward,
      List<Integer> fire,
      CloverSekkeKit.Tracking tracking,
      CloverSekkeKit.Splash splash,
      CloverSekkeKit.Ride ride
   ) {
      public double speed(int age) {
         for (CloverSekkeKit.Window window : this.motion) {
            if (!window.held && age >= window.from && age < window.to) {
               return window.factor;
            }
         }

         return 1.0;
      }

      public boolean cancelWindow(int age) {
         if (this.lashes == null) {
            return false;
         } else {
            for (int i = 0; i < this.lashes.size() - 1; i++) {
               if (age >= this.lashes.get(i).contact && age < this.lashes.get(i + 1).windup) {
                  return true;
               }
            }

            return false;
         }
      }
   }

   public record Ride(int launch, int brake, int stop, int land, double tapDistance, int maxExtraCruise) {
      public double distance(double age, int extra) {
         double elapsed = age - this.launch;
         double acceleration = 3.0;
         double braking = this.stop - this.brake;
         double duration = this.stop - this.launch + extra;
         double speed = this.tapDistance / (this.stop - this.launch - (acceleration + braking) / 2.0);
         if (elapsed <= 0.0) {
            return 0.0;
         } else if (elapsed <= acceleration) {
            return speed * elapsed * elapsed / (2.0 * acceleration);
         } else if (elapsed <= duration - braking) {
            return speed * (elapsed - acceleration / 2.0);
         } else {
            double remaining = Math.max(0.0, duration - elapsed);
            return this.tapDistance + speed * extra - speed * remaining * remaining / (2.0 * braking);
         }
      }
   }

   public record Splash(double damage, double radius, double lobRadius) {
   }

   public record Tracking(double range, double maxTurnDegreesPerTick, int freezeTicks) {
   }

   public record Venom(int stacksPerBite, int maxStacks, double perSecondPerStack, int every, int ticks) {
   }

   public record Ward(int start, int end, double hitPoints) {
   }

   public record Window(int from, int to, double factor, boolean held) implements CloverCastMobility.Window {
   }
}
