package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class HageBaked {
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();
   private static final BlockState STONE = Blocks.STONE.defaultBlockState();
   private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
   private static final BlockState WATER = Blocks.WATER.defaultBlockState();
   public final HageWorldData data;
   public final ContinentalTerrain continent;
   private final ContinentalDressing dressing;
   final HeadquartersData headquarters;
   private final ContinentalDressing headquartersDressing;
   final CloverCapitalTerrain capitalTerrain;
   final CloverCapitalArchitecture capitalArchitecture;
   public final CloverFirstDungeon firstDungeon;
   public final SaussyVillageData saussy;
   public final ContinentalWondersData wonders;
   private final ContinentalDressing capitalDressing;
   private final ContinentalDressing saussyDressing;
   private final BitSet retiredCurtains = new BitSet();
   private final Map<String, HageBaked.Soil> soils = new HashMap<>();
   private final BitSet releasedTrees = new BitSet();
   private final BlockState[] surfTop;
   private final BlockState[] surfUnder;
   private final int[] surfDepth;
   private final BlockState[] decoState;
   private final BlockState[] decoUpper;
   private final BlockState[] strata;
   private final BlockState[][][] palettes;
   private final Int2ObjectOpenHashMap<Long2ObjectOpenHashMap<int[]>> largeStampCells = new Int2ObjectOpenHashMap();
   public final TreeSet<String> misses = new TreeSet<>();
   private final Map<String, BlockState> cache = new HashMap<>();

   private HageBaked(HageWorldData data) {
      this.data = data;
      this.continent = ContinentalTerrain.load();

      for (Entry<String, String> entry : this.continent.materialBlocks().entrySet()) {
         BlockState surface = this.resolve(entry.getValue(), null, STONE);
         String decos = entry.getKey();

         BlockState under = switch (decos) {
            case "meadow", "grass", "moss", "forest_duff", "stony_loam" -> Blocks.DIRT.defaultBlockState();
            case "sand" -> Blocks.SANDSTONE.defaultBlockState();
            case "frozen_ice", "frost_drift", "ice_crack" -> Blocks.PACKED_ICE.defaultBlockState();
            case "yultim_ember" -> this.resolve("blockclover:yultim_volcanic_basalt", null, STONE);
            case "diamond_crystal" -> this.resolve("blockclover:diamond_pillar_basalt", null, STONE);
            default -> surface;
         };
         this.soils.put(entry.getKey(), new HageBaked.Soil(surface, under));
      }

      for (int i = 0; i < data.placements.size(); i++) {
         HagePlanner.Placement p = data.placements.get(i);
         if (data.treePlacements.get(i) && !this.continent.page(p.x(), p.z()).protectedGround(p.x(), p.z())) {
            this.releasedTrees.set(i);
         }

         HagePlanner.Template template = data.templates.get(p.template());
         String id = template.id();
         if (id.startsWith("kikka_wall_arc.") || id.startsWith("kikka_wall_lower.") || id.startsWith("kikka_wall_gate.")) {
            this.retiredCurtains.set(i);
         }

         if (template.blocks().length >= 262144) {
            this.largeStampCells.put(i, HagePlanner.cellOffsetsByChunk(template, p));
         }
      }

      JsonObject terrainSwap = data.swaps.getAsJsonObject("terrainSwap");
      JsonObject surfaceSwap = data.swaps.getAsJsonObject("surfaceSwap");
      JsonObject decoSwap = data.swaps.getAsJsonObject("decoSwap");
      List<JsonElement> surfaces = data.terrain.getAsJsonArray("surfaces").asList();
      this.surfTop = new BlockState[surfaces.size()];
      this.surfUnder = new BlockState[surfaces.size()];
      this.surfDepth = new int[surfaces.size()];

      for (int s = 0; s < surfaces.size(); s++) {
         JsonObject o = surfaces.get(s).getAsJsonObject();
         String idx = o.get("id").getAsString();
         this.surfTop[s] = this.surfaceBlock(str(o.get("top")), str(surfaceSwap.get(idx + ".top")), terrainSwap);
         this.surfUnder[s] = this.surfaceBlock(str(o.get("under")), str(surfaceSwap.get(idx + ".under")), terrainSwap);
         this.surfDepth[s] = o.get("depth").getAsInt();
      }

      List<JsonElement> decos = data.terrain.getAsJsonArray("decos").asList();
      this.decoState = new BlockState[decos.size()];
      this.decoUpper = new BlockState[decos.size()];

      for (int k = 1; k < decos.size(); k++) {
         JsonObject o = decos.get(k).getAsJsonObject();
         this.decoState[k] = this.resolve(o.get("state").getAsString(), str(decoSwap.get(o.get("id").getAsString())), AIR);
         String upper = str(o.get("upper"));
         this.decoUpper[k] = upper == null ? null : this.resolve(upper, null, AIR);
      }

      List<String> strataIds = data.strata.blocks();
      this.strata = new BlockState[strataIds.size()];

      for (int i = 0; i < this.strata.length; i++) {
         this.strata[i] = this.resolve(strataIds.get(i), str(terrainSwap.get(namespaced(strataIds.get(i)))), STONE);
      }

      this.palettes = new BlockState[data.templates.size()][4][];

      for (int t = 0; t < this.palettes.length; t++) {
         String[] pal = data.templates.get(t).palette();
         BlockState[] base = new BlockState[pal.length];

         for (int px = 0; px < pal.length; px++) {
            base[px] = this.resolve(pal[px], null, AIR);
         }

         for (int rot = 0; rot < 4; rot++) {
            this.palettes[t][rot] = new BlockState[pal.length];

            for (int px = 0; px < pal.length; px++) {
               this.palettes[t][rot][px] = base[px].rotate(Rotation.values()[rot]);
            }
         }
      }

      this.dressing = ContinentalDressing.load(this);
      this.headquarters = new HeadquartersData(this);
      this.headquartersDressing = ContinentalDressing.loadEstates(this, this.headquarters);
      this.capitalTerrain = CloverCapitalTerrain.load(this);
      this.capitalArchitecture = new CloverCapitalArchitecture(this);
      this.capitalDressing = ContinentalDressing.loadCapital(this, this.headquarters, this.capitalTerrain);
      this.firstDungeon = new CloverFirstDungeon(this);
      this.saussy = new SaussyVillageData(this);
      this.saussyDressing = ContinentalDressing.loadSaussy(this, this.saussy);
      this.wonders = new ContinentalWondersData(this);
      if (!this.misses.isEmpty()) {
         BlockClover.LOGGER.error("Hage worldgen: {} block states did not resolve (placed as air or stone): {}", this.misses.size(), this.misses);
      }
   }

   public static HageBaked bake(HageWorldData data) {
      return new HageBaked(data);
   }

   public void fill(ChunkAccess chunk) {
      ChunkPos cp = chunk.getPos();
      int bx = cp.getMinBlockX();
      int bz = cp.getMinBlockZ();
      List<BlockPos> entityCells = new ArrayList<>();
      this.fill(cp.x(), cp.z(), chunk.getMinY(), chunk.getMaxY(), (lx, y, lz, state) -> {
         chunk.getSection(chunk.getSectionIndex(y)).setBlockState(lx, y & 15, lz, state, false);
         if (state.hasBlockEntity()) {
            entityCells.add(new BlockPos(bx + lx, y, bz + lz));
         }
      });

      for (BlockPos pos : entityCells) {
         BlockState st = chunk.getBlockState(pos);
         if (st.hasBlockEntity() && chunk.getBlockEntity(pos) == null) {
            chunk.setBlockEntity(blockEntity(pos, st));
         }
      }

      Heightmap.primeHeightmaps(chunk, EnumSet.of(Types.OCEAN_FLOOR_WG, Types.WORLD_SURFACE_WG));
   }

   public void fill(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fillBeforeWonders(cx, cz, minY, maxY, out);
      this.wonders.place(cx, cz, minY, maxY, out);
   }

   public void fillBeforeWonders(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fill(cx, cz, minY, maxY, out, false, this.headquarters.chunk(cx, cz), this.affectsCapitalChunk(cx, cz), this.saussy.chunk(cx, cz));
      this.firstDungeon.place(cx, cz, minY, maxY, out);
   }

   public void fillBeforeSaussy(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fillBeforeDungeon(cx, cz, minY, maxY, out);
      this.firstDungeon.place(cx, cz, minY, maxY, out);
   }

   public void fillBeforeDungeon(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fill(cx, cz, minY, maxY, out, false, this.headquarters.chunk(cx, cz), this.affectsCapitalChunk(cx, cz), null);
   }

   boolean affectsCapitalChunk(int cx, int cz) {
      if (!this.capitalTerrain.hasChunk(cx, cz) && !this.capitalArchitecture.affectsChunk(cx, cz)) {
         int[] stamps = (int[])this.data.byChunk.get(ChunkPos.pack(cx, cz));
         if (stamps != null) {
            for (int stamp : stamps) {
               if (this.retiredCurtains.get(stamp)) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return true;
      }
   }

   public void fillBeforeCapital(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fill(cx, cz, minY, maxY, out, false, this.headquarters.chunk(cx, cz), false, null);
   }

   public void fillBeforeHeadquarters(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fill(cx, cz, minY, maxY, out, false, null, false, null);
   }

   void fillLegacy(int cx, int cz, int minY, int maxY, HageBaked.Sink out) {
      this.fill(cx, cz, minY, maxY, out, true, null, false, null);
   }

   private void fill(
      int cx,
      int cz,
      int minY,
      int maxY,
      HageBaked.Sink out,
      boolean legacy,
      HeadquartersData.Parcel parcel,
      boolean capital,
      SaussyVillageData.Parcel saussyParcel
   ) {
      int bx = cx << 4;
      int bz = cz << 4;
      if (legacy || this.continent.travel().anyPlayableChunk(cx, cz)) {
         ContinentalTerrain.Page page = this.continent.page(bx, bz);
         HageBaked.Sink clipped = (lxx, y, lz, state) -> {
            if (y >= minY && y <= maxY) {
               out.set(lxx, y, lz, state);
            }
         };

         for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
               int x = bx + lx;
               int z = bz + lz;
               if (legacy ? this.data.inRegion(x, z) : !page.outside(x, z)) {
                  HageBaked.Ground ground = new HageBaked.Ground(page, x, z, minY, legacy, parcel, capital, null, saussyParcel, null);
                  int high = Math.min(ground.high(), maxY);

                  for (int y = minY; y <= high; y++) {
                     out.set(lx, y, lz, ground.state(y));
                  }

                  if (ground.nativeIndex >= 0 && (ground.cap == null || !ground.cap.cleared())) {
                     int i = ground.nativeIndex;
                     int k = this.data.deco[i] & 255;
                     if (k != 0 && this.data.cut[i] == 32767) {
                        clipped.set(lx, ground.floor + 1, lz, this.decoState[k]);
                        if (this.decoUpper[k] != null) {
                           clipped.set(lx, ground.floor + 2, lz, this.decoUpper[k]);
                        }
                     }
                  }
               }
            }
         }

         if (!legacy) {
            ContinentalDressing vegetation = capital && this.capitalTerrain.hasChunk(cx, cz)
               ? this.capitalDressing
               : (saussyParcel != null ? this.saussyDressing : (parcel == null ? this.dressing : this.headquartersDressing));
            vegetation.fill(cx, cz, minY, maxY, clipped);
         }

         this.placeTemplates(cx, cz, clipped, legacy, capital);
         if (parcel != null) {
            parcel.place(clipped);
         }

         if (capital) {
            this.capitalArchitecture.place(cx, cz, minY, maxY, clipped);
         }

         if (saussyParcel != null) {
            saussyParcel.place(clipped);
         }
      }
   }

   HageBaked.Ground ground(ContinentalTerrain.Page page, int x, int z, int minY, boolean legacy) {
      return new HageBaked.Ground(
         page,
         x,
         z,
         minY,
         legacy,
         legacy ? null : this.headquarters.chunk(x >> 4, z >> 4),
         !legacy,
         legacy ? null : this.firstDungeon.chunk(x >> 4, z >> 4),
         legacy ? null : this.saussy.chunk(x >> 4, z >> 4),
         legacy ? null : this.wonders.chunk(x >> 4, z >> 4)
      );
   }

   boolean changesOldChunk(int cx, int cz) {
      int x0 = cx << 4;
      int z0 = cz << 4;
      if (!HageWorld.inRegion(x0, z0)) {
         return false;
      } else {
         ContinentalTerrain.Page page = this.continent.page(x0, z0);

         for (int z = z0; z < z0 + 16; z++) {
            for (int x = x0; x < x0 + 16; x++) {
               if (!page.protectedGround(x, z)) {
                  return true;
               }
            }
         }

         int[] stamps = (int[])this.data.byChunk.get(ChunkPos.pack(cx, cz));
         if (stamps != null) {
            for (int i : stamps) {
               if (this.releasedTrees.get(i)) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public void placeTemplates(int cx, int cz, HageBaked.Sink out) {
      this.placeTemplates(cx, cz, out, false, true);
   }

   private void placeTemplates(int cx, int cz, HageBaked.Sink out, boolean legacy, boolean capital) {
      long chunk = ChunkPos.pack(cx, cz);
      int[] list = (int[])this.data.byChunk.get(chunk);
      if (list != null) {
         int bx = cx << 4;
         int bz = cz << 4;

         for (int pi : list) {
            if (legacy || !this.releasedTrees.get(pi)) {
               HagePlanner.Placement p = this.data.placements.get(pi);
               if (!capital || !this.retiredCurtains.get(pi)) {
                  if (capital && this.data.treePlacements.get(pi)) {
                     CloverCapitalTerrain.Column root = this.capitalTerrain.column(p.x(), p.z());
                     if (root != null && root.cleared()) {
                        continue;
                     }
                  }

                  HagePlanner.Template t = this.data.templates.get(p.template());
                  BlockState[] pal = this.palettes[p.template()][p.rot()];
                  int[] b = t.blocks();
                  Long2ObjectOpenHashMap<int[]> groups = (Long2ObjectOpenHashMap<int[]>)this.largeStampCells.get(pi);
                  int[] offsets = groups == null ? null : (int[])groups.get(chunk);
                  if (groups == null || offsets != null) {
                     int count = offsets == null ? b.length / 4 : offsets.length;

                     for (int row = 0; row < count; row++) {
                        int e = offsets == null ? 4 * row : offsets[row];
                        int lx = p.x() + HagePlanner.rotX(b[e], b[e + 2], p.rot(), t.w(), t.d()) - bx;
                        int lz = p.z() + HagePlanner.rotZ(b[e], b[e + 2], p.rot(), t.w(), t.d()) - bz;
                        if ((lx | lz) >= 0 && lx < 16 && lz < 16 && this.data.inRegion(bx + lx, bz + lz)) {
                           out.set(lx, p.y() + b[e + 1], lz, pal[b[e + 3]]);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   BlockState[] palette(HagePlanner.Placement p) {
      return this.palettes[p.template()][p.rot()];
   }

   public BlockState column(int i, int x, int y, int z, int minY) {
      return this.column(i, x, y, z, minY, this.data.strata.columnShift(x, z), this.data.excavation(i));
   }

   BlockState column(int i, int x, int y, int z, int minY, int shift, int span) {
      if (y >= span >> 16 && y <= (short)span) {
         return AIR;
      } else if (y == minY) {
         return BEDROCK;
      } else {
         int top = this.data.top(i);
         int s = this.data.surface[i] & 255;
         if (y == top && this.surfTop[s] != null) {
            return this.surfTop[s];
         } else {
            return y < top && this.surfUnder[s] != null && y >= top - this.surfDepth[s] ? this.surfUnder[s] : this.strata[this.data.strata.at(x, y, z, shift)];
         }
      }
   }

   public static BlockEntity blockEntity(BlockPos pos, BlockState st) {
      BlockEntity be = ((EntityBlock)st.getBlock()).newBlockEntity(pos, st);
      if (be instanceof ChiseledBookShelfBlockEntity shelf) {
         for (int i = 0; i < ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.size(); i++) {
            if ((Boolean)st.getValue((Property)ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(i))) {
               shelf.getItems().set(i, new ItemStack(Items.BOOK));
            }
         }
      } else if (be instanceof LecternBlockEntity lectern && (Boolean)st.getValue(LecternBlock.HAS_BOOK)) {
         lectern.setBook(new ItemStack(Items.WRITABLE_BOOK));
      }

      return be;
   }

   private BlockState surfaceBlock(String state, String surfaceSwap, JsonObject terrainSwap) {
      if (state == null) {
         return null;
      } else {
         String swap = surfaceSwap != null ? surfaceSwap : str(terrainSwap.get(namespaced(idOf(state))));
         return this.resolve(state, swap, STONE);
      }
   }

   BlockState resolve(String state, String swapTo, BlockState fallback) {
      String key = state + "|" + swapTo;
      BlockState cached = this.cache.get(key);
      if (cached != null) {
         return cached;
      } else {
         String id = swapTo != null ? swapTo : idOf(state);
         Identifier rid = Identifier.tryParse(namespaced(id));
         Optional<Block> block = rid == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(rid);
         BlockState out = fallback;
         if (block.isEmpty()) {
            this.misses.add(state + (swapTo != null ? " -> " + swapTo : ""));
         } else {
            out = block.get().defaultBlockState();
            int b = state.indexOf(91);
            if (b >= 0) {
               for (String kv : state.substring(b + 1, state.length() - 1).split(",")) {
                  int eq = kv.indexOf(61);
                  Property<?> prop = eq < 0 ? null : block.get().getStateDefinition().getProperty(kv.substring(0, eq));
                  BlockState next = prop == null ? null : with(out, prop, kv.substring(eq + 1));
                  if (next != null) {
                     out = next;
                  } else if (swapTo == null) {
                     this.misses.add(state + " (" + kv + ")");
                  }
               }
            }
         }

         this.cache.put(key, out);
         return out;
      }
   }

   private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> prop, String value) {
      return prop.getValue(value).map(v -> (BlockState)state.setValue(prop, v)).orElse(null);
   }

   private static String idOf(String state) {
      int b = state.indexOf(91);
      return b < 0 ? state : state.substring(0, b);
   }

   private static String namespaced(String id) {
      return id.indexOf(58) < 0 ? "minecraft:" + id : id;
   }

   private static String str(JsonElement e) {
      return e != null && !e.isJsonNull() ? e.getAsString() : null;
   }

   final class Ground {
      final int x;
      final int z;
      final int minY;
      final int nativeIndex;
      final int floor;
      final int water;
      final int shift;
      final int excavation;
      final HageBaked.Soil soil;
      final HeadquartersData.Parcel parcel;
      final SaussyVillageData.Parcel saussyParcel;
      final int siteColumn;
      final CloverCapitalTerrain.Column cap;
      final boolean capital;
      private final CloverCapitalArchitectureData.Chunk dungeonChunk;
      private final ContinentalWondersData.Chunk wonderChunk;

      Ground(
         ContinentalTerrain.Page page,
         int x,
         int z,
         int minY,
         boolean legacy,
         HeadquartersData.Parcel parcel,
         boolean capital,
         CloverCapitalArchitectureData.Chunk dungeonChunk,
         SaussyVillageData.Parcel saussyParcel,
         ContinentalWondersData.Chunk wonderChunk
      ) {
         Objects.requireNonNull(HageBaked.this);
         super();
         this.x = x;
         this.z = z;
         this.minY = minY;
         this.parcel = parcel;
         this.saussyParcel = saussyParcel;
         this.capital = capital;
         this.dungeonChunk = dungeonChunk;
         this.wonderChunk = wonderChunk;
         this.cap = capital ? HageBaked.this.capitalTerrain.column(x, z) : null;
         this.siteColumn = (z & 15) * 16 + (x & 15);
         boolean fitted = parcel != null && parcel.hasFloor(this.siteColumn);
         boolean saussyFitted = saussyParcel != null && saussyParcel.hasFloor(this.siteColumn);
         this.nativeIndex = !legacy && !page.protectedGround(x, z) ? -1 : HageBaked.this.data.index(x, z);
         this.floor = this.cap != null
            ? this.cap.height()
            : (
               saussyFitted
                  ? saussyParcel.floors[this.siteColumn]
                  : (fitted ? parcel.floors[this.siteColumn] : (this.nativeIndex >= 0 ? HageBaked.this.data.top(this.nativeIndex) : page.height(x, z)))
            );
         this.water = this.cap != null
            ? this.cap.water()
            : (saussyFitted ? saussyParcel.waters[this.siteColumn] : (this.nativeIndex >= 0 ? -1 : page.water(x, z)));
         this.soil = saussyFitted
            ? new HageBaked.Soil(saussyParcel.surface(this.siteColumn), saussyParcel.underneath(this.siteColumn))
            : (
               fitted
                  ? new HageBaked.Soil(parcel.surface(this.siteColumn), parcel.underneath(this.siteColumn))
                  : (this.nativeIndex < 0 && !page.outside(x, z) ? HageBaked.this.soils.get(page.material(x, z)) : null)
            );
         this.shift = this.nativeIndex >= 0 ? HageBaked.this.data.strata.columnShift(x, z) : 0;
         this.excavation = this.nativeIndex >= 0 ? HageBaked.this.data.excavation(this.nativeIndex) : 0;
      }

      int high() {
         return Math.max(this.floor, this.water);
      }

      int queryTop() {
         int top = this.parcel == null ? this.high() : Math.max(this.high(), this.parcel.stampHeight(this.siteColumn));
         if (this.saussyParcel != null) {
            top = Math.max(top, this.saussyParcel.stampHeight(this.siteColumn));
         }

         if (this.dungeonChunk != null) {
            top = Math.max(top, this.dungeonChunk.topAt(this.siteColumn));
         }

         if (this.wonderChunk != null) {
            top = Math.max(top, this.wonderChunk.topAt(this.siteColumn));
         }

         return this.capital ? Math.max(top, HageBaked.this.capitalArchitecture.topAt(this.x, this.z)) : top;
      }

      BlockState queryState(int y) {
         if (this.wonderChunk != null) {
            BlockState wonder = HageBaked.this.wonders.stateAt(this.wonderChunk, this.siteColumn, y);
            if (wonder != null) {
               return wonder;
            }
         }

         if (this.dungeonChunk != null && y >= HageBaked.this.firstDungeon.minY && y <= HageBaked.this.firstDungeon.maxY) {
            BlockState dungeon = HageBaked.this.firstDungeon.stateAt(this.dungeonChunk, this.siteColumn, y);
            if (dungeon != null) {
               return dungeon;
            }
         }

         if (this.saussyParcel != null) {
            BlockState sv = this.saussyParcel.stamp(this.siteColumn, y);
            if (sv != null) {
               return sv;
            }
         }

         if (this.capital) {
            BlockState building = HageBaked.this.capitalArchitecture.stateAt(this.x, y, this.z);
            if (building != null) {
               return building;
            }
         }

         BlockState stamp = this.parcel == null ? null : this.parcel.stamp(this.siteColumn, y);
         return stamp == null ? this.state(y) : stamp;
      }

      BlockState state(int y) {
         if (y >= this.minY && y <= this.high()) {
            if (this.cap != null) {
               if (y == this.minY) {
                  return HageBaked.BEDROCK;
               }

               if (y > this.floor) {
                  return HageBaked.WATER;
               }

               if (y == this.floor) {
                  return this.water == this.floor ? HageBaked.WATER : this.cap.top();
               }

               if (y >= this.floor - this.cap.sideDepth()) {
                  return this.cap.under();
               }

               if (this.nativeIndex < 0 || y >= HageBaked.this.data.top(this.nativeIndex)) {
                  return HageBaked.STONE;
               }
            }

            if (this.nativeIndex >= 0) {
               return HageBaked.this.column(this.nativeIndex, this.x, y, this.z, this.minY, this.shift, this.excavation);
            } else if (y > this.floor) {
               return HageBaked.WATER;
            } else if (y == this.minY) {
               return HageBaked.BEDROCK;
            } else if (y == this.floor) {
               return this.water == this.floor ? HageBaked.WATER : this.soil.surface();
            } else {
               return y >= this.floor - 3 ? this.soil.under() : HageBaked.STONE;
            }
         } else {
            return HageBaked.AIR;
         }
      }
   }

   @FunctionalInterface
   public interface Sink {
      void set(int var1, int var2, int var3, BlockState var4);
   }

   private record Soil(BlockState surface, BlockState under) {
   }
}
