package com.blockclover.relic;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.relic.place.PlaceDefs;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RelicData extends SimplePreparableReloadListener<RelicData.Loaded> {
   @Nullable
   private static volatile RelicDefs defs;
   @Nullable
   private static volatile PlaceDefs places;
   @Nullable
   private static volatile RelicDefs bundled;

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> e.addListener(BlockClover.id("relics"), new RelicData()));
   }

   @Nullable
   public static RelicDefs defs() {
      return defs;
   }

   @Nullable
   public static PlaceDefs places() {
      return places;
   }

   public static RelicDefs bundled() {
      RelicDefs b = bundled;
      if (b == null) {
         LinkedHashMap<String, String> tomes = new LinkedHashMap<>();
         LinkedHashMap<String, String> scrolls = new LinkedHashMap<>();
         RelicItemIds.TOMES.forEach(id -> tomes.put(id, classpath("tomes/" + id + ".json")));
         RelicItemIds.SCROLLS.forEach(id -> scrolls.put(id, classpath("scrolls/" + id + ".json")));
         RelicDefs.LoadResult res = RelicDefs.loadLenient(tomes, scrolls, classpath("rules.json"), RelicData::moveBeats);
         if (!res.errors().isEmpty()) {
            BlockClover.LOGGER.error("Relics: refused faulty bundled def(s); all other defs loaded:\n  {}", String.join("\n  ", res.errors()));
         }

         bundled = b = res.defs();
      }

      return b;
   }

   @Nullable
   public static RelicCodecs.CastBeats moveBeats(String moveId) {
      CloverGrimoires.Move move = CloverGrimoires.move(moveId);
      return move == null ? null : new RelicCodecs.CastBeats(move.lockTick(), move.launchTick(), move.lastTick());
   }

   private static String classpath(String file) {
      String path = "/data/blockclover/relic/" + file;

      try {
         String var3;
         try (InputStream in = RelicData.class.getResourceAsStream(path)) {
            if (in == null) {
               throw new IllegalStateException("missing " + path);
            }

            var3 = new String(in.readAllBytes(), StandardCharsets.UTF_8);
         }

         return var3;
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      }
   }

   protected RelicData.Loaded prepare(ResourceManager manager, ProfilerFiller profiler) {
      ArrayList<String> errors = new ArrayList<>();
      RelicDefs relics = null;
      PlaceDefs placeDefs = null;

      try {
         RelicDefs.LoadResult res = RelicDefs.loadLenient(
            folder(manager, "relic/tomes"), folder(manager, "relic/scrolls"), file(manager, "relic/rules.json"), RelicData::moveBeats
         );
         relics = res.defs();
         errors.addAll(res.errors());
      } catch (RuntimeException var8) {
         errors.add(var8.getMessage() != null ? var8.getMessage() : var8.toString());
      }

      try {
         placeDefs = PlaceDefs.load(folder(manager, "relic/places"), file(manager, "relic/place_rules.json"));
      } catch (RuntimeException var7) {
         errors.add(var7.getMessage() != null ? var7.getMessage() : var7.toString());
      }

      return new RelicData.Loaded(relics, placeDefs, List.copyOf(errors));
   }

   protected void apply(RelicData.Loaded loaded, ResourceManager manager, ProfilerFiller profiler) {
      if (loaded.defs() != null) {
         defs = loaded.defs();
      }

      if (loaded.places() != null) {
         places = loaded.places();
      }

      if (!loaded.errors().isEmpty()) {
         String msg = loaded.defs() != null && loaded.places() != null
            ? "Relics: refused faulty def(s); all other defs loaded:\n  {}"
            : "Relics: refused, the previous data stays where load failed:\n  {}";
         BlockClover.LOGGER.error(msg, String.join("\n  ", loaded.errors()));
      }
   }

   private static Map<String, String> folder(ResourceManager manager, String dir) {
      TreeMap<String, String> out = new TreeMap<>();
      manager.listResources(dir, id -> id.getPath().endsWith(".json")).forEach((id, resource) -> {
         if (id.getNamespace().equals("blockclover")) {
            String name = id.getPath().substring(dir.length() + 1, id.getPath().length() - ".json".length());
            if (!name.contains("/")) {
               out.put(name, read(id, resource));
            }
         }
      });
      return out;
   }

   @Nullable
   private static String file(ResourceManager manager, String path) {
      Identifier id = BlockClover.id(path);
      return manager.getResource(id).map(r -> read(id, r)).orElse(null);
   }

   private static String read(Identifier id, Resource resource) {
      try {
         String var3;
         try (InputStream in = resource.open()) {
            var3 = new String(in.readAllBytes(), StandardCharsets.UTF_8);
         }

         return var3;
      } catch (IOException var7) {
         throw new UncheckedIOException(id + ": " + var7.getMessage(), var7);
      }
   }

   record Loaded(@Nullable RelicDefs defs, @Nullable PlaceDefs places, List<String> errors) {
   }
}
