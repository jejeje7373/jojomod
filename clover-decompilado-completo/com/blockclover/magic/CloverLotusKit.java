package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.skill.SkillBuild;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.UseCooldown;

public final class CloverLotusKit {
   public static final String GARDEN = "lotus_smoke_garden";
   public static final String DOME = "lotus_degenerate_kings_smoke_prison";
   public static final String CROSS = "lotus_smoke_binding_cross_prison";
   public static final String HERMIT = "lotus_hermits_thick_smoke";
   public static final String CART = "lotus_bustling_lazy_vehicle";
   public static final List<String> PAGES = List.of(
      "lotus_smoke_garden", "lotus_degenerate_kings_smoke_prison", "lotus_smoke_binding_cross_prison", "lotus_hermits_thick_smoke"
   );
   private static final boolean QA_LEGACY = Boolean.getBoolean("blockclover.clientAudit") && "1".equals(System.getenv("CLOVER_QA_LOTUS_LEGACY"));
   private static final boolean QA_PRE_WAVE2 = (Boolean.getBoolean("blockclover.clientAudit") || Boolean.getBoolean("blockclover.serverAudit"))
      && "1".equals(System.getenv("CLOVER_QA_LOTUS_PRE_WAVE2"));
   private static final CloverLotusKit.Data DATA = load();
   private static final Map<String, CloverLotusKit.Page> BY_ID = DATA.moves
      .values()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverLotusKit.Page::move, p -> (CloverLotusKit.Page)p));

   private CloverLotusKit() {
   }

   private static CloverLotusKit.Data load() {
      InputStream stream = Objects.requireNonNull(CloverLotusKit.class.getResourceAsStream("/data/blockclover/combat/lotus_kit.json"));

      try {
         CloverLotusKit.Data var3;
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (QA_LEGACY) {
               legacy(json);
            } else if (QA_PRE_WAVE2) {
               preWave2Cross(json);
            }

            var3 = (CloverLotusKit.Data)new Gson().fromJson(json, CloverLotusKit.Data.class);
         }

         return var3;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   private static void legacy(JsonObject json) {
      for (Entry<String, JsonElement> move : json.getAsJsonObject("moves").entrySet()) {
         for (String field : List.of(
            "steerTo",
            "steerSpeed",
            "pad",
            "captureTo",
            "bloom",
            "assistCone",
            "assistPull",
            "assistLateral",
            "assistClose",
            "assistCloseCone",
            "lagTrailTicks",
            "lagTrailBand",
            "lagTrailMaxStep",
            "leadFactor",
            "leadMaxTicks",
            "leadMaxSpeed"
         )) {
            move.getValue().getAsJsonObject().remove(field);
         }
      }
   }

   private static void preWave2Cross(JsonObject json) {
      JsonObject cross = json.getAsJsonObject("moves").getAsJsonObject("cross");
      if (cross != null) {
         cross.addProperty("range", 6);
         cross.addProperty("steerTo", 24);
         cross.addProperty("steerSpeed", 5.0);
         cross.addProperty("assistCone", 12);

         for (String field : List.of(
            "assistLateral", "assistClose", "assistCloseCone", "lagTrailTicks", "lagTrailBand", "lagTrailMaxStep", "leadFactor", "leadMaxTicks", "leadMaxSpeed"
         )) {
            cross.remove(field);
         }
      }
   }

   public static boolean isPage(String id) {
      return BY_ID.containsKey(id);
   }

   public static CloverLotusKit.Page page(String id) {
      return BY_ID.get(id);
   }

   public static double speed(String id, long age, SkillBuild build) {
      CloverLotusKit.Page p = page(id);
      return p == null ? 1.0 : p.speed(age, LotusSkillRules.Leaves.forMove(id, build));
   }

   public static CloverLotusKit.Exposure exposure() {
      return DATA.exposure;
   }

   public static CloverLotusKit.Assist assist() {
      return DATA.assist;
   }

   public static double assistCone(CloverLotusKit.Page page) {
      return page.assistCone() > 0.0 ? page.assistCone() : DATA.assist.cone();
   }

   public static double dropCooldown() {
      return DATA.mana.dropCooldown;
   }

   public static int cooldown(Player player, String id) {
      return Math.max(1, (int)Math.round(page(id).cooldown * CloverStats.derived(player).cooldown()));
   }

   public static float cooldownLeft(Player player, String id, float partial) {
      return player.getCooldowns().getCooldownPercent(CloverLotusKit.Groups.STACKS.get(id), partial);
   }

   public record Assist(double cone, double lateral) {
   }

   private record Data(CloverLotusKit.Exposure exposure, CloverLotusKit.Assist assist, CloverLotusKit.Mana mana, Map<String, CloverLotusKit.Page> moves) {
   }

   public record Exposure(int max, int every, int decay, double weaken, double bossCap) {
   }

   private static final class Groups {
      private static final Map<String, ItemStack> STACKS = CloverLotusKit.PAGES.stream().collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> {
         ItemStack stack = new ItemStack(Items.PAPER);
         stack.set(DataComponents.USE_COOLDOWN, new UseCooldown(1.0F, Optional.of(BlockClover.id(id))));
         return stack;
      }));
   }

   public record Mana(double dropCooldown) {
   }

   public record Motion(int from, int to, String tier, double factor) implements CloverCastMobility.Window {
   }

   public record Page(
      String move,
      int mana,
      int cooldown,
      int commit,
      int busyTo,
      int range,
      double radius,
      double height,
      double inner,
      int tell,
      int active,
      int end,
      List<Integer> pulse,
      List<CloverLotusKit.Motion> motion,
      int sectors,
      double breachDamage,
      double breachWidth,
      double breachHeight,
      int refill,
      double slow,
      int slowTicks,
      List<Double> slowRepeat,
      int slowReset,
      int impact,
      int damage,
      int bindTicks,
      int immunity,
      int pressCut,
      int pressGap,
      int allies,
      int revealedTicks,
      int board,
      double boardRange,
      double distance,
      Map<String, Integer> beats,
      double halfWidth,
      double halfLength,
      List<List<Double>> seats,
      int steerTo,
      double steerSpeed,
      double pad,
      int captureTo,
      boolean bloom,
      double assistCone,
      double assistPull,
      double assistLateral,
      double assistClose,
      double assistCloseCone,
      int lagTrailTicks,
      double lagTrailBand,
      double lagTrailMaxStep,
      double leadFactor,
      int leadMaxTicks,
      double leadMaxSpeed,
      int pingLockMax,
      int contactLock,
      int slowLinger,
      boolean throughAttack,
      int live,
      int pulseCap
   ) {
      public int mark() {
         return this.move.equals("lotus_degenerate_kings_smoke_prison") ? this.tell : this.commit;
      }

      public int lock() {
         return this.steerTo > 0 ? this.steerTo : this.mark();
      }

      public boolean crossTrack() {
         return this.move.equals("lotus_smoke_binding_cross_prison") && this.leadFactor > 0.0;
      }

      public int opens() {
         return this.live > 0 ? this.live : this.active;
      }

      public boolean contact() {
         return this.bloom || this.live > 0;
      }

      public int cap() {
         return this.pulseCap > 0 ? this.pulseCap : (this.bloom ? this.pulse.size() : Integer.MAX_VALUE);
      }

      public int captureEnd() {
         return this.captureTo > 0 ? this.captureTo : this.impact;
      }

      public double speed(long age) {
         for (CloverLotusKit.Motion m : this.motion) {
            if (age >= m.from && age < m.to) {
               return m.factor;
            }
         }

         return 1.0;
      }

      public double speed(long age, LotusSkillRules.Leaves leaves) {
         return LotusSkillRules.castMoveFactor(this, leaves, age);
      }
   }
}
