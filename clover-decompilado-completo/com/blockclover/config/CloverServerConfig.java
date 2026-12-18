package com.blockclover.config;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.stats.StatsTable;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Util;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;

public final class CloverServerConfig {
   public static final ModConfigSpec SPEC;
   private static final ConfigValue<String> RELEASE_STAGE;
   private static final ConfigValue<String> STORE_URL;
   private static final ConfigValue<String> ICEEMAN_UUID;
   private static final ConfigValue<String> CRAYONS_UUID;
   private static CompletableFuture<Void> bindingSave = CompletableFuture.completedFuture(null);
   private static final DoubleValue XP_RATE;
   private static final BooleanValue FARMING_ENABLED;
   private static final IntValue[] RARITY_WEIGHTS;
   private static final DoubleValue HUNGER_DRAIN_RATE;
   private static final IntValue COMBAT_TELEMETRY_MAX_FILES;
   private static final BooleanValue MAP_UPDATE_BACKUP;
   private static final BooleanValue AUTO_DOORS;
   private static final BooleanValue PUBLIC_EVENTS;
   private static final IntValue PUBLIC_INTERVAL;
   private static final IntValue PUBLIC_MINIMUM;
   private static final BooleanValue SKILL_TREES;
   private static final BooleanValue RELICS;
   private static final IntValue PARTY_SIZE;
   private static final IntValue RESET_COOLDOWN;
   private static final BooleanValue LOCATOR_PARTY_ONLY;
   private static final IntValue LOCATOR_UPDATE_INTERVAL;
   private static final BooleanValue SPAWNING_OPTIMIZE;
   private static final IntValue SPAWNING_MAX_SLICE_DIVISOR;
   private static final IntValue SPAWNING_SLICE_CHUNK_THRESHOLD;

   private CloverServerConfig() {
   }

   public static List<String> economyViewers() {
      return SPEC.isLoaded()
         ? List.of((String)ICEEMAN_UUID.get(), (String)CRAYONS_UUID.get())
         : List.of((String)ICEEMAN_UUID.getDefault(), (String)CRAYONS_UUID.getDefault());
   }

   public static void bindEconomyViewer(int slot, UUID uuid) {
      if (SPEC.isLoaded()) {
         ConfigValue<String> entry = List.of(ICEEMAN_UUID, CRAYONS_UUID).get(slot);
         if ("pending".equals(entry.get())) {
            String value = uuid.toString();
            entry.set(value);
            bindingSave = bindingSave.thenRunAsync(() -> {
               if (SPEC.isLoaded() && value.equals(entry.get())) {
                  SPEC.save();
               }
            }, Util.ioPool()).exceptionally(error -> {
               BlockClover.LOGGER.error("Cannot persist Kingdom Records UUID. Check server config before restarting", error);
               return null;
            });
         }
      }
   }

   public static void qaEconomyViewers(List<String> viewers) {
      if (FMLEnvironment.isProduction()) {
         throw new IllegalStateException("Development only");
      } else if (viewers.size() != 2) {
         throw new IllegalArgumentException("Expected two viewer slots");
      } else {
         ICEEMAN_UUID.set(viewers.get(0));
         CRAYONS_UUID.set(viewers.get(1));
      }
   }

   private static String defaultStoreUrl() {
      try {
         String var2;
         try (InputStream in = CloverServerConfig.class.getResourceAsStream("/blockclover/store_link.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing store_link.json");
            }

            String url = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().get("url").getAsString();
            if (!validStoreUrl(url)) {
               throw new IllegalStateException("Invalid store_link.json URL");
            }

            var2 = url;
         }

         return var2;
      } catch (IOException var5) {
         throw new IllegalStateException("Cannot read store_link.json", var5);
      }
   }

   static boolean validStoreUrl(Object value) {
      if (value instanceof String url && url.length() <= 2048) {
         try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme())
               && uri.getHost() != null
               && uri.getUserInfo() == null
               && uri.getPort() != 0
               && uri.getPort() <= 65535;
         } catch (IllegalArgumentException var3) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static String storeUrl() {
      if (!SPEC.isLoaded()) {
         return (String)STORE_URL.getDefault();
      } else {
         String url = (String)STORE_URL.get();
         return validStoreUrl(url) ? url : (String)STORE_URL.getDefault();
      }
   }

   public static double xpRate() {
      return SPEC.isLoaded() ? (Double)XP_RATE.get() : (Double)XP_RATE.getDefault();
   }

   public static boolean farmingEnabled() {
      return SPEC.isLoaded() ? (Boolean)FARMING_ENABLED.get() : (Boolean)FARMING_ENABLED.getDefault();
   }

   public static double hungerDrainRate() {
      return SPEC.isLoaded() ? (Double)HUNGER_DRAIN_RATE.get() : (Double)HUNGER_DRAIN_RATE.getDefault();
   }

   public static int combatTelemetryMaxFiles() {
      return SPEC.isLoaded() ? (Integer)COMBAT_TELEMETRY_MAX_FILES.get() : (Integer)COMBAT_TELEMETRY_MAX_FILES.getDefault();
   }

   public static boolean mapUpdateBackup() {
      return SPEC.isLoaded() ? (Boolean)MAP_UPDATE_BACKUP.get() : (Boolean)MAP_UPDATE_BACKUP.getDefault();
   }

   public static boolean autoDoorsEnabled() {
      return SPEC.isLoaded() ? (Boolean)AUTO_DOORS.get() : (Boolean)AUTO_DOORS.getDefault();
   }

   public static boolean publicEvents() {
      return SPEC.isLoaded() ? (Boolean)PUBLIC_EVENTS.get() : (Boolean)PUBLIC_EVENTS.getDefault();
   }

   public static int publicInterval() {
      return SPEC.isLoaded() ? (Integer)PUBLIC_INTERVAL.get() : (Integer)PUBLIC_INTERVAL.getDefault();
   }

   public static int publicMinimum() {
      return SPEC.isLoaded() ? (Integer)PUBLIC_MINIMUM.get() : (Integer)PUBLIC_MINIMUM.getDefault();
   }

   public static int resetCooldownSeconds() {
      return SPEC.isLoaded() ? (Integer)RESET_COOLDOWN.get() : (Integer)RESET_COOLDOWN.getDefault();
   }

   public static String releaseStage() {
      return SPEC.isLoaded() ? (String)RELEASE_STAGE.get() : (String)RELEASE_STAGE.getDefault();
   }

   public static void qaReleaseStage(String stage) {
      if (FMLEnvironment.isProduction()) {
         throw new IllegalStateException("Development only");
      } else {
         RELEASE_STAGE.set(stage);
      }
   }

   public static int partySize() {
      return SPEC.isLoaded() ? (Integer)PARTY_SIZE.get() : (Integer)PARTY_SIZE.getDefault();
   }

   public static boolean locatorPartyOnly() {
      return SPEC.isLoaded() ? (Boolean)LOCATOR_PARTY_ONLY.get() : (Boolean)LOCATOR_PARTY_ONLY.getDefault();
   }

   public static int locatorUpdateIntervalTicks() {
      return SPEC.isLoaded() ? (Integer)LOCATOR_UPDATE_INTERVAL.get() : (Integer)LOCATOR_UPDATE_INTERVAL.getDefault();
   }

   public static boolean spawningOptimize() {
      return SPEC.isLoaded() ? (Boolean)SPAWNING_OPTIMIZE.get() : (Boolean)SPAWNING_OPTIMIZE.getDefault();
   }

   public static int spawningMaxSliceDivisor() {
      return SPEC.isLoaded() ? (Integer)SPAWNING_MAX_SLICE_DIVISOR.get() : (Integer)SPAWNING_MAX_SLICE_DIVISOR.getDefault();
   }

   public static int spawningSliceChunkThreshold() {
      return SPEC.isLoaded() ? (Integer)SPAWNING_SLICE_CHUNK_THRESHOLD.get() : (Integer)SPAWNING_SLICE_CHUNK_THRESHOLD.getDefault();
   }

   public static boolean skillTreesEnabled() {
      return SPEC.isLoaded() ? (Boolean)SKILL_TREES.get() : (Boolean)SKILL_TREES.getDefault();
   }

   public static boolean relicsEnabled() {
      return SPEC.isLoaded() ? (Boolean)RELICS.get() : (Boolean)RELICS.getDefault();
   }

   static boolean initialTowerTable(int[] tiers) {
      int uncommon = (Integer)RARITY_WEIGHTS[GrimoirePoolRules.RARITIES.indexOf("uncommon")].getDefault();
      return Arrays.equals(tiers, new int[]{720, 130, 80, 50, 15, 5})
         || Arrays.equals(tiers, new int[]{530, 250, 150, 50, 15, 5})
         || Arrays.equals(tiers, new int[]{510, uncommon, 320, 150, 15, 5})
         || Arrays.equals(tiers, new int[]{510, uncommon, 270, 200, 15, 5})
         || Arrays.equals(tiers, new int[]{680, uncommon, 250, 50, 15, 5});
   }

   public static boolean updateInitialTowerTable() {
      if (SPEC.isLoaded() && initialTowerTable(rarityWeights())) {
         for (IntValue value : RARITY_WEIGHTS) {
            value.set((Integer)value.getDefault());
         }

         SPEC.save();
         return true;
      } else {
         return false;
      }
   }

   public static int[] rarityWeights() {
      int[] weights = new int[RARITY_WEIGHTS.length];
      boolean loaded = SPEC.isLoaded();

      for (int i = 0; i < weights.length; i++) {
         weights[i] = loaded ? (Integer)RARITY_WEIGHTS[i].get() : (Integer)RARITY_WEIGHTS[i].getDefault();
      }

      return weights;
   }

   static {
      Builder builder = new Builder();
      builder.push("admin");
      ICEEMAN_UUID = builder.comment(
            new String[]{
               "Kingdom Records purchase data. 'pending' binds Iceeman__ once on authenticated login.",
               "Set a quoted account UUID to replace it or 'disabled' to revoke it. Operator status is also required."
            }
         )
         .translation("blockclover.config.admin_iceeman")
         .define("iceemanUuid", "pending");
      CRAYONS_UUID = builder.comment("Same as iceemanUuid. 'pending' binds CrayonsForDinner once on authenticated login.")
         .translation("blockclover.config.admin_crayons")
         .define("crayonsUuid", "pending");
      builder.pop();
      builder.push("store");
      STORE_URL = builder.comment("HTTPS webstore address shown in Minecraft's link confirmation.")
         .translation("blockclover.config.store_url")
         .define("url", defaultStoreUrl(), CloverServerConfig::validStoreUrl);
      builder.pop();
      builder.push("release");
      RELEASE_STAGE = builder.comment("Last open stage in data/blockclover/release/roadmap.json. Unknown names keep only Hage open.")
         .translation("blockclover.config.release_stage")
         .define("stage", "hage");
      builder.pop();
      builder.push("levelling");
      XP_RATE = builder.comment(
            new String[]{
               "XP rate for kills and other repeatable XP (D-021). 1 = the designed pace, 2 = twice as fast.",
               "Never applies to one-time XP such as story missions or first visits."
            }
         )
         .translation("blockclover.config.xp_rate")
         .defineInRange("xpRate", StatsTable.get().xp().antiFarm().serverRate(), 0.0, 100.0);
      builder.pop();
      builder.push("stats");
      RESET_COOLDOWN = builder.comment("Seconds a player waits between Training Point resets from the stat sheet. 0 = no cooldown (labels-and-stat-reset.md).")
         .translation("blockclover.config.reset_cooldown")
         .defineInRange("resetCooldownSeconds", 0, 0, 604800);
      builder.pop();
      builder.push("farming");
      FARMING_ENABLED = builder.comment("Enable field chores and the churchyard stove in Hage.")
         .translation("blockclover.config.farming_enabled")
         .define("enabled", true);
      builder.pop();
      builder.push("ceremony");
      builder.comment(
            new String[]{
               "Tower and reroll weights per rarity. Books within a rarity have equal chances.",
               "The old leaf weights and [ceremony.books] overrides are ignored.",
               "Set a rarity to 0 to skip it. If all are 0 the defaults apply."
            }
         )
         .translation("blockclover.config.ceremony.rarities")
         .push("rarities");
      int[] defaults = GrimoirePoolRules.defaultRarityWeights();
      RARITY_WEIGHTS = new IntValue[defaults.length];

      for (int i = 0; i < defaults.length; i++) {
         String rarity = GrimoirePoolRules.RARITIES.get(i);
         RARITY_WEIGHTS[i] = builder.translation("blockclover.config.ceremony.rarities." + rarity).defineInRange(rarity, defaults[i], 0, 1000000);
      }

      builder.pop();
      builder.pop();
      builder.push("hunger");
      HUNGER_DRAIN_RATE = builder.comment("How fast players get hungry. 1 = vanilla, 0.5 = half as fast, 0 = never.")
         .translation("blockclover.config.hunger_drain_rate")
         .defineInRange("drainRate", 0.5, 0.0, 10.0);
      builder.pop();
      builder.push("combat");
      COMBAT_TELEMETRY_MAX_FILES = builder.comment("Maximum number of combat telemetry JSON files kept in logs/blockclover-combat/ before pruning oldest.")
         .translation("blockclover.config.combat_telemetry_max_files")
         .defineInRange("telemetryMaxFiles", 200, 10, 5000);
      builder.pop();
      builder.push("doors");
      AUTO_DOORS = builder.comment("Wooden doors open when a player walks up and close when nobody is near (AUTOMATIC_DOORS.md).")
         .translation("blockclover.config.auto_doors")
         .define("automatic", true);
      builder.pop();
      builder.push("skills");
      SKILL_TREES = builder.comment(
            new String[]{
               "Enable grimoire skill trees (docs/design/skill-trees/GAME_PORT.md). On since 2026-12-10.",
               "Renamed from pre-release skillTrees so saved Dec 9-10 dev configs do not keep trees disabled."
            }
         )
         .translation("blockclover.config.skill_trees")
         .define("grimoireSkillTrees", true);
      builder.pop();
      builder.push("relics");
      RELICS = builder.comment(
            new String[]{
               "Enable ancient tomes and spell scrolls (docs/design/tomes-scrolls/PLAN.md). On in test jars since 2026-12-11.",
               "System is in test: set false on player servers to turn it off; always on in development runs."
            }
         )
         .translation("blockclover.config.relics_enabled")
         .define("enabled", true);
      builder.pop();
      builder.push("parties");
      PARTY_SIZE = builder.comment("Most players in one party (docs/design/wave-2026-12-10/parties.md). Party members can't hurt each other.")
         .translation("blockclover.config.party_size")
         .defineInRange("size", 4, 2, 8);
      builder.pop();
      builder.push("mapUpdates");
      MAP_UPDATE_BACKUP = builder.comment("Archive the last saved terrain NBT of each affected chunk before applying a release.")
         .translation("blockclover.config.map_update_backup")
         .define("backup", true);
      builder.pop();
      builder.push("publicEvents");
      PUBLIC_EVENTS = builder.comment("Announce cooperative Hage events on dedicated servers.").define("enabled", true);
      PUBLIC_INTERVAL = builder.comment("Minutes between public rallies.").defineInRange("intervalMinutes", 60, 1, 1440);
      PUBLIC_MINIMUM = builder.comment("Online players needed to announce a rally.").defineInRange("minimumPlayers", 2, 1, 500);
      builder.pop();
      builder.push("locator");
      LOCATOR_PARTY_ONLY = builder.comment(
            new String[]{
               "Limit player locator bar markers to party members so busy servers avoid quadratic player-to-player waypoint traffic.",
               "Set false to show all eligible players as in vanilla (docs/performance/SERVER_PERFORMANCE_2026-12-10.md)."
            }
         )
         .translation("blockclover.config.locator_party_only")
         .define("partyOnly", true);
      LOCATOR_UPDATE_INTERVAL = builder.comment(
            "Server ticks between movement-driven locator bar updates (5 = 4 Hz). Party, boss-arena, crouch and game-rule changes still apply immediately."
         )
         .translation("blockclover.config.locator_update_interval")
         .defineInRange("updateIntervalTicks", 5, 1, 20);
      builder.pop();
      builder.push("spawning");
      SPAWNING_OPTIMIZE = builder.comment(
            new String[]{
               "Optimize vanilla natural mob spawning on busy servers using a rolling chunk slice, empty-chunk/category skipping and spatial player lookups.",
               "Small servers and single player stay on vanilla per-tick cadence while loaded spawning chunks remain at or below sliceChunkThreshold.",
               "Set false to restore unmodified vanilla natural spawning (docs/performance/SERVER_PERFORMANCE_2026-12-10.md)."
            }
         )
         .translation("blockclover.config.spawning_optimize")
         .define("optimize", true);
      SPAWNING_MAX_SLICE_DIVISOR = builder.comment(
            new String[]{
               "Maximum rolling slice divisor for natural mob spawning on busy servers (1 = vanilla every chunk every tick, 4 = each chunk runs every 4 ticks).",
               "Passive animals (CREATURE) keep their exact vanilla 1-in-400-tick cadence spread across the slice."
            }
         )
         .translation("blockclover.config.spawning_max_slice_divisor")
         .defineInRange("maxSliceDivisor", 4, 1, 8);
      SPAWNING_SLICE_CHUNK_THRESHOLD = builder.comment(
            new String[]{
               "Loaded natural-spawning chunk count below which rolling slicing stays at 1 (exact vanilla per-tick cadence).",
               "Single player (~289 chunks) and small 1-2 player servers stay below 600."
            }
         )
         .translation("blockclover.config.spawning_slice_chunk_threshold")
         .defineInRange("sliceChunkThreshold", 600, 64, 16384);
      builder.pop();
      SPEC = builder.build();
   }
}
