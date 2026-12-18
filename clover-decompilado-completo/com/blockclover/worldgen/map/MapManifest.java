package com.blockclover.worldgen.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class MapManifest {
   private static final String ROOT = "/data/blockclover/hage/map_updates/";
   private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
   private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
   private static final LinkedHashMap<MapManifest.Entry, MapManifest.Patch> RECENT = new LinkedHashMap<>(8, 0.75F, true);
   private static final LinkedHashMap<String, MapManifest.PackedBlob> PACKED_BLOBS = new LinkedHashMap<>(8, 0.75F, true);
   final Map<String, Integer> versions = new HashMap<>();
   final Map<Long, List<MapManifest.Entry>> chunks = new HashMap<>();
   final Set<String> importedMarkers = new HashSet<>();
   String head;

   static MapManifest.Patch patch(List<MapManifest.Run> runs, boolean terrain, boolean furniture, MapFootprints footprints, MapBiomePatch biomes) {
      Map<Integer, BlockState> fixtures = null;
      BitSet targeted = runs.isEmpty() ? null : new BitSet();

      for (MapManifest.Run run : runs) {
         if (run.before() != run.after()) {
            boolean fixture = isFixtureState(run.after());

            for (int y = run.low(); y <= run.high(); y++) {
               int bit = y << 8 | run.z() << 4 | run.x();
               targeted.set(bit);
               if (fixture) {
                  if (fixtures == null) {
                     fixtures = new HashMap<>();
                  }

                  fixtures.put(bit, run.after());
               }
            }
         }
      }

      return new MapManifest.Patch(List.copyOf(runs), terrain, furniture, footprints, biomes, fixtures == null ? Map.of() : Map.copyOf(fixtures), targeted);
   }

   private static boolean isFixtureState(BlockState state) {
      return state.is(BlockTags.BEDS) || state.is(BlockTags.CROPS) || state.is(Blocks.FARMLAND) || state.hasBlockEntity();
   }

   static MapManifest load() {
      try {
         MapManifest var8;
         try (InputStream stream = open("manifest.json")) {
            JsonObject index = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            if (index.get("schema").getAsInt() != 1) {
               throw new IOException("Unsupported map manifest schema");
            }

            MapManifest result = new MapManifest();
            result.versions.put("", 0);

            for (JsonElement item : index.getAsJsonArray("releases")) {
               result.add(item.getAsJsonObject());
            }

            if (result.head == null) {
               throw new IOException("Empty map manifest");
            }

            var8 = result;
         }

         return var8;
      } catch (Exception var7) {
         throw new IllegalStateException("Invalid Hage map release history", var7);
      }
   }

   private void add(JsonObject json) throws IOException {
      int version = json.get("version").getAsInt();
      String parent = optional(json, "parent");
      String marker = optional(json, "marker");
      String furniture = optional(json, "furniture");
      String hash = digest(json.get("hash").getAsString());
      String catalog = digest(json.get("catalog").getAsString());
      if (version == this.versions.size() && Objects.equals(this.head, parent)) {
         if (marker != null) {
            this.importedMarkers.add(marker);
         }

         MapManifest.Release release = new MapManifest.Release(version, hash, attachment(marker), attachment(furniture));
         StringBuilder signed = new StringBuilder()
            .append(version)
            .append('\n')
            .append(orDash(parent))
            .append('\n')
            .append(orDash(marker))
            .append('\n')
            .append(orDash(furniture))
            .append('\n')
            .append(catalog)
            .append('\n');

         for (JsonElement item : json.getAsJsonArray("chunks")) {
            JsonArray row = item.getAsJsonArray();
            int x = row.get(0).getAsInt();
            int z = row.get(1).getAsInt();
            String blob = digest(row.get(2).getAsString());
            List<MapManifest.Entry> entries = this.chunks.computeIfAbsent(ChunkPos.pack(x, z), ignored -> new ArrayList<>());
            if (!entries.isEmpty() && entries.getLast().release == release) {
               throw new IOException("Duplicate map chunk");
            }

            entries.add(new MapManifest.Entry(release, blob, x, z));
            signed.append(x).append(',').append(z).append(',').append(blob).append('\n');
         }

         if (!sha(signed.toString().getBytes(StandardCharsets.UTF_8)).equals(hash)) {
            throw new IOException("Map release hash mismatch: " + version);
         } else {
            this.versions.put(hash, version);
            this.head = hash;
         }
      } else {
         throw new IOException("Broken map ancestry at " + version);
      }
   }

   private static String optional(JsonObject json, String key) {
      return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
   }

   private static String orDash(String value) {
      return value == null ? "-" : value;
   }

   private static AttachmentType<?> attachment(String id) throws IOException {
      return id == null
         ? null
         : (AttachmentType)NeoForgeRegistries.ATTACHMENT_TYPES
            .getOptional(Identifier.parse(id))
            .orElseThrow(() -> new IOException("Unknown historical chunk marker " + id));
   }

   static MapManifest.Patch read(MapManifest.Entry entry) {
      synchronized (RECENT) {
         MapManifest.Patch hit = RECENT.get(entry);
         if (hit != null) {
            return hit;
         }
      }

      MapManifest.Patch patch = decode(entry);
      synchronized (RECENT) {
         RECENT.put(entry, patch);
         if (RECENT.size() > 8) {
            RECENT.pollFirstEntry();
         }

         return patch;
      }
   }

   private static MapManifest.Patch decode(MapManifest.Entry entry) {
      MapManifest.PackedBlob cachedPacked;
      synchronized (PACKED_BLOBS) {
         cachedPacked = PACKED_BLOBS.get(entry.blob);
      }

      if (cachedPacked != null) {
         try {
            return MapPackedRuns.read(cachedPacked.json(), entry.cx, entry.cz, cachedPacked.palette());
         } catch (Exception var20) {
            throw new IllegalStateException("Invalid map payload " + entry.blob, var20);
         }
      } else {
         try {
            MapManifest.Patch var32;
            try (InputStream stream = open("chunks/" + entry.blob + ".json.gz")) {
               byte[] bytes = stream.readAllBytes();
               if (!sha(bytes).equals(entry.blob)) {
                  throw new IOException("Chunk payload hash mismatch");
               }

               try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                  JsonObject json = JsonParser.parseReader(new InputStreamReader(gzip, StandardCharsets.UTF_8)).getAsJsonObject();
                  List<BlockState> palette = new ArrayList<>();

                  for (JsonElement item : json.getAsJsonArray("palette")) {
                     palette.add(STATES.computeIfAbsent(item.getAsString(), MapManifest::resolve));
                  }

                  if (json.has("packed")) {
                     List<BlockState> immutablePalette = List.copyOf(palette);
                     synchronized (PACKED_BLOBS) {
                        PACKED_BLOBS.put(entry.blob, new MapManifest.PackedBlob(json, immutablePalette));
                        if (PACKED_BLOBS.size() > 8) {
                           PACKED_BLOBS.pollFirstEntry();
                        }
                     }

                     return MapPackedRuns.read(json, entry.cx, entry.cz, immutablePalette);
                  }

                  List<MapManifest.Run> runs = new ArrayList<>();
                  boolean terrain = false;
                  boolean furniture = false;

                  for (JsonElement item : json.getAsJsonArray("runs")) {
                     JsonArray row = item.getAsJsonArray();
                     int x = row.get(0).getAsInt();
                     int z = row.get(1).getAsInt();
                     int low = row.get(2).getAsInt();
                     int high = row.get(3).getAsInt();
                     if (x < 0 || x >= 16 || z < 0 || z >= 16 || low < 0 || high >= 656 || high < low) {
                        throw new IOException("Bad Hage cell range");
                     }

                     runs.add(
                        new MapManifest.Run(
                           x,
                           z,
                           low,
                           high,
                           palette.get(row.get(4).getAsInt()),
                           palette.get(row.get(5).getAsInt()),
                           row.size() > 6 && row.get(6).getAsInt() != 0,
                           row.size() > 7 && row.get(7).getAsInt() >= 0 ? palette.get(row.get(7).getAsInt()) : null,
                           row.size() > 8 && row.get(8).getAsInt() >= 0 ? palette.get(row.get(8).getAsInt()) : null
                        )
                     );
                     MapManifest.Run run = runs.getLast();
                     if (run.before != run.after) {
                        if (!run.late && !run.before.hasBlockEntity() && !run.after.hasBlockEntity()) {
                           terrain = true;
                        } else {
                           furniture = true;
                        }
                     }
                  }

                  var32 = patch(runs, terrain, furniture, MapFootprints.read(json, palette, runs), MapBiomePatch.read(json));
               }
            }

            return var32;
         } catch (Exception var25) {
            throw new IllegalStateException("Invalid map payload " + entry.blob, var25);
         }
      }
   }

   private static InputStream open(String name) throws IOException {
      InputStream stream = MapManifest.class.getResourceAsStream("/data/blockclover/hage/map_updates/" + name);
      if (stream == null) {
         throw new IOException("Missing map resource " + name);
      } else {
         return stream;
      }
   }

   private static BlockState resolve(String state) {
      try {
         int split = state.lastIndexOf(64);
         BlockState parsed = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, split < 0 ? state : state.substring(0, split), false).blockState();
         return split < 0 ? parsed : parsed.rotate(Rotation.values()[Integer.parseInt(state.substring(split + 1))]);
      } catch (CommandSyntaxException var3) {
         throw new IllegalArgumentException("Unknown official map state " + state, var3);
      }
   }

   private static String digest(String value) throws IOException {
      if (!SHA256.matcher(value).matches()) {
         throw new IOException("Invalid map digest");
      } else {
         return value;
      }
   }

   private static String sha(byte[] bytes) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
      } catch (NoSuchAlgorithmException var2) {
         throw new AssertionError(var2);
      }
   }

   record Entry(MapManifest.Release release, String blob, int cx, int cz) {
   }

   private record PackedBlob(JsonObject json, List<BlockState> palette) {
   }

   record Patch(
      List<MapManifest.Run> runs,
      boolean terrain,
      boolean furniture,
      MapFootprints footprints,
      MapBiomePatch biomes,
      Map<Integer, BlockState> placedFixtures,
      BitSet targetedCells
   ) {
      BlockState expectedBefore(int bit) {
         if (this.targetedCells != null && this.targetedCells.get(bit)) {
            int x = bit & 15;
            int z = bit >> 4 & 15;
            int y = bit >> 8;

            for (int i = 0; i < this.runs.size(); i++) {
               MapManifest.Run r = this.runs.get(i);
               if (r.x() == x && r.z() == z && y >= r.low() && y <= r.high() && r.before() != r.after()) {
                  return r.before();
               }
            }

            return null;
         } else {
            return null;
         }
      }
   }

   record Release(int version, String hash, AttachmentType<?> marker, AttachmentType<?> furniture) {
   }

   record Run(int x, int z, int low, int high, BlockState before, BlockState after, boolean late, BlockState support, BlockState cap) {
   }
}
