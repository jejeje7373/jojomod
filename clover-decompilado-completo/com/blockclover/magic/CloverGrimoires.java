package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class CloverGrimoires {
   public static final String ASTA_SWORD = "asta_demon_slayer_sword";
   private static final String MOVES_DIR = "/assets/blockclover/moves/";
   private static final Map<String, List<String>> PAGES = Map.ofEntries(
      Map.entry("asta", List.of("asta_demon_slayer_leap_slam", "asta_demon_slayer_flank_lunge")),
      Map.entry("hage_three_leaf", List.of("hage_three_leaf_mana_bolt")),
      Map.entry("heath", CloverHeathKit.PAGES),
      Map.entry("lotus", CloverLotusKit.PAGES),
      Map.entry("luck", CloverLuckKit.PAGES),
      Map.entry("mimosa", CloverMimosaKit.PAGES),
      Map.entry("magna", CloverMagnaKit.PAGES),
      Map.entry("mars", CloverMarsKit.PAGES),
      Map.entry("noelle", CloverNoelleKit.PAGES),
      Map.entry("revchi", CloverRevchiKit.PAGES),
      Map.entry("sekke", CloverSekkeKit.PAGES),
      Map.entry("yuno", CloverYunoKit.PAGES)
   );
   private static final Map<String, String> MODES = Map.of(
      "yuno", "yuno_spirit_dive", "asta", "asta_demon_slayer_sword", "mimosa", "mimosa_princess_healing_flower_robe", "mars", "mars_heavy_armored_titan"
   );
   private static final Map<String, String> MODE_COMBOS = Map.of();
   private static final Map<String, String> LOCK_BEAT = Map.ofEntries(
      Map.entry("mage_tide_ward", "release"),
      Map.entry("scroll_steel_bulwark", "release"),
      Map.entry("scroll_sky_spear_thunderfall", "release"),
      Map.entry("scroll_falling_bell", "release"),
      Map.entry("scroll_veil_of_night", "release"),
      Map.entry("scroll_great_tree_sanctuary", "release"),
      Map.entry("scroll_lullaby_of_dreams", "release"),
      Map.entry("scroll_abyssal_whirlpool", "release"),
      Map.entry("lotus_degenerate_kings_smoke_prison", "release"),
      Map.entry("lotus_smoke_binding_cross_prison", "release"),
      Map.entry("tome_reversal", "release")
   );
   private static final Map<String, Integer> LOCK_TICKS = Map.ofEntries(
      Map.entry("warden_ink_lances", 18),
      Map.entry("warden_folio_slam", 4),
      Map.entry("warden_keepers_verdict", 2),
      Map.entry("warden_reversal_release", 2),
      Map.entry("warden_three_vows", 10),
      Map.entry("warden_seal_brands", 7),
      Map.entry("bandit_mana_lash", 11),
      Map.entry("scroll_earthshaker_spires", 24),
      Map.entry("tome_confinement", 17),
      Map.entry("tome_binding", 17),
      Map.entry("mage_water_lash", 14),
      Map.entry("mage_gale_fan", 16),
      Map.entry("mage_ember_bolt", 16),
      Map.entry("mage_gust_push", 4),
      Map.entry("mage_flame_ring", 14),
      Map.entry("mage_blaze_lance", 6),
      Map.entry("mage_cinder_burst", 4),
      Map.entry("mage_inferno_wave", 9)
   );
   @Nullable
   private static CloverGrimoires.Loaded loaded;

   public static boolean banditSpell(String move) {
      return move.startsWith("bandit_") && !move.equals("bandit_mana_lash");
   }

   public static boolean hideoutSpell(String move) {
      return move.startsWith("kiln_")
         || move.startsWith("echo_")
         || move.startsWith("bell_")
         || move.equals("scroll_requiem_of_echoes")
         || move.equals("scroll_falling_bell")
         || move.equals("scroll_murmuration")
         || move.equals("scroll_ember_ash_storm")
         || move.equals("scroll_crimson_meteor");
   }

   private CloverGrimoires() {
   }

   private static synchronized CloverGrimoires.Loaded loaded() {
      if (loaded == null) {
         Map<String, CloverGrimoires.Move> moves = moves(CloverCastTable.get(), CloverGrimoires::moveJson);
         loaded = new CloverGrimoires.Loaded(books(CloverCastTable.get(), moves), npcBooks(CloverCastTable.get()), moves);
      }

      return loaded;
   }

   public static List<CloverGrimoires.Book> books() {
      return loaded().books();
   }

   public static List<CloverGrimoires.Book> npcBooks() {
      return loaded().npcBooks();
   }

   @Nullable
   public static CloverGrimoires.Book book(@Nullable String id) {
      return Stream.concat(books().stream(), npcBooks().stream()).filter(book -> book.id().equals(id)).findFirst().orElse(null);
   }

   @Nullable
   public static CloverGrimoires.Move move(String moveId) {
      return loaded().moves().get(moveId);
   }

   @Nullable
   public static String combo(@Nullable String mode) {
      return mode == null ? null : MODE_COMBOS.get(mode);
   }

   @Nullable
   public static CloverGrimoires.Book bookOf(String moveId) {
      CloverCastTable.CastRow row = CloverCastTable.get().cast(moveId);
      return row == null ? null : book(row.grimoire());
   }

   static Map<String, CloverGrimoires.Move> moves(CloverCastTable table, Function<String, JsonObject> json) {
      Map<String, CloverGrimoires.Move> out = new LinkedHashMap<>();

      for (CloverCastTable.CastRow row : table.casts().values()) {
         JsonObject move = json.apply(row.id());

         try {
            CloverCastTable.CastRow cast = move != null && move.has("cast") && move.get("cast").isJsonObject()
               ? CloverCastRigCore.merged(row, move.getAsJsonObject("cast"))
               : row;
            JsonElement last = move == null ? null : move.get("lastTick");
            int end = tick(cast, "end");
            int lockTick = LOCK_TICKS.containsKey(row.id())
               ? LOCK_TICKS.get(row.id())
               : tick(
                  cast,
                  LOCK_BEAT.getOrDefault(row.id(), !row.id().startsWith("knight_") && !banditSpell(row.id()) && !hideoutSpell(row.id()) ? "travel" : "release")
               );
            out.put(
               row.id(),
               new CloverGrimoires.Move(
                  row.id(),
                  tick(cast, "flip"),
                  tick(cast, "glow"),
                  tick(cast, "release"),
                  tick(cast, "travel"),
                  tick(cast, "impact"),
                  tick(cast, "dissipate"),
                  end,
                  Math.max(end, last == null ? 0 : (int)Math.ceil(last.getAsDouble())),
                  lockTick,
                  CloverCastRigCore.is(move, "aim", "point"),
                  CloverCastRigCore.is(move, "layer", "upper")
                     || row.id().equals("magna_exploding_fireball")
                     || row.id().equals("magna_exploding_buckshot")
                     || row.id().equals("magna_flame_rope_binding")
                     || row.id().equals("sekke_mana_blast")
                     || row.id().equals("sekke_mana_whip")
                     || row.id().equals("sekke_poison_lizard")
                     || row.id().equals("noelle_sea_dragons_waterball")
                     || row.id().equals("noelle_water_shield")
                     || row.id().equals("luck_thunder_god_boots")
                     || row.id().equals("luck_thunder_god_gloves")
                     || row.id().equals("luck_thunderclap_crumbling_orb")
               )
            );
         } catch (IllegalStateException var10) {
            BlockClover.LOGGER.error("Cast {} is left out: {}", row.id(), var10.getMessage());
         }
      }

      return Collections.unmodifiableMap(out);
   }

   static List<CloverGrimoires.Book> books(CloverCastTable table, Map<String, CloverGrimoires.Move> moves) {
      List<CloverGrimoires.Book> out = new ArrayList<>();

      for (CloverCastTable.Book book : table.books()) {
         List<String> ids = GrimoirePathRules.order(book.id(), PAGES.getOrDefault(book.id(), book.castId() == null ? List.of() : List.of(book.castId())));
         out.add(
            new CloverGrimoires.Book(
               book.id(), book.item(), book.label(), ids.stream().filter(moves::containsKey).map(moves::get).toList(), MODES.get(book.id())
            )
         );
      }

      return List.copyOf(out);
   }

   private static List<CloverGrimoires.Book> npcBooks(CloverCastTable table) {
      List<CloverGrimoires.Book> out = new ArrayList<>();
      if (table.json().has("npcBooks")) {
         for (JsonElement e : table.json().getAsJsonArray("npcBooks")) {
            JsonObject book = e.getAsJsonObject();
            out.add(new CloverGrimoires.Book(book.get("id").getAsString(), "", book.get("label").getAsString(), List.of(), null));
         }
      }

      return List.copyOf(out);
   }

   private static int tick(CloverCastTable.CastRow row, String beat) {
      double value = row.beat(beat);
      if (!Double.isFinite(value)) {
         throw new IllegalStateException("no " + beat + " beat");
      } else {
         return (int)Math.round(value);
      }
   }

   @Nullable
   private static JsonObject moveJson(String moveId) {
      try {
         JsonObject var3;
         try (InputStream in = CloverGrimoires.class.getResourceAsStream("/assets/blockclover/moves/" + moveId + ".json")) {
            if (in == null) {
               return null;
            }

            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var3 = JsonParser.parseReader(reader).getAsJsonObject();
            }
         }

         return var3;
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   public record Book(String id, String item, String label, List<CloverGrimoires.Move> moves, @Nullable String mode) {
      public Book(String id, String item, String label, List<CloverGrimoires.Move> moves, @Nullable String mode) {
         moves = List.copyOf(moves);
         this.id = id;
         this.item = item;
         this.label = label;
         this.moves = moves;
         this.mode = mode;
      }

      @Nullable
      public CloverGrimoires.Move move() {
         return this.moves.isEmpty() ? null : this.moves.getFirst();
      }

      @Nullable
      public CloverGrimoires.Move page(String moveId) {
         for (CloverGrimoires.Move move : this.moves) {
            if (move.id().equals(moveId)) {
               return move;
            }
         }

         return null;
      }
   }

   private record Loaded(List<CloverGrimoires.Book> books, List<CloverGrimoires.Book> npcBooks, Map<String, CloverGrimoires.Move> moves) {
   }

   public record Move(
      String id,
      int flipTick,
      int glowTick,
      int releaseTick,
      int launchTick,
      int impactTick,
      int dissipateTick,
      int endTick,
      int lastTick,
      int lockTick,
      boolean aimPoint,
      boolean upper
   ) {
      public Move(String id, int flipTick, int glowTick, int releaseTick, int launchTick, int impactTick, int dissipateTick, int endTick, int lastTick) {
         this(id, flipTick, glowTick, releaseTick, launchTick, impactTick, dissipateTick, endTick, lastTick, launchTick, false, false);
      }

      public Move(String id, int flipTick, int glowTick, int releaseTick, int impactTick, int dissipateTick, int endTick, int lastTick) {
         this(id, flipTick, glowTick, releaseTick, releaseTick, impactTick, dissipateTick, endTick, lastTick);
      }
   }
}
