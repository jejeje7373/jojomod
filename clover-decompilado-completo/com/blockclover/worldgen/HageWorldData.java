package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2IntMap.Entry;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

public final class HageWorldData {
   private static final String ROOT = "/data/blockclover/hage/";
   public static final short NO_CUT = 32767;
   public final int x0;
   public final int z0;
   public final int w;
   public final int d;
   public final short[] height;
   public final byte[] surface;
   public final byte[] deco;
   public final short[] cut;
   private final Int2IntOpenHashMap excavations = new Int2IntOpenHashMap();
   private static final int NO_EXCAVATION = 2147418112;
   public final JsonObject terrain;
   public final JsonObject swaps;
   public final HageStrata strata;
   public final List<HagePlanner.Template> templates = new ArrayList<>();
   public final BitSet treePlacements = new BitSet();
   public final List<HagePlanner.Placement> placements = new ArrayList<>();
   public final Long2ObjectOpenHashMap<int[]> byChunk;

   private HageWorldData() {
      this.terrain = json("world/terrain.json");
      this.swaps = json("world/swaps.json");
      JsonObject plan = json("world/plan.json");
      JsonObject templateGround = json("world/template_ground.json");
      JsonObject region = this.terrain.getAsJsonObject("region");
      this.x0 = region.get("x0").getAsInt();
      this.z0 = region.get("z0").getAsInt();
      this.w = region.get("w").getAsInt();
      this.d = region.get("d").getAsInt();
      int n = this.w * this.d;

      byte[] raw;
      try (InputStream in = new GZIPInputStream(open("world/terrain.bin.gz"), 65536)) {
         raw = in.readAllBytes();
      } catch (IOException var20) {
         throw new UncheckedIOException(var20);
      }

      if (raw.length != 4 * n) {
         throw new IllegalStateException("terrain.bin.gz holds " + raw.length + " bytes, expected " + 4 * n);
      } else {
         this.height = new short[n];
         ByteBuffer.wrap(raw, 0, 2 * n).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(this.height);
         this.surface = Arrays.copyOfRange(raw, 2 * n, 3 * n);
         this.deco = Arrays.copyOfRange(raw, 3 * n, 4 * n);
         this.strata = new HageStrata(this.terrain.getAsJsonObject("strata"));
         Map<String, Integer> byId = new HashMap<>();
         JsonObject inline = plan.has("propTemplates") ? plan.getAsJsonObject("propTemplates") : new JsonObject();
         this.cut = new short[n];
         this.excavations.defaultReturnValue(2147418112);
         Arrays.fill(this.cut, (short)32767);

         for (String list : new String[]{"builds", "trees", "props"}) {
            for (JsonElement e : plan.getAsJsonArray(list)) {
               JsonObject p = e.getAsJsonObject();
               String t = p.get("t").getAsString();
               int ti = byId.computeIfAbsent(t, k -> {
                  JsonArray omissions = templateGround.getAsJsonArray(k);
                  this.templates.add(inline.has(k) ? HagePlanner.Template.of(k, inline.getAsJsonObject(k), omissions) : readTemplate(k, omissions));
                  return this.templates.size() - 1;
               });
               HagePlanner.Placement pl = HagePlanner.Placement.of(
                  ti, this.templates.get(ti), p.get("x").getAsInt(), p.get("y").getAsInt(), p.get("z").getAsInt(), p.get("rot").getAsInt()
               );
               if (list.equals("trees")) {
                  this.treePlacements.set(this.placements.size());
               }

               this.placements.add(pl);
               if (list.equals("builds")) {
                  if (p.has("terrain") && p.get("terrain").getAsString().equals("mountain")) {
                     this.addMountainCut(this.templates.get(ti), pl);
                  } else {
                     this.addCut(this.templates.get(ti), pl);
                  }
               }
            }
         }

         this.byChunk = HagePlanner.indexByChunk(this.placements);
      }
   }

   public static HageWorldData load() {
      return new HageWorldData();
   }

   private void addCut(HagePlanner.Template t, HagePlanner.Placement p) {
      int[] b = t.blocks();

      for (int i = 0; i < b.length; i += 4) {
         if (b[i + 1] <= 0) {
            int x = p.x() + HagePlanner.rotX(b[i], b[i + 2], p.rot(), t.w(), t.d());
            int z = p.z() + HagePlanner.rotZ(b[i], b[i + 2], p.rot(), t.w(), t.d());
            if (this.inRegion(x, z)) {
               int k = this.index(x, z);
               this.cut[k] = (short)Math.min(this.cut[k], p.y() + b[i + 1] - 1);
            }
         }
      }
   }

   private void addMountainCut(HagePlanner.Template t, HagePlanner.Placement p) {
      int[] blocks = t.blocks();
      Int2IntOpenHashMap columns = new Int2IntOpenHashMap();
      columns.defaultReturnValue(2147418112);

      for (int i = 0; i < blocks.length; i += 4) {
         int x = p.x() + HagePlanner.rotX(blocks[i], blocks[i + 2], p.rot(), t.w(), t.d());
         int z = p.z() + HagePlanner.rotZ(blocks[i], blocks[i + 2], p.rot(), t.w(), t.d());
         if (this.inRegion(x, z)) {
            int key = this.index(x, z);
            int y = p.y() + blocks[i + 1];
            int old = columns.get(key);
            int low = old == 2147418112 ? y : Math.min(y, old >> 16);
            int high = old == 2147418112 ? y : Math.max(y, (short)old);
            columns.put(key, low << 16 | high & 65535);
         }
      }

      ObjectIterator var13 = columns.int2IntEntrySet().iterator();

      while (var13.hasNext()) {
         Entry entry = (Entry)var13.next();
         int key = entry.getIntKey();
         int span = entry.getIntValue();
         this.excavations.put(key, span);
         if (this.height[key] >= span >> 16 && this.height[key] <= (short)span) {
            this.cut[key] = (short)((span >> 16) - 1);
         }
      }
   }

   int excavation(int column) {
      return this.excavations.get(column);
   }

   public boolean inRegion(int x, int z) {
      return x >= this.x0 && z >= this.z0 && x < this.x0 + this.w && z < this.z0 + this.d;
   }

   public int index(int x, int z) {
      return (z - this.z0) * this.w + (x - this.x0);
   }

   public int top(int i) {
      return Math.min(this.height[i], this.cut[i]);
   }

   private static InputStream open(String path) {
      InputStream in = HageWorldData.class.getResourceAsStream("/data/blockclover/hage/" + path);
      if (in == null) {
         throw new IllegalStateException("missing Hage data /data/blockclover/hage/" + path);
      } else {
         return in;
      }
   }

   private static HagePlanner.Template readTemplate(String id, JsonArray terrainEntries) {
      try {
         JsonReader reader = new JsonReader(new InputStreamReader(open("builds/" + id + ".json"), StandardCharsets.UTF_8));

         HagePlanner.Template var3;
         try {
            var3 = HagePlanner.Template.read(id, reader, terrainEntries);
         } catch (Throwable var6) {
            try {
               reader.close();
            } catch (Throwable var5) {
               var6.addSuppressed(var5);
            }

            throw var6;
         }

         reader.close();
         return var3;
      } catch (IOException var7) {
         throw new UncheckedIOException("Reading Hage template " + id, var7);
      }
   }

   private static JsonObject json(String path) {
      try {
         JsonObject var2;
         try (InputStreamReader r = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            var2 = JsonParser.parseReader(r).getAsJsonObject();
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }
}
