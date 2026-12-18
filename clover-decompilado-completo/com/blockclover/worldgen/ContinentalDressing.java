package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class ContinentalDressing {
   private static final String RESOURCE = "/data/blockclover/continent/dressing.bin.gz";
   private static final int TREE = 128;
   private static final int ROCK = 64;
   private static final int SHRUB = 32;
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();
   private final ContinentalTerrain terrain;
   private final HeadquartersData estates;
   private final CloverCapitalTerrain capital;
   private final SaussyVillageData saussy;
   private final Map<Long, ContinentalDressing.Tile> tiles = new HashMap<>();
   private final BlockState[] blocks;
   private final BlockState[] upper;
   private final BlockState[] slabs;
   private final ContinentalDressing.Tree[][] trees;
   private final int reach;

   public static ContinentalDressing load(HageBaked baked) {
      return load(baked, "/data/blockclover/continent/dressing.bin.gz", null, null, null);
   }

   static ContinentalDressing loadEstates(HageBaked baked, HeadquartersData estates) {
      return load(baked, "/data/blockclover/headquarters/dressing.bin.gz", estates, null, null);
   }

   static ContinentalDressing loadCapital(HageBaked baked, HeadquartersData estates, CloverCapitalTerrain capital) {
      return load(baked, "/data/blockclover/capital/dressing.bin.gz", estates, capital, null);
   }

   static ContinentalDressing loadSaussy(HageBaked baked, SaussyVillageData saussy) {
      return load(baked, "/data/blockclover/saussy/dressing.bin.gz", null, null, saussy);
   }

   private static ContinentalDressing load(HageBaked baked, String path, HeadquartersData estates, CloverCapitalTerrain capital, SaussyVillageData saussy) {
      InputStream raw = ContinentalDressing.class.getResourceAsStream(path);
      if (raw == null) {
         throw new IllegalStateException("Missing continental dressing " + path);
      } else {
         try {
            ContinentalDressing var7;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw, 65536), 65536))) {
               var7 = new ContinentalDressing(baked, in, estates, capital, saussy);
            }

            return var7;
         } catch (IOException var11) {
            throw new UncheckedIOException(var11);
         }
      }
   }

   private ContinentalDressing(HageBaked baked, DataInputStream in, HeadquartersData estates, CloverCapitalTerrain capital, SaussyVillageData saussy) throws IOException {
      this.terrain = baked.continent;
      this.estates = estates;
      this.capital = capital;
      this.saussy = saussy;
      ContinentalDressingArchive archive = new ContinentalDressingArchive(in);
      JsonObject meta = JsonParser.parseString(new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8)).getAsJsonObject();
      JsonArray palette = meta.getAsJsonArray("blocks");
      JsonArray names = meta.getAsJsonArray("templates");
      JsonObject slabNames = meta.getAsJsonObject("slabFor");
      this.blocks = new BlockState[palette.size()];
      this.upper = new BlockState[this.blocks.length];
      this.slabs = new BlockState[this.blocks.length];

      for (int i = 0; i < this.blocks.length; i++) {
         String id = palette.get(i).getAsString();
         String name = id.substring(id.indexOf(58) + 1);
         String properties = name.endsWith("_leaves") ? "[persistent=true]" : "";
         boolean tall = name.equals("large_fern") || name.equals("tall_grass");
         this.blocks[i] = baked.resolve(id + (tall ? "[half=lower]" : properties), null, AIR);
         if (tall) {
            this.upper[i] = baked.resolve(id + "[half=upper]", null, AIR);
         }

         if (slabNames.has(name)) {
            this.slabs[i] = baked.resolve("minecraft:" + slabNames.get(name).getAsString(), null, AIR);
         }

         if (this.blocks[i].isAir() || this.upper[i] != null && this.upper[i].isAir() || this.slabs[i] != null && this.slabs[i].isAir()) {
            throw new IOException("Unresolved continental dressing block " + id);
         }
      }

      this.trees = new ContinentalDressing.Tree[names.size()][4];
      int max = 11;

      for (int i = 0; i < this.trees.length; i++) {
         String namex = names.get(i).getAsString();
         int index = 0;

         while (index < baked.data.templates.size() && !baked.data.templates.get(index).id().equals(namex)) {
            index++;
         }

         if (index == baked.data.templates.size()) {
            throw new IOException("Missing native tree " + namex);
         }

         HagePlanner.Template template = baked.data.templates.get(index);

         for (int rot = 0; rot < 4; rot++) {
            BlockState[] colors = baked.palette(HagePlanner.Placement.of(index, template, 0, 0, 0, rot));
            this.trees[i][rot] = tree(template, rot, colors);
         }

         max = Math.max(max, Math.max(template.w(), template.d()) + 1);
      }

      this.reach = max;

      int first;
      while ((first = in.read()) != -1) {
         int tx = (short)(first << 8 | in.readUnsignedByte());
         int tz = in.readShort();
         int length = in.readInt();
         byte[] bytes = archive.tile(tx, tz, length);
         int[] start = new int[1024];
         Arrays.fill(start, -1);
         int at = 0;

         while (at < length) {
            if (at + 4 > length) {
               throw new IOException("Truncated dressing chunk header");
            }

            int chunk = u16(bytes, at);
            int size = u16(bytes, at + 2);
            if (chunk >= 1024 || start[chunk] >= 0 || at + 4 + size > length) {
               throw new IOException("Invalid dressing chunk");
            }

            start[chunk] = at + 4;
            at += 4 + size;
         }

         if (this.tiles.put(key(tx, tz), new ContinentalDressing.Tile(bytes, start)) != null) {
            throw new IOException("Duplicate dressing tile");
         }
      }
   }

   private static ContinentalDressing.Tree tree(HagePlanner.Template t, int rot, BlockState[] palette) {
      int w = (rot & 1) == 0 ? t.w() : t.d();
      int d = (rot & 1) == 0 ? t.d() : t.w();
      int[] tops = new int[w * d];
      int[] raw = t.blocks();
      Arrays.fill(tops, -1);

      for (int i = 0; i < raw.length; i += 4) {
         if (!palette[raw[i + 3]].isAir()) {
            int x = HagePlanner.rotX(raw[i], raw[i + 2], rot, t.w(), t.d());
            int z = HagePlanner.rotZ(raw[i], raw[i + 2], rot, t.w(), t.d());
            tops[z * w + x] = Math.max(tops[z * w + x], raw[i + 1]);
         }
      }

      ContinentalDressing.Voxel[] cells = new ContinentalDressing.Voxel[raw.length / 4];
      int n = 0;

      for (int ix = 0; ix < raw.length; ix += 4) {
         int index = raw[ix + 3];
         BlockState state = palette[index];
         if (!state.isAir()) {
            int x = HagePlanner.rotX(raw[ix], raw[ix + 2], rot, t.w(), t.d());
            int z = HagePlanner.rotZ(raw[ix], raw[ix + 2], rot, t.w(), t.d());
            int y = raw[ix + 1];
            String name = t.palette()[index];
            boolean leaves = name.contains("crown") || name.contains("leaves") || name.contains("foliage");
            cells[n++] = new ContinentalDressing.Voxel(x, y, z, state, !leaves && y == t.bounds()[1], leaves && tops[z * w + x] == y);
         }
      }

      return new ContinentalDressing.Tree(w, d, Arrays.copyOf(cells, n));
   }

   private static long key(int x, int z) {
      return (long)x << 32 | Integer.toUnsignedLong(z);
   }

   private static int u16(byte[] b, int p) {
      return (b[p] & 0xFF) << 8 | b[p + 1] & 0xFF;
   }

   private static double number(byte[] bytes, int offset) {
      long bits = 0L;

      for (int i = offset; i < offset + 8; i++) {
         bits = bits << 8 | bytes[i] & 255L;
      }

      return Double.longBitsToDouble(bits);
   }

   public void fill(int cx, int cz, int minY, int maxY, HageBaked.Sink sink) {
      ContinentalDressing.Target t = new ContinentalDressing.Target(this.terrain, this.estates, this.capital, this.saussy, cx << 4, cz << 4, minY, maxY, sink);
      if (t.hasGround) {
         for (int pass = 0; pass < 4; pass++) {
            int halo = switch (pass) {
               case 0 -> 12;
               case 1 -> this.reach;
               case 2 -> 3;
               default -> 0;
            };

            for (int z = t.z0 - halo >> 4; z <= t.z0 + 15 + halo >> 4; z++) {
               for (int x = t.x0 - halo >> 4; x <= t.x0 + 15 + halo >> 4; x++) {
                  ContinentalDressing.Tile tile = this.tiles.get(key(x >> 5, z >> 5));
                  if (tile != null) {
                     int start = tile.start[(z & 31) * 32 + (x & 31)];
                     if (start >= 0) {
                        this.paint(t, tile.bytes, start, x << 4, z << 4, pass);
                     }
                  }
               }
            }
         }
      }
   }

   private void paint(ContinentalDressing.Target t, byte[] bytes, int start, int chunkX, int chunkZ, int pass) {
      int end = start + u16(bytes, start - 2);
      int at = start;

      while (at < end) {
         int local = bytes[at] & 255;
         int descriptor = bytes[at + 1] & 255;
         int x = chunkX + (local & 15);
         int z = chunkZ + (local >> 4);
         int block = descriptor & 31;
         if (descriptor >= 128) {
            if (pass == 1) {
               int flags = bytes[at + 2] & 255;
               this.placeTree(t, this.trees[descriptor - 128][flags & 3], x, z, (flags & 4) == 0 ? 1 : 2, (flags & 8) != 0);
            }

            at += 3;
         } else if (descriptor >= 64) {
            if (pass == 0 && t.near(x, z, 12)) {
               this.placeRock(t, x, z, block, bytes[at + 2], bytes[at + 3] & 255, number(bytes, at + 4), number(bytes, at + 12));
            }

            at += 20;
         } else if (descriptor >= 32) {
            if (pass == 2 && t.near(x, z, 3)) {
               this.placeShrub(t, x, z, this.blocks[block], number(bytes, at + 2));
            }

            at += 10;
         } else {
            if (pass == 3 && t.near(x, z, 0)) {
               int col = t.column(x, z);
               if (col >= 0 && !t.occupied[col] && !t.shrub[col]) {
                  int y = t.height[col] + 1;
                  t.put(col, y, this.blocks[block]);
                  if (this.upper[block] != null) {
                     t.put(col, y + 1, this.upper[block]);
                  }

                  t.occupied[col] = true;
               }
            }

            at += 2;
         }
      }
   }

   private void placeTree(ContinentalDressing.Target target, ContinentalDressing.Tree tree, int x, int z, int scale, boolean snow) {
      int ox = (int)Math.floor(x + 0.5 - tree.width * scale * 0.5);
      int oz = (int)Math.floor(z + 0.5 - tree.depth * scale * 0.5);
      if (target.overlaps(ox, oz, ox + tree.width * scale - 1, oz + tree.depth * scale - 1)) {
         int anchor = target.rootHeight(x, z) - (scale - 1);

         for (ContinentalDressing.Voxel v : tree.voxels) {
            int x0 = ox + v.x * scale;
            int z0 = oz + v.z * scale;
            int base = anchor + v.y * scale;

            for (int nz = Math.max(target.z0, z0); nz < Math.min(target.z0 + 16, z0 + scale); nz++) {
               for (int nx = Math.max(target.x0, x0); nx < Math.min(target.x0 + 16, x0 + scale); nx++) {
                  int col = target.column(nx, nz);
                  if (col >= 0) {
                     int ground = target.height[col];
                     int bottom = v.trunkBase ? ground + 1 : Math.max(base, ground + 1);

                     for (int y = bottom; y < base + scale; y++) {
                        target.put(col, y, v.block);
                     }

                     if (snow && v.snowTop && base + scale > ground) {
                        target.put(col, base + scale, Blocks.SNOW.defaultBlockState());
                     }

                     if (bottom <= ground + 1 && base + scale > ground + 1) {
                        target.occupied[col] = true;
                     }
                  }
               }
            }
         }
      }
   }

   private void placeRock(ContinentalDressing.Target target, int x, int z, int block, int kind, int embedded, double k, double angle) {
      int y = target.rootHeight(x, z);
      double ca = Math.cos(angle);
      double sa = Math.sin(angle);
      double length = k * (kind == 1 ? 0.91 : 0.63);
      double width = k * (kind == 1 ? 0.43 : 0.51);
      double tall = k * (kind == 1 ? 0.69 : (kind == 2 ? 0.35 : 0.52));
      int r = (int)Math.ceil(length + 1.0);

      for (int nz = Math.max(target.z0, z - r); nz <= Math.min(target.z0 + 15, z + r); nz++) {
         for (int nx = Math.max(target.x0, x - r); nx <= Math.min(target.x0 + 15, x + r); nx++) {
            int col = target.column(nx, nz);
            if (col >= 0) {
               int dx = nx - x;
               int dz = nz - z;
               double u = (dx * ca + dz * sa) / Math.max(0.55, length);
               double v = (dz * ca - dx * sa) / Math.max(0.52, width);
               double round = 1.0 - u * u - v * v + 0.12 * noise(nx, nz, Math.max(2.0, k * 0.42), 6451);
               if (!(round < 0.02) || dx == 0 && dz == 0) {
                  int halfBlocks = (int)Math.max(1L, Math.round((tall * (Math.pow(Math.max(0.0, round), 0.52) - 0.12 * u + 0.08 * v) + 0.18) * 2.0));
                  int solid = y + halfBlocks / 2;
                  int floor = target.height[col];

                  for (int level = Math.max(floor + 1, y - embedded); level <= solid; level++) {
                     target.put(col, level, this.blocks[block]);
                  }

                  if ((halfBlocks & 1) != 0 && solid + 1 > floor) {
                     target.put(col, solid + 1, this.slabs[block]);
                  }

                  if (solid > floor || (halfBlocks & 1) != 0 && solid == floor) {
                     target.occupied[col] = true;
                  }
               }
            }
         }
      }
   }

   private void placeShrub(ContinentalDressing.Target t, int x, int z, BlockState leaves, double k) {
      int y = t.rootHeight(x, z);
      shrubBox(t, x + 0.5, y - 0.12, z + 0.5, k * 1.45, k * 0.76, k * 1.23, leaves);
      shrubBox(t, x + 0.5 + k * 0.17, y + k * 0.6, z + 0.5, k * 0.99, k * 0.51, k * 0.89, leaves);
      shrubBox(t, x + 0.5 - k * 0.39, y + k * 0.29, z + 0.5 + k * 0.22, k * 0.91, k * 0.53, k * 0.76, leaves);
   }

   private static void shrubBox(ContinentalDressing.Target t, double x, double y, double z, double w, double h, double d, BlockState state) {
      int bottom = (int)Math.ceil(y + 0.5);
      int top = (int)Math.max((double)bottom, Math.floor(y + h + 0.5));

      for (int nz = Math.max(t.z0, (int)Math.ceil(z - d * 0.5 - 0.5)); nz <= Math.min(t.z0 + 15, (int)Math.floor(z + d * 0.5 - 0.5)); nz++) {
         for (int nx = Math.max(t.x0, (int)Math.ceil(x - w * 0.5 - 0.5)); nx <= Math.min(t.x0 + 15, (int)Math.floor(x + w * 0.5 - 0.5)); nx++) {
            int col = t.column(nx, nz);
            if (col >= 0 && !t.occupied[col]) {
               int base = Math.max(bottom, t.height[col] + 1);

               for (int j = base; j <= top; j++) {
                  t.put(col, j, state);
               }

               if (base <= t.height[col] + 1 && top >= base) {
                  t.shrub[col] = true;
               }
            }
         }
      }
   }

   static double noise(int x, int z, double cell, int salt) {
      double u = x / cell;
      double v = z / cell;
      int i = (int)Math.floor(u);
      int j = (int)Math.floor(v);
      double a = fade(u - i);
      double b = fade(v - j);
      double l = hash(i, j, salt);
      double r = hash(i, j + 1, salt);
      double near = l + (hash(i + 1, j, salt) - l) * a;
      double far = r + (hash(i + 1, j + 1, salt) - r) * a;
      return (near + (far - near) * b) * 2.0 - 1.0;
   }

   private static double fade(double t) {
      return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
   }

   private static double hash(int x, int z, int salt) {
      int h = x * 668265261 ^ z * 374761393 ^ salt * -1640531535;
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      return Integer.toUnsignedLong(h ^ h >>> 16) / 4.2949673E9F;
   }

   private static final class Target {
      final int x0;
      final int z0;
      final int min;
      final int max;
      final HageBaked.Sink sink;
      final ContinentalTerrain terrain;
      final HeadquartersData estates;
      final CloverCapitalTerrain capital;
      final SaussyVillageData saussy;
      final ContinentalTerrain.Page page;
      final int[] height = new int[256];
      final boolean[] allowed = new boolean[256];
      final boolean[] occupied = new boolean[256];
      final boolean[] shrub = new boolean[256];
      boolean hasGround;

      Target(
         ContinentalTerrain terrain,
         HeadquartersData estates,
         CloverCapitalTerrain capital,
         SaussyVillageData saussy,
         int x0,
         int z0,
         int min,
         int max,
         HageBaked.Sink sink
      ) {
         this.terrain = terrain;
         this.x0 = x0;
         this.z0 = z0;
         this.min = min;
         this.max = max;
         this.sink = sink;
         this.estates = estates;
         this.capital = capital;
         this.saussy = saussy;
         this.page = terrain.page(x0, z0);
         HeadquartersData.Parcel parcel = estates == null ? null : estates.chunk(x0 >> 4, z0 >> 4);
         SaussyVillageData.Parcel sv = saussy == null ? null : saussy.chunk(x0 >> 4, z0 >> 4);

         for (int i = 0; i < 256; i++) {
            int x = x0 + (i & 15);
            int z = z0 + (i >> 4);
            CloverCapitalTerrain.Column civic = capital == null ? null : capital.column(x, z);
            if (civic != null) {
               this.height[i] = civic.height();
               this.allowed[i] = civic.allowsDressing();
               this.hasGround = this.hasGround | this.allowed[i];
            } else if (sv != null && sv.hasFloor(i)) {
               this.height[i] = sv.floors[i];
               this.allowed[i] = sv.allowsDressing(i);
               this.hasGround = this.hasGround | this.allowed[i];
            } else {
               boolean local = parcel != null && parcel.hasFloor(i);
               this.height[i] = local ? parcel.floors[i] : this.page.height(x, z);
               this.allowed[i] = local
                  ? parcel.allowsDressing(i)
                  : !this.page.outside(x, z)
                     && !this.page.protectedGround(x, z)
                     && this.page.water(x, z) == -1
                     && this.page.trail(x, z) == null
                     && this.page.vegetationByte(x, z) > 0;
               this.hasGround = this.hasGround | this.allowed[i];
            }
         }
      }

      boolean near(int x, int z, int r) {
         return this.overlaps(x - r, z - r, x + r, z + r);
      }

      boolean overlaps(int left, int top, int right, int bottom) {
         return left < this.x0 + 16 && right >= this.x0 && top < this.z0 + 16 && bottom >= this.z0;
      }

      int column(int x, int z) {
         int i = (z - this.z0) * 16 + x - this.x0;
         return this.allowed[i] ? i : -1;
      }

      int rootHeight(int x, int z) {
         if (this.near(x, z, 0)) {
            return this.height[(z - this.z0) * 16 + x - this.x0];
         } else {
            CloverCapitalTerrain.Column civic = this.capital == null ? null : this.capital.column(x, z);
            if (civic != null) {
               return civic.height();
            } else {
               SaussyVillageData.Parcel sv = this.saussy == null ? null : this.saussy.chunk(x >> 4, z >> 4);
               int c = (z & 15) * 16 + (x & 15);
               if (sv != null && sv.hasFloor(c)) {
                  return sv.floors[c];
               } else {
                  HeadquartersData.Parcel parcel = this.estates == null ? null : this.estates.chunk(x >> 4, z >> 4);
                  return parcel != null && parcel.hasFloor(c) ? parcel.floors[c] : this.terrain.page(x, z).height(x, z);
               }
            }
         }
      }

      void put(int col, int y, BlockState state) {
         if (y >= this.min && y <= this.max) {
            this.sink.set(col & 15, y, col >> 4, state);
         }
      }
   }

   private record Tile(byte[] bytes, int[] start) {
   }

   private record Tree(int width, int depth, ContinentalDressing.Voxel[] voxels) {
   }

   private record Voxel(int x, int y, int z, BlockState block, boolean trunkBase, boolean snowTop) {
   }
}
